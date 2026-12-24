package work.igor.commun.sport.montagne

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import work.igor.commun.explorer.PointGeo
import java.util.Base64
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sinh
import kotlin.math.tan

/*
 * Le vrai relief sous la montagne d'Igor Sport (croquis 207) : des carreaux d'altitudes publiques lus par igor-geo
 * (`GET relief?t=z/x/y` → {ok, alt : 256 × 256 entiers de 16 bits, du nord au sud, en base64}), assemblés en un bloc carré.
 * Seul le numéro d'un carreau sort du téléphone : ni la trace, ni la séance. Un carreau qui manque : pas de bloc, rien d'inventé.
 */

/** Un carreau de la grille mondiale des cartes. */
data class Carreau(val z: Int, val x: Int, val y: Int) {
    val cle: String get() = "$z/$x/$y"
}

/** Les altitudes (mètres) d'un carreau, 256 × 256, du nord au sud et d'ouest en est. */
class Altitudes(val m: ShortArray) {
    init { require(m.size == COTE * COTE) }

    companion object {
        const val COTE = 256

        /** La réponse d'igor-geo ; null si elle n'est pas un carreau entier. */
        fun lis(e: JsonElement): Altitudes? {
            val o = e as? JsonObject ?: return null
            if ((o["ok"] as? JsonPrimitive)?.booleanOrNull != true) return null
            val t = (o["alt"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            return runCatching { Base64.getDecoder().decode(t) }.getOrNull()?.let(::deOctets)
        }

        fun deOctets(b: ByteArray): Altitudes? {
            if (b.size != COTE * COTE * 2) return null
            return Altitudes(ShortArray(COTE * COTE) { i -> ((b[2 * i].toInt() and 255) or (b[2 * i + 1].toInt() shl 8)).toShort() })
        }
    }

    fun octets(): ByteArray = ByteArray(m.size * 2) { i -> (m[i / 2].toInt() shr (8 * (i % 2))).toByte() }
}

/**
 * Le carré de terrain d'un bloc : son [centre], son côté en kilomètres. Dans le bloc, x va vers l'est et y vers le sud, en
 * kilomètres depuis le coin nord-ouest.
 */
data class Emprise(val centre: PointGeo, val km: Double) {
    val z: Int = zoomPour(centre.lat, km)
    private val cx = colonne(centre.lon, z)
    private val cy = ligne(centre.lat, z)
    /** Le demi-côté, en carreaux. */
    private val d = km * 500 / metresParCarreau(centre.lat, z)

    val carreaux: List<Carreau> get() {
        val n = 1 shl z
        return (floor(cy - d).toInt()..floor(cy + d).toInt()).filter { it in 0 until n }
            .flatMap { y -> (floor(cx - d).toInt()..floor(cx + d).toInt()).map { x -> Carreau(z, Math.floorMod(x, n), y) } }
    }

    fun x(p: PointGeo): Double = (colonne(p.lon, z) - cx + d) / (2 * d) * km
    fun y(p: PointGeo): Double = (ligne(p.lat, z) - cy + d) / (2 * d) * km
    fun contient(p: PointGeo): Boolean = x(p) in 0.0..km && y(p) in 0.0..km
    fun point(x: Double, y: Double): PointGeo {
        val n = (1 shl z).toDouble()
        val c = cx - d + x / km * 2 * d
        val l = cy - d + y / km * 2 * d
        return PointGeo(Math.toDegrees(atan(sinh(PI * (1 - 2 * l / n)))), c / n * 360 - 180)
    }

    /** Le bloc : [n] × [n] altitudes en mètres ; null tant qu'un carreau manque. La mer est à plat, sans ses fonds. */
    fun assemble(lus: Map<Carreau, Altitudes>, n: Int = POINTS): Relief? {
        val liste = carreaux
        if (liste.isEmpty() || liste.any { it !in lus }) return null
        val monde = 1 shl z
        fun lis(px: Int, py: Int): Double {
            val y = py.coerceIn(0, monde * Altitudes.COTE - 1)
            val c = Carreau(z, Math.floorMod(Math.floorDiv(px, Altitudes.COTE), monde), y / Altitudes.COTE)
            // Au ras du bord, le voisin d'un pixel peut être dans un carreau que le bloc ne demande pas : le pixel lui-même.
            val a = lus[c] ?: return Double.NaN
            return a.m[(y % Altitudes.COTE) * Altitudes.COTE + Math.floorMod(px, Altitudes.COTE)].toDouble().coerceAtLeast(0.0)
        }
        val m = FloatArray(n * n)
        for (j in 0 until n) for (i in 0 until n) {
            val gx = (cx - d + i / (n - 1.0) * 2 * d) * Altitudes.COTE - 0.5
            val gy = (cy - d + j / (n - 1.0) * 2 * d) * Altitudes.COTE - 0.5
            val a = floor(gx).toInt(); val b = floor(gy).toInt(); val u = gx - a; val v = gy - b
            val coins = doubleArrayOf(lis(a, b), lis(a + 1, b), lis(a, b + 1), lis(a + 1, b + 1))
            val sur = coins.firstOrNull { !it.isNaN() } ?: return null
            for (k in coins.indices) if (coins[k].isNaN()) coins[k] = sur
            m[j * n + i] = ((coins[0] * (1 - u) + coins[1] * u) * (1 - v) + (coins[2] * (1 - u) + coins[3] * u) * v).toFloat()
        }
        return Relief(this, n, m)
    }

    companion object {
        /** Les points d'un côté du bloc (croquis 207) : assez pour les crêtes, assez peu pour un téléphone. */
        const val POINTS = 321
        const val ZOOM_MIN = 4
        const val ZOOM_MAX = 13
        /** Les côtés possibles, en km : les deux du croquis, puis de plus grands pour une longue sortie. */
        val COTES = listOf(11.0, 24.0, 48.0, 96.0, 192.0, 384.0)

        private fun colonne(lon: Double, z: Int) = (lon + 180) / 360 * (1 shl z)
        private fun ligne(lat: Double, z: Int) = (1 - asinh(tan(Math.toRadians(lat.coerceIn(-85.0, 85.0)))) / PI) / 2 * (1 shl z)
        internal fun colonneDe(p: PointGeo, z: Int) = colonne(p.lon, z)
        internal fun ligneDe(p: PointGeo, z: Int) = ligne(p.lat, z)
        private fun metresParCarreau(lat: Double, z: Int) = 40075016.7 * cos(Math.toRadians(lat.coerceIn(-85.0, 85.0))) / (1 shl z)

        /** Le plus petit zoom dont les pixels sont aussi fins que la grille du bloc : le moins de carreaux possible. */
        fun zoomPour(lat: Double, km: Double): Int = (ZOOM_MIN..ZOOM_MAX).firstOrNull {
            metresParCarreau(lat, it) / Altitudes.COTE <= km * 1000 / (POINTS - 1)
        } ?: ZOOM_MAX

        /** Le plus petit bloc où ces points tiennent à l'aise ; null sans point, ou s'ils couvrent un pays entier. */
        fun autour(points: List<PointGeo>, marge: Double = 1.3): Emprise? {
            if (points.isEmpty()) return null
            val c = PointGeo((points.minOf { it.lat } + points.maxOf { it.lat }) / 2, (points.minOf { it.lon } + points.maxOf { it.lon }) / 2)
            for (km in COTES) {
                val e = Emprise(c, km); val bord = km * (1 - 1 / marge) / 2
                if (points.all { e.x(it) in bord..(km - bord) && e.y(it) in bord..(km - bord) }) return e
            }
            return null
        }
    }
}

/** Un bloc assemblé : ses altitudes en mètres, [n] × [n]. */
class Relief(val emprise: Emprise, val n: Int, val m: FloatArray) {
    val min: Float = m.min()
    val max: Float = m.max()
}
