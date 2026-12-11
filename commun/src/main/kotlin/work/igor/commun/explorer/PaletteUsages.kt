package work.igor.commun.explorer

/**
 * Les couleurs des thèmes PAR USAGE (croquis 94, 11 décembre 2026), côté application : la seule table de
 * l'application. C'est le MIROIR de `PALETTES_USAGE` d'igor-geo (`geo/igor_geo/themes_defauts.py`, dépôt Igor),
 * qui fait foi pour le fond : la carte reçoit le thème d'igor-geo (`themes/defauts`) et le style complet qu'il
 * en rend. L'application s'en sert pour ce qu'elle dessine elle-même ([courbes] de niveau du thème Randonnée)
 * et pour ses essais et captures. Changer les deux ensemble.
 *
 * Toutes tirées de la palette d'Igor ([PaletteExplorer]) : sol brun-noir chaud, texte crème, itinéraire bleu,
 * position rouge, radars ambre, gares cyan, rails violets. Le but de chacune :
 * - conduite : routes et itinéraire lisibles de loin, peu de détails, l'itinéraire le plus clair, nuit douce ;
 * - ville : bâtiments, rues, quartiers et lieux lisibles ;
 * - randonnee : fond peu saturé pour que les sentiers balisés (leurs couleurs), le relief, les courbes, l'eau et
 *   les forêts ressortent ; chemins couleur sable ;
 * - transports : tout estompé, les voies ferrées en violet d'Igor.
 * Pur (aucune vue) : les contrastes se mesurent dans PaletteUsagesTest.
 */
object PaletteUsages {
    /** Une couleur et son opacité (les courbes de niveau). */
    data class Trait(val couleur: String, val opacite: Double)

    /** Usage → variante (« nuit », « jour ») → les 34 couleurs d'un thème d'Igor (fond et repères). */
    val PALETTES: Map<String, Map<String, Map<String, String>>> = mapOf(
        "conduite" to mapOf(
            "nuit" to mapOf(
                "bg" to "#0e0d0c", "earth" to "#0e0d0c", "urban" to "#141312", "field" to "#11120f", "grass" to "#121510",
                "park" to "#111712", "wood" to "#101611", "sand" to "#1a1812", "water" to "#13242e", "water2" to "#101e26",
                "bld" to "#1a1917", "bld2" to "#1f1d1b", "hw" to "#b0833a", "hwfar" to "#8f7346", "hwcase" to "#2e220f",
                "major" to "#7a746b", "minor" to "#4a4640", "path" to "#35322e", "case" to "#050505", "rail" to "#2e2b28",
                "city" to "#ece7de", "cityhalo" to "#0e0d0c", "region" to "rgba(236,231,222,0.5)", "quarter" to "#b8b1a6", "wlabel" to "#7fb8d0",
                "glabel" to "#86bf9c", "halo" to "#0e0d0c", "border" to "#4a463f", "trace" to "#8fd3fa", "trace_case" to "#06202e",
                "position" to "#e0372f", "position_halo" to "#0e0d0c", "radar" to "#e2a94a", "pin" to "#59d0e0",
            ),
            "jour" to mapOf(
                "bg" to "#e4dfd5", "earth" to "#e4dfd5", "urban" to "#ddd7cc", "field" to "#e0dccd", "grass" to "#dbdccb",
                "park" to "#d3dcc6", "wood" to "#cdd6bf", "sand" to "#e9dfc6", "water" to "#b3c8d0", "water2" to "#a7bfc9",
                "bld" to "#d6cfc3", "bld2" to "#cdc5b8", "hw" to "#eab95e", "hwfar" to "#d9a54a", "hwcase" to "#8a6420",
                "major" to "#ffffff", "minor" to "#f6f3ee", "path" to "#cfc8bb", "case" to "#a39b8e", "rail" to "#bdb6aa",
                "city" to "#131211", "cityhalo" to "#f4f0e8", "region" to "rgba(19,18,17,0.55)", "quarter" to "#45403a", "wlabel" to "#1f5f7d",
                "glabel" to "#2f5d3c", "halo" to "#f4f0e8", "border" to "#9a8f7f", "trace" to "#1c6fb0", "trace_case" to "#ffffff",
                "position" to "#c21f17", "position_halo" to "#ffffff", "radar" to "#9a6510", "pin" to "#1d7f8f",
            ),
        ),
        "ville" to mapOf(
            "nuit" to mapOf(
                "bg" to "#181715", "earth" to "#181715", "urban" to "#1d1c1a", "field" to "#1b1c17", "grass" to "#1a1f1a",
                "park" to "#1a2a20", "wood" to "#182619", "sand" to "#26221a", "water" to "#17303b", "water2" to "#142a34",
                "bld" to "#38342f", "bld2" to "#45403a", "hw" to "#9a7639", "hwfar" to "#7a6038", "hwcase" to "#2b2113",
                "major" to "#67625a", "minor" to "#4a4640", "path" to "#5a554e", "case" to "#100f0e", "rail" to "#4e4a44",
                "city" to "#ece7de", "cityhalo" to "#181715", "region" to "rgba(236,231,222,0.5)", "quarter" to "#d6cfc3", "wlabel" to "#82c3dd",
                "glabel" to "#86cba0", "halo" to "#181715", "border" to "#56514a", "trace" to "#6cc4f5", "trace_case" to "#0c1f2e",
                "position" to "#e0372f", "position_halo" to "#181715", "radar" to "#e2a94a", "pin" to "#59d0e0",
            ),
            "jour" to mapOf(
                "bg" to "#eeeae2", "earth" to "#eeeae2", "urban" to "#e8e3d9", "field" to "#e6e3d3", "grass" to "#dde5d0",
                "park" to "#cfe0c2", "wood" to "#c3d6b3", "sand" to "#ece0c4", "water" to "#b0cbd6", "water2" to "#a3c2cf",
                "bld" to "#d3cbbe", "bld2" to "#c2b9aa", "hw" to "#eac27a", "hwfar" to "#e3b765", "hwcase" to "#a77d32",
                "major" to "#ffffff", "minor" to "#ffffff", "path" to "#d9d1c3", "case" to "#c4bcae", "rail" to "#a8a094",
                "city" to "#131211", "cityhalo" to "#f4f0e8", "region" to "rgba(19,18,17,0.55)", "quarter" to "#3d3934", "wlabel" to "#1d5e7c",
                "glabel" to "#2c5b39", "halo" to "#f4f0e8", "border" to "#9a8f7f", "trace" to "#1c6fb0", "trace_case" to "#ffffff",
                "position" to "#c21f17", "position_halo" to "#ffffff", "radar" to "#9a6510", "pin" to "#1d7f8f",
            ),
        ),
        "randonnee" to mapOf(
            "nuit" to mapOf(
                "bg" to "#171614", "earth" to "#171614", "urban" to "#1d1c1a", "field" to "#1c1c17", "grass" to "#1d241c",
                "park" to "#1d2e22", "wood" to "#1c3324", "sand" to "#2a2519", "water" to "#1a3d50", "water2" to "#163445",
                "bld" to "#2a2724", "bld2" to "#302d29", "hw" to "#6b5530", "hwfar" to "#5a4b33", "hwcase" to "#231c11",
                "major" to "#4f4a43", "minor" to "#3b3833", "path" to "#8f8470", "case" to "#0f0e0d", "rail" to "#3e3a35",
                "city" to "#ece7de", "cityhalo" to "#171614", "region" to "rgba(236,231,222,0.5)", "quarter" to "#b8b1a6", "wlabel" to "#86c8e2",
                "glabel" to "#8fcfa6", "halo" to "#171614", "border" to "#4f4a43", "trace" to "#6cc4f5", "trace_case" to "#06202e",
                "position" to "#e0372f", "position_halo" to "#171614", "radar" to "#e2a94a", "pin" to "#59d0e0",
            ),
            "jour" to mapOf(
                "bg" to "#ece8df", "earth" to "#ece8df", "urban" to "#e4dfd5", "field" to "#e6e2d0", "grass" to "#dce3cf",
                "park" to "#cddcbe", "wood" to "#bccfa9", "sand" to "#eadcbc", "water" to "#a3c7d6", "water2" to "#94bccd",
                "bld" to "#d8d1c5", "bld2" to "#cdc5b8", "hw" to "#e6c88f", "hwfar" to "#dcbd84", "hwcase" to "#b39556",
                "major" to "#fbf8f2", "minor" to "#f4f0e8", "path" to "#9a7d52", "case" to "#c9c1b4", "rail" to "#b0a99d",
                "city" to "#131211", "cityhalo" to "#f4f0e8", "region" to "rgba(19,18,17,0.55)", "quarter" to "#45403a", "wlabel" to "#1a5a78",
                "glabel" to "#2b5a37", "halo" to "#f4f0e8", "border" to "#a0968a", "trace" to "#1c6fb0", "trace_case" to "#ffffff",
                "position" to "#c21f17", "position_halo" to "#ffffff", "radar" to "#9a6510", "pin" to "#1d7f8f",
            ),
        ),
        "transports" to mapOf(
            "nuit" to mapOf(
                "bg" to "#161514", "earth" to "#161514", "urban" to "#191817", "field" to "#171715", "grass" to "#171816",
                "park" to "#171a17", "wood" to "#161916", "sand" to "#1c1a17", "water" to "#161d21", "water2" to "#13191d",
                "bld" to "#1f1e1c", "bld2" to "#242220", "hw" to "#4d4842", "hwfar" to "#423e39", "hwcase" to "#1c1b19",
                "major" to "#3b3834", "minor" to "#2c2a27", "path" to "#262422", "case" to "#121110", "rail" to "#9b73d6",
                "city" to "#ece7de", "cityhalo" to "#161514", "region" to "rgba(236,231,222,0.45)", "quarter" to "#a9a296", "wlabel" to "#8fb1c0",
                "glabel" to "#93b59f", "halo" to "#161514", "border" to "#3e3b36", "trace" to "#8fd3fa", "trace_case" to "#06202e",
                "position" to "#e0372f", "position_halo" to "#161514", "radar" to "#e2a94a", "pin" to "#59d0e0",
            ),
            "jour" to mapOf(
                "bg" to "#efedea", "earth" to "#efedea", "urban" to "#ebe9e5", "field" to "#ecebe6", "grass" to "#e7e9e2",
                "park" to "#e2e7dd", "wood" to "#dde3d7", "sand" to "#efe9dd", "water" to "#cdd8dd", "water2" to "#c4d1d7",
                "bld" to "#e2dfda", "bld2" to "#d9d5cf", "hw" to "#f6f4f0", "hwfar" to "#f6f4f0", "hwcase" to "#d4d0c9",
                "major" to "#fbfaf8", "minor" to "#fbfaf8", "path" to "#e3e0da", "case" to "#dad6cf", "rail" to "#9a78cf",
                "city" to "#131211", "cityhalo" to "#f4f2ee", "region" to "rgba(19,18,17,0.5)", "quarter" to "#4a4640", "wlabel" to "#3d6070",
                "glabel" to "#3c5c45", "halo" to "#f4f2ee", "border" to "#b5aea3", "trace" to "#0f4f86", "trace_case" to "#ffffff",
                "position" to "#c21f17", "position_halo" to "#ffffff", "radar" to "#9a6510", "pin" to "#1d7f8f",
            ),
        ),
    )

    /** Les tailles propres à chaque usage (le reste : celles d'Igor), comme igor-geo. */
    val TAILLES: Map<String, Map<String, Double>> = mapOf(
        "conduite" to mapOf("trace_px" to 10.0, "batiments_opacite" to 0.6),
        "ville" to mapOf("nom_quartier" to 15.0, "batiments_hauteur" to 1.2, "batiments_opacite" to 1.0),
        "randonnee" to mapOf(),
        "transports" to mapOf("batiments_opacite" to 0.6),
    )

    /** Les courbes de niveau du thème Randonnée : brun sable, discrètes, pour ne pas lutter avec les sentiers. */
    val COURBES_NUIT = Trait("#8c7a5b", 0.5)
    val COURBES_JOUR = Trait("#9a7b4f", 0.45)

    fun courbes(clair: Boolean): Trait = if (clair) COURBES_JOUR else COURBES_NUIT

    /** La palette d'un usage pour une variante, ou null (usage inconnu). */
    fun palette(usage: String?, variante: String): Map<String, String>? = PALETTES[usage]?.get(variante)

    /** Les tailles d'Igor communes à tous les thèmes de départ (igor-geo, `_TAILLES`). */
    private val TAILLES_IGOR = mapOf(
        "trace_px" to 7.0, "position_px" to 22.0, "radar_px" to 13.0, "batiments_opacite" to 0.9, "batiments_hauteur" to 1.0,
        "nom_ville" to 22.0, "nom_quartier" to 13.0, "nom_eau" to 13.0, "nom_region" to 20.0, "halo_px" to 1.4,
    )

    /** Le thème de départ d'un usage tel qu'igor-geo le donne (sans les polices), pour les essais et les aperçus. */
    fun theme(usage: String, nom: String): ThemeCartePerso.Theme {
        val pal = PALETTES.getValue(usage)
        val tailles = TAILLES_IGOR + TAILLES.getValue(usage)
        return ThemeCartePerso.Theme(nom, "igor", ThemeCartePerso.VARIANTES.associateWith {
            ThemeCartePerso.VarianteIgor(pal.getValue(it), tailles, emptyMap())
        }, usage)
    }
}
