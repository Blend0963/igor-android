package work.igor.voiture.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.theme.LocalAnimationsReduites

/** Le passage d'un mode à l'autre (demande du propriétaire) : jamais brusque, jamais vide, et plus rien une fois fini. */
class FonduModesTest {
    private val garde = Garde()
    @get:Rule val paparazzi = Paparazzi(deviceConfig = ECRAN_1024, snapshotHandler = garde)

    /** Des modes tous blancs sur fond noir : la clarté du milieu dit ce qui reste visible. [quand] : l'instant de chaque changement. */
    private fun joue(vararg quand: Int, reduits: Boolean = false, ms: Int = 1200): List<Int> {
        garde.vide()
        paparazzi.joue(garde, ms, fps = 50) {
            CompositionLocalProvider(LocalAnimationsReduites provides reduits) {
                var mode by remember { mutableIntStateOf(0) }
                LaunchedEffect(Unit) {
                    val t0 = withFrameMillis { it }
                    for ((i, q) in quand.withIndex()) { while (withFrameMillis { it } - t0 < q) Unit; mode = i + 1 }
                }
                Box(Modifier.fillMaxSize().background(Color.Black)) { FonduModes(mode, { it }, Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().background(Color.White)) } }
            }
        }
        return garde.centres.toList()
    }

    @Test fun `les deux opacites ne laissent jamais l'ecran vide`() {
        for (ms in 0..PassageMode.TOTAL_MS) {
            val vu = 1 - (1 - PassageMode.opaciteSortie(ms)) * (1 - PassageMode.opaciteEntree(ms))
            assertTrue("$ms ms : $vu", vu >= 0.48f)
        }
        assertEquals(150, PassageMode.SORTIE_MS); assertEquals(250, PassageMode.ENTREE_MS); assertTrue(PassageMode.TOTAL_MS in 300..380); assertTrue(PassageMode.GLISSE.value <= 8f)
        assertEquals(0f, PassageMode.opaciteSortie(PassageMode.SORTIE_MS), 0f); assertEquals(1f, PassageMode.opaciteEntree(PassageMode.TOTAL_MS), 0f)
    }

    @Test fun `un passage se voit, ne vide rien, et s'arrete`() {
        val c = joue(200)
        assertTrue("aucun fondu : $c", c.any { it < 250 }); assertTrue("vide : $c", c.min() >= 110)
        // Plus vite qu'un clignement, aucune image ne saute de plus d'un tiers.
        for ((a, b) in c.zipWithNext()) assertTrue("$a puis $b", kotlin.math.abs(a - b) <= 85)
        assertEquals(255, c.last())
        assertTrue("le banc ne voit pas une animation", garde.demandes.last() > 10)
        // Une demi-seconde après la fin, plus rien n'est demandé : aucun redessin au repos.
        assertEquals(garde.demandes[garde.demandes.size - 12], garde.demandes.last())
    }

    @Test fun `un mode qui change encore pendant le passage repart de l'image affichee`() {
        val c = joue(200, 300, 380)
        assertTrue("vide : $c", c.min() >= 90)
        for ((a, b) in c.zipWithNext()) assertTrue("$a puis $b", kotlin.math.abs(a - b) <= 100)
        assertEquals(255, c.last()); assertEquals(garde.demandes[garde.demandes.size - 12], garde.demandes.last())
    }

    @Test fun `animations reduites, le changement est direct`() {
        assertTrue(joue(200, reduits = true).all { it == 255 })
    }
}
