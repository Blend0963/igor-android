package work.igor.commun.musique

import work.igor.commun.MessagesWire
import java.text.Normalizer

/**
 * La phrase dite d'après ce qui joue (les métadonnées du lecteur), miroir de `musique/phrase.ts` du cœur :
 * « C'est {titre}, de {artiste}. ». Le titre perd sa fin « (Remastered 2011) », « - Radio Edit », « [Live] » et son
 * « (feat. X) » ; ni caractère de contrôle, ni invisible, ni guillemets (c'est du style voix) ; titre 120 caractères au
 * plus, artiste 80. Sans titre ou sans artiste : null (rien à dire, l'appareil écoute alors).
 */
object PhraseMusique {
    const val TITRE_MAX = 120
    const val ARTISTE_MAX = 80

    /** Les mots qui font d'une parenthèse finale une simple mention de version. */
    private val VERSIONS = setOf("version", "versions", "edit", "edition", "mix", "mixed", "remix", "live", "mono", "stereo", "deluxe", "bonus")
    private val FEAT = setOf("feat", "ft", "featuring")
    private val GUILLEMETS = Regex("[\"«»“”„‟]")

    fun de(titre: String?, artiste: String?): String? = de(titre, listOfNotNull(artiste))

    /**
     * Ce que le lecteur montrait au moment de la question (conception, § 4) : accepté seulement s'il jouait, avec un
     * titre ET un artiste, et si le titre n'est pas le nom de la source (une station de radio qui y met son nom).
     */
    fun deCeQuiJoue(source: String?, titre: String?, artiste: String?, joue: Boolean): String? {
        if (!joue || titre.isNullOrBlank() || artiste.isNullOrBlank()) return null
        if (source != null && mots(source) == mots(titre)) return null
        return de(titre, artiste)
    }

    /** Deux artistes donnent « A et B » ; au-delà, seuls les deux premiers sont gardés. */
    fun de(titre: String?, artistes: List<String>): String? {
        val t = titre(titre ?: return null) ?: return null
        val a = artistes.map { propre(it).take(ARTISTE_MAX).trim() }.filter { it.isNotEmpty() }.take(2)
        if (a.isEmpty()) return null
        return "C'est $t, de ${a.joinToString(" et ")}."
    }

    /** Le titre nettoyé ; null s'il ne reste rien. */
    fun titre(brut: String): String? {
        var t = propre(brut)
        do {
            val avant = t
            t = sansQueue(t)
        } while (t != avant)
        return t.take(TITRE_MAX).trim().takeIf { it.isNotEmpty() }
    }

    /** Retire une parenthèse, un crochet ou un « - … » final de version, ou un « (feat. X) » n'importe où. */
    private fun sansQueue(t: String): String {
        Regex("\\s*[(\\[]([^()\\[\\]]*)[)\\]]").findAll(t).firstOrNull { mots(it.groupValues[1]).firstOrNull() in FEAT }?.let {
            return (t.removeRange(it.range)).replace(Regex("\\s+"), " ").trim()
        }
        if (t.endsWith(")") || t.endsWith("]")) {
            val ouvre = t.lastIndexOf(if (t.endsWith(")")) '(' else '[')
            if (ouvre >= 0 && version(t.substring(ouvre + 1, t.length - 1))) return t.substring(0, ouvre).trim()
        }
        val tiret = t.lastIndexOf(" - ")
        if (tiret >= 0 && version(t.substring(tiret + 3))) return t.substring(0, tiret).trim()
        return t
    }

    private fun version(dedans: String): Boolean = mots(dedans).let { m -> m.any { it in VERSIONS || it.startsWith("remaster") } || m.firstOrNull() in FEAT }

    private fun mots(s: String): List<String> =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

    /** Sans contrôle, sans invisible ni marque qui retourne le texte, sans guillemets ; espaces resserrés. */
    private fun propre(s: String): String =
        s.replace(MessagesWire.CACHES, "").filter { !it.isISOControl() }.replace(GUILLEMETS, "").replace(Regex("\\s+"), " ").trim()
}
