package work.igor.commun.explorer

/** Ce qu'Explorer montre (croquis 148) : la ville (tout ce qu'il faisait) ou le sport. Gardé dans les réglages. */
enum class ModeCarte(val cle: String, val nom: String) {
    VILLE("ville", "Ville"),
    SPORT("sport", "Sport");

    companion object {
        fun de(cle: String?): ModeCarte = entries.firstOrNull { it.cle == cle } ?: VILLE
    }
}

/**
 * Le mode Sport d'Explorer (croquis 148, conception « Igor Sport » du 19 décembre 2026 dans l'atelier) : Mapbox
 * Standard réglé autrement, la caméra penchée, les sentiers, les pistes et le relief montrés, les sommets plus tôt et
 * plus grands. Sans Android ni moteur : la carte applique ce que ces fonctions rendent.
 *
 * Pas essayé sur le vrai Mapbox ici (pas de jeton) : la police « Barlow » est une des polices offertes par Standard
 * (propriété `font`) ; une valeur refusée par le moteur ne casse rien (posée propriété par propriété).
 */
object ModeSport {
    /** La caméra penchée du mode Sport, en degrés (Ville : la loi du zoom, [Inclinaison]). */
    const val INCLINAISON = 65.0
    /** La durée de la bascule (caméra et lumière ensemble). */
    const val DUREE_BASCULE_MS = 1200L
    /** La police des noms de la carte en Sport ; Ville rend celle de Standard. */
    const val POLICE_SPORT = "Barlow"
    const val POLICE_VILLE = "DIN Pro"

    /** Les calques du sport : en Ville ils ne sont ni montrés ni offerts, même gardés dans d'anciens réglages. */
    val SPORT_SEULS = setOf(Calque.SENTIERS, Calque.PISTES)

    /**
     * Les calques que le mode Sport montre en plus, sans les garder (Ville rend ceux de l'utilisateur). Pas les sentiers
     * balisés : aucun tracé tant que rien n'est choisi (23 décembre) ; le réglage les remet. Les pistes : seulement avec le filtre Ski.
     */
    val CALQUES = setOf(Calque.PISTES, Calque.RELIEF)
    /** Les calques que le mode Sport cache (les bouchons n'ont rien à faire sur un sentier). */
    val CACHES = setOf(Calque.TRAFIC)

    fun calquesMontres(r: ReglagesCarte): Set<Calque> =
        if (r.mode == ModeCarte.SPORT) r.calques - CACHES + CALQUES else r.calques - SPORT_SEULS

    /** Les courbes de niveau : en Ville, avec le relief ; en Sport, éteintes sauf si le réglage les remet (croquis 178). */
    fun courbes(r: ReglagesCarte): Boolean = if (r.mode == ModeCarte.SPORT) r.courbesSport else Calque.RELIEF in r.calques

    /** Les lignes du panneau Calques. */
    fun calquesOfferts(mode: ModeCarte): List<Calque> =
        if (mode == ModeCarte.SPORT) Calque.entries else Calque.entries - SPORT_SEULS

    /** Les tuiles de la recherche : les randonnées sont du sport. */
    fun categoriesOffertes(mode: ModeCarte): List<Categorie> =
        if (mode == ModeCarte.SPORT) Categorie.entries else Categorie.entries - Categorie.RANDOS

    /**
     * Standard en Sport : la lumière de l'aube tant qu'il fait jour (plus chaude, le relief mieux dessiné), le
     * crépuscule et la nuit comme le soleil ; le thème par défaut (couleurs franches) ; les arbres sans les bâtiments ;
     * jamais les lieux ni les transports de Mapbox (les épingles d'Igor).
     */
    fun configStandard(e: Eclairage): List<Pair<String, Any>> = listOf(
        "lightPreset" to when (e) { Eclairage.JOUR, Eclairage.AUBE -> "dawn"; Eclairage.CREPUSCULE -> "dusk"; else -> "night" },
        "theme" to "default",
        "font" to POLICE_SPORT,
        "show3dBuildings" to false,
        "show3dTrees" to true,
        "showPointOfInterestLabels" to false,
        "showTransitLabels" to false,
    )

    /** Standard en Ville : la configuration d'Explorer, plus ce que Sport a changé remis (la police, les bâtiments). */
    fun configVille(e: Eclairage): List<Pair<String, Any>> =
        PaletteExplorer.configStandard(e) + listOf("font" to POLICE_VILLE, "show3dBuildings" to true)

    fun config(sport: Boolean, e: Eclairage) = if (sport) configStandard(e) else configVille(e)

    /** Le calque des sommets : (zoom minimal, taille du texte). Sport : dès le zoom 9, plus grands. */
    fun sommets(sport: Boolean): Pair<Double, Double> = if (sport) 9.0 to 15.0 else Epingles.ZOOM_SOMMETS to 12.0

    /** Les sommets en Sport, toujours ; en Ville, selon la famille « nature ». */
    fun sommetsVisibles(eteintes: Set<Famille>, sport: Boolean): Boolean = sport || Epingles.sommetsVisibles(eteintes)
}
