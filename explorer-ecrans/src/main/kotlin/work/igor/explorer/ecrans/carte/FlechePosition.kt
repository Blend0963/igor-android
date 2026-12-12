package work.igor.explorer.ecrans.carte

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/**
 * La flèche de la position en voiture (croquis 120, choisie le 12 décembre 2026), pointe vers le haut (la carte la
 * tourne selon le cap). Dessinée dans la grille du croquis (viewBox -40 -40 80 80, planche.py) posée sur un carré de
 * [COTE_DP] dp, environ 1,4 fois l'ancienne :
 * - le corps : `M0,-24 L28,20 Q0,8 -28,20 Z`, une base peu creusée, sans encoche ;
 * - son ombre portée, `rgba(6,24,44,.45)`, décalée de 3 vers le bas, floue d'environ 2,2 ;
 * - le corps en dégradé vertical `#58D0F6` → `#1584D6`, cerné de blanc (4,5, jointures rondes).
 * Debout face à l'écran sur la carte de Mapbox (CarteMapbox : une vue posée sur la carte, au point de la position),
 * plus couchée sur la route, où la perspective l'écrasait. Rien de Mapbox ici : les captures la montrent aussi.
 */
object FlechePosition {
    /** Le côté de l'image, en dp (52 dp avant le croquis 120 : environ 1,4 fois). */
    const val COTE_DP = 72

    private const val GRILLE = 80f

    /** Le corps : la pointe en haut, la base à peine creusée (croquis 120). */
    fun corps() = Path().apply { moveTo(0f, -24f); lineTo(28f, 20f); quadTo(0f, 8f, -28f, 20f); close() }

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
        // L'ombre portée : 3 plus bas, floue (écart 2,2).
        c.save()
        c.translate(0f, OMBRE_DY)
        c.drawPath(corps, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL; color = OMBRE
            maskFilter = BlurMaskFilter(rayon(OMBRE_FLOU), BlurMaskFilter.Blur.NORMAL)
        })
        c.restore()
        // Le corps : le dégradé vertical sur sa hauteur (de -24 à 20), puis son contour blanc.
        c.drawPath(corps, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(0f, -24f, 0f, 20f, HAUT, BAS, Shader.TileMode.CLAMP)
        })
        c.drawPath(corps, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = CONTOUR; strokeJoin = Paint.Join.ROUND; color = android.graphics.Color.WHITE
        })
        c.restore()
    }

    /** Le haut et le bas du dégradé du corps. */
    const val HAUT = 0xFF58D0F6.toInt()
    const val BAS = 0xFF1584D6.toInt()
    /** Le contour blanc (unités de la grille). */
    const val CONTOUR = 4.5f
    /** L'ombre portée : rgba(6,24,44,.45), 3 plus bas, écart 2,2. */
    const val OMBRE = 0x7306182C
    const val OMBRE_DY = 3f
    const val OMBRE_FLOU = 2.2f
}

/**
 * Le point de la position hors guidage (croquis 121, proposition 2, choisie le 12 décembre 2026) : un point simple, du
 * turquoise profond du tracé de jour, uni, sans cône : un halo turquoise doux, une petite ombre, un anneau blanc, le
 * cœur. Les proportions du croquis (cœur 13, anneau 18, halo 44, ombre 19 décalée de 2) à [DP_PAR_UNITE] dp l'unité :
 * le cœur garde la taille de l'ancien (8,5 dp). Sans flou : la même image sur l'appareil (CarteMapbox) et dans les
 * captures (FondFactice).
 */
object PointPosition {
    /** Une unité du croquis, en dp. */
    const val DP_PAR_UNITE = 0.65f
    /** Les rayons du croquis (unités). */
    const val COEUR = 13f
    const val ANNEAU = 18f
    const val HALO = 44f
    const val OMBRE_R = 19f
    const val OMBRE_DY = 2f

    /** Le côté de l'image, en dp : le halo entier. */
    val COTE_DP: Int get() = Math.ceil((2 * HALO * DP_PAR_UNITE).toDouble()).toInt()

    /** L'image du point, à la densité [densite] de l'écran. */
    fun image(densite: Float): Bitmap {
        val cote = (COTE_DP * densite).toInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
        dessine(Canvas(b), cote / 2f, cote / 2f, densite)
        return b
    }

    /** Dessine le point centré en ([x], [y]) de [c], à [densite] pixels par dp. */
    fun dessine(c: Canvas, x: Float, y: Float, densite: Float) {
        val u = DP_PAR_UNITE * densite
        fun rond(dy: Float, r: Float, couleur: Int) = c.drawCircle(x, y + dy * u, r * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = couleur })
        rond(0f, HALO, HALO_COULEUR)
        rond(OMBRE_DY, OMBRE_R, OMBRE)
        rond(0f, ANNEAU, android.graphics.Color.WHITE)
        rond(0f, COEUR, COEUR_COULEUR)
    }

    /** Le cœur : le turquoise profond du tracé de jour (CouleursTrajet.Teintes.CLAIRES). */
    const val COEUR_COULEUR = 0xFF16A6CF.toInt()
    /** Le halo : rgba(22,166,207,.24). */
    const val HALO_COULEUR = 0x3D16A6CF
    /** L'ombre : rgba(0,0,0,.18). */
    const val OMBRE = 0x2E000000
}
