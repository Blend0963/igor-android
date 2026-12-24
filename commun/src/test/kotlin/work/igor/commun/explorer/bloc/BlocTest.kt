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

/** Le bloc de ville du croquis 200 : la vue, la caméra, la Terre, le style et les noms. */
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
        assertEquals(FormeBloc(0.0, 0.0), c.formeBloc()); assertEquals(285.0, c.formeBloc().cote(411.0, 914.0), 1e-9)
        assertEquals(MargesVue(84.0, 402.0, 0.0, 0.0), p.marges)
    }

    @Test fun `ranger le volet ouvre la ville en trois quarts de seconde, un peu plus pres`() {
        val c = CameraBloc(); c.pose(14.85); c.ville = true
        var z = 14.85; var t = 0L; var n = 0
        do { val p = c.pas(z, t, true); z += p.plusZoom; t += 16; n++ } while (p.encore && n < 200)
        assertEquals(15.30, z, 1e-6); assertTrue(n * 16 in 700..1100)
        assertTrue(c.formeBloc().sansBord)
        assertEquals(MargesVue(100.0, 170.0, 0.0, 0.0), c.marges())
        // Croquis 211 : les boutons restent à droite, l'échelle et le nom en bas ; une fiche monte plus haut.
        assertEquals(listOf(8.0, 64.0, 343.0, 754.0), c.zone().toList())
        c.fiche = true; assertEquals(360.0, c.marges().bas, 1e-9); assertEquals(582.0, c.zone()[3], 1e-9)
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
        assertEquals(0.0, c.pente, 1e-6); assertTrue(c.formeBloc().sansBord)
        c.mode2D(false); c.roule(14.85, 1000); assertEquals(FormeBloc(0.0, 0.0), c.formeBloc())
    }

    @Test fun `en guidage le bloc est ouvert`() {
        val c = CameraBloc(); c.pose(16.0); c.scene = SceneBloc.GUIDAGE; c.roule(16.0, 1600)
        assertTrue(c.formeBloc().sansBord)
    }

    @Test fun `sans animation tout est a sa place d'un coup`() {
        val c = CameraBloc { false }; c.pose(14.85); c.ville = true
        c.pas(14.85, 0, true); assertEquals(1.0, c.part, 1e-9)
    }

    @Test fun `un itineraire se cadre dans la place libre`() {
        val (m, z) = CameraBloc.cadre(listOf(PointGeo(48.85, 2.30), PointGeo(48.87, 2.36)), doubleArrayOf(8.0, 120.0, 403.0, 495.0))!!
        assertEquals(2.33, m.lon, 1e-9); assertTrue(z in 11.0..14.0); assertNull(CameraBloc.cadre(emptyList(), doubleArrayOf(0.0, 0.0, 1.0, 1.0)))
    }

    // --- la Terre ---
    @Test fun `la Terre a sa taille a l'ecran, ou qu'on regarde`() {
        // Relevé sur le téléphone (24 décembre, le golfe de Guinée au centre) : 391 points de l'écran à 2,224 par dp.
        val v = bloc.copy(centre = PointGeo(0.0, 0.0), zoom = 0.81, cap = 0.0, pente = 0.0, hauteur = 899.0)
        assertEquals(176.0, v.rayonTerre, 7.0); assertEquals(v.rayonTerre, v.copy(centre = paris).rayonTerre, 1e-9)
    }

    // --- le style ---
    private val style = Json.parseToJsonElement(StyleBloc.JSON).jsonObject
    private val reglages = style["imports"]!!.jsonArray.single().jsonObject["config"]!!.jsonObject
    private fun teinte(rgb: Int): Triple<Int, Int, Int> {
        val im = javax.imageio.ImageIO.read(java.util.Base64.getDecoder().decode(reglages["theme-data"]!!.jsonPrimitive.content).inputStream()); val n = im.height; assertEquals(n * n, im.width)
        val f = doubleArrayOf((rgb shr 16 and 255) / 255.0, (rgb shr 8 and 255) / 255.0, (rgb and 255) / 255.0).map { it * (n - 1) }; val o = DoubleArray(3)
        for (c in 0..7) { val q = IntArray(3); var w = 1.0
            for (d in 0..2) { val b = f[d].toInt().coerceAtMost(n - 2); val t = f[d] - b; val h = c shr d and 1; q[d] = b + h; w *= if (h == 1) t else 1 - t }
            val v = im.getRGB(q[2] * n + q[0], q[1]); for (d in 0..2) o[d] += w * (v shr (16 - 8 * d) and 255) }
        return Triple(Math.round(o[0]).toInt(), Math.round(o[1]).toInt(), Math.round(o[2]).toInt())
    }

    @Test fun `la ville est celle de Mapbox Standard, toute sa 3D allumee, sans nom ecrit`() {
        assertEquals("mapbox://styles/mapbox/standard", style["imports"]!!.jsonArray.single().jsonObject["url"]!!.jsonPrimitive.content)
        for (n in listOf("show3dObjects", "show3dBuildings", "show3dLandmarks", "show3dFacades", "show3dTrees")) assertEquals(n, "true", reglages[n]!!.jsonPrimitive.content)
        for (n in listOf("showPlaceLabels", "showRoadLabels", "showPointOfInterestLabels", "showTransitLabels", "showLandmarkIcons")) assertEquals(n, "false", reglages[n]!!.jsonPrimitive.content)
        assertTrue("rien n'est dessiné par nous", style["layers"]!!.jsonArray.isEmpty()); assertEquals("0", style["terrain"]!!.jsonObject["exaggeration"]!!.jsonPrimitive.content)
    }

    @Test fun `les noms de rues ne s'ecrivent qu'en plein ecran ou en guidage`() {
        assertFalse(StyleBloc.nomsRues(FormeBloc(0.0, 0.0), false)); assertFalse(StyleBloc.nomsRues(FormeBloc(0.0, .9), false))
        assertFalse("la carte à plat derrière le volet", StyleBloc.nomsRues(FormeBloc(1.0, 0.0), false))
        assertTrue(StyleBloc.nomsRues(FormeBloc(0.0, 1.0), false)); assertTrue(StyleBloc.nomsRues(FormeBloc(1.0, 0.0), true))
        val c = Json.parseToJsonElement(StyleBloc.NOMS_RUES).jsonObject
        assertEquals("road", c["source-layer"]!!.jsonPrimitive.content); assertEquals("none", c["layout"]!!.jsonObject["visibility"]!!.jsonPrimitive.content)
    }

    @Test fun `les gris de la maquette passent la table de teintes sans changer`() {
        val gris = listOf(StyleBloc.FOND, StyleBloc.EAU, StyleBloc.PARC, StyleBloc.RUE, StyleBloc.AUTOROUTE, StyleBloc.BATIMENT, StyleBloc.FRONTIERE, StyleBloc.sol(0.0), StyleBloc.sol(8.0), StyleBloc.sol(15.0))
        for (c in gris) { val v = c.drop(1).toInt(16); val (r, g, b) = teinte(v); assertTrue("$c -> $r $g $b", abs(r - (v shr 16)) <= 3 && abs(g - (v shr 8 and 255)) <= 3 && abs(b - (v and 255)) <= 3) }
    }

    @Test fun `un monument clair, un toit bleu, un arbre deviennent des gris de la maquette`() {
        for (c in listOf(0xf4ead8, 0x4f7fc0, 0xffffff, 0xd08050)) { val (r, g, b) = teinte(c); assertTrue("$r $g $b", maxOf(r, g, b) in 90..128 && maxOf(r, g, b) - minOf(r, g, b) <= 26) }
        val (r, g, b) = teinte(0x74a558); assertTrue("$r $g $b", g > r && g > b && g < 100)
    }

    /** Ce que Mapbox fait de la couleur demandée, mesuré sur le téléphone : doré, ou rosé. Il doit rester la pierre. */
    @Test fun `un toit dore ou rose par Mapbox revient a la pierre`() {
        for (c in listOf(0x7a6d5d, 0x7a6a69, 0x6f6f6f)) { val (r, g, b) = teinte(c); assertTrue("$r $g $b", abs(r - 0x72) <= 5 && abs(g - 0x6f) <= 5 && abs(b - 0x69) <= 5) }
    }

    @Test fun `la lumiere rend au sol la couleur demandee`() {
        val l = style["lights"]!!.jsonArray.map { it.jsonObject["properties"]!!.jsonObject }; fun f(i: Int) = l[i]["intensity"]!!.jsonPrimitive.content.toDouble()
        assertEquals(1.0, f(0) + f(1) * Math.cos(Math.toRadians(l[1]["direction"]!!.jsonArray[1].jsonPrimitive.content.toDouble())), 1e-3)
    }

    @Test fun `le sol s'eclaircit en reculant, sans saut`() {
        assertEquals("#4b4843", StyleBloc.sol(0.8)); assertEquals("#2c2b2a", StyleBloc.sol(16.0)); assertEquals(StyleBloc.sol(14.85), StyleBloc.sol(15.3))
        var avant = StyleBloc.sol(0.0).drop(1).toInt(16)
        for (i in 0..200) { val v = StyleBloc.sol(i / 10.0).drop(1).toInt(16); for (d in listOf(0, 8, 16)) assertTrue(abs((v shr d and 255) - (avant shr d and 255)) <= 4); avant = v }
    }

    // --- un monument plus haut que la place (croquis 209) ---
    private val tour = HautBloc(PointGeo(48.8582, 2.3465), 330.0)
    private fun vueDe(c: CameraBloc, z: Double) = VueBloc(PointGeo(48.8568, 2.3480), z, CameraBloc.CAP, CameraBloc.PENTE, 411.0, 914.0, c.marges())

    @Test fun `un monument trop haut fait reculer la ville juste assez, le bloc garde sa taille`() {
        val c = CameraBloc { true }; c.encartHaut = 30.0; c.pose(14.85); var v = vueDe(c, 14.85)
        val limite = 84.0 + 30 + 24
        assertTrue("sans recul il est coupé", v.ecran(tour.position, tour.metres)!!.y < limite)
        c.mesure(v, listOf(tour)); var t = 0L; var saut = 0.0
        repeat(200) { t += 16; val p = c.pas(v.zoom, t, true); saut = maxOf(saut, abs(p.plusZoom)); v = v.copy(zoom = v.zoom + p.plusZoom) }
        val s = c.reculVoulu; assertTrue("$s", s in .5..0.95); assertTrue("$saut", saut < .06)
        assertEquals(14.85 + kotlin.math.log2(s), v.zoom, 1e-3); assertEquals(285.0, c.formeBloc().cote(411.0, 914.0), 1e-6)
        val y = v.ecran(tour.position, tour.metres)!!.y; assertTrue("$y", y >= limite - .5 && y < limite + 8); assertFalse(c.pas(v.zoom, t + 16, true).encore)
        c.mesure(v, listOf(tour)); repeat(20) { t += 16; assertEquals(0.0, c.pas(v.zoom, t, true).plusZoom, 1e-3) }
        c.ville = true; repeat(200) { t += 16; v = v.copy(zoom = v.zoom + c.pas(v.zoom, t, true).plusZoom) }
        assertEquals(14.85 + CameraBloc.PLUS_PRES, v.zoom, 5e-3)
        // Pincé : le zoom choisi au doigt reste, la ville ne repart pas en arrière ; un vol y revient.
        c.ville = false; c.pince(); v = v.copy(zoom = 15.6); assertEquals(1.0, c.mesure(v, listOf(tour)), 0.0); assertEquals(0.0, c.pas(15.6, t + 16, true).plusZoom.coerceAtLeast(0.0), 1e-9)
        c.pose(14.85); assertTrue(c.mesure(vueDe(c, 14.85), listOf(tour), nue = true) < 1.0)
    }

    @Test fun `un quartier ordinaire, une tour hors du bloc ou la vue de haut ne changent rien`() {
        val c = CameraBloc { true }; c.pose(14.85); val v = vueDe(c, 14.85)
        for (l in listOf(emptyList(), listOf(HautBloc(v.centre, 70.0)), listOf(HautBloc(PointGeo(48.88, 2.348), 330.0)))) assertEquals(1.0, c.mesure(v, l), 0.0)
        assertEquals(1.0, c.mesure(v.copy(pente = 0.0), listOf(tour)), 0.0); assertEquals(1.0, c.mesure(v.copy(zoom = 11.0), listOf(tour)), 0.0)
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
