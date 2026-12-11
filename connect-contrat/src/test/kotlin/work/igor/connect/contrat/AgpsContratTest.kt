package work.igor.connect.contrat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les messages des données satellites (AGPS). Les chemins sont de forme plausible, inventés. */
class AgpsContratTest {
    private val chemin = "/ephemeris/cpe/sony/lle-7day.bin"

    @Test fun allerRetourDonneesAgps() {
        val m = DonneesAgps(chemin, 61_440, modifie = 1_796_500_000_000L)
        val json = Wire.encode(m)
        assertTrue(json.contains("\"type\":\"donneesAgps\""))
        assertTrue(json.contains("\"v\":1"))
        assertEquals(m, Wire.decodeVersConnect(json))
    }

    @Test fun donneesAgpsSansDate() {
        val m = Wire.decodeVersConnect("""{"v":1,"type":"donneesAgps","chemin":"$chemin","taille":10}""")
        assertEquals(DonneesAgps(chemin, 10, null), m)
    }

    @Test fun allerRetourEffacerAgps() {
        val m = EffacerAgps(chemin)
        assertTrue(Wire.encode(m).contains("\"type\":\"effacerAgps\""))
        assertEquals(m, Wire.decodeVersConnect(Wire.encode(m)))
    }

    @Test fun allerRetourAgpsEtat() {
        val m = AgpsEtat(listOf(
            CheminAgps(chemin, demande = 1_796_500_000_000L, resultat = ResultatAgps.SERVI, taille = 61_440,
                recu = 1_796_400_000_000L, date = 1_796_300_000_000L, servi = 1_796_500_000_000L),
            CheminAgps("/rxnetworks/rto.gz", resultat = ResultatAgps.ABSENT, refus = ResultatAgps.TROP_VIEUX),
        ))
        val json = Wire.encode(m)
        assertTrue(json.contains("\"type\":\"agpsEtat\""))
        assertEquals(m, Wire.decodeDeConnect(json))
    }

    @Test fun champInconnuIgnore() {
        val m = Wire.decodeDeConnect("""{"v":1,"type":"agpsEtat","chemins":[{"chemin":"$chemin","nouveau":true}],"plus":1}""")
        assertEquals(AgpsEtat(listOf(CheminAgps(chemin))), m)
    }

    @Test fun versionPlusRecenteIgnoree() {
        assertNull(Wire.decodeVersConnect("""{"v":2,"type":"donneesAgps","chemin":"$chemin","taille":10}"""))
    }

    @Test fun cheminsValides() {
        assertTrue(DonneesAgps.cheminValide(chemin))
        assertTrue(DonneesAgps.cheminValide("/ephemeris/v2/cpe"))
        assertTrue(DonneesAgps.cheminValide("/rxnetworks/rto/7day.gz"))
        assertFalse(DonneesAgps.cheminValide(null))
        assertFalse(DonneesAgps.cheminValide(""))
        assertFalse(DonneesAgps.cheminValide("/ephemeris/"))
        assertFalse(DonneesAgps.cheminValide("/weather/v2/forecast"))
        assertFalse(DonneesAgps.cheminValide("/ephemeris/../oauth"))
        assertFalse(DonneesAgps.cheminValide("/ephemeris//x"))
        assertFalse(DonneesAgps.cheminValide("/ephemeris/cpe?constellations=GPS"))
        assertFalse(DonneesAgps.cheminValide("/ephemeris/cpe sony"))
        assertFalse(DonneesAgps.cheminValide("/ephemeris/" + "a".repeat(DonneesAgps.CHEMIN_MAX)))
    }
}
