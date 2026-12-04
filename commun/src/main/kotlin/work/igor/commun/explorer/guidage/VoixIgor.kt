package work.igor.commun.explorer.guidage

// La voix d'Igor pour le guidage : le site synthétise la phrase (POST /site/app/igor/tts, « audio/mpeg ») ; quand il ne
// le peut pas, ou tarde, la voix du téléphone prend la phrase : le guidage ne reste jamais muet. Ici, sans Android :
// le choix gardé, ce que le site a répondu, quand réessayer, le petit cache des phrases, ce que l'onglet « Voix » écrit.

/** Qui doit parler (onglet « Voix »), gardé d'une fois sur l'autre. */
enum class ChoixVoix(val cle: String, val nom: String, val detail: String) {
    IGOR("igor", "Voix d'Igor", "celle de la maison ; le téléphone prend le relais si elle manque"),
    TELEPHONE("telephone", "Voix du téléphone", "la synthèse vocale d'Android, sans le site"),
    ;

    companion object {
        /** Sans choix gardé (ou illisible) : la voix d'Igor. */
        fun lis(cle: String?): ChoixVoix = entries.firstOrNull { it.cle == cle } ?: IGOR
    }
}

/** Pourquoi la voix d'Igor n'a pas donné la phrase. */
enum class RefusVoix {
    /** 404 : le site est plus ancien que la route de la voix. */
    SITE_ANCIEN,
    /** 503 « tts unavailable » : aucune voix n'est réglée dans Igor. */
    SANS_VOIX,
    /** 403 (ou appareil non reconnu) : ce téléphone n'y a pas droit. */
    INTERDIT,
    /** 429 : trop de phrases demandées. */
    TROP,
    /** 502, une autre réponse, un son illisible : la voix d'Igor est en panne. */
    PANNE,
    /** 400 : cette phrase-là est refusée (trop longue, vide) ; les autres ne le seront pas. */
    PHRASE,
    /** Le site n'a pas été joint. */
    RESEAU,
    /** Le site a mis trop longtemps (le guidage n'attend pas). */
    LENTE,
}

/** Ce que le site a rendu pour une phrase : le MP3, ou pourquoi il n'y en a pas. */
sealed interface Synthese {
    class Audio(val mp3: ByteArray) : Synthese
    data class Refus(val raison: RefusVoix) : Synthese
}

/**
 * Quand redemander la voix d'Igor après un refus : pas avant la fin de la session après un 404, un 503 ou un 403 (rien
 * ne changera tout seul), dix minutes après une erreur de réseau, deux après une réponse trop lente, une après une
 * panne ou un « trop de demandes ». Une phrase rendue efface tout. [oublie] : l'utilisateur choisit de nouveau
 * « Voix d'Igor » (il vient peut-être de la régler) : on réessaie.
 */
class RepliVoix(private val horloge: () -> Long) {
    /** Le dernier refus qui fait parler le téléphone, tant qu'il dure ; null quand la voix d'Igor est essayée. */
    var raison: RefusVoix? = null
        private set
    private var jusqua = 0L

    /** La voix d'Igor peut-elle être demandée maintenant ? */
    fun igorPossible(): Boolean {
        if (raison != null && horloge() >= jusqua) raison = null
        return raison == null
    }

    fun note(refus: RefusVoix) {
        val duree = when (refus) {
            RefusVoix.SITE_ANCIEN, RefusVoix.SANS_VOIX, RefusVoix.INTERDIT -> Long.MAX_VALUE
            RefusVoix.RESEAU -> RESEAU_MS
            RefusVoix.LENTE -> LENTE_MS
            RefusVoix.TROP, RefusVoix.PANNE -> PANNE_MS
            // Cette phrase seulement : la suivante est demandée.
            RefusVoix.PHRASE -> return
        }
        val t = horloge()
        val fin = if (duree == Long.MAX_VALUE) Long.MAX_VALUE else t + duree
        // Un refus pour la session n'est pas raccourci par un refus passager venu après (une réponse en retard).
        if (raison != null && t < jusqua && jusqua > fin) return
        raison = refus; jusqua = fin
    }

    /** Une phrase rendue par le site : la voix d'Igor marche. */
    fun reussi() { raison = null; jusqua = 0 }

    fun oublie() = reussi()

    companion object {
        const val RESEAU_MS = 10 * 60_000L
        const val LENTE_MS = 2 * 60_000L
        const val PANNE_MS = 60_000L
    }
}

/**
 * Les phrases déjà synthétisées (« Tournez à droite », « Nouvel itinéraire »…), en mémoire : au plus [maxPhrases]
 * phrases et [maxOctets] octets ; la moins récemment dite s'en va la première. Un son plus gros que le cache n'est pas gardé.
 */
class CacheVoix(private val maxPhrases: Int = 48, private val maxOctets: Int = 3 * 1024 * 1024) {
    private val sons = LinkedHashMap<String, ByteArray>(16, 0.75f, true)
    var octets = 0
        private set
    val taille: Int get() = sons.size

    @Synchronized fun lis(phrase: String): ByteArray? = sons[phrase]

    @Synchronized fun garde(phrase: String, mp3: ByteArray) {
        if (mp3.isEmpty() || mp3.size > maxOctets) return
        sons.remove(phrase)?.let { octets -= it.size }
        sons[phrase] = mp3; octets += mp3.size
        val it = sons.entries.iterator()
        while ((sons.size > maxPhrases || octets > maxOctets) && it.hasNext()) {
            val vieux = it.next()
            if (vieux.key == phrase) continue
            octets -= vieux.value.size; it.remove()
        }
    }
}

object VoixIgor {
    /** Ce que le site accepte (/site/app/igor/tts). */
    const val TEXTE_MAX = 600
    /** Un son plus gros n'est pas une phrase de guidage. */
    const val MP3_MAX = 2 * 1024 * 1024
    /** Le guidage n'attend pas le site plus longtemps : au-delà, le téléphone dit la phrase. */
    const val ATTENTE_MS = 2_500L
    /** Une phrase qui attend son tour depuis plus longtemps est abandonnée (le virage est passé). */
    const val PERIMEE_MS = 6_000L

    /** La phrase telle qu'on la demande au site ; null : vide, ou trop longue pour lui (le téléphone la dira). */
    fun texte(phrase: String): String? = phrase.trim().takeIf { it.isNotEmpty() && it.length <= TEXTE_MAX }

    /** Ce que la réponse du site veut dire (hors 200). */
    fun refus(statut: Int): RefusVoix = when (statut) {
        404 -> RefusVoix.SITE_ANCIEN
        503 -> RefusVoix.SANS_VOIX
        401, 403 -> RefusVoix.INTERDIT
        429 -> RefusVoix.TROP
        400, 413 -> RefusVoix.PHRASE
        else -> RefusVoix.PANNE
    }

    /** Qui parle, pour l'onglet « Voix » : la voix choisie, ou celle du téléphone et pourquoi. */
    fun quiParle(choix: ChoixVoix, refus: RefusVoix?): String = when {
        choix == ChoixVoix.TELEPHONE -> "Voix du téléphone"
        refus == null || refus == RefusVoix.PHRASE -> "Voix d'Igor"
        else -> "Voix du téléphone (${pourquoi(refus)})"
    }

    private fun pourquoi(r: RefusVoix): String = when (r) {
        RefusVoix.SANS_VOIX -> "Igor n'a pas de voix réglée"
        RefusVoix.SITE_ANCIEN -> "mettez Igor à jour pour avoir sa voix"
        RefusVoix.INTERDIT -> "ce téléphone n'a pas droit à la voix d'Igor"
        RefusVoix.RESEAU -> "le site d'Igor ne répond pas, nouvel essai dans dix minutes"
        RefusVoix.LENTE -> "la voix d'Igor tarde, nouvel essai dans deux minutes"
        RefusVoix.TROP -> "trop de phrases demandées à Igor, nouvel essai dans une minute"
        RefusVoix.PANNE, RefusVoix.PHRASE -> "la voix d'Igor est en panne, nouvel essai dans une minute"
    }
}
