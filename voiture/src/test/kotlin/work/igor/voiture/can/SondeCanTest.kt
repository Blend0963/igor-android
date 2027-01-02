package work.igor.voiture.can

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SondeCanTest {
    private fun dex(l: List<String>): ByteArray {
        val corps = l.map { byteArrayOf(it.length.toByte()) + it.toByteArray() + 0 }
        val b = ByteBuffer.allocate(0x70 + l.size * 4 + corps.sumOf { it.size }).order(ByteOrder.LITTLE_ENDIAN)
        b.put("dex\n035\u0000".toByteArray()); b.putInt(0x38, l.size); b.putInt(0x3C, 0x70)
        var p = 0x70 + l.size * 4
        corps.forEachIndexed { i, c -> b.putInt(0x70 + i * 4, p); c.forEachIndexed { j, o -> b.put(p + j, o) }; p += c.size }
        return b.array()
    }

    @Test fun `les textes du fichier du fabricant`() {
        val l = TextesDex.lit(dex(listOf("com.hcn.autocan.CAN_INFO", "android.intent.action.VIEW", "Bonjour", "/dev/ttyS1", "persist.can.type", "com.hcn.autocan.CanActivity")))
        assertEquals(6, l.size)
        assertEquals(listOf("com.hcn.autocan.CAN_INFO"), TextesDex.messages(l))
        assertEquals(listOf("/dev/ttyS1", "persist.can.type"), TextesDex.chemins(l))
        assertEquals(emptyList<String>(), TextesDex.lit(ByteArray(200))); assertEquals(emptyList<String>(), TextesDex.lit(dex(listOf("a")).copyOf(0x71)))
    }
    @Test fun `une trame se reconnait dans le journal`() {
        assertEquals("5AA5020A0102", TramesCan.octets("D/CanService( 123): rev: 5AA5020A0102")!!.let(TramesCan::hexa))
        assertEquals("2E3306010203", TramesCan.octets("D/Can: 0x2E 0x33 0x06 0x01 0x02 0x03")!!.let(TramesCan::hexa))
        assertNull(TramesCan.octets("I/Can: 12:30:45 ouvert")); assertNull(TramesCan.octets("I/Can: started in 1200 ms"))
    }
    @Test fun `les valeurs de la fenetre se retrouvent`() {
        val t = TramesCan()
        // 3811,0 km en dixièmes : 38110 = 0x94DE ; 8,3 : 0x53.
        t.ligne("rev: 5AA5083353000094DE00"); t.ligne("rev: 5AA5083353000194DE00")
        val v = ValeursBord(0, trajet2 = TrajetBord(8.3, 52.0, 3811.0))
        val r = t.valeurs(v)
        assertTrue(r.toString(), r.any { it.quoi == "Distance du trajet 2" && it.octet == 7 && it.deux && it.grosBout })
        assertTrue(r.any { it.quoi == "Moyenne du trajet 2" && it.octet == 4 && !it.deux })
        assertEquals(listOf(SorteTrame("5AA50833", 2, "5AA5083353000194DE00", listOf(6))), t.sortes())
    }
    @Test fun `un octet qui suit la vitesse`() {
        val t = TramesCan()
        for (i in 0..60) t.ligne("rev: 5AA50416%02X%02X00".format(i * 2, (i * 37) % 251), vitesse = i * 2.0, regime = 900.0)
        val r = t.suivent()
        assertEquals(listOf("Vitesse"), r.map { it.quoi }); assertEquals(4, r.single().octet)
    }
    @Test fun `le direct se prouve en roulant`() {
        val d = DirectBord()
        for (i in 0..9) d.recoit(ValeursBord(i * 1000L, 5.0 + i / 10.0), if (i < 5) 0.0 else 50.0)
        assertEquals(9, d.changements); assertEquals(5, d.enRoulant); assertEquals(1.0, d.rythmeS!!, 0.0)
    }
    @Test fun `le rapport ne porte ni adresse ni numero`() {
        val t = RapportCan.propre("AA:BB:CC:DD:EE:FF 192.0.2.7 VF3ABC12345678901 123456789012345 5AA5083353")
        assertEquals("[adresse] [adresse] [châssis] [numéro] 5AA5083353", t)
    }
}
