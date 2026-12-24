package work.igor.telephone.page205

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import work.igor.telephone.Pliant
import work.igor.theme.SocleIgor
import java.awt.image.BufferedImage

/** Aller d'un coup à une page éloignée (le widget de l'agenda, la barre, « Tout ») : on y arrive, jamais à sa voisine. */
class SautOngletTest {
    private class Rien : SnapshotHandler {
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler { override fun handle(image: BufferedImage) {}; override fun close() {} }
        override fun close() {}
    }
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.EXTERIEUR, snapshotHandler = Rien())

    private fun va(de: String, a: String): Pair<String, List<String>> {
        var courante by mutableStateOf(de); val demandes = ArrayList<String>()
        val pages = listOf("accueil", "maison", "son", "sante", "agenda", "notes", "bourse").map { PageSocle(it, it, Traits205.grille) {} }
        val vue = ComposeView(paparazzi.context).apply {
            setContent {
                SocleIgor { Socle(pages, courante, { demandes += it; courante = it }, BarreSocle("accueil", "maison", "son") {}) }
                LaunchedEffect(Unit) { delay(200); courante = a }
            }
        }
        paparazzi.gif(vue, "saut", start = 0, end = 2_500, fps = 20)
        return courante to demandes
    }

    @Test fun `de l'accueil a l'agenda, sans s'arreter a la sante`() = assertEquals("agenda" to emptyList<String>(), va("accueil", "agenda"))
    @Test fun `et le retour`() = assertEquals("accueil" to emptyList<String>(), va("bourse", "accueil"))
}
