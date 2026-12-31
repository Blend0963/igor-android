package work.igor.telephone.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.meteo.HeureMeteo
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.meteo.Maintenant
import work.igor.commun.meteo.MeteoComplete
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps
import java.time.ZoneId

/** La météo du bandeau suit la voiture (31 décembre 2026). Positions inventées. */
class MeteoDirecteTest {
    private val t0 = 1_800_000_000_000L
    private val min = 60_000L
    private fun pos(km: Double, a: Long) = PositionVoiture(SourceGps.Usb, 45.0 + km / 111.2, 3.0, a, 8)
    private fun meteo(temp: Double? = 12.4, code: Int? = 3, heures: List<HeureMeteo> = emptyList()) =
        MeteoComplete(LieuMeteo("ici", "Là"), t0, null, Maintenant(temp = temp, code = code), heures = heures)
    private fun dit(m: MeteoDirecte, a: Long) = m.texte(a, ZoneId.of("UTC"))

    @Test fun `demandee des la premiere position, puis toutes les 5 minutes meme a l'arret`() {
        val m = MeteoDirecte()
        assertNull(m.aDemander(null, t0))
        assertNotNull(m.aDemander(pos(0.0, t0), t0))
        assertNull("une demande est en cours", m.aDemander(pos(0.0, t0), t0 + 1_000))
        m.recue(meteo(), t0)
        assertNull(m.aDemander(pos(0.0, t0 + 4 * min), t0 + 4 * min))
        assertNotNull(m.aDemander(pos(0.0, t0 + 5 * min), t0 + 5 * min))
    }

    @Test fun `en roulant, redemandee des 2 km, une minute au moins entre deux`() {
        val m = MeteoDirecte()
        m.aDemander(pos(0.0, t0), t0); m.recue(meteo(), t0)
        assertNull("trop tôt", m.aDemander(pos(3.0, t0 + 30_000), t0 + 30_000))
        assertNull("trop près", m.aDemander(pos(1.0, t0 + min), t0 + min))
        val p = m.aDemander(pos(2.1, t0 + min), t0 + min)
        assertEquals(45.0 + 2.1 / 111.2, p!!.lat, 1e-9)
    }

    @Test fun `un echec se retente apres une minute et garde la derniere meteo lue`() {
        val m = MeteoDirecte()
        m.aDemander(pos(0.0, t0), t0); m.recue(meteo(), t0)
        m.aDemander(pos(0.0, t0 + 5 * min), t0 + 5 * min); m.echec()
        assertEquals("12 °C · couvert", dit(m, t0 + 5 * min))
        assertNull(m.aDemander(pos(0.0, t0 + 5 * min), t0 + 5 * min + 30_000))
        assertNotNull(m.aDemander(pos(0.0, t0 + 6 * min), t0 + 6 * min))
    }

    @Test fun `une meteo trop vieille, ou d'un lieu laisse loin derriere, ne se montre plus`() {
        val m = MeteoDirecte()
        m.aDemander(pos(0.0, t0), t0); m.recue(meteo(), t0)
        assertNull(dit(m, t0 + 21 * min))
        m.aDemander(pos(16.0, t0 + 8 * min), t0 + 8 * min); m.echec()
        assertNull(dit(m, t0 + 8 * min))
    }

    @Test fun `la position connue, rien d'autre ne remplace la meteo en direct`() {
        val m = MeteoDirecte()
        assertFalse(m.suitLaVoiture(t0))
        m.aDemander(pos(0.0, t0), t0)
        assertTrue(m.suitLaVoiture(t0))
        m.refusee()
        assertFalse("site sans cette météo : celle du carnet sert", m.suitLaVoiture(t0))
        assertNull(m.aDemander(pos(9.0, t0 + 9 * min), t0 + 9 * min))
        m.oublie()
        assertNotNull(m.aDemander(pos(9.0, t0 + 9 * min), t0 + 9 * min))
    }

    @Test fun `une vieille position ne dit plus ou est la voiture`() {
        val m = MeteoDirecte()
        assertNull(m.aDemander(pos(0.0, t0), t0 + 31 * min))
        assertFalse(m.suitLaVoiture(t0 + 31 * min))
    }

    @Test fun `la phrase - la temperature arrondie, le ciel, la pluie qui vient`() {
        fun phrase(x: MeteoComplete): String? = MeteoDirecte().run { aDemander(pos(0.0, t0), t0); recue(x, t0); dit(this, t0) }
        assertEquals("0 °C · neige", phrase(meteo(-0.3, 73)))
        assertEquals("7 °C · ciel clair", phrase(meteo(7.0, 0).let { it.copy(maintenant = it.maintenant.copy(jour = false)) }))
        assertEquals("12 °C", phrase(meteo(12.0, null)))
        assertNull(phrase(meteo(null, null)))
        fun h(dans: Long, code: Int, proba: Int) = HeureMeteo(t0 + dans * min, 10.0, code, true, proba, 1.0)
        // t0 : 8 h 00 UTC.
        assertEquals("12 °C · couvert · pluie vers 9 h", phrase(meteo(heures = listOf(h(60, 61, 80)))))
        assertEquals("peu probable", "12 °C · couvert", phrase(meteo(heures = listOf(h(60, 61, 20)))))
        assertEquals("trop loin", "12 °C · couvert", phrase(meteo(heures = listOf(h(180, 61, 80)))))
        assertEquals("il pleut déjà", "12 °C · pluie", phrase(meteo(code = 63, heures = listOf(h(60, 61, 80)))))
    }
}
