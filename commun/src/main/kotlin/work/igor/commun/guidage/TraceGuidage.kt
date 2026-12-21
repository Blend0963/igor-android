package work.igor.commun.guidage

// Croquis 157 (conception `architecture/2026-12-21-le-long-du-trajet.md`, § 4.2) : la route du téléphone, connue du
// cœur d'Igor, pour que « trouve-moi une station sur la route », dit à l'autoradio ou au téléphone, cherche sur la
// route suivie. `POST /site/app/guidage/trace` au début du guidage et à chaque recalcul, `DELETE` à la fin. Le site la
// garde en mémoire seulement, 3 h au plus. Rien d'Android ici.

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.explorer.PointGeo
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToLong

data class LieuTrace(val nom: String, val lat: Double, val lon: Double)

data class TraceGuidage(
    val seq: Long,
    val points: List<PointGeo>,
    val departMs: Long,
    val destination: LieuTrace,
    val etapes: List<LieuTrace>,
)

/** Une ligne réduite à [max] points au plus (Douglas–Peucker, tolérance augmentée jusqu'à tenir), les deux bouts gardés ; une ligne qui tient déjà reste telle quelle. */
object Simplification {
    fun douglasPeucker(points: List<PointGeo>, max: Int): List<PointGeo> {
        if (points.size <= max || points.size <= 2) return points
        var tol = 5.0
        var res = passe(points, tol)
        while (res.size > max && tol < 1e7) { tol *= 1.6; res = passe(points, tol) }
        if (res.size <= max) return res
        // Garde-fou : un pas régulier.
        val pas = (points.size - 1).toDouble() / (max - 1)
        return (0 until max).map { points[(it * pas).toInt().coerceAtMost(points.size - 1)] }
    }

    /** Une passe à [tol] mètres, sans récursion (une longue route ne fait pas déborder la pile). */
    private fun passe(p: List<PointGeo>, tol: Double): List<PointGeo> {
        val garde = BooleanArray(p.size)
        garde[0] = true; garde[p.size - 1] = true
        val pile = ArrayDeque<Pair<Int, Int>>()
        pile.addLast(0 to p.size - 1)
        val lat0 = Math.toRadians(p[0].lat)
        val kx = 111_320.0 * cos(lat0)
        val ky = 110_540.0
        while (pile.isNotEmpty()) {
            val (i, j) = pile.removeLast()
            if (j <= i + 1) continue
            val ax = p[i].lon * kx; val ay = p[i].lat * ky
            val bx = p[j].lon * kx; val by = p[j].lat * ky
            val dx = bx - ax; val dy = by - ay
            val l2 = dx * dx + dy * dy
            var loin = -1.0; var k = -1
            for (m in i + 1 until j) {
                val px = p[m].lon * kx; val py = p[m].lat * ky
                val d = if (l2 == 0.0) Math.hypot(px - ax, py - ay) else {
                    val t = (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0.0, 1.0)
                    Math.hypot(px - (ax + t * dx), py - (ay + t * dy))
                }
                if (d > loin) { loin = d; k = m }
            }
            if (loin > tol) { garde[k] = true; pile.addLast(i to k); pile.addLast(k to j) }
        }
        return p.filterIndexed { i, _ -> garde[i] }
    }
}

object TraceGuidageWire {
    const val MAX_POINTS = 400
    const val MAX_ETAPES = 3
    const val MAX_NOM = 60

    private fun cinq(v: Double): Double = (v * 100_000).roundToLong() / 100_000.0
    private fun valide(lat: Double, lon: Double) = lat.isFinite() && lon.isFinite() && abs(lat) <= 90 && abs(lon) <= 180

    private fun lieu(l: LieuTrace, sinon: String): JsonObject? {
        if (!valide(l.lat, l.lon)) return null
        val nom = TrameGuidageWire.propre(l.nom, MAX_NOM).trim().ifEmpty { sinon }
        return JsonObject(mapOf("nom" to JsonPrimitive(nom), "lat" to JsonPrimitive(cinq(l.lat)), "lon" to JsonPrimitive(cinq(l.lon))))
    }

    /** Le corps du contrat, ou null (moins de deux points, une coordonnée fausse). */
    fun body(t: TraceGuidage): ByteArray? {
        val pts = Simplification.douglasPeucker(t.points.filter { valide(it.lat, it.lon) }, MAX_POINTS)
        if (pts.size < 2 || t.seq < 0 || t.departMs < 0) return null
        val dest = lieu(t.destination, "Destination") ?: return null
        val m = linkedMapOf(
            "v" to JsonPrimitive(1),
            "seq" to JsonPrimitive(t.seq),
            "points" to JsonArray(pts.map { JsonArray(listOf(JsonPrimitive(cinq(it.lon)), JsonPrimitive(cinq(it.lat)))) }),
            "depart_ms" to JsonPrimitive(t.departMs),
            "destination" to dest,
        )
        val etapes = t.etapes.take(MAX_ETAPES).mapIndexedNotNull { i, e -> lieu(e, "Étape ${i + 1}") }
        if (etapes.isNotEmpty()) m["etapes"] = JsonArray(etapes)
        return JsonObject(m).toString().toByteArray()
    }
}

/**
 * Quand envoyer la trace, sans Android ni réseau : au début du guidage, à chaque nouvel itinéraire (recalcul, étape),
 * une fois l'heure (le site l'oublie après 3 h), une minute après un échec ; la retirer à la fin du guidage ou quand
 * le téléphone quitte la voiture.
 */
class SuiviTrace {
    sealed interface Suite {
        data object Rien : Suite
        data object Retirer : Suite
        data class Envoyer(val seq: Long) : Suite
    }

    private var vu: Any? = null
    private var envoyeA = 0L
    private var envoyee = false
    private var echecA: Long? = null
    private var seq = 0L

    fun tic(maintenant: Long, guide: Boolean, publie: Boolean, itineraire: Any?): Suite {
        if (!guide || !publie || itineraire == null) {
            if (!envoyee) return Suite.Rien
            envoyee = false; vu = null; echecA = null
            return Suite.Retirer
        }
        val e = echecA
        val du = when {
            itineraire !== vu -> true
            e != null -> maintenant - e >= REESSAI_MS
            else -> maintenant - envoyeA >= RENVOI_MS
        }
        if (!du) return Suite.Rien
        vu = itineraire; envoyeA = maintenant; envoyee = true; echecA = null
        seq = maxOf(seq + 1, maintenant)
        return Suite.Envoyer(seq)
    }

    /** L'envoi de la trace n'a pas abouti : retentée après [REESSAI_MS]. */
    fun echec(maintenant: Long) { echecA = maintenant }

    companion object {
        const val RENVOI_MS = 3_600_000L
        const val REESSAI_MS = 60_000L
    }
}
