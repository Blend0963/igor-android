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
 * Les images des épingles de la carte Igor Sport (croquis 164, planche A, puis 175, planche G), dessinées sans Mapbox.
 * Un départ : une goutte au trait, nuit, cernée d'orange, avec le pictogramme de sa famille, cernée d'or s'il est
 * fait. Un groupe : la tête sombre entourée de l'anneau partagé entre les familles (le nombre est écrit
 * par la carte), un liseré doré s'il contient des faits. Le sol est à [StyleDepartsSport.MARGE_SOL_DP] du bas de l'image.
 */
object EpinglesSport {
    private const val CONTOUR = 0xFF0B1020.toInt()
    private const val TIGE_GROUPE = 0xFFF4F6FF.toInt()
    private const val TETE_GROUPE = 0xFF141B33.toInt()
    private const val OMBRE = 0x73000000
    /** L'écriture sourde de la planche (« --dim »), pour le pictogramme d'une épingle neutre. */
    private const val DIM = 0xFF9A948A.toInt()
    private const val RAYON_DEPART = 13f
    private const val RAYON_GROUPE = 19f

    /** L'image du nom [nom] (voir [StyleDepartsSport.nomEpingle] et [StyleDepartsSport.nomGroupe]) ; null sinon. */
    fun image(nom: String, densite: Float): Bitmap? {
        StyleDepartsSport.epingleDe(nom)?.let { (famille, fait) -> return depart(famille, fait, densite) }
        StyleDepartsSport.epingleNeutreDe(nom)?.let { return depart(it, false, densite, neutre = true) }
        StyleDepartsSport.groupeDe(nom)?.let { (parts, fait) -> return groupe(parts, fait, densite) }
        if (nom == StyleDepartsSport.NOM_GROUPE_NEUTRE) return groupe(emptyList(), false, densite)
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

    /**
     * Un départ (croquis 175, planche G) : une goutte au trait, fond nuit, liseré de 1 dp orange, pointe au sol, et le
     * pictogramme de sa famille au trait ; le liseré est doré s'il est fait. L'image garde sa taille d'avant.
     * [neutre] (« g-dep n » : une autre discipline que la choisie) : le liseré clair à 45 %, le pictogramme en gris.
     */
    private fun depart(f: FamilleSport, fait: Boolean, densite: Float, neutre: Boolean = false): Bitmap {
        val h = StyleDepartsSport.TETE_DEPART_DP.toFloat()
        // « rgba(236,231,222,.45) » pour le liseré neutre, « --dim » pour son pictogramme.
        val orange = if (neutre) DIM else 0xFFFF6B2C.toInt()
        val lisere = if (neutre) 0x73ECE7DE else orange
        return toile(40f, h + 20f + StyleDepartsSport.MARGE_SOL_DP.toFloat(), densite) {
            // La goutte de 30 : un carré aux coins de 15, sauf celui de la pointe (4), tourné de 45° ; son centre à 19,6 du sol.
            val cy = -19.6f
            val goutte = android.graphics.Path().apply {
                addRoundRect(RectF(-15f, -15f, 15f, 15f), floatArrayOf(15f, 15f, 15f, 15f, 15f, 15f, 4f, 4f), android.graphics.Path.Direction.CW)
                transform(Matrix().apply { setRotate(-45f); postTranslate(0f, cy) })
            }
            // L'ombre portée, sans flou : quelques gouttes décalées, de plus en plus légères.
            for (i in 1..6) {
                val o = android.graphics.Path(goutte).apply { offset(0f, i * 1.3f) }
                drawPath(o, plein(0x12000000))
            }
            drawPath(goutte, plein(0xFF101829.toInt()))
            // Le liseré est à l'intérieur du contour (le « border » de la planche, qui s'affiche à 1 dp) : un trait de 2 à
            // cheval sur le contour, dont la découpe ne garde que la moitié du dedans.
            // Fait : le liseré passe à l'or (la goutte garde sa forme et sa taille).
            save(); clipPath(goutte); drawPath(goutte, trait(if (fait) Color.parseColor(FamilleSport.OR) else lisere, 2f)); restore()
            val k = 15f / 24f
            val place = android.graphics.Path()
            val auTrait = work.igor.explorer.ecrans.sport.PictosSportTrait.TRACES[f.picto]
            if (auTrait != null) {
                androidx.compose.ui.graphics.vector.PathParser().parsePathString(auTrait).toPath().asAndroidPath()
                    .transform(Matrix().apply { setScale(k, k); postTranslate(-7.5f, cy - 7.5f) }, place)
                drawPath(place, trait(orange, work.igor.explorer.ecrans.sport.PictosSportTrait.LARGEUR * k).apply { strokeJoin = Paint.Join.ROUND })
            } else {
                val chemin = Pictos.chemin(f.picto)?.asAndroidPath() ?: return@toile
                chemin.transform(Matrix().apply { setScale(k, k); postTranslate(-7.5f, cy - 7.5f) }, place)
                drawPath(place, plein(orange))
            }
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
            // Sans part : le groupe neutre (aucun départ de la discipline choisie), anneau du liseré d'une épingle neutre.
            if (parts.isEmpty()) drawArc(cadre, 0f, 360f, false, trait(0x73ECE7DE, 5f))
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
