package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeVoitureTest {
    private fun m(min: Int, niveau: Int, d: Double? = 30.0, ma: Int? = null, branche: Boolean = true) = MesureCharge(min * 60_000L, niveau, d, ma, branche)

    @Test fun `la batterie qui monte ne change rien a la carte`() {
        val s = SuiviCharge()
        for (i in 0..20) s.ajoute(m(i, 60 + i / 4))
        assertFalse(s.sobre)
    }

    @Test fun `un point perdu rend la carte sobre, deux regagnes la rendent a son allure`() {
        val s = SuiviCharge()
        s.ajoute(m(0, 60)); s.ajoute(m(5, 61)); assertFalse(s.sobre)
        s.ajoute(m(10, 60)); assertTrue(s.sobre)
        s.ajoute(m(15, 58)); s.ajoute(m(20, 59)); assertTrue(s.sobre)
        s.ajoute(m(25, 60)); assertFalse(s.sobre)
        s.ajoute(m(30, 59)); assertTrue(s.sobre)
    }

    @Test fun `le telephone chaud rend la carte sobre, jusqu'a ce qu'il refroidisse vraiment`() {
        val s = SuiviCharge()
        s.ajoute(m(0, 60, 38.9)); assertFalse(s.sobre)
        s.ajoute(m(1, 60, 39.0)); assertTrue(s.sobre)
        s.ajoute(m(2, 60, 37.5)); assertTrue(s.sobre)
        s.ajoute(m(3, 60, 37.0)); assertFalse(s.sobre)
    }

    @Test fun `le resume donne les chiffres du trajet`() {
        val s = SuiviCharge()
        s.ajoute(m(0, 62, 33.0, -200)); assertNull(s.resume())
        s.ajoute(m(20, 60, 41.2, -440)); s.ajoute(m(40, 58, 40.0, -320))
        assertEquals("62 % à 58 % en 40 min · 41 °C au plus · −320 mA en moyenne", s.resume())
    }

    @Test fun `le socle qui lache se voit dans le resume`() {
        val s = SuiviCharge()
        s.ajoute(m(0, 62, null)); s.ajoute(m(10, 61, null, branche = false))
        assertEquals("62 % à 61 % en 10 min · en charge 50 % du temps", s.resume())
    }

    @Test fun `un niveau illisible est laisse de cote`() {
        val s = SuiviCharge()
        s.ajoute(m(0, 60)); s.ajoute(m(1, -1)); assertFalse(s.sobre)
    }

    @Test fun `le courant en microamperes ou en milliamperes`() {
        assertEquals(-320, SuiviCharge.milliamperes(-320_000)); assertEquals(-320, SuiviCharge.milliamperes(-320))
        assertNull(SuiviCharge.milliamperes(Int.MIN_VALUE)); assertNull(SuiviCharge.milliamperes(0))
    }
}
