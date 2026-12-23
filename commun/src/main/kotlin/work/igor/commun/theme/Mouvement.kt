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

    /**
     * La pastille d'un sélecteur dont les choix n'ont PAS la même largeur : [places] donne, pour chaque choix, où il
     * commence et sa largeur. Au rang [rang] (fractionnaire pendant qu'elle glisse), elle est entre les deux choix voisins,
     * en place comme en largeur. Null tant qu'aucune place n'est connue.
     */
    fun pastilleEntre(rang: Float, places: List<Pair<Float, Float>>): Pair<Float, Float>? {
        if (places.isEmpty()) return null
        val r = rang.coerceIn(0f, (places.size - 1).toFloat())
        val i = floor(r).toInt().coerceAtMost(places.size - 1)
        val j = (i + 1).coerceAtMost(places.size - 1)
        val t = r - i
        return places[i].first + (places[j].first - places[i].first) * t to places[i].second + (places[j].second - places[i].second) * t
    }

    /** D'où arrive une page : +1 par la droite (on s'enfonce dans l'application), −1 par la gauche (« retour »), 0 : sans mouvement. */
    fun sensPage(profondeurAvant: Int, profondeurApres: Int): Int = profondeurApres.compareTo(profondeurAvant)

    /**
     * Deux pages l'une sur l'autre : celle du dessus est à [reste] de sa place (1 : hors de l'écran, à droite ; 0 : posée).
     * Son bord gauche, sur [largeur].
     */
    fun bordPage(reste: Float, largeur: Float): Float = reste.coerceIn(0f, 1f) * largeur

    /** De combien celle du dessous a reculé vers la gauche (22 % de la largeur quand l'autre est posée), et ce qui en reste visible. */
    fun reculPage(reste: Float, largeur: Float): Float = -0.22f * largeur * (1f - reste.coerceIn(0f, 1f))
    fun clartePageDessous(reste: Float): Float = reste.coerceIn(0f, 1f)

    /** L'écran derrière la feuille d'options « recule » : sa taille quand la feuille est montée de [part]. */
    fun echelleSousFeuille(part: Float): Float = 1f - 0.06f * part.coerceIn(0f, 1f)

    /** De combien une fenêtre de l'autoradio est encore sous sa place quand elle est levée de [part] (elle monte de [course]). */
    fun leveeFenetre(part: Float, course: Float): Float = (1f - part.coerceIn(0f, 1f)) * course

    /** La taille d'une pièce enfoncée sous le doigt, et celle du rebond quand elle ressort. */
    const val ENFONCE = 0.97f
    const val REBOND = 1.02f

    /** De combien une pièce à l'échelle [echelle] est enfoncée : 0 au repos (et pendant le rebond), 1 tout au fond. */
    fun partEnfoncee(echelle: Float): Float = ((1f - echelle) / (1f - ENFONCE)).coerceIn(0f, 1f)

    /**
     * La pièce ressort-elle avec un rebond ? Partout, sauf sur l'autoradio (croquis 176 : « même effet, sans le rebond »),
     * reconnu à ce qu'il n'a pas de vibreur et que son écran est petit (1024 × 600 ou 1280 × 720) ; la tablette du mur est plus grande.
     */
    fun rebondit(vibreur: Boolean, plusPetitCoteDp: Int): Boolean = vibreur || plusPetitCoteDp > 720

    /** La lueur d'un bouton plein quand il est enfoncé de [part] : elle s'éteint presque (le croquis la réduit de 24 à 6 px). */
    fun lueurSousLeDoigt(part: Float): Float = 1f - 0.8f * part.coerceIn(0f, 1f)

    /** La bille d'un interrupteur s'allume « en arrivant » : au bout de sa course, pas en partant. */
    fun billeArrivee(part: Float): Boolean = part >= 0.85f

    /** Vrai si le curseur vient d'arriver à l'une de ses deux butées. */
    fun buteeAtteinte(avant: Float, apres: Float): Boolean = avant != apres && (apres <= 0f || apres >= 1f)
}
