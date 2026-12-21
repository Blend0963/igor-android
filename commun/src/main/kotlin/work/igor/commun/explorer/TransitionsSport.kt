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
    /** Le rebond de l'épingle touchée : ×1,3 au sommet, puis posée à ×1,15. */
    const val REBOND_MS = 250L
    const val SOMMET_REBOND_MS = 100L
    const val ECHELLE_SOMMET = 1.3
    const val ECHELLE_CHOISIE = 1.15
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

    /** L'échelle de l'épingle touchée [tMs] après le doigt : monte vite à ×1,3, redescend se poser à ×1,15. */
    fun rebond(tMs: Long): Double {
        if (tMs <= 0) return 1.0
        if (tMs >= REBOND_MS) return ECHELLE_CHOISIE
        return if (tMs <= SOMMET_REBOND_MS) {
            val f = tMs.toDouble() / SOMMET_REBOND_MS
            1.0 + (ECHELLE_SOMMET - 1.0) * (1 - (1 - f) * (1 - f)) // ralentit en arrivant au sommet
        } else {
            val f = (tMs - SOMMET_REBOND_MS).toDouble() / (REBOND_MS - SOMMET_REBOND_MS)
            ECHELLE_SOMMET + (ECHELLE_CHOISIE - ECHELLE_SOMMET) * f * f * (3 - 2 * f)
        }
    }

    /**
     * Le zoom où voler pour un groupe touché au [zoom] de la carte : celui où il se sépare ([expansion], s'il est connu et
     * rapproche), sinon deux crans de plus, au plus [max] (là où les groupes se défont), jamais en arrière.
     */
    fun zoomGroupe(zoom: Double, expansion: Double?, max: Double): Double =
        expansion?.takeIf { it > zoom } ?: maxOf(zoom, minOf(zoom + 2, max))

    /** Le zoom où se poser sur un départ touché : assez près pour voir son tracé, sans reculer. */
    fun zoomDepart(zoom: Double): Double = maxOf(zoom, ZOOM_DEPART)
}
