package work.igor.commun.explorer

/**
 * Les mouvements de la caméra d'Igor Sport (croquis 164, planche D : « rien ne saute d'un coup ») :
 * [EPINGLE] un départ touché, [GROUPE] un groupe touché, [SEANCE] une séance ouverte, [PORTION] une portion ou le tracé
 * recadré, [VOLET] la fiche qui change de cran. Le retour reprend le mouvement de l'aller, à l'envers.
 */
enum class MouvementCarte(internal val dureeMs: Long, internal val vol: Boolean) {
    EPINGLE(1_000, true),
    GROUPE(900, true),
    SEANCE(900, false),
    PORTION(700, false),
    VOLET(250, false),
}

/** Une animation de la caméra : [vol] un flyTo (la caméra s'élève puis redescend), sinon un easeTo ; 0 ms : posée d'un coup. */
data class AnimationCarte(val dureeMs: Long, val vol: Boolean)

/** Les règles des transitions, sans Android (TransitionsSportTest). */
object TransitionsSport {
    /** Animations réduites (réglage d'Android) : un glissement court au lieu du vol. */
    const val REDUITE_MS = 200L
    /** Le rebond de l'épingle choisie, déjà grande (40 dp au lieu de 30, croquis 178) : ×1,15 tout de suite, posée après 150 ms. */
    const val ECHELLE_SOMMET = 1.15
    const val ECHELLE_CHOISIE = 1.0
    const val POSE_REBOND_MS = 150L
    /** Le zoom où la caméra se pose sur un départ touché de loin (les tracés se montrent dès le zoom 12). */
    const val ZOOM_DEPART = 13.0
    private const val ECRAN_MS = 300
    private const val ECRAN_REDUIT_MS = 150

    /** L'animation de [m] ; [reduites] : les vols deviennent un easeTo de 200 ms, le volet (posé d'un coup) ne glisse plus. */
    fun de(m: MouvementCarte, reduites: Boolean): AnimationCarte = when {
        !reduites -> AnimationCarte(m.dureeMs, m.vol)
        m == MouvementCarte.VOLET -> AnimationCarte(0, false)
        else -> AnimationCarte(minOf(REDUITE_MS, m.dureeMs), false)
    }

    /** Les changements d'écran (onglets, séance) : fondu et glissement de 300 ms ; réduites, un fondu court seul. */
    fun dureeEcranMs(reduites: Boolean): Int = if (reduites) ECRAN_REDUIT_MS else ECRAN_MS
    fun glisseEcran(reduites: Boolean): Boolean = !reduites

    /**
     * Le rebond de l'épingle touchée, en étapes (l'instant en ms après le doigt, l'échelle) : « icon-size » est une
     * propriété de mise en page, la changer à chaque image refaisait toutes les tuiles d'épingles (saccades) ; deux poses
     * suffisent. Animations réduites : posée, sans rebond.
     */
    fun etapesRebond(reduites: Boolean): List<Pair<Long, Double>> =
        if (reduites) listOf(0L to ECHELLE_CHOISIE) else listOf(0L to ECHELLE_SOMMET, POSE_REBOND_MS to ECHELLE_CHOISIE)

    /**
     * Le zoom où voler pour un groupe touché au [zoom] de la carte : celui où il se sépare ([expansion], s'il est connu et
     * rapproche), sinon deux crans de plus, au plus [max] (là où les groupes se défont), jamais en arrière.
     */
    fun zoomGroupe(zoom: Double, expansion: Double?, max: Double): Double =
        expansion?.takeIf { it > zoom } ?: maxOf(zoom, minOf(zoom + 2, max))

    /** Le zoom où se poser sur un départ touché : assez près pour voir son tracé, sans reculer. */
    fun zoomDepart(zoom: Double): Double = maxOf(zoom, ZOOM_DEPART)
}
