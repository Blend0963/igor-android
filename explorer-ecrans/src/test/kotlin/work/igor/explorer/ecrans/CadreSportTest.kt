package work.igor.explorer.ecrans

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.MargesCadre
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.SportCourse
import work.igor.commun.montre.SeanceResume
import work.igor.commun.sport.montagne.TuileDeparts
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.sport.appli.CotesCadre
import work.igor.explorer.ecrans.sport.appli.DessinSeance
import work.igor.explorer.ecrans.sport.appli.EtatAppliSport
import work.igor.explorer.ecrans.sport.appli.MoteurAppliSport
import work.igor.explorer.ecrans.sport.appli.PageSport
import work.igor.explorer.ecrans.sport.appli.PaysSport
import work.igor.explorer.ecrans.sport.appli.PlaceVolet
import work.igor.explorer.ecrans.sport.appli.ecartees

/** Le volet d'Igor Sport et ses trois places, les départs du bloc, les autres passages (croquis 207). */
class CadreSportTest {
    private val places = listOf(PlaceVolet.MONTE to 110f, PlaceVolet.POSE to 440f, PlaceVolet.RABATTU to 760f)

    @Test fun `lache sans elan le volet va a la place la plus proche`() {
        assertEquals(PlaceVolet.MONTE, CotesCadre.auLacher(200f, 0f, places))
        assertEquals(PlaceVolet.POSE, CotesCadre.auLacher(500f, 100f, places))
        assertEquals(PlaceVolet.RABATTU, CotesCadre.auLacher(700f, -100f, places))
    }

    @Test fun `un elan va a la place suivante dans son sens`() {
        assertEquals(PlaceVolet.RABATTU, CotesCadre.auLacher(470f, 900f, places))
        assertEquals(PlaceVolet.MONTE, CotesCadre.auLacher(410f, -900f, places))
        assertEquals(PlaceVolet.RABATTU, CotesCadre.auLacher(760f, 900f, places))
        assertEquals(PlaceVolet.MONTE, CotesCadre.auLacher(110f, -900f, places))
    }

    @Test fun `sur un ecran bas le volet garde de la place en haut et en bas`() {
        val c = CotesCadre(1024f, 600f, 0f, 0f)
        assertTrue(c.deplie)
        for (v in listOf(20f, 330f, 760f, 890f)) assertTrue(c.volet(v) in c.haut + 60f..600f - c.nav - 40f)
    }

    @Test fun `le volet epouse son contenu, a chaque place, et garde la place prevue s'il est long`() {
        val page = PageSport("p", 440f, null, haut = {}, corps = {})
        val plein = CotesCadre(412f, 893f, 0f, 0f)
        for (p in PlaceVolet.entries) for (n in 40..900 step 20) {
            val y = CotesCadre(412f, 893f, 0f, 0f) { n.toFloat() }.place(p, page); val prevue = plein.place(p, page)
            assertTrue(y >= prevue)
            // Entre la poignée et les onglets : jamais plus que le contenu.
            assertTrue("$p $n", 893f - plein.nav - y - CotesCadre.POIGNEE <= n + .01f)
            if (n >= 893f - plein.nav - prevue - CotesCadre.POIGNEE) assertEquals(prevue, y, .01f)
        }
    }

    private fun depart(id: String, s: SportCourse, lat: Double) = DepartCourse(id, id, s, 10.0, 300.0, false, true, PointGeo(lat, 5.8), null, null, null, "osm")

    @Test fun `les departs du bloc du plus proche au plus loin sans doublon`() {
        fun t(id: String?, d: String, lat: Double, nom: String? = id) = TuileDeparts.Depart(PointGeo(lat, 5.8), listOfNotNull(id?.let { "id" to it }, "d" to d, nom?.let { "nom" to it }, "km" to 9.4f).toMap())
        val l = listOf(t("a", "course", 45.05), t("b", "rando", 45.01), t("b", "rando", 45.01), t(null, "velo", 45.0), t("x", "inconnu", 45.0), t("c", "velo", 45.02, nom = ""))
        val r = PaysSport.de(l, PointGeo(45.0, 5.8), loin = true)
        assertEquals(listOf("b", "c", "a"), r.map { it.id })
        assertEquals(FamilleSport.deCle("velo")!!.nom, r[1].nom)
        assertEquals(1.11, r[0].eloignementKm!!, .02)
        // Sans la position du téléphone, aucune distance ne s'invente.
        assertEquals(null, PaysSport.de(l, PointGeo(45.0, 5.8), loin = false)[0].eloignementKm)
    }

    @Test fun `deux epingles ne se marchent pas dessus`() {
        val l = listOf(depart("a", SportCourse.TRAIL, 45.0), depart("b", SportCourse.TRAIL, 45.001), depart("c", SportCourse.TRAIL, 45.02))
        assertEquals(listOf("a", "c"), ecartees(l, 650.0) { it.depart }.map { it.id })
    }

    private val trace = (0..40).map { PointGeo(45.0 + it * .001, 5.0) }
    private fun seance(id: String, l: List<PointGeo>) = SeanceResume(id, "trail", 0L, 600, 1000.0, 10.0, 10.0, 100, 120, 150, apercu = l)

    @Test fun `mes autres passages sont ceux qui longent le trace`() {
        val s = listOf(seance("moi", trace), seance("pareil", trace.map { it.copy(lon = 5.001) }), seance("ailleurs", trace.map { it.copy(lat = it.lat + 1) }), seance("croise", (0..40).map { PointGeo(45.02, 4.9 + it * .005) }))
        assertEquals(listOf("pareil"), DessinSeance.passages("moi", trace, s).map { it.id })
    }

    @Test fun `le trace se recadre avec les marges du volet`() = runBlocking {
        val etat = EtatAppliSport(); val carte = CarteFactice(); val moteur = MoteurAppliSport(etat, null, carte)
        moteur.ouvre(seance("s1", trace))
        etat.margesSeance.value = MargesCadre(120, 76, 227, 40)
        moteur.recadre()
        assertEquals(etat.margesSeance.value, carte.margesCadre)
    }
}
