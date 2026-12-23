package work.igor.theme

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.geometry.Offset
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
        assertEquals(HapticFeedbackConstants.LONG_PRESS, motif(Geste.APPUI_LONG))
        assertEquals(HapticFeedbackConstants.SEGMENT_TICK, motif(Geste.CRAN))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, motif(Geste.BUTEE))
        assertEquals(HapticFeedbackConstants.CONFIRM, motif(Geste.CONFIRME))
        assertEquals(HapticFeedbackConstants.REJECT, motif(Geste.REFUS))
    }

    @Test fun `allumer et eteindre ne se sentent pas pareil, sur aucune version`() {
        assertEquals(HapticFeedbackConstants.TOGGLE_ON, motif(Geste.ALLUME))
        assertEquals(HapticFeedbackConstants.TOGGLE_OFF, motif(Geste.ETEINT))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, motif(Geste.ALLUME, api = 33))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY_RELEASE, motif(Geste.ETEINT, api = 33))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, motif(Geste.ETEINT, api = 26))
        for (api in 26..36) org.junit.Assert.assertNotEquals(motif(Geste.ALLUME, api), motif(Geste.ETEINT, api))
    }

    @Test fun `une commande se sent deux fois, en montant pour allumer et en descendant pour eteindre`() {
        assertEquals(Geste.ETEINT to Geste.ALLUME, MotifRetour.commande(true))
        assertEquals(Geste.ALLUME to Geste.ETEINT, MotifRetour.commande(false))
    }

    @Test fun `les crans d'une barre montent avec elle, et la butee est toujours plus franche`() {
        val f = listOf(0f, 0.25f, 0.5f, 0.75f, 1f).map(MotifRetour::forceCran)
        assertEquals(f.sorted().distinct(), f)
        for (bout in listOf(0f, 1f)) org.junit.Assert.assertTrue(MotifRetour.forceButee(bout) > f.max())
        assertEquals(1f, MotifRetour.forceButee(1f)); assertEquals(0.75f, MotifRetour.forceButee(0f))
        val b = Barre(); b.c.pose(0.1f); b.va(0.13f, 0.93f, 1f)
        assertEquals(b.forces.sorted(), b.forces); assertEquals(1f, b.forces.last())
    }

    @Test fun `le thermostat a un cran par demi-degre`() {
        // De 7 à 35 degrés : un demi-degré fait 1/56 de la barre.
        val b = Barre(); b.c.pas = 0.5f / 28f; b.c.pose((19f - 7f) / 28f)
        b.va(*floatArrayOf(19.2f, 19.5f, 19.7f, 20f, 20.5f).map { (it - 7f) / 28f }.toFloatArray())
        assertEquals(listOf(Geste.CRAN, Geste.CRAN, Geste.CRAN), b.joues)
    }

    @Test fun `sur un Android plus ancien, un motif qui existe, ou rien plutot qu'un motif faux`() {
        // L'autoradio est un Android 10 ou 11 (API 29 ou 30), le plus ancien visé est Android 8 (API 26).
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, motif(Geste.CRAN, api = 26))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, motif(Geste.CRAN, api = 33))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, motif(Geste.CONFIRME, api = 29))
        assertEquals(HapticFeedbackConstants.CONFIRM, motif(Geste.CONFIRME, api = 30))
        // Un refus ne se dit pas avec la vibration du « oui ».
        assertNull(motif(Geste.REFUS, api = 29))
        assertEquals(HapticFeedbackConstants.REJECT, motif(Geste.REFUS, api = 30))
    }

    @Test fun `sans vibreur, aucune vibration n'est demandee`() {
        for (g in Geste.entries) for (api in listOf(26, 29, 30, 34)) assertNull(motif(g, api, vibreur = false))
    }

    @Test fun `un bouton ne vibre qu'une fois, quand le doigt se pose`() {
        val p = PressInteraction.Press(Offset.Zero)
        assertEquals(Geste.APPUI, coupDuDoigt(p))
        assertNull(coupDuDoigt(PressInteraction.Release(p)))
        assertNull(coupDuDoigt(PressInteraction.Cancel(p)))
    }

    /** Une barre jouée à la main : 100 ms entre deux mouvements, sauf dit autrement. */
    private class Barre(var ms: Long = 100) {
        var t = 0L; val joues = mutableListOf<Geste>(); val forces = mutableListOf<Float>()
        val c = CransBarre({ g, f -> joues += g; forces += f }, { t })
        fun va(vararg parts: Float) = parts.forEach { t += ms; c.glisse(it) }
    }

    @Test fun `une barre fait un cran tous les deux pour cent, dans les deux sens`() {
        val b = Barre(); b.c.pose(0.50f)
        b.va(0.505f, 0.515f); assertEquals(emptyList<Geste>(), b.joues)
        b.va(0.53f, 0.55f, 0.53f); assertEquals(listOf(Geste.CRAN, Geste.CRAN, Geste.CRAN), b.joues)
    }

    @Test fun `au bout de la barre, un coup plus net, une seule fois`() {
        val b = Barre(); b.c.pose(0.96f)
        b.va(1f, 1.2f, 1.4f); assertEquals(listOf(Geste.BUTEE), b.joues)
        b.va(0.97f, 1f); assertEquals(listOf(Geste.BUTEE, Geste.CRAN, Geste.BUTEE), b.joues)
    }

    @Test fun `la barre qui bouge sans le doigt ne vibre pas`() {
        val b = Barre(); b.c.pose(0.2f); b.c.pose(0.9f); assertEquals(emptyList<Geste>(), b.joues)
        b.va(0.91f); assertEquals(emptyList<Geste>(), b.joues)
    }

    @Test fun `un glisse tres rapide ne bourdonne pas`() {
        val b = Barre(ms = 8); b.c.pose(0f)
        b.va(*FloatArray(18) { 0.05f * (it + 1) }) // 144 ms
        assertEquals(5, b.joues.size)
    }

    @Test fun `la roue des couleurs a ses crans, sauf la teinte pres du blanc`() {
        val b = Barre()
        fun roue(h0: Int, s0: Int, h: Int, s: Int) { b.t += 100; b.c.roue(h0, s0, h, s) }
        roue(10, 80, 14, 80); assertEquals(0, b.joues.size)
        roue(14, 80, 16, 80); assertEquals(1, b.joues.size)
        roue(359, 80, 1, 80); assertEquals(2, b.joues.size)
        roue(16, 80, 16, 91); assertEquals(3, b.joues.size)
        roue(20, 5, 200, 6); assertEquals(3, b.joues.size)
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
