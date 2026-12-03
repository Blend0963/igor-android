package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ZoneCarteTest {
    @Test fun `a square around the centre, its sides at the radius`() {
        val z = ZoneCarte.autour(48.85, 2.35, 10.0)!!
        // 10 km en latitude ≈ 0,0899° ; en longitude, divisé par cos(48,85°)
        assertEquals(48.85 - 0.0899, z.sud, 0.001)
        assertEquals(48.85 + 0.0899, z.nord, 0.001)
        assertEquals(2.35 - 0.1367, z.ouest, 0.002)
        assertEquals(2.35 + 0.1367, z.est, 0.002)
        assertEquals(400.0, z.surfaceKm2, 1.0)
    }

    @Test fun `the ring is closed, in longitude then latitude`() {
        val r = ZoneCarte.autour(45.0, 5.0, 2.0)!!.anneau()
        assertEquals(5, r.size)
        assertEquals(r.first(), r.last())
        assertTrue(r.all { (lon, lat) -> abs(lon - 5.0) < 0.1 && abs(lat - 45.0) < 0.1 })
    }

    @Test fun `nonsense is refused`() {
        assertNull(ZoneCarte.autour(95.0, 2.0, 5.0))
        assertNull(ZoneCarte.autour(48.0, 200.0, 5.0))
        assertNull(ZoneCarte.autour(48.0, 2.0, 0.0))
        assertNull(ZoneCarte.autour(48.0, 2.0, 501.0))
        assertNull(ZoneCarte.autour(89.5, 2.0, 100.0)) // déborde du pôle
    }
}

class MesureImagesTest {
    @Test fun `average, lowest, and the share of slow seconds`() {
        val m = MesureImages()
        listOf(60.0, 58.0, 24.0, 60.0, 28.0).forEach(m::ajoute)
        assertEquals(46.0, m.moyenne, 0.001)
        assertEquals(24.0, m.plusBas, 0.001)
        assertEquals(0.4, m.partSous(30.0), 0.001)
        assertEquals(5, m.nombre)
    }

    @Test fun `nothing measured says so`() {
        val m = MesureImages()
        assertEquals(0, m.nombre)
        assertEquals("aucune mesure", m.resume())
    }

    @Test fun `the summary reads in French`() {
        val m = MesureImages()
        repeat(10) { m.ajoute(55.0) }
        assertEquals("55 images/s en moyenne, 55 au plus bas, 0 % du temps sous 30", m.resume())
    }

    @Test fun `bad values are ignored`() {
        val m = MesureImages()
        m.ajoute(Double.NaN); m.ajoute(-1.0); m.ajoute(1000.0); m.ajoute(30.0)
        assertEquals(1, m.nombre)
    }
}

class TailleTest {
    @Test fun `sizes in French units`() {
        assertEquals("0 octet", taille(0))
        assertEquals("512 octets", taille(512))
        assertEquals("1,5 Ko", taille(1536))
        assertEquals("820 Mo", taille(820L * 1024 * 1024))
        assertEquals("1,4 Go", taille((1.4 * 1024 * 1024 * 1024).toLong()))
    }

    @Test fun `the report is plain text, without any key`() {
        val r = RapportEssai(
            appareil = "autoradio", zone = ZoneCarte.autour(48.85, 2.35, 10.0)!!, zoomMax = 16,
            ressources = 1234, octets = 300L * 1024 * 1024, dureeS = 95, enLigne = MesureImages().apply { ajoute(50.0) },
            horsLigne = MesureImages().apply { ajoute(45.0) }, horsLigneOk = true, erreurs = listOf("une tuile refusée"),
            prevues = 1500, manquantes = 3, heure = "3 déc. 18:05",
        ).texte()
        assertTrue(r.contains("Zone : carré de 20 km de côté (400 km²), zooms 0 à 16"))
        assertTrue(r.contains("Téléchargé : 300 Mo, 1234 / 1500 ressources, en 1 min 35 s"))
        assertTrue(r.contains("3 déc. 18:05"))
        assertTrue(r.contains("3 tuiles manquantes"))
        assertTrue(r.contains("Hors ligne : la carte s'affiche"))
        assertTrue(r.contains("une tuile refusée"))
        assertFalse(r.contains("pk."))
    }
}
