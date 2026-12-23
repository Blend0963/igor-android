package work.igor.telephone.coeur

import work.igor.theme.PartAppui
import work.igor.theme.creuxSousLeDoigt
import work.igor.theme.piece
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.theme.Matiere
import work.igor.theme.verre

/*
 * Les pièces de la matière « verre et relief » (croquis 175) propres au téléphone et à la tablette : le bouton plein,
 * la bille d'un interrupteur, le rail d'une jauge fine. Le relief, le creux et le verre eux-mêmes viennent du socle
 * (`work.igor.theme`). Rien de flou ni d'animé.
 */

/** Le dégradé en biais du bouton plein : ambre (un seul par écran), rouge pour Igor et le danger. */
internal val degradeAmbre = Brush.linearGradient(listOf(Color(0xFFF0BD62), Color(0xFFC98F33)))
internal val degradeRouge = Brush.linearGradient(listOf(Color(0xFFF0505A), Color(0xFFC9202A)))
/** La bille d'un interrupteur : ambre en marche, grise à l'arrêt (des aplats, comme sur le croquis). */
internal val billeMarche = Color(0xFFE2A94A)
internal val billeArret = Color(0xFF77726A)

/**
 * Le bouton PLEIN (`.bt.p`, `.jrs i.on`) : « un relief qui éclaire ». La lueur (0 0 22 px, rentrée de 4, 45 %) dessous,
 * puis le relief entier du croquis (6 6 14 sombre, −5 −5 12 clair), puis le dégradé [pinceau]. Le texte posé dessus est à l'encre.
 */
internal fun Modifier.plein(rayon: Dp, pinceau: Brush = degradeAmbre, lueur: Color = Color(0x73E2A94A)): Modifier =
    // Croquis 176 : le bouton plein s'enfonce d'un seul tenant et « sa lueur s'éteint un instant » sous le doigt.
    PartAppui().let { appui -> piece(appui) { enfoncee -> lueurDuPlein(rayon, lueur, enfoncee) }.corpsDuPlein(rayon, pinceau, appui) }

private fun androidx.compose.ui.graphics.drawscope.DrawScope.lueurDuPlein(rayon: Dp, lueur: Color, enfoncee: Float) {
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    ombrePortee(lueur.copy(alpha = lueur.alpha * work.igor.commun.theme.Mouvement.lueurSousLeDoigt(enfoncee)), 0f, 0f, 22.dp.toPx(), r, retrait = 4.dp.toPx())
}

private fun Modifier.corpsDuPlein(rayon: Dp, pinceau: Brush, appui: PartAppui): Modifier =
    ombre(Color(0x12FFFFFF), (-5).dp, 12.dp, 0.dp, rayon, dx = (-5).dp) { 1f - appui.part }
        .ombre(Color(0x85000000), 6.dp, 14.dp, 0.dp, rayon, dx = 6.dp) { 1f - appui.part }
        .clip(RoundedCornerShape(rayon)).background(pinceau).creuxSousLeDoigt(rayon, appui, plein = true)

/** Le nombre de paliers du socle (pour les ombres intérieures, encore en paliers comme le creux du socle). */
private fun nombreDePaliers(flouPx: Float, alpha: Float): Int = work.igor.commun.theme.ThemeIgor.nombreDePaliers(flouPx, alpha.toDouble())

// Copie du dessin d'ombre du socle (`theme-ecrans`, `ombrePortee`, privé là-bas) : les pièces locales suivent le même fondu.
/** La part d'une ombre gaussienne encore présente à la distance [d] de son bord (écart-type [sigma]) : 1 dedans, 0,5 au bord, 0 loin. */
private fun partOmbre(d: Float, sigma: Float): Float {
    val x = d / (sigma * 1.41421356f); val ax = kotlin.math.abs(x)
    val t = 1f / (1f + 0.3275911f * ax)
    val erf = 1f - (((((1.061405429f * t - 1.453152027f) * t) + 1.421413741f) * t - 0.284496736f) * t + 0.254829592f) * t * kotlin.math.exp(-ax * ax)
    return 0.5f * (1f - if (x >= 0f) erf else -erf)
}

/**
 * Une ombre portée dessinée sans flou, aux cotes d'une ombre CSS : décalage ([dx], [dy]), [flou], et [retrait] (l'ombre
 * part d'une forme rentrée d'autant). Des DÉGRADÉS (quatre bords droits, quatre coins ronds, un cœur plein) qui suivent
 * une cloche de Gauss d'écart-type flou / 2 : chaque point n'est peint qu'une fois, à son alpha entier. Des paliers
 * empilés, eux, portent chacun un alpha si faible qu'il s'arrondit à rien en 8 bits.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.ombrePortee(c: Color, dx: Float, dy: Float, flou: Float, rayon: Float, retrait: Float = 0f) {
    val x0 = kotlin.math.round(dx + retrait); val y0 = kotlin.math.round(dy + retrait)
    val x1 = kotlin.math.round(dx + size.width - retrait); val y1 = kotlin.math.round(dy + size.height - retrait)
    if (x1 <= x0 || y1 <= y0) return
    val demi = minOf(x1 - x0, y1 - y0) / 2f
    val f = kotlin.math.round(flou.coerceAtLeast(1f))
    val sigma = f / 2
    // Le flou arrondit les coins : la bande fondue rentre du plus grand des deux, rayon ou flou, sans passer le milieu.
    val m = kotlin.math.floor(maxOf(rayon - retrait, f).coerceAtMost(demi)).coerceAtLeast(0f)
    // Une forme plus petite que son flou n'atteint jamais la pleine ombre.
    fun plein(demiCote: Float) = 1f - 2f * partOmbre(demiCote, sigma)
    val force = c.alpha * plein((x1 - x0) / 2f) * plein((y1 - y0) / 2f)
    val n = 18
    val arrets = Array(n + 1) { i ->
        val d = -m + (m + f) * i / n
        (i.toFloat() / n) to c.copy(alpha = if (i == n) 0f else (force * partOmbre(d, sigma)).coerceIn(0f, 1f))
    }
    val ix0 = x0 + m; val iy0 = y0 + m; val ix1 = x1 - m; val iy1 = y1 - m
    val t = m + f
    if (ix1 > ix0 && iy1 > iy0) drawRect(arrets[0].second, Offset(ix0, iy0), androidx.compose.ui.geometry.Size(ix1 - ix0, iy1 - iy0))
    if (ix1 > ix0) {
        drawRect(Brush.verticalGradient(*arrets, startY = iy0, endY = iy0 - t), Offset(ix0, iy0 - t), androidx.compose.ui.geometry.Size(ix1 - ix0, t))
        drawRect(Brush.verticalGradient(*arrets, startY = iy1, endY = iy1 + t), Offset(ix0, iy1), androidx.compose.ui.geometry.Size(ix1 - ix0, t))
    }
    if (iy1 > iy0) {
        drawRect(Brush.horizontalGradient(*arrets, startX = ix0, endX = ix0 - t), Offset(ix0 - t, iy0), androidx.compose.ui.geometry.Size(t, iy1 - iy0))
        drawRect(Brush.horizontalGradient(*arrets, startX = ix1, endX = ix1 + t), Offset(ix1, iy0), androidx.compose.ui.geometry.Size(t, iy1 - iy0))
    }
    for ((cx, gx) in listOf(ix0 to ix0 - t, ix1 to ix1)) for ((cy, gy) in listOf(iy0 to iy0 - t, iy1 to iy1))
        drawRect(Brush.radialGradient(*arrets, center = Offset(cx, cy), radius = t), Offset(gx, gy), androidx.compose.ui.geometry.Size(t, t))
}

/**
 * Une ombre CSS (« dx dy flou étalement couleur ») dessinée sans flou, par la méthode du socle (des dégradés sur une
 * cloche de Gauss d'écart-type flou / 2). À poser avant le fond ; elle déborde de la pièce. [force] : ce qu'il en reste (sous le doigt, rien).
 */
internal fun Modifier.ombre(couleur: Color, dy: Dp, flou: Dp, etale: Dp, rayon: Dp, dx: Dp = 0.dp, force: () -> Float = { 1f }): Modifier = drawBehind {
    val f = force(); if (f <= 0f) return@drawBehind
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    ombrePortee(if (f == 1f) couleur else couleur.copy(alpha = couleur.alpha * f), dx.toPx(), dy.toPx(), flou.toPx(), r, retrait = -etale.toPx())
}

/**
 * Une carte dont l'état s'allume SANS devenir du verre (croquis 175 : `.sonne`, `.a-vig`) : en relief, un fond presque
 * noir ([work.igor.theme.Teintes.sombre]), le halo de la couleur parti du coin haut gauche (de [fort] à 3 % à [arret] du rayon, ellipse de
 * [rx] × [ry] fois la carte) et un filet net de 1 dp. Ni reflet ni lueur autour.
 */
internal fun Modifier.carteAllumee(rayon: Dp, couleur: Color, fort: Float, bord: Float, rx: Float, ry: Float, arret: Float): Modifier =
    verre(rayon).drawBehind {
        drawRect(work.igor.theme.Teintes.sombre)
        val w = size.width * rx
        scale(1f, (size.height * ry) / w, Offset.Zero) {
            drawRect(Brush.radialGradient(0f to couleur.copy(alpha = fort), arret to couleur.copy(alpha = 0.03f), 1f to couleur.copy(alpha = 0.03f), center = Offset.Zero, radius = w),
                size = androidx.compose.ui.geometry.Size(size.width, size.height * w / (size.height * ry)))
        }
    }.border(1.dp, couleur.copy(alpha = bord), RoundedCornerShape(rayon))

/** La carte d'un réveil qui sonne (`.sonne`) et celle d'une vigilance (`.a-vig`). */
internal fun Modifier.carteSonne(rayon: Dp, couleur: Color): Modifier = carteAllumee(rayon, couleur, 0.26f, 0.6f, 1.2f, 1.4f, 0.60f)
internal fun Modifier.carteVigilance(rayon: Dp, couleur: Color): Modifier = carteAllumee(rayon, couleur, 0.22f, 0.45f, 1.4f, 1.6f, 0.62f)

/**
 * Un bouton choisi (`.bt.on`) : il garde le relief du bouton, mais son fond est un aplat de la couleur à 20 % posé sur
 * ce qui est derrière lui ([dessous]), avec un filet à 50 %. Ce n'est pas du verre.
 */
internal fun Modifier.boutonChoisi(rayon: Dp, couleur: Color, dessous: Color): Modifier =
    verre(rayon).background(dessous).background(couleur.copy(alpha = 0.20f)).border(1.dp, couleur.copy(alpha = 0.5f), RoundedCornerShape(rayon))

/**
 * L'ombre intérieure d'une gorge (`--gorge` : 4 4 9 sombre, −3 −3 7 clair), posée PAR-DESSUS un fond qui n'est pas celui
 * du creux (le rail de la chaleur, en dégradé). [retrait] : le filet transparent du croquis (1 px), où le fond reste à nu.
 * [fine] : `--gorge-fine` (1 1 2 noir 70 %, −1 −1 1 clair), pour les rails de quelques dp.
 */
internal fun Modifier.gorge(rayon: Dp, retrait: Dp = 0.dp, fine: Boolean = false): Modifier = drawWithContent {
    drawContent()
    dessineGorge(rayon, retrait, fine)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.dessineGorge(rayon: Dp, retrait: Dp, fine: Boolean) {
    val p = retrait.toPx()
    val w = size.width - 2 * p
    val h = size.height - 2 * p
    if (w <= 0f || h <= 0f) return
    val r = (rayon.toPx() - p).coerceIn(0f, minOf(w, h) / 2)
    val dedansLaPiece = androidx.compose.ui.graphics.Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(p, p, p + w, p + h, androidx.compose.ui.geometry.CornerRadius(r)))
    }
    clipPath(dedansLaPiece) {
        fun dedans(c: Color, decalage: Float, flou: Float) {
            val n = if (fine) 3 else nombreDePaliers(flou, c.alpha)
            val part = c.copy(alpha = c.alpha / n)
            val e = maxOf(w, h)
            for (q in work.igor.commun.theme.ThemeIgor.paliersCloche(n)) {
                val g = flou / 2 * q.toFloat()
                val l = w + 2 * g; val hh = h + 2 * g
                if (l > 0f && hh > 0f) drawRoundRect(part, Offset(p + decalage - g - e / 2, p + decalage - g - e / 2), androidx.compose.ui.geometry.Size(l + e, hh + e),
                    androidx.compose.ui.geometry.CornerRadius((r + g).coerceAtLeast(0f) + e / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(e))
            }
        }
        if (fine) {
            dedans(Color(0xB3000000), 1.dp.toPx(), 2.dp.toPx())
            dedans(Matiere.Igor.lumiere, -1.dp.toPx(), 1.dp.toPx())
        } else {
            dedans(Color(work.igor.commun.theme.ThemeIgor.OMBRE), 4.dp.toPx(), 9.dp.toPx())
            dedans(Matiere.Igor.lumiere, -3.dp.toPx(), 7.dp.toPx())
        }
    }
}

/**
 * La bille d'un interrupteur (croquis 175, `.inter::after`) : un disque uni (ambre en marche, #77726A à l'arrêt) et son
 * ombre portée vers le bas (0 4 px 10 px, noir à 40 %), en cloche.
 */
internal fun Modifier.bille(couleur: Color, attenue: Boolean = false): Modifier = drawBehind {
    val r = size.minDimension / 2
    ombrePortee(Color.Black.copy(alpha = 0.40f), 0f, 4.dp.toPx(), 10.dp.toPx(), r)
    drawCircle(couleur, r, alpha = if (attenue) 0.45f else 1f)
}

/** Le rail d'une jauge fine (12 dp de haut au plus) : le fond du creux et son ombre fine (`--gorge-fine`), SOUS son contenu : le plein posé dedans reste un aplat. */
internal fun Modifier.rail(rayon: Dp): Modifier = clip(RoundedCornerShape(rayon)).background(Matiere.Igor.creux).drawBehind { dessineGorge(rayon, 0.dp, true) }
