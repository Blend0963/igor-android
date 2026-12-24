package work.igor.commun.explorer.bloc

import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Epingles
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo

/** Le bloc de ville du croquis 200 : la vue, la caméra, les tuiles, les triangles, le style et les noms. */
class BlocTest {
    private val paris = PointGeo(48.8568, 2.3480)
    private val bloc = VueBloc(paris, 14.85, -32.0, 52.0, 411.0, 914.0, MargesVue(84.0, 402.0, 0.0, 0.0))

    // --- la vue ---
    @Test fun `le centre tombe au milieu de la place libre`() {
        val e = bloc.ecran(paris)!!
        assertEquals(205.5, e.x, 0.01); assertEquals(298.0, e.y, 0.01)
    }

    @Test fun `un lieu tombe ou le moteur du croquis le met`() {
        // Relevé dans le croquis (map.project) : la pointe des pastilles.
        val e = bloc.ecran(PointGeo(48.85779, 2.34626))!!
        assertEquals(178.0, e.x, 3.0); assertEquals(245.0, e.y, 3.0)
    }

    @Test fun `une vue a plat au nord est une simple regle de trois`() {
        val v = VueBloc(paris, 10.0, 0.0, 0.0, 400.0, 800.0)
        val e = v.ecran(PointGeo(paris.lat, paris.lon + 0.1))!!
        assertEquals(200 + 0.1 / 360 * 512 * 1024, e.x, 0.01); assertEquals(400.0, e.y, 0.01)
    }

    // --- la caméra ---
    private fun CameraBloc.roule(z: Double, ms: Int): PasBloc { var t = 1000L; var r = pas(z, t, true); repeat(ms / 16) { t += 16; r = pas(z, t, true) }; return r }

    @Test fun `au repos le bloc est ferme et ne demande aucune image`() {
        val c = CameraBloc(); c.pose(14.85)
        val p = c.pas(14.85, 5000, true)
        assertFalse(p.encore); assertEquals(52.0, p.pente, 1e-9)
        assertEquals(FormeBloc(0.0, 0.0, 1.0), c.formeBloc()); assertEquals(285.0, c.formeBloc().cote(411.0, 914.0), 1e-9)
        assertEquals(MargesVue(84.0, 402.0, 0.0, 0.0), p.marges)
    }

    @Test fun `ranger le volet ouvre la ville en trois quarts de seconde, un peu plus pres`() {
        val c = CameraBloc(); c.pose(14.85); c.ville = true
        var z = 14.85; var t = 0L; var n = 0
        do { val p = c.pas(z, t, true); z += p.plusZoom; t += 16; n++ } while (p.encore && n < 200)
        assertEquals(15.30, z, 1e-6); assertTrue(n * 16 in 700..1100)
        assertTrue(c.formeBloc().sansBord); assertEquals(1.0, c.formeBloc().releve, 1e-9)
        assertEquals(MargesVue(80.0, 110.0, 0.0, 0.0), c.marges())
    }

    @Test fun `le doigt tient le bloc entre les deux`() {
        val c = CameraBloc(); c.pose(14.85); c.tirage = 0.5
        c.pas(14.85, 0, true); assertEquals(0.5, c.part, 1e-9); assertEquals(0.5, c.formeBloc().plein, 1e-9)
        c.tirage = 0.0; c.pas(14.85, 16, true); assertEquals(0.0, c.part, 1e-9)
        assertTrue(CameraBloc.lache(0.6, 0.0)); assertFalse(CameraBloc.lache(0.4, 0.0))
        assertTrue(CameraBloc.lache(0.1, 0.002)); assertFalse(CameraBloc.lache(0.9, -0.002))
    }

    @Test fun `la vue est a plat avant de quitter la projection plane`() {
        val c = CameraBloc(); c.pose(12.0); c.pince()
        var z = 12.0; var t = 0L
        while (z > 5.0) { z -= 0.05; val r = c.corrige(z, -32.0, t); t += 16; r.zoom?.let { z = it }
            if (z < CameraBloc.ZOOM_SEUIL - 1e-9) assertTrue("ouvert à $z", c.formeBloc().ouvert >= 0.999) }
        assertEquals(0.0, c.pente, 0.05)
        assertEquals(0.0, c.corrige(3.5, -32.0, t).cap!!, 1e-9)
    }

    @Test fun `le mode 2D met a plat et le rend`() {
        val c = CameraBloc(); c.pose(14.85); c.mode2D(true); c.roule(14.85, 1000)
        assertEquals(0.0, c.pente, 1e-6); assertEquals(0.0, c.formeBloc().releve, 1e-9); assertTrue(c.formeBloc().sansBord)
        c.mode2D(false); c.roule(14.85, 1000); assertEquals(FormeBloc(0.0, 0.0, 1.0), c.formeBloc())
    }

    @Test fun `en guidage le bloc est ouvert et les batiments restent bas, couches au carrefour`() {
        val c = CameraBloc(); c.pose(16.0); c.scene = SceneBloc.GUIDAGE; c.roule(16.0, 1600)
        assertTrue(c.formeBloc().sansBord); assertEquals(0.5, c.formeBloc(56.0).releve, 1e-6); assertEquals(0.0, c.formeBloc(0.0).releve, 1e-6)
    }

    @Test fun `le pincement range et sort le volet`() {
        val c = CameraBloc()
        assertEquals(true, c.apresPincement(16.3, false)); assertNull(c.apresPincement(16.0, false)); assertNull(c.apresPincement(17.0, true))
        c.ville = true
        assertEquals(false, c.apresPincement(12.5, false)); assertNull(c.apresPincement(13.0, false))
        c.mode2D(true); assertNull(c.apresPincement(12.0, false))
    }

    @Test fun `sans animation tout est a sa place d'un coup`() {
        val c = CameraBloc { false }; c.pose(14.85); c.ville = true
        c.pas(14.85, 0, true); assertEquals(1.0, c.part, 1e-9)
    }

    @Test fun `un itineraire se cadre dans la place libre`() {
        val (m, z) = CameraBloc.cadre(listOf(PointGeo(48.85, 2.30), PointGeo(48.87, 2.36)), doubleArrayOf(8.0, 120.0, 403.0, 495.0))!!
        assertEquals(2.33, m.lon, 1e-9); assertTrue(z in 11.0..14.0); assertNull(CameraBloc.cadre(emptyList(), doubleArrayOf(0.0, 0.0, 1.0, 1.0)))
    }

    // --- les triangles ---
    private fun aire(p: IntArray, t: IntArray): Double = (t.indices step 3).sumOf { i ->
        val a = t[i]; val b = t[i + 1]; val c = t[i + 2]
        abs((p[2 * b] - p[2 * a]).toDouble() * (p[2 * c + 1] - p[2 * a + 1]) - (p[2 * c] - p[2 * a]).toDouble() * (p[2 * b + 1] - p[2 * a + 1])) / 2 }

    @Test fun `un carre, un L et une cour se decoupent sans rien perdre`() {
        val carre = intArrayOf(0, 0, 10, 0, 10, 10, 0, 10); assertEquals(100.0, aire(carre, Triangles.decoupe(carre, IntArray(0))), 1e-9)
        val l = intArrayOf(0, 0, 10, 0, 10, 4, 4, 4, 4, 10, 0, 10); assertEquals(64.0, aire(l, Triangles.decoupe(l, IntArray(0))), 1e-9)
        val cour = intArrayOf(0, 0, 100, 0, 100, 100, 0, 100, 20, 20, 20, 80, 80, 80, 80, 20)
        assertEquals(6400.0, aire(cour, Triangles.decoupe(cour, intArrayOf(4))), 1e-9)
        val deux = intArrayOf(0, 0, 100, 0, 100, 100, 0, 100, 10, 10, 10, 40, 40, 40, 40, 10, 60, 60, 60, 90, 90, 90, 90, 60)
        assertEquals(8200.0, aire(deux, Triangles.decoupe(deux, intArrayOf(4, 8))), 1e-9)
    }

    @Test fun `des contours au hasard se decoupent tous`() {
        val h = java.util.Random(200)
        repeat(300) { val n = 5 + h.nextInt(60); val p = IntArray(2 * n)
            for (i in 0 until n) { val a = 2 * Math.PI * i / n; val r = 1000 + h.nextInt(3000); p[2 * i] = (r * Math.cos(a)).toInt(); p[2 * i + 1] = (r * Math.sin(a)).toInt() }
            val vrai = abs(TuileBatiments.aire(p)); assertEquals(vrai, aire(p, Triangles.decoupe(p, IntArray(0))), vrai * 1e-6) }
    }

    @Test fun `un contour vide ou plat ne fait rien`() {
        assertEquals(0, Triangles.decoupe(IntArray(0), IntArray(0)).size)
        assertEquals(0, Triangles.decoupe(intArrayOf(0, 0, 5, 0, 10, 0), IntArray(0)).size)
    }

    // --- les tuiles ---
    private class E { val o = java.io.ByteArrayOutputStream()
        fun v(x: Long): E { var n = x; while (n ushr 7 != 0L) { o.write(((n and 127) or 128).toInt()); n = n ushr 7 }; o.write(n.toInt()); return this }
        fun z(x: Int) = v(((x shl 1) xor (x shr 31)).toLong() and 0xffffffffL)
        fun sous(n: Int, b: ByteArray): E { v((n shl 3 or 2).toLong()); v(b.size.toLong()); o.write(b); return this }
        fun mot(n: Int, s: String) = sous(n, s.toByteArray()); fun ent(n: Int, x: Long): E { v((n shl 3).toLong()); return v(x) }
        fun rends(): ByteArray = o.toByteArray() }
    private fun forme(tags: List<Int>, vararg anneaux: List<Pair<Int, Int>>): ByteArray {
        val g = E(); var x = 0; var y = 0
        for (a in anneaux) { g.v(9); a.forEachIndexed { i, (u, w) -> if (i == 1) g.v(((a.size - 1) shl 3 or 2).toLong()); g.z(u - x); g.z(w - y); x = u; y = w }; g.v(15) }
        val t = E(); tags.forEach { t.v(it.toLong()) }
        return E().sous(2, t.rends()).ent(3, 3).sous(4, g.rends()).rends()
    }
    private fun couche(nom: String, vararg f: ByteArray): ByteArray { val c = E().ent(15, 2).mot(1, nom); f.forEach { c.sous(2, it) }
        c.mot(3, "height").mot(3, "min_height").mot(3, "extrude").mot(3, "underground")
        fun reel(d: Double) = java.nio.ByteBuffer.allocate(9).order(java.nio.ByteOrder.LITTLE_ENDIAN).put((3 shl 3 or 1).toByte()).putDouble(d).array()
        c.sous(4, reel(20.0)).sous(4, E().ent(5, 4).rends()).sous(4, E().mot(1, "true").rends()).sous(4, E().mot(1, "false").rends())
        return c.ent(5, 4096).rends() }
    private val carre = listOf(100 to 100, 200 to 100, 200 to 200, 100 to 200); private val trou = listOf(120 to 120, 120 to 180, 180 to 180, 180 to 120)
    private fun tuile(vararg f: ByteArray) = E().sous(3, couche("building", *f)).rends()

    @Test fun `un batiment et sa cour sortent de la tuile, en metres vrais`() {
        val b = TuileBatiments.lis(tuile(forme(listOf(0, 0, 1, 1, 2, 2), carre, trou))).single()
        assertEquals(200, b.haut); assertEquals(40, b.bas); assertEquals(2, b.anneaux.size); assertEquals(200, b.anneaux[0][0])
    }

    @Test fun `ce qui ne se dresse pas ou n'a pas de hauteur ne s'invente pas`() {
        assertEquals(0, TuileBatiments.lis(tuile(forme(listOf(0, 0, 2, 3), carre), forme(listOf(0, 0, 3, 2), carre), forme(listOf(2, 2), carre))).size)
        assertEquals(0, TuileBatiments.lis(E().sous(3, couche("road", forme(listOf(0, 0), carre))).rends()).size)
        assertEquals(0, TuileBatiments.lis(ByteArray(0)).size)
    }

    @Test fun `une tuile abimee ne fait jamais tomber l'application`() {
        val bonne = tuile(forme(listOf(0, 0, 1, 1, 2, 2), carre, trou)); val h = java.util.Random(7)
        repeat(3000) { val o = bonne.copyOf(1 + h.nextInt(bonne.size)); repeat(3) { o[h.nextInt(o.size)] = h.nextInt().toByte() }
            runCatching { MaillageBatiments.fabrique(TuileBatiments.lis(o)) }.exceptionOrNull()?.let { assertTrue("$it", it is IllegalStateException || it is IndexOutOfBoundsException) } }
    }

    @Test fun `le maillage a ses murs, son toit et ses normales dehors`() {
        val m = MaillageBatiments.fabrique(listOf(Batiment(listOf(intArrayOf(0, 0, 100, 0, 100, 100, 0, 100)), 0, 200)))
        assertEquals((4 * 6 + 2 * 3) * 6, m.size)
        for (i in 0 until 24) { val x = m[6 * i] - 50; val y = m[6 * i + 1] - 50; val nx = m[6 * i + 4].toInt().toByte(); val ny = (m[6 * i + 4].toInt() shr 8).toByte(); assertTrue(x * nx + y * ny > 0) }
        for (i in 24 until 30) { assertEquals(127, m[6 * i + 5].toInt()); assertEquals(200, m[6 * i + 2].toInt()) }
    }

    @Test fun `quelques tuiles suffisent, les plus proches d'abord`() {
        val t = TuilesUtiles.autour(paris, TuilesUtiles.rayon(FormeBloc(0.0, 0.0, 1.0), 14.85, paris.lat, 411.0, 914.0))
        assertTrue("${t.size}", t.size in 4..9)
        assertEquals(CleTuile((Mercator.x(paris.lon) * 32768).toInt(), (Mercator.y(paris.lat) * 32768).toInt()), t.first())
        assertTrue(TuilesUtiles.autour(paris, 1500.0).size <= 25); assertEquals(0.0, TuilesUtiles.rayon(FormeBloc(0.0, 1.0, 1.0), 12.0, 48.0, 411.0, 914.0), 0.0)
    }

    @Test fun `une tuile passee derriere l'ecran ne se dessine pas`() {
        assertTrue(TuilesUtiles.devant(0.0, 0.0, 300.0, 0.0, 52.0, 411.0, 914.0, 442.0))
        assertFalse(TuilesUtiles.devant(0.0, 900.0, 300.0, 0.0, 52.0, 411.0, 914.0, 442.0)); assertTrue(TuilesUtiles.devant(0.0, -900.0, 300.0, 0.0, 52.0, 411.0, 914.0, 442.0))
    }

    // --- le style ---
    @Test fun `le style est un JSON valide, sans nom ecrit et a la source des epingles`() {
        val s = Json.parseToJsonElement(StyleBloc.JSON).jsonObject
        assertEquals(setOf(Epingles.SOURCE_MAPBOX), s["sources"]!!.jsonObject.keys)
        val l = s["layers"]!!.jsonArray.map { it.jsonObject }
        assertTrue(l.none { it["type"]!!.jsonPrimitive.content == "symbol" }); assertEquals(l.size, l.map { it["id"] }.toSet().size); assertEquals(8, l.size)
    }

    // --- les noms ---
    private fun lieu(n: String, lat: Double, lon: Double, s: String = "museum", rang: Int = 1) = Lieu(n, PointGeo(lat, lon), s, s, n, rang)

    @Test fun `cinq lieux au plus, le choisi d'abord, jamais l'un sur l'autre`() {
        val tous = (0 until 40).map { lieu("L$it", 48.8568 + (it % 8) * 0.0008, 2.3480 + (it / 8) * 0.0015, rang = 1 + it % 3) }
        val r = ReperesBloc.lieux(tous, FamilleBloc.A_VOIR, tous[39], bloc.copy(largeur = 900.0)) { true }
        assertEquals(tous[39], r.first()); assertTrue(r.size in 2..5)
        assertTrue(ReperesBloc.lieux(tous, FamilleBloc.PARCS, null, bloc) { true }.isEmpty()); assertTrue(ReperesBloc.lieux(tous, FamilleBloc.A_VOIR, null, bloc) { false }.isEmpty())
    }

    @Test fun `les plus proches, un seul par nom et sans le lieu choisi`() {
        val t = listOf(lieu("A", 48.86, 2.348), lieu("A", 48.87, 2.348), lieu("B", 48.857, 2.348), lieu("C", 48.9, 2.348))
        assertEquals(listOf("B", "A"), ReperesBloc.proches(t, FamilleBloc.A_VOIR, paris, 2).map { it.nom }); assertEquals(listOf("A", "C"), ReperesBloc.proches(t, FamilleBloc.A_VOIR, paris, 3, t[2]).map { it.nom })
    }

    @Test fun `le nom de l'endroit suit l'echelle et ne s'invente pas`() {
        val n = listOf(NomCarte("Beaubourg", PointGeo(48.860, 2.352), "settlement_subdivision", "neighbourhood", 12, "FR"), NomCarte("Paris", PointGeo(48.8566, 2.3522), "settlement", "city", 1, "FR"))
        assertEquals("Beaubourg", ReperesBloc.ou(14.8, paris, n).nom); assertEquals("Paris", ReperesBloc.ou(11.4, paris, n).nom)
        assertEquals("France", ReperesBloc.ou(5.0, paris, n).nom); assertEquals("La Terre", ReperesBloc.ou(0.75, paris, n).nom)
        assertEquals("", ReperesBloc.ou(14.8, PointGeo(0.0, 0.0), n).nom); assertNull(ReperesBloc.pays("12")); assertNotNull(ReperesBloc.pays("FR-75"))
    }

    @Test fun `vu de haut, des quartiers puis des villes`() {
        val n = listOf(NomCarte("Q", paris, "settlement_subdivision", "", 10, "FR"), NomCarte("V", paris, "settlement", "city", 1, "FR"))
        assertEquals(listOf("Q"), ReperesBloc.deHaut(n, bloc.copy(zoom = 11.4)) { true }.map { it.nom }); assertEquals(listOf("V"), ReperesBloc.deHaut(n, bloc.copy(zoom = 5.0)) { true }.map { it.nom })
        assertTrue(ReperesBloc.deHaut(n, bloc.copy(zoom = 1.0)) { true }.isEmpty())
    }

    @Test fun `un nom long se coupe comme au croquis`() { assertEquals("Cathédrale Notre-Dame d…", ReperesBloc.court("Cathédrale Notre-Dame de Paris")) }

    /** La maquette se montre sur le téléphone plié et déplié ; ailleurs, l'écran plein d'avant. */
    @Test fun laFormeDeLEcran() {
        assertEquals(FormeTelephone.PLIE, FormeTelephone.pour(411.0, 914.0))
        assertEquals(FormeTelephone.DEPLIE, FormeTelephone.pour(790.0, 819.0))
        assertEquals(FormeTelephone.DEPLIE, FormeTelephone.pour(883.0, 851.0))
        for ((l, h) in listOf(1024.0 to 600.0, 1280.0 to 720.0, 914.0 to 411.0, 411.0 to 420.0, 1280.0 to 800.0)) assertEquals(null, FormeTelephone.pour(l, h))
    }

    /** L'heure et la barre de navigation repoussent la carte et les noms d'autant. */
    @Test fun lesEncartsDuSysteme() {
        val nue = CameraBloc { false }.apply { pose(14.85) }
        val c = CameraBloc { false }.apply { pose(14.85); encartHaut = 12.0; encartBas = 24.0 }
        assertEquals(nue.marges().haut + 12, c.marges().haut, 1e-9); assertEquals(nue.marges().bas + 24, c.marges().bas, 1e-9)
        nue.ville = true; c.ville = true
        assertEquals(nue.zone()[1] + 12, c.zone()[1], 1e-9); assertEquals(nue.zone()[3] - 24, c.zone()[3], 1e-9)
    }

    /** Les cases de « Lieux » : toute famille d'Igor a sa puce, et tout lieu connu n'en a qu'une. */
    @Test fun `chaque famille de Lieux a de quoi se montrer`() {
        for (f in work.igor.commun.explorer.Famille.entries) {
            val seule = work.igor.commun.explorer.Famille.entries.toSet() - f
            assertTrue(f.nom, FamilleBloc.entries.any { it.allumee(seule) })
        }
        fun lieu(s: String) = Lieu(s, paris, "", s, s, 3)
        assertEquals(FamilleBloc.COMMERCES, FamilleBloc.de(lieu("supermarket"))); assertEquals(FamilleBloc.STATIONS, FamilleBloc.de(lieu("fuel"))); assertEquals(FamilleBloc.AUTO, FamilleBloc.de(lieu("car_repair")))
        assertEquals(FamilleBloc.PARCS, FamilleBloc.de(lieu("park"))); assertEquals(FamilleBloc.LOISIRS, FamilleBloc.de(lieu("beach")))
    }
}
