package work.igor.commun.guidage

import kotlin.math.max

/*
 * La fenêtre d'une jonction (croquis 86 et 88, architecture/2026-12-10-orchestration-ecrans-voiture.md § 3) : quelles
 * manœuvres méritent une vue de jonction, à partir de quand et jusqu'à quand. Le téléphone la calcule une seule fois ;
 * elle sert à la fois à la trame (la vue de jonction de l'autoradio) et à la caméra de la carte du téléphone (le zoom
 * 2D) : les deux écrans entrent et sortent dans le même battement. Pur : ni Android, ni horloge (l'heure est donnée).
 */

/** Ce que la fenêtre sait d'une manœuvre de l'itinéraire. */
enum class GenreManoeuvre {
    ROND_POINT,
    /** Sortie (bretelle), d'autoroute ou de voie rapide. */
    SORTIE,
    /** Fourche, bifurcation d'autoroute, séparation de voies. */
    FOURCHE,
    ECHANGEUR,
    /** Insertion sur une autoroute. */
    INSERTION,
    /** Un virage à un carrefour (ou une patte d'oie). */
    CARREFOUR,
    /** Un virage à un carrefour, avec les voies à prendre connues. */
    PRESELECTION,
    DEMI_TOUR,
    TOUT_DROIT,
    DEPART,
    ARRIVEE,
    AUTRE,
}

/**
 * Une manœuvre vue par la fenêtre : [a] mètres depuis le départ (le nez d'une sortie, l'entrée d'un anneau),
 * [branches] le nombre de branches du carrefour s'il est connu, [ecartBranches] le plus petit angle entre deux
 * branches (degrés) s'il est connu, [anneau] la longueur parcourue dans la jonction après [a] (l'anneau d'un rond-point).
 */
data class ManoeuvreVue(
    val a: Double,
    val genre: GenreManoeuvre,
    val branches: Int? = null,
    val ecartBranches: Double? = null,
    val anneau: Double = 0.0,
)

/** La sorte de fenêtre : elle dit quand elle s'ouvre et se ferme, et comment chaque écran la rend. */
enum class SorteJonction {
    /** Sortie, fourche, échangeur : 12 s avant le nez ; perspective sur l'autoradio, zoom cadré (14,5 à 17,5) sur le téléphone. */
    AUTOROUTE,
    /** Plan de dessus sur l'autoradio, zoom cadré (15 à 17,5) sur le téléphone. */
    ROND_POINT,
    /** 5 branches ou plus, deux branches à moins de 35°, deux manœuvres à moins de 80 m : comme le rond-point. */
    CARREFOUR_COMPLIQUE,
    /** Présélection, insertion, demi-tour : la vue en perspective de l'autoradio comme avant, sans zoom du téléphone. */
    AUTORADIO_SEUL;

    /** Le téléphone zoome (la carte passe en 2D sur la jonction). */
    val zoom: Boolean get() = this != AUTORADIO_SEUL
    /** L'autoradio dessine la jonction vue de dessus (sinon, en perspective). */
    val planDessus: Boolean get() = this == ROND_POINT || this == CARREFOUR_COMPLIQUE
}

/** La fenêtre ouverte : la manœuvre, sa sorte, [m] la distance à son point (négative une fois passé), [enchainee] : prise sans revenir en 3D. */
data class JonctionOuverte(val manoeuvre: ManoeuvreVue, val sorte: SorteJonction, val m: Double, val enchainee: Boolean = false)

object FenetreJonction {
    /** Autoroute : la bascule 12 s avant le nez, entre 250 et 500 m. */
    const val AUTOROUTE_S = 12.0
    const val AUTOROUTE_MIN_M = 250.0
    const val AUTOROUTE_MAX_M = 500.0
    /** Rond-point et carrefour : 150 m jusqu'à 30 km/h, + 25 m par 10 km/h, 250 m au plus. */
    const val VILLE_MIN_M = 150.0
    const val VILLE_MAX_M = 250.0
    /** Le retour : 40 m après le nez ou la sortie de l'anneau (ou 5 s après le nez, sur l'autoroute). */
    const val APRES_M = 40.0
    const val APRES_AUTOROUTE_MS = 5_000L
    /** La manœuvre suivante à moins de 300 m : on enchaîne sans revenir. */
    const val ENCHAINEMENT_M = 300.0
    /** Deux manœuvres à moins de 80 m : un carrefour compliqué. */
    const val RAPPROCHEES_M = 80.0
    const val ECART_MAX = 35.0
    const val BRANCHES_MIN = 5
    /** La longueur d'un anneau quand on ne la connaît pas (le rond-point se tient jusqu'à sa sortie). */
    const val ANNEAU_M = 50.0

    /** La révélation d'avant (gpsJunctionReveal), gardée pour ce que seul l'autoradio montre (présélection…). */
    fun revelationAutoradio(vitesse: Double): Double = if (vitesse <= 14) 150.0 else if (vitesse <= 25) 250.0 else 600.0

    /**
     * La sorte de fenêtre de [m], ou null : elle ne déclenche jamais (tout droit, virage simple, arrivée…).
     * [voisines] : les autres manœuvres de l'itinéraire (pour « deux manœuvres à moins de 80 m »).
     */
    fun sorte(m: ManoeuvreVue, voisines: List<ManoeuvreVue> = emptyList()): SorteJonction? = when (m.genre) {
        GenreManoeuvre.ROND_POINT -> SorteJonction.ROND_POINT
        GenreManoeuvre.SORTIE, GenreManoeuvre.FOURCHE, GenreManoeuvre.ECHANGEUR -> SorteJonction.AUTOROUTE
        GenreManoeuvre.CARREFOUR, GenreManoeuvre.PRESELECTION -> when {
            complique(m, voisines) -> SorteJonction.CARREFOUR_COMPLIQUE
            m.genre == GenreManoeuvre.PRESELECTION -> SorteJonction.AUTORADIO_SEUL
            else -> null
        }
        GenreManoeuvre.INSERTION, GenreManoeuvre.DEMI_TOUR -> SorteJonction.AUTORADIO_SEUL
        GenreManoeuvre.TOUT_DROIT, GenreManoeuvre.DEPART, GenreManoeuvre.ARRIVEE, GenreManoeuvre.AUTRE -> null
    }

    private val COMPTENT = setOf(GenreManoeuvre.TOUT_DROIT, GenreManoeuvre.DEPART, GenreManoeuvre.ARRIVEE, GenreManoeuvre.AUTRE)

    private fun complique(m: ManoeuvreVue, voisines: List<ManoeuvreVue>): Boolean =
        (m.branches ?: 0) >= BRANCHES_MIN ||
            (m.ecartBranches?.let { it < ECART_MAX } ?: false) ||
            voisines.any { it !== m && it != m && it.genre !in COMPTENT && kotlin.math.abs(it.a - m.a) < RAPPROCHEES_M }

    /** À combien de mètres du point la fenêtre s'ouvre, à [vitesse] m/s. */
    fun debut(sorte: SorteJonction, vitesse: Double): Double {
        val v = max(0.0, vitesse)
        return when (sorte) {
            SorteJonction.AUTOROUTE -> (v * AUTOROUTE_S).coerceIn(AUTOROUTE_MIN_M, AUTOROUTE_MAX_M)
            SorteJonction.ROND_POINT, SorteJonction.CARREFOUR_COMPLIQUE -> (VILLE_MIN_M + max(0.0, v * 3.6 - 30) * 2.5).coerceAtMost(VILLE_MAX_M)
            SorteJonction.AUTORADIO_SEUL -> revelationAutoradio(v)
        }
    }

    /** Où (mètres depuis le départ) la fenêtre de [m] se ferme : 40 m après le nez, ou après la sortie de l'anneau. */
    fun fin(m: ManoeuvreVue): Double = m.a + m.anneau + APRES_M
}

/**
 * Le suivi de la fenêtre, relevé après relevé : une fenêtre ouverte reste ouverte jusqu'à sa fin (même si l'on ralentit
 * et que la portée rétrécit) ; à sa fin, si la manœuvre suivante est à moins de [FenetreJonction.ENCHAINEMENT_M] et
 * mérite aussi une fenêtre, on y passe directement ([JonctionOuverte.enchainee]). Hors itinéraire ou sans guidage :
 * [oublie]. Une seule instance par guidage, nourrie par le moteur ; la trame et la caméra lisent ce qu'elle rend.
 */
class SuiviJonction {
    private var tenue: ManoeuvreVue? = null
    private var sorteTenue: SorteJonction? = null
    private var enchainee = false
    private var nezPasseA: Long? = null
    private var liste: List<ManoeuvreVue>? = null

    /** La fenêtre ouverte, s'il y en a une : [manoeuvres] dans l'ordre, [a] les mètres parcourus, [vitesse] en m/s. */
    fun avance(manoeuvres: List<ManoeuvreVue>, a: Double, vitesse: Double, maintenant: Long): JonctionOuverte? {
        if (liste !== manoeuvres) {
            // Un nouvel itinéraire (recalcul) : la fenêtre tenue n'est gardée que si la même manœuvre y est encore.
            val t = tenue
            liste = manoeuvres
            if (t != null) {
                val meme = manoeuvres.firstOrNull { kotlin.math.abs(it.a - t.a) < 15 }
                if (meme == null) oublieTenue() else tenue = meme
            }
        }
        var t = tenue
        if (t != null) {
            if (a >= t.a && nezPasseA == null) nezPasseA = maintenant
            val finie = a >= FenetreJonction.fin(t) ||
                (sorteTenue == SorteJonction.AUTOROUTE && nezPasseA?.let { maintenant - it >= FenetreJonction.APRES_AUTOROUTE_MS } == true)
            if (finie) {
                val i = manoeuvres.indexOfFirst { it.a > t!!.a }
                val suivante = if (i >= 0) manoeuvres.drop(i).firstOrNull { FenetreJonction.sorte(it, manoeuvres) != null || it.genre !in PASSAGES } else null
                val sorte = suivante?.let { FenetreJonction.sorte(it, manoeuvres) }
                oublieTenue()
                if (suivante != null && sorte != null && suivante.a - t.a < FenetreJonction.ENCHAINEMENT_M && a < FenetreJonction.fin(suivante)) {
                    tiens(suivante, sorte, enchaine = true)
                }
            }
            t = tenue
        }
        if (t == null) {
            // La prochaine manœuvre (pas une plus loin : on ne zoome pas par-dessus un virage qui vient avant).
            val prochaine = manoeuvres.firstOrNull { it.a + it.anneau > a && it.genre !in PASSAGES } ?: return null
            val sorte = FenetreJonction.sorte(prochaine, manoeuvres) ?: return null
            if (prochaine.a - a > FenetreJonction.debut(sorte, vitesse)) return null
            tiens(prochaine, sorte, enchaine = false)
            if (a >= prochaine.a) nezPasseA = maintenant
            t = prochaine
        }
        return JonctionOuverte(t, sorteTenue!!, t.a - a, enchainee)
    }

    /** Hors itinéraire, guidage arrêté : plus de fenêtre (le prochain relevé sur l'itinéraire la rouvrira si elle est encore à venir). */
    fun oublie() { oublieTenue(); liste = null }

    private fun tiens(m: ManoeuvreVue, s: SorteJonction, enchaine: Boolean) { tenue = m; sorteTenue = s; enchainee = enchaine; nezPasseA = null }
    private fun oublieTenue() { tenue = null; sorteTenue = null; enchainee = false; nezPasseA = null }

    private companion object {
        /** Ce qui ne compte pas comme « la prochaine manœuvre » (le départ, un « tout droit » sur la même route). */
        val PASSAGES = setOf(GenreManoeuvre.DEPART, GenreManoeuvre.TOUT_DROIT)
    }
}
