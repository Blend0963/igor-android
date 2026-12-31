package work.igor.commun.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleveVoitureTest {
    private val T0 = 1_798_700_000_000L
    private fun releve(n: Int = 5) = ReleveVoiture(
        id = T0, debut = T0, n = n,
        colonnes = mapOf("0D" to List(n) { if (it == 3) null else it * 2.0 }, "100" to List(n) { 14.1 + it / 10.0 }),
        codes = listOf(CodeVu(T0 + 2_000, "P0299", "Suralimentation insuffisante", false, mapOf("0C" to 2310.0))),
    )

    @Test fun `un relevé écrit se relit à l'identique, trous compris`() {
        val r = releve()
        val lu = ReleveVoiture.lit(r.gz())!!
        assertEquals(r.id, lu.id); assertEquals(5, lu.n); assertEquals(r.codes, lu.codes); assertNull(lu.serie)
        assertEquals(listOf(0.0, 2.0, 4.0, null, 8.0), lu.colonnes["0D"])
        lu.colonnes.getValue("100").zip(r.colonnes.getValue("100")).forEach { (a, b) -> assertEquals(b!!, a!!, 0.001) }
    }

    @Test fun `le contrat du site au caractère près`() {
        val r = ReleveVoiture(T0, T0, 3, mapOf("0D" to listOf(0.0, null, 3.0), "100" to listOf(14.1, 14.1, 14.0)))
        assertEquals("""{"v":1,"id":$T0,"debut":$T0,"pas":1000,"n":3,"col":{"0D":{"k":1,"d":[0,null,3]},"100":{"k":10,"d":[141,0,-1]}},"codes":[]}""", r.json())
    }

    @Test fun `un relevé faux ou démesuré est refusé`() {
        assertNull(ReleveVoiture.lit("pas du base64 !"))
        assertNull(ReleveVoiture.litJson("{}"))
        assertNull(ReleveVoiture.litJson(releve().json().replace("\"n\":5", "\"n\":99999999")))
        assertNull(ReleveVoiture.litJson(releve().json().replace("\"n\":5", "\"n\":4")))
        assertNull(ReleveVoiture.litJson(releve().json().replace("P0299", "=CMD()")))
    }

    @Test fun `deux heures tiennent dans l'envoi`() {
        val n = 7200
        val r = ReleveVoiture(T0, T0, n, listOf("04", "05", "0B", "0C", "0D", "0F", "10", "100").associateWith { c -> List(n) { i -> (c.hashCode() % 50) + 40 + 30 * Math.sin(i / 9.0) + (i * 7919 % 13) } })
        assertTrue("${r.gz().length}", r.gz().length < 300 * 1024)
    }

    @Test fun `la minute autour d'un instant`() {
        val r = ReleveVoiture(T0, T0, 200, mapOf("0D" to List(200) { it.toDouble() }))
        val t = r.tranche(T0 + 100_000, 30_000)
        assertEquals(T0 + 70_000, t.debut); assertEquals(61, t.n); assertEquals(70.0, t.colonnes["0D"]!!.first()!!, 0.0); assertEquals(130.0, t.colonnes["0D"]!!.last()!!, 0.0)
        assertEquals(31, r.tranche(T0, 30_000).n)
    }
}
