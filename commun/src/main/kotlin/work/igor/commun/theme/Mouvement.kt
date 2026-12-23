package work.igor.commun.theme

import kotlin.math.floor

/**
 * Le mouvement d'Igor (croquis 176, validé le 22 déc.), sans Compose : quatre durées et pas plus, et les crans qu'un
 * curseur fait sentir sous le doigt. Chaque mouvement répond à un geste ou à une information que l'appareil possède.
 */
object Mouvement {
    /** Un appui : le relief s'enfonce. */
    const val APPUI_MS = 120
    /** Un changement d'état : la tuile devient du verre, l'interrupteur roule, la pastille glisse, le relief ressort. */
    const val ETAT_MS = 220
    /** Une feuille qui monte, une fenêtre qui s'ouvre. */
    const val FEUILLE_MS = 320
    /** Le bouton d'Igor qui devient la barre d'écoute. */
    const val IGOR_MS = 420
    /** Une page qui arrive par la droite (entre l'état et la feuille). */
    const val PAGE_MS = 280
    /** Sur l'autoradio, les onglets s'enchaînent par un fondu court : rien ne glisse. */
    const val FONDU_AUTO_MS = 160

    /** La durée à jouer : avec les animations réduites (réglage d'Android), tout devient un fondu court. */
    fun duree(ms: Int, reduit: Boolean): Int = if (reduit) minOf(ms, APPUI_MS) else ms

    /** Vrai si le curseur, en passant de [avant] à [apres] (de 0 à 1), a franchi un cran (tous les [pas]). */
    fun cranFranchi(avant: Float, apres: Float, pas: Float = 0.1f): Boolean {
        if (pas <= 0f || avant == apres) return false
        // Une marge d'un millième : 0,4 / 0,1 ne tombe pas juste en virgule flottante.
        fun rang(v: Float) = floor(v / pas + 0.001f).toInt()
        return rang(avant) != rang(apres)
    }

    /**
     * La pastille d'un sélecteur de [nombre] choix de même largeur, séparés de [ecart], sur [largeur] : où elle commence
     * et sa largeur quand elle est au rang [rang] (fractionnaire pendant qu'elle glisse). Jamais hors de la piste.
     */
    fun pastille(rang: Float, nombre: Int, largeur: Float, ecart: Float = 0f): Pair<Float, Float> {
        val l = (largeur - ecart * (nombre - 1)) / nombre
        return rang.coerceIn(0f, (nombre - 1).toFloat()) * (l + ecart) to l
    }

    /** Vrai si le curseur vient d'arriver à l'une de ses deux butées. */
    fun buteeAtteinte(avant: Float, apres: Float): Boolean = avant != apres && (apres <= 0f || apres >= 1f)
}
