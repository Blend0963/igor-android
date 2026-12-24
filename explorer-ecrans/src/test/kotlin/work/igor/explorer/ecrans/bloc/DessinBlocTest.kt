package work.igor.explorer.ecrans.bloc

import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.bloc.FormeBloc
import work.igor.commun.explorer.bloc.MargesVue
import work.igor.commun.explorer.bloc.Mercator
import work.igor.commun.explorer.bloc.VueBloc

/** Le dessin du bloc, sans carte graphique : les ordres donnés, leurs matrices. */
class DessinBlocTest {
    private val paris = PointGeo(48.8568, 2.3480)
    private val ferme = FormeBloc(0.0, 0.0); private val ville = FormeBloc(0.0, 1.0)
    private val vue = VueBloc(paris, 14.85, -32.0, 52.0, 411.0, 914.0, MargesVue(84.0, 402.0, 0.0, 0.0))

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

    @Test fun `le bloc ferme pose sa lumiere, le fond autour puis ses tranches`() {
        val gl = GlEnregistre(); val d = DessinBloc(gl); d.prepare()
        val noms = gl.apres { d.dessine(camera(vue), AspectBloc(ferme, listOf(paris), 176, 144, 232)) }
        assertEquals("deux questions, lueur, dehors, tranches", 5, noms.count { it == "dessine" }); assertEquals("rends", noms.last())
        assertEquals("sans réponse, on ne redemande pas", 2, gl.apres { d.dessine(camera(vue), AspectBloc(ferme)) }.count { it == "dessine" })
    }

    /** La hauteur laissée au-dessus du bord : 0 quand la coupe suit la profondeur de la ville. */
    private fun GlEnregistre.toit(): Double { val u = uniformes.indexOf("toit"); return Json.parseToJsonElement(ordres.last { it.startsWith("[\"reels\",$u,") }).jsonArray[2].jsonArray[0].jsonPrimitive.content.toDouble() }

    @Test fun `la coupe suit la profondeur de la ville seulement quand l'appareil la donne`() {
        for ((batie, vide, sure) in listOf(Triple(true, false, true), Triple(false, false, false), Triple(true, true, false))) {
            val gl = GlEnregistre(); val d = DessinBloc(gl); d.prepare(); val c = camera(vue)
            gl.apres { d.dessine(c, AspectBloc(ferme)) }; assertTrue(gl.toit() > 10); gl.reponses = listOf(batie, vide)
            val noms = gl.apres { d.dessine(c, AspectBloc(ferme)) }; assertEquals("$batie $vide", sure, gl.toit() == 0.0); assertEquals(!sure, d.incertain); assertEquals(if (sure) 0 else 2, noms.count { it == "demande" })
            assertTrue("la profondeur de Mapbox lui est rendue", gl.ordres.last { it.startsWith("[\"profondeur\"") }.endsWith("true]"))
            assertEquals(sure, gl.ordres.any { it == "[\"active\",${Gl.PROFONDEUR},true]" && !noms.contains("demande") })
        }
    }

    @Test fun `le bloc rapetisse d'un seul tenant`() {
        val gl = GlEnregistre(); val d = DessinBloc(gl); d.prepare()
        fun lu(nom: String, a: AspectBloc): Double { gl.apres { d.dessine(camera(vue), a) }; val u = gl.uniformes.indexOf(nom); return Json.parseToJsonElement(gl.ordres.last { it.startsWith("[\"reels\",$u,") }).jsonArray[2].jsonArray.last().jsonPrimitive.content.toDouble() }
        val petit = AspectBloc(FormeBloc(0.0, 0.0, .8))
        assertEquals(142.5 * .8, lu("c", petit), 1e-3); assertEquals(48.0, lu("ep", petit), 1e-3); assertEquals(.8, lu("sc", petit), 1e-5); assertEquals(142.5, lu("c", AspectBloc(ferme)), 1e-3)
    }

    @Test fun `plein ecran la ville de Mapbox reste seule, a la lumiere des lieux pres`() {
        val gl = GlEnregistre(); val d = DessinBloc(gl); d.prepare()
        assertTrue(gl.apres { d.dessine(camera(vue), AspectBloc(ville)) }.isEmpty())
        assertEquals(1, gl.apres { d.dessine(camera(vue), AspectBloc(ville, listOf(paris), 1, 2, 3)) }.count { it == "dessine" })
        assertTrue("la Terre", gl.apres { d.dessine(camera(vue.copy(zoom = 5.0)), AspectBloc(ferme)) }.isEmpty())
    }

    @Test fun `l'oeil est ou est la camera`() {
        val gl = GlEnregistre(); val d = DessinBloc(gl); d.prepare(); gl.apres { d.dessine(camera(vue), AspectBloc(ferme)) }
        val u = gl.uniformes.indexOf("oeil"); val (x, y, z) = Json.parseToJsonElement(gl.ordres.last { it.startsWith("[\"reels\",$u,") }).jsonArray[2].jsonArray.map { it.jsonPrimitive.content.toDouble() }
        val r = VueBloc.RECUL * 914; val p = Math.toRadians(52.0); val c = Math.toRadians(-32.0)
        assertEquals(-r * sin(p) * sin(c), x, .5); assertEquals(r * sin(p) * cos(c), y, .5); assertEquals(r * cos(p), z, .5)
    }

    @Test fun `une camera illisible ou un pilote qui refuse leve une exception, la carte plein ecran revient`() {
        val d = DessinBloc(GlEnregistre()); d.prepare(); val c = camera(vue)
        assertThrows(IllegalArgumentException::class.java) { d.dessine(CameraCouche(DoubleArray(16) { Double.NaN }, c.lat, c.lon, c.zoom, c.cap, c.pente, 411.0, 914.0), AspectBloc(ferme)) }
        assertThrows(IllegalStateException::class.java) { d.dessine(CameraCouche(DoubleArray(16), c.lat, c.lon, c.zoom, c.cap, c.pente, 411.0, 914.0), AspectBloc(ferme)) }
        assertThrows(IllegalStateException::class.java) { DessinBloc(GlEnregistre(true)).prepare() }
    }

    @Test fun `tout est rendu a la carte graphique`() {
        val gl = GlEnregistre(); val d = DessinBloc(gl); d.prepare()
        assertEquals(2, gl.apres { d.libere() }.count { it == "oublie" }); assertTrue(gl.apres { d.libere() }.isEmpty())
    }

    // --- le rejeu dans un vrai moteur de carte, à la main : REJEU_BLOC = un dossier où écrire les shaders ---
    @Test fun `rejeu dans un navigateur`() {
        val dossier = System.getenv("REJEU_BLOC"); assumeTrue(!dossier.isNullOrEmpty())
        val gl = GlEnregistre(); DessinBloc(gl).prepare(); File(dossier!!, "programme.json").writeText(gl.ordres.first()); File(dossier, "style.json").writeText(work.igor.commun.explorer.bloc.StyleBloc.JSON)
    }
}
