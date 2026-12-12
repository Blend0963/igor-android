package work.igor.voiture.ecrans.route

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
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
import androidx.compose.ui.graphics.drawscope.scale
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
import work.igor.commun.guidage.CodeVoies
import work.igor.fleches.peinsVoies
import work.igor.voiture.guidage.VueJonction
import kotlin.math.max
import kotlin.math.min

/*
 * La vue de jonction (croquis 68, écrans 4a et 4b ; junction-view.js de l'original, thème « nuit ») : la route vue
 * depuis la voiture, en perspective, dessinée depuis la géométrie de `JonctionModele` (mêmes modèles, même caméra,
 * mêmes panneaux), repeinte aux couleurs d'Igor (sol charbon, route cyan). Par-dessus : les panneaux de l'autoroute
 * (numéro de sortie, écussons, lieux, flèche ; celui à prendre liseré de la couleur du tronçon, croquis 106) et la barre du bas (voies, distance,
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
    val texte = Color(0xFFECE7DE)
    val sourd = Color(0xFF9A948A)
    val barre = Color(0xF01B1A18)
    val barreBord = Color(0xFF2C2A27)
    val panneau = Color(0xFF1D4B9B)
    /** La voiture du plan de dessus : le rouge du repère du téléphone. */
    val voiture = Couleurs.rouge
}

/**
 * La vue de jonction, sur toute la place donnée. Deux caméras du même dessin (croquis 88) : la perspective (sorties,
 * fourches, échangeurs, présélection) et le plan vu de dessus (ronds-points, carrefours compliqués : [VueJonction.dessus]),
 * où la voiture est posée sur le tracé par la distance de la trame et les sorties du rond-point sont numérotées.
 */
@Composable
fun CadreJonction(vue: VueJonction, modifier: Modifier = Modifier, route: Color = CouleursRoute.arrivee) {
    val mesure = rememberTextMeasurer()
    val dit = listOf(vue.distance, vue.mot).filter { it.isNotEmpty() }.joinToString(" · ")
    // Le dessin ne change qu'avec le modèle et le rapport de l'écran : calculé une fois (la caméra se cherche par pas).
    val memo = remember(vue.modele) { arrayOfNulls<Pair<Double, DessinJonction>>(1) }
    val dessus = vue.dessus
    // Vu de dessus, les routes filent hors du cadre : le dessin est borné au milieu.
    Canvas(modifier.fillMaxSize().then(if (dessus) Modifier.clipToBounds() else Modifier).semantics { contentDescription = "jonction · $dit" }) {
        val w = size.width
        val h = size.height
        drawRect(Nuit.sol)
        val m = vue.modele
        if (m != null) {
            val aspect = (w / h).toDouble()
            val d = memo[0]?.takeIf { it.first == aspect }?.second
                ?: (if (dessus) JonctionModele.dessinDessus(m, aspect) else JonctionModele.dessin(m, aspect)).also { memo[0] = aspect to it }
            dessine(d, route)
            if (dessus) {
                sorties(d, mesure, route)
                voiture(JonctionModele.voitureDessus(m, aspect, vue.metres))
            }
        }
        // Au loin, la route se fond dans le sol (pas d'horizon) ; vu de dessus, il n'y a pas de loin.
        if (!dessus) drawRect(Brush.verticalGradient(0f to Nuit.sol, 0.22f to Nuit.sol.copy(alpha = 0f)))
        panneaux(vue.panneaux, mesure, route)
        barre(vue, mesure, route)
    }
}

/**
 * Quand la jonction suivante arrive (à moins de 300 m), la vue passe directement de l'une à l'autre, en fondu de
 * 200 ms (croquis 88) ; la distance qui change ne fait pas de fondu.
 */
@Composable
fun CadreJonctionEnchaine(vue: VueJonction, modifier: Modifier = Modifier, route: Color = CouleursRoute.arrivee) {
    val derniers = remember { mutableMapOf<Any?, VueJonction>() }
    val cle: Any? = vue.nom to vue.modele
    // La vue qui s'en va (pour le fondu) et celle qui vient : rien de plus n'est gardé.
    if (cle !in derniers && derniers.isNotEmpty()) { val avant = derniers.keys.last(); derniers.keys.retainAll { it == avant } }
    derniers[cle] = vue
    Crossfade(cle, modifier, animationSpec = tween(200), label = "jonction") { k -> CadreJonction(derniers[k] ?: vue, Modifier.fillMaxSize(), route) }
}

/** Plan de dessus d'un rond-point : le numéro de chaque sortie, en gris ; celle à prendre dans une pastille de la couleur du tronçon. */
private fun DrawScope.sorties(d: DessinJonction, mesure: TextMeasurer, route: Color) {
    val k = density
    val r = 11f * k
    d.sorties.forEach { (p, n) ->
        val c = Offset(p.x.toFloat() * size.width, p.y.toFloat() * size.height)
        if (c.x < r || c.y < r || c.x > size.width - r || c.y > size.height - r) return@forEach
        val prise = n == d.rang
        drawCircle(if (prise) route else Nuit.chaussee, if (prise) r * 1.25f else r, c)
        if (!prise) drawCircle(Nuit.bord, r, c, style = Stroke(1.2f * k))
        texteCentre(mesure, "$n", c.x, c.y + (if (prise) 5.5f else 4.5f) * k, if (prise) 15f else 12f, if (prise) Nuit.sol else Nuit.sourd, FontWeight.Bold)
    }
}

/** La voiture vue de dessus : la flèche rouge liserée du téléphone (croquis 60), tournée dans le sens du tracé. */
private fun DrawScope.voiture(v: Pair<Pt2, Double>) {
    val (p, cap) = v
    val k = density
    val c = Offset(p.x.toFloat() * size.width, p.y.toFloat() * size.height)
    val fleche = Path().apply { moveTo(0f, -13f * k); lineTo(9f * k, 9f * k); lineTo(0f, 4f * k); lineTo(-9f * k, 9f * k); close() }
    rotate(cap.toFloat(), pivot = c) {
        translate(c.x, c.y) {
            drawPath(fleche, Nuit.voiture)
            drawPath(fleche, Nuit.texte, style = Stroke(2f * k, join = StrokeJoin.Round))
        }
    }
}

private fun DrawScope.chemin(p: Polygone, ferme: Boolean = true): Path = Path().apply {
    p.points.forEachIndexed { i, q -> if (i == 0) moveTo(q.x.toFloat() * size.width, q.y.toFloat() * size.height) else lineTo(q.x.toFloat() * size.width, q.y.toFloat() * size.height) }
    if (ferme) close()
}

private fun DrawScope.ligne(pts: List<Pt2>): Path = chemin(Polygone(pts), ferme = false)

/** Le dessin de la route : bords, chaussées, îlot, tirets, cabines, portique, halo, tracé (l'ordre de l'original). */
private fun DrawScope.dessine(d: DessinJonction, route: Color) {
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
        drawPath(halo, route.copy(alpha = 0.12f), style = Stroke(w / 55f, join = StrokeJoin.Round))
        drawPath(halo, route.copy(alpha = 0.22f))
    }
    if (d.trace.points.size >= 3) drawPath(chemin(d.trace), route.copy(alpha = 0.92f))
}

/** Le fond et l'encre d'un écusson : vert (E), jaune (D), rouge (A, N…). */
private fun ecusson(n: String): Pair<Color, Color> = couleursEcusson(n)

/** Les panneaux de l'autoroute, centrés en haut (mesures de l'original, en dp). */
private fun DrawScope.panneaux(liste: List<PanneauJonction>, mesure: TextMeasurer, route: Color) {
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
            if (g.actif) route else Color.White.copy(alpha = 0.85f * opacite), Offset(x * k, y0 * k), Size(sw * k, hh * k), CornerRadius(5 * k),
            style = Stroke((if (g.actif) 3f else 1.5f) * k),
        )
        var rx = x + 10f
        val ry = y0 + 8f
        if (g.sortie.isNotEmpty()) {
            drawRoundRect(Color.White, Offset(rx * k, ry * k), Size(fs * 2.3f * k, fs * 1.15f * k), CornerRadius(2 * k))
            // La petite flèche de sortie, du côté de la sortie (↖ à gauche, ↗ à droite), puis le numéro.
            val sx = if (g.fleche < 0) -1f else 1f
            val ox = if (g.fleche < 0) rx + fs * 0.8f else rx + fs * 0.3f
            val f = Path().apply {
                moveTo(ox * k, (ry + fs * 0.9f) * k); relativeLineTo(sx * fs * 0.5f * k, -fs * 0.55f * k)
                relativeMoveTo(-sx * fs * 0.3f * k, 0f); relativeLineTo(sx * fs * 0.3f * k, 0f); relativeLineTo(0f, fs * 0.3f * k)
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
private fun DrawScope.barre(vue: VueJonction, mesure: TextMeasurer, route: Color) {
    val k = density
    val wd = size.width / k
    val hd = size.height / k
    val bh = min(62f, max(46f, hd * 0.15f))
    val by = hd - bh - 8f
    val bw = min(wd - 16f, wd * 0.74f)
    val bx0 = (wd - bw) / 2
    drawRoundRect(Nuit.barre, Offset(bx0 * k, by * k), Size(bw * k, bh * k), CornerRadius(6 * k))
    drawRoundRect(Nuit.barreBord, Offset(bx0 * k, by * k), Size(bw * k, bh * k), CornerRadius(6 * k), style = Stroke(1f * k))
    val lx = bx0 + 10f
    // Les voies (croquis 78) : la barre de la famille d'Igor dans 46 % de la barre du bas, toutes les voies du code,
    // jamais coupées (au-delà de la place : les conseillées ± 1 et des compteurs).
    val bv = CodeVoies.barre(vue.voies, (bw * PART_VOIES).toDouble())
    if (vue.voies.isNotEmpty()) {
        val echelle = min(1f, (bh - 6f) / bv.hauteur.toFloat())
        val hv = bv.hauteur.toFloat() * echelle
        scale(echelle, echelle, pivot = Offset(lx * k, (by + (bh - hv) / 2) * k)) { peinsVoies(bv, lx * k, (by + (bh - hv) / 2) * k, route, mesure, Barlow) }
    }
    val tx = if (vue.voies.isNotEmpty()) lx + bv.largeur.toFloat() * min(1f, (bh - 6f) / bv.hauteur.toFloat()) + 18f else bx0 + 16f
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

/** La part de la barre du bas donnée aux voies. */
internal const val PART_VOIES = 0.46f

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
