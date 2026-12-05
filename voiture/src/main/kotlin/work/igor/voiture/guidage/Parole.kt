package work.igor.voiture.guidage

import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.SortePhrase
import work.igor.commun.guidage.TrameGuidage

/*
 * La voix de l'autoradio (igor-guide-card, hear) : le téléphone n'émet aucun son ; il écrit la phrase dans la trame
 * (`dire`) et c'est l'autoradio qui la dit. Règles :
 *   - une phrase est dite UNE fois (son `id` la distingue) ; l'`id` de la toute première trame reçue après le
 *     lancement n'est pas dit (c'est une vieille phrase, comme la valeur trouvée au chargement dans l'original) ;
 *   - âge maximal : 8 s pour un virage (une phrase « à 40 m » dite tard ment), 30 s pour le reste. L'âge, c'est
 *     l'attente sur le téléphone (`trame.a − dire.a`, deux heures du téléphone : pas de décalage d'horloge) plus le
 *     temps depuis la réception de la trame, à l'horloge de l'autoradio ;
 *   - trois crans d'après `dire.sorte` : tout ; alertes (tout sauf les virages) ; muet (rien, virages compris) ;
 *   - les annonces de la maison sont dites ici aussi, sauf muet ou annonces coupées ;
 *   - les phrases propres à Igor (« Le téléphone ne guide plus… ») suivent l'interrupteur des annonces, pas le muet.
 */

enum class OrigineParole { Telephone, Maison, Igor, Relais }

/** Une phrase à dire maintenant. [avanceMs] : ce qu'elle a attendu sur le téléphone avant que sa trame parte. */
data class PhraseADire(val texte: String, val sorte: SortePhrase, val origine: OrigineParole, val avanceMs: Long = 0)

class Parole {
    private var premiere = true
    private var dernierId: Long? = null
    private var derniereAnnonce: String? = null

    /**
     * Une trame du téléphone, reçue à [recueA]. Rend la phrase à dire tout de suite, ou nul (déjà dite, vieille,
     * muet, virage en mode « alertes »). Une phrase écartée n'est jamais redite.
     */
    fun entend(trame: TrameGuidage, recueA: Long, maintenant: Long, mode: ModeVoix): PhraseADire? {
        val d = trame.dire
        val etaitPremiere = premiere
        premiere = false
        if (d == null || d.id == dernierId) return null
        dernierId = d.id
        if (etaitPremiere) return null
        val texte = d.texte.trim()
        if (texte.isEmpty() || !permis(d.sorte, mode)) return null
        val avance = d.a?.let { trame.a - it }?.takeIf { it > 0 } ?: 0L
        if (avance + maintenant - recueA > ageMax(d.sorte)) return null
        return PhraseADire(texte, d.sorte, OrigineParole.Telephone, avance)
    }

    /** La phrase est-elle encore bonne à dire à [maintenant] (elle a attendu derrière une autre) ? */
    fun encoreBonne(p: PhraseADire, recueA: Long, maintenant: Long): Boolean = p.avanceMs + maintenant - recueA <= ageMax(p.sorte)

    /** Une annonce de la maison (son texte, reçue à [recueA]) : dite une fois, si elle a moins de 30 s. */
    fun maison(texte: String, recueA: Long, maintenant: Long, mode: ModeVoix, annonces: Boolean): PhraseADire? {
        val t = texte.trim()
        val cle = "$recueA|$t"
        if (cle == derniereAnnonce) return null
        derniereAnnonce = cle
        if (t.isEmpty() || !annonces || mode == ModeVoix.MUET || maintenant - recueA > AGE_MAX_MS) return null
        return PhraseADire(t, SortePhrase.Info, OrigineParole.Maison)
    }

    /** Une phrase propre à Igor (reprise du guidage, arrivée du mode dégradé) : elle suit l'interrupteur des annonces seul. */
    fun igor(texte: String, annonces: Boolean): PhraseADire? = if (annonces && texte.isNotBlank()) PhraseADire(texte.trim(), SortePhrase.Info, OrigineParole.Igor) else null

    /** Une phrase du mode dégradé (ModeDegrade) : un virage suit les crans de la voix ; les phrases d'Igor, les annonces. */
    fun relais(p: PhraseRelais, mode: ModeVoix, annonces: Boolean): PhraseADire? = when (p.sorte) {
        SorteRelais.Virage -> PhraseADire(p.texte, SortePhrase.Virage, OrigineParole.Relais).takeIf { permis(SortePhrase.Virage, mode) }
        SorteRelais.Reprise -> igor(p.texte, annonces)
        // L'arrivée du mode dégradé est toujours dite (l'original ne regardait ni le muet ni les annonces).
        SorteRelais.Arrivee -> PhraseADire(p.texte, SortePhrase.Info, OrigineParole.Igor)
    }

    companion object {
        const val AGE_MAX_VIRAGE_MS = 8_000L
        const val AGE_MAX_MS = 30_000L

        fun ageMax(s: SortePhrase): Long = if (s == SortePhrase.Virage) AGE_MAX_VIRAGE_MS else AGE_MAX_MS

        /** Tout ; alertes : tout sauf les virages ; muet : rien. */
        fun permis(s: SortePhrase, mode: ModeVoix): Boolean = when (mode) { ModeVoix.TOUT -> true; ModeVoix.ALERTES -> s != SortePhrase.Virage; ModeVoix.MUET -> false }
    }
}
