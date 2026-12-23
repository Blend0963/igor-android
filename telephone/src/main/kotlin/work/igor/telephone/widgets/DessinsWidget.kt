package work.igor.telephone.widgets

import work.igor.commun.theme.ThemeIgor
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import androidx.core.content.res.ResourcesCompat
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.JaugeCase
import work.igor.commun.meteo.MeteoMoment
import work.igor.telephone.R
import kotlin.math.max
import kotlin.math.min

/*
 * Ce que Glance ne sait pas tracer, dessiné en image par l'application à chaque mise à jour (croquis 99 B et 100) : la
 * phrase en Barlow avec son mot coloré, la bande météo (température heure par heure, barres de pluie, vigilance),
 * l'arc et la petite courbe d'une jauge, le bord pointillé de ce qui vient d'apparaître. Les tailles sont en dp ;
 * [Dessin.echelle] est la densité de l'écran : une image fait exactement les pixels de sa boîte ([TailleImage]) et se
 * pose sans être ajustée ([ImageNette]). Seule la mémoire permise à un widget peut l'abaisser ([BudgetImages]).
 */
class Dessin(private val ctx: Context, private val densite: Float = ctx.resources.displayMetrics.density, imposee: BudgetImages.Echelles? = null) {
    /** [imposee] : les finesses tenues dans la mémoire permise ([BudgetImages]) ; sinon la densité, bornée. */
    val echelle = imposee?.principale ?: min(max(densite, 1f), BudgetImages.PLAFOND)
    val echelleBourse = imposee?.bourse ?: echelle
    /** Vrai quand les images sont au pixel de l'écran (elles se posent telles quelles) ; faux : la mémoire les a réduites. */
    val exacte = TailleImage.exacte(echelle, densite)
    val bourseExacte = TailleImage.exacte(echelleBourse, densite)
    private val dpi = ctx.resources.displayMetrics.densityDpi
    private val barlow: Typeface = police(R.font.barlow_regular)
    private val barlowMoyen: Typeface = police(R.font.barlow_medium)

    private fun police(id: Int): Typeface = runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: Typeface.DEFAULT

    private fun px(dp: Float) = dp * echelle
    private fun image(l: Float, h: Float, e: Float = echelle): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap(TailleImage.pixels(l, e), TailleImage.pixels(h, e), Bitmap.Config.ARGB_8888)
        // À la finesse de l'écran, l'image porte SA densité : Android la pose pixel pour pixel, même si l'utilisateur a
        // changé la taille d'affichage (la densité par défaut d'une image est celle de l'usine, pas celle en cours).
        if (TailleImage.exacte(e, densite)) runCatching { b.density = dpi }
        return b to Canvas(b)
    }

    /** La hauteur (dp) d'une phrase de [lignes] lignes à [taille] sp. */
    fun hauteurPhrase(lignes: Int, taille: Float = TAILLE_PHRASE) = lignes * taille * 1.3f + 2f

    /** Combien de lignes la phrase entière prend à cette largeur (sans coupure). */
    fun lignesDe(texte: String, largeur: Float, taille: Float = TAILLE_PHRASE): Int {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = px(taille); typeface = barlow }
        return StaticLayout.Builder.obtain(texte, 0, texte.length, p, px(largeur).toInt().coerceAtLeast(1))
            .setLineSpacing(0f, 1.08f).setIncludePad(false).build().lineCount
    }

    /** La hauteur (dp) de l'image d'une phrase dont le texte fait [pixels] de haut : la même pour l'image et pour sa boîte. */
    fun hauteurImagePhrase(pixels: Int, lignes: Int, taille: Float = TAILLE_PHRASE): Float = min(hauteurPhrase(lignes, taille), pixels / echelle + 2f)

    /** La phrase d'Igor : Barlow, [mot] coloré, coupée à [lignes] lignes. */
    fun phrase(texte: String, mot: String?, couleur: Int, largeur: Float, lignes: Int, taille: Float = TAILLE_PHRASE): Bitmap {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXTE; textSize = px(taille); typeface = barlow }
        val s = SpannableString(texte)
        val i = mot?.let { texte.indexOf(it) } ?: -1
        if (i >= 0) s.setSpan(ForegroundColorSpan(couleur), i, i + mot!!.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val l = StaticLayout.Builder.obtain(s, 0, s.length, p, px(largeur).toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.08f).setIncludePad(false)
            .setMaxLines(lignes).setEllipsize(TextUtils.TruncateAt.END).build()
        val (b, c) = image(largeur, hauteurImagePhrase(l.height, lignes, taille))
        l.draw(c)
        return b
    }

    /**
     * La bande météo : en tête la température et le titre (BandeMeteo.titre), puis la frise du croquis 138 (six moments :
     * l'heure, la température, la pluie en barre ; plus de courbe). En vigilance : la pastille de la vigilance et les
     * barres à sa couleur sur un fond teinté.
     */
    fun bande(m: MeteoMoment, largeur: Float, hauteur: Float, accent: Int = ROUGE): Bitmap {
        val (b, c) = image(largeur, hauteur)
        val alerte = m.vigilance?.let { couleurVigilance(it.couleur) }
        // La bande est un bloc en relief ; en vigilance, elle garde son liseré à la couleur de l'alerte.
        val r = RectF(px(8.5f), px(8.5f), px(largeur - 10.5f), px(hauteur - 10.5f))
        if (alerte == null) {
            // Croquis 176, § 4 (`.wi .b`) : rayon 18, les deux ombres douces (4 4 9 sombre, −3 −3 8 claire) dessinées en cloche
            // dans la marge de l'image (8 en haut et à gauche, 10 en bas et à droite), comme `widget_bosse`.
            val bloc = RectF(px(8f), px(8f), px(largeur - 10f), px(hauteur - 10f))
            fun ombre(dx: Float, dy: Float, flou: Float, couleur: Int, alpha: Float) {
                val n = ThemeIgor.nombreDePaliers(px(flou), alpha.toDouble())
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = couleur; this.alpha = Math.round(alpha / n * 255).coerceAtLeast(1) }
                for (q in ThemeIgor.paliersCloche(n)) {
                    val g = px(flou) / 2 * q.toFloat()
                    c.drawRoundRect(RectF(bloc.left + px(dx) - g, bloc.top + px(dy) - g, bloc.right + px(dx) + g, bloc.bottom + px(dy) + g), (px(18f) + g).coerceAtLeast(1f), (px(18f) + g).coerceAtLeast(1f), p)
                }
            }
            ombre(4f, 4f, 9f, 0xFF000000.toInt(), 0.52f)
            ombre(-3f, -3f, 8f, 0xFFFFFFFF.toInt(), 0.07f)
            c.drawRoundRect(bloc, px(18f), px(18f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(bloc.left, bloc.top, bloc.right, bloc.bottom, BOSSE_HAUT, BOSSE_BAS, android.graphics.Shader.TileMode.CLAMP)
            })
        } else {
            c.drawRoundRect(r, px(14f), px(14f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARTE2 })
            c.drawRoundRect(r, px(14f), px(14f), Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px(1f); color = melange(alerte, CARTE2, 0.45f) })
        }
        // Rien ne sort du socle (retour du 22 déc. 2026 : la case « Maint. » et le fond de la vigilance en dépassaient) :
        // tout le contenu est rogné à son arrondi.
        val rayonSocle = if (alerte == null) px(18f) else px(14f)
        c.clipPath(android.graphics.Path().apply { addRoundRect(if (alerte == null) RectF(px(8f), px(8f), px(largeur - 10f), px(hauteur - 10f)) else r, rayonSocle, rayonSocle, android.graphics.Path.Direction.CW) })
        // Le contenu garde ses mesures d'avant (un bloc à 4 et 6 du bord de l'image) : l'image a 8 de plus, il se décale de 4.
        c.translate(px(4f), px(4f))
        @Suppress("NAME_SHADOWING") val largeur = largeur - 8f
        @Suppress("NAME_SHADOWING") val hauteur = hauteur - 8f
        // En tête : « 4° » puis le titre.
        val gros = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXTE; textSize = px(17f); typeface = barlowMoyen }
        val petit = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = PALE; textSize = px(12f); typeface = barlow }
        var x = px(12f)
        val base = px(22f)
        BandeMeteo.temperature(m)?.let { c.drawText(it, x, base, gros); x += gros.measureText(it) + px(8f) }
        val vigTexte = m.vigilance?.texte
        if (vigTexte != null && alerte != null) {
            // La pastille de vigilance à droite du lieu seul ; coupée si elle ne tient pas. Le vent va dans le graphique.
            val lieu = BandeMeteo.lieu(m)
            c.drawText(lieu, x, base, petit); x += petit.measureText(lieu) + px(8f)
            val pp = TextPaint(petit).apply { color = alerte }
            // Le vent se range à droite de l'en-tête (dans le graphique, il recouvrait les heures), mais seulement quand la
            // vigilance tient en entier à côté de lui : la vigilance (ses heures) passe avant le chiffre du vent.
            val ventP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = alerte; textSize = px(11f); typeface = barlowMoyen; textAlign = Paint.Align.RIGHT }
            val place = px(largeur - 12f) - x - px(16f)
            val vent = m.vent?.let { "vent ${Math.round(it)} km/h" }?.takeIf { pp.measureText(vigTexte) + ventP.measureText(it) + px(10f) <= place }
            vent?.let { c.drawText(it, px(largeur - 14f), base - px(0.5f), ventP) }
            val dispo = place - (vent?.let { ventP.measureText(it) + px(10f) } ?: 0f)
            val t = TextUtils.ellipsize(vigTexte, pp, max(0f, dispo), TextUtils.TruncateAt.END).toString()
            val w = pp.measureText(t) + px(16f)
            val pr = RectF(x, px(8f), x + w, px(28f))
            c.drawRoundRect(pr, px(10f), px(10f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = melange(alerte, CARTE2, 0.25f) })
            c.drawText(t, x + px(8f), base - px(0.5f), pp)
        } else {
            val t = TextUtils.ellipsize(BandeMeteo.titre(m), petit, px(largeur - 12f) - x, TextUtils.TruncateAt.END).toString()
            c.drawText(t, x, base, petit)
        }
        val h = m.heures
        if (h.isEmpty()) return b
        // Le graphique : de 32 dp à hauteur - 6 dp.
        val gx0 = px(14f); val gx1 = px(largeur - 14f)
        // (Le bas du graphique s'arrête 4 dp avant le bord du socle : la case « Maint. », qui déborde de 3, y reste.)
        val gy0 = px(32f); val gy1 = px(hauteur - 10f)
        if (alerte != null) c.drawRoundRect(RectF(gx0 - px(4f), gy0 - px(2f), gx1 + px(4f), gy1 + px(2f)), px(9f), px(9f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = melange(alerte, CARTE2, 0.12f) })
        // La frise (croquis 138, compacte depuis le 16 décembre) : six moments au plus, un toutes les deux heures,
        // « Maint. » en tête sur un fond à peine plus clair ; l'heure, le ciel et la température, la pluie en barre
        // (4 mm/h la remplissent). Un bloc de 48 dp centré, grossi d'un seul facteur si la bande est plus haute :
        // rien n'est étiré.
        val choix = FriseMeteo.moments(h)
        val col = (gx1 - gx0 + px(8f)) / choix.size
        val k = FriseMeteo.facteur((gy1 - gy0) / echelle)
        // Une bande plus haute que ce que le bloc grossi remplit (23 décembre : un vide au-dessus et au-dessous de la frise) :
        // les trois lignes du bloc s'écartent pour occuper la hauteur ; les lettres, elles, ne grossissent pas davantage.
        val air = FriseMeteo.air((gy1 - gy0) / echelle, k)
        val bloc = px(FriseMeteo.BLOC * k + air)
        val top = gy0 + ((gy1 - gy0) - bloc) / 2
        val heureP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = PALE; textSize = px(11f * k); typeface = barlow; textAlign = Paint.Align.CENTER }
        val tempP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXTE; textSize = px(15f * k); typeface = barlowMoyen; textAlign = Paint.Align.LEFT }
        val icone = px(17f * k)
        choix.forEachIndexed { i, e ->
            val x0 = gx0 - px(4f) + i * col
            val cx = x0 + col / 2
            if (i == 0) c.drawRoundRect(RectF(x0 + px(1f), top - px(3f), x0 + col - px(1f), top + bloc + px(3f)), px(8f), px(8f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = melange(TEXTE, CARTE2, 0.06f) })
            c.drawText(if (i == 0) "Maint." else "${e.h} h", cx, top + px(11f * k), heureP)
            // Le ciel à gauche de la température, les deux centrés dans la colonne (sans ciel connu : la température seule).
            val t = "${Math.round(e.t)}°"
            val sorte = e.code?.let { work.igor.telephone.meteo.Ciel.sorte(it, e.jour) }
            // Une colonne étroite (deux chiffres, vigilance) : le ciel rétrécit un peu, et disparaît sous 11 dp.
            val ic = min(icone, col - tempP.measureText(t) - px(5f))
            val avecCiel = sorte != null && ic >= px(11f)
            val largeurPaire = tempP.measureText(t) + if (avecCiel) ic + px(2f) else 0f
            var xp = cx - largeurPaire / 2
            val yLigne = top + px(17f * k + air / 2)
            if (avecCiel) { CielWidget.dessine(c, sorte!!, xp, yLigne + (icone - ic) / 2, ic, if (alerte != null) melange(alerte, CARTE2, 0.12f) else melange(BOSSE_HAUT, BOSSE_BAS, 0.5f), dp = ic / px(1f)); xp += ic + px(2f) }
            c.drawText(t, xp, yLigne + icone * 0.78f, tempP)
            // La pluie : une barre pâle si rien n'est attendu, bleue et d'autant plus large que la pluie est forte.
            val f = (e.pluie / 4.0).coerceIn(0.0, 1.0).toFloat()
            val l = col * 0.62f
            val y = top + bloc - px(4f * k)
            c.drawRoundRect(RectF(cx - l / 2, y, cx + l / 2, y + px(4f * k)), px(2f), px(2f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CREUX })
            if (e.pluie >= BandeMeteo.PLUIE_MM) c.drawRoundRect(RectF(cx - l / 2, y, cx - l / 2 + max(px(4f), l * max(0.25f, f)), y + px(4f * k)), px(2f), px(2f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = alerte ?: PLUIE })
        }
        return b
    }

    /**
     * Une page de la bande Bourse (croquis 138) : le nom, le cours et la variation du jour à gauche, la petite courbe
     * de la séance à droite, les points des pages en pied (celui de cette page allumé). Fond transparent : la bande
     * porte le fond. À la finesse de l'écran, sauf si la mémoire permise à un widget impose moins ([BudgetImages]).
     */
    fun pageBourse(nom: String, cours: String, variation: String, hausse: Boolean?, mini: List<Double>, i: Int, n: Int, largeur: Float, hauteur: Float): Bitmap {
        val e = echelleBourse
        fun p(dp: Float) = dp * e
        val (b, c) = image(largeur, hauteur, e)
        val couleur = when (hausse) { true -> ThemeIgor.VERT.toInt(); false -> ROUGE; null -> PALE }
        // Plus haute que sa base (place libre du widget) : le texte grossit d'un seul facteur, la courbe s'allonge.
        val k = (hauteur / BandeBourse.HAUTEUR).coerceIn(1f, 1.6f)
        val haut = (hauteur - BandeBourse.HAUTEUR * k) / 2
        val nomP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = PALE; textSize = p(12f * k); typeface = barlow }
        val coursP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXTE; textSize = p(17f * k); typeface = barlowMoyen }
        val varP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = couleur; textSize = p(13f * k); typeface = barlowMoyen }
        val courbeL = if (mini.size < 2) 0f else min(p(110f * k), p(largeur) * 0.36f)
        val texteL = p(largeur) - courbeL - p(14f)
        c.drawText(TextUtils.ellipsize(nom, nomP, texteL, TextUtils.TruncateAt.END).toString(), p(4f), p(haut + 15f * k), nomP)
        c.drawText(cours, p(4f), p(haut + 35f * k), coursP)
        val finTexte = p(4f) + coursP.measureText(cours) + p(8f) + varP.measureText(variation)
        c.drawText(variation, p(4f) + coursP.measureText(cours) + p(8f), p(haut + 35f * k), varP)
        // La courbe à droite, jamais sur le cours ni la variation ; trop étroite, elle n'est pas dessinée.
        val x0 = max(p(largeur) - courbeL - p(4f), finTexte + p(10f))
        val courbeW = p(largeur) - p(4f) - x0
        if (mini.size >= 2 && courbeW >= p(36f)) {
            val y0 = p(8f); val y1 = p(hauteur - 14f)
            val lo = mini.min(); val ecart = (mini.max() - lo).takeIf { it > 1e-9 } ?: 1.0
            val pas = courbeW / (mini.size - 1)
            val ch = Path()
            mini.forEachIndexed { j, v -> val y = (y1 - (v - lo) / ecart * (y1 - y0)).toFloat(); if (j == 0) ch.moveTo(x0, y) else ch.lineTo(x0 + j * pas, y) }
            c.drawPath(ch, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = p(1.6f); color = couleur; strokeJoin = Paint.Join.ROUND })
        }
        if (n > 1) {
            val r = p(2.6f); val ecartPts = p(9f)
            val debut = p(largeur) / 2 - (n - 1) * ecartPts / 2
            for (k in 0 until n) c.drawCircle(debut + k * ecartPts, p(hauteur - 5f), r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (k == i) TEXTE else 0xFF4A4640.toInt() })
        }
        return b
    }

    /** L'arc d'une jauge (270°, de min à max), la valeur à la couleur du ton, un trait au normal. */
    fun jauge(j: JaugeCase, couleur: Int, taille: Float): Bitmap {
        val (b, c) = image(taille, taille)
        val e = px(5f)
        val r = RectF(e, e, px(taille) - e, px(taille) - e)
        val fond = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = e; strokeCap = Paint.Cap.ROUND; color = CREUX }
        c.drawArc(r, 135f, 270f, false, fond)
        fun f(v: Double) = ((v - j.min) / (j.max - j.min)).coerceIn(0.0, 1.0).toFloat()
        c.drawArc(r, 135f, max(2f, 270f * f(j.valeur)), false, Paint(fond).apply { color = couleur })
        val a = Math.toRadians(135.0 + 270.0 * f(j.normal))
        val cx = r.centerX(); val cy = r.centerY(); val ray = r.width() / 2
        c.drawLine(cx + ((ray - e) * Math.cos(a)).toFloat(), cy + ((ray - e) * Math.sin(a)).toFloat(),
            cx + ((ray + e) * Math.cos(a)).toFloat(), cy + ((ray + e) * Math.sin(a)).toFloat(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = px(1.6f); color = PALE; strokeCap = Paint.Cap.ROUND })
        return b
    }

    /** La petite courbe d'une jauge (12 points au plus). */
    fun courbe(points: List<Double>, couleur: Int, largeur: Float, hauteur: Float): Bitmap {
        val (b, c) = image(largeur, hauteur)
        if (points.size < 2) return b
        val lo = points.min(); val hi = points.max(); val ecart = if (hi - lo < 1e-9) 1.0 else hi - lo
        val m = px(2f)
        val pas = (px(largeur) - 2 * m) / (points.size - 1)
        val p = Path()
        points.forEachIndexed { i, v ->
            val x = m + i * pas
            val y = (m + (1 - (v - lo) / ecart) * (px(hauteur) - 2 * m)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px(1.5f); color = couleur; strokeJoin = Paint.Join.ROUND })
        return b
    }

    /** Le fond d'une case qui vient d'apparaître : la case arrondie et son bord pointillé (Glance ne trace pas de pointillé). */
    fun fondPointille(largeur: Float, hauteur: Float, couleur: Int, fond: Int = CARTE2, rayon: Float = 14f): Bitmap {
        val (b, c) = image(largeur, hauteur)
        val r = RectF(px(1f), px(1f), px(largeur - 1f), px(hauteur - 1f))
        c.drawRoundRect(r, px(rayon), px(rayon), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fond })
        c.drawRoundRect(r, px(rayon), px(rayon), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = px(1.2f); color = couleur; pathEffect = DashPathEffect(floatArrayOf(px(4f), px(3f)), 0f)
        })
        return b
    }

    companion object {
        const val TAILLE_PHRASE = 17f
        const val TEXTE = ThemeIgor.TEXTE.toInt()
        const val PALE = ThemeIgor.PALE.toInt()
        const val SOURD = ThemeIgor.SOURD.toInt()
        val CARTE2 = ThemeIgor.VERRE_HAUT.toInt()
        val TRAIT = ThemeIgor.melange(0xFFFFFFFFL, ThemeIgor.VERRE_HAUT, 0.075).toInt()
        /** Croquis 175 : le relief d'un bloc (les mêmes tons que `widget_bosse.xml`) et le fond d'une jauge fine. */
        val BOSSE_HAUT = ThemeIgor.BOSSE_HAUT.toInt()
        val BOSSE_BAS = ThemeIgor.BOSSE_BAS.toInt()
        val CREUX = ThemeIgor.CREUX.toInt()
        const val ROUGE = ThemeIgor.ROUGE.toInt()
        const val PLUIE = 0xFF3F8FA0.toInt()

        fun couleurVigilance(c: CouleurVigilance): Int = when (c) {
            CouleurVigilance.ROUGE -> 0xFFE0372F.toInt()
            CouleurVigilance.ORANGE -> 0xFFE8833A.toInt()
            CouleurVigilance.JAUNE -> 0xFFE2C64A.toInt()
            CouleurVigilance.VERTE -> 0xFF5CC28F.toInt()
        }

        /** [a] posé sur [b] à [part] (0..1), opaque. */
        fun melange(a: Int, b: Int, part: Float): Int {
            fun canal(s: Int) = (((a shr s) and 0xFF) * part + ((b shr s) and 0xFF) * (1 - part)).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (canal(16) shl 16) or (canal(8) shl 8) or canal(0)
        }
    }
}
