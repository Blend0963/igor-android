package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.explorer.PointGeo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min

/**
 * « Retour à la maison sur le mur » (M2, éteint par défaut, réglé sur le site) : une séance finie près de la maison,
 * le site envoie aux tablettes `{"kind":"retour","points":[[lat,lon],...]}` (par le canal des messages). La tablette
 * montre le tracé seul — dessiné, sans fond de carte, sans aucun chiffre — en plein écran, [DUREE_MS], et un toucher
 * le ferme. Rien d'autre du message n'est lu : ni pouls, ni durée, ni distance. Pur.
 */
object RetourMur {
    const val DUREE_MS = 5 * 60_000L
    /** Le site simplifie à 300 points ; au-delà de [POINTS_MAX], le message est refusé. */
    const val POINTS_MAX = 500
    /** Un message de plus de 5 minutes (la tablette hors ligne) n'est plus montré : le site ne le garde pas plus longtemps. */
    const val FRAIS_MS = 5 * 60_000L

    /** Les points du message : au moins deux lisibles ; un point faux est sauté ; trop de points, rien. */
    fun points(o: JsonObject): List<PointGeo>? {
        val l = o["points"] as? JsonArray ?: return null
        if (l.size > POINTS_MAX) return null
        val p = l.mapNotNull { e ->
            val a = e as? JsonArray ?: return@mapNotNull null
            if (a.size != 2) return@mapNotNull null
            val la = (a[0] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
            val lo = (a[1] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
            if (la == null || lo == null || !la.isFinite() || !lo.isFinite() || la !in -90.0..90.0 || lo !in -180.0..180.0) null else PointGeo(la, lo)
        }
        return p.takeIf { it.size >= 2 }
    }

    /** [at] : l'heure du site (ms) à l'envoi, 0 si elle manque. */
    fun frais(at: Long, maintenant: Long): Boolean = at <= 0 || abs(maintenant - at) <= FRAIS_MS

    /**
     * Les points dans un cadre de [largeur] × [hauteur] (le nord en haut), [marge] tout autour : à l'échelle (le cosinus
     * de la latitude moyenne), sans déformer, centré.
     */
    fun projette(points: List<PointGeo>, largeur: Float, hauteur: Float, marge: Float): List<Pair<Float, Float>> {
        if (points.isEmpty()) return emptyList()
        val k = cos(points.map { it.lat }.average() * PI / 180)
        val xs = points.map { it.lon * k }
        val ys = points.map { it.lat }
        val x0 = xs.min(); val x1 = xs.max(); val y0 = ys.min(); val y1 = ys.max()
        val l = (largeur - 2 * marge).coerceAtLeast(1f)
        val h = (hauteur - 2 * marge).coerceAtLeast(1f)
        val dx = x1 - x0; val dy = y1 - y0
        val echelle = when {
            dx <= 0 && dy <= 0 -> 0.0
            dx <= 0 -> h / dy
            dy <= 0 -> l / dx
            else -> min(l / dx, h / dy)
        }
        val ox = marge + (l - dx * echelle) / 2
        val oy = marge + (h - dy * echelle) / 2
        return points.indices.map { i ->
            Pair((ox + (xs[i] - x0) * echelle).toFloat(), (oy + (y1 - ys[i]) * echelle).toFloat())
        }
    }
}
