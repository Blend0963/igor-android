package work.igor.voiture.can

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.voiture.Memoire

class JaugeBordTest {
    private class Mem : Memoire {
        val m = HashMap<String, String>()
        override fun lit(cle: String) = m[cle]
        override fun ecrit(cle: String, valeur: String?) { if (valeur == null) m.remove(cle) else m[cle] = valeur }
    }
    private fun v(a: Long, auto: Double?, moy: Double? = 6.0) = ValeursBord(a, autonomieKm = auto, trajet2 = TrajetBord(moy, 50.0, 100.0))

    @Test fun `l'autonomie baisse des kilometres roules entre deux lectures`() {
        val j = JaugeBord(); j.recoit(v(0, 480.0), 1_000.0)
        assertEquals(480.0, j.autonomie(1_000.0)!!, 0.01)
        assertEquals(450.0, j.autonomie(1_030.0)!!, 0.01)
        assertEquals(0.0, j.autonomie(2_000.0)!!, 0.01)
        assertNull(JaugeBord().autonomie(0.0))
    }

    @Test fun `un plein se voit une seule fois, avec ses litres`() {
        val j = JaugeBord(); j.recoit(v(0, 200.0), 1_000.0)
        // 100 km plus loin, il restait 100 ; la voiture en affiche 700.
        assertNull(j.recoit(v(10_000_000, 700.0), 1_100.0))
        val p = j.recoit(v(10_002_500, 700.0), 1_100.0)!!
        assertEquals(600.0, p.km, 0.01); assertEquals(36.0, p.litres, 0.01)
        assertNull(j.recoit(v(10_005_000, 700.0), 1_100.0))
        assertNotNull(j.plein)
    }

    @Test fun `la jauge qui monte lentement est comptee en entier`() {
        val j = JaugeBord(); j.recoit(v(0, 100.0), 0.0)
        for (i in 1..6) assertNull(j.recoit(v(i * 1_000L, 100.0 + i * 100), 0.0))
        assertNull(j.recoit(v(7_000, 700.0), 0.0))
        assertEquals(600.0, j.recoit(v(8_500, 700.0), 0.0)!!.km, 0.01)
    }

    @Test fun `une conduite plus douce n'est pas un plein`() {
        val j = JaugeBord(); j.recoit(v(0, 400.0), 0.0)
        for (i in 1..20) assertNull(j.recoit(v(i * 3_000L, 400.0 + i * 3), 0.0))
        assertNull(j.plein)
    }

    @Test fun `les litres valides corrigent les suivants, et tout survit a une coupure`() {
        val m = Mem(); val j = JaugeBord(m); j.recoit(v(0, 100.0), 0.0); j.recoit(v(1_000, 700.0), 0.0)
        j.recoit(v(4_000, 700.0), 0.0)
        val k = JaugeBord(m)
        assertEquals(36.0, k.plein!!.litres, 0.01)
        k.repond(42.0)
        assertNull(k.plein); assertEquals(7.0, k.conso!!, 0.001)
        assertEquals(700.0, JaugeBord(m).autonomie(0.0)!!, 0.01)
        assertEquals(7.0, JaugeBord(m).conso!!, 0.001)
    }

    @Test fun `des tirets ne changent rien`() {
        val j = JaugeBord(); j.recoit(v(0, 60.0), 0.0)
        assertNull(j.recoit(v(1_000, null), 20.0))
        assertEquals(40.0, j.autonomie(20.0)!!, 0.01)
    }
}
