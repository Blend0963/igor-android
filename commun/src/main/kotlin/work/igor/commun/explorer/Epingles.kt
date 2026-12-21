package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Un trait du contour d'une épingle, dans le cadre de 48 × 60 du site (gpsPlaceIcon), la pointe en (24, 55). */
sealed interface Trait {
    data class Va(val x: Double, val y: Double) : Trait
    data class Ligne(val x: Double, val y: Double) : Trait
    data class Courbe2(val cx: Double, val cy: Double, val x: Double, val y: Double) : Trait
    data class Courbe3(val ax: Double, val ay: Double, val bx: Double, val by: Double, val x: Double, val y: Double) : Trait
    /** Un arc de cercle (degrés, sens des aiguilles d'une montre depuis l'est, comme le canvas). */
    data class Arc(val cx: Double, val cy: Double, val r: Double, val debut: Double, val balayage: Double) : Trait
    data object Ferme : Trait
}

/**
 * Comment les lieux du fond se montrent : les épingles d'Igor dans les deux thèmes (décision du 4 décembre ; les
 * étiquettes d'origine de Mapbox ne sont plus montrées, même au thème Mapbox).
 */
enum class LieuxDuFond {
    /** Les épingles d'Igor (les deux thèmes). */
    EPINGLES,
    /** Toutes les familles éteintes : rien. */
    RIEN,
}

/**
 * Les épingles d'Igor (carte du site : gps-places.js, gpsPlaceIcon ; gps-layers-igor-warnings.js, placesLayer) : neuf
 * familles, chacune sa couleur et sa forme, le pictogramme en blanc, la pointe sur le lieu. Ici : les formes, les
 * couleurs, les tailles selon le zoom, et les calques des lieux de Mapbox redessinés en épingles, écrits comme le
 * site les écrit (des expressions de style en JSON, que le moteur lit telles quelles).
 */
object Epingles {
    const val LARGEUR = 48.0
    const val HAUTEUR = 60.0
    /** Le bord blanc (2,4) et l'ombre au sol sous la pointe. */
    const val BORD = 2.4
    const val COULEUR_BORD = "#FFFFFF"
    const val COULEUR_INCONNUE = "#8A9099"
    /** Le pictogramme (24 × 24) est dessiné à 0,9, centré en (24, [centre]). */
    const val ECHELLE_PICTO = 0.9
    /**
     * L'image du site fait 24 × 30 points à la taille 1. L'application la dessine une fois et demie plus grande
     * (36 × 45 dp, nette quand elle grossit) : les tailles sont divisées d'autant.
     */
    const val FACTEUR_IMAGE = 1.5
    /** Les lieux de Mapbox en épingles : à partir de ce zoom (le site : minzoom 15) ; ils s'en vont en dessous. */
    const val ZOOM_LIEUX = 15.0
    /** Les points de vue dès 12, les sommets dès 11 (le site : igor-views, igor-peaks). */
    const val ZOOM_VUES = 12.0
    const val ZOOM_SOMMETS = 11.0
    /** Les arrêts de Mapbox dès 13, les bus dès 15 (le site : igor-transit-stops). */
    const val ZOOM_ARRETS = 13.0
    /** En trajet en voiture, les lieux de la voiture sont une fois et demie plus gros (le site : drivingSize). */
    const val EN_VOITURE = 1.5

    const val SOURCE_MAPBOX = "igor-mbx"
    const val SOURCE_OSM = "igor-osm"
    const val CALQUE_LIEUX = "igor-mbx-poi"
    const val CALQUE_VUES = "igor-views"
    const val CALQUE_SOMMETS = "igor-peaks"
    const val CALQUE_ARRETS = "igor-transit-stops"
    /** Les tuiles d'OpenStreetMap du site (OpenFreeMap, sans clé) : points de vue et sommets. */
    const val TUILES_OSM = "https://tiles.openfreemap.org/planet"
    const val TUILES_MAPBOX = "mapbox://mapbox.mapbox-streets-v8"
    /** Ce que le site ne redessine pas : les arrêts de bus et de tram (dessinés à part), les entrées. */
    val MAKI_EXCLUS = listOf("bus", "rail-light", "entrance")

    /**
     * Les couleurs du site (GPS_PLACE_FAM), ajustées au tracé turquoise profond (croquis 121, palette A, choisie le
     * 12 décembre 2026) : les commerces en moutarde (ils se confondaient avec le tracé), la voiture d'un bleu plus
     * sombre, les services en brun (ils se confondaient avec l'hébergement). Les autres familles ne changent pas.
     */
    private val COULEURS = mapOf(
        Famille.MANGER to "#E0784A", Famille.COURSES to "#D19A1C", Famille.SANTE to "#25A866", Famille.VOITURE to "#3D5AB8",
        Famille.TRANSPORT to "#6E8494", Famille.TOURISME to "#D63A7A", Famille.NATURE to "#4F9A3A", Famille.HEBERGEMENT to "#7E57C2",
        Famille.SERVICES to "#8A6E5A",
    )

    fun couleur(f: Famille?): String = COULEURS[f] ?: COULEUR_INCONNUE

    /** La hauteur du centre du pictogramme dans la forme (la montagne et la maison le portent plus bas). */
    fun centre(f: Famille?): Double = when (f) { Famille.NATURE -> 29.0; Famille.HEBERGEMENT -> 27.0; else -> 24.0 }

    private fun poly(vararg p: Pair<Double, Double>): List<Trait> =
        listOf<Trait>(Trait.Va(p[0].first, p[0].second)) + p.drop(1).map { Trait.Ligne(it.first, it.second) } + Trait.Ferme

    /** Un carré aux coins arrondis de rayon [r], avec sa pointe (les commerces : 8 ; le panneau des transports : 4). */
    private fun carre(r: Double): List<Trait> = listOf(
        Trait.Va(6 + r, 6.0), Trait.Ligne(42 - r, 6.0), Trait.Courbe2(42.0, 6.0, 42.0, 6 + r), Trait.Ligne(42.0, 42 - r),
        Trait.Courbe2(42.0, 42.0, 42 - r, 42.0), Trait.Ligne(29.0, 42.0), Trait.Ligne(24.0, 55.0), Trait.Ligne(19.0, 42.0),
        Trait.Ligne(6 + r, 42.0), Trait.Courbe2(6.0, 42.0, 6.0, 42 - r), Trait.Ligne(6.0, 6 + r), Trait.Courbe2(6.0, 6.0, 6 + r, 6.0), Trait.Ferme,
    )

    /**
     * Le contour d'une famille : une goutte pour manger, un carré arrondi pour les commerces, un rond pour la santé, un
     * hexagone pour la voiture, un panneau pour les transports, un losange pour le tourisme, une montagne pour la
     * nature, une maison pour dormir, un écusson pour les services publics. Sans famille : la goutte.
     */
    fun contour(f: Famille?): List<Trait> = when (f) {
        Famille.COURSES -> carre(8.0)
        Famille.SANTE -> {
            val a = Math.toDegrees(0.28)
            listOf(Trait.Arc(24.0, 24.0, 18.0, 90 + a, 360 - 2 * a), Trait.Ligne(24.0, 55.0), Trait.Ferme)
        }
        Famille.VOITURE -> poly(24.0 to 4.5, 40.9 to 14.25, 40.9 to 33.75, 29.0 to 40.6, 24.0 to 55.0, 19.0 to 40.6, 7.1 to 33.75, 7.1 to 14.25)
        Famille.TRANSPORT -> carre(4.0)
        Famille.TOURISME -> poly(24.0 to 2.0, 45.0 to 23.0, 28.0 to 40.0, 24.0 to 55.0, 20.0 to 40.0, 3.0 to 23.0)
        Famille.NATURE -> poly(24.0 to 4.0, 45.0 to 41.0, 29.0 to 41.0, 24.0 to 55.0, 19.0 to 41.0, 3.0 to 41.0)
        Famille.HEBERGEMENT -> poly(24.0 to 4.0, 43.0 to 19.0, 43.0 to 42.0, 29.0 to 42.0, 24.0 to 55.0, 19.0 to 42.0, 5.0 to 42.0, 5.0 to 19.0)
        Famille.SERVICES -> listOf(
            Trait.Va(6.0, 8.0), Trait.Ligne(42.0, 8.0), Trait.Ligne(42.0, 24.0), Trait.Courbe2(42.0, 38.0, 24.0, 55.0),
            Trait.Courbe2(6.0, 38.0, 6.0, 24.0), Trait.Ferme,
        )
        else -> listOf(
            Trait.Va(24.0, 56.0), Trait.Courbe3(20.0, 47.0, 6.0, 38.0, 6.0, 24.0), Trait.Arc(24.0, 24.0, 18.0, 180.0, 180.0),
            Trait.Courbe3(42.0, 38.0, 28.0, 47.0, 24.0, 56.0), Trait.Ferme,
        )
    }

    /**
     * Croquis 108 : l'épingle d'un arrêt dit son mode par sa forme, même sans couleur : carré net pour le train et le
     * RER, rond pour le métro, carré aux coins ronds pour le tram, goutte plus petite pour le bus et le bateau. null :
     * un autre pictogramme (le panneau des transports).
     */
    fun contourArret(picto: String?): List<Trait>? = when (picto) {
        "train" -> carre(3.0)
        "subway-variant" -> listOf(Trait.Arc(24.0, 24.0, 18.0, 90 + Math.toDegrees(0.28), 360 - 2 * Math.toDegrees(0.28)), Trait.Ligne(24.0, 55.0), Trait.Ferme)
        "tram" -> carre(12.0)
        "bus", "ferry" -> listOf(
            Trait.Va(24.0, 55.0), Trait.Courbe3(21.0, 48.0, 9.0, 42.0, 9.0, 28.0), Trait.Arc(24.0, 28.0, 15.0, 180.0, 180.0),
            Trait.Courbe3(39.0, 42.0, 27.0, 48.0, 24.0, 55.0), Trait.Ferme,
        )
        else -> null
    }

    /** La hauteur du centre du pictogramme d'une épingle d'arrêt (la goutte du bus le porte plus bas). */
    fun centreArret(picto: String?): Double = if (picto == "bus" || picto == "ferry") 28.0 else 24.0

    /** Le nom d'une image d'épingle (le site : « igl|famille|pictogramme »). */
    fun image(f: Famille, picto: String): String = "igl|${f.cle}|$picto"

    /** L'image d'un genre (sous-classe d'Igor) ; la pompe à essence, que la table des genres n'a pas, est de la voiture. */
    fun imageDe(sousClasse: String): String =
        if (sousClasse == "fuel") image(Famille.VOITURE, "gas-station") else Genres.de(sousClasse).let { image(it.famille, it.picto) }

    /** Une image nommée → sa famille et son pictogramme (null si ce n'est pas une épingle). */
    fun lis(image: String): Pair<Famille, String>? {
        val p = image.split('|')
        if (p.size != 3 || p[0] != "igl") return null
        return (Famille.de(p[1]) ?: return null) to p[2]
    }

    /** Toutes les images que les calques des lieux de Mapbox peuvent demander (à donner au moteur avant eux). */
    fun images(): List<String> = (
        PoisMapbox.MAKI.values.map(::imageDe) + PoisMapbox.CLASSES.values.map(::imageDe) + image(Famille.SERVICES, "map-marker") +
            listOf("subway-variant", "tram", "bus", "ferry", "train").map { image(Famille.TRANSPORT, it) } + image(Famille.TOURISME, "binoculars")
        ).distinct()

    // --- les expressions de style (JSON), comme le site les écrit ---
    private fun a(vararg e: Any): JsonArray = buildJsonArray { e.forEach { add(json(it)) } }
    private fun json(v: Any): JsonElement = when (v) {
        is JsonElement -> v
        is String -> JsonPrimitive(v)
        is Number -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is List<*> -> buildJsonArray { v.forEach { add(json(it!!)) } }
        else -> error("valeur de style inconnue : $v")
    }
    private fun get(nom: String) = a("get", nom)

    /** `["match", ["get", prop], [clés…], image, …, repli]` : les clés de même image rangées ensemble (gpsMbxExprs). */
    private fun parImage(prop: String, table: Map<String, String>, repli: Any): JsonArray = buildJsonArray {
        add(JsonPrimitive("match")); add(get(prop))
        table.entries.groupBy({ imageDe(it.value) }, { it.key }).forEach { (image, cles) -> add(json(cles)); add(JsonPrimitive(image)) }
        add(json(repli))
    }

    /** L'image d'un lieu de Mapbox : par le nom Maki de son icône, sinon par sa classe, sinon l'épingle des services. */
    fun imageMapbox(): JsonArray = parImage("maki", PoisMapbox.MAKI, parImage("class", PoisMapbox.CLASSES, image(Famille.SERVICES, "map-marker")))

    /** Un lieu de la voiture ? (son image commence par « igl|voiture| »). */
    private fun deLaVoiture(image: Any): JsonArray = a("in", "igl|${Famille.VOITURE.cle}|", image)

    /**
     * La taille selon le zoom (le site : sizeFor), les lieux de la voiture plus gros que les autres :
     * zoom 12 : 1,1 et 0,7 ; zoom 15 : 1,35 et 0,85 ; zoom 18 : 1,7 et 1,05 ; [enVoiture] : ceux de la voiture × 1,5.
     * [voiture] : l'expression qui dit si le lieu est de la voiture.
     */
    fun taille(voiture: JsonElement, enVoiture: Boolean): JsonArray {
        val k = if (enVoiture) EN_VOITURE else 1.0
        fun pas(v: Double, autres: Double) = a("case", voiture, arrondi(v * k / FACTEUR_IMAGE), arrondi(autres / FACTEUR_IMAGE))
        return a("interpolate", a("linear"), a("zoom"), 12, pas(1.1, 0.7), 15, pas(1.35, 0.85), 18, pas(1.7, 1.05))
    }

    /** La même pour une image fixe qui n'est pas de la voiture (les points de vue, les arrêts). */
    fun tailleFixe(z0: Double, t0: Double, z1: Double, t1: Double, z2: Double, t2: Double): JsonArray =
        a("interpolate", a("linear"), a("zoom"), z0, arrondi(t0 / FACTEUR_IMAGE), z1, arrondi(t1 / FACTEUR_IMAGE), z2, arrondi(t2 / FACTEUR_IMAGE))

    private fun arrondi(v: Double) = Math.round(v * 1000) / 1000.0

    fun tailleMapbox(enVoiture: Boolean): JsonArray = taille(deLaVoiture(imageMapbox()), enVoiture)

    /** Le filtre des lieux de Mapbox : pas les arrêts ni les entrées, et seulement les familles allumées. */
    fun filtreMapbox(eteintes: Set<Famille>): JsonArray {
        val image = imageMapbox()
        val familles = buildJsonArray {
            add(JsonPrimitive("any"))
            Famille.entries.filter { it !in eteintes }.forEach { add(a("in", "igl|${it.cle}|", image)) }
        }
        return a("all", a("!", a("in", get("maki"), a("literal", MAKI_EXCLUS))), familles)
    }

    private fun visible(oui: Boolean) = if (oui) "visible" else "none"

    /** Ce que le fond montre de ses lieux, selon les familles éteintes : les épingles, ou rien si toutes sont éteintes. */
    fun mode(eteintes: Set<Famille>): LieuxDuFond =
        if (eteintes.containsAll(Famille.entries)) LieuxDuFond.RIEN else LieuxDuFond.EPINGLES

    fun lieuxVisibles(eteintes: Set<Famille>) = mode(eteintes) == LieuxDuFond.EPINGLES
    fun vuesVisibles(eteintes: Set<Famille>) = Famille.TOURISME !in eteintes
    fun sommetsVisibles(eteintes: Set<Famille>) = Famille.NATURE !in eteintes
    fun arretsVisibles(eteintes: Set<Famille>) = Famille.TRANSPORT !in eteintes

    /** Le calque des lieux de Mapbox (« poi_label » de mapbox-streets-v8) en épingles : igor-mbx-poi du site. */
    fun calqueLieux(eteintes: Set<Famille>, enVoiture: Boolean): String = buildJsonObject {
        put("id", CALQUE_LIEUX); put("type", "symbol"); put("source", SOURCE_MAPBOX); put("source-layer", "poi_label")
        put("minzoom", ZOOM_LIEUX)
        put("filter", filtreMapbox(eteintes))
        put("layout", buildJsonObject {
            put("icon-image", imageMapbox()); put("icon-size", tailleMapbox(enVoiture)); put("icon-anchor", "bottom"); put("icon-padding", 2)
            put("symbol-sort-key", a("coalesce", get("filterrank"), 5))
            put("visibility", visible(lieuxVisibles(eteintes)))
        })
        put("paint", buildJsonObject { put("icon-emissive-strength", 1) })
    }.toString()

    /** Les points de vue d'OpenStreetMap, dès le zoom 12 (igor-views du site), à la taille des lieux qui ne sont pas de la voiture. */
    fun calqueVues(eteintes: Set<Famille>): String = buildJsonObject {
        put("id", CALQUE_VUES); put("type", "symbol"); put("source", SOURCE_OSM); put("source-layer", "poi")
        put("minzoom", ZOOM_VUES)
        put("filter", a("==", get("subclass"), "viewpoint"))
        put("layout", buildJsonObject {
            put("icon-image", image(Famille.TOURISME, "binoculars")); put("icon-size", tailleFixe(12.0, 0.7, 15.0, 0.85, 18.0, 1.05))
            put("icon-anchor", "bottom"); put("icon-padding", 2)
            put("visibility", visible(vuesVisibles(eteintes)))
        })
        put("paint", buildJsonObject { put("icon-emissive-strength", 1) })
    }.toString()

    /** Les sommets d'OpenStreetMap, dès le zoom 11 (igor-peaks du site) : « ▲ nom · altitude m ». */
    fun calqueSommets(eteintes: Set<Famille>, clair: Boolean): String = buildJsonObject {
        put("id", CALQUE_SOMMETS); put("type", "symbol"); put("source", SOURCE_OSM); put("source-layer", "mountain_peak")
        put("minzoom", ZOOM_SOMMETS)
        put("filter", a("has", "name"))
        put("layout", buildJsonObject {
            put("text-field", a("concat", "▲ ", get("name"), a("case", a("has", "ele"), a("concat", " · ", a("to-string", get("ele")), " m"), "")))
            put("text-size", 12); put("text-anchor", "top"); put("text-offset", a(0, 0.3))
            put("visibility", visible(sommetsVisibles(eteintes)))
        })
        put("paint", texte(clair))
    }.toString()

    /** Les noms sur la carte (le site : placesPaint), clairs sur la nuit, sombres sur le jour. */
    private fun texte(clair: Boolean) = buildJsonObject {
        put("text-color", if (clair) "#28323d" else "#e9e4da"); put("text-halo-color", if (clair) "#ffffff" else "#07080a")
        put("text-halo-width", 1.4); put("text-emissive-strength", 1)
    }

    /**
     * Les arrêts et les gares de Mapbox (« transit_stop_label ») : dès le zoom 13, les bus dès 15, pas les entrées,
     * avec la forme de leur mode (croquis 159 A, [PlaquesArrets.imageMapbox]). Sous les carrés où igor-geo a ses
     * stations ([couverts], clés « 11/x/y »), ils leur laissent la place ; ailleurs ils restent (21 décembre : un seul
     * arrêt de bus d'igor-geo à l'écran cachait tous les métros de Mapbox). Leur nom n'est jamais écrit (12 décembre).
     */
    fun calqueArrets(eteintes: Set<Famille>, couverts: Set<String>): String = buildJsonObject {
        put("id", CALQUE_ARRETS); put("type", "symbol"); put("source", SOURCE_MAPBOX); put("source-layer", "transit_stop_label")
        put("minzoom", ZOOM_ARRETS)
        put("filter", filtreArrets(couverts))
        put("layout", buildJsonObject {
            put("icon-image", imageArrets()); put("icon-size", tailleFixe(13.0, 0.8, 16.0, 1.0, 18.0, 1.25))
            put("icon-anchor", a("match", get("mode"), "ferry", "bottom", "center")); put("icon-allow-overlap", false)
            // Pas de nom (12 décembre).
            put("symbol-sort-key", a("match", get("mode"), "bus", 2, 1))
            put("visibility", visible(arretsVisibles(eteintes)))
        })
        put("paint", buildJsonObject {
            put("icon-emissive-strength", 1)
        })
    }.toString()

    /** Le filtre des arrêts de Mapbox : pas les entrées, les bus de près, et rien sous les carrés couverts par igor-geo. */
    fun filtreArrets(couverts: Set<String>): JsonArray {
        val base = a("all", a("!=", get("stop_type"), "entrance"), a("any", a("!=", get("mode"), "bus"), a(">=", a("zoom"), Gares.ZOOM_BUS)))
        val zone = PlaquesArrets.couverture(couverts) ?: return base
        return JsonArray(base + listOf(a("!", a("within", Json.parseToJsonElement(zone)))))
    }

    /** L'icône d'un arrêt de Mapbox : la plaque de son mode ; le bac garde son épingle. */
    fun imageArrets(): JsonArray = PlaquesArrets.imageMapbox(image(Famille.TRANSPORT, "ferry"))

    fun source(adresse: String): String = buildJsonObject { put("type", "vector"); put("url", adresse) }.toString()

    /** Un arrêt de Mapbox touché, lu comme un lieu d'Igor (son mode donne son genre). */
    fun arret(nom: String?, mode: String?, position: PointGeo): Lieu? {
        val sorte = when (mode) { "metro_rail" -> "subway"; "tram", "light_rail" -> "tram_stop"; "bus" -> "bus_stop"; "ferry" -> "ferry_terminal"; else -> "station" }
        return PoisMapbox.lieu(nom, null, null, null, position, null)?.copy(classe = sorte, sousClasse = sorte)
    }
}
