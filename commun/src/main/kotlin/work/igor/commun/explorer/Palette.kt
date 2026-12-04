package work.igor.commun.explorer

/**
 * Les couleurs d'Explorer (croquis 59, « 11 · La palette de la carte » ; fabriquer.mjs : C, NUIT, JOUR), en hex.
 * Le sol de la carte a deux colonnes, nuit (la palette « E. Atelier » du croquis 65) et jour ; les éléments d'Igor dessus et les panneaux suivent la palette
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

    /**
     * Le liseré sombre sous l'itinéraire choisi et sous les autres : sur la palette « Atelier », les routes sont
     * claires (l'itinéraire bleu ne s'en détache que de 1,1 : 1 sans lui ; croquis 65, « communes à toutes les palettes »).
     */
    const val LISERE_ITINERAIRE = "#0E2E42"
    const val LISERE_AUTRES_ITINERAIRES = "#0B0B0A"

    /**
     * Le sol de la carte. [arbres] et [rail] sont une intention (croquis 65) : le style Standard de Mapbox n'a pas de
     * réglage connu pour eux ; ils servent à la carte dessinée (FondFactice) et attendent un réglage du style.
     */
    data class Sol(
        val sol: String, val ilot: String, val rue: String, val grandAxe: String, val autoroute: String, val eau: String,
        val vegetation: String, val batiment: String, val batimentHaut: String, val batimentCote: String, val nom: String,
        val itineraire: String, val arbres: String, val rail: String,
    ) {
        fun toutes() = listOf(sol, ilot, rue, grandAxe, autoroute, eau, vegetation, batiment, batimentHaut, batimentCote, nom, itineraire, arbres, rail)
    }

    /** La nuit : la palette « E. Atelier » du croquis 65 (choix du 4 décembre) : routes claires, bâti éteint, arbres verts, eau bleue. */
    val NUIT = Sol("#0B0B0A", "#10100F", "#6F6A62", "#A8A195", "#E2A94A", "#104A75", "#153A22", "#191817", "#1F1E1C", "#131211", "#DCD6CA", BLEU, "#3FA052", "#857F73")
    val JOUR = Sol("#E9E4DA", "#F1ECE3", "#FFFFFF", "#F7E6C4", "#EAC27A", "#B9CDD4", "#CFDDBF", "#DDD6CB", "#E6E0D6", "#C9C1B4", "#6B665E", "#2F8FD0", "#8DB57C", "#B5AEA2")

    fun application() = listOf(FOND, CARTE, CARTE2, TRAIT, TEXTE, PALE, SOURD, ROUGE, AMBRE, VERT, BLEU, VIOLET, CYAN)

    fun sol(e: Eclairage): Sol = if (e.clair) JOUR else NUIT

    /**
     * La configuration du style Standard de Mapbox (import « basemap ») pour un thème et un éclairage résolu : le moteur
     * les pose une à une (setStyleImportConfigProperty), chacune pour elle-même : une propriété que le style ne connaît
     * pas est refusée sans dommage et n'empêche pas les autres. Valeurs : String ou Boolean. Les étiquettes de lieux de
     * Mapbox (showPointOfInterestLabels) ne sont montrées dans aucun thème : les lieux sont les épingles d'Igor,
     * les mêmes dans les deux (décision du 4 décembre).
     *
     * - IGOR : la nuit, les couleurs de la colonne « nuit » (quel que soit l'éclairage demandé), et le thème « default » :
     *   « monochrome » passe toute la carte au gris, arbres en volume compris (ils prenaient la couleur des rues).
     *   Les quartiers que le style teinte (commerces, écoles, hôpitaux, industrie) prennent la couleur des îlots.
     * - MAPBOX : rien de recoloré, le thème par défaut, l'éclairage demandé (le moteur recharge le style en changeant
     *   de thème, pour qu'aucune couleur d'Igor ne reste).
     *
     * Les arbres en volume et la voie ferrée n'ont pas de réglage connu dans ce style : ils gardent les couleurs de
     * Mapbox (Sol.arbres et Sol.rail ne sont pas posés).
     */
    fun configStandard(theme: ThemeCarte, e: Eclairage): List<Pair<String, Any>> {
        if (theme == ThemeCarte.MAPBOX) return listOf(
            "lightPreset" to (e.preset ?: "night"),
            "theme" to "default",
            "showPointOfInterestLabels" to false,
            "showTransitLabels" to false,
        )
        val p = NUIT
        return listOf(
            "lightPreset" to "night",
            "theme" to "default",
            "showPointOfInterestLabels" to false,
            "showTransitLabels" to false,
            "colorLand" to p.sol,
            "colorWater" to p.eau,
            "colorGreenspace" to p.vegetation,
            "colorRoads" to p.rue,
            "colorTrunks" to p.grandAxe,
            "colorMotorways" to p.autoroute,
            "colorBuildings" to p.batimentHaut,
            "colorPlaceLabels" to p.nom,
            "colorRoadLabels" to p.nom,
            "colorCommercial" to p.ilot,
            "colorEducation" to p.ilot,
            "colorMedical" to p.ilot,
            "colorIndustrial" to p.ilot,
        )
    }
}
