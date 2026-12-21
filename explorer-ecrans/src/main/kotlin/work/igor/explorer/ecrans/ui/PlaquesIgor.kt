package work.igor.explorer.ecrans.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.res.ResourcesCompat
import work.igor.commun.explorer.FormePastille
import work.igor.commun.explorer.PlaqueArret
import work.igor.commun.explorer.PlaquesArrets
import work.igor.explorer.ecrans.R

/**
 * La plaque d'un arrêt (croquis 159 B) en image : sur un cartouche sombre, la lettre du mode (M, RER, T, B ; le
 * pictogramme du train pour une gare), puis les lignes dans leurs couleurs, puis « +n ». Le même dessin sert à la
 * carte (une image par plaque, posée une fois par style) et à la fiche de l'arrêt.
 */
object DessinPlaque {
    private const val FOND = 0xCC0F1115.toInt()

    /** La police des plaques : Barlow medium d'Igor, sinon la police grasse du système. */
    fun police(ctx: Context?): Typeface =
        ctx?.let { runCatching { ResourcesCompat.getFont(it, R.font.barlow_medium) }.getOrNull() } ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

    fun image(p: PlaqueArret, densite: Float, police: Typeface): Bitmap {
        val d = densite.coerceAtLeast(1f)
        val l = PlaquesArrets.largeurDp(p); val h = PlaquesArrets.HAUTEUR_DP
        val image = Bitmap.createBitmap(Math.ceil(l * d.toDouble()).toInt(), Math.ceil(h * d.toDouble()).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(image)
        c.scale(d, d)
        val pinceau = Paint(Paint.ANTI_ALIAS_FLAG)
        pinceau.color = FOND
        c.drawRoundRect(RectF(0f, 0f, l.toFloat(), h.toFloat()), 7f, 7f, pinceau)
        val haut = (h - PlaquesArrets.PASTILLE_DP) / 2f
        val bas = haut + PlaquesArrets.PASTILLE_DP
        val texte = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = police; textAlign = Paint.Align.CENTER }
        fun ecris(t: String, cx: Float, couleur: Int, taille: Float) {
            texte.color = couleur; texte.textSize = taille
            val m = texte.fontMetrics
            c.drawText(t, cx, (haut + bas) / 2f - (m.ascent + m.descent) / 2f, texte)
        }
        var x = PlaquesArrets.MARGE_DP.toFloat()
        // La lettre du mode, sur son cartouche.
        val ll = PlaquesArrets.largeurLettreDp(p.lettre).toFloat()
        pinceau.color = android.graphics.Color.parseColor(PlaquesArrets.FOND_LETTRE)
        c.drawRoundRect(RectF(x, haut, x + ll, bas), 5f, 5f, pinceau)
        val lettre = p.lettre
        if (lettre != null) ecris(lettre, x + ll / 2f, android.graphics.Color.WHITE, if (lettre.length > 1) 10.5f else 12.5f)
        else Pictos.chemin("train")?.asAndroidPath()?.let { chemin ->
            val k = 14f / 24f
            chemin.transform(Matrix().apply { setScale(k, k); postTranslate(x + (ll - 14f) / 2f, haut + (PlaquesArrets.PASTILLE_DP - 14f) / 2f) })
            pinceau.color = android.graphics.Color.WHITE
            c.drawPath(chemin, pinceau)
        }
        x += ll + PlaquesArrets.ECART_DP
        // Les lignes, chacune dans sa couleur.
        for (pa in p.pastilles) {
            val lp = PlaquesArrets.largeurPastilleDp(pa).toFloat()
            pinceau.color = runCatching { android.graphics.Color.parseColor(pa.couleur) }.getOrDefault(android.graphics.Color.GRAY)
            val r = when (pa.forme) { FormePastille.ROND -> PlaquesArrets.PASTILLE_DP / 2f; FormePastille.CARRE -> 4f; FormePastille.RECTANGLE -> 3f }
            c.drawRoundRect(RectF(x, haut, x + lp, bas), r, r, pinceau)
            ecris(pa.texte, x + lp / 2f, runCatching { android.graphics.Color.parseColor(pa.encre) }.getOrDefault(android.graphics.Color.WHITE),
                if (pa.texte.length > 2) 10.5f else 12f)
            x += lp + PlaquesArrets.ECART_DP
        }
        if (p.plus > 0) ecris("+${p.plus}", x + PlaquesArrets.largeurPlusDp(p.plus) / 2f, 0xFFC9CDD5.toInt(), 11.5f)
        return image
    }
}

/** La plaque d'un arrêt à l'écran (la fiche, les correspondances), à sa taille de carte. */
@Composable
fun PlaqueStation(p: PlaqueArret, modifier: Modifier = Modifier, description: String = "") {
    val ctx = LocalContext.current
    val densite = LocalDensity.current.density
    val image = remember(p, densite) { DessinPlaque.image(p, densite, DessinPlaque.police(ctx)).asImageBitmap() }
    Image(image, null, modifier.semantics { if (description.isNotEmpty()) contentDescription = description })
}
