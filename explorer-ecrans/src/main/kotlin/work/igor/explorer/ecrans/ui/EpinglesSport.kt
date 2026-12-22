package work.igor.explorer.ecrans.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.asAndroidPath
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.StyleDepartsSport
import kotlin.math.ceil

/**
 * Les images des épingles de la carte Igor Sport (croquis 164, planche A), dessinées sans Mapbox. Un départ : une tête
 * ronde de la couleur de sa famille avec son pictogramme blanc, un anneau doré s'il est fait, une tige, un point et son
 * ombre posés au sol. Un groupe : la tête sombre entourée de l'anneau partagé entre les familles (le nombre est écrit
 * par la carte), un liseré doré s'il contient des faits. Le sol est à [StyleDepartsSport.MARGE_SOL_DP] du bas de l'image.
 */
object EpinglesSport {
    private const val CONTOUR = 0xFF0B1020.toInt()
    private const val TIGE_GROUPE = 0xFFF4F6FF.toInt()
    private const val TETE_GROUPE = 0xFF141B33.toInt()
    private const val OMBRE = 0x73000000
    private const val RAYON_DEPART = 13f
    private const val RAYON_GROUPE = 19f

    /** L'image du nom [nom] (voir [StyleDepartsSport.nomEpingle] et [StyleDepartsSport.nomGroupe]) ; null sinon. */
    fun image(nom: String, densite: Float): Bitmap? {
        StyleDepartsSport.epingleDe(nom)?.let { (famille, fait) -> return depart(famille, fait, densite) }
        StyleDepartsSport.groupeDe(nom)?.let { (parts, fait) -> return groupe(parts, fait, densite) }
        return null
    }

    /** Une image de [largeur] sur [hauteur] dp ; [dessine] reçoit la toile en dp, l'origine au point posé au sol. */
    private fun toile(largeur: Float, hauteur: Float, densite: Float, dessine: Canvas.() -> Unit): Bitmap {
        val d = densite.coerceAtLeast(1f)
        val b = Bitmap.createBitmap(ceil(largeur * d).toInt(), ceil(hauteur * d).toInt(), Bitmap.Config.ARGB_8888)
        Canvas(b).apply {
            translate(b.width / 2f, b.height - StyleDepartsSport.MARGE_SOL_DP.toFloat() * d)
            scale(d, d)
            dessine()
        }
        return b
    }

    private fun plein(couleur: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = couleur }

    private fun trait(couleur: Int, epaisseur: Float) = plein(couleur).apply {
        style = Paint.Style.STROKE; strokeWidth = epaisseur; strokeCap = Paint.Cap.ROUND
    }

    /** L'ombre, la tige (bordée de sombre) jusqu'à la tête, et le point au sol. */
    private fun Canvas.pied(couleur: Int, haut: Float, ombre: Float, point: Float, tige: Float) {
        drawOval(RectF(-ombre, 1f - ombre * 0.37f, ombre, 1f + ombre * 0.37f), plein(OMBRE))
        drawLine(0f, 0f, 0f, -haut, trait(CONTOUR, tige + 2.2f))
        drawLine(0f, 0f, 0f, -haut, trait(couleur, tige))
        drawCircle(0f, 0f, point, plein(couleur))
        drawCircle(0f, 0f, point, trait(CONTOUR, 1.5f))
    }

    private fun depart(f: FamilleSport, fait: Boolean, densite: Float): Bitmap {
        val h = StyleDepartsSport.TETE_DEPART_DP.toFloat()
        val r = RAYON_DEPART
        val couleur = Color.parseColor(f.couleur)
        // La même taille, faite ou non : 20 dp autour du centre de la tête pour l'anneau doré.
        return toile(40f, h + 20f + StyleDepartsSport.MARGE_SOL_DP.toFloat(), densite) {
            pied(couleur, h - r, 7f, 3f, 2.4f)
            if (fait) drawCircle(0f, -h, r + 4f, trait(Color.parseColor(FamilleSport.OR), 2.6f))
            drawCircle(0f, -h, r, plein(couleur))
            drawCircle(0f, -h, r, trait(Color.WHITE, 2.2f))
            val chemin = Pictos.chemin(f.picto)?.asAndroidPath() ?: return@toile
            val k = 16f / 24f
            val place = android.graphics.Path()
            chemin.transform(Matrix().apply { setScale(k, k); postTranslate(-8f, -h - 8f) }, place)
            drawPath(place, plein(Color.WHITE))
        }
    }

    private fun groupe(parts: List<Pair<FamilleSport, Int>>, fait: Boolean, densite: Float): Bitmap {
        val h = StyleDepartsSport.TETE_GROUPE_DP.toFloat()
        val r = RAYON_GROUPE
        return toile(58f, h + 29f + StyleDepartsSport.MARGE_SOL_DP.toFloat(), densite) {
            pied(TIGE_GROUPE, h - r, 9f, 3.4f, 2.6f)
            if (fait) drawCircle(0f, -h, r + 8f, trait(Color.parseColor(FamilleSport.OR), 1.8f))
            val rayon = r + 3.5f
            val cadre = RectF(-rayon, -h - rayon, rayon, -h + rayon)
            var depuis = -90f
            for ((f, n) in parts) {
                val angle = 360f * n / 8
                drawArc(cadre, depuis, angle, false, trait(Color.parseColor(f.couleur), 5f).apply { strokeCap = Paint.Cap.BUTT })
                depuis += angle
            }
            drawCircle(0f, -h, r, plein(TETE_GROUPE))
            drawCircle(0f, -h, r, trait(CONTOUR, 1f))
        }
    }
}
