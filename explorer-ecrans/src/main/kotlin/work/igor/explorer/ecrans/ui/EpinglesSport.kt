package work.igor.explorer.ecrans.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidPath
import work.igor.commun.explorer.FamilleSport
import androidx.core.content.res.ResourcesCompat
import work.igor.commun.explorer.DepartsPistes
import work.igor.commun.explorer.Piste
import work.igor.commun.explorer.Pistes
import work.igor.commun.explorer.StationsSki
import work.igor.commun.explorer.StyleDepartsSport
import work.igor.explorer.ecrans.R
import kotlin.math.ceil

/**
 * Les images des épingles de la carte Igor Sport (croquis 164, 175, puis 178, planches A et B), dessinées sans Mapbox.
 * Un départ : une goutte au trait, nuit, cernée de la couleur de son sport, avec son pictogramme de la même couleur ;
 * cernée d'or s'il est fait ; choisi, il passe de 30 à 40 dp, dans un halo. Un groupe : la tête sombre entourée de
 * l'anneau partagé entre les familles (le nombre est écrit par la carte), un filet doré s'il contient des faits. Le sol est à [StyleDepartsSport.MARGE_SOL_DP] du bas de l'image.
 */
object EpinglesSport {
    private const val CONTOUR = 0xFF0B1020.toInt()
    private const val TIGE_GROUPE = 0xFFF4F6FF.toInt()
    private const val TETE_GROUPE = 0xFF141B33.toInt()
    private const val OMBRE = 0x73000000
    /** L'écriture sourde de la planche (« --dim »), pour le pictogramme d'une épingle neutre. */
    private const val DIM = 0xFF9A948A.toInt()
    /** La tête d'un groupe (36 dp) et son anneau (jusqu'à 46). */
    private const val RAYON_GROUPE = 18f

    /** L'image du nom [nom] (voir [StyleDepartsSport.nomEpingle] et [StyleDepartsSport.nomGroupe]) ; null sinon. */
    fun image(nom: String, densite: Float): Bitmap? {
        StyleDepartsSport.epingleChoisieDe(nom)?.let { (famille, fait) -> return depart(famille, fait, densite, cote = 40f) }
        StyleDepartsSport.epingleDe(nom)?.let { (famille, fait) -> return depart(famille, fait, densite) }
        StyleDepartsSport.epingleNeutreDe(nom)?.let { return depart(it, false, densite, neutre = true) }
        StyleDepartsSport.groupeDe(nom)?.let { (parts, fait) -> return groupe(parts, fait, densite) }
        if (nom == StyleDepartsSport.NOM_GROUPE_NEUTRE) return groupe(emptyList(), false, densite)
        DepartsPistes.imageDe(nom)?.let { return departPistes(it, densite) }
        StationsSki.imageDe(nom)?.let { (titre, mot) -> return station(titre, mot, densite) }
        return null
    }

    private var policeTitre: Typeface? = null
    private var policeMot: Typeface? = null
    private var policeNombre: Typeface? = null

    /** L'écriture des stations (Barlow Condensed italique, Barlow), chargée une fois. */
    fun polices(c: Context) {
        if (policeTitre == null) policeTitre = runCatching { ResourcesCompat.getFont(c, R.font.barlow_condensed_semibold_italic) }.getOrNull()
        if (policeMot == null) policeMot = runCatching { ResourcesCompat.getFont(c, R.font.barlow_regular) }.getOrNull()
        if (policeNombre == null) policeNombre = runCatching { ResourcesCompat.getFont(c, work.igor.theme.R.font.rubik_medium) }.getOrNull()
    }

    /** Une station (croquis 188) : l'épingle du ski, puis son nom et le mot dessous, au milieu de la goutte. */
    private fun station(titre: String, mot: String, densite: Float): Bitmap {
        val halo = 0xFF0C1322.toInt()
        val nom = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = policeTitre ?: Typeface.DEFAULT_BOLD; textSize = 17f; letterSpacing = 0.03f }
        val petit = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = policeMot ?: Typeface.DEFAULT; textSize = 12f }
        val t = android.text.TextUtils.ellipsize(titre.uppercase(), android.text.TextPaint(nom), 190f, android.text.TextUtils.TruncateAt.END).toString()
        val epingle = depart(FamilleSport.SKI, false, densite)
        val d = densite.coerceAtLeast(1f)
        val x = epingle.width / d + 6f
        val largeur = x + maxOf(nom.measureText(t), petit.measureText(mot)) + 6f
        val b = Bitmap.createBitmap(ceil(largeur * d).toInt(), epingle.height, Bitmap.Config.ARGB_8888)
        Canvas(b).apply {
            drawBitmap(epingle, 0f, 0f, null)
            scale(d, d)
            // Le centre de la goutte.
            val cy = epingle.height / d - StyleDepartsSport.MARGE_SOL_DP.toFloat() - (15f * 1.4142f - 4f * 0.4142f)
            fun ecris(s: String, p: Paint, y: Float, c: Int) {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.strokeJoin = Paint.Join.ROUND; p.color = halo; drawText(s, x, y, p)
                p.style = Paint.Style.FILL; p.color = c; drawText(s, x, y, p)
            }
            ecris(t, nom, cy - 1.5f, 0xFFECE7DE.toInt()); ecris(mot, petit, cy + 13.5f, DIM)
        }
        return b
    }

    /**
     * Le départ des pistes (croquis 189) : seule, une pastille à la couleur de la piste et son chevron vers le bas ; à
     * plusieurs, un anneau partagé entre leurs couleurs et leur nombre, cerné de blanc quand il est touché.
     */
    private fun departPistes(i: DepartsPistes.ImageDepart, densite: Float): Bitmap {
        val clair = 0xFFF2EFE9.toInt()
        val seul = i.nombre <= 1
        val r = if (seul) 10f else 15f
        val d = densite.coerceAtLeast(1f)
        val cote = ceil(2 * (r + 6f) * d).toInt()
        val b = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
        Canvas(b).apply {
            translate(cote / 2f, cote / 2f); scale(d, d)
            drawCircle(0f, 0f, r + 4f, plein(0xFF0C1322.toInt()))
            if (i.choisi) drawCircle(0f, 0f, r + 4f, trait(Color.WHITE, 2.5f))
            if (seul) {
                drawCircle(0f, 0f, r, plein(Color.parseColor(Pistes.couleur(Piste.Sorte.ALPIN, i.niveaux.first()))))
                drawCircle(0f, 0f, r, trait(clair, 2f))
                drawPath(android.graphics.Path().apply { moveTo(-4f, -2f); lineTo(0f, 2f); lineTo(4f, -2f) }, trait(Color.WHITE, 2.2f).apply { strokeJoin = Paint.Join.ROUND })
                return@apply
            }
            // Le noir ne se verrait pas sur la nuit : la part d'une piste noire est claire, comme son liseré sur la carte.
            val part = 360f / i.niveaux.size
            i.niveaux.forEachIndexed { k, n ->
                val c = if (n == Piste.Niveau.NOIR) clair else Color.parseColor(Pistes.couleur(Piste.Sorte.ALPIN, n))
                drawArc(RectF(-r, -r, r, r), -90f + k * part + 7f, part - 14f, false, trait(c, 5f).apply { strokeCap = Paint.Cap.BUTT })
            }
            drawText("${i.nombre}", 0f, 5f, plein(0xFFECE7DE.toInt()).apply { typeface = policeNombre ?: Typeface.DEFAULT_BOLD; textSize = 14f; textAlign = Paint.Align.CENTER })
        }
        return b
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

    /**
     * Un départ (croquis 178) : une goutte au trait de [cote] dp (30, ou 40 pour le choisi), fond nuit, liseré à la couleur
     * de sa famille (or s'il est fait), pointe au sol, et son pictogramme de la même couleur.
     * [neutre] (une autre discipline que la choisie, ou un départ choisi ailleurs) : liseré clair à 45 %, pictogramme gris.
     */
    private fun depart(f: FamilleSport, fait: Boolean, densite: Float, neutre: Boolean = false, cote: Float = 30f): Bitmap {
        val teinte = if (neutre) DIM else Color.parseColor(f.couleur)
        // « rgba(236,231,222,.45) » pour le liseré neutre, « --dim » pour son pictogramme.
        val lisere = if (neutre) 0x73ECE7DE else if (fait) Color.parseColor(FamilleSport.OR) else teinte
        val choisie = cote > 30f
        val r = cote / 2
        // Un carré aux coins de la moitié, sauf celui de la pointe (4), tourné de 45° : la distance de son centre à sa pointe.
        val haut = r * 1.4142f - 4f * 0.4142f
        val halo = if (choisie) 6f else 0f
        return toile(cote + 10f + 2 * halo, haut + r + halo + 3f + StyleDepartsSport.MARGE_SOL_DP.toFloat(), densite) {
            val cy = -haut
            val goutte = android.graphics.Path().apply {
                addRoundRect(RectF(-r, -r, r, r), floatArrayOf(r, r, r, r, r, r, 4f, 4f), android.graphics.Path.Direction.CW)
                transform(Matrix().apply { setRotate(-45f); postTranslate(0f, cy) })
            }
            if (choisie) drawPath(goutte, plein(0x0FFFFFFF).apply { style = Paint.Style.FILL_AND_STROKE; strokeWidth = 2 * halo; strokeJoin = Paint.Join.ROUND })
            // L'ombre portée, sans flou : quelques gouttes décalées, de plus en plus légères.
            for (i in 1..6) drawPath(android.graphics.Path(goutte).apply { offset(0f, i * 1.3f) }, plein(0x12000000))
            drawPath(goutte, plein(0xFF101829.toInt()))
            // Le liseré est à l'intérieur du contour (le « border » de la planche) : un trait deux fois trop large, à cheval
            // sur le contour, dont la découpe ne garde que la moitié du dedans.
            save(); clipPath(goutte); drawPath(goutte, trait(lisere, if (choisie) 4f else 3f)); restore()
            val taille = r
            val k = taille / 24f
            val place = android.graphics.Path()
            val auTrait = work.igor.explorer.ecrans.sport.PictosSportTrait.TRACES[f.picto]
            if (auTrait != null) {
                androidx.compose.ui.graphics.vector.PathParser().parsePathString(auTrait).toPath().asAndroidPath()
                    .transform(Matrix().apply { setScale(k, k); postTranslate(-taille / 2, cy - taille / 2) }, place)
                drawPath(place, trait(teinte, work.igor.explorer.ecrans.sport.PictosSportTrait.LARGEUR * k).apply { strokeJoin = Paint.Join.ROUND })
            } else {
                val chemin = Pictos.chemin(f.picto)?.asAndroidPath() ?: return@toile
                chemin.transform(Matrix().apply { setScale(k, k); postTranslate(-taille / 2, cy - taille / 2) }, place)
                drawPath(place, plein(teinte))
            }
        }
    }

    /** Un groupe (croquis 178, planche A) : la tête de 36 dans son anneau de 5, sur une tige courte ; le sol est à 35 dp de son centre. */
    private fun groupe(parts: List<Pair<FamilleSport, Int>>, fait: Boolean, densite: Float): Bitmap {
        val h = StyleDepartsSport.TETE_GROUPE_DP.toFloat()
        val r = RAYON_GROUPE
        return toile(58f, h + 29f + StyleDepartsSport.MARGE_SOL_DP.toFloat(), densite) {
            drawOval(RectF(-8f, -2f, 8f, 4f), plein(OMBRE))
            // La tige : 3 de large, bordée d'un filet sombre.
            drawRoundRect(RectF(-2.5f, -15f, 2.5f, 1f), 2.5f, 2.5f, plein(CONTOUR))
            drawRoundRect(RectF(-1.5f, -14f, 1.5f, 0f), 1.5f, 1.5f, plein(TIGE_GROUPE))
            for (i in 1..5) drawCircle(0f, -h + i * 1.2f, r + 5f, plein(0x12000000))
            if (fait) drawCircle(0f, -h, r + 7f, trait(Color.parseColor(FamilleSport.OR), 1.8f))
            val rayon = r + 2.5f
            val cadre = RectF(-rayon, -h - rayon, rayon, -h + rayon)
            var depuis = -90f
            // Sans part : l'image de secours, à l'anneau pâle, vue le temps que l'anneau partagé soit dessiné.
            if (parts.isEmpty()) drawArc(cadre, 0f, 360f, false, trait(0x73ECE7DE, 5f))
            for ((f, n) in parts) {
                val angle = 360f * n / 8
                drawArc(cadre, depuis, angle, false, trait(Color.parseColor(f.couleur), 5f).apply { strokeCap = Paint.Cap.BUTT })
                depuis += angle
            }
            drawCircle(0f, -h, r, plein(TETE_GROUPE))
        }
    }
}
