package work.igor.telephone.coeur

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.coeur.RenduFil
import work.igor.commun.coeur.RenduFil.Bloc
import work.igor.commun.coeur.RenduFil.EnLigne
import work.igor.commun.coeur.SpecGraphique
import work.igor.commun.coeur.SpecSondage
import work.igor.commun.coeur.TypeGraphique
import work.igor.telephone.IgorColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/*
 * Le rendu riche d'une réponse d'Igor dans un fil (croquis 77) : les blocs de [RenduFil] dessinés en Compose. Titres,
 * listes, citations, code (bandeau « Copier », chasse fixe, défilement de côté), vrais tableaux, graphiques dessinés
 * (barres, courbe, aire, empilé, camembert en anneau), sondages. Les règles (bornes, actif ou figé, réponse) sont
 * dans `commun` ; ici, seulement le dessin et les touchers.
 */

/** La palette des graphiques, dans l'ordre du contrat. */
internal val PALETTE = listOf(Color(0xFF8A8278), Color(0xFFE2A94A), Color(0xFF7FB58F), Color(0xFFC9C2B6), Color(0xFFE0372F), Color(0xFF6B8FB5))

private val mono = FontFamily.Monospace

/**
 * Les sondages d'un message : [actif] (dernier message d'Igor, sans réponse, Igor au repos), sinon figé et lu dans
 * [reponse] (le message de la personne qui suit). [choixInitiaux] : pour les captures seulement.
 */
class SondagesFil(
    val actif: Boolean = false,
    val reponse: String? = null,
    val onRepondre: (String) -> Unit = {},
    val onPreRemplir: (String) -> Unit = {},
    val choixInitiaux: List<Set<String>> = emptyList(),
)

@Composable
fun RenduRiche(blocs: List<Bloc>, onCopier: (String) -> Unit, sondages: SondagesFil = SondagesFil(), modifier: Modifier = Modifier, onOuvreMedia: ((String) -> Unit)? = null) {
    val specs = remember(blocs) { RenduFil.sondages(blocs) }
    val choix = remember(blocs, sondages.choixInitiaux) {
        mutableStateListOf(*Array(specs.size) { sondages.choixInitiaux.getOrElse(it) { emptySet() } })
    }
    val dernierSondage = blocs.indexOfLast { it is Bloc.Sondage }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocs.forEachIndexed { i, b ->
            when (b) {
                is Bloc.Sondage -> {
                    CarteSondage(b.spec, choix.getOrElse(b.index) { emptySet() }, sondages.actif, sondages.reponse,
                        onChoix = { c ->
                            if (RenduFil.envoiDirect(specs)) sondages.onRepondre(RenduFil.reponseSondages(specs, listOf(setOf(c))))
                            else choix[b.index] = if (b.spec.multiple) choix[b.index].let { if (c in it) it - c else it + c } else setOf(c)
                        },
                        onAutre = { sondages.onPreRemplir(RenduFil.preRempli(b.spec)) },
                        envoyer = if (i == dernierSondage && sondages.actif && !RenduFil.envoiDirect(specs)) {
                            { BoutonEnvoyer(RenduFil.pret(specs, choix)) { sondages.onRepondre(RenduFil.reponseSondages(specs, choix.toList())) } }
                        } else null)
                }
                else -> BlocRiche(b, onCopier, onOuvreMedia)
            }
        }
    }
}

@Composable
private fun BlocRiche(b: Bloc, onCopier: (String) -> Unit, onOuvreMedia: ((String) -> Unit)? = null) {
    when (b) {
        is Bloc.Titre -> Text(enLigne(b.contenu), style = txt.copy(fontSize = when (b.niveau) { 1 -> 20.sp; 2 -> 18.sp; else -> 16.sp }, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
            modifier = Modifier.padding(top = 4.dp))
        is Bloc.Paragraphe -> {
            val images = b.contenu.filterIsInstance<EnLigne.Image>().filter { it.media }
            if (images.isNotEmpty() && onOuvreMedia != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    images.forEach { img ->
                        val mid = RenduFil.mediaId(img.adresse)
                        if (mid != null) ApercuMedia(mid, img.alt.ifBlank { "image" }, onOuvreMedia)
                    }
                    Text(enLigne(b.contenu.filterNot { it is EnLigne.Image && it.media }), style = txt.copy(fontSize = 15.sp, lineHeight = 22.sp))
                }
            } else Text(enLigne(b.contenu), style = txt.copy(fontSize = 15.sp, lineHeight = 22.sp))
        }
        is Bloc.Liste -> Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            b.elements.forEachIndexed { k, el ->
                Row {
                    Text(if (b.ordonnee) "${k + 1}." else "•", style = txt.copy(fontSize = 15.sp, lineHeight = 22.sp, color = if (b.ordonnee) IgorColors.pale else IgorColors.texte),
                        modifier = Modifier.width(if (b.ordonnee) 24.dp else 18.dp).padding(start = 4.dp))
                    Text(enLigne(el), style = txt.copy(fontSize = 15.sp, lineHeight = 22.sp))
                }
            }
        }
        // La barre de la citation est dessinée (pas de mesure intrinsèque : un tableau dedans ne la supporte pas).
        is Bloc.Citation -> Column(Modifier.fillMaxWidth().drawBehind { drawRect(IgorColors.trait, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 15.dp).alpha(0.85f), verticalArrangement = Arrangement.spacedBy(8.dp)) { b.blocs.forEach { BlocRiche(it, onCopier) } }
        Bloc.Regle -> Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(IgorColors.trait))
        is Bloc.Code -> BlocCode(b, onCopier)
        is Bloc.Tableau -> Tableau(b)
        is Bloc.Graphique -> Graphique(b.spec)
        is Bloc.Sondage -> {}
    }
}

// ── Aperçu d'une image d'Igor ────────────────────────────────────────────────

/** Un aperçu d'image produite par Igor (`api/media/…`) : vignette cliquable ouvrant la visionneuse plein écran. */
@Composable
private fun ApercuMedia(mid: String, alt: String, onOuvre: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, IgorColors.trait, RoundedCornerShape(12.dp))
        .clickable(role = Role.Image) { onOuvre(mid) }.background(IgorColors.carte).padding(12.dp), contentAlignment = Alignment.Center) {
        Text("🖼 $alt", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale))
    }
}

// ── Le texte en ligne ────────────────────────────────────────────────────────

private val lienStyle = TextLinkStyles(SpanStyle(color = IgorColors.texte, textDecoration = TextDecoration.Underline))

/** Les inlines en texte annoté : gras, italique, code, liens `https://` touchables ; un fichier d'Igor en « 📎 nom ». */
internal fun enLigne(c: List<EnLigne>): AnnotatedString = buildAnnotatedString {
    for (x in c) when (x) {
        is EnLigne.Texte -> append(x.texte)
        is EnLigne.Gras -> withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(x.texte) }
        is EnLigne.Italique -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(x.texte) }
        is EnLigne.Code -> withStyle(SpanStyle(fontFamily = mono, fontSize = 13.sp, background = IgorColors.carte2)) { append(" ${x.texte} ") }
        is EnLigne.Lien -> if (x.media) withLink(LinkAnnotation.Url(x.adresse, lienStyle)) { append(if (x.texte.startsWith("📎")) x.texte else "📎 ${x.texte}") } else withLink(LinkAnnotation.Url(x.adresse, lienStyle)) { append(x.texte) }
        is EnLigne.Image -> if (x.media) fichier(x.alt.ifBlank { "image" }) else withLink(LinkAnnotation.Url(x.adresse, lienStyle)) { append("🖼 " + x.alt.ifBlank { "image" }) }
    }
}

/** Un fichier d'Igor (`api/media/…`) : son nom, sans lien (l'application ne sait pas encore le télécharger). */
private fun AnnotatedString.Builder.fichier(nom: String) {
    withStyle(SpanStyle(color = IgorColors.pale)) { append(if (nom.startsWith("📎")) nom else "📎 $nom") }
}

// ── Le code ─────────────────────────────────────────────────────────────────

@Composable
private fun BlocCode(b: Bloc.Code, onCopier: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, IgorColors.trait, RoundedCornerShape(12.dp))) {
        Row(Modifier.fillMaxWidth().background(IgorColors.carte).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(b.langue.ifEmpty { "code" }, style = txt.copy(fontSize = 12.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
            Text("Copier", style = txt.copy(fontSize = 12.sp, color = IgorColors.pale),
                modifier = Modifier.clickable(role = Role.Button) { onCopier(b.corps) }.padding(horizontal = 8.dp, vertical = 8.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(IgorColors.trait))
        Text(b.corps, softWrap = false, style = txt.copy(fontFamily = mono, fontSize = 13.sp, lineHeight = 19.sp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp))
    }
}

// ── Les tableaux ────────────────────────────────────────────────────────────

@Composable
private fun Tableau(t: Bloc.Tableau) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val forme = RoundedCornerShape(12.dp)
        val largeur = maxWidth
        Box(Modifier.clip(forme).border(1.dp, IgorColors.trait, forme).horizontalScroll(rememberScrollState())) {
            Grille(t.entetes.size, minLargeur = largeur - 2.dp, Modifier.background(IgorColors.trait)) {
                t.entetes.forEach { c -> Case(c, entete = true) }
                t.lignes.forEach { l -> l.forEach { c -> Case(c, entete = false) } }
            }
        }
    }
}

@Composable
private fun Case(c: RenduFil.Cellule, entete: Boolean) {
    Box(Modifier.background(if (entete) IgorColors.carte else IgorColors.fond).padding(horizontal = 12.dp, vertical = if (entete) 9.dp else 11.dp),
        contentAlignment = if (c.nombre && !entete) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(enLigne(c.contenu), softWrap = false,
            style = txt.copy(fontSize = if (entete) 13.sp else 15.sp, color = if (entete) IgorColors.pale else IgorColors.texte))
    }
}

/**
 * Une grille : chaque colonne prend la largeur de sa plus large case ; plus étroite que [minLargeur], l'écart est
 * partagé ; les rangs sont séparés d'un trait (le fond de la grille qui passe entre eux).
 */
@Composable
private fun Grille(colonnes: Int, minLargeur: androidx.compose.ui.unit.Dp, modifier: Modifier, contenu: @Composable () -> Unit) {
    Layout(contenu, modifier) { mesurables, _ ->
        val n = max(1, colonnes)
        val rangs = mesurables.size / n
        val largeurs = IntArray(n) { c -> (0 until rangs).maxOfOrNull { r -> mesurables[r * n + c].maxIntrinsicWidth(Constraints.Infinity) } ?: 0 }
        val reste = minLargeur.roundToPx() - largeurs.sum()
        if (reste > 0) for (c in 0 until n) largeurs[c] += reste / n + if (c < reste % n) 1 else 0
        val hauteurs = IntArray(rangs) { r -> (0 until n).maxOf { c -> mesurables[r * n + c].minIntrinsicHeight(largeurs[c]) } }
        val trait = 1.dp.roundToPx()
        val places = mesurables.mapIndexed { k, m -> m.measure(Constraints.fixed(largeurs[k % n], hauteurs[k / n])) }
        val total = largeurs.sum()
        layout(total, hauteurs.sum() + trait * max(0, rangs - 1)) {
            var y = 0
            for (r in 0 until rangs) {
                var x = 0
                for (c in 0 until n) { places[r * n + c].place(x, y); x += largeurs[c] }
                y += hauteurs[r] + trait
            }
        }
    }
}

// ── Les graphiques ──────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Graphique(s: SpecGraphique) {
    var touche by remember(s) { mutableStateOf<Pair<Int, Int>?>(null) }
    val forme = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(forme).background(IgorColors.carte).border(1.dp, IgorColors.trait, forme).padding(12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Text((s.titre ?: "Graphique") + (s.unite?.let { " ($it)" } ?: ""), style = txt.copy(fontSize = 14.sp), modifier = Modifier.weight(1f).padding(end = 8.dp))
            if (s.type != TypeGraphique.PIE) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), modifier = Modifier.weight(1f, fill = false)) {
                s.series.forEachIndexed { k, se -> Legende(PALETTE[k % 6], se.nom) }
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            if (s.type == TypeGraphique.PIE) Camembert(s) { touche = it } else Axes(s) { touche = it }
            touche?.let { (i, k) ->
                Text(s.bulle(i, k), style = txt.copy(fontSize = 12.sp),
                    modifier = Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(8.dp)).background(IgorColors.carte2)
                        .border(1.dp, IgorColors.trait, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun Legende(couleur: Color, nom: String, suite: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(couleur))
        Text("  $nom", style = txt.copy(fontSize = if (suite == null) 12.sp else 14.sp, color = if (suite == null) IgorColors.pale else IgorColors.texte))
        suite?.let { Text("  $it", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale)) }
    }
}

/** La géométrie d'un graphique à axes, en pixels : de quoi dessiner et retrouver ce qu'un toucher désigne. */
private class Geo(val s: SpecGraphique, val l: Float, val b: Float, val haut: Float, val w: Float, val h: Float) {
    val n = max(1, s.etiquettes.size)
    val ns = s.series.size
    val bornes = s.bornes()
    val pas = (w - l) / n
    fun y(v: Double) = (h - b - ((v - bornes.first) / (bornes.second - bornes.first)) * (h - b - haut)).toFloat()
    fun cx(i: Int) = l + pas * (i + 0.5f)
    val bw = pas * 0.7f / max(1, ns)
    fun barreX(i: Int, k: Int) = l + pas * i + pas * 0.15f + bw * k
    val pile = pas * 0.6f
    fun pileX(i: Int) = l + pas * i + pas * 0.2f

    /** Ce que désigne un toucher : (étiquette, série), ou null. */
    fun designe(x: Float, yy: Float): Pair<Int, Int>? {
        if (x < l || s.etiquettes.isEmpty()) return null
        val i = ((x - l) / pas).toInt().coerceIn(0, s.etiquettes.lastIndex)
        val presentes = s.series.indices.filter { s.series[it].valeurs[i] != null }
        if (presentes.isEmpty()) return null
        return i to when (s.type) {
            TypeGraphique.BAR -> ((x - barreX(i, 0)) / bw).toInt().coerceIn(0, ns - 1).takeIf { it in presentes } ?: presentes.first()
            TypeGraphique.STACKED -> {
                var base = 0.0
                var trouve: Int? = null
                for (k in s.series.indices) {
                    val v = s.series[k].valeurs[i]?.takeIf { it > 0 } ?: continue
                    if (yy <= y(base) && yy >= y(base + v)) trouve = k
                    base += v
                }
                trouve ?: presentes.last()
            }
            else -> presentes.minBy { k -> kotlin.math.abs(y(s.series[k].valeurs[i]!!) - yy) }
        }
    }
}

@Composable
private fun Axes(s: SpecGraphique, onTouche: (Pair<Int, Int>?) -> Unit) {
    val mesure = rememberTextMeasurer()
    var geo by remember(s) { mutableStateOf<Geo?>(null) }
    Canvas(Modifier.fillMaxWidth().height(180.dp).pointerInput(s) {
        detectTapGestures { p -> onTouche(geo?.designe(p.x, p.y)) }
    }) {
        val g = Geo(s, 34.dp.toPx(), 20.dp.toPx(), 26.dp.toPx(), size.width, size.height)
        geo = g
        val (bas, haut) = g.bornes
        val petit = txt.copy(fontSize = 10.sp, color = IgorColors.sourd)
        for (t in 0..2) {
            val v = bas + (haut - bas) * t / 2
            val yy = g.y(v)
            drawLine(IgorColors.trait, Offset(g.l, yy), Offset(size.width, yy), 1.dp.toPx())
            texte(mesure, RenduFil.nombre(v), petit, Offset(g.l - 6.dp.toPx(), yy), ancre = 1f)
        }
        val place = max(1, ((size.width - g.l) / 52.dp.toPx()).toInt())
        val chaque = ceil(s.etiquettes.size / place.toDouble()).toInt().coerceAtLeast(1)
        s.etiquettes.forEachIndexed { i, e ->
            if (i % chaque == 0) texte(mesure, if (e.length > 12) e.take(11) + "…" else e, petit, Offset(g.cx(i), size.height - 8.dp.toPx()), ancre = 0.5f)
        }
        when (s.type) {
            TypeGraphique.BAR -> s.series.forEachIndexed { k, se ->
                se.valeurs.forEachIndexed { i, v ->
                    v ?: return@forEachIndexed
                    val y0 = g.y(0.0); val yv = g.y(v)
                    drawRoundRect(PALETTE[k % 6], Offset(g.barreX(i, k), min(y0, yv)), Size(max(1f, g.bw - 2.dp.toPx()), max(1f, kotlin.math.abs(y0 - yv))), CornerRadius(2.dp.toPx()))
                }
            }
            TypeGraphique.STACKED -> s.etiquettes.indices.forEach { i ->
                var base = 0.0
                s.series.forEachIndexed { k, se ->
                    val v = se.valeurs[i]?.takeIf { it > 0 } ?: return@forEachIndexed
                    val y0 = g.y(base); val yv = g.y(base + v)
                    drawRect(PALETTE[k % 6], Offset(g.pileX(i), yv), Size(max(1f, g.pile), max(1f, y0 - yv - 1.dp.toPx())))
                    base += v
                }
            }
            else -> s.series.forEachIndexed { k, se -> courbe(g, se.valeurs, PALETTE[k % 6], s.type == TypeGraphique.AREA) }
        }
    }
}

/** Une courbe, coupée aux valeurs absentes ; [remplie] : l'aire sous elle à 25 %. */
private fun DrawScope.courbe(g: Geo, valeurs: List<Double?>, couleur: Color, remplie: Boolean) {
    val morceaux = mutableListOf<List<Offset>>()
    var cur = mutableListOf<Offset>()
    valeurs.forEachIndexed { i, v ->
        if (v == null) { if (cur.isNotEmpty()) morceaux += cur; cur = mutableListOf() } else cur += Offset(g.cx(i), g.y(v))
    }
    if (cur.isNotEmpty()) morceaux += cur
    val zero = g.y(0.0)
    for (m in morceaux) {
        if (remplie && m.size > 1) {
            val p = Path().apply { moveTo(m.first().x, zero); m.forEach { lineTo(it.x, it.y) }; lineTo(m.last().x, zero); close() }
            drawPath(p, couleur.copy(alpha = 0.25f))
        }
        if (m.size > 1) drawPath(Path().apply { moveTo(m[0].x, m[0].y); m.drop(1).forEach { lineTo(it.x, it.y) } }, couleur, style = Stroke(2.dp.toPx()))
        if (m.size == 1 || valeurs.size <= 24) m.forEach { drawCircle(couleur, 2.5.dp.toPx(), it) }
    }
}

private fun DrawScope.texte(mesure: TextMeasurer, t: String, style: androidx.compose.ui.text.TextStyle, a: Offset, ancre: Float) {
    val r: TextLayoutResult = mesure.measure(t, style)
    drawText(r, topLeft = Offset(a.x - r.size.width * ancre, a.y - r.size.height / 2f))
}

@Composable
private fun Camembert(s: SpecGraphique, onTouche: (Pair<Int, Int>?) -> Unit) {
    val parts = remember(s) { s.parts() }
    val total = parts.sumOf { it.valeur }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(128.dp).pointerInput(s) {
            detectTapGestures { p ->
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = min(size.width, size.height) / 2f
                val d = hypot(p.x - c.x, p.y - c.y)
                if (d > r || d < r * 0.35f) { onTouche(null); return@detectTapGestures }
                // L'angle depuis midi, dans le sens des aiguilles.
                val a = (atan2((p.y - c.y).toDouble(), (p.x - c.x).toDouble()) * 180 / PI + 90 + 360) % 360
                var cumul = 0.0
                val part = parts.firstOrNull { cumul += it.valeur / total * 360; a <= cumul } ?: parts.last()
                onTouche(part.index to 0)
            }
        }) {
            val anneau = size.minDimension * 0.24f
            val r = size.minDimension / 2f - anneau / 2f
            var depart = -90f
            parts.forEachIndexed { k, p ->
                val angle = (p.valeur / total * 360).toFloat()
                drawArc(PALETTE[k % 6], depart, angle, useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2, r * 2), style = Stroke(anneau))
                depart += angle
            }
        }
        Spacer(Modifier.width(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            parts.forEachIndexed { k, p -> Legende(PALETTE[k % 6], p.etiquette, "${p.pourcent} %") }
        }
    }
}

// ── Les sondages ────────────────────────────────────────────────────────────

@Composable
private fun CarteSondage(
    s: SpecSondage, coches: Set<String>, actif: Boolean, reponse: String?,
    onChoix: (String) -> Unit, onAutre: () -> Unit, envoyer: (@Composable () -> Unit)?,
) {
    val lus = if (actif) null else RenduFil.choixLus(s, reponse)
    val forme = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(forme).background(IgorColors.carte).border(1.dp, IgorColors.trait, forme).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.question, style = txt.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium))
        if (actif) Text(if (s.multiple) "Plusieurs choix possibles" else "Un seul choix", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
        s.choix.forEach { c ->
            val coche = if (actif) c in coches else lus?.contains(c) == true
            Choix(c, s.multiple, coche, pali = !actif && !coche, votre = !actif && coche, onClick = if (actif) ({ onChoix(c) }) else null)
        }
        if (actif && s.autre) Choix("Autre… (écrire)", s.multiple, false, pali = false, votre = false, sourd = true, onClick = onAutre)
        envoyer?.let { Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterEnd) { it() } }
    }
}

@Composable
private fun Choix(texte: String, multiple: Boolean, coche: Boolean, pali: Boolean, votre: Boolean, sourd: Boolean = false, onClick: (() -> Unit)?) {
    val forme = RoundedCornerShape(10.dp)
    Row(Modifier.fillMaxWidth().alpha(if (pali) 0.45f else 1f).clip(forme)
        .border(if (coche) 1.5.dp else 1.dp, if (coche) IgorColors.texte else IgorColors.trait, forme)
        .then(if (onClick != null) Modifier.clickable(role = if (multiple) Role.Checkbox else Role.RadioButton, onClick = onClick) else Modifier)
        .padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Marque(multiple, coche)
        Text(texte, style = txt.copy(fontSize = 15.sp, color = if (sourd) IgorColors.pale else IgorColors.texte), modifier = Modifier.weight(1f).padding(start = 12.dp))
        if (votre) Text("votre choix", style = txt.copy(fontSize = 11.sp, color = IgorColors.pale))
    }
}

/** La case : ronde pour un seul choix, carrée pour plusieurs. */
@Composable
private fun Marque(multiple: Boolean, coche: Boolean) {
    val forme = if (multiple) RoundedCornerShape(4.dp) else CircleShape
    Box(Modifier.size(18.dp).clip(forme).border(1.5.dp, if (coche) IgorColors.texte else IgorColors.pale, forme)
        .background(if (coche && multiple) IgorColors.texte else Color.Transparent), contentAlignment = Alignment.Center) {
        if (coche && !multiple) Box(Modifier.size(8.dp).clip(CircleShape).background(IgorColors.texte))
        if (coche && multiple) Text("✓", style = txt.copy(fontSize = 12.sp, color = IgorColors.fond, fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun BoutonEnvoyer(pret: Boolean, onClick: () -> Unit) {
    Text("Envoyer", style = txt.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (pret) IgorColors.fond else IgorColors.sourd),
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (pret) IgorColors.texte else IgorColors.carte2)
            .clickable(enabled = pret, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp))
}
