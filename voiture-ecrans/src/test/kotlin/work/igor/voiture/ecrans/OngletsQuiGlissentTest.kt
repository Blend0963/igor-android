package work.igor.voiture.ecrans

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.theme.LocalAnimationsReduites
import work.igor.theme.MatiereGlissante
import work.igor.theme.PlacesChoix
import work.igor.theme.placeDeChoix

/** La matière du choix d'une rangée d'onglets : elle glisse de l'ancien onglet au nouveau, à la largeur de chacun. */
class OngletsQuiGlissentTest {
    private val garde = Garde()
    @get:Rule val paparazzi = Paparazzi(deviceConfig = ECRAN_1024, snapshotHandler = garde)

    /** Les places (en dp) prises par la matière, image par image, quand le choix va du premier au dernier de trois onglets. */
    private fun trajet(reduites: Boolean): List<Pair<Float, Float>> {
        val vues = mutableListOf<Pair<Float, Float>>()
        paparazzi.joue(garde, ms = 700) {
            CompositionLocalProvider(LocalAnimationsReduites provides reduites) {
                var choisi by remember { mutableIntStateOf(0) }
                LaunchedEffect(Unit) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < 200) Unit; choisi = 2 }
                val places = remember { PlacesChoix() }
                val densite = LocalDensity.current.density
                Box {
                    MatiereGlissante(places, choisi, 3, Modifier.onPlaced { c -> vues += c.positionInRoot().x / densite to c.size.width / densite })
                    Row { listOf(60, 100, 40).forEachIndexed { i, l -> Box(Modifier.placeDeChoix(places, i).width(l.dp).height(48.dp)) } }
                }
            }
        }
        return vues
    }

    @Test fun `le choix glisse et finit sous son onglet`() {
        val t = trajet(false)
        assertEquals(0f, t.first().first, 1f); assertEquals(60f, t.first().second, 1f)
        assertTrue("$t", t.any { it.first > 5f && it.first < 155f })
        assertEquals("$t", 160f, t.last().first, 1f); assertEquals(40f, t.last().second, 1f)
    }

    @Test fun `animations reduites, il y va d'un coup`() {
        val t = trajet(true)
        assertTrue("$t", t.none { it.first > 5f && it.first < 155f })
        assertEquals("$t", 160f, t.last().first, 1f)
    }
}
