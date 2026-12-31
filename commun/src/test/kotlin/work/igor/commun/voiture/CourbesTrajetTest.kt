package work.igor.commun.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CourbesTrajetTest {
    private val t = 1_798_000_000_000L
    private fun part(debut: Long, n: Int, vararg c: Pair<String, (Int) -> Double?>) = ReleveVoiture(t, debut, n, c.associate { (p, f) -> p to List(n, f) })

    @Test fun `deux parts partagent une echelle et laissent un trou`() {
        val c = CourbesTrajet.de(listOf(part(t + 600_000, 100, "0D" to { 90.0 }), part(t, 100, "0D" to { 50.0 })))!!
        assertEquals(t, c.debut); assertEquals(t + 699_000, c.fin)
        val s = c.series.single()
        assertEquals(50.0, s.valeur(t + 99_400)!!, 0.0); assertEquals(50.0, s.valeur(t + 110_000)!!, 0.0)
        assertNull(s.valeur(t + 300_000)); assertEquals(90.0, s.valeur(t + 595_000)!!, 0.0)
        assertEquals(2, s.traits(c.debut, c.fin).size)
    }

    @Test fun `une mesure lente reste un seul trait, une pointe survit a la reduction`() {
        val lent = part(t, 100, "05" to { if (it % 10 == 0) 80.0 else null })
        assertEquals(1, CourbesTrajet.de(listOf(lent))!!.series.single().traits(t, t + 99_000).size)
        val long = CourbesTrajet.de(listOf(part(t, 20_000, "0D" to { if (it == 12_345) 130.0 else 60.0 })))!!
        val l = long.series.single().traits(long.debut, long.fin)
        assertTrue(l.single().size <= 802); assertEquals(1f, l.single().maxOf { it.second }, 1e-6f)
    }

    @Test fun `le turbo est compte au-dessus de l'air lu au ralenti a l'arret`() {
        val arret = part(t, 60, "0D" to { if (it < 20) 0.0 else 50.0 }, "0C" to { if (it < 20) 800.0 else 2_000.0 }, "0B" to { if (it < 20) 95.0 else 195.0 })
        assertEquals(95.0, CourbesTrajet.air(arret), 0.0)
        assertEquals(1.0, CourbesTrajet.de(listOf(arret))!!.series.first { it.cle == "turbo" }.valeur(t + 40_000)!!, 1e-9)
        assertEquals(101.0, CourbesTrajet.air(part(t, 60, "0D" to { 0.0 }, "0C" to { 800.0 }, "0B" to { 140.0 })), 0.0)
        assertEquals(101.0, CourbesTrajet.air(part(t, 60, "0B" to { 95.0 })), 0.0)
    }

    @Test fun `seuls les reperes du trajet sont marques`() {
        val c = CourbesTrajet.de(listOf(part(t, 100, "100" to { 14.1 })), listOf(CodeVu(t + 5_000, "P0299", "x", false), CodeVu(t - 90_000, "P0101", "x", false)), listOf(MomentVoiture("a", t + 1_000, "vibre")))!!
        assertEquals(listOf("« vibre »", "P0299"), c.reperes.map { it.titre })
        assertNull(CourbesTrajet.de(listOf(part(t, 10, "0C" to { 800.0 })))); assertNull(CourbesTrajet.de(emptyList()))
    }
}
