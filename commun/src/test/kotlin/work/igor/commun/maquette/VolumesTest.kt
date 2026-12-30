package work.igor.commun.maquette

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class VolumesTest {
    @Test fun `la maison reste exactement la meme sans forme libre`() {
        val a = Geometrie(PlanInvente.plan); val b = Geometrie(PlanInvente.plan, FloatArray(0))
        assertArrayEquals(a.sommets, b.sommets, 0f); assertEquals((1 + 6 + 1 + 5 + 1 + 1) * 30 + 6 + 9 * 6, a.nombre)
    }
    @Test fun `les formes libres viennent apres, ramenees autour du milieu`() {
        val p = PlanMaison(Rectangle(0f, 0f, 400f, 200f), 118f, emptyList()); val v = Volumes().apply { boite(200f, 100f, 210f, 110f, 0f, 5f, 1f, Geometrie.VIF) }.sommets
        val sans = Geometrie(p); val g = Geometrie(p, v)
        assertEquals(sans.nombre + 30, g.nombre); val o = sans.sommets.size
        assertEquals(0f, g.sommets[o], 0f); assertEquals(0f, g.sommets[o + 1], 0f); assertEquals(5f, g.sommets[o + 2], 0f)
    }
    @Test fun `un volume a ses flancs, ses aretes cassees et ses deux plats, normales vers l'exterieur`() {
        val c = Volumes.rect(0f, 0f, 100f, 60f, 14f); assertEquals(28, c.size)
        for (sens in listOf(c, c.reversed())) for (axe in Volumes.Axe.entries) {
            val s = Volumes().apply { volume(sens, axe, 10f, 50f, 4f, .5f) }.sommets
            assertEquals(28 * 24 * Geometrie.PAS, s.size)
            for (i in s.indices step Geometrie.PAS) {
                val n = sqrt(s[i + 3] * s[i + 3] + s[i + 4] * s[i + 4] + s[i + 5] * s[i + 5]); assertEquals(1f, n, .01f)
                val y = if (axe == Volumes.Axe.Z) s[i + 1] - 30 else s[i + 1] - 30; val z = if (axe == Volumes.Axe.Z) s[i + 2] - 30 else s[i + 2] - 30
                assertTrue((s[i] - 50) * s[i + 3] + y * s[i + 4] + z * s[i + 5] > 0)
            }
        }
    }
}
