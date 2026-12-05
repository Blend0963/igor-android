package work.igor.voiture.ecrans.route

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.guidage.DessinJonction
import work.igor.voiture.guidage.JonctionModele
import work.igor.voiture.guidage.PanneauJonction
import work.igor.voiture.guidage.Polygone
import work.igor.voiture.guidage.Pt2
import work.igor.voiture.guidage.VoieFleche
import work.igor.voiture.guidage.VueJonction
import kotlin.math.max
import kotlin.math.min

/*
 * La vue de jonction (croquis 68, écrans 4a et 4b ; junction-view.js de l'original, thème « nuit ») : la route vue
 * depuis la voiture, en perspective, dessinée depuis la géométrie de `JonctionModele` (mêmes modèles, même caméra,
 * mêmes panneaux), repeinte aux couleurs d'Igor (sol charbon, route cyan). Par-dessus : les panneaux de l'autoroute
 * (numéro de sortie, écussons, lieux, flèche ; celui à prendre liseré de cyan) et la barre du bas (voies, distance,
 * « SORTIE 17 · ÉVREUX »). Aucun geste.
 *
 * Montage (assembleur) : tout le milieu, sans titre ni frise, quand `VueMilieu.vue(…).milieu` est `Milieu.Jonction`
 * (`CadreJonction(milieu.vue)`). Les mesures suivent celles de l'original, en dp de la planche.
 */

/** Les couleurs du thème « nuit » de l'original, repeintes comme le croquis (REPEINT de fabriquer.mjs). */
private object Nuit {
    val sol = Color(0xFF131211)
    val chaussee = Color(0xFF2B2925)
    val bord = Color(0xFF3E3831)
    val tiret = Color(0xFF6B665E)
    val ilot = Color(0xFF1B1A18)
    val route = Couleurs.cyan
    val texte = Color(0xFFECE7DE)
    val sourd = Color(0xFF9A948A)
    val barre = Color(0xF01B1A18)
    val barreBord = Color(0xFF2C2A27)
    val panneau = Color(0xFF1D4B9B)
}

/** La vue de jonction, sur toute la place donnée. */
@Composable
fun CadreJonction(vue: VueJonction, modifier: Modifier = Modifier) {
    val mesure = rememberTextMeasurer()
    val dit = listOf(vue.distance, vue.mot).filter { it.isNotEmpty() }.joinToString(" · ")
    Canvas(modifier.fillMaxSize().semantics { contentDescription = "jonction · $dit" }) {
        val w = size.width
        val h = size.height
        drawRect(Nuit.sol)
        val m = vue.modele
        if (m != null) dessine(JonctionModele.dessin(m, (w / h).toDouble()))
        // Au loin, la route se fond dans le sol (pas d'horizon).
        drawRect(Brush.verticalGradient(0f to Nuit.sol, 0.22f to Nuit.sol.copy(alpha = 0f)))
        panneaux(vue.panneaux, mesure)
        barre(vue, mesure)
    }
}

private fun DrawScope.chemin(p: Polygone, ferme: Boolean = true): Path = Path().apply {
    p.points.forEachIndexed { i, q -> if (i == 0) moveTo(q.x.toFloat() * size.width, q.y.toFloat() * size.height) else lineTo(q.x.toFloat() * size.width, q.y.toFloat() * size.height) }
    if (ferme) close()
}

private fun DrawScope.ligne(pts: List<Pt2>): Path = chemin(Polygone(pts), ferme = false)

/** Le dessin de la route : bords, chaussées, îlot, tirets, cabines, portique, halo, tracé (l'ordre de l'original). */
private fun DrawScope.dessine(d: DessinJonction) {
    val w = size.width
    d.bords.forEach { drawPath(chemin(it), Nuit.bord) }
    d.chaussees.forEach { drawPath(chemin(it), Nuit.chaussee) }
    d.ilot?.let { drawPath(chemin(it), Nuit.ilot); drawPath(chemin(it), Nuit.bord, style = Stroke(1.5f * density)) }
    val tirets = PathEffect.dashPathEffect(floatArrayOf(w / 90f, w / 45f))
    d.tirets.forEach { drawPath(ligne(it), Nuit.tiret.copy(alpha = 0.8f), style = Stroke(w / 600f, pathEffect = tirets)) }
    d.cabines.forEach { drawPath(chemin(it), Nuit.bord) }
    d.portique?.let { drawPath(chemin(it), Nuit.sourd.copy(alpha = 0.6f)) }
    // Le halo (flou dans l'original) : un liseré large et transparent, puis le ruban plus clair.
    if (d.halo.points.size >= 3) {
        val halo = chemin(d.halo)
        drawPath(halo, Nuit.route.copy(alpha = 0.12f), style = Stroke(w / 55f, join = StrokeJoin.Round))
        drawPath(halo, Nuit.route.copy(alpha = 0.22f))
    }
    if (d.trace.points.size >= 3) drawPath(chemin(d.trace), Nuit.route.copy(alpha = 0.92f))
}

/** Le fond et l'encre d'un écusson : vert (E), jaune (D), rouge (A, N…). */
private fun ecusson(n: String): Pair<Color, Color> = couleursEcusson(n)

/** Les panneaux de l'autoroute, centrés en haut (mesures de l'original, en dp). */
private fun DrawScope.panneaux(liste: List<PanneauJonction>, mesure: TextMeasurer) {
    if (liste.isEmpty()) return
    val k = density
    val wd = size.width / k
    val hd = size.height / k
    val fs = min(17f, max(12f, hd * 0.042f))
    val sw = min(wd * 0.36f, fs * 17f)
    val gap = 10f
    val tot = liste.size * sw + (liste.size - 1) * gap
    val x0 = (wd - tot) / 2
    val y0 = min(hd * 0.04f, 22f)
    liste.forEachIndexed { n, g ->
        val x = x0 + n * (sw + gap)
        val hh = fs * 1.5f + fs * 1.25f * g.textes.size + 12f
        val opacite = if (g.actif) 1f else 0.55f
        drawRoundRect(Nuit.panneau.copy(alpha = opacite), Offset(x * k, y0 * k), Size(sw * k, hh * k), CornerRadius(5 * k))
        drawRoundRect(
            if (g.actif) Nuit.route else Color.White.copy(alpha = 0.85f * opacite), Offset(x * k, y0 * k), Size(sw * k, hh * k), CornerRadius(5 * k),
            style = Stroke((if (g.actif) 3f else 1.5f) * k),
        )
        var rx = x + 10f
        val ry = y0 + 8f
        if (g.sortie.isNotEmpty()) {
            drawRoundRect(Color.White, Offset(rx * k, ry * k), Size(fs * 2.3f * k, fs * 1.15f * k), CornerRadius(2 * k))
            // La petite flèche de sortie, puis le numéro.
            val f = Path().apply {
                moveTo((rx + fs * 0.3f) * k, (ry + fs * 0.9f) * k); relativeLineTo(fs * 0.5f * k, -fs * 0.55f * k)
                relativeMoveTo(-fs * 0.3f * k, 0f); relativeLineTo(fs * 0.3f * k, 0f); relativeLineTo(0f, fs * 0.3f * k)
            }
            drawPath(f, Color(0xFF111111), style = Stroke(2f * k))
            texteCentre(mesure, g.sortie, (rx + fs * 1.15f + fs * 0.3f) * k, (ry + fs * 0.93f) * k, fs * 0.9f, Color(0xFF111111), FontWeight.Bold)
            rx += fs * 2.5f
        }
        for (rf in g.numeros) {
            val (fond, encre) = ecusson(rf)
            val lw = fs * (0.6f + 0.55f * rf.length)
            drawRoundRect(fond, Offset(rx * k, ry * k), Size(lw * k, fs * 1.15f * k), CornerRadius(2 * k))
            texteCentre(mesure, rf, (rx + lw / 2) * k, (ry + fs * 0.93f) * k, fs * 0.9f, encre, FontWeight.Bold)
            rx += lw + 5f
        }
        g.textes.forEachIndexed { i, t ->
            texteGauche(mesure, t, (x + 10f) * k, (y0 + 8f + fs * 1.15f + fs * 1.2f * (i + 1)) * k, fs * 1.05f, Color.White.copy(alpha = if (g.actif) 1f else 0.8f), (sw - 20f) * k)
        }
        val ax = x + sw - 18f
        val ay = y0 + hh - 12f
        val sd = g.fleche.toFloat()
        val fl = Path().apply {
            if (sd != 0f) {
                moveTo((ax - 5 * sd) * k, ay * k); relativeLineTo(10 * sd * k, -12 * k)
                relativeMoveTo(-6 * sd * k, 0f); relativeLineTo(6 * sd * k, 0f); relativeLineTo(0f, 6 * k)
            } else {
                moveTo(ax * k, (ay - 13) * k); relativeLineTo(0f, 12 * k)
                relativeMoveTo(-5 * k, -5 * k); relativeLineTo(5 * k, 5 * k); relativeLineTo(5 * k, -5 * k)
            }
        }
        drawPath(fl, Color.White, style = Stroke(2.6f * k, cap = StrokeCap.Round))
    }
}

/** La barre du bas : les voies (quand on les connaît), la distance, une ligne de mots. */
private fun DrawScope.barre(vue: VueJonction, mesure: TextMeasurer) {
    val k = density
    val wd = size.width / k
    val hd = size.height / k
    val bh = min(62f, max(46f, hd * 0.15f))
    val by = hd - bh - 8f
    val bw = min(wd - 16f, wd * 0.74f)
    val bx0 = (wd - bw) / 2
    drawRoundRect(Nuit.barre, Offset(bx0 * k, by * k), Size(bw * k, bh * k), CornerRadius(6 * k))
    drawRoundRect(Nuit.barreBord, Offset(bx0 * k, by * k), Size(bw * k, bh * k), CornerRadius(6 * k), style = Stroke(1f * k))
    val lx = bx0 + 14f
    val ah = bh * 0.56f
    val ay2 = by + (bh - ah) / 2
    vue.voies.take(8).forEachIndexed { i, l -> fleche(l, lx + i * ah * 0.55f + ah * 0.2f, ay2, ah) }
    val tx = if (vue.voies.isNotEmpty()) lx + min(8, vue.voies.size) * ah * 0.55f + 22f else bx0 + 16f
    val (chiffre, unite) = coupeDistance(vue.distance)
    val dist = buildAnnotatedString {
        withStyle(SpanStyle(fontSize = (bh * 0.55f).sp, color = Nuit.texte, fontWeight = FontWeight.Light)) { append(chiffre) }
        if (unite.isNotEmpty()) withStyle(SpanStyle(fontSize = (bh * 0.24f).sp, color = Nuit.sourd)) { append(" $unite") }
    }
    val m = mesure.measure(dist, TextStyle(fontFamily = Barlow), softWrap = false, maxLines = 1)
    drawText(m, topLeft = Offset(tx * k, (by + bh * 0.68f) * k - m.firstBaseline))
    if (vue.mot.isNotEmpty()) {
        val mot = mesure.measure(
            vue.mot.uppercase(), TextStyle(fontFamily = Barlow, fontSize = (bh * 0.22f).sp, color = Nuit.sourd, letterSpacing = 2.sp),
            softWrap = false, maxLines = 1,
        )
        val droite = (bx0 + bw - 14f) * k
        val gauche = max(droite - mot.size.width, tx * k + m.size.width + 12 * k)
        if (gauche + mot.size.width <= droite + 0.5f) drawText(mot, topLeft = Offset(gauche, (by + bh * 0.6f) * k - mot.firstBaseline))
    }
}

/** Une flèche de voie (l'original : une tige qui se courbe vers son sens, une pointe) ; le demi-tour en U. */
private fun DrawScope.fleche(l: VoieFleche, x: Float, ay2: Float, ah: Float) {
    val k = density
    val c = if (l.prendre) Nuit.route else Nuit.sourd
    val trait = Stroke(ah * 0.11f * k, cap = StrokeCap.Round)
    if (l.sens == JonctionModele.DEMI_TOUR) {
        val g = x - ah * 0.36f
        val p = Path().apply {
            moveTo(x * k, (ay2 + ah) * k); lineTo(x * k, (ay2 + ah * 0.35f) * k)
            quadraticTo(x * k, (ay2 + ah * 0.05f) * k, ((x + g) / 2) * k, (ay2 + ah * 0.05f) * k)
            quadraticTo(g * k, (ay2 + ah * 0.05f) * k, g * k, (ay2 + ah * 0.35f) * k); lineTo(g * k, (ay2 + ah * 0.62f) * k)
        }
        drawPath(p, c, style = trait)
        val t = Path().apply {
            moveTo((g - ah * 0.14f) * k, (ay2 + ah * 0.6f) * k); lineTo(g * k, (ay2 + ah * 0.8f) * k); lineTo((g + ah * 0.14f) * k, (ay2 + ah * 0.6f) * k); close()
        }
        drawPath(t, c)
        return
    }
    val bend = l.sens * ah * 0.24f
    val p = Path().apply {
        moveTo(x * k, (ay2 + ah) * k); lineTo(x * k, (ay2 + ah * 0.45f) * k)
        quadraticTo(x * k, (ay2 + ah * 0.18f) * k, (x + bend) * k, (ay2 + ah * 0.14f) * k)
    }
    drawPath(p, c, style = trait)
    val t = Path().apply {
        moveTo((x + bend - ah * 0.14f) * k, (ay2 + ah * 0.2f) * k); lineTo((x + bend) * k, ay2 * k); lineTo((x + bend + ah * 0.14f) * k, (ay2 + ah * 0.2f) * k); close()
    }
    drawPath(t, c)
}

private fun DrawScope.texteCentre(mesure: TextMeasurer, t: String, cx: Float, base: Float, taille: Float, couleur: Color, poids: FontWeight) {
    val m = mesure.measure(t, TextStyle(fontFamily = Barlow, fontSize = taille.sp, color = couleur, fontWeight = poids), softWrap = false, maxLines = 1)
    drawText(m, topLeft = Offset(cx - m.size.width / 2f, base - m.firstBaseline))
}

private fun DrawScope.texteGauche(mesure: TextMeasurer, t: String, x: Float, base: Float, taille: Float, couleur: Color, largeur: Float) {
    val m = mesure.measure(
        t, TextStyle(fontFamily = Barlow, fontSize = taille.sp, color = couleur), softWrap = false, maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, constraints = androidx.compose.ui.unit.Constraints(maxWidth = largeur.toInt().coerceAtLeast(1)),
    )
    drawText(m, topLeft = Offset(x, base - m.firstBaseline))
}
