package work.igor.telephone.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.theme.ThemeIgor
import work.igor.telephone.R
import work.igor.telephone.meteo.SorteCiel
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/** Un endroit du widget qu'on peut toucher, en dp ; [description] : ce que lit TalkBack. */
class ZoneTouche(val x: Float, val y: Float, val l: Float, val h: Float, val description: String, val action: Action?, /** À la place de [action] : immuable. */ val intention: android.app.PendingIntent? = null)

/**
 * Le widget entier, dessiné en UNE image au pixel de l'écran (croquis 186 ; retour du 23 décembre 2026 : « toujours flou »).
 *
 * Avant, chaque morceau était une image à part, et Android limite la mémoire de ces images-là (6 × l'écran, toutes
 * tailles comprises) : sur un téléphone pliable, elles devaient être dessinées moins fin, puis agrandies. Ici l'image
 * part COMPRIMÉE (PNG, sans perte), dans une icône : elle n'entre pas dans ce compte, et garde toujours la finesse de
 * l'écran. Les mesures sont en dp ; tout le texte est en Barlow, comme sur les croquis.
 */
class Toile(ctx: Context, val largeur: Float, val hauteur: Float, val densite: Float = ctx.resources.displayMetrics.density) {
    private val dpi = ctx.resources.displayMetrics.densityDpi
    /** Jamais plus que la boîte du widget : un pixel de trop, et Android la réduirait (donc la rééchantillonnerait). */
    val image: Bitmap = Bitmap.createBitmap(pixels(largeur, densite), pixels(hauteur, densite), Bitmap.Config.ARGB_8888)
    private val c = Canvas(image)
    private val fin = police(ctx, R.font.barlow_light)
    private val normal = police(ctx, R.font.barlow_regular)
    private val moyen = police(ctx, R.font.barlow_medium)
    val zones = mutableListOf<ZoneTouche>()

    enum class Graisse { FINE, NORMALE, MOYENNE }

    private fun px(dp: Float) = dp * densite
    private fun face(g: Graisse) = when (g) { Graisse.FINE -> fin; Graisse.NORMALE -> normal; Graisse.MOYENNE -> moyen }
    private fun pinceau(taille: Float, couleur: Int, g: Graisse, ecart: Float = 0f) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = px(taille); color = couleur; typeface = face(g); letterSpacing = ecart
    }

    fun touche(x: Float, y: Float, l: Float, h: Float, description: String, action: Action) { zones += ZoneTouche(x, y, l, h, description, action) }
    /** La même, par une intention immuable (la musique) ; null : rien à toucher. */
    fun touche(x: Float, y: Float, l: Float, h: Float, description: String, intention: android.app.PendingIntent?) { if (intention != null) zones += ZoneTouche(x, y, l, h, description, null, intention) }

    // — Le texte —

    fun large(t: String, taille: Float, g: Graisse = Graisse.NORMALE, ecart: Float = 0f): Float = pinceau(taille, 0, g, ecart).measureText(t) / densite

    /** Une ligne posée sur sa ligne de base [y] ; coupée à [max] ; [ancre] : 0 à gauche de [x], 0,5 centrée, 1 à droite. Rend sa largeur. */
    fun texte(t: String, x: Float, y: Float, taille: Float, couleur: Int = TEXTE, g: Graisse = Graisse.NORMALE, max: Float = Float.MAX_VALUE, ancre: Float = 0f, ecart: Float = 0f): Float {
        if (max <= 0f) return 0f
        val p = pinceau(taille, couleur, g, ecart)
        val s = if (max == Float.MAX_VALUE || p.measureText(t) <= px(max)) t else TextUtils.ellipsize(t, p, px(max), TextUtils.TruncateAt.END).toString()
        val l = p.measureText(s)
        c.drawText(s, px(x) - l * ancre, px(y), p)
        return l / densite
    }

    /** Le même, centré en hauteur sur [milieu] (sur la hauteur des capitales : l'œil lit ça comme le milieu). */
    fun texteAu(t: String, x: Float, milieu: Float, taille: Float, couleur: Int = TEXTE, g: Graisse = Graisse.NORMALE, max: Float = Float.MAX_VALUE, ancre: Float = 0f): Float =
        texte(t, x, milieu + taille * CAPITALE / 2, taille, couleur, g, max, ancre)

    private fun paragraphe(t: CharSequence, l: Float, taille: Float, couleur: Int, g: Graisse, lignes: Int, centre: Boolean = false): StaticLayout {
        val p = pinceau(taille, couleur, g)
        val fm = p.fontMetrics
        return StaticLayout.Builder.obtain(t, 0, t.length, p, px(l).toInt().coerceAtLeast(1)).setAlignment(if (centre) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(px(taille * CompositionVivant.INTERLIGNE) - (fm.descent - fm.ascent), 1f).setIncludePad(false)
            .setMaxLines(lignes).setEllipsize(TextUtils.TruncateAt.END).build()
    }

    fun lignes(t: String, l: Float, taille: Float, g: Graisse = Graisse.NORMALE): Int = paragraphe(t, l, taille, 0, g, Int.MAX_VALUE).lineCount

    /** Un paragraphe de [lignes] lignes au plus, son haut en [y] ; [mot] à la couleur [accent]. */
    fun phrase(t: String, x: Float, y: Float, l: Float, taille: Float, lignes: Int, mot: String? = null, accent: Int = TEXTE, couleur: Int = TEXTE, g: Graisse = Graisse.NORMALE, centre: Boolean = false) {
        val s = SpannableString(t)
        val i = if (mot.isNullOrEmpty()) -1 else t.indexOf(mot)
        if (i >= 0) s.setSpan(ForegroundColorSpan(accent), i, i + mot!!.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        c.save(); c.translate(px(x), px(y)); paragraphe(s, l, taille, couleur, g, lignes, centre).draw(c); c.restore()
    }

    // — Les formes —

    fun rond(cx: Float, cy: Float, r: Float, couleur: Int) = c.drawCircle(px(cx), px(cy), px(r), plein(couleur))

    fun pave(x: Float, y: Float, l: Float, h: Float, r: Float, couleur: Int) = c.drawRoundRect(boite(x, y, l, h), px(r), px(r), plein(couleur))

    fun trait(x: Float, y: Float, l: Float) = c.drawRect(px(x), Math.round(px(y)).toFloat(), px(x + l), Math.round(px(y)) + max(1f, px(0.7f)), plein(0x14FFFFFF))

    /**
     * Une carte en relief : ses deux ombres douces, son dégradé ; [liseré] pour une alerte ; [pointille] pour ce qui vient
     * d'apparaître.
     */
    fun carte(x: Float, y: Float, l: Float, h: Float, haut: Int = BOSSE_HAUT, bas: Int = BOSSE_BAS, lisere: Int? = null, pointille: Int? = null, r: Float = RAYON) {
        val rayon = min(r, h / 2)
        ombre(x, y, l, h, rayon, 4f, 4f, 9f, 0xFF000000.toInt(), 0.52f)
        ombre(x, y, l, h, rayon, -3f, -3f, 8f, 0xFFFFFFFF.toInt(), 0.04f)
        val b = boite(x, y, l, h)
        c.drawRoundRect(b, px(rayon), px(rayon), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            shader = LinearGradient(b.left, b.top, b.right, b.bottom, haut, bas, Shader.TileMode.CLAMP)
        })
        val bord = lisere ?: pointille ?: return
        val e = 0.6f
        c.drawRoundRect(boite(x + e, y + e, l - 2 * e, h - 2 * e), px(rayon - e), px(rayon - e), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = px(if (pointille != null) 1.2f else 1f); color = bord
            if (pointille != null) pathEffect = DashPathEffect(floatArrayOf(px(4f), px(3f)), 0f)
        })
    }

    /** Le contour dessiné de ce qui vient d'arriver (10 min). */
    fun contour(x: Float, y: Float, l: Float, h: Float, r: Float, couleur: Int) = c.drawRoundRect(boite(x, y, l, h), px(r), px(r), Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = px(1.2f); color = couleur; pathEffect = DashPathEffect(floatArrayOf(px(4f), px(3f)), 0f)
    })

    private fun ombre(x: Float, y: Float, l: Float, h: Float, r: Float, dx: Float, dy: Float, flou: Float, couleur: Int, alpha: Float) {
        val n = ThemeIgor.nombreDePaliers(px(flou), alpha.toDouble())
        val p = plein(couleur).apply { this.alpha = Math.round(alpha / n * 255).coerceAtLeast(1) }
        for (q in ThemeIgor.paliersCloche(n)) {
            val g = flou / 2 * q.toFloat()
            c.drawRoundRect(boite(x + dx - g, y + dy - g, l + 2 * g, h + 2 * g), px((r + g).coerceAtLeast(1f)), px((r + g).coerceAtLeast(1f)), p)
        }
    }

    /** L'œil d'Igor : une bille à la couleur de l'état, la pupille blanche. */
    fun oeil(x: Float, y: Float, couleur: Int, taille: Float = 20f) { rond(x + taille / 2, y + taille / 2, taille / 2, couleur); rond(x + taille / 2, y + taille / 2, taille * 0.2f, 0xFFFFFFFF.toInt()) }

    fun ciel(s: SorteCiel, x: Float, y: Float, taille: Float) = CielWidget.dessine(c, s, px(x), px(y), px(taille), 0, dp = taille)

    fun picto(ctx: Context, id: Int, x: Float, y: Float, taille: Float, couleur: Int) {
        val d = ResourcesCompat.getDrawable(ctx.resources, id, null)?.mutate() ?: return
        d.setTint(couleur)
        d.setBounds(px(x).toInt(), px(y).toInt(), px(x + taille).toInt(), px(y + taille).toInt()); d.draw(c)
    }

    /** Une image aux coins ronds, recadrée au centre. */
    fun image(b: Bitmap, x: Float, y: Float, l: Float, h: Float, r: Float) {
        val o = boite(x, y, l, h); val k = max(o.width() / b.width, o.height() / b.height)
        c.drawRoundRect(o, px(r), px(r), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = android.graphics.BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(android.graphics.Matrix().apply { setScale(k, k); postTranslate(o.centerX() - b.width * k / 2, o.centerY() - b.height * k / 2) })
            }
        })
    }

    /** Un aplat en dégradé, du coin haut gauche au coin bas droit. */
    fun degrade(x: Float, y: Float, l: Float, h: Float, r: Float, haut: Int, bas: Int) {
        val o = boite(x, y, l, h)
        c.drawRoundRect(o, px(r), px(r), Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true; shader = LinearGradient(o.left, o.top, o.right, o.bottom, haut, bas, Shader.TileMode.CLAMP) })
    }

    /** L'ombre du bas d'une pochette, pour y lire ; [part] : la part de la hauteur qu'elle prend. */
    fun voileBas(x: Float, y: Float, l: Float, h: Float, r: Float, part: Float) {
        val o = boite(x, y, l, h); val p = part.coerceIn(0f, 1f)
        c.drawRoundRect(o, px(r), px(r), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true; shader = LinearGradient(0f, o.bottom - o.height() * p, 0f, o.bottom, intArrayOf(0, 0x99000000.toInt(), 0xD9000000.toInt()), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        })
    }

    /** Un trait des croquis (24 × 24), à la taille voulue ; [plein] : rempli aussi. */
    fun trace(d: String, x: Float, y: Float, taille: Float, couleur: Int, plein: Boolean = false, trait: Float = 1.8f) {
        val p = androidx.core.graphics.PathParser.createPathFromPathData(d)
        c.save(); c.translate(px(x), px(y)); c.scale(px(taille) / 24f, px(taille) / 24f)
        c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = couleur; style = if (plein) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE; strokeWidth = trait; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        })
        c.restore()
    }

    fun courbe(points: List<Double>, x: Float, y: Float, l: Float, h: Float, couleur: Int) {
        if (points.size < 2) return
        val lo = points.min(); val ecart = (points.max() - lo).takeIf { it > 1e-9 } ?: 1.0
        val p = Path()
        points.forEachIndexed { i, v ->
            val px = px(x + l * i / (points.size - 1)); val py = px((y + h * (1 - (v - lo) / ecart)).toFloat())
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px(1.6f); color = couleur; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND })
    }

    fun barre(x: Float, y: Float, l: Float, h: Float, f: Float, couleur: Int, fond: Int = 0x55000000) {
        pave(x, y, l, h, h / 2, fond)
        pave(x, y, max(h, l * f.coerceIn(0f, 1f)), h, h / 2, couleur)
    }

    /** L'arc d'une jauge (270°, de min à max), un repère au normal. */
    fun jauge(j: work.igor.commun.meteo.JaugeCase, x: Float, y: Float, taille: Float, couleur: Int) {
        val e = taille * 0.11f
        val r = boite(x + e, y + e, taille - 2 * e, taille - 2 * e)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px(e); strokeCap = Paint.Cap.ROUND; color = ThemeIgor.CREUX.toInt() }
        fun f(v: Double) = ((v - j.min) / (j.max - j.min)).coerceIn(0.0, 1.0).toFloat()
        c.drawArc(r, 135f, 270f, false, p)
        c.drawArc(r, 135f, max(2f, 270f * f(j.valeur)), false, Paint(p).apply { color = couleur })
        val a = Math.toRadians(135.0 + 270.0 * f(j.normal)); val ray = r.width() / 2
        fun bout(d: Float) = (r.centerX() + (ray + d) * Math.cos(a)).toFloat() to (r.centerY() + (ray + d) * Math.sin(a)).toFloat()
        val (x0, y0) = bout(-px(e)); val (x1, y1) = bout(px(e))
        c.drawLine(x0, y0, x1, y1, Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = px(1.6f); color = PALE; strokeCap = Paint.Cap.ROUND })
    }

    private fun plein(couleur: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = couleur }
    private fun boite(x: Float, y: Float, l: Float, h: Float) = RectF(px(x), px(y), px(x + l), px(y + h))

    /** L'image comprimée, sans perte ; [Icon] la porte jusqu'au lanceur, hors du compte des images d'un widget. */
    fun icone(): Icon {
        val o = ByteArrayOutputStream(256 * 1024)
        if (!image.compress(Bitmap.CompressFormat.PNG, 100, o)) return Icon.createWithBitmap(image.apply { density = dpi })
        return o.toByteArray().let { Icon.createWithData(it, 0, it.size) }
    }

    companion object {
        const val RAYON = 18f
        /** La hauteur des capitales de Barlow, rapportée à la taille. */
        private const val CAPITALE = 0.7f
        const val TEXTE = ThemeIgor.TEXTE.toInt()
        const val PALE = ThemeIgor.PALE.toInt()
        const val SOURD = ThemeIgor.SOURD.toInt()
        const val ROUGE = ThemeIgor.ROUGE.toInt()
        const val AMBRE = ThemeIgor.AMBRE.toInt()
        const val VERT = ThemeIgor.VERT.toInt()
        const val VIOLET = ThemeIgor.VIOLET.toInt()
        const val PLUIE = ThemeIgor.BLEU.toInt()
        val BOSSE_HAUT = ThemeIgor.BOSSE_HAUT.toInt()
        val BOSSE_BAS = ThemeIgor.BOSSE_BAS.toInt()

        fun pixels(dp: Float, densite: Float): Int = max(1, (dp * densite + 0.001f).toInt())

        private fun police(ctx: Context, id: Int): Typeface = runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: Typeface.DEFAULT

        fun couleurVigilance(c: CouleurVigilance): Int = when (c) {
            CouleurVigilance.ROUGE -> ROUGE
            CouleurVigilance.ORANGE -> 0xFFE8833A.toInt()
            CouleurVigilance.JAUNE -> AMBRE
            CouleurVigilance.VERTE -> VERT
        }

        /** [a] posé sur [b] à [part] (0..1), opaque. */
        fun melange(a: Int, b: Int, part: Float): Int {
            fun canal(s: Int) = (((a shr s) and 0xFF) * part + ((b shr s) and 0xFF) * (1 - part)).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (canal(16) shl 16) or (canal(8) shl 8) or canal(0)
        }
        fun voile(couleur: Int, part: Float) = (couleur and 0xFFFFFF) or ((part * 255).toInt() shl 24)
    }
}

/**
 * La toile posée dans le widget : l'image (jamais agrandie ; réduite seulement si le lanceur donne moins de place
 * qu'annoncé), et par-dessus les endroits à toucher, invisibles.
 */
@Composable
internal fun ToileWidget(t: Toile) {
    val ctx = androidx.glance.LocalContext.current
    Box(GlanceModifier.fillMaxSize()) {
        val rv = android.widget.RemoteViews(ctx.packageName, R.layout.widget_image_nette)
        rv.setImageViewIcon(R.id.image, t.icone())
        androidx.glance.appwidget.AndroidRemoteViews(rv, GlanceModifier.fillMaxSize())
        // Glance garde 10 enfants au plus par boîte, et jette les suivants : les zones vont par paquets de 10.
        t.zones.chunked(10).take(9).forEach { paquet ->
            Box(GlanceModifier.fillMaxSize()) {
                paquet.forEach { z ->
                    Box(GlanceModifier.padding(start = z.x.dp, top = z.y.dp)) {
                        if (z.intention != null) androidx.glance.appwidget.AndroidRemoteViews(android.widget.RemoteViews(ctx.packageName, R.layout.widget_zone).apply {
                            setOnClickPendingIntent(R.id.zone, z.intention); setContentDescription(R.id.zone, z.description)
                        }, GlanceModifier.width(z.l.dp).height(z.h.dp))
                        else if (z.action != null) Box(GlanceModifier.width(z.l.dp).height(z.h.dp).cornerRadius(min(Toile.RAYON, z.h / 2).dp).clickable(z.action)
                            .semantics { contentDescription = z.description }) {}
                    }
                }
            }
        }
    }
}
