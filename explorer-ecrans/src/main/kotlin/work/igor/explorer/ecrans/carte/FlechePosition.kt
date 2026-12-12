package work.igor.explorer.ecrans.carte

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/**
 * La flèche de la position en voiture (croquis 110, en bleu : croquis 116), pointe vers le haut (le moteur la tourne
 * selon le cap). Dessinée dans la grille du croquis (viewBox -40 -40 80 80) posée sur un carré de [COTE_DP] dp :
 * - un halo blanc flou (trait de 7, écart 1,6, opacité 0,9) autour du corps ;
 * - le corps, en dégradé vertical bleu clair → bleu, liseré presque blanc (3,2) ;
 * - le creux, plus sombre, sous la base échancrée.
 * Rien de Mapbox : la carte en fait l'image de son repère (CarteMapbox), les captures la montrent.
 */
object FlechePosition {
    /** Le côté de l'image, en dp (celui de l'ancienne flèche). */
    const val COTE_DP = 52

    private const val GRILLE = 80f

    /** Le corps : la pointe en haut, la base creusée en arc. */
    private fun corps() = Path().apply { moveTo(0f, -20f); lineTo(30f, 17f); quadTo(0f, 1f, -30f, 17f); close() }

    /** Le creux sous la base. */
    private fun creux() = Path().apply { moveTo(-27f, 15.2f); quadTo(0f, 0f, 27f, 15.2f); lineTo(19f, 8f); quadTo(0f, -5f, -19f, 8f); close() }

    /** Un rayon de flou d'Android pour un écart (sigma) donné : Android prend sigma = 0,57735 × rayon + 0,5. */
    private fun rayon(sigma: Float) = ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.1f)

    /** L'image de la flèche, à la densité [densite] de l'écran. */
    fun image(densite: Float): Bitmap {
        val cote = (COTE_DP * densite).toInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
        dessine(Canvas(b), cote.toFloat())
        return b
    }

    /** Dessine la flèche dans le carré (0, 0, [cote], [cote]) de [c]. */
    fun dessine(c: Canvas, cote: Float) {
        c.save()
        c.translate(cote / 2, cote / 2)
        c.scale(cote / GRILLE, cote / GRILLE)
        val corps = corps()
        // Le halo : sans remplissage, trait blanc de 7, jointures rondes, flou d'écart 1,6, opacité 0,9.
        c.drawPath(corps, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 7f; strokeJoin = Paint.Join.ROUND
            color = android.graphics.Color.WHITE; alpha = (0.9f * 255).toInt()
            maskFilter = BlurMaskFilter(rayon(1.6f), BlurMaskFilter.Blur.NORMAL)
        })
        // Le corps : le dégradé vertical sur sa hauteur (de -20 à 17), puis son liseré.
        c.drawPath(corps, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(0f, -20f, 0f, 17f, DEGRADE, ARRETS, Shader.TileMode.CLAMP)
        })
        c.drawPath(corps, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 3.2f; strokeJoin = Paint.Join.ROUND; color = LISERE
        })
        // Le creux.
        c.drawPath(creux(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL; color = CREUX; alpha = (0.75f * 255).toInt()
        })
        c.restore()
    }

    private val DEGRADE = intArrayOf(0xFFB4F7FD.toInt(), 0xFF8ADDF6.toInt(), 0xFF6FC2EC.toInt())
    private val ARRETS = floatArrayOf(0f, 0.55f, 1f)
    private const val LISERE = 0xFFF4FEFF.toInt()
    private const val CREUX = 0xFF4A8FC6.toInt()
}

/**
 * Le point de la position hors guidage (12 décembre 2026) : un point simple, du bleu de [FlechePosition] (à la place
 * du point rouge du croquis 59) : un halo bleu doux autour, un liseré presque blanc, le cœur en dégradé bleu clair →
 * bleu. Le rouge d'Igor reste à l'œil et au reste. Sans flou (un dégradé radial fait le halo) : la même image sur
 * l'appareil (CarteMapbox) et dans les captures (FondFactice).
 */
object PointPosition {
    /** Le côté de l'image, en dp (celui de l'ancien point). */
    const val COTE_DP = 42

    /** L'image du point, à la densité [densite] de l'écran. */
    fun image(densite: Float): Bitmap {
        val cote = (COTE_DP * densite).toInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
        dessine(Canvas(b), cote / 2f, cote / 2f, densite)
        return b
    }

    /** Dessine le point centré en ([x], [y]) de [c], à [densite] pixels par dp. */
    fun dessine(c: Canvas, x: Float, y: Float, densite: Float) {
        val d = densite
        // Le halo : du bleu de la flèche, doux, qui s'efface vers le bord (21 dp).
        c.drawCircle(x, y, 21f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(x, y, 21f * d, intArrayOf(HALO_CENTRE, HALO_CENTRE, HALO_BORD), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        })
        // Le liseré, puis le cœur en dégradé vertical.
        c.drawCircle(x, y, 11.5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LISERE })
        c.drawCircle(x, y, 8.5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(x, y - 8.5f * d, x, y + 8.5f * d, DEGRADE, ARRETS, Shader.TileMode.CLAMP)
        })
    }

    private val DEGRADE = intArrayOf(0xFFB4F7FD.toInt(), 0xFF8ADDF6.toInt(), 0xFF6FC2EC.toInt())
    private val ARRETS = floatArrayOf(0f, 0.55f, 1f)
    private const val LISERE = 0xFFF4FEFF.toInt()
    private const val HALO_CENTRE = 0x598ADDF6
    private const val HALO_BORD = 0x008ADDF6
}
