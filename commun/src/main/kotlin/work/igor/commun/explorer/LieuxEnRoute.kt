package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray

/**
 * Les lieux utiles en voiture pendant un trajet suivi par la caméra (« en route ») : les aires d'autoroute, les
 * stations-service et les bornes de recharge, toujours, quel que soit le zoom ; les restaurants, cafés,
 * toilettes et boutiques seulement dans une aire, jamais ailleurs. Le doigt qui déplace la carte (suivi coupé) rend
 * la carte habituelle. Jamais les parkings : en ville, leurs centaines d'épingles cachaient la route (demande du
 * 24 décembre 2026) ; ils restent dans la recherche et sur la carte que l'on explore. Les familles éteintes par l'utilisateur le restent.
 *
 * « Dans une aire » : ni les tuiles de Mapbox ni la base hors ligne d'igor-geo (car_map_pois) ne disent à quelle aire
 * un lieu appartient ; on le juge à la distance d'une aire connue ([AIRE_M]), une approximation.
 */
object LieuxEnRoute {
    /** Un lieu est « dans l'aire » à moins de cette distance de son point (une aire de services fait 200 à 400 m de long). */
    const val AIRE_M = 250.0

    /** Les sortes de car_map_pois montrées toujours en route. */
    val TOUJOURS = setOf("rest", "fuel", "charging")
    /** Les sortes de car_map_pois montrées seulement dans une aire. */
    val DANS_AIRE = setOf("restaurant", "cafe", "toilets", "supermarket", "bakery")

    /** Les mêmes pour les lieux de la bibliothèque d'Igor (leurs sous-classes). */
    val GENRES_TOUJOURS = setOf("fuel", "charging_station", "rest_area")
    val GENRES_DANS_AIRE = setOf("restaurant", "fast_food", "food_court", "cafe", "toilets", "supermarket", "convenience", "bakery", "shop")

    /** Les lieux de Mapbox (noms Maki de « poi_label ») montrés en route : ceux de la voiture qui se reconnaissent sûrement. */
    val MAKI_TOUJOURS = listOf("fuel", "charging-station")

    /** En route : un trajet en voiture guidé, la caméra qui suit la voiture. */
    fun actif(trajetVoiture: Boolean, suivi: Boolean): Boolean = trajetVoiture && suivi

    /**
     * Les familles que le fond de carte éteint quand le téléphone sert d'écran à l'autoradio (demande du 24 décembre
     * 2026) : toutes sauf la voiture, quoi que l'on ait coché dans Explorer. Ni arrêts, ni points de vue, ni sommets.
     */
    val ETEINTES_DEPORTE: Set<Famille> = Famille.entries.toSet() - Famille.VOITURE

    /** Le zoom sous lequel les lieux d'Igor se taisent : aucun en route, celui de la couche sinon. */
    fun zoomMin(enRoute: Boolean): Double? = if (enRoute) null else CoucheLieux.ZOOM_MIN

    /** Le zoom minimal du calque des lieux de Mapbox : aucun en route, celui du site sinon. */
    fun zoomMapbox(enRoute: Boolean): Double = if (enRoute) 0.0 else Epingles.ZOOM_LIEUX

    /** Les aires connues : celles d'igor-geo (« rest ») et celles de la bibliothèque (« rest_area »). */
    fun aires(pois: List<PointInteret>, lieux: List<Lieu>): List<PointGeo> =
        pois.filter { it.sorte == "rest" }.map { it.position } + lieux.filter { it.sousClasse == "rest_area" }.map { it.position }

    private fun dansUneAire(p: PointGeo, aires: List<PointGeo>) = aires.any { Distance.metres(it, p) <= AIRE_M }

    /** Les points d'intérêt d'igor-geo à montrer en route, dans leur ordre. */
    fun pointsInteret(pois: List<PointInteret>, eteintes: Set<Famille>): List<PointInteret> {
        val aires = aires(pois, emptyList())
        return pois.filter { p ->
            Alertes.genrePoi(p.sorte).famille !in eteintes &&
                (p.sorte in TOUJOURS || (p.sorte in DANS_AIRE && dansUneAire(p.position, aires)))
        }
    }

    /** Les lieux de la bibliothèque à montrer en route, dans leur ordre ([aires] : celles d'[aires]). */
    fun lieux(lieux: List<Lieu>, aires: List<PointGeo>, eteintes: Set<Famille>): List<Lieu> = lieux.filter { l ->
        Genres.de(l).famille !in eteintes &&
            (l.sousClasse in GENRES_TOUJOURS || (l.sousClasse in GENRES_DANS_AIRE && dansUneAire(l.position, aires)))
    }

    /**
     * Le filtre du calque des lieux de Mapbox en route : les seuls lieux de la voiture reconnus par leur Maki (pas les
     * restaurants : les tuiles ne disent pas s'ils sont dans une aire) ; la famille Voiture éteinte : rien.
     */
    fun filtreMapbox(eteintes: Set<Famille>): JsonArray = buildJsonArray {
        if (Famille.VOITURE in eteintes) { add(JsonPrimitive("==")); add(JsonPrimitive(1)); add(JsonPrimitive(0)); return@buildJsonArray }
        add(JsonPrimitive("in"))
        add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("maki")) })
        add(buildJsonArray { add(JsonPrimitive("literal")); add(buildJsonArray { MAKI_TOUJOURS.forEach { add(JsonPrimitive(it)) } }) })
    }
}
