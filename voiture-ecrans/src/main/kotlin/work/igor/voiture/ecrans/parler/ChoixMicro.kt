package work.igor.voiture.ecrans.parler

/*
 * Réglages → Igor → « Micro de Parler à Igor » (décision du 6 décembre 2026) : sur l'autoradio, `MediaRecorder` rendait une
 * crête nulle sur MIC et VR pendant qu'on parlait, alors que les autres applications entendaient. Faute de pouvoir essayer
 * sur place, la source et la méthode se choisissent dans un réglage. Sans Android ici : les numéros sont ceux
 * d'`EssaiMicro` (ceux de `MediaRecorder.AudioSource`).
 */

/** La source du micro. [mot] : ce que la mémoire de l'autoradio garde ; [numero] : null pour l'automatique. */
enum class SourceMicro(val mot: String, val nom: String, val numero: Int?) {
    Automatique("auto", "Automatique", null),
    Mic("mic", "Micro (MIC)", EssaiMicro.MIC),
    Vr("vr", "Reconnaissance vocale (VR)", EssaiMicro.VOICE_RECOGNITION),
    Vc("vc", "Micro des appels (VC)", EssaiMicro.VOICE_COMMUNICATION),
    Cam("cam", "Caméra (CAMCORDER)", EssaiMicro.CAMCORDER),
    Defaut("defaut", "Par défaut (DEFAULT)", EssaiMicro.DEFAULT),
    Brut("brut", "Brut (UNPROCESSED)", EssaiMicro.UNPROCESSED);

    companion object {
        /** Inconnu ou absent : automatique. */
        fun de(mot: String?): SourceMicro = entries.firstOrNull { it.mot == mot } ?: Automatique
    }
}

/** La façon de lire le micro : `AudioRecord` (PCM brut, écrit en WAV) ou `MediaRecorder` (AAC). */
enum class MethodeMicro(val mot: String, val nom: String, val detail: String) {
    Automatique("auto", "Automatique", "AudioRecord d'abord ; MediaRecorder s'il ne s'ouvre pas"),
    AudioRecord("ar", "AudioRecord", "le son brut, envoyé en WAV"),
    MediaRecorder("mr", "MediaRecorder", "l'ancienne méthode, envoyée en AAC");

    companion object {
        fun de(mot: String?): MethodeMicro = entries.firstOrNull { it.mot == mot } ?: Automatique
    }
}

data class ReglageMicro(val source: SourceMicro = SourceMicro.Automatique, val methode: MethodeMicro = MethodeMicro.Automatique)

object ChoixMicro {
    /** L'ordre automatique ; une source muette est remplacée par la suivante. */
    val AUTOMATIQUE = listOf(EssaiMicro.MIC, EssaiMicro.VOICE_RECOGNITION, EssaiMicro.VOICE_COMMUNICATION, EssaiMicro.CAMCORDER, EssaiMicro.DEFAULT)

    const val AIDE = "Si Igor ne vous entend pas, essayez une autre source, puis touchez Parler à Igor."

    /** Les sources à essayer : la choisie seule en premier, puis le reste de l'automatique, pour ne jamais rester sans micro. */
    fun sources(s: SourceMicro): List<Int> = s.numero?.let { n -> listOf(n) + (AUTOMATIQUE - n) } ?: AUTOMATIQUE

    /** Les méthodes à essayer : la choisie (AudioRecord en automatique), puis l'autre si elle ne s'ouvre pas. */
    fun lecteurs(m: MethodeMicro): List<Lecteur> =
        if (m == MethodeMicro.MediaRecorder) listOf(Lecteur.MediaRecorder, Lecteur.AudioRecord) else listOf(Lecteur.AudioRecord, Lecteur.MediaRecorder)

    /**
     * Le réglage lu dans la mémoire : [source] et [methode] (les mots gardés), et [ancienAppel], l'ancien interrupteur
     * « micro des appels » ("1" : allumé), qui devient VC tant que la source n'a pas été choisie.
     */
    fun reglage(source: String?, methode: String?, ancienAppel: String?): ReglageMicro {
        val s = if (source == null && ancienAppel == "1") SourceMicro.Vc else SourceMicro.de(source)
        return ReglageMicro(s, MethodeMicro.de(methode))
    }

    // Les clés de la mémoire de l'autoradio.
    const val CLE_SOURCE = "micro.source"
    const val CLE_METHODE = "micro.methode"
    /** L'ancien interrupteur « Parler à Igor : micro des appels » ("1" : allumé), remplacé par [CLE_SOURCE]. */
    const val CLE_ANCIEN_APPEL = "micro.appel"

    /** Le réglage gardé ; l'ancien interrupteur est migré une fois (allumé : VC), puis effacé. */
    fun lit(lit: (String) -> String?, ecrit: (String, String?) -> Unit): ReglageMicro {
        val ancien = lit(CLE_ANCIEN_APPEL)
        val r = reglage(lit(CLE_SOURCE), lit(CLE_METHODE), ancien)
        if (ancien != null) {
            if (ancien == "1" && lit(CLE_SOURCE) == null) ecrit(CLE_SOURCE, r.source.mot)
            ecrit(CLE_ANCIEN_APPEL, null)
        }
        return r
    }

    /** Le réglage choisi, gardé ; l'ancien interrupteur ne revient jamais. */
    fun garde(r: ReglageMicro, ecrit: (String, String?) -> Unit) {
        ecrit(CLE_SOURCE, r.source.mot)
        ecrit(CLE_METHODE, r.methode.mot)
        ecrit(CLE_ANCIEN_APPEL, null)
    }
}
