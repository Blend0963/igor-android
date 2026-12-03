package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.PointGeo
import java.util.Locale

/** Les carburants (GPS_FUELS), dans l'ordre du bouton. */
enum class Carburant(val cle: String, val nom: String) {
    GAZOLE("gazole", "Gazole"), E10("e10", "SP95-E10"), SP95("sp95", "SP95"), SP98("sp98", "SP98"), E85("e85", "Superéthanol"), GPLC("gplc", "GPLc");

    fun suivant() = entries[(ordinal + 1) % entries.size]

    companion object { fun lis(c: String?) = entries.firstOrNull { it.cle == c } ?: GAZOLE }
}

/** Le tri de la liste (« sur le trajet » seulement quand on est guidé). */
enum class TriStations(val nom: String) { TRAJET("sur le trajet"), PROCHES("les plus proches"), PRIX("les moins chères") }

/** Une ligne de la liste : la station, sa distance, sa place sur le trajet, le prix du carburant choisi ou sa rupture. */
data class LigneStation(val station: StationService, val distance: Double?, val surLeTrajet: Double?, val prix: Double?, val rupture: String?, val moinsChere: Boolean) {
    /** « sur le trajet · 4,2 km · détour +3 min · Aire de Limours ». */
    val detail: String get() = listOfNotNull(
        surLeTrajet?.let { "sur le trajet · " + Manoeuvres.metres(it) } ?: distance?.let(Manoeuvres::metres),
        station.detourMin?.let { "détour +$it min" } ?: station.minutes?.let { "$it min" },
        station.aireDeService.ifEmpty { station.adresse.ifEmpty { station.ville } }.ifEmpty { null },
    ).joinToString(" · ")

    val prixTexte: String get() = when {
        prix != null -> "%.3f".format(Locale.ROOT, prix).replace('.', ',') + " €"
        rupture != null -> "rupture"
        else -> "n/a"
    }
}

/** Les stations-service (openFuel, renderFuel, nearestFuel). */
object Stations {
    /** La station du flux du ministère à moins de 500 m d'un lieu : ses prix (nearestFuel). */
    fun prixDe(prix: List<StationService>, ou: PointGeo): StationService? =
        prix.map { it to Geodesie.distance(it.position, ou) }.filter { it.second < 500 }.minByOrNull { it.second }?.first

    /**
     * Les stations à montrer : celles d'OpenStreetMap (car_nearby) avec les prix du ministère (car_fuel) ; sans elles,
     * les stations du ministère qui disent quelque chose (prix ou rupture), sur le trajet d'abord ; [surTrajet] dit où
     * une station tombe sur le trajet (400 m), ou null.
     */
    fun liste(proches: List<StationService>?, prix: List<StationService>?, ici: PointGeo, surTrajet: (PointGeo) -> Double?): List<StationService> {
        if (!proches.isNullOrEmpty()) return proches
        if (prix.isNullOrEmpty()) return emptyList()
        return prix.filter { it.prix.isNotEmpty() || it.ruptures.isNotEmpty() }
            .map { Triple(it, surTrajet(it.position), Geodesie.distance(ici, it.position)) }
            .sortedWith(compareBy<Triple<StationService, Double?, Double>> { it.second == null }.thenBy { it.second ?: it.third })
            .take(15).map { it.first }
    }

    fun lignes(stations: List<StationService>, prix: List<StationService>?, ici: PointGeo?, carburant: Carburant, tri: TriStations, surTrajet: (PointGeo) -> Double?): List<LigneStation> {
        val l = stations.map { s ->
            val p = if (s.prix.isNotEmpty() || s.ruptures.isNotEmpty()) s else prixDe(prix.orEmpty(), s.position)
            LigneStation(s, ici?.let { Geodesie.distance(it, s.position) }, surTrajet(s.position), p?.prix?.get(carburant.cle), p?.ruptures?.get(carburant.cle), false)
        }
        val trie = when (tri) {
            TriStations.PRIX -> l.sortedWith(compareBy<LigneStation> { it.prix == null }.thenBy { it.prix ?: 0.0 }.thenBy { it.distance ?: 0.0 })
            TriStations.PROCHES -> l.sortedBy { it.distance ?: Double.MAX_VALUE }
            TriStations.TRAJET -> l.sortedWith(compareBy<LigneStation> { it.surLeTrajet == null }.thenBy { it.surLeTrajet ?: 0.0 })
        }
        val min = trie.mapNotNull { it.prix }.minOrNull()
        return trie.map { it.copy(moinsChere = min != null && it.prix == min) }
    }
}

/** La pastille « Partir à l'heure » (gps-leave-on-time.js), lue du capteur sensor.igor_prochain_depart. */
data class ProchainDepart(
    /** L'heure où partir (l'état du capteur), en ms. */
    val partirA: Long,
    val destination: PointGeo,
    val resume: String,
    val lieu: String,
    /** L'heure du rendez-vous, en ms (ou null). */
    val debut: Long?,
    val trajetMin: Int?,
    val aPied: Boolean,
) {
    val nom: String get() = resume.ifBlank { lieu }.ifBlank { "Rendez-vous" }.take(40)

    /** Les minutes avant de partir (arrondies), négatives une fois l'heure passée. */
    fun minutes(maintenant: Long): Long = Math.round((partirA - maintenant) / 60_000.0)

    /** Visible de 90 min avant à 20 min après l'heure de départ. */
    fun visible(maintenant: Long): Boolean = minutes(maintenant) in -20..90

    fun urgent(maintenant: Long) = minutes(maintenant) <= 5

    /** « Dîner chez Paul à 20 h 00 ». */
    fun titre(heure: (Long) -> String): String = nom + (debut?.let { " à " + heure(it) } ?: "")

    /** « Partir dans 25 min, à 19 h 35 · 20 min de route » / « Partez maintenant · … ». */
    fun detail(maintenant: Long, heure: (Long) -> String): String {
        val m = minutes(maintenant)
        return (if (m <= 0) "Partez maintenant" else "Partir dans $m min, à ${heure(partirA)}") +
            (trajetMin?.let { " · $it min " + if (aPied) "à pied" else "de route" } ?: "")
    }
}
