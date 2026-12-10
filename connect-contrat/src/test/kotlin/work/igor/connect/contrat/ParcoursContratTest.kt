package work.igor.connect.contrat

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParcoursContratTest {
    private val id = "0f8fad5b-d9cb-469f-a165-70867728950e"

    @Test fun allerRetourEnvoyerParcours() {
        val m = EnvoyerParcours(id, "Tour du lac", true, 1234)
        assertEquals(m, Wire.decodeVersConnect(Wire.encode(m)))
        assertTrue(Wire.encode(m).contains("\"type\":\"parcours\""))
    }

    @Test fun allerRetourParcoursEtat() {
        val m = ParcoursEtat(id, EtapeParcours.Envoi, 40)
        assertEquals(m, Wire.decodeDeConnect(Wire.encode(m)))
        val r = ParcoursEtat(id, EtapeParcours.Refuse, raison = RaisonParcours.COUPURE)
        assertEquals(r, Wire.decodeDeConnect(Wire.encode(r)))
    }

    @Test fun idNonUuidIgnore() {
        assertNull(Wire.decodeVersConnect(Wire.encode(EnvoyerParcours("../../x", "a", true, 10))))
        assertNull(Wire.decodeDeConnect(Wire.encode(ParcoursEtat("pas-un-uuid", EtapeParcours.Envoye))))
    }

    @Test fun pointsHorsBornesIgnore() {
        assertNull(Wire.decodeVersConnect(Wire.encode(EnvoyerParcours(id, "a", true, 1))))
        assertNull(Wire.decodeVersConnect(Wire.encode(EnvoyerParcours(id, "a", true, EnvoyerParcours.POINTS_MAX + 1))))
    }

    @Test fun nomCoupeEtNettoye() {
        val m = Wire.decodeVersConnect(Wire.encode(EnvoyerParcours(id, "Grande​ Traversée\u0007 des Alpes", false, 10))) as EnvoyerParcours
        assertEquals("Grande Traversé", m.nom)
    }

    @Test fun nomVideDevientParcours() {
        val m = Wire.decodeVersConnect(Wire.encode(EnvoyerParcours(id, "​ ", false, 10))) as EnvoyerParcours
        assertEquals("Parcours", m.nom)
    }

    @Test fun raisonInconnueDevientInvalideEtPourcentBorne() {
        val r = Wire.decodeDeConnect(Wire.encode(ParcoursEtat(id, EtapeParcours.Refuse, 250, "n'importe quoi"))) as ParcoursEtat
        assertEquals(RaisonParcours.INVALIDE, r.raison)
        assertEquals(100, r.pourcent)
    }

    @Test fun pointsFichierAllerRetour() {
        val lat = doubleArrayOf(45.1234567, -89.9999999, 0.0)
        val lon = doubleArrayOf(5.7654321, 179.9999999, -180.0)
        val ele = doubleArrayOf(1234.56, Double.NaN, -12.34)
        val o = PointsFichier.ecris(lat, lon, ele)
        assertEquals(36, o.size)
        val (la, lo, e) = PointsFichier.lis(o, 3)!!
        assertArrayEquals(lat, la, 1e-7)
        assertArrayEquals(lon, lo, 1e-7)
        assertEquals(1234.56, e[0], 0.01)
        assertTrue(e[1].isNaN())
        assertEquals(-12.34, e[2], 0.01)
    }

    @Test fun tailleFausseRefusee() {
        val o = PointsFichier.ecris(doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0, 2.0), doubleArrayOf(0.0, 0.0))
        assertNull(PointsFichier.lis(o, 3))
        assertNull(PointsFichier.lis(o.copyOf(23), 2))
        assertNull(PointsFichier.lis(ByteArray(12 * (EnvoyerParcours.POINTS_MAX + 1)), EnvoyerParcours.POINTS_MAX + 1))
    }

    @Test fun latitudeHorsBornesRefusee() {
        val o = PointsFichier.ecris(doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0, 2.0), doubleArrayOf(0.0, 0.0))
        // Latitude du premier point : 91° (910 000 000 en 1e-7).
        java.nio.ByteBuffer.wrap(o).putInt(0, 910_000_000)
        assertNull(PointsFichier.lis(o, 2))
    }

    @Test fun altitudeHorsBornesRefusee() {
        val o = PointsFichier.ecris(doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0, 2.0), doubleArrayOf(0.0, 0.0))
        java.nio.ByteBuffer.wrap(o).putInt(8, 2_000_000) // 20 km
        assertNull(PointsFichier.lis(o, 2))
    }
}
