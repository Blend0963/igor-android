package work.igor.commun.sport

import work.igor.commun.montre.Formats
import kotlin.math.roundToInt

/** Une borne kilométrique sur le tracé. */
data class Borne(val km: Int, val lat: Double, val lon: Double)

object Bornes {
    /** Les écarts proposés dans les options (0 : sans bornes). */
    val PAS = listOf(0, 1, 2, 5)

    /** Le zoom à partir duquel la carte d'Igor Sport pose une borne à chaque kilomètre (croquis 164, planche C). */
    const val ZOOM_FINES = 13.0

    /** L'écart des bornes sur la carte d'Igor Sport : tous les 5 km de loin (ou zoom inconnu), tous les kilomètres de près. */
    fun pasSelonZoom(zoom: Double?): Int = if (zoom != null && zoom >= ZOOM_FINES) 1 else 5

    /** Une borne tous les [pasKm] kilomètres, jamais au départ ni au-delà de l'arrivée. */
    fun de(p: Profil, pasKm: Int): List<Borne> {
        if (pasKm <= 0) return emptyList()
        val out = ArrayList<Borne>()
        var km = pasKm
        while (km * 1000.0 < p.total) {
            val q = p.aDistance(km * 1000.0)
            out += Borne(km, q.lat, q.lon)
            km += pasKm
        }
        return out
    }
}

enum class SortePortion { Kilometre, Montee }

/** Une portion de la sortie : ses bornes en mètres, sa durée, son dénivelé (positif) et sa pente moyenne. */
data class PortionSport(
    val sorte: SortePortion, val titre: String, val debutM: Double, val finM: Double,
    val dureeS: Int, val deniveleM: Double, val pente: Double,
) {
    val longueurM: Double get() = finM - debutM
}

/**
 * Les portions automatiques (choix du 11 décembre 2026) : chaque kilomètre, et chaque montée de plus de [SEUIL_M] de
 * dénivelé. Une montée finit quand on est redescendu de [RETOUR_M] sous son sommet (le bruit de l'altitude du GPS ne
 * coupe pas une montée en deux).
 */
object Portions {
    const val SEUIL_M = 30.0
    const val RETOUR_M = 10.0
    /** Le bout qui reste après le dernier kilomètre n'est une portion que s'il fait au moins ça. */
    const val RESTE_MIN_M = 100.0

    fun toutes(p: Profil): List<PortionSport> = montees(p) + kilometres(p)

    fun kilometres(p: Profil): List<PortionSport> {
        val out = ArrayList<PortionSport>()
        var k = 0
        while ((k + 1) * 1000.0 <= p.total) { out += portion(p, SortePortion.Kilometre, "Kilomètre ${k + 1}", k * 1000.0, (k + 1) * 1000.0); k++ }
        val reste = p.total - k * 1000.0
        if (reste >= RESTE_MIN_M && k > 0) out += portion(p, SortePortion.Kilometre, "Les ${reste.roundToInt()} derniers mètres", k * 1000.0, p.total)
        return out
    }

    fun montees(p: Profil): List<PortionSport> {
        val pts = p.points.filter { it.alt != null }
        if (pts.size < 2) return emptyList()
        val out = ArrayList<PortionSport>()
        var bas = pts.first()
        var haut: PointProfil? = null
        fun garde(a: PointProfil, b: PointProfil) {
            out += portion(p, SortePortion.Montee, "Montée au km ${Formats.km(a.d)}", a.d, b.d)
        }
        for (q in pts) {
            val h = haut
            if (h == null) {
                if (q.alt!! <= bas.alt!!) bas = q
                else if (q.alt - bas.alt!! >= SEUIL_M) haut = q
            } else {
                if (q.alt!! > h.alt!!) haut = q
                else if (h.alt - q.alt >= RETOUR_M) { garde(bas, h); bas = q; haut = null }
            }
        }
        haut?.let { garde(bas, it) }
        return out
    }

    private fun portion(p: Profil, sorte: SortePortion, titre: String, de: Double, a: Double): PortionSport {
        val x = p.aDistance(de); val y = p.aDistance(a)
        val dz = if (x.alt != null && y.alt != null) y.alt - x.alt else 0.0
        val l = a - de
        return PortionSport(sorte, titre, de, a, (y.tS - x.tS).roundToInt(), if (sorte == SortePortion.Montee) dz else maxOf(0.0, denivelePositif(p, de, a)),
            if (l > 0) dz / l else 0.0)
    }

    /** Le dénivelé positif entre deux distances (les montées comptées seules). */
    private fun denivelePositif(p: Profil, de: Double, a: Double): Double {
        var s = 0.0
        var prec: Double? = null
        for (q in p.points) {
            if (q.d < de || q.d > a) continue
            val z = q.alt ?: continue
            prec?.let { if (z > it) s += z - it }
            prec = z
        }
        return s
    }
}
