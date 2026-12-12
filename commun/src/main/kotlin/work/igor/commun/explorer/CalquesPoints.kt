package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Les calques que la carte ajoute à chacune de ses couches de points et de lignes pour dessiner comme le site : les
 * épingles (leur pointe sur le lieu), l'insigne écrit dans une pastille de transport, le prix au-dessus d'une
 * station-service (l'étiquette « ftag » du site), le liseré et le nom le long d'un sentier ou d'une ligne.
 * Des calques de style en JSON, que le moteur lit tels quels ; ce que chacun lit dans les points et les lignes :
 * `forme`, `image`, `titre`, `insigne`, `encre`, `etiquette` ; `lisere`, `texte`, `couleur`, `largeur`.
 */
object CalquesPoints {
    /** L'image du fond de l'étiquette de prix : un rectangle sombre que le moteur étire autour du texte. */
    const val IMAGE_ETIQUETTE = "igor-etiquette"
    /** Le fond et le texte de l'étiquette (le site : rgba(7,8,10,0.88), #e9e4da, 13 px). */
    const val FOND_ETIQUETTE = "#07080A"
    const val OPACITE_ETIQUETTE = 0.88
    const val TEXTE_ETIQUETTE = "#E9E4DA"
    /** Le liseré est plus large que la ligne (le site : 3 pour 1,6 de loin, 7,5 pour 4,5 de près). */
    const val LARGEUR_LISERE = 1.75

    private fun a(vararg e: Any): JsonArray = buildJsonArray {
        e.forEach { v -> add(when (v) { is JsonArray -> v; is String -> JsonPrimitive(v); is Number -> JsonPrimitive(v); is Boolean -> JsonPrimitive(v); else -> error("valeur inconnue") }) }
    }
    private fun get(nom: String) = a("get", nom)
    private fun aUn(nom: String) = a("!=", get(nom), "")

    /**
     * Les épingles d'une couche (les points qui ont une `forme`) : la pointe sur le lieu, le nom dessous.
     * [zoomMin] : sous ce zoom le moteur ne dessine rien de la couche, tout de suite (les stations : 12,5) ; chaque
     * point peut demander plus (`zmin` : les bus, 15). Le texte ne recouvre jamais un autre texte (pas de « allow-overlap »).
     * [sansTexte] : rien d'écrit sous les épingles (les arrêts, 13 décembre : l'épingle du mode seule).
     * [trie] : l'ordre de dessin suit la `priorite` de chaque point (« symbol-sort-key ») ; les épingles se chevauchant
     * toujours (« icon-allow-overlap »), la plus haute est dessinée par-dessus : le métro devant le bus.
     */
    fun epingles(id: String, source: String, enVoiture: Boolean, zoomMin: Double? = null, sansTexte: Boolean = false, trie: Boolean = false): String = buildJsonObject {
        put("id", id); put("type", "symbol"); put("source", source)
        if (zoomMin != null) put("minzoom", zoomMin)
        put("filter", if (zoomMin != null) a("all", aUn("forme"), zoomDuPoint()) else aUn("forme"))
        put("layout", buildJsonObject {
            put("icon-image", get("image")); put("icon-size", Epingles.taille(a("==", get("forme"), Famille.VOITURE.cle), enVoiture))
            put("icon-anchor", "bottom"); put("icon-allow-overlap", true)
            if (sansTexte) put("text-field", "") else {
                put("text-field", get("titre"))
                put("text-size", 11.5); put("text-anchor", "top"); put("text-offset", a(0, 0.2)); put("text-optional", true)
            }
            if (trie) put("symbol-sort-key", a("coalesce", get("priorite"), 0))
        })
        put("paint", buildJsonObject {
            put("text-color", PaletteExplorer.TEXTE); put("text-halo-color", PaletteExplorer.FOND); put("text-halo-width", 1.2)
            put("icon-emissive-strength", 1); put("text-emissive-strength", 1)
        })
    }.toString()

    /**
     * Le zoom que demande un point (`zmin`, 0 s'il n'en demande pas). Dans un filtre, le zoom est celui de la tuile
     * (un entier) : un seuil entier est exact (les bus : 15), un seuil à virgule est arrondi au-dessus ; les seuils à
     * virgule sont donc tenus par le « minzoom » du calque et par la liste des points, refaite à chaque palier.
     */
    fun zoomDuPoint(): JsonArray = a(">=", a("zoom"), a("coalesce", get("zmin"), 0))

    /** Le filtre d'un calque de points que le moteur dessine lui-même, avec le zoom que demande chaque point. */
    fun filtreAvecZoom(propriete: String, valeur: String): String = a("all", a("==", get(propriete), valeur), zoomDuPoint()).toString()

    /** La taille des épingles d'une couche, à reposer quand un trajet en voiture commence ou finit. */
    fun tailleEpingles(enVoiture: Boolean): String = Epingles.taille(a("==", get("forme"), Famille.VOITURE.cle), enVoiture).toString()

    /**
     * L'insigne d'une pastille de transport (« M », la lettre du RER, le numéro du tram), écrit dedans : 9,5 au zoom
     * 12,5, 12,5 au zoom 16 (igor-tl-stt du site). [gras] : la police grasse de Mapbox (pas sur la carte de secours).
     */
    fun insignes(id: String, source: String, gras: Boolean, zoomMin: Double? = null): String = buildJsonObject {
        put("id", id); put("type", "symbol"); put("source", source)
        if (zoomMin != null) put("minzoom", zoomMin)
        put("filter", if (zoomMin != null) a("all", aUn("insigne"), zoomDuPoint()) else aUn("insigne"))
        put("layout", buildJsonObject {
            put("text-field", get("insigne")); put("text-size", a("interpolate", a("linear"), a("zoom"), 12.5, 9.5, 16, 12.5))
            put("text-allow-overlap", true); put("text-ignore-placement", true)
            if (gras) put("text-font", a("DIN Pro Bold", "Arial Unicode MS Bold"))
        })
        put("paint", buildJsonObject { put("text-color", get("encre")); put("text-emissive-strength", 1) })
    }.toString()

    /** Le prix au-dessus de l'épingle (ou de la pastille) : un texte clair sur un cartouche sombre, jamais caché. */
    fun etiquettes(id: String, source: String, zoomMin: Double? = null): String = buildJsonObject {
        put("id", id); put("type", "symbol"); put("source", source)
        if (zoomMin != null) put("minzoom", zoomMin)
        put("filter", if (zoomMin != null) a("all", aUn("etiquette"), zoomDuPoint()) else aUn("etiquette"))
        put("layout", buildJsonObject {
            put("text-field", get("etiquette")); put("text-size", 13); put("text-anchor", "bottom")
            // Au-dessus de l'épingle (le site : 44 px) ; au-dessus d'une pastille ronde, plus près.
            put("text-offset", a("case", aUn("forme"), a("literal", a(0, -3.4)), a("literal", a(0, -1.5))))
            put("text-allow-overlap", true); put("text-ignore-placement", true)
            put("icon-image", IMAGE_ETIQUETTE); put("icon-text-fit", "both"); put("icon-text-fit-padding", a(2, 7, 2, 7))
            put("icon-allow-overlap", true); put("icon-ignore-placement", true)
        })
        put("paint", buildJsonObject {
            put("text-color", TEXTE_ETIQUETTE); put("icon-opacity", OPACITE_ETIQUETTE)
            put("icon-emissive-strength", 1); put("text-emissive-strength", 1)
        })
    }.toString()

    /** Le liseré d'une ligne (blanc sous un GR, jaune sous un GRP, clair sous une ligne de transport), dessous. */
    fun liseres(id: String, source: String): String = buildJsonObject {
        put("id", id); put("type", "line"); put("source", source)
        put("filter", aUn("lisere"))
        put("layout", buildJsonObject { put("line-cap", "round"); put("line-join", "round") })
        put("paint", buildJsonObject {
            put("line-color", get("lisere")); put("line-width", a("*", get("largeur"), LARGEUR_LISERE)); put("line-emissive-strength", 1)
        })
    }.toString()

    /** Le numéro ou le nom écrit le long d'une ligne, dans sa couleur, sur un halo blanc (igor-tl-ref, igor-trails-ref). */
    fun textes(id: String, source: String): String = buildJsonObject {
        put("id", id); put("type", "symbol"); put("source", source)
        put("filter", aUn("texte"))
        put("layout", buildJsonObject {
            put("symbol-placement", "line"); put("symbol-spacing", 380); put("text-field", get("texte")); put("text-size", 12)
        })
        put("paint", buildJsonObject {
            put("text-color", get("couleur")); put("text-halo-color", "#ffffff"); put("text-halo-width", 2); put("text-emissive-strength", 1)
        })
    }.toString()
}
