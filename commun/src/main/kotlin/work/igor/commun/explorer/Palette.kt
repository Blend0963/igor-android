package work.igor.commun.explorer

/**
 * Les couleurs d'Explorer (croquis 59, « 11 · La palette de la carte » ; fabriquer.mjs : C, NUIT, JOUR), en hex.
 * Le sol de la carte a deux colonnes, nuit et jour ; les éléments d'Igor dessus et les panneaux suivent la palette
 * de l'application (les panneaux restent sombres, même de jour).
 */
object PaletteExplorer {
    // L'application (C).
    const val FOND = "#131211"
    const val CARTE = "#1B1A18"
    const val CARTE2 = "#22201E"
    const val TRAIT = "#2C2A27"
    const val TEXTE = "#ECE7DE"
    const val PALE = "#9A948A"
    const val SOURD = "#6B665E"
    const val ROUGE = "#E0372F"
    const val AMBRE = "#E2A94A"
    const val VERT = "#5CC28F"
    const val BLEU = "#6CC4F5"
    const val VIOLET = "#B48CE0"
    const val CYAN = "#59D0E0"

    // Sur la carte.
    /** Le tracé parcouru et la position (point rouge ; flèche en voiture, croquis 60). */
    const val TRACE = ROUGE
    /** Virage, radars, « hors ligne ». */
    const val ALERTE = AMBRE
    /** Ouvert, départ, moins cher. */
    const val BON = VERT
    /** Les itinéraires non choisis : gris chaud. */
    const val AUTRES_ITINERAIRES = SOURD
    /** Les lieux qu'Igor propose (épingles « igor-pick » du site). */
    const val LIEUX_IGOR = CYAN

    data class Sol(
        val sol: String, val ilot: String, val rue: String, val grandAxe: String, val autoroute: String, val eau: String,
        val vegetation: String, val batiment: String, val batimentHaut: String, val batimentCote: String, val nom: String,
        val itineraire: String,
    ) {
        fun toutes() = listOf(sol, ilot, rue, grandAxe, autoroute, eau, vegetation, batiment, batimentHaut, batimentCote, nom, itineraire)
    }

    val NUIT = Sol("#181715", "#1D1C1A", "#2B2925", "#3E3831", "#6B5530", "#17242B", "#1A2620", "#24221F", "#302D29", "#1E1C1A", "#8D867B", BLEU)
    val JOUR = Sol("#E9E4DA", "#F1ECE3", "#FFFFFF", "#F7E6C4", "#EAC27A", "#B9CDD4", "#CFDDBF", "#DDD6CB", "#E6E0D6", "#C9C1B4", "#6B665E", "#2F8FD0")

    fun application() = listOf(FOND, CARTE, CARTE2, TRAIT, TEXTE, PALE, SOURD, ROUGE, AMBRE, VERT, BLEU, VIOLET, CYAN)

    fun sol(e: Eclairage): Sol = if (e.clair) JOUR else NUIT

    /**
     * En route (guidage en voiture, carte suivie) : la 3D allégée pour que la flèche reste fluide. Les bâtiments
     * restent en 3D ; les arbres et les façades détaillées s'en vont (beaucoup de modèles à charger devant soi).
     * Hors route, les arbres reviennent ; les façades ne sont pas rallumées (laissées à ce que le style décide au
     * prochain chargement).
     */
    fun config3d(enRoute: Boolean): List<Pair<String, Any>> =
        if (enRoute) listOf("show3dTrees" to false, "show3dFacades" to false) else listOf("show3dTrees" to true)

    /**
     * La configuration du style Standard de Mapbox (import « basemap ») pour la lumière montrée (croquis 119) : le
     * moteur les pose une à une (setStyleImportConfigProperty) ; une propriété que le style ne connaît pas est refusée
     * sans dommage. Valeurs : String ou Boolean.
     *
     * - Le jour et l'aube : le thème « faded » de Mapbox (les mêmes fonds, moins saturés) ; le crépuscule et la nuit :
     *   le thème par défaut. [e] est déjà résolu (Eclairage.resolu) ; AUTO, par prudence, donne la nuit.
     * - Aucune couleur d'Igor posée sur la carte : l'interface garde son noir, la carte reste nette jusqu'aux bords.
     * - Les étiquettes de lieux et de transports de Mapbox ne sont jamais montrées : les lieux sont les épingles d'Igor
     *   (décision du 4 décembre).
     */
    fun configStandard(e: Eclairage): List<Pair<String, Any>> = listOf(
        "lightPreset" to (e.preset ?: "night"),
        "theme" to if (e.clair) "faded" else "default",
        "showPointOfInterestLabels" to false,
        "showTransitLabels" to false,
    )

    /**
     * « Igor noir » : le thème d'origine d'Igor (avant le croquis 107), tout noir, de jour comme de nuit. Seulement sur
     * l'écran déporté (réglage de l'autoradio « Carte de l'écran déporté »), jamais dans Explorer. Le thème
     * « monochrome » de Mapbox, la lumière de nuit, et les couleurs de la colonne nuit d'Igor.
     */
    fun configNoire(): List<Pair<String, Any>> {
        val p = NUIT
        return listOf(
            "lightPreset" to "night", "theme" to "monochrome", "showPointOfInterestLabels" to false, "showTransitLabels" to false,
            "colorLand" to p.sol, "colorWater" to p.eau, "colorGreenspace" to p.vegetation, "colorRoads" to p.rue,
            "colorTrunks" to p.grandAxe, "colorMotorways" to p.autoroute, "colorBuildings" to p.batimentHaut,
            "colorPlaceLabels" to p.nom, "colorRoadLabels" to p.nom,
        )
    }
}
