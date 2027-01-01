package work.igor.commun.explorer.guidage

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.explorer.PointGeo
import work.igor.commun.guidage.Simplification
import work.igor.commun.guidage.TrameGuidageWire
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/*
 * Croquis 247 : les alertes sur la route suivie (accident, objet, véhicule arrêté, route ou voie fermée, travaux) et les
 * aires à droite de la route. igor-geo les cherche (`route_alertes`, `route_aires`) ; ici, ce qui part, ce qui se lit, ce
 * qui se dit et quand un détour se propose. Pur : ni réseau, ni horloge.
 */

/** Une alerte placée à [a] mètres du départ ; [boite] : ouest, sud, est, nord, ce qu'un détour évite. */
data class AlerteRoute(
    val id: String, val sorte: String, val texte: String, val detail: String?, val a: Double, val long: Int,
    val retardS: Int, val position: PointGeo, val signaleMs: Long?, val boite: List<Double>,
)

/** Une aire placée à [a] mètres du départ ; [gazole] : le prix du litre. */
data class AireRoute(
    val nom: String, val position: PointGeo, val a: Double, val restos: Int, val cafe: String?, val toilettes: Boolean, val gazole: Double?,
)

object AlertesRoute {
    const val PORTEE_ALERTES_M = 50_000.0
    const val PORTEE_AIRES_M = 120_000.0
    private const val POINTS = 400
    private const val DERRIERE_M = 500.0
    private const val MARGE_M = 5_000.0
    /** Une alerte ou une aire de la réponse se recale sur la trace entière à cette distance au plus. */
    private const val PRES_ALERTE_M = 300.0
    private const val PRES_AIRE_M = 600.0

    /** Ce qui se dit : ce qui demande un geste. Les travaux et les voies fermées restent à l'écran. */
    val DITES = setOf("accident", "danger", "panne", "ferme")

    /** La demande : la route devant seulement, 400 points au plus. null : plus rien devant. */
    fun corps(p: Parcours, ici: Double, portee: Double): JsonObject? {
        val ligne = Geodesie.morceau(p.trace, p.cumuls, max(0.0, ici - DERRIERE_M), min(p.total, ici + portee + MARGE_M))
        if (ligne.size < 2 || p.total - ici < DERRIERE_M) return null
        fun c(v: Double) = JsonPrimitive((v * 100_000).roundToLong() / 100_000.0)
        fun point(q: PointGeo) = JsonArray(listOf(c(q.lon), c(q.lat)))
        return JsonObject(mapOf(
            "v" to JsonPrimitive(1), "points" to JsonArray(Simplification.douglasPeucker(ligne, POINTS).map(::point)),
            "position" to point(Geodesie.pointA(p.trace, p.cumuls, ici)),
        ))
    }

    private fun JsonObject.nombre(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.mot(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.ifEmpty { null }
    private fun JsonObject.position(): PointGeo? {
        val lat = nombre("lat")?.takeIf { it in -90.0..90.0 } ?: return null
        val lon = nombre("lon")?.takeIf { it in -180.0..180.0 } ?: return null
        return PointGeo(lat, lon)
    }
    private fun liste(r: JsonObject, cle: String): List<JsonObject>? =
        if ((r["ok"] as? JsonPrimitive)?.booleanOrNull == false) null else (r[cle] as? JsonArray)?.mapNotNull { it as? JsonObject }?.take(24)

    /** Où tombe [q] sur la trace entière : le passage après la voiture, sinon ce que dit igor-geo. */
    private fun place(p: Parcours, q: PointGeo, pres: Double, ici: Double, m: Double): Double =
        (p.aLongDe(q, pres, ici + m - 2_000) ?: (ici + m)).coerceIn(0.0, p.total)

    /** Les alertes de la réponse, de la voiture vers l'arrivée ; null : pas de réponse utilisable (les anciennes restent). */
    fun alertes(r: JsonObject, p: Parcours, ici: Double): List<AlerteRoute>? = liste(r, "alertes")?.mapNotNull { o ->
        val id = o.mot("id")?.takeIf(ID::matches) ?: return@mapNotNull null
        val sorte = o.mot("sorte")?.takeIf { it in TrameGuidageWire.ALERTES } ?: return@mapNotNull null
        val q = o.position() ?: return@mapNotNull null
        val boite = (o["boite"] as? JsonArray)?.mapNotNull { e: JsonElement -> (e as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() } }?.takeIf { it.size == 4 && it[0] < it[2] && it[1] < it[3] } ?: emptyList()
        AlerteRoute(
            id, sorte, o.mot("texte")?.take(40) ?: NOMS.getValue(sorte), o.mot("detail")?.take(60), place(p, q, PRES_ALERTE_M, ici, o.nombre("m") ?: return@mapNotNull null),
            (o.nombre("long") ?: 0.0).coerceIn(0.0, 200_000.0).roundToInt(), (o.nombre("retard_s") ?: 0.0).coerceIn(0.0, 86_400.0).roundToInt(), q,
            (o["signale_ms"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 }, boite,
        )
    }?.sortedBy { it.a }

    fun aires(r: JsonObject, p: Parcours, ici: Double): List<AireRoute>? = liste(r, "aires")?.mapNotNull { o ->
        val q = o.position() ?: return@mapNotNull null
        AireRoute(
            o.mot("nom")?.take(60) ?: "Aire", q, place(p, q, PRES_AIRE_M, ici, o.nombre("m") ?: return@mapNotNull null), (o.nombre("restos") ?: 0.0).coerceIn(0.0, 50.0).roundToInt(),
            o.mot("cafe")?.takeIf { it in TrameGuidageWire.CAFES }, (o["toilettes"] as? JsonPrimitive)?.booleanOrNull == true,
            o.nombre("gazole")?.takeIf { it > 0 && it <= 10 },
        )
    }?.sortedBy { it.a }

    /** À quelle distance une alerte se dit : une minute avant, de 500 m à 2 km. */
    fun portee(vitesse: Double): Double = (vitesse * 60).coerceIn(500.0, 2_000.0)

    /** La première alerte à dire maintenant ; [dites] : les identifiants déjà dits. */
    fun aDire(l: List<AlerteRoute>, ici: Double, vitesse: Double, dites: Set<String>): AlerteRoute? =
        l.firstOrNull { it.sorte in DITES && it.id !in dites && it.a - ici in 0.0..portee(vitesse) }

    /** « Accident dans 1,8 kilomètres, voie de droite fermée. » */
    fun phrase(x: AlerteRoute, ici: Double): String =
        "${x.texte} dans ${Manoeuvres.dite(max(50.0, x.a - ici))}" + (x.detail?.let { ", $it" } ?: "") + "."

    // --- le détour ---
    const val RETARD_MIN_S = 300
    const val GAIN_MIN_S = 120
    /** Plus près, il n'y a souvent plus de sortie avant, et plus le temps de choisir. */
    const val DETOUR_MIN_M = 1_500.0
    /** Plus loin, l'autoradio ne la montre pas encore (la trame va à 30 km) : rien ne se propose. */
    const val DETOUR_MAX_M = 28_000.0
    private const val AUTOUR_M = 3_000.0

    /** Une alerte qui mérite de chercher une autre route ; une route fermée se contourne toute seule, comme aujourd'hui. */
    fun contournable(x: AlerteRoute, ici: Double): Boolean =
        x.sorte != "ferme" && x.retardS >= RETARD_MIN_S && x.a - ici in DETOUR_MIN_M..DETOUR_MAX_M && x.boite.size == 4

    /** La route [q] passe ailleurs que par l'alerte. */
    fun evite(q: Parcours, x: AlerteRoute): Boolean = (Geodesie.surLigne(x.position, q.trace)?.distance ?: Double.MAX_VALUE) > 200

    /** [trace] traverse une de ces [boites] (ouest, sud, est, nord). */
    fun traverse(trace: List<PointGeo>, boites: List<List<Double>>): Boolean = boites.any { b ->
        b.size == 4 && trace.zipWithNext().any { (p, q) ->
            // Le segment rogné par les quatre bords (Liang et Barsky) : reste-t-il quelque chose ?
            var de = 0.0; var a = 1.0
            fun rogne(d: Double, r: Double): Boolean { if (d == 0.0) return r >= 0; val t = r / d; if (d < 0) de = max(de, t) else a = minOf(a, t); return de <= a }
            val x = q.lon - p.lon; val y = q.lat - p.lat
            rogne(-x, p.lon - b[0]) && rogne(x, b[2] - p.lon) && rogne(-y, p.lat - b[1]) && rogne(y, b[3] - p.lat)
        }
    }

    /**
     * Les minutes de plus de l'autre route ([autreS] secondes d'ici à l'arrivée) par rapport à la route sans l'alerte ;
     * null : elle ne fait pas gagner [GAIN_MIN_S]. Le calculateur compte peut-être déjà ce retard dans ses bouchons : il
     * en est retiré.
     */
    fun autreMin(p: Parcours, ici: Double, x: AlerteRoute, autreS: Double): Int? {
        val compte = p.itineraire.bouchons.filter { p.aIndice(it.fin) >= x.a - AUTOUR_M && p.aIndice(it.debut) <= x.a + x.long + 200 }.sumOf { it.retardS }.coerceIn(0, x.retardS)
        val plus = autreS - (p.secondesRestantes(ici) - compte)
        return if (x.retardS - plus < GAIN_MIN_S) null else max(0, (plus / 60).roundToInt())
    }

    private val ID = Regex("^[a-z0-9]{1,24}$")
    private val NOMS = mapOf("accident" to "Accident", "danger" to "Danger", "panne" to "Véhicule arrêté", "ferme" to "Route fermée", "voie" to "Voie fermée", "travaux" to "Travaux")
}
