package work.igor.telephone.widgets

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
 * [Dessin.echelle] est la densité de l'écran, plafonnée (la mémoire des images d'un widget est comptée).
 */
class Dessin(private val ctx: Context, densite: Float = ctx.resources.displayMetrics.density) {
    val echelle = min(max(densite, 1f), 2.5f)
    private val barlow: Typeface = police(R.font.barlow_regular)
    private val barlowMoyen: Typeface = police(R.font.barlow_medium)

    private fun police(id: Int): Typeface = runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: Typeface.DEFAULT

    private fun px(dp: Float) = dp * echelle
    private fun image(l: Float, h: Float): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap(max(1, px(l).toInt()), max(1, px(h).toInt()), Bitmap.Config.ARGB_8888)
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

    /** La phrase d'Igor : Barlow, [mot] coloré, coupée à [lignes] lignes. */
    fun phrase(texte: String, mot: String?, couleur: Int, largeur: Float, lignes: Int, taille: Float = TAILLE_PHRASE): Bitmap {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXTE; textSize = px(taille); typeface = barlow }
        val s = SpannableString(texte)
        val i = mot?.let { texte.indexOf(it) } ?: -1
        if (i >= 0) s.setSpan(ForegroundColorSpan(couleur), i, i + mot!!.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val l = StaticLayout.Builder.obtain(s, 0, s.length, p, px(largeur).toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.08f).setIncludePad(false)
            .setMaxLines(lignes).setEllipsize(TextUtils.TruncateAt.END).build()
        val (b, c) = image(largeur, min(hauteurPhrase(lignes, taille), l.height / echelle + 2f))
        l.draw(c)
        return b
    }

    /**
     * La bande météo : en tête la température et le titre (BandeMeteo.titre), puis la courbe des températures heure
     * par heure, les barres de pluie dessous, les heures en pied. En vigilance : la pastille de la vigilance et les
     * barres à sa couleur sur un fond teinté.
     */
    fun bande(m: MeteoMoment, largeur: Float, hauteur: Float, accent: Int = ROUGE): Bitmap {
        val (b, c) = image(largeur, hauteur)
        val alerte = m.vigilance?.let { couleurVigilance(it.couleur) }
        val fond = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARTE2 }
        val bord = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px(1f); color = alerte?.let { melange(it, CARTE2, 0.45f) } ?: TRAIT }
        val r = RectF(px(0.5f), px(0.5f), px(largeur - 0.5f), px(hauteur - 0.5f))
        c.drawRoundRect(r, px(14f), px(14f), fond)
        c.drawRoundRect(r, px(14f), px(14f), bord)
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
            val dispo = px(largeur - 12f) - x - px(16f)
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
        // Le graphique : de 34 dp à hauteur - 16 dp.
        val gx0 = px(14f); val gx1 = px(largeur - 14f)
        val gy0 = px(36f); val gy1 = px(hauteur - 17f)
        if (alerte != null) {
            c.drawRect(gx0 - px(4f), gy0 - px(2f), gx1 + px(4f), gy1, Paint().apply { color = melange(alerte, CARTE2, 0.12f) })
            m.vent?.let { v ->
                val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = alerte; textSize = px(11f); typeface = barlowMoyen; textAlign = Paint.Align.RIGHT }
                c.drawText("vent ${Math.round(v)} km/h", gx1, gy0 + px(10f), p)
            }
        }
        val pas = if (h.size > 1) (gx1 - gx0) / (h.size - 1) else 0f
        fun xi(i: Int) = if (h.size > 1) gx0 + i * pas else (gx0 + gx1) / 2
        // Pluie : barres de bas en haut (4 mm/h remplissent la hauteur).
        val pluieMax = max(2.5, h.maxOf { it.pluie })
        val barre = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = alerte ?: PLUIE }
        val lb = min(px(12f), max(px(4f), pas * 0.55f))
        h.forEachIndexed { i, e ->
            if (e.pluie < BandeMeteo.PLUIE_MM && alerte == null) return@forEachIndexed
            val hh = if (e.pluie < BandeMeteo.PLUIE_MM) px(3f) else max(px(3f), ((e.pluie / pluieMax) * (gy1 - gy0)).toFloat())
            c.drawRoundRect(RectF(xi(i) - lb / 2, gy1 - hh, xi(i) + lb / 2, gy1), px(2f), px(2f), barre.apply { alpha = if (alerte != null && e.pluie < BandeMeteo.PLUIE_MM) 110 else 255 })
        }
        // Température : la courbe dans le tiers haut du graphique, un point à l'heure actuelle (la première).
        val tMin = h.minOf { it.t }; val tMax = h.maxOf { it.t }
        val ecart = max(4.0, tMax - tMin)
        fun yi(t: Double) = (gy0 + px(2f) + (1 - (t - tMin) / ecart) * (gy1 - gy0) * 0.55f).toFloat()
        val chemin = Path()
        h.forEachIndexed { i, e -> if (i == 0) chemin.moveTo(xi(i), yi(e.t)) else chemin.lineTo(xi(i), yi(e.t)) }
        c.drawPath(chemin, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px(1.6f); color = TEXTE; strokeJoin = Paint.Join.ROUND })
        c.drawCircle(xi(0), yi(h[0].t), px(3.2f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = alerte ?: accent })
        // Les heures : une sur trois.
        val heure = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = SOURD; textSize = px(10f); typeface = barlow }
        h.forEachIndexed { i, e -> if (i % 3 == 0) c.drawText("${e.h} h", xi(i) - px(4f), px(hauteur - 4f), heure) }
        return b
    }

    /** L'arc d'une jauge (270°, de min à max), la valeur à la couleur du ton, un trait au normal. */
    fun jauge(j: JaugeCase, couleur: Int, taille: Float): Bitmap {
        val (b, c) = image(taille, taille)
        val e = px(5f)
        val r = RectF(e, e, px(taille) - e, px(taille) - e)
        val fond = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = e; strokeCap = Paint.Cap.ROUND; color = TRAIT }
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
        const val TEXTE = 0xFFECE7DE.toInt()
        const val PALE = 0xFF9A948A.toInt()
        const val SOURD = 0xFF6B665E.toInt()
        const val CARTE2 = 0xFF22201E.toInt()
        const val TRAIT = 0xFF2C2A27.toInt()
        const val ROUGE = 0xFFE0372F.toInt()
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
