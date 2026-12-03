package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.PointGeo
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Une zone de mauvais temps sur le trajet, de [a] à [b] mètres du départ (routeWeatherOf). */
data class ZoneMeteo(val a: Double, val b: Double, val sorte: String, val nom: String, val conseil: String, val eta: Long?, val temperature: Double?)

/** Le temps du trajet : ses zones et l'arrivée. */
data class MeteoTrajet(val zones: List<ZoneMeteo>, val arrivee: MeteoPoint?) {
    /** La pire zone (orage, neige, verglas, brouillard, pluie, vent). */
    fun pire(): ZoneMeteo? = zones.minByOrNull { PIRE.indexOf(it.sorte).let { i -> if (i < 0) 99 else i } }

    companion object { val PIRE = listOf("storm", "snow", "ice", "fog", "rain", "wind") }
}

/** La météo du trajet (route_weather), comme routeWeatherOf : un point tous les 40 km environ, à son heure de passage. */
object MeteoDuTrajet {
    /** Les points demandés : [lat, lon, instant en secondes], de [depuis] à la fin, [n] au plus (12). */
    fun points(p: Parcours, depuis: Double, maintenantS: Double, n: Int = 12): Pair<List<DoubleArray>, List<Double>> {
        val reste = max(0.0, p.total - depuis)
        val duree = if (p.duree > 0) p.duree else p.total / 20
        val k = max(2, min(n, (reste / 40_000).roundToInt() + 1))
        val pts = mutableListOf<DoubleArray>(); val ds = mutableListOf<Double>()
        for (j in 0 until k) {
            val d = depuis + reste * j / (k - 1)
            var m = 1
            while (m < p.cumuls.size - 1 && p.cumuls[m] < d) m++
            val q = p.trace[m]
            ds += d
            pts += doubleArrayOf(q.lat, q.lon, maintenantS + duree * max(0.0, d - depuis) / max(1.0, p.total))
        }
        return pts to ds
    }

    /** Les réponses → zones (une zone va de mi-chemin du point d'avant à mi-chemin du suivant ; les mêmes se joignent). */
    fun zones(p: Parcours, depuis: Double, ds: List<Double>, reponse: List<MeteoPoint>): MeteoTrajet {
        val reste = max(0.0, p.total - depuis)
        val pas = if (ds.size > 1) reste / (ds.size - 1) else reste
        val zones = mutableListOf<ZoneMeteo>()
        reponse.forEachIndexed { i, q ->
            val sorte = q.danger ?: return@forEachIndexed
            val d = ds.getOrNull(i) ?: return@forEachIndexed
            val a = max(depuis, d - pas / 2); val b = min(p.total, d + pas / 2)
            val z = zones.lastOrNull()
            if (z != null && z.sorte == sorte && a <= z.b + 1) zones[zones.size - 1] = z.copy(b = b, temperature = listOfNotNull(z.temperature, q.temperature).minOrNull())
            else zones += ZoneMeteo(a, b, sorte, q.dangerNom, q.conseil, q.eta, q.temperature)
        }
        return MeteoTrajet(zones, reponse.lastOrNull())
    }

    /** « pluie sur 12 km vers 15:20 · arrivée 8 °C couvert » : la ligne météo d'un choix. */
    fun texte(m: MeteoTrajet, heure: (Long) -> String): String {
        val parts = mutableListOf<String>()
        m.pire()?.let { z -> parts += z.nom + " sur " + Manoeuvres.metres(z.b - z.a) + (z.eta?.let { " vers " + heure(it * 1000) } ?: "") }
        m.arrivee?.let { a -> parts += ("arrivée " + (a.temperature?.let { "${it.roundToInt()} °C" } ?: "") + (if (a.texte.isNotEmpty()) " " + a.texte.lowercase() else "")).trim() }
        return parts.joinToString(" · ")
    }
}

/** L'alerte radar montrée : « Radar · 80 », sa distance, la barre (0 → 1 en approchant), et sa phrase. */
data class AlerteRadar(val radar: Radar, val distance: Double, val limite: Int?, val titre: String, val voix: String, val barre: Double, val respecte: Boolean)

/** Les radars sur le chemin (alertTick) : 1 km au-dessus de 90 km/h, sinon 500 m ; à moins de 25 m de la route. */
object Radars {
    const val LARGEUR_M = 25.0
    /** Au-dessous (2,5 m/s, 9 km/h), on manœuvre : pas d'alerte. */
    const val LENT = 2.5

    fun portee(kmh: Double) = if (kmh > 90) 1000.0 else 500.0

    fun devant(p: Parcours, a: Double, radars: List<Radar>, vitesse: Double, limite: Int?): AlerteRadar? {
        if (vitesse < LENT) return null
        val kmh = vitesse * 3.6
        var meilleur: Pair<Radar, Double>? = null
        for (r in radars) {
            val ra = p.aLongDe(r.position, LARGEUR_M) ?: continue
            val d = ra - a
            if (d <= 0 || d > 5000) continue
            if (meilleur == null || d < meilleur.second) meilleur = r to d
        }
        val (r, d) = meilleur ?: return null
        val portee = portee(kmh)
        if (d > portee) return null
        val l = if (r.sansVitesse) null else limite
        return AlerteRadar(r, d, l, r.quoi + (l?.let { " · $it" } ?: ""),
            r.quoi + " à " + Manoeuvres.dite(max(50.0, d)) + (l?.let { ", limité à $it" } ?: ""), 1 - d / portee,
            r.sansVitesse || (l != null && kmh <= l + 2))
    }
}

/** La limitation montrée (overlays) : celle de la route, sinon celle de TomTom (car_limit) ; dépassée au-delà de +3. */
data class Limitation(val kmh: Int?, val source: String, val depassee: Boolean)

/**
 * Les sources de la limitation, dans l'ordre du site : les limites de l'itinéraire (quand on est dessus), puis
 * car_limit (TomTom), demandé au plus toutes les 10 s et 300 fois par trajet, gardé pour la route à moins de 1,5 km.
 * Le site lit aussi les voies d'OpenStreetMap (Overpass) et en tire une supposition (20 en zone de rencontre, 50 en
 * rue résidentielle) : pas ici (Overpass n'est pas derrière igor-geo).
 */
class Limiteur(private val intervalleMs: Long = 10_000, private val plafond: Int = 300) {
    private var demandeA = Long.MIN_VALUE / 2
    private var demandes = 0
    private var tomtom: Pair<Int?, PointGeo>? = null

    fun doitDemander(maintenant: Long, p: PointGeo): Boolean {
        val t = tomtom
        if (t != null && Geodesie.distance(t.second, p) < 300) return false
        if (demandes >= plafond || maintenant - demandeA < intervalleMs) return false
        demandeA = maintenant; demandes++
        return true
    }

    fun recois(kmh: Int?, ou: PointGeo) { tomtom = kmh to ou }

    fun nouveauTrajet() { demandes = 0; tomtom = null }

    fun limitation(route: Int?, surLaRoute: Boolean, p: PointGeo?, vitesse: Double): Limitation {
        val t = tomtom?.takeIf { p != null && Geodesie.distance(it.second, p) < 1500 }?.first
        val (v, src) = when {
            route != null && surLaRoute -> route to "route"
            t != null -> t to "tomtom"
            else -> null to ""
        }
        return Limitation(v, src, v != null && (vitesse * 3.6).roundToInt() > v + 3)
    }
}

/** La voix du guidage : tout, les alertes seulement, ou muette (bouton « Voix » : tout → alertes → muet). */
enum class ModeVoix(val cle: String, val nom: String, val detail: String) {
    TOUT("all", "Tout", "virages, radars et alertes"),
    ALERTES("alerts", "Alertes", "radars, péages, météo, sans les virages"),
    MUET("off", "Muet", "rien n'est dit");

    fun suivant() = entries[(ordinal + 1) % entries.size]

    /** Un virage ne se dit qu'en « Tout » ; une alerte aussi en « Alertes ». */
    fun dit(sorte: SorteAnnonce) = when (this) { TOUT -> true; ALERTES -> sorte != SorteAnnonce.VIRAGE; MUET -> false }

    companion object { fun lis(c: String?) = entries.firstOrNull { it.cle == c } ?: TOUT }
}

enum class SorteAnnonce { VIRAGE, ALERTE }

data class Annonce(val texte: String, val sorte: SorteAnnonce)
