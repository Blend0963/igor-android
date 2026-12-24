package work.igor.commun.sport.montagne

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.PointGeo
import java.io.File

/**
 * Ce que la montagne d'Igor Sport demande à la maison (croquis 207) : le relief d'un bloc, et les départs posés dessus. Les
 * carreaux de relief ne changent jamais : gardés dans [dossier] (le cache de l'application), les plus anciens partent.
 * [geo] null (pas appairé, les captures) : rien.
 */
class SourceMontagne(private val geo: Geo?, private val dossier: File? = null) {
    private val terrains = LinkedHashMap<Emprise, Terrain>(8, .75f, true)
    private val tuiles = LinkedHashMap<Carreau, List<TuileDeparts.Depart>>(16, .75f, true)
    private val quatre = Semaphore(4)

    /** Le terrain déjà prêt, sans rien demander. */
    fun pret(e: Emprise): Terrain? = synchronized(terrains) { terrains[e] }

    /** Le terrain du bloc ; null tant qu'un carreau manque (rien n'est inventé à sa place). */
    suspend fun terrain(e: Emprise): Terrain? {
        pret(e)?.let { return it }
        val lus = coroutineScope { e.carreaux.map { c -> async { quatre.withPermit { altitudes(c) }?.let { c to it } } }.awaitAll() }
        if (lus.any { it == null }) return null
        return withContext(Dispatchers.Default) { e.assemble(lus.filterNotNull().toMap())?.let(::Terrain) }
            ?.also { t -> synchronized(terrains) { terrains[e] = t; while (terrains.size > TERRAINS_MAX) terrains.remove(terrains.keys.first()) } }
    }

    private suspend fun altitudes(c: Carreau): Altitudes? {
        val f = dossier?.let { File(it, "${c.z}-${c.x}-${c.y}.alt") }
        withContext(Dispatchers.IO) { runCatching { f?.takeIf { it.isFile }?.let { x -> x.setLastModified(System.currentTimeMillis()); Altitudes.deOctets(x.readBytes()) } }.getOrNull() }?.let { return it }
        val a = ou { geo?.get("relief", mapOf("t" to c.cle))?.let(Altitudes::lis) } ?: return null
        if (f != null) withContext(Dispatchers.IO) { runCatching { range(f, a.octets()) } }
        return a
    }

    /** Écrit à côté puis renommé : une coupure ne laisse pas un demi-carreau. */
    private fun range(f: File, o: ByteArray) {
        val d = f.parentFile ?: return; d.mkdirs()
        val t = File.createTempFile("alt", ".tmp", d)
        try { t.writeBytes(o); t.renameTo(f) } finally { t.delete() }
        val tous = d.listFiles { x -> x.name.endsWith(".alt") } ?: return
        if (tous.size > CARREAUX_MAX) tous.sortedBy { it.lastModified() }.take(tous.size - CARREAUX_MAX).forEach { it.delete() }
    }

    /** Les départs posés sur le bloc ; une tuile qui ne se lit pas manque, les autres restent ; null : aucune ne s'est lue. */
    suspend fun departs(e: Emprise): List<TuileDeparts.Depart>? {
        val l = carreauxDeparts(e); if (l.isEmpty()) return null
        val lus = coroutineScope { l.map { c -> async { synchronized(tuiles) { tuiles[c] } ?: quatre.withPermit { ou { geo?.octets("sport/tuiles/${c.cle}.pbf") } }?.let { o ->
            withContext(Dispatchers.Default) { TuileDeparts.lis(o, c) }.also { d -> synchronized(tuiles) { tuiles[c] = d; while (tuiles.size > TUILES_MAX) tuiles.remove(tuiles.keys.first()) } }
        } } }.awaitAll() }
        if (lus.all { it == null }) return null
        return lus.filterNotNull().flatten().filter { e.contient(it.point) }
    }

    private suspend fun <T> ou(f: suspend () -> T): T? = try { f() } catch (x: CancellationException) { throw x } catch (_: Exception) { null }

    companion object {
        private const val TERRAINS_MAX = 5
        private const val TUILES_MAX = 40
        /** 128 Ko chacun : une quarantaine de mégaoctets au plus. */
        internal const val CARREAUX_MAX = 300
        /** Au-delà, le bloc couvre un pays : trop de tuiles pour des épingles qui se toucheraient toutes. */
        private const val DEPARTS_TUILES_MAX = 36

        internal fun carreauxDeparts(e: Emprise): List<Carreau> {
            val z = TuileDeparts.ZOOM
            fun c(x: Double, y: Double): Pair<Double, Double> { val p = e.point(x, y); return Emprise.colonneDe(p, z) to Emprise.ligneDe(p, z) }
            val (x0, y0) = c(0.0, 0.0); val (x1, y1) = c(e.km, e.km)
            val r = (y0.toInt()..y1.toInt()).flatMap { y -> (x0.toInt()..x1.toInt()).map { Carreau(z, it, y) } }
            return if (r.size > DEPARTS_TUILES_MAX) emptyList() else r
        }
    }
}

/** Quel pays montrer (croquis 207) : le plus souvent celui que l'on voit déjà, pour que la montagne glisse au lieu de changer. */
object Paysages {
    /** Le bloc où ces points se voient bien ; [ici], le bloc montré, s'il convient déjà. null : aucun point, ou un pays entier. */
    fun pour(points: List<PointGeo>, ici: Emprise? = null): Emprise? {
        val e = Emprise.autour(points) ?: return null
        return if (ici != null && ici.km == e.km && tient(points, ici)) ici else e
    }

    /** Autour d'un lieu, sans trace à montrer. */
    fun autourDe(p: PointGeo, km: Double, ici: Emprise? = null): Emprise =
        ici?.takeIf { it.km == km && it.x(p) in km * .3..km * .7 && it.y(p) in km * .3..km * .7 } ?: Emprise(p, km)

    private fun tient(points: List<PointGeo>, e: Emprise): Boolean {
        val bord = e.km * .06
        return points.all { e.x(it) in bord..(e.km - bord) && e.y(it) in bord..(e.km - bord) }
    }

    /**
     * Le massif le plus parcouru : le bloc de [km] qui porte le plus de ces traces entières, et leurs rangs (la première
     * citée gagne à égalité) ; null : aucune trace.
     */
    fun massif(traces: List<List<PointGeo>>, km: Double = 24.0): Pair<Emprise, List<Int>>? {
        val vraies = traces.withIndex().filter { it.value.size >= 2 }
        return vraies.mapNotNull { t -> Emprise.autour(t.value)?.let { a -> if (a.km > km) null else Emprise(a.centre, km) } }
            .map { e -> e to vraies.filter { t -> tient(t.value, e) }.map { it.index } }
            .maxByOrNull { it.second.size }?.takeIf { it.second.isNotEmpty() }
            ?.let { (e, rangs) -> (Emprise.autour(rangs.flatMap { traces[it] })?.takeIf { it.km < km } ?: e) to rangs }
    }

    /** Des mètres le long de la trace au rang de point le plus proche : le profil et la montagne se répondent. */
    fun fractions(points: List<PointGeo>): FloatArray {
        val r = FloatArray(points.size)
        for (i in 1 until points.size) r[i] = r[i - 1] + work.igor.commun.explorer.Sentiers.distanceM(points[i - 1], points[i]).toFloat()
        val t = r.lastOrNull()?.takeIf { it > 0 } ?: return r
        for (i in r.indices) r[i] /= t
        return r
    }
}
