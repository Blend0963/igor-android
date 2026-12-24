package work.igor.commun.sport.montagne

import work.igor.commun.explorer.PointGeo
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

/**
 * Les départs d'une tuile d'Igor Sport (`sport/tuiles/z/x/y.pbf`, couche « departs »), lus sans moteur de carte : le bloc de
 * montagne montre les mêmes parcours que la carte. Format « vector tile » de Mapbox, au plus juste : un point et ses
 * attributs simples. Une tuile abîmée ne donne rien ; aucune taille annoncée n'est crue sans vérifier.
 */
object TuileDeparts {
    /** À ce zoom, igor-geo ne regroupe plus les départs. */
    const val ZOOM = 12
    private const val OCTETS_MAX = 4 * 1024 * 1024
    private const val DEPARTS_MAX = 5000

    data class Depart(val point: PointGeo, val attributs: Map<String, Any>) {
        fun texte(k: String): String? = attributs[k] as? String
        fun reel(k: String): Double? = (attributs[k] as? Number)?.toDouble()
    }

    fun lis(octets: ByteArray, c: Carreau): List<Depart> = runCatching {
        val b = if (octets.size > 2 && octets[0] == 0x1f.toByte() && octets[1] == 0x8b.toByte()) deplie(octets) else octets
        val r = ArrayList<Depart>()
        Lecteur(b).champs { n, l -> if (n == 3) couche(l.bloc(), c, r) else l.passe() }
        r as List<Depart>
    }.getOrDefault(emptyList())

    /** Au plus [OCTETS_MAX] (pas de readNBytes : Android 13 au moins). */
    private fun deplie(o: ByteArray): ByteArray = GZIPInputStream(ByteArrayInputStream(o)).use { g ->
        val r = ByteArrayOutputStream(); val b = ByteArray(16 * 1024)
        while (true) { val n = g.read(b); if (n < 0) break; r.write(b, 0, n); require(r.size() <= OCTETS_MAX) }
        r.toByteArray()
    }

    private fun couche(l: Lecteur, c: Carreau, r: MutableList<Depart>) {
        var nom = ""; var cote = 4096; val cles = ArrayList<String>(); val valeurs = ArrayList<Any>(); val traits = ArrayList<Lecteur>()
        l.champs { n, x -> when (n) { 1 -> nom = x.texte(); 2 -> traits += x.bloc(); 3 -> cles += x.texte(); 4 -> valeurs += valeur(x.bloc()); 5 -> cote = x.entier().toInt(); else -> x.passe() } }
        if (nom != "departs" || cote <= 0) return
        for (t in traits) {
            if (r.size >= DEPARTS_MAX) return
            var sorte = 0; val etiquettes = ArrayList<Int>(); val g = ArrayList<Int>()
            t.champs { n, x -> when (n) { 2 -> x.bloc().tous { etiquettes += it }; 3 -> sorte = x.entier().toInt(); 4 -> x.bloc().tous { g += it }; else -> x.passe() } }
            // Un point seul : l'ordre « va à », puis deux nombres en zigzag.
            if (sorte != 1 || g.size < 3 || g[0] and 7 != 1) continue
            val x = c.x + zigzag(g[1]) / cote.toDouble(); val y = c.y + zigzag(g[2]) / cote.toDouble()
            // La marge d'une tuile répète les départs de ses voisines : chacun n'est pris que dans la sienne.
            if (x < c.x || x >= c.x + 1 || y < c.y || y >= c.y + 1) continue
            val monde = (1 shl c.z).toDouble()
            val a = HashMap<String, Any>()
            for (k in 0 until etiquettes.size - 1 step 2) { val cle = cles.getOrNull(etiquettes[k]) ?: continue; a[cle] = valeurs.getOrNull(etiquettes[k + 1]) ?: continue }
            r += Depart(PointGeo(Math.toDegrees(atan(sinh(PI * (1 - 2 * y / monde)))), x / monde * 360 - 180), a)
        }
    }

    private fun zigzag(v: Int) = (v ushr 1) xor -(v and 1)

    private fun valeur(l: Lecteur): Any {
        var v: Any = ""
        l.champs { n, x -> v = when (n) {
            1 -> x.texte(); 2 -> Float.fromBits(x.fixe(4).toInt()).toDouble(); 3 -> Double.fromBits(x.fixe(8)); 4, 5 -> x.entier()
            6 -> x.entier().let { (it ushr 1) xor -(it and 1) }; 7 -> x.entier() != 0L; else -> { x.passe(); v } } }
        return v
    }

    /** Un message « protobuf » : lu dans ses bornes, jamais au-delà. */
    private class Lecteur(private val b: ByteArray, private var p: Int = 0, private val fin: Int = b.size) {
        private var sorte = 0
        fun champs(f: (Int, Lecteur) -> Unit) { while (p < fin) { val k = entier(); sorte = (k and 7).toInt(); f((k ushr 3).toInt(), this) } }
        fun tous(f: (Int) -> Unit) { while (p < fin) f(entier().toInt()) }
        fun entier(): Long { var r = 0L; var d = 0; while (true) { require(p < fin && d < 64); val o = b[p++].toLong(); r = r or ((o and 127) shl d); if (o >= 0) return r; d += 7 } }
        fun fixe(n: Int): Long { require(n <= fin - p); var r = 0L; for (i in 0 until n) r = r or ((b[p++].toLong() and 255) shl (8 * i)); return r }
        fun bloc(): Lecteur { require(sorte == 2); val n = entier(); require(n in 0..(fin - p).toLong()); val l = Lecteur(b, p, p + n.toInt()); p += n.toInt(); return l }
        fun texte(): String = bloc().let { String(b, it.p, it.fin - it.p, Charsets.UTF_8) }
        fun passe() { when (sorte) { 0 -> entier(); 1 -> fixe(8); 2 -> bloc(); 5 -> fixe(4); else -> error("champ inconnu") } }
    }
}
