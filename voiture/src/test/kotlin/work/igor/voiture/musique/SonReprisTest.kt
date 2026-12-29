package work.igor.voiture.musique

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException

class SonReprisTest {
    private val morceau = ByteArray(1000) { (it % 251).toByte() }
    private val ouvertures = ArrayList<Long>()
    private val attentes = ArrayList<Long>()

    /** Le morceau depuis cet octet, qui casse après [casse] octets. */
    private fun son(octet: Long, casse: Int = Int.MAX_VALUE) = OuvertureSon.Son(object : InputStream() {
        val f = ByteArrayInputStream(morceau, octet.toInt(), morceau.size)
        var lus = 0
        override fun read(): Int = error("inutile")
        override fun read(b: ByteArray, o: Int, l: Int): Int {
            if (lus >= casse) throw IOException("cassé")
            return f.read(b, o, minOf(l, casse - lus)).also { if (it > 0) lus += it }
        }
    }) {}

    private fun toutLu(s: SonRepris): ByteArray {
        val r = java.io.ByteArrayOutputStream(); val t = ByteArray(64)
        while (true) { val n = s.lis(t, 0, t.size); if (n < 0) return r.toByteArray(); r.write(t, 0, n) }
    }
    private fun repris(o: (Long) -> OuvertureSon) = SonRepris({ ouvertures += it; o(it) }, attend = { attentes += it })

    @Test fun uneReponseCasseeReprendAuBonOctet() {
        assertArrayEquals(morceau, toutLu(repris { son(it, casse = 300) }))
        assertEquals(listOf(0L, 300L, 600L, 900L), ouvertures)
        assertEquals("chaque reprise réussie remet l'attente au plus court", listOf(500L, 500L, 500L), attentes)
    }
    @Test fun leReseauAbsentFaitAttendreDePlusEnPlus() {
        var n = 0
        assertArrayEquals(morceau, toutLu(repris { if (n++ < 6) throw SocketTimeoutException() else son(it) }))
        assertEquals(listOf(500L, 1000L, 2000L, 4000L, 5000L, 5000L), attentes)
    }
    @Test fun unMorceauRemplaceNEstPasRedemande() {
        assertThrows(IOException::class.java) { toutLu(repris { OuvertureSon.refus(404) }) }
        assertEquals(1, ouvertures.size)
    }
    @Test fun tropDeDemandesOuUnSiteQuiRedemarreSontRedemandes() {
        assertEquals(OuvertureSon.PlusTard, OuvertureSon.refus(429)); assertEquals(OuvertureSon.PlusTard, OuvertureSon.refus(502))
        assertEquals(OuvertureSon.Perdu(416), OuvertureSon.refus(416)); assertEquals(OuvertureSon.Perdu(403), OuvertureSon.refus(403))
    }
    @Test fun sansFinInjoignableIlRenonce() {
        assertThrows(IOException::class.java) { toutLu(repris { OuvertureSon.PlusTard }) }
        assertEquals(SonRepris.ESSAIS_MAX, attentes.size)
    }
    @Test fun interrompuIlSArrete() {
        val s = SonRepris({ OuvertureSon.PlusTard }, attend = { throw InterruptedException() })
        assertThrows(java.io.InterruptedIOException::class.java) { s.lis(ByteArray(8), 0, 8) }
        assertEquals("l'interruption reste posée", true, Thread.interrupted())
    }
}
