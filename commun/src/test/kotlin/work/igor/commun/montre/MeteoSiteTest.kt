package work.igor.commun.montre

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException

/** La météo de la montre, demandée au site (igor-geo) : la position arrondie à 0,01°, la réponse lue strictement. */
class MeteoSiteTest {
    // Un lieu inventé, au milieu de nulle part.
    private val reponse = """{"lieu":"Villeneuve","t":1796000000000,
        "maintenant":{"t":1796000000000,"temp":4.5,"code":3,"ventKmh":12.0,"ventDir":250,"humidite":80,"pluieProba":10,"ressentie":2.1},
        "heures":[{"t":1796003600000,"temp":5.0,"code":61}],
        "jours":[{"date":"2026-12-07","min":1.0,"max":7.5,"code":61,"pluieProba":70}],
        "inconnu":true}"""

    @Test fun `la position arrondie a 0,01 degre, point decimal`() {
        assertEquals("45.12", MeteoSite.arrondi(45.1234))
        assertEquals("45.13", MeteoSite.arrondi(45.125001))
        assertEquals("-1.50", MeteoSite.arrondi(-1.4999))
        assertEquals("0.00", MeteoSite.arrondi(-0.001))
    }

    @Test fun `le chemin, avec la position si elle est sure, sinon sans`() {
        assertEquals("/site/app/montre/meteo?lat=45.12&lon=6.01", MeteoSite.chemin(45.1234, 6.0111))
        assertEquals("/site/app/montre/meteo", MeteoSite.chemin(null, 6.0))
        assertEquals("/site/app/montre/meteo", MeteoSite.chemin(95.0, 6.0))
        assertEquals("/site/app/montre/meteo", MeteoSite.chemin(Double.NaN, 6.0))
        assertEquals("/site/app/montre/meteo", MeteoSite.chemin(45.0, 181.0))
    }

    @Test fun `la reponse du site devient la Meteo du contrat`() {
        val m = MeteoSite.lis(reponse)!!
        assertEquals("Villeneuve", m.lieu)
        assertEquals(4.5, m.maintenant.temp, 0.0)
        assertEquals(1, m.heures.size)
        assertEquals("2026-12-07", m.jours.single().date)
    }

    @Test fun `une reponse illisible ou sans maintenant ne donne rien`() {
        assertNull(MeteoSite.lis("pas du json"))
        assertNull(MeteoSite.lis("[]"))
        assertNull(MeteoSite.lis("""{"lieu":"Villeneuve","t":1}"""))
        assertNull(MeteoSite.lis("""{"ok":false,"error":"geo"}"""))
    }

    @Test fun `trop d'heures et de jours sont bornes`() {
        val heures = (0 until 40).joinToString(",") { """{"t":$it,"temp":1.0,"code":0}""" }
        val jours = (0 until 12).joinToString(",") { """{"date":"2026-12-0${it % 9 + 1}","min":0.0,"max":1.0,"code":0}""" }
        val m = MeteoSite.lis("""{"lieu":"X","t":1,"maintenant":{"t":1,"temp":1.0,"code":0},"heures":[$heures],"jours":[$jours]}""")!!
        assertEquals(24, m.heures.size)
        assertEquals(7, m.jours.size)
    }

    @Test fun `le client lit la meteo, et leve si le site refuse`() = runBlocking {
        var chemin = ""
        val ok = ClientMontre(Porte { _, c, _ -> chemin = c; Answer(200, reponse) })
        assertEquals("Villeneuve", ok.meteo(45.1234, 6.0).lieu)
        assertEquals("/site/app/montre/meteo?lat=45.12&lon=6.00", chemin)
        val non = ClientMontre(Porte { _, _, _ -> Answer(503, """{"ok":false,"error":"geo"}""") })
        try { non.meteo(null, null); fail() } catch (e: SiteException) { assertTrue(e.status == 503) }
    }
}
