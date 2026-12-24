package work.igor.explorer.ecrans.bloc

import java.io.File
import java.nio.ByteBuffer
import java.util.Base64
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.bloc.Batiment
import work.igor.commun.explorer.bloc.CleTuile
import work.igor.commun.explorer.bloc.FormeBloc
import work.igor.commun.explorer.bloc.MaillageBatiments
import work.igor.commun.explorer.bloc.MargesVue
import work.igor.commun.explorer.bloc.Mercator
import work.igor.commun.explorer.bloc.VueBloc

/** Le dessin du bloc, sans carte graphique : les ordres donnés, leurs matrices, et le magasin des bâtiments. */
@OptIn(ExperimentalCoroutinesApi::class)
class DessinBlocTest {
    @get:Rule val tmp = TemporaryFolder()
    private val paris = PointGeo(48.8568, 2.3480)
    private val ferme = FormeBloc(0.0, 0.0, 1.0); private val ville = FormeBloc(0.0, 1.0, 1.0)
    private val vue = VueBloc(paris, 14.85, -32.0, 52.0, 411.0, 914.0, MargesVue(84.0, 402.0, 0.0, 0.0))

    private class Pretes(val l: ArrayDeque<Pair<CleTuile, ByteBuffer>>) : DessinBloc.TuilesPretes {
        var vues: List<CleTuile> = emptyList()
        override fun prochain() = l.removeFirstOrNull(); override fun utiles(cles: List<CleTuile>) { vues = cles } }
    private fun maille(b: List<Batiment>): ByteBuffer { val m = MaillageBatiments.fabrique(b); return Gl.octets(m.size * 2).also { it.asShortBuffer().put(m) } }
    private val ici = CleTuile((Mercator.x(paris.lon) * 32768).toInt(), (Mercator.y(paris.lat) * 32768).toInt())
    private val cube = listOf(Batiment(listOf(intArrayOf(100, 100, 400, 100, 400, 400, 100, 400)), 0, 200))

    /** La matrice de Mapbox pour cette vue : monde (points à ce zoom, hauteur en mètres) vers l'écran. */
    private fun camera(v: VueBloc): CameraCouche {
        fun fois(a: DoubleArray, b: DoubleArray) = DoubleArray(16) { i -> (0..3).sumOf { k -> a[k * 4 + i % 4] * b[i / 4 * 4 + k] } }
        fun id() = DoubleArray(16) { if (it % 5 == 0) 1.0 else 0.0 }
        fun glisse(x: Double, y: Double, z: Double) = id().also { it[12] = x; it[13] = y; it[14] = z }
        fun echelle(x: Double, y: Double, z: Double) = id().also { it[0] = x; it[5] = y; it[10] = z }
        fun tourneX(a: Double) = id().also { it[5] = cos(a); it[6] = sin(a); it[9] = -sin(a); it[10] = cos(a) }
        fun tourneZ(a: Double) = id().also { it[0] = cos(a); it[1] = sin(a); it[4] = -sin(a); it[5] = cos(a) }
        val w = v.largeur; val h = v.hauteur; val fov = 2 * kotlin.math.atan(1 / 3.0); val d = VueBloc.RECUL * h; val pres = h / 50; val loin = d * 12
        val p = DoubleArray(16); p[0] = 1 / tan(fov / 2) / (w / h); p[5] = 1 / tan(fov / 2); p[10] = (loin + pres) / (pres - loin); p[11] = -1.0; p[14] = 2 * loin * pres / (pres - loin)
        p[8] = -(v.milieu.x - w / 2) * 2 / w; p[9] = (v.milieu.y - h / 2) * 2 / h
        val monde = Mercator.TUILE * 2.0.pow(v.zoom); val parMetre = monde * Mercator.metre(v.centre.lat)
        var m = fois(p, echelle(1.0, -1.0, 1.0)); m = fois(m, glisse(0.0, 0.0, -d)); m = fois(m, tourneX(v.pente * PI / 180)); m = fois(m, tourneZ(-v.cap * PI / 180))
        m = fois(m, glisse(-Mercator.x(v.centre.lon) * monde, -Mercator.y(v.centre.lat) * monde, 0.0)); m = fois(m, echelle(1.0, 1.0, parMetre))
        return CameraCouche(m, v.centre.lat, v.centre.lon, v.zoom, v.cap, v.pente, w, h)
    }

    private fun GlEnregistre.apres(f: () -> Unit): List<String> { ordres.clear(); f(); return noms() }

    @Test fun `la vue calculee sans moteur est celle de la matrice`() {
        for (v in listOf(vue, vue.copy(zoom = 15.3, cap = 40.0, marges = MargesVue(80.0, 110.0, 0.0, 0.0)), vue.copy(pente = 0.0, zoom = 11.0))) {
            val c = camera(v); val monde = Mercator.TUILE * 2.0.pow(v.zoom); val p = PointGeo(48.8580, 2.3450)
            val q = doubleArrayOf(Mercator.x(p.lon) * monde, Mercator.y(p.lat) * monde, 0.0, 1.0); val r = DoubleArray(4) { i -> (0..3).sumOf { c.matrice[4 * it + i] * q[it] } }
            val e = v.ecran(p)!!; assertEquals((r[0] / r[3] + 1) / 2 * 411, e.x, 0.01); assertEquals((1 - r[1] / r[3]) / 2 * 914, e.y, 0.01)
        }
    }

    @Test fun `le bloc ferme peint le fond, l'ombre, les tranches puis les batiments`() {
        val gl = GlEnregistre(); val t = Pretes(ArrayDeque(listOf(ici to maille(cube)))); var h = 0L
        val d = DessinBloc(gl, t, horloge = { h }); d.prepare()
        val noms = gl.apres { assertTrue("la tuile sort du sol", d.dessine(camera(vue), AspectBloc(ferme, listOf(paris), 176, 144, 232))) }
        assertEquals("dessus, dehors, ombre, tranches, lueur, bâtiments", 6, noms.count { it == "dessine" }); assertEquals("rends", noms.last())
        assertTrue(ici in t.vues); assertEquals(10, d.triangles)
        h = 600; assertFalse("au repos, plus une image", d.dessine(camera(vue), AspectBloc(ferme)))
    }

    @Test fun `plein ecran il ne reste que les batiments`() {
        val gl = GlEnregistre(); val d = DessinBloc(gl, Pretes(ArrayDeque(listOf(ici to maille(cube)))), horloge = { 0 }); d.prepare()
        assertEquals(1, gl.apres { d.dessine(camera(vue), AspectBloc(ville)) }.count { it == "dessine" })
    }

    @Test fun `de tres loin rien ne se dessine, vu d'avion aucun batiment n'est demande`() {
        val gl = GlEnregistre(); val t = Pretes(ArrayDeque()); val d = DessinBloc(gl, t, horloge = { 0 }); d.prepare()
        assertTrue(gl.apres { assertFalse(d.dessine(camera(vue.copy(zoom = 5.0)), AspectBloc(ferme))) }.isEmpty())
        d.dessine(camera(vue.copy(zoom = 11.4)), AspectBloc(ferme)); assertTrue(t.vues.isEmpty())
    }

    @Test fun `une camera illisible ou un pilote qui refuse leve une exception, la carte plein ecran revient`() {
        val d = DessinBloc(GlEnregistre(), Pretes(ArrayDeque()), horloge = { 0 }); d.prepare(); val c = camera(vue)
        assertThrows(IllegalArgumentException::class.java) { d.dessine(CameraCouche(DoubleArray(16) { Double.NaN }, c.lat, c.lon, c.zoom, c.cap, c.pente, 411.0, 914.0), AspectBloc(ferme)) }
        assertThrows(IllegalStateException::class.java) { d.dessine(CameraCouche(DoubleArray(16), c.lat, c.lon, c.zoom, c.cap, c.pente, 411.0, 914.0), AspectBloc(ferme)) }
        assertThrows(IllegalStateException::class.java) { DessinBloc(GlEnregistre(true), Pretes(ArrayDeque()), horloge = { 0 }).prepare() }
    }

    @Test fun `les vieilles tuiles quittent la carte graphique`() {
        val gl = GlEnregistre(); val t = Pretes(ArrayDeque((0 until 40).map { CleTuile(ici.x + 100 + it, ici.y) to maille(cube) })); val d = DessinBloc(gl, t, horloge = { 0 }); d.prepare(); gl.ordres.clear()
        repeat(40) { d.dessine(camera(vue), AspectBloc(ferme)) }
        assertEquals(40 - DessinBloc.TUILES_MAX, gl.noms().count { it == "oublie" })
        gl.ordres.clear(); d.libere(); assertEquals(DessinBloc.TUILES_MAX + 4, gl.noms().count { it == "oublie" })
    }

    // --- le magasin ---
    private val vide = ByteArray(0)
    private fun TestScope.magasin(dossier: File? = null, heure: () -> Long = { 1_000L }, enLigne: suspend (CleTuile) -> ByteArray?) =
        MagasinBatiments(this, enLigne, dossier, StandardTestDispatcher(testScheduler), heure)

    @Test fun `une tuile est demandee une fois et servie aux deux dessins`() = runTest {
        var n = 0; var prevenus = 0; val m = magasin { n++; vide }; val a = m.guichet { prevenus++ }; val b = m.guichet { prevenus++ }
        a.utiles(listOf(ici)); b.utiles(listOf(ici)); a.utiles(listOf(ici)); advanceUntilIdle()
        assertEquals(1, n); assertEquals(2, prevenus); assertEquals(ici, a.prochain()!!.first); assertEquals(null, a.prochain()); assertEquals(ici, b.prochain()!!.first)
        b.recommence(); b.utiles(listOf(ici)); assertEquals(ici, b.prochain()!!.first); assertEquals(1, n)
    }

    @Test fun `une panne n'est pas redemandee en boucle`() = runTest {
        var n = 0; var h = 1_000L; val m = magasin(heure = { h }) { n++; if (n == 1) null else if (n == 2) error("coupé") else vide }; val a = m.guichet { }; val autre = CleTuile(1, 1)
        a.utiles(listOf(ici)); advanceUntilIdle(); a.utiles(emptyList()); a.utiles(listOf(ici)); advanceUntilIdle(); assertEquals(1, n)
        h += 31_000; a.utiles(emptyList()); a.utiles(listOf(ici)); advanceUntilIdle(); assertEquals(2, n)
        a.utiles(listOf(autre)); advanceUntilIdle(); assertEquals(autre, a.prochain()!!.first)
    }

    @Test fun `une tuile gardee sert sans reseau, trente jours`() = runTest {
        var n = 0; val d = tmp.newFolder(); var h = System.currentTimeMillis() + 1000
        magasin(d, { h }) { n++; vide }.guichet { }.utiles(listOf(ici)); advanceUntilIdle()
        magasin(d, { h }) { n++; vide }.guichet { }.utiles(listOf(ici)); advanceUntilIdle(); assertEquals(1, n)
        h += 31L * 24 * 3600 * 1000; magasin(d, { h }) { n++; vide }.guichet { }.utiles(listOf(ici)); advanceUntilIdle(); assertEquals(2, n)
    }

    @Test fun `le nombre de demandes a un plafond`() = runTest {
        var n = 0; val m = magasin { n++; vide }; val g = m.guichet { }
        for (k in 0 until 2_200 step 20) { g.utiles((k until k + 20).map { CleTuile(it, 0) }); advanceUntilIdle() }
        assertEquals(MagasinBatiments.DEMANDES_MAX, n)
    }

    // --- le rejeu dans un navigateur, à la main : REJEU_BLOC = un dossier avec batis.json et cameras.json (croquis 200) ---
    @Test fun `rejeu dans un navigateur`() {
        val dossier = System.getenv("REJEU_BLOC"); assumeTrue(!dossier.isNullOrEmpty())
        val batis = Json.parseToJsonElement(File(dossier!!, "batis.json").readText()).jsonObject
        val toutes = batis.entries.map { (k, v) -> val (_, x, y) = k.split("/").map { it.toInt() }
            val o = ByteBuffer.wrap(Base64.getDecoder().decode(v.jsonPrimitive.content)).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer(); val l = ArrayList<Batiment>()
            while (o.hasRemaining()) { val h = o.get().toInt(); val b = o.get().toInt(); l += Batiment(List(o.get().toInt()) { val n = o.get().toInt(); IntArray(2 * n) { o.get().toInt() } }, b, h) }
            CleTuile(x, y) to l }.toMap()
        for ((nom, c) in Json.parseToJsonElement(File(dossier, "cameras.json").readText()).jsonObject) {
            fun Any?.r() = (this as kotlinx.serialization.json.JsonElement).jsonPrimitive.content.toDouble()
            val o = c.jsonObject; val pad = o["pad"]!!.jsonObject; val f = o["forme"]!!.jsonObject; val r = o["r"]!!.jsonArray; val col = o["couleur"]!!.jsonArray.map { it.r().toInt() }
            val v = VueBloc(PointGeo(o["c"]!!.jsonArray[1].r(), o["c"]!!.jsonArray[0].r()), o["z"].r(), o["b"].r(), o["p"].r(), r[2].r(), r[3].r(), MargesVue(pad["top"].r(), pad["bottom"].r(), pad["left"].r(), pad["right"].r()))
            val a = AspectBloc(FormeBloc(f["ouvert"].r(), f["plein"].r(), f["releve"].r()), o["lieux"]!!.jsonArray.map { PointGeo(it.jsonArray[1].r(), it.jsonArray[0].r()) }, col[0], col[1], col[2])
            var h = 0L; val vues = ArrayDeque(work.igor.commun.explorer.bloc.TuilesUtiles.autour(v.centre, 1500.0).filter { it in toutes })
            File(dossier, "$nom.ordres.json").bufferedWriter().use { w -> w.write("["); val gl = GlEnregistre(vers = w); gl.monte = true
                val d = DessinBloc(gl, object : DessinBloc.TuilesPretes { override fun utiles(cles: List<CleTuile>) {}; override fun prochain() = vues.removeFirstOrNull()?.let { it to maille(toutes.getValue(it)) } }, horloge = { h })
                d.prepare(); repeat(60) { if (vues.isNotEmpty()) d.dessine(camera(v), a) }; h = 1000; gl.monte = false; d.dessine(camera(v), a); w.write("]") }
        }
    }
}
