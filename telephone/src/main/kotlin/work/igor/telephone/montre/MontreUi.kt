package work.igor.telephone.montre

import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.offset
import work.igor.telephone.coeur.rail
import work.igor.theme.creux
import work.igor.theme.pastilleGlissante
import work.igor.theme.verre
import java.util.Locale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.em
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.Arret
import work.igor.commun.montre.Coloration
import work.igor.commun.montre.ModeCouleur
import work.igor.commun.montre.PointTrace
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.TypePhase
import work.igor.telephone.Eye
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.txt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/*
 * La charte des pages Santé et Sport (croquis 84) : celle des pages du cœur (fond #131211, cartes #1b1a18, Barlow),
 * le rouge de l'œil pour le cœur, et du froid au chaud (Coloration) pour l'effort et les tracés. Les phases du sommeil :
 * violet (profond), bleu (léger), cyan (paradoxal), ambre (éveillé).
 */

internal fun couleur(c: Long) = Color(c)
internal val violet = IgorColors.violet
internal val bleu = IgorColors.bleu
internal val vertSante = IgorColors.vert

internal fun couleurPhase(t: TypePhase): Color = when (t) {
    TypePhase.Profond -> violet
    TypePhase.Leger -> bleu
    TypePhase.Paradoxal -> IgorColors.cyan
    TypePhase.Eveil -> IgorColors.ambre
}

internal fun nomPhase(t: TypePhase): String = when (t) {
    TypePhase.Profond -> "profond"
    TypePhase.Leger -> "léger"
    TypePhase.Paradoxal -> "paradoxal"
    TypePhase.Eveil -> "éveillé"
}

/** Un chevron au trait (retour, suite), dans un carré de côté [taille] ; [gauche] : il pointe vers la gauche. */
@Composable
internal fun Chevron(couleur: Color, taille: Dp = 18.dp, gauche: Boolean = false, modifier: Modifier = Modifier) {
    Canvas(modifier.size(taille)) {
        val a = size.width * (if (gauche) 0.62f else 0.38f); val b = size.width * (if (gauche) 0.34f else 0.66f)
        val p = Path().apply { moveTo(a, size.height * 0.2f); lineTo(b, size.height / 2); lineTo(a, size.height * 0.8f) }
        drawPath(p, couleur, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** La montre au trait (un cadran, deux bracelets), à la place du caractère « ⌚ ». */
@Composable
private fun MontreAuTrait(couleur: Color, taille: Dp = 16.dp) {
    Canvas(Modifier.size(taille)) {
        val e = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val u = size.width / 24f
        drawCircle(couleur, 5f * u, Offset(12f * u, 12f * u), style = e)
        drawPath(Path().apply {
            moveTo(9.3f * u, 7.8f * u); lineTo(10f * u, 3.5f * u); lineTo(14f * u, 3.5f * u); lineTo(14.7f * u, 7.8f * u)
            moveTo(9.3f * u, 16.2f * u); lineTo(10f * u, 20.5f * u); lineTo(14f * u, 20.5f * u); lineTo(14.7f * u, 16.2f * u)
            moveTo(12f * u, 10f * u); lineTo(12f * u, 12f * u); lineTo(13.5f * u, 13f * u)
        }, couleur, style = e)
    }
}

/** Le titre d'une page (« Santé », planche H : Barlow léger, 30) et, à droite, l'état de la montre. */
@Composable
internal fun TitrePage(titre: String, onRetour: (() -> Unit)?, droite: String? = null, droiteCouleur: Color = IgorColors.pale) {
    Row(Modifier.fillMaxWidth().padding(start = if (onRetour != null) 6.dp else 20.dp, end = 20.dp, top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onRetour != null) Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClickLabel = "Retour", onClick = onRetour), contentAlignment = Alignment.Center) {
            Chevron(IgorColors.pale, 22.dp, gauche = true)
        }
        Text(titre, style = txt.copy(fontSize = if (onRetour != null) 24.sp else 30.sp, fontWeight = FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        droite?.let {
            // « ⌚ Instinct 2 · 84 % » : la montre se dessine au trait.
            // (Croquis 175, planche H : l'état de la montre se pose 4 plus bas que le milieu du titre.)
            val bas = if (onRetour == null) 4.dp else 0.dp
            if (it.startsWith("⌚ ")) { Box(Modifier.offset(y = bas)) { MontreAuTrait(IgorColors.sourd) }; Spacer(Modifier.width(7.dp)) }
            Text(it.removePrefix("⌚ "), style = txt.copy(fontSize = 13.sp, color = droiteCouleur), maxLines = 1, modifier = Modifier.offset(y = bas))
        }
    }
}

/** L'étiquette d'une carte ou d'une section : capitales espacées (Barlow 500, 11). */
@Composable
internal fun EtiquetteSante(t: String, modifier: Modifier = Modifier, couleur: Color = IgorColors.pale) =
    Text(t.uppercase(Locale.FRANCE), style = txt.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = couleur, letterSpacing = 0.18.em), modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** Une tuile (planche H) : le verre aux coins de 22, une étiquette en capitales ; « › » à droite devient un chevron. */
@Composable
internal fun Tuile(titre: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, droite: String? = null, contenu: @Composable ColumnScope.() -> Unit) {
    Column(modifier.verre(22.dp)
        .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
        // (Croquis 175, `.carte` : 16 de marge et 1 de liseré en haut et en bas, 18 et 1 sur les côtés ; 8 sous l'étiquette.)
        .padding(horizontal = 19.dp, vertical = 17.dp)) {
        if (titre != null || droite != null) Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            EtiquetteSante(titre.orEmpty(), Modifier.weight(1f))
            droite?.let {
                val mot = it.removeSuffix("›").trim()
                if (mot.isNotEmpty()) Text(mot, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale))
                if (it.endsWith("›")) Box(Modifier.padding(start = if (mot.isNotEmpty()) 4.dp else 0.dp).size(15.dp), contentAlignment = Alignment.Center) { Chevron(IgorColors.sourd, 13.5.dp) }
            }
        }
        contenu()
    }
}

/** Un grand chiffre (Rubik léger) et son unité (« 68 bpm »). */
@Composable
internal fun Chiffre(valeur: String, unite: String? = null, taille: TextUnit = 34.sp, couleur: Color = IgorColors.texte, interligne: Float? = null) {
    val style = txt.copy(fontFamily = work.igor.theme.Lettres.rubik, fontSize = taille, fontWeight = FontWeight.Light, color = couleur, letterSpacing = (-0.02).em)
    // [interligne] (planche H, `.num`) : la hauteur de ligne du croquis (1, ou 0,9 pour le pouls), les chiffres tabulaires,
    // l'unité posée sur la même ligne de base, à 3 du chiffre.
    if (interligne != null) Row(verticalAlignment = Alignment.Bottom) {
        // (La hauteur de ligne ne serre pas une ligne seule : la boîte est fixée, le texte centré dedans déborde.)
        val h = taille.value * interligne
        Box(Modifier.height(h.dp), contentAlignment = Alignment.Center) {
            Text(valeur, style = style.copy(fontFeatureSettings = "tnum"), maxLines = 1, softWrap = false, modifier = Modifier.wrapContentHeight(unbounded = true))
        }
        unite?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(start = 2.5.dp, bottom = (taille.value * 0.16f - (taille.value * 1.185f - h) / 2).coerceAtLeast(0f).dp), maxLines = 1) }
    } else Row(verticalAlignment = Alignment.Bottom) {
        Text(valeur, style = style, maxLines = 1)
        unite?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(start = 4.dp, bottom = taille.value.dp * 0.16f), maxLines = 1) }
    }
}

/** Une petite ligne grise sous un chiffre. */
@Composable
internal fun Sous(t: String, couleur: Color = IgorColors.pale, lignes: Int = 2, modifier: Modifier = Modifier, taille: TextUnit = 13.sp) {
    Text(t, modifier = modifier, style = txt.copy(fontSize = taille, color = couleur), maxLines = lignes, overflow = TextOverflow.Ellipsis)
}

/** Les onglets d'une page (planche H) : neutres, coins de 22, une piste en creux (croquis 175, `.h-sa .h-seg`), l'onglet choisi simplement plus clair. */
@Composable
internal fun OngletsSante(titres: List<String>, choisi: Int, modifier: Modifier = Modifier, position: Float? = null, onChoix: (Int) -> Unit) {
    // Croquis 176 : la pastille glisse d'un choix à l'autre au fond du creux (220 ms), au lieu de sauter.
    Row(modifier.padding(horizontal = 20.dp).fillMaxWidth().creux(24.dp).padding(horizontal = 4.dp)
        .pastilleGlissante(choisi, titres.size, Color(0x1CFFFFFF), 19.dp, ecart = 2.dp, margeV = 5.dp, position = position), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        titres.forEachIndexed { i, t ->
            val oui = i == choisi
            Box(Modifier.weight(1f).height(48.dp).padding(vertical = 5.dp).clip(RoundedCornerShape(19.dp))
                .clickable(role = Role.Tab) { onChoix(i) }.semantics { selected = oui }, contentAlignment = Alignment.Center) {
                Text(t, style = txt.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (oui) IgorColors.texte else IgorColors.pale), maxLines = 1)
            }
        }
    }
}

/** Deux tuiles côte à côte. */
@Composable
internal fun Deux(gauche: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp), content = gauche)
}

/** Une phrase d'Igor : l'œil, puis le texte. */
@Composable
internal fun PhraseIgor(t: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().verre(16.dp).padding(14.dp), verticalAlignment = Alignment.Top) {
        Eye(22.dp)
        Spacer(Modifier.width(12.dp))
        Text(t, style = txt.copy(fontSize = 15.sp))
    }
}

/** Le cœur dessiné (deux lobes et une pointe), dans un carré de côté [taille]. */
internal fun DrawScope.coeur(taille: Size, couleur: Color, centre: Offset = Offset(size.width / 2, size.height / 2), trait: Float? = null) {
    val w = taille.width; val h = taille.height
    val x = centre.x - w / 2; val y = centre.y - h / 2
    val p = Path().apply {
        moveTo(x + w / 2, y + h * 0.95f)
        cubicTo(x - w * 0.05f, y + h * 0.55f, x + w * 0.02f, y + h * 0.02f, x + w * 0.28f, y + h * 0.05f)
        cubicTo(x + w * 0.40f, y + h * 0.06f, x + w * 0.47f, y + h * 0.14f, x + w / 2, y + h * 0.22f)
        cubicTo(x + w * 0.53f, y + h * 0.14f, x + w * 0.60f, y + h * 0.06f, x + w * 0.72f, y + h * 0.05f)
        cubicTo(x + w * 0.98f, y + h * 0.02f, x + w * 1.05f, y + h * 0.55f, x + w / 2, y + h * 0.95f)
        close()
    }
    if (trait != null) drawPath(p, couleur, style = Stroke(trait, cap = StrokeCap.Round, join = StrokeJoin.Round)) else drawPath(p, couleur)
}

/**
 * Le cœur qui bat au rythme reçu ([bpm], par la montre en direct) : il se contracte à chaque battement. Sans direct,
 * il reste immobile.
 */
@Composable
internal fun CoeurQuiBat(bpm: Int?, taille: Dp, modifier: Modifier = Modifier, halo: Boolean = false, auTrait: Boolean = false) {
    val periode = bpm?.takeIf { it in 30..220 }?.let { 60_000 / it } ?: 0
    val echelle = if (periode > 0) {
        val t = rememberInfiniteTransition(label = "coeur")
        val v by t.animateFloat(1f, 0.86f, infiniteRepeatable(tween(periode / 2, easing = LinearEasing), RepeatMode.Reverse), label = "battement")
        v
    } else 1f
    Canvas(modifier.size(taille)) {
        if (halo) {
            drawCircle(IgorColors.rouge.copy(alpha = 0.10f), radius = size.minDimension / 2)
            drawCircle(IgorColors.rouge.copy(alpha = 0.25f), radius = size.minDimension / 2 * 0.86f, style = Stroke(2f))
            drawCircle(IgorColors.rouge.copy(alpha = 0.18f), radius = size.minDimension / 2 * 0.70f, style = Stroke(2f))
        }
        scale(echelle) {
            val c = if (halo) size.minDimension * 0.52f else size.minDimension * 0.92f
            // [auTrait] (planche H) : le contour clair, sans rouge ; sinon le cœur plein de la page du direct.
            if (auTrait) coeur(Size(c * 0.842f, c * 0.732f), IgorColors.texte, Offset(size.width / 2, size.height / 2 + c * 0.027f), trait = 2.dp.toPx())
            else coeur(Size(c, c * 0.92f), IgorColors.rouge, Offset(size.width / 2, size.height / 2 + c * 0.04f))
        }
    }
}

/**
 * Une courbe (valeurs dans l'ordre, null : trou), mise à l'échelle de ses valeurs ; [remplir] sous la courbe ;
 * [curseur] (0 à 1) : un trait vertical pointillé.
 */
@Composable
internal fun Courbe(valeurs: List<Float?>, couleur: Color, modifier: Modifier, remplir: Boolean = false, curseur: Float? = null, inverse: Boolean = false, epaisseur: Dp = 1.6.dp, ecartMin: Float = 0f) {
    Canvas(modifier) {
        val ok = valeurs.filterNotNull()
        if (ok.size < 2) return@Canvas
        // Un écart minimal : une petite variation (une cadence régulière, l'oxygène stable) ne remplit pas la hauteur.
        val milieu = (ok.min() + ok.max()) / 2
        val demi = maxOf((ok.max() - ok.min()) / 2, ecartMin / 2)
        val bas = milieu - demi
        val ecart = (2 * demi).takeIf { it > 0f } ?: 1f
        val n = valeurs.size
        fun x(i: Int) = if (n <= 1) 0f else i * size.width / (n - 1)
        fun y(v: Float) = (if (inverse) (v - bas) / ecart else 1f - (v - bas) / ecart) * (size.height * 0.88f) + size.height * 0.06f
        val ligne = Path(); var ouvert = false
        val sous = Path(); var debut = 0f
        // La courbe est adoucie (planche H) : chaque point tire la ligne vers lui, sans angle.
        var avant = Offset.Zero
        fun finis() { if (ouvert) { ligne.lineTo(avant.x, avant.y); sous.lineTo(avant.x, avant.y) } }
        valeurs.forEachIndexed { i, v ->
            if (v == null) { finis(); ouvert = false; return@forEachIndexed }
            val o = Offset(x(i), y(v))
            if (!ouvert) { ligne.moveTo(o.x, o.y); if (sous.isEmpty) { sous.moveTo(o.x, size.height); debut = o.x }; sous.lineTo(o.x, o.y); ouvert = true }
            else {
                val m = Offset((avant.x + o.x) / 2, (avant.y + o.y) / 2)
                ligne.quadraticTo(avant.x, avant.y, m.x, m.y); sous.quadraticTo(avant.x, avant.y, m.x, m.y)
            }
            avant = o
        }
        finis()
        if (remplir) {
            val fin = valeurs.indexOfLast { it != null }
            sous.lineTo(x(fin), size.height); sous.lineTo(debut, size.height); sous.close()
            drawPath(sous, Brush.verticalGradient(listOf(couleur.copy(alpha = 0.20f), couleur.copy(alpha = 0f))))
        }
        drawPath(ligne, couleur, style = Stroke(epaisseur.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        curseur?.let { c ->
            val cx = c.coerceIn(0f, 1f) * size.width
            var yy = 0f
            while (yy < size.height) { drawLine(IgorColors.pale, Offset(cx, yy), Offset(cx, min(yy + 5f, size.height)), 1.5f); yy += 10f }
        }
    }
}

/** La nuit en marches (les phases, du profond en bas à l'éveil en haut), de [debut] à [fin]. */
@Composable
internal fun Hypnogramme(phases: List<Phase>, debut: Long, fin: Long, modifier: Modifier) {
    Canvas(modifier) {
        val l = (fin - debut).toFloat().takeIf { it > 0 } ?: return@Canvas
        // Croquis 175, planche H (dessin de 46 de haut) : l'éveil en trait de 17 tout en haut, puis les rangées à 6,4
        // (paradoxal), 20,8 (léger) et 35 (profond), hautes de 11.
        val u = size.height / 46f
        val haut = mapOf(TypePhase.Paradoxal to 6.4f, TypePhase.Leger to 20.8f, TypePhase.Profond to 35f)
        for (p in phases.sortedBy { it.debut }) {
            val x0 = (p.debut - debut) / l * size.width
            val x1 = max(x0 + 2f, (p.fin - debut) / l * size.width)
            val rayon = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx().coerceAtMost((x1 - x0) / 2))
            if (p.type == TypePhase.Eveil) drawRoundRect(couleurPhase(p.type), Offset(x0, 0f), Size(max(x1 - x0, 2.dp.toPx()), 17.2f * u), androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))
            else drawRoundRect(couleurPhase(p.type).copy(alpha = 0.85f), Offset(x0, haut.getValue(p.type) * u), Size(x1 - x0, 11f * u), rayon)
        }
    }
}

/** Des barres (valeurs ≥ 0) avec leurs étiquettes dessous ; [surligne] : l'indice mis en avant. */
@Composable
internal fun Barres(valeurs: List<Float>, etiquettes: List<String>, couleur: Color, modifier: Modifier, surligne: Int? = null, hauteur: Dp = 70.dp, ecart: Dp? = null) {
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(hauteur)) {
            val n = valeurs.size.takeIf { it > 0 } ?: return@Canvas
            val m = valeurs.maxOrNull()?.takeIf { it > 0 } ?: 1f
            // [ecart] (planche H, les sept nuits) : des barres d'un bord à l'autre, séparées de cet écart ; sinon 72 % du pas.
            val pas = if (ecart != null) (size.width + ecart.toPx()) / n else size.width / n
            val l = if (ecart != null) pas - ecart.toPx() else pas * 0.72f
            valeurs.forEachIndexed { i, v ->
                val x = if (ecart != null) i * pas else i * pas + (pas - l) / 2
                if (v <= 0f) { drawLine(IgorColors.trait, Offset(x, size.height - 1), Offset(x + l, size.height - 1), 2f); return@forEachIndexed }
                val h = max(4f, v / m * size.height)
                val c = if (surligne == null || surligne == i) couleur else couleur.copy(alpha = 0.28f)
                drawRoundRect(c, Offset(x, size.height - h), Size(l, h), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx().coerceAtMost(l / 2)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(ecart ?: 0.dp)) {
            etiquettes.forEachIndexed { i, it -> Text(it, style = txt.copy(fontSize = 11.sp, color = if (surligne == i) IgorColors.texte else IgorColors.sourd), modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1) }
        }
    }
}

/** Une barre de progression fine (énergie, objectif). */
@Composable
internal fun Jauge(fraction: Float, couleur: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).rail(2.dp)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(couleur))
    }
}

/** La barre des cinq couleurs, du froid au chaud, avec ses mots dessous (zones, pente…). */
@Composable
internal fun Legende(mots: List<String>, modifier: Modifier = Modifier, repere: Float? = null) {
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            drawRoundRect(Brush.horizontalGradient(Coloration.PALETTE.map(::Color)), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f))
            repere?.let { r -> drawCircle(IgorColors.texte, radius = size.height, center = Offset(r.coerceIn(0f, 1f) * size.width, size.height / 2)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
            mots.forEachIndexed { i, m ->
                Text(m, style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd), modifier = Modifier.weight(1f), maxLines = 1,
                    textAlign = when (i) { 0 -> androidx.compose.ui.text.style.TextAlign.Start; mots.size - 1 -> androidx.compose.ui.text.style.TextAlign.End; else -> androidx.compose.ui.text.style.TextAlign.Center })
            }
        }
    }
}

/** Les puces des modes de coloration. */
@Composable
internal fun PucesModes(actif: ModeCouleur, onChoix: (ModeCouleur) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ModeCouleur.entries.forEach { m ->
            val oui = m == actif
            Text(m.titre, style = txt.copy(fontSize = 13.sp, color = if (oui) IgorColors.cyan else IgorColors.pale),
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (oui) IgorColors.cyan.copy(alpha = 0.14f) else IgorColors.carte2)
                    .clickable(role = Role.Tab) { onChoix(m) }.padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}

/**
 * Le tracé d'une séance dessiné sans carte (repli quand Explorer n'est pas dans l'application, et miniatures) : la
 * ligne colorée selon [arrets] (ou d'une couleur unie), sur le fond d'Igor quadrillé ; [curseur] : le point qui
 * bouge (fraction de la ligne).
 */
@Composable
internal fun TraceDessinee(points: List<PointTrace>, arrets: List<Arret>, modifier: Modifier, curseur: Float? = null, epaisseur: Dp = 5.dp, quadrillage: Boolean = true, unie: Color = IgorColors.ambre) {
    Canvas(modifier) {
        if (quadrillage) {
            val pas = 28.dp.toPx()
            var x = 0f
            while (x < size.width) { drawLine(IgorColors.trait.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), 1f); x += pas }
            var y = 0f
            while (y < size.height) { drawLine(IgorColors.trait.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), 1f); y += pas }
        }
        if (points.size < 2) return@Canvas
        val lat0 = points.sumOf { it.lat } / points.size
        val k = cos(Math.toRadians(lat0))
        val xs = points.map { it.lon * k }; val ys = points.map { it.lat }
        val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
        val marge = epaisseur.toPx() * 2
        val ech = min((size.width - 2 * marge) / max(maxX - minX, 1e-9), (size.height - 2 * marge) / max(maxY - minY, 1e-9))
        val ox = (size.width - (maxX - minX) * ech) / 2; val oy = (size.height - (maxY - minY) * ech) / 2
        fun o(i: Int) = Offset((ox + (xs[i] - minX) * ech).toFloat(), (size.height - oy - (ys[i] - minY) * ech).toFloat())
        val w = epaisseur.toPx()
        for (i in 1 until points.size) {
            val c = if (arrets.isEmpty()) unie else couleur(Coloration.a(arrets, (points[i - 1].fraction + points[i].fraction) / 2))
            drawLine(c, o(i - 1), o(i), w, cap = StrokeCap.Round)
        }
        drawCircle(IgorColors.texte, radius = w * 0.9f, center = o(0))
        curseur?.let { f ->
            val i = points.indexOfFirst { it.fraction >= f }.let { if (it < 0) points.size - 1 else it }
            drawCircle(IgorColors.rouge.copy(alpha = 0.3f), radius = w * 2.6f, center = o(i))
            drawCircle(IgorColors.texte, radius = w * 1.3f, center = o(i))
        }
    }
}

/** Une ligne de réglage avec un interrupteur (celle des réglages de l'application). */
@Composable
internal fun Interrupteur(t: String, oui: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    Box(Modifier.padding(horizontal = 16.dp)) { work.igor.telephone.Toggle(t, oui, onChange, detail) }
}

/** Un réglage chiffré : « − valeur + ». */
@Composable
internal fun Pas(t: String, valeur: String, onMoins: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().verre(14.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(t, style = txt.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
        Text("−", style = txt.copy(fontSize = 22.sp, color = IgorColors.pale), modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onMoins).padding(horizontal = 12.dp, vertical = 2.dp))
        Text(valeur, style = txt.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(horizontal = 6.dp))
        Text("+", style = txt.copy(fontSize = 22.sp, color = IgorColors.pale), modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onPlus).padding(horizontal = 12.dp, vertical = 2.dp))
    }
}
