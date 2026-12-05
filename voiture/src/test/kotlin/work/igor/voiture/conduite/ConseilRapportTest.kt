package work.igor.voiture.conduite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Le conseil de passage : seulement quand il est utile, sans bavardage. Boîte inventée. */
class ConseilRapportTest {
    private val boite = listOf(8.0, 15.0, 23.0, 32.0, 41.0, 50.0)
    private fun en(n: Int) = Engage.Rapport(n, boite[n - 1])
    private fun vitesse(n: Int, regime: Double) = boite[n - 1] * regime / 1000

    /** [secondes] secondes au même régime, deux relevés par seconde ; le dernier conseil. */
    private fun ConseilRapport.tient(n: Int, regime: Double, charge: Double, depuis: Long, secondes: Double): Pair<Conseil?, Long> {
        var t = depuis
        var c: Conseil? = null
        repeat((secondes * 2).toInt()) { c = evalue(en(n), boite, regime, charge, vitesse(n, regime), t); t += 500 }
        return c to t
    }

    @Test fun `monter quand le regime est haut et le rapport superieur tient`() {
        val c = ConseilRapport()
        val (conseil, _) = c.tient(3, 2600.0, 40.0, 0, 3.0)
        assertEquals(Conseil(Sens.Monter, 4), conseil)
        assertEquals("passez la 4e", conseil!!.texte)
        assertEquals("▲ 4", conseil.court)
    }

    @Test fun `pas de conseil tout de suite il faut qu'il tienne`() {
        val c = ConseilRapport()
        val (conseil, _) = c.tient(3, 2600.0, 40.0, 0, 1.0)
        assertNull(conseil)
    }

    @Test fun `descendre quand le moteur peine`() {
        val c = ConseilRapport()
        val (conseil, _) = c.tient(4, 1050.0, 50.0, 0, 3.0)
        assertEquals(Conseil(Sens.Descendre, 3), conseil)
        assertEquals("rétrogradez en 3e", conseil!!.texte)
        assertEquals("▼ 3", conseil.court)
        assertEquals("rétrogradez en 1re", Conseil(Sens.Descendre, 1).texte)
    }

    @Test fun `en sixieme jamais monter en premiere jamais descendre`() {
        assertNull(ConseilRapport().tient(6, 3000.0, 30.0, 0, 4.0).first)
        assertNull(ConseilRapport().tient(1, 1000.0, 30.0, 0, 4.0).first)
    }

    @Test fun `pas de conseil pied au plancher`() {
        assertNull(ConseilRapport().tient(3, 2600.0, 95.0, 0, 4.0).first)
    }

    @Test fun `en charge le seuil pour monter est plus haut`() {
        assertNull(ConseilRapport().tient(3, 2800.0, 75.0, 0, 4.0).first)
        assertEquals(Conseil(Sens.Monter, 4), ConseilRapport().tient(3, 3400.0, 75.0, 0, 4.0).first)
    }

    @Test fun `pas de conseil en forte acceleration`() {
        val c = ConseilRapport()
        var t = 0L
        var dernier: Conseil? = null
        // 2 600 tr/min en 3e mais la vitesse grimpe vite (plus de 2 m/s²) : on laisse faire.
        repeat(12) { i ->
            val v = 40.0 + i * 4.0
            dernier = c.evalue(en(3), boite, v / boite[2] * 1000, 60.0, v, t); t += 500
        }
        assertNull(dernier)
    }

    @Test fun `monter ne propose pas un regime trop bas au rapport superieur`() {
        // 2 400 tr/min en 1re : en 2e on tomberait à 1 280 tr/min, sous 1 300.
        assertNull(ConseilRapport().tient(1, 2400.0, 30.0, 0, 4.0).first)
    }

    @Test fun `le conseil reste un peu malgre un regime qui hesite`() {
        val c = ConseilRapport()
        var (conseil, t) = c.tient(3, 2600.0, 40.0, 0, 3.0)
        assertEquals(Conseil(Sens.Monter, 4), conseil)
        // Le régime retombe un peu sous le seuil : le conseil ne clignote pas.
        val r = c.tient(3, 2250.0, 40.0, t, 1.0); conseil = r.first; t = r.second
        assertEquals(Conseil(Sens.Monter, 4), conseil)
        // Il retombe franchement et longtemps : le conseil s'en va.
        conseil = c.tient(3, 1800.0, 40.0, t, 3.0).first
        assertNull(conseil)
    }

    @Test fun `le conseil suivi s'en va tout de suite`() {
        val c = ConseilRapport()
        val (conseil, t) = c.tient(3, 2600.0, 40.0, 0, 3.0)
        assertEquals(Conseil(Sens.Monter, 4), conseil)
        assertNull(c.evalue(en(4), boite, 1900.0, 40.0, vitesse(4, 1900.0), t))
    }

    @Test fun `debraye ou inconnu pas de conseil`() {
        val c = ConseilRapport()
        c.tient(3, 2600.0, 40.0, 0, 3.0)
        assertNull(c.evalue(Engage.PointMort, boite, 2600.0, 40.0, 60.0, 4_000))
        assertNull(c.evalue(Engage.Inconnu, boite, 2600.0, 40.0, 60.0, 4_500))
    }
}
