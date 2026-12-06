package work.igor.voiture.ecrans.parler

import kotlin.math.abs
import kotlin.math.sqrt

/*
 * L'essai du micro de l'autoradio (Réglages → Igor → Tester le micro), ce qui s'en calcule et s'en écrit sans Android :
 * la crête et la moyenne d'un tampon, le classement, les cases du tableau, et le petit diagnostic de « Parler à Igor ».
 * Le téléphone (EssaiMicroAutoradio) ouvre les micros ; les écrans montrent ce qu'il a trouvé ([EssaiMicroVu]).
 */

/** Qui a lu le micro : `AudioRecord` (PCM 16 bits brut) ou `MediaRecorder` (le chemin de « Parler à Igor »). */
enum class Lecteur { AudioRecord, MediaRecorder }

/** Ce qu'une crête (0 à 32 767) dit d'une source. */
enum class Classe(val mot: String) { Muet("muet"), TresFaible("très faible"), Faible("faible"), Bon("bon") }

/**
 * Un essai : [source] (`MediaRecorder.AudioSource`), [frequence] en Hz, [refus] (raison courte) ou la [crete] et la
 * [moyenne] quadratique (null : non mesurée), [muetParAndroid] : `isClientSilenced` (Android 10 et plus).
 */
data class LigneEssaiMicro(
    val source: Int, val frequence: Int, val lecteur: Lecteur, val refus: String? = null, val crete: Int? = null, val moyenne: Int? = null,
    val muetParAndroid: Boolean = false,
)

/** L'essai vu par la page : [appareil] en tête, les lignes faites, [autres] enregistrements actifs vus par Android. */
data class EssaiMicroVu(val enCours: Boolean, val appareil: String, val lignes: List<LigneEssaiMicro>, val autres: Int? = null)

/** La crête et la moyenne quadratique de tampons PCM 16 bits, ajoutés au fil de la lecture. */
class MesureTampon {
    var crete = 0
        private set
    var echantillons = 0
        private set
    private var carres = 0.0

    fun ajoute(tampon: ShortArray, n: Int) {
        for (i in 0 until n.coerceIn(0, tampon.size)) {
            val v = abs(tampon[i].toInt()).coerceAtMost(32_767)
            if (v > crete) crete = v
            carres += v.toDouble() * v
        }
        echantillons += n.coerceIn(0, tampon.size)
    }

    val moyenne: Int get() = if (echantillons == 0) 0 else Math.round(sqrt(carres / echantillons)).toInt()
}

object EssaiMicro {
    // Les numéros de `MediaRecorder.AudioSource` (sans Android ici).
    const val DEFAULT = 0
    const val MIC = 1
    const val CAMCORDER = 5
    const val VOICE_RECOGNITION = 6
    const val VOICE_COMMUNICATION = 7
    const val UNPROCESSED = 9

    /** Les sources essayées, dans cet ordre. */
    val SOURCES = listOf(DEFAULT, MIC, VOICE_RECOGNITION, VOICE_COMMUNICATION, CAMCORDER, UNPROCESSED)
    /** Les fréquences essayées pour chacune. */
    val FREQUENCES = listOf(16_000, 48_000)

    /** Sous cette crête, une source est dite muette (aussi `Micro.MUET_MAX`, qui la fait remplacer). */
    const val MUET_MAX = 40
    /** Sous cette crête, la jauge de « Parler à Igor » ne bouge pas ([EcouteMicro.echelle]). */
    const val JAUGE_MIN = 250
    const val BON_MIN = 1_000

    private const val VIDE = "–"

    fun classe(crete: Int): Classe = when {
        crete < MUET_MAX -> Classe.Muet
        crete < JAUGE_MIN -> Classe.TresFaible
        crete < BON_MIN -> Classe.Faible
        else -> Classe.Bon
    }

    fun nom(source: Int): String = when (source) {
        DEFAULT -> "DEFAULT"
        MIC -> "MIC"
        CAMCORDER -> "CAMCORDER"
        VOICE_RECOGNITION -> "VOICE_RECOGNITION"
        VOICE_COMMUNICATION -> "VOICE_COMMUNICATION"
        UNPROCESSED -> "UNPROCESSED"
        else -> "source $source"
    }

    fun court(source: Int): String = when (source) {
        DEFAULT -> "DEF"
        MIC -> "MIC"
        CAMCORDER -> "CAM"
        VOICE_RECOGNITION -> "VR"
        VOICE_COMMUNICATION -> "VC"
        UNPROCESSED -> "UNP"
        else -> "$source"
    }

    /** 16 000 → « 16 kHz » ; 44 100 → « 44,1 kHz ». */
    fun kHz(hz: Int): String = if (hz % 1000 == 0) "${hz / 1000} kHz" else String.format(java.util.Locale.FRANCE, "%.1f kHz", hz / 1000.0)

    fun lecture(l: LigneEssaiMicro): String = "${l.lecteur.name} ${l.frequence / 1000} kHz"

    /** Les cinq cases d'une ligne : source, lecture, crête, moyenne, ce qu'il en est. */
    fun cellules(l: LigneEssaiMicro): List<String> {
        if (l.refus != null) return listOf(nom(l.source), lecture(l), VIDE, VIDE, "refusé (${l.refus})")
        val note = listOfNotNull(l.crete?.let { classe(it).mot }, "rendu muet par Android".takeIf { l.muetParAndroid }).joinToString(" · ")
        return listOf(nom(l.source), lecture(l), l.crete?.toString() ?: VIDE, l.moyenne?.toString() ?: VIDE, note)
    }

    /** Le plus fort des essais qui entendent (ni refusés, ni rendus muets, au-dessus du muet) ; null : aucun. */
    fun meilleur(lignes: List<LigneEssaiMicro>): LigneEssaiMicro? =
        lignes.filter { it.refus == null && !it.muetParAndroid && (it.crete ?: 0) >= MUET_MAX }.maxByOrNull { it.crete ?: 0 }

    fun resume(lignes: List<LigneEssaiMicro>): String =
        meilleur(lignes)?.let { "Le plus fort : ${nom(it.source)}, ${lecture(it)} (crête ${it.crete})." } ?: "Aucune source n'entend : toutes muettes ou refusées."

    /** La raison courte d'un refus : le message de l'exception (40 signes au plus), sinon son nom. */
    fun raison(classe: String, message: String?): String = message?.trim()?.takeIf { it.isNotEmpty() }?.take(40) ?: classe

    /** Un retour négatif de `AudioRecord.read`. */
    fun erreurLecture(code: Int): String = "lecture : " + when (code) {
        -1 -> "ERROR"
        -2 -> "ERROR_BAD_VALUE"
        -3 -> "ERROR_INVALID_OPERATION"
        -6 -> "ERROR_DEAD_OBJECT"
        else -> "$code"
    }

    /** La tête du tableau : la version d'Android (la vraie, pas celle affichée), le fabricant, le modèle. */
    fun appareil(sdk: Int, fabricant: String, modele: String): String = "Android SDK $sdk · $fabricant · $modele"

    /**
     * Le diagnostic discret sous la jauge de « Parler à Igor » : la source ouverte, la crête brute (la dernière, la plus
     * forte depuis le début), le gain s'il agit, les sources refusées et leur raison. [lecteur] et [frequence] (celle
     * ouverte) : « AR · VC · 16 kHz · crête 812 · max 3020 ».
     */
    fun diagnostic(
        source: Int?, derniere: Int, plusForte: Int, gain: Double?, refusees: List<Pair<Int, String>>, lecteur: Lecteur? = null, frequence: Int? = null,
    ): String = buildList {
        if (source == null) add("aucune source") else {
            if (lecteur != null) add(if (lecteur == Lecteur.AudioRecord) "AR" else "MR")
            add(court(source))
            if (frequence != null) add(kHz(frequence))
            add("crête $derniere"); add("max $plusForte")
        }
        if (gain != null && gain > 1.0) add("gain ×" + if (gain % 1.0 == 0.0) "${gain.toInt()}" else String.format(java.util.Locale.FRANCE, "%.1f", gain))
        if (refusees.isNotEmpty()) add("refusé : " + refusees.joinToString(", ") { (s, r) -> "${court(s)} ($r)" })
    }.joinToString(" · ")
}
