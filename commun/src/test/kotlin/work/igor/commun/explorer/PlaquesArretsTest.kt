package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Croquis 159, proposition B (choisie le 21 décembre) : la lettre du mode, puis les lignes dans leurs couleurs. */
class PlaquesArretsTest {
    private fun station(mode: String, vararg lignes: Pair<String, String>, modes: List<String> = lignes.map { mode }) =
        Station(PointGeo(48.85, 2.35), mode, lignes.firstOrNull()?.second ?: "", lignes.firstOrNull()?.first ?: "", lignes.joinToString(" · ") { it.first },
            lignes.mapIndexed { i, (ref, c) -> LigneDeStation(modes[i], ref, c) })

    private val denfert = station("subway", "4" to "#C04191", "6" to "#83C491", "14" to "#662483", "11" to "#8D5E2A",
        modes = listOf("subway", "subway", "subway", "subway"))

    @Test fun `a metro station with several lines shows them all close up, the first one from afar`() {
        val pres = PlaquesArrets.de(denfert, 16.0)
        assertEquals("M", pres.lettre)
        assertEquals(listOf("4", "6", "14"), pres.pastilles.map { it.texte })
        assertEquals(listOf("#C04191", "#83C491", "#662483"), pres.pastilles.map { it.couleur })
        assertTrue(pres.pastilles.all { it.forme == FormePastille.ROND })
        assertEquals(1, pres.plus)
        // Sur le vert clair du 6, l'encre est sombre.
        assertEquals(Gares.encre("#83C491"), pres.pastilles[1].encre); assertNotEquals("#FFFFFF", pres.pastilles[1].encre)
        val loin = PlaquesArrets.de(denfert, 13.0)
        assertEquals(listOf("4"), loin.pastilles.map { it.texte }); assertEquals(0, loin.plus)
    }

    @Test fun `each mode its letter and the shape of its badges`() {
        val rer = PlaquesArrets.de(station("rer", "B" to "#5291CE", "D" to "#00814F"), 16.0)
        assertEquals("RER", rer.lettre); assertTrue(rer.pastilles.all { it.forme == FormePastille.CARRE })
        val tram = PlaquesArrets.de(station("tram", "3a" to "#9F9825"), 16.0)
        assertEquals("T", tram.lettre); assertEquals(FormePastille.RECTANGLE, tram.pastilles.single().forme)
        val bus = PlaquesArrets.de(station("bus", "38" to "#5a7d9a", "91" to "#5a7d9a"), 16.0)
        assertEquals("B", bus.lettre); assertEquals(listOf("38", "91"), bus.pastilles.map { it.texte })
        for (m in listOf("train", "transilien", "")) assertNull(PlaquesArrets.de(station(m, "TER" to "#7d8796"), 16.0).lettre)
        assertEquals(FormePastille.CARRE, PlaquesArrets.forme("transilien"))
        // Une gare où passent RER et métro : la lettre du mode principal, chaque pastille de la forme de sa ligne.
        val mixte = PlaquesArrets.de(station("subway", "4" to "#C04191", "B" to "#5291CE", modes = listOf("subway", "rer")), 16.0)
        assertEquals(listOf(FormePastille.ROND, FormePastille.CARRE), mixte.pastilles.map { it.forme })
    }

    @Test fun `lines without a number are left out, long numbers cut, bad colours neutral, no duplicates`() {
        val s = station("bus", "" to "#5a7d9a", "Noctilien" to "rouge", "38" to "#5A7D9A", "38" to "#5a7d9a")
        val p = PlaquesArrets.de(s, 16.0)
        assertEquals(listOf("Noct", "38"), p.pastilles.map { it.texte })
        assertEquals(PlaquesArrets.COULEUR_NEUTRE, p.pastilles[0].couleur)
        // Sans aucune ligne : la lettre seule.
        val nue = PlaquesArrets.de(station("subway"), 16.0)
        assertEquals("M", nue.lettre); assertTrue(nue.pastilles.isEmpty()); assertEquals(0, nue.plus)
    }

    @Test fun `the image name is unique per drawing and safe for the map engine`() {
        val a = PlaquesArrets.de(denfert, 16.0); val b = PlaquesArrets.de(denfert, 13.0)
        assertNotEquals(PlaquesArrets.nom(a), PlaquesArrets.nom(b))
        assertEquals(PlaquesArrets.nom(a), PlaquesArrets.nom(PlaquesArrets.de(denfert, 17.0)))
        assertTrue(PlaquesArrets.nom(a).matches(Regex("[a-z0-9_+-]+")))
        assertTrue(PlaquesArrets.nom(PlaquesArrets.de(station("tram", "T3a" to "#9F9825"), 16.0)).matches(Regex("[a-z0-9_+-]+")))
    }

    @Test fun `the width grows with the lines it carries`() {
        val un = PlaquesArrets.largeurDp(PlaquesArrets.de(denfert, 13.0)); val trois = PlaquesArrets.largeurDp(PlaquesArrets.de(denfert, 16.0))
        assertTrue(trois > un)
        assertTrue(PlaquesArrets.largeurDp(PlaquesArrets.de(station("subway"), 16.0)) < un)
        assertTrue(trois <= 140)
    }

    @Test fun `Mapbox's stops get the letter of their mode alone`() {
        assertEquals(4, PlaquesArrets.mapbox().size)
        val m = PlaquesArrets.mapbox().toMap()
        assertEquals("M", m.getValue(PlaquesArrets.nomMapbox("metro_rail")).lettre)
        assertEquals("T", m.getValue(PlaquesArrets.nomMapbox("tram")).lettre)
        assertEquals(PlaquesArrets.nomMapbox("tram"), PlaquesArrets.nomMapbox("light_rail"))
        assertEquals("B", m.getValue(PlaquesArrets.nomMapbox("bus")).lettre)
        assertNull(m.getValue(PlaquesArrets.nomMapbox("rail")).lettre)
        assertTrue(PlaquesArrets.mapbox().all { it.second.pastilles.isEmpty() })
    }

    @Test fun `the zoom-11 squares igor-geo covers become one multipolygon for Mapbox's "within"`() {
        assertNull(PlaquesArrets.couverture(emptySet()))
        val g = Json.parseToJsonElement(PlaquesArrets.couverture(setOf("11/1036/704", "11/1037/704"))!!).jsonObject
        assertEquals("MultiPolygon", g["type"]!!.jsonPrimitive.content)
        val polys = g["coordinates"]!!.jsonArray
        assertEquals(2, polys.size)
        // Un anneau fermé de 5 points, dans l'ordre ouest-sud, est-sud, est-nord, ouest-nord.
        val anneau = polys[0].jsonArray[0].jsonArray
        assertEquals(5, anneau.size); assertEquals(anneau.first(), anneau.last())
        val (o, s, e, n) = Carreaux.bornes(11, 1036, 704)
        assertEquals(o, anneau[0].jsonArray[0].jsonPrimitive.content.toDouble(), 1e-9)
        assertEquals(s, anneau[0].jsonArray[1].jsonPrimitive.content.toDouble(), 1e-9)
        assertEquals(e, anneau[2].jsonArray[0].jsonPrimitive.content.toDouble(), 1e-9)
        assertEquals(n, anneau[2].jsonArray[1].jsonPrimitive.content.toDouble(), 1e-9)
        // Une clé mal formée est ignorée.
        assertNull(PlaquesArrets.couverture(setOf("12/1/1", "x", "11/a/b")))
    }

    @Test fun `Mapbox's stop layer - shapes by mode, hidden only inside the squares igor-geo covers`() {
        fun calque(s: String) = Json.parseToJsonElement(s).jsonObject
        val libre = calque(Epingles.calqueArrets(emptySet(), couverts = emptySet()))
        val image = libre["layout"]!!.jsonObject["icon-image"].toString()
        assertTrue(image.contains(PlaquesArrets.nomMapbox("metro_rail"))); assertTrue(image.contains(PlaquesArrets.nomMapbox("bus")))
        // Le bac garde son épingle.
        assertTrue(image.contains("igl|transport|ferry"))
        assertTrue(!libre["filter"].toString().contains("within"))
        val couvert = calque(Epingles.calqueArrets(emptySet(), couverts = setOf("11/1036/704")))
        val f = couvert["filter"].toString()
        assertTrue(f, f.contains("[\"!\",[\"within\","))
        assertTrue(f.contains("MultiPolygon"))
        // Ailleurs que sous un carré couvert, l'icône est la même : les métros de Mapbox ne disparaissent plus en bloc.
        assertEquals(image, couvert["layout"]!!.jsonObject["icon-image"].toString())
        assertEquals(Epingles.filtreArrets(setOf("11/1036/704")).toString(), f)
    }

    @Test fun `the passages say where and when they were read`() {
        fun d(source: String?) = Departs(true, true, null, null, emptyList(), emptyList(), source)
        assertEquals("lu chez Île-de-France Mobilités à l'instant", Gares.lu(d("prim"), 3_000))
        assertEquals("lu chez Île-de-France Mobilités il y a 20 s", Gares.lu(d("prim"), 24_000))
        assertEquals("lu chez la SNCF il y a 2 min", Gares.lu(d("sncf"), 150_000))
        assertNull(Gares.lu(d(null), 0)); assertNull(Gares.lu(d("autre"), 0))
        assertEquals("lu chez la SNCF à l'instant", Gares.lu(d("sncf"), -5))
    }
}
