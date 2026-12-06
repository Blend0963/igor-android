package work.igor.commun.explorer

/**
 * Le choix d'un thème de carte (croquis 75), côté application, en logique PURE
 * (aucune vue, aucun réseau, aucun Mapbox : elle se teste seule). Elle sert :
 * - la FEUILLE « Fond de carte » et les réglages d'Explorer sur le téléphone ;
 * - le SÉLECTEUR de l'autoradio (de grandes tuiles avec la pastille de
 *   lisibilité : il CHOISIT seulement, sans Standard) ;
 * - les RETOUCHES sur le téléphone fermé (un sous-ensemble sûr de couches).
 *
 * Le même thème partout (décision de l'utilisateur), gardé par igor-geo et
 * recopié en local pour rouler hors ligne. Le contrôle de lisibilité AVERTIT
 * seulement (il ne bascule jamais sur le secours) : [Vignette.niveauNuit] /
 * [Vignette.niveauJour] valent 0 « illisible en roulant », 1 « limite »,
 * 2 « lisible » — exactement comme [ThemeCartePerso.controleLisibilite].
 */
object SelecteurThemePerso {

    /** Les couches qu'on retouche sur le téléphone fermé : les plus utiles, sûres. */
    val RETOUCHES = listOf("trace", "position", "radar", "major", "minor", "water", "earth", "city")

    /** Une tuile du sélecteur : son nom, sa base, ses niveaux de lisibilité et un
     *  ruban de couleurs d'aperçu (nuit et jour), sans dessiner de carte. */
    data class Vignette(
        val id: String,
        val nom: String,
        val base: String,
        val ligne: String,
        val niveauNuit: Int,
        val niveauJour: Int,
        val motNuit: String,
        val apercuNuit: List<String>,
        val apercuJour: List<String>,
    ) {
        /** Le pire des deux : ce qu'on montre sous la tuile (on avertit, on ne bloque pas). */
        val niveau: Int get() = minOf(niveauNuit, niveauJour)
        val mot: String get() = ThemeCartePerso.MOTS[niveau]
        val estDepart: Boolean get() = id.startsWith("depart:")
    }

    /** L'ordre des couleurs d'aperçu d'une tuile (fond, eau, verdure, routes, tracé, position). */
    private val APERCU = listOf("earth", "water", "park", "major", "trace", "position")
    private val DEFAUTS_FOND = mapOf(
        "earth" to "#1f3a3d", "water" to "#2a2f66", "park" to "#1e5049", "major" to "#8c90c2",
        "trace" to "#6cc4f5", "position" to "#e0372f",
    )

    /** La couleur résolue d'une clé pour une variante (null si la base ne la donne pas). */
    fun couleur(theme: ThemeCartePerso.Theme, variante: String, key: String): String? {
        return when (val v = theme.variantes[variante]) {
            is ThemeCartePerso.VarianteIgor -> v.couleurs[key] ?: (if (key == "earth") v.couleurs["bg"] else null)
            is ThemeCartePerso.VarianteStandard -> {
                if (key in ThemeCartePerso.OVERLAY_COULEURS) v.overlayCouleurs[key]
                else when (key) {
                    "earth" -> v.standard["colorGreenspace"] as? String ?: v.standard["colorWater"] as? String
                    "water" -> v.standard["colorWater"] as? String
                    "park" -> v.standard["colorGreenspace"] as? String
                    "major" -> v.standard["colorRoads"] as? String
                    else -> null
                }
            }
            null -> null
        }
    }

    /** Le ruban d'aperçu d'une variante : six couleurs, avec des valeurs par défaut sûres. */
    fun apercu(theme: ThemeCartePerso.Theme, variante: String): List<String> =
        APERCU.map { couleur(theme, variante, it) ?: DEFAUTS_FOND[it] ?: "#6b665e" }

    /** La tuile d'un thème (vérifié), avec son contrôle de lisibilité nuit et jour. */
    fun vignette(id: String, ligne: String, theme: ThemeCartePerso.Theme): Vignette {
        val n = ThemeCartePerso.controleLisibilite(theme, "nuit")
        val j = ThemeCartePerso.controleLisibilite(theme, "jour")
        return Vignette(id, theme.nom, theme.base, ligne, n.niveau, j.niveau, n.mot, apercu(theme, "nuit"), apercu(theme, "jour"))
    }

    /** Les tuiles du sélecteur : les départs d'abord, puis les thèmes de la personne.
     *  L'autoradio NE propose PAS la base Standard (il choisit seulement, sans Mapbox). */
    fun vignettes(
        defauts: List<Triple<String, String, ThemeCartePerso.Theme>>,
        miens: List<Triple<String, String, ThemeCartePerso.Theme>>,
        sansStandard: Boolean = false,
    ): List<Vignette> {
        val tout = (defauts + miens).map { vignette(it.first, it.second, it.third) }
        return if (sansStandard) tout.filter { it.base != "standard" } else tout
    }
}
