package work.igor.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Un volet n'a jamais de place vide sous son contenu. */
class VoletAjusteTest {
    private var relances = 0
    private fun CalculVolet.a(contenu: Int, borne: Int = 400, part: Float = 1f, anime: Boolean = true) = hauteur(contenu, borne, part, anime) { relances++ }

    @Test fun `au repos il a la hauteur de son contenu, au plus celle prevue`() {
        for (n in 0..600 step 25) assertEquals(minOf(n, 400), CalculVolet().a(minOf(n, 400)))
        assertEquals(0, relances)
    }

    @Test fun `un contenu qui raccourcit ou s'allonge est suivi en douceur, sans saut`() {
        for ((de, vers) in listOf(300 to 100, 100 to 300, 400 to 120, 120 to 400)) {
            val c = CalculVolet(); c.a(de); relances = 0
            var avant = c.a(vers); assertEquals(de, avant); assertEquals(1, relances)
            for (i in 1..50) { val h = c.a(vers, part = i / 50f); assertTrue("$avant $h", kotlin.math.abs(h - avant) <= 8); avant = h }
            assertEquals(vers, avant); assertEquals(1, relances)
        }
    }

    @Test fun `le doigt qui change la place prevue est suivi sans retard`() {
        val c = CalculVolet(); c.a(400)
        for (b in 390 downTo 200 step 10) assertEquals(b, c.a(b, borne = b))
        for (b in 200..700 step 10) assertEquals(b, c.a(b, borne = b))
        assertEquals(0, relances)
    }

    @Test fun `la place prevue l'emporte pendant un mouvement`() {
        val c = CalculVolet(); c.a(400); c.a(100)
        assertEquals(150, c.a(100, borne = 150, part = .1f))
    }

    @Test fun `sans animation il y va d'un coup`() {
        val c = CalculVolet(); c.a(400)
        assertEquals(90, c.a(90, anime = false)); assertEquals(0, relances)
    }
}
