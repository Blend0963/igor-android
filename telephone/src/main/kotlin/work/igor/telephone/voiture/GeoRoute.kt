package work.igor.telephone.voiture

import kotlinx.serialization.json.JsonObject
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.RaisonGeo
import work.igor.commun.explorer.RegleRecherche
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.LectureGuidage
import work.igor.commun.explorer.guidage.StationService
import work.igor.commun.explorer.guidage.Stations
import work.igor.voiture.ecrans.route.Carburant
import work.igor.voiture.ecrans.route.LieuTrouve
import work.igor.voiture.ecrans.route.PrixStations
import work.igor.voiture.ecrans.route.ReponseGeo
import work.igor.voiture.ecrans.route.StationTrouvee
import work.igor.commun.guidage.frise.StationPrix
import work.igor.voiture.igor.StationRoute
import kotlin.math.roundToInt

/**
 * Les réponses d'igor-geo (par la porte signée du site) lues pour l'autoradio : Chercher (`car_search`), Stations
 * (`car_nearby` et `car_fuel`), les prix de la vignette et les stations pour Igor. Sans Android, essayé (GeoRouteTest).
 */
object GeoRoute {
    fun lieux(r: JsonObject, ici: PointGeo?): ReponseGeo<List<LieuTrouve>> {
        val l = RegleRecherche.resultats(r) ?: return ReponseGeo.Refus(RaisonGeo.reponse("car_search", r) ?: "La recherche n'a pas répondu.")
        return ReponseGeo.Ok(l.map { x -> LieuTrouve(x.nom, x.adresse, x.position.lat, x.position.lon, ici?.let { Geodesie.distance(it, x.position).roundToInt() }) })
    }

    /** [proches] : la réponse de `car_nearby` ; [prix] : celle de `car_fuel` (l'une ou l'autre peut manquer). */
    fun stations(proches: JsonObject?, prix: JsonObject?, ici: PointGeo, k: Carburant, majA: Long? = null): ReponseGeo<PrixStations> {
        val lp = proches?.let(LectureGuidage::stationsProches)
        val lf = prix?.let(LectureGuidage::stationsPrix)
        val liste = Stations.liste(lp, lf, ici) { null }
        if (liste.isEmpty()) {
            val raison = proches?.let { RaisonGeo.reponse("car_nearby", it) } ?: prix?.let { RaisonGeo.reponse("car_fuel", it) }
            return ReponseGeo.Refus(raison ?: if (proches == null && prix == null) "Stations indisponibles pour l'instant." else "Aucune station trouvée autour.")
        }
        return ReponseGeo.Ok(PrixStations(liste.map { s -> trouvee(s, lf, ici, k) }, majA))
    }

    private fun trouvee(s: StationService, prix: List<StationService>?, ici: PointGeo, k: Carburant): StationTrouvee {
        val p = if (s.prix.isNotEmpty() || s.ruptures.isNotEmpty()) s else Stations.prixDe(prix.orEmpty(), s.position)
        return StationTrouvee(
            s.nom.ifBlank { s.marque.ifBlank { "Station-service" } }, s.position.lat, s.position.lon, Geodesie.distance(ici, s.position).roundToInt(),
            p?.prix?.get(k.code), p?.ruptures?.containsKey(k.code) == true, detourMin = s.detourMin,
        )
    }

    /** Les prix autour d'un point de la frise (la vignette d'une station) ; null : pas de réponse. */
    fun prixVignette(r: JsonObject): List<StationPrix>? =
        LectureGuidage.stationsPrix(r)?.map { StationPrix(it.position.lat, it.position.lon, it.adresse, it.ville, it.prix, it.ruptures.keys) }

    /** Les stations autour, avec un prix du carburant choisi, pour Igor (« la station la moins chère »). */
    fun stationsIgor(r: JsonObject, ici: PointGeo, k: Carburant): List<StationRoute> =
        LectureGuidage.stationsPrix(r).orEmpty().mapNotNull { s ->
            val p = s.prix[k.code] ?: return@mapNotNull null
            if (s.ruptures.containsKey(k.code)) return@mapNotNull null
            StationRoute(s.nom, p, Geodesie.distance(ici, s.position) / 1000, (s.detourMin ?: 0).toDouble(), s.position.lat, s.position.lon, k.code)
        }
}
