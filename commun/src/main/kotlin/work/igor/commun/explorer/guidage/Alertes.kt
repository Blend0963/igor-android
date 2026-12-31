package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.PointGeo
import kotlin.math.ceil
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

/**
 * La météo du trajet (route_weather), comme routeWeatherOf : un point tous les 40 km environ, à son heure de passage.
 * En guidage (croquis 79), [pointsSerres] : tous les 5 km sur les 30 premiers km (la frise), puis le reste du budget.
 */
object MeteoDuTrajet {
    /** Le plafond de route_weather côté igor-geo (13 points sont refusés). */
    const val MAX_POINTS = 12
    /** Les 30 premiers km, relevés tous les 5 km. */
    const val PRES_M = 30_000.0
    const val PAS_PRES_M = 5_000.0

    /** Les points demandés : [lat, lon, instant en secondes], de [depuis] à la fin, [n] au plus (12), régulièrement espacés. */
    fun points(p: Parcours, depuis: Double, maintenantS: Double, n: Int = MAX_POINTS): Pair<List<DoubleArray>, List<Double>> {
        val reste = max(0.0, p.total - depuis)
        val k = max(2, min(n, (reste / 40_000).roundToInt() + 1))
        return releves(p, depuis, maintenantS, (0 until k).map { j -> depuis + reste * j / (k - 1) })
    }

    /**
     * Les points du guidage : tous les 5 km sur les 30 premiers km après [depuis], puis le reste du trajet en autant de
     * pas que le budget en laisse (5 km au moins), et toujours l'arrivée. 12 points au plus.
     */
    fun pointsSerres(p: Parcours, depuis: Double, maintenantS: Double): Pair<List<DoubleArray>, List<Double>> {
        val reste = max(0.0, p.total - depuis)
        val ds = mutableListOf<Double>()
        var d = 0.0
        while (d < min(PRES_M, reste) - 1) { ds += depuis + d; d += PAS_PRES_M }
        if (reste <= PRES_M) ds += depuis + reste
        else {
            ds += depuis + PRES_M
            val loin = reste - PRES_M
            val k = ceil(loin / PAS_PRES_M).toInt().coerceIn(1, max(1, MAX_POINTS - ds.size))
            for (j in 1..k) ds += depuis + PRES_M + loin * j / k
        }
        if (ds.size == 1) ds += depuis + reste
        return releves(p, depuis, maintenantS, ds)
    }

    private fun releves(p: Parcours, depuis: Double, maintenantS: Double, ds: List<Double>): Pair<List<DoubleArray>, List<Double>> {
        val duree = if (p.duree > 0) p.duree else p.total / 20
        val pts = ds.map { d ->
            var m = 1
            while (m < p.cumuls.size - 1 && p.cumuls[m] < d) m++
            val q = p.trace[m]
            doubleArrayOf(q.lat, q.lon, maintenantS + duree * max(0.0, d - depuis) / max(1.0, p.total))
        }
        return pts to ds
    }

    /**
     * Les réponses → zones : un relevé vaut de mi-chemin du relevé d'avant à mi-chemin du suivant (les relevés serrés
     * mettent la fin d'une zone à 2,5 km au plus de la vraie près de la voiture) ; les mêmes se joignent.
     */
    fun zones(p: Parcours, depuis: Double, ds: List<Double>, reponse: List<MeteoPoint>): MeteoTrajet {
        val zones = mutableListOf<ZoneMeteo>()
        reponse.forEachIndexed { i, q ->
            val sorte = q.danger ?: return@forEachIndexed
            val d = ds.getOrNull(i) ?: return@forEachIndexed
            val a = if (i == 0) depuis else max(depuis, (ds[i - 1] + d) / 2)
            val b = ds.getOrNull(i + 1)?.let { min(p.total, (d + it) / 2) } ?: p.total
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

/**
 * La vitesse à tenir devant chaque radar : la liste officielle ne la dit pas. C'est la limite de la route **au radar**,
 * jamais celle de la route où l'on roule (à 130, un radar plus loin peut être à 110) : celle de l'itinéraire ; à défaut
 * celle de car_limit, demandée une fois au point du radar, dans le sens de la route. Inconnue, rien n'est montré.
 */
class LimitesRadars {
    /** Par position : les numéros des radars du trajet recommencent à chaque recalcul. */
    @Volatile private var connues: Map<PointGeo, Int?> = emptyMap()
    private val essais = mutableMapOf<PointGeo, Int>()
    private var demandeA = Long.MIN_VALUE / 2

    /** La limite au radar [r], à [ra] mètres du départ ; null : sans vitesse, ou inconnue. */
    fun de(p: Parcours, r: Radar, ra: Double): Int? = if (r.sansVitesse) null else (p.limiteA(ra) ?: connues[r.position])?.takeIf { it in 5..150 }

    /** « Radar fixe · 110 » : son nom sur la frise, avec sa limite si elle est connue. */
    fun nom(p: Parcours, r: Radar, ra: Double): String = r.quoi.ifBlank { "Radar" } + (de(p, r, ra)?.let { " · $it" } ?: "")

    /** Le prochain radar dont il faut demander la limite, et le cap de la route à cet endroit ; null : rien à demander. */
    fun aDemander(p: Parcours, a: Double, radars: List<Radar>, maintenant: Long): Pair<PointGeo, Double>? {
        if (maintenant - demandeA < INTERVALLE_MS) return null
        demandeA = maintenant
        val (r, cap) = radars.mapNotNull { r ->
            if (r.sansVitesse || r.position in connues || (essais[r.position] ?: 0) >= ESSAIS) return@mapNotNull null
            val s = Geodesie.passages(r.position, p.trace, max = Radars.LARGEUR_M).let { l -> l.firstOrNull { p.aLong(it) > a } ?: l.lastOrNull() } ?: return@mapNotNull null
            val ra = p.aLong(s)
            if (ra <= a || ra - a > AVANCE_M || p.limiteA(ra) != null) null else Triple(ra, r, s.cap)
        }.minByOrNull { it.first }?.let { it.second to it.third } ?: return null
        essais[r.position] = (essais[r.position] ?: 0) + 1
        return r.position to cap
    }

    /** La réponse de car_limit au radar [ou] (null : la route n'y a pas de limite connue). Un échec ne se note pas : il sera redemandé. */
    fun recois(kmh: Int?, ou: PointGeo) { connues = connues + (ou to kmh) }

    companion object {
        /** Demandée assez tôt pour que l'annonce, à 1 km, la dise. */
        const val AVANCE_M = 3_000.0
        const val INTERVALLE_MS = 5_000L
        const val ESSAIS = 3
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

    fun devant(p: Parcours, a: Double, radars: List<Radar>, vitesse: Double, limites: LimitesRadars = LimitesRadars()): AlerteRadar? {
        if (vitesse < LENT) return null
        val kmh = vitesse * 3.6
        var meilleur: Pair<Radar, Double>? = null
        for (r in radars) {
            val ra = p.aLongDe(r.position, LARGEUR_M, a) ?: continue
            val d = ra - a
            if (d <= 0 || d > 5000) continue
            if (meilleur == null || d < meilleur.second) meilleur = r to d
        }
        val (r, d) = meilleur ?: return null
        val portee = portee(kmh)
        if (d > portee) return null
        val l = limites.de(p, r, a + d)
        return AlerteRadar(r, d, l, r.quoi + (l?.let { " · $it" } ?: ""),
            r.quoi + " à " + Manoeuvres.dite(max(50.0, d)) + (l?.let { ", limité à $it" } ?: ""), 1 - d / portee,
            r.sansVitesse || (l != null && kmh <= l + 2))
    }
}

/** La limitation montrée (overlays) : celle de la route, sinon celle de TomTom (car_limit) ; dépassée au-delà de +3. */
data class Limitation(val kmh: Int?, val source: String, val depassee: Boolean)

/**
 * Les sources de la limitation, dans l'ordre du site : les limites de l'itinéraire (quand on est dessus), puis
 * car_limit (TomTom). Pour suivre la route en direct (une sortie à 90, puis l'autoroute à 130) : demandé toutes les
 * 5 s au plus, dès 150 m parcourus, et gardé à moins de 500 m ; plus tôt (sans attendre les 150 m) quand on roule
 * nettement plus vite que la limite gardée (une valeur périmée, celle de la bretelle) ; 1 500 fois par trajet au plus.
 * Le site lit aussi les voies d'OpenStreetMap (Overpass) et en tire une supposition (20 en zone de rencontre, 50 en
 * rue résidentielle) : pas ici (Overpass n'est pas derrière igor-geo).
 */
class Limiteur(private val intervalleMs: Long = 5_000, private val plafond: Int = 1_500) {
    private var demandeA = Long.MIN_VALUE / 2
    private var demandes = 0
    private var tomtom: Pair<Int?, PointGeo>? = null

    /** [vitesse] en m/s (null : inconnue). */
    fun doitDemander(maintenant: Long, p: PointGeo, vitesse: Double? = null): Boolean {
        if (demandes >= plafond || maintenant - demandeA < intervalleMs) return false
        val t = tomtom
        val perimee = t?.first != null && vitesse != null && vitesse * 3.6 > t.first!! + ECART_PERIME
        if (t != null && !perimee && Geodesie.distance(t.second, p) < REDEMANDE_M) return false
        demandeA = maintenant; demandes++
        return true
    }

    fun recois(kmh: Int?, ou: PointGeo) { tomtom = kmh to ou }

    fun nouveauTrajet() { demandes = 0; tomtom = null }

    fun limitation(route: Int?, surLaRoute: Boolean, p: PointGeo?, vitesse: Double): Limitation {
        val t = tomtom?.takeIf { p != null && Geodesie.distance(it.second, p) < GARDE_M }?.first
        val (v, src) = when {
            route != null && surLaRoute -> route to "route"
            t != null -> t to "tomtom"
            else -> null to ""
        }
        return Limitation(v, src, v != null && (vitesse * 3.6).roundToInt() > v + 3)
    }

    companion object {
        /** Redemandé après 150 m ; gardé à moins de 500 m. */
        const val REDEMANDE_M = 150.0
        const val GARDE_M = 500.0
        /** Plus de 25 km/h au-dessus de la limite gardée : sans doute celle d'une autre route. */
        const val ECART_PERIME = 25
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
