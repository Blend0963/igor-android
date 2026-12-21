package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Croquis 162 : ne montrer que certains modes de transport (métro, RER·Train, tram, bus, autres). */
class FiltreTransportsTest {
    private fun st(mode: String, vararg lignes: Pair<String, String>) =
        Station(PointGeo(48.85, 2.35), mode, "#000000", lignes.firstOrNull()?.second ?: "", "", lignes.map { (m, r) -> LigneDeStation(m, r, "#123456") })
    private fun ligne(mode: String, ref: String) = LigneTransport("$mode-$ref", mode, ref, "#123456", ref, "", emptyList())
    private val tout = ModeTransport.entries.toSet()

    @Test fun `chaque mode tombe dans son groupe`() {
        assertEquals(ModeTransport.METRO, ModeTransport.de("subway"))
        assertEquals(ModeTransport.METRO, ModeTransport.de("Métro"))
        assertEquals(ModeTransport.RER_TRAIN, ModeTransport.de("rer"))
        assertEquals(ModeTransport.RER_TRAIN, ModeTransport.de("transilien"))
        assertEquals(ModeTransport.RER_TRAIN, ModeTransport.de("train"))
        assertEquals(ModeTransport.RER_TRAIN, ModeTransport.de("TER"))
        assertEquals(ModeTransport.TRAM, ModeTransport.de("light_rail"))
        assertEquals(ModeTransport.BUS, ModeTransport.de("noctilien"))
        assertEquals(ModeTransport.AUTRES, ModeTransport.de("ferry"))
        assertEquals(ModeTransport.AUTRES, ModeTransport.de(""))
        assertEquals(ModeTransport.AUTRES, ModeTransport.de("funicular"))
    }

    @Test fun `tout montre ne change rien`() {
        val d = DessinTransports(listOf(ligne("bus", "238")), listOf(st("bus", "bus" to "238")))
        assertEquals(d, FiltreTransports.applique(d, tout))
    }

    @Test fun `sans bus les arrets et les traces de bus partent`() {
        val d = DessinTransports(listOf(ligne("bus", "238"), ligne("subway", "4")), listOf(st("bus", "bus" to "238"), st("subway", "subway" to "4")))
        val f = FiltreTransports.applique(d, tout - ModeTransport.BUS)
        assertEquals(listOf("4"), f.lignes.map { it.ref })
        assertEquals(listOf("subway"), f.stations.map { it.mode })
    }

    @Test fun `une gare a plusieurs modes garde le mode montre et ses seules lignes`() {
        val gare = st("bus", "bus" to "238", "rer" to "C", "bus" to "361")
        val f = FiltreTransports.applique(DessinTransports(emptyList(), listOf(gare)), setOf(ModeTransport.RER_TRAIN))
        val s = f.stations.single()
        assertEquals("rer", s.mode)
        assertEquals(listOf("C"), s.lignes.map { it.ref })
        assertEquals("l'identifiant (toucher) ne change pas", Gares.id(gare), Gares.id(s))
    }

    @Test fun `le mode montre le plus fort passe devant`() {
        val gare = st("bus", "bus" to "238", "tram" to "T2", "subway" to "1")
        assertEquals("subway", FiltreTransports.station(gare, tout - ModeTransport.BUS)!!.mode)
        assertEquals("tram", FiltreTransports.station(gare, setOf(ModeTransport.TRAM, ModeTransport.BUS))!!.mode)
    }

    @Test fun `une station sans lignes suit son propre mode`() {
        assertNull(FiltreTransports.station(st("tram"), setOf(ModeTransport.METRO)))
        assertEquals("tram", FiltreTransports.station(st("tram"), setOf(ModeTransport.TRAM))!!.mode)
    }

    @Test fun `on ne peut pas tout decocher`() {
        val seul = setOf(ModeTransport.METRO)
        assertEquals(seul, FiltreTransports.bascule(seul, ModeTransport.METRO))
        assertEquals(seul + ModeTransport.BUS, FiltreTransports.bascule(seul, ModeTransport.BUS))
        assertEquals(tout - ModeTransport.TRAM, FiltreTransports.bascule(tout, ModeTransport.TRAM))
    }

    @Test fun `le choix se garde en texte et se relit prudemment`() {
        val m = setOf(ModeTransport.METRO, ModeTransport.TRAM)
        assertEquals(m, FiltreTransports.lis(FiltreTransports.ecris(m)))
        assertEquals(tout, FiltreTransports.lis(null))
        assertEquals(tout, FiltreTransports.lis(""))
        assertEquals(tout, FiltreTransports.lis("n'importe,quoi"))
        assertEquals(setOf(ModeTransport.BUS), FiltreTransports.lis("bus,inconnu"))
    }

    @Test fun `tout montre se dit`() {
        assertTrue(FiltreTransports.toutMontre(tout))
        assertFalse(FiltreTransports.toutMontre(tout - ModeTransport.AUTRES))
    }

    @Test fun `le mode propre de la station compte aussi quand elle a des lignes`() {
        val gare = st("rer", "bus" to "238")
        val s = FiltreTransports.station(gare, setOf(ModeTransport.RER_TRAIN))!!
        assertEquals("rer", s.mode)
        assertTrue(s.lignes.isEmpty())
        assertEquals("#000000", s.couleur)
    }

    @Test fun `le mode propre le plus fort garde sa couleur`() {
        val gare = st("rer", "bus" to "238", "rer" to "C").copy(couleur = "#FFCC00")
        val s = FiltreTransports.station(gare.copy(lignes = listOf(LigneDeStation("bus", "238", "#123456"))), setOf(ModeTransport.RER_TRAIN, ModeTransport.BUS))!!
        assertEquals("rer", s.mode)
        assertEquals("#FFCC00", s.couleur)
    }
}
