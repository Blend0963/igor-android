package work.igor.theme

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.VectorConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.theme.Mouvement
import work.igor.theme.MotifRetour.Geste

/** Croquis 176 : quel motif pour quel geste, selon la version d'Android, et rien sans vibreur. */
class RetourTest {
    private fun motif(g: Geste, api: Int = 34, vibreur: Boolean = true) = MotifRetour.constante(g, api, vibreur)

    @Test fun `chaque geste a son motif`() {
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, motif(Geste.APPUI))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY_RELEASE, motif(Geste.RELACHER))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, motif(Geste.APPUI_LONG))
        assertEquals(HapticFeedbackConstants.TEXT_HANDLE_MOVE, motif(Geste.CRAN))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, motif(Geste.BUTEE))
        assertEquals(HapticFeedbackConstants.CONFIRM, motif(Geste.CONFIRME))
        assertEquals(HapticFeedbackConstants.REJECT, motif(Geste.REFUS))
    }

    @Test fun `sur un Android plus ancien, un motif qui existe, ou rien plutot qu'un motif faux`() {
        // L'autoradio est un Android 10 ou 11 (API 29 ou 30), le plus ancien visé est Android 8 (API 26).
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, motif(Geste.CRAN, api = 26))
        assertEquals(HapticFeedbackConstants.TEXT_HANDLE_MOVE, motif(Geste.CRAN, api = 27))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, motif(Geste.CONFIRME, api = 29))
        assertEquals(HapticFeedbackConstants.CONFIRM, motif(Geste.CONFIRME, api = 30))
        // Le relâcher n'existe qu'à partir d'Android 8.1 : avant, rien (un second coup aussi fort ferait un double clic).
        assertNull(motif(Geste.RELACHER, api = 26))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY_RELEASE, motif(Geste.RELACHER, api = 27))
        // Un refus ne se dit pas avec la vibration du « oui ».
        assertNull(motif(Geste.REFUS, api = 29))
        assertEquals(HapticFeedbackConstants.REJECT, motif(Geste.REFUS, api = 30))
    }

    @Test fun `sans vibreur, aucune vibration n'est demandee`() {
        for (g in Geste.entries) for (api in listOf(26, 29, 30, 34)) assertNull(motif(g, api, vibreur = false))
    }

    /** Un doigt joué à la main : ce qui est joué, et quand. */
    private class Doigt {
        var t = 0L; val joues = mutableListOf<Pair<Geste, Long>>(); private val attente = mutableListOf<Pair<Long, () -> Unit>>()
        val h = AppuiHaptique({ joues += it to t }, { ms, suite -> attente += (t + ms) to suite }, { t })
        fun attend(ms: Long) { val fin = t + ms; attente.filter { it.first <= fin }.also { attente -= it.toSet() }.forEach { t = it.first; it.second() }; t = fin }
    }

    @Test fun `un appui, un coup quand le doigt se pose et un plus leger quand la piece ressort`() {
        val d = Doigt()
        d.h.pose(); assertEquals(listOf(Geste.APPUI to 0L), d.joues)
        d.attend(300); assertEquals(1, d.joues.size)
        d.h.leve(); assertEquals(listOf(Geste.APPUI to 0L, Geste.RELACHER to 300L), d.joues)
        d.attend(1_000); assertEquals("jamais plus de deux coups", 2, d.joues.size)
    }

    @Test fun `un toucher bref laisse la piece arriver au fond avant le second coup`() {
        val d = Doigt()
        d.h.pose(); d.attend(30); d.h.leve()
        assertEquals(1, d.joues.size)
        d.attend(500)
        assertEquals(listOf(Geste.APPUI to 0L, Geste.RELACHER to Mouvement.APPUI_MS.toLong()), d.joues)
    }

    @Test fun `un doigt qui fait defiler ou qui sort, rien de plus`() {
        val d = Doigt()
        d.h.pose(); d.attend(60); d.h.annule(); d.attend(1_000)
        assertEquals(listOf(Geste.APPUI to 0L), d.joues)
    }

    @Test fun `la piece rebondit au telephone et au mur, jamais sur l'autoradio`() {
        assertEquals(true, Mouvement.rebondit(vibreur = true, plusPetitCoteDp = 384))
        assertEquals(true, Mouvement.rebondit(vibreur = false, plusPetitCoteDp = 800))
        assertEquals(false, Mouvement.rebondit(vibreur = false, plusPetitCoteDp = 600))
        assertEquals(false, Mouvement.rebondit(vibreur = false, plusPetitCoteDp = 720))
    }

    @Test fun `la pastille d'un selecteur glisse d'un choix a l'autre sans sortir de la piste`() {
        // Trois choix sur 300, sans écart : 100 de large, en 0, 100, 200 ; à mi-chemin entre le 1er et le 2e : 50.
        assertEquals(0f to 100f, Mouvement.pastille(0f, 3, 300f))
        assertEquals(50f to 100f, Mouvement.pastille(0.5f, 3, 300f))
        assertEquals(200f to 100f, Mouvement.pastille(2f, 3, 300f))
        // Avec 2 d'écart entre les choix.
        val (x, l) = Mouvement.pastille(1f, 3, 304f, 2f)
        assertEquals(100f, l, 0.001f); assertEquals(102f, x, 0.001f)
        // Jamais hors de la piste.
        assertEquals(200f, Mouvement.pastille(7f, 3, 300f).first, 0.001f)
        assertEquals(0f, Mouvement.pastille(-1f, 3, 300f).first, 0.001f)
    }

    @Test fun `supprimer les animations, la duree tombe a zero`() {
        val sans = mouvementOuRien<Float>(Mouvement.ETAT_MS, reduit = true).vectorize(Float.VectorConverter)
        val avec = mouvementOuRien<Float>(Mouvement.ETAT_MS, reduit = false).vectorize(Float.VectorConverter)
        val v = androidx.compose.animation.core.AnimationVector1D(0f)
        assertEquals(0L, sans.getDurationNanos(v, androidx.compose.animation.core.AnimationVector1D(1f), v))
        assertEquals(220_000_000L, avec.getDurationNanos(v, androidx.compose.animation.core.AnimationVector1D(1f), v))
    }
}
