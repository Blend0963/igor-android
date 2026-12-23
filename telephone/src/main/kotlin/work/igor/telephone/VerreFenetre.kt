package work.igor.telephone

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.Window
import work.igor.commun.theme.PalierVerre
import work.igor.theme.CapaciteFlou

/**
 * Le verre fumé du volet de l'assistant (croquis 183) : ce qui est derrière SA fenêtre est flouté par Android, et par lui
 * seul. La fenêtre ne contient que le volet, donc le flou s'arrête à ses bords et à son arrondi ([Fond]). Toute erreur (un
 * appareil qui ment sur sa version) : pas de flou, et le volet reste presque plein.
 *
 * Non essayé sur un vrai appareil : les captures ne savent pas flouter entre deux fenêtres.
 */
internal class VerreFenetre(private val fenetre: Window, private val rayonPx: Float) {
    private var pose = 0
    private var arret: () -> Unit = {}

    /** Ce que l'appareil sait faire à l'instant ; [dis] est prévenu quand cela change (l'économie d'énergie coupe le flou). */
    fun ouvre(dis: (PalierVerre) -> Unit): PalierVerre {
        val p = CapaciteFlou.fenetres(fenetre.context)
        runCatching { fenetre.setBackgroundDrawable(Fond(rayonPx)) }
        arret = CapaciteFlou.suis(fenetre.context, dis)
        return p
    }

    fun floute(px: Int) {
        if (px == pose || android.os.Build.VERSION.SDK_INT < work.igor.commun.theme.ReglePalier.API_FLOU) return
        pose = px
        try { fenetre.setBackgroundBlurRadius(px) } catch (_: Throwable) { }
    }

    fun ferme() = arret()

    /** Un fond invisible, dont Android ne lit que l'arrondi : celui de la région floutée. */
    private class Fond(private val r: Float) : Drawable() {
        override fun draw(canvas: Canvas) {}
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Android le demande encore") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        override fun getOutline(outline: Outline) {
            outline.setRoundRect(0, 0, bounds.width().coerceAtLeast(1), bounds.height().coerceAtLeast(1), r)
            // Pas d'ombre de fenêtre.
            outline.alpha = 0f
        }
    }
}
