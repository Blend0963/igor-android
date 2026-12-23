package work.igor.compagnon

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Les couleurs d'Igor (les valeurs de ThemeIgor, dans `commun`). */
internal object Teinte {
    const val TEXTE = 0xFFECE7DE.toInt()
    const val PALE = 0xFF9A948A.toInt()
    const val ROUGE = 0xFFE5323B.toInt()
    const val AMBRE = 0xFFE2A94A.toInt()
    const val VERT = 0xFF7FC79A.toInt()
    const val FOND = 0xFF202020.toInt()
    const val BOSSE_HAUT = 0xFF343434.toInt()
    const val BOSSE_BAS = 0xFF292929.toInt()
    const val CREUX = 0xFF171717.toInt()
    const val PLAQUE = 0xFF303030.toInt()
    const val FILET = 0x12FFFFFF
    const val OMBRE = 0x85000000.toInt()
    const val LUMIERE = 0x09FFFFFF
    const val AMBRE_HAUT = 0xFFF0BE66.toInt()
    const val AMBRE_BAS = 0xFFC98F2E.toInt()
    const val ENCRE = 0xFF1B1611.toInt()
    fun avec(c: Int, alpha: Int) = (c and 0x00FFFFFF) or (alpha shl 24)
}

internal abstract class Dessin : Drawable() {
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filtre: ColorFilter?) = Unit
    @Deprecated("Demandé par Drawable") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Un dégradé linéaire à l'angle CSS [degres], de bord à bord. */
internal fun biais(l: Float, h: Float, haut: Int, bas: Int, degres: Double = 145.0): Shader {
    val vx = sin(Math.toRadians(degres)).toFloat(); val vy = -cos(Math.toRadians(degres)).toFloat()
    val demi = (abs(vx) * l + abs(vy) * h) / 2
    return LinearGradient(l / 2 - vx * demi, h / 2 - vy * demi, l / 2 + vx * demi, h / 2 + vy * demi, haut, bas, Shader.TileMode.CLAMP)
}

/** Le rayon de setShadowLayer qui donne le flou d'une ombre CSS (écart-type = flou / 2). */
internal fun rayonOmbre(flou: Float) = ((flou / 2 - 0.5f) / 0.57735f).coerceAtLeast(0.1f)

/**
 * Le relief : la plaque sort du fond, une ombre sombre en bas à droite, une claire en haut à gauche. Avec [lueur], une
 * lueur de cette couleur autour (le bouton principal). Les ombres débordent de la vue : ses parents ne rognent pas.
 * Avant Android 9 (API 28), le dessin accéléré ignore ces ombres : la plaque reste, sans elles.
 */
internal class Relief(private val d: Float, private val rayon: Float, private val haut: Int = Teinte.BOSSE_HAUT, private val bas: Int = Teinte.BOSSE_BAS, private val lueur: Int? = null) : Dessin() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val b = bounds; val l = b.width().toFloat(); val h = b.height().toFloat(); val r = minOf(rayon, h / 2)
        fun ombre(dx: Float, dy: Float, flou: Float, couleur: Int) {
            p.shader = null; p.color = bas
            p.setShadowLayer(rayonOmbre(flou * d), dx * d, dy * d, couleur)
            c.drawRoundRect(0f, 0f, l, h, r, r, p)
            p.clearShadowLayer()
        }
        if (lueur == null) ombre(-5f, -5f, 12f, Teinte.LUMIERE) else ombre(0f, 0f, 18f, Teinte.avec(lueur, 0x80))
        ombre(6f, 6f, 14f, Teinte.OMBRE)
        p.color = Teinte.TEXTE; p.shader = biais(l, h, haut, bas)
        c.drawRoundRect(0f, 0f, l, h, r, r, p)
        p.shader = null
    }
}

/** Le contour seul (le bouton discret). */
internal class Contour(private val d: Float) : Dessin() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = 0x1CFFFFFF }
    override fun draw(c: Canvas) {
        val m = d / 2; val h = bounds.height().toFloat()
        c.drawRoundRect(m, m, bounds.width() - m, h - m, h / 2, h / 2, p)
    }
}

/** La pastille de verre teinté de l'en-tête : la plaque, sa couleur venue du haut gauche, son filet et sa lueur. */
internal class Pastille(private val d: Float, private val couleur: Int) : Dessin() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val l = bounds.width().toFloat(); val r = l / 2
        p.style = Paint.Style.FILL; p.color = Teinte.PLAQUE
        p.setShadowLayer(rayonOmbre(20 * d), 0f, 0f, Teinte.avec(couleur, 0x78))
        c.drawCircle(r, r, r - d, p); p.clearShadowLayer()
        p.color = Teinte.TEXTE
        p.shader = RadialGradient(l * .2f, l * .1f, l * 1.2f, intArrayOf(Teinte.avec(couleur, 0x55), Teinte.avec(couleur, 0x14)), floatArrayOf(0f, .7f), Shader.TileMode.CLAMP)
        c.drawCircle(r, r, r, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = d; p.color = Teinte.avec(couleur, 0x6B)
        c.drawCircle(r, r, r - d / 2, p)
    }
}

/** Une lueur ronde (derrière le cœur du pouls). */
internal class Halo(private val couleur: Int) : Dessin() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val r = bounds.width() / 2f
        p.shader = RadialGradient(r, r, r, intArrayOf(Teinte.avec(couleur, 0x4D), Teinte.avec(couleur, 0)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(r, r, r, p)
    }
}

/** La gorge d'une jauge, et sa part remplie. */
internal class Jauge(private val part: Float, private val couleur: Int) : Dessin() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val l = bounds.width().toFloat(); val h = bounds.height().toFloat(); val r = h / 2
        p.color = Teinte.CREUX; c.drawRoundRect(0f, 0f, l, h, r, r, p)
        if (part > 0f) { p.color = couleur; c.drawRoundRect(0f, 0f, (l * part).coerceIn(h, l), h, r, r, p) }
    }
}

/** Le fond de l'écran : le gris, une lueur chaude en haut à gauche, une froide en bas à droite. */
internal class Fond(private val d: Float) : Dessin() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val l = bounds.width().toFloat(); val h = bounds.height().toFloat()
        c.drawColor(Teinte.FOND)
        fun lueur(cx: Float, cy: Float, rx: Float, ry: Float, couleur: Int) {
            p.shader = RadialGradient(0f, 0f, rx, couleur, couleur and 0x00FFFFFF, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(1f, ry / rx); postTranslate(cx, cy) })
            }
            c.drawRect(0f, 0f, l, h, p)
        }
        lueur(l * .12f, 0f, 420 * d, 300 * d, 0x2EB9762A)
        lueur(l, h, 420 * d, 340 * d, 0x2E1D7F8F)
    }
}
