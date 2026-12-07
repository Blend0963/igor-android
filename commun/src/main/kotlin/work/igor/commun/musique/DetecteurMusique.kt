package work.igor.commun.musique

import kotlin.math.roundToInt

/**
 * Un instant classé par le petit modèle local (YAMNet) : [parole] et [musique] de 0 à 1, pour la seconde écoutée qui
 * finit à [a] (ms depuis le début de l'écoute).
 */
data class SonClasse(val parole: Float, val musique: Float, val a: Long)

enum class GenreSon { Rien, Parole, Musique }

/**
 * La musique entendue seule (décision du 6 décembre 2026, croquis 83) : pendant une écoute ouverte, 2 s de musique
 * sans voix par-dessus, et Igor bascule de lui-même sur l'écoute du morceau. Une voix entendue une seule fois pendant
 * l'écoute, et il ne bascule plus : la phrase dite part comme d'habitude, même si la radio joue derrière (la question
 * « c'est quoi cette chanson ? » garde son propre chemin). Un instant ni net ni musical recommence le compte.
 * Les seuils sont des estimations ; le mode essai ([essai]) sert à les vérifier dans la voiture.
 */
class DetecteurMusique(private val dureeMs: Long = DUREE_MS) {
    /** Une voix a été entendue pendant cette écoute : plus de bascule. */
    var voixEntendue = false
        private set
    private var debut: Long? = null
    private var dernier = 0L
    private var basculee = false

    /** Le dernier instant lu (null : aucun encore). */
    var dernierSon: SonClasse? = null
        private set

    /** De 0 à 1 : où en est la musique sans voix (pour l'écran). */
    val avancee: Float
        get() = debut?.let { ((dernier - it).toFloat() / dureeMs).coerceIn(0f, 1f) } ?: 0f

    /** Lit un instant ; vrai une seule fois : la bascule sur le morceau. */
    fun lit(s: SonClasse): Boolean {
        dernierSon = s
        dernier = s.a
        when (genre(s)) {
            GenreSon.Parole -> { voixEntendue = true; debut = null }
            GenreSon.Rien -> debut = null
            GenreSon.Musique -> if (debut == null) debut = s.a - FENETRE_MS
        }
        val d = debut ?: return false
        if (basculee || voixEntendue || s.a - d < dureeMs) return false
        basculee = true
        return true
    }

    companion object {
        const val DUREE_MS = 2_000L
        /** La seconde écoutée par chaque instant (YAMNet : 0,975 s). */
        const val FENETRE_MS = 1_000L
        const val SEUIL_PAROLE = 0.5f
        const val SEUIL_MUSIQUE = 0.4f
        /** La parole doit dépasser la musique de cet écart (une chanson fait monter un peu la « parole »). */
        const val ECART_PAROLE = 0.15f

        fun genre(s: SonClasse): GenreSon = when {
            s.parole >= SEUIL_PAROLE && s.parole >= s.musique + ECART_PAROLE -> GenreSon.Parole
            s.musique >= SEUIL_MUSIQUE && s.musique > s.parole -> GenreSon.Musique
            else -> GenreSon.Rien
        }

        /** Le texte du mode essai : ce que le modèle entend, sans rien lancer. */
        fun essai(s: SonClasse): String {
            fun p(x: Float) = "${(x * 100).roundToInt()} %"
            return when (genre(s)) {
                GenreSon.Musique -> "musique ${p(s.musique)} · parole ${p(s.parole)}"
                GenreSon.Parole -> "parole ${p(s.parole)} · musique ${p(s.musique)}"
                GenreSon.Rien -> "rien de net · parole ${p(s.parole)} · musique ${p(s.musique)}"
            }
        }
    }
}

/** Les classes de YAMNet utiles ici (AudioSet, 521 classes ; `yamnet_class_map.csv`). */
object YamnetClasses {
    const val NOMBRE = 521
    const val PAROLE = 0
    const val PAROLE_ENFANT = 1
    const val CONVERSATION = 2
    const val NARRATION = 3
    const val CHANT = 24
    const val MUSIQUE = 132

    /** Les scores d'une fenêtre résumés ; null si la sortie n'est pas celle de YAMNet. */
    fun resume(scores: FloatArray, a: Long): SonClasse? {
        if (scores.size != NOMBRE) return null
        val parole = maxOf(scores[PAROLE], scores[PAROLE_ENFANT], scores[CONVERSATION], scores[NARRATION])
        val musique = maxOf(scores[MUSIQUE], scores[CHANT])
        return SonClasse(parole.coerceIn(0f, 1f), musique.coerceIn(0f, 1f), a)
    }
}
