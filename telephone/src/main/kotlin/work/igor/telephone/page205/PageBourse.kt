package work.igor.telephone.page205

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import work.igor.commun.bourse.LectureBourse
import work.igor.commun.bourse.LigneBourse
import work.igor.commun.bourse.LigneCalculee
import work.igor.commun.bourse.ListeBourse
import work.igor.commun.bourse.PointBourse
import work.igor.commun.bourse.Portefeuille
import work.igor.commun.bourse.SerieBourse
import work.igor.telephone.bourse.SaisiePortefeuille
import work.igor.telephone.bourse.prix
import work.igor.telephone.widgets.PagesBourse
import work.igor.theme.crans
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/*
 * ===== Bourse (croquis 205) =====
 * Le portefeuille en grand et sa courbe sous le doigt ; à côté, les valeurs. Toucher une valeur montre la sienne, la toucher
 * encore ramène au portefeuille. Sans portefeuille (un autre que le propriétaire), la page montre la première valeur.
 */

/** Ce que montre la page. [valeur] : la valeur regardée (null : le portefeuille) ; [serie] : sa courbe, ou celle du portefeuille. */
class EtatPageBourse(
    val liste: ListeBourse?, val probleme: String?, val portefeuille: Portefeuille?, val valeur: String?, val periode: String,
    val points: List<PointBourse>, val courbeErreur: String?, val bougies: Boolean, val masque: Boolean, val actus: Int, val message: String? = null,
)
class GestesBourse(
    val onValeur: (String?) -> Unit = {}, val onPeriode: (String) -> Unit = {}, val onBougies: (Boolean) -> Unit = {}, val onMasque: (Boolean) -> Unit = {},
    val onSuivre: () -> Unit = {}, val onParts: () -> Unit = {}, val onActus: () -> Unit = {}, val onReessayer: () -> Unit = {},
)

/** « + 1,2 % », comme sur le croquis. */
internal fun pourcent(v: Double): String = (if (v >= 0) "+ " else "− ") + String.format(Locale.FRENCH, "%.1f", kotlin.math.abs(v)) + " %"
internal fun teinteBourse(v: Double?): Color = if (v == null) Tons.pale else if (v >= 0) Tons.vert else Tons.orange

/** Les périodes du croquis dans leurs mots, et celles que le site a en plus (à part, dites petit). */
internal val PERIODES_205 = listOf("jour" to "Jour", "semaine" to "Semaine", "mois" to "Mois", "an" to "Année", "5ans" to "5 ans")
internal fun surPeriode(k: String, nom: String): String = when (k) {
    "jour" -> "sur 24 h"; "semaine" -> "sur une semaine"; "mois" -> "sur un mois"; "an" -> "sur un an"; "5ans" -> "sur cinq ans"; else -> "sur $nom"
}

/**
 * La courbe du portefeuille : vos parts d'aujourd'hui, aux cours de chaque instant. Calculée seulement quand tout se
 * compte dans la même monnaie et que chaque ligne a sa courbe ; sinon null, et la page montre une valeur.
 */
object CourbePortefeuille {
    /** Les valeurs dont il faut la courbe ; vide si elle ne peut pas se calculer. */
    fun valeurs(p: Portefeuille?): List<LigneCalculee> {
        val l = p?.lignes?.filter { it.valeurActuelle != null }.orEmpty()
        return if (p != null && l.all { it.devise == null || it.devise == p.devise }) l else emptyList()
    }

    fun calcule(p: Portefeuille, series: Map<String, SerieBourse>): List<PointBourse>? {
        val l = valeurs(p).ifEmpty { return null }
        val s = l.map { x -> (series[x.valeur]?.takeIf { it.devise == p.devise && it.points.size >= 2 } ?: return null).points.sortedBy { it.t } to x.parts }
        val debut = s.maxOf { it.first.first().t }
        val temps = s.flatMap { (pts, _) -> pts.map { it.t } }.filter { it >= debut }.distinct().sorted()
        val rangs = IntArray(s.size)
        return temps.map { t ->
            var somme = 0.0
            s.forEachIndexed { i, (pts, parts) -> while (rangs[i] + 1 < pts.size && pts[rangs[i] + 1].t <= t) rangs[i]++; somme += pts[rangs[i]].c * parts }
            PointBourse(t, somme, somme, somme, somme)
        }.takeIf { it.size >= 2 }
    }
}

private fun montant(v: Double, devise: String) = "${prix(v)} ${PagesBourse.symbole(devise)}"

@Composable
fun PageBourse(e: EtatPageBourse, g: GestesBourse, zone: ZoneId = ZoneId.systemDefault()) {
    val l = e.liste
    PageObjet(
        objet = {
            when {
                l == null && e.probleme != null -> CarteFeuille { Souci(e.probleme, g.onReessayer) }
                l == null -> CarteFeuille { Text("Lecture des cours…", style = mots(26, Tons.pale)) }
                l.valeurs.isEmpty() && e.portefeuille?.total == null -> PageVide("Aucune valeur suivie", "Suivez une valeur : la même liste sert au mur et au widget.")
                else -> Objet(e, l, g, zone)
            }
        },
    ) {
        e.message?.let { Text(it, style = mots(24, Tons.ambre)) }
        if (l != null && l.valeurs.isNotEmpty()) Carte("Mes valeurs") { l.valeurs.forEach { v -> LigneValeur205(v, e.portefeuille, v.nom == e.valeur) { g.onValeur(if (v.nom == e.valeur) null else v.nom) } } }
        if (l != null) Grille(3, listOfNotNull(
            if (e.actus > 0) { m -> Tuile(Traits205.bulle, "Actualités", if (e.actus == 1) "un titre" else "${e.actus} titres", m, onClick = g.onActus) } else null,
            { m -> Tuile(Traits205.plus, "Suivre", "une valeur", m, onClick = g.onSuivre) },
            e.portefeuille?.let { p -> { m: Modifier -> Tuile(Traits205.reglages, "Mes parts", if (p.lignes.isEmpty()) "indiquer" else "modifier", m, onClick = g.onParts) } },
        ))
        if (l != null) Discrets {
            // Sous les tuiles, pour que la composition du croquis ne bouge pas : ce que la page disait déjà avant.
            e.portefeuille?.total?.takeIf { !e.masque && l.valeurs.none { v -> v.nom == e.valeur } }?.let { t -> Discret("${pourcent(t.plusValuePct)} depuis l'achat · investi ${montant(t.investi, e.portefeuille.devise)}", couleur = Tons.eteint) }
            if (!e.bougies && l.valeurs.any { it.nom == e.valeur }) Discret("Voir en bougies") { g.onBougies(true) }
            if (e.portefeuille != null) Discret(if (e.masque) "Montants masqués dans le widget" else "Masquer les montants du widget") { g.onMasque(!e.masque) }
            Discret(l.note.ifEmpty { "Cours indicatifs, en différé ; pas un conseil." }, couleur = Tons.eteint)
        }
    }
}

@Composable
private fun Objet(e: EtatPageBourse, l: ListeBourse, g: GestesBourse, zone: ZoneId) {
    val v = l.valeurs.firstOrNull { it.nom == e.valeur }
    val t = e.portefeuille?.total
    val pts = e.points
    var doigt by remember(pts) { mutableStateOf<Int?>(null) }
    val ici = doigt?.let(pts::getOrNull)
    val devise = v?.devise ?: e.portefeuille?.devise ?: "EUR"
    // Ce que la page regarde : le portefeuille, ou une valeur (la toucher ramène au portefeuille).
    Text(
        if (v != null) v.nom + if (v.ouvert) " · marché ouvert" else " · marché fermé" else "Mon portefeuille" + (e.portefeuille?.manquantes ?: 0).let { if (it > 0) " · sans $it valeur" + if (it > 1) "s" else "" else "" },
        style = mots(25, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = if (v != null && t != null) Modifier.clickable(role = Role.Button) { g.onValeur(null) } else Modifier,
    )
    GrosChiffre(montant(ici?.c ?: v?.cours ?: t?.valeur ?: 0.0, devise))
    val part = if (pts.size >= 2 && pts.first().c > 0) ((ici ?: pts.last()).c / pts.first().c - 1) * 100 else null
    val nom = l.periodes.firstOrNull { it.first == e.periode }?.second ?: e.periode
    when {
        ici != null -> Text(Instant.ofEpochMilli(ici.t).atZone(zone).format(DateTimeFormatter.ofPattern(if (e.periode == "jour") "HH:mm" else if (e.periode in setOf("3jours", "semaine")) "EEEE HH:mm" else "d MMMM yyyy", Locale.FRENCH)) + (part?.let { " · " + pourcent(it) } ?: ""), style = mots(27, teinteBourse(part)))
        part != null -> Text(pourcent(part) + " " + surPeriode(e.periode, nom), style = mots(27, teinteBourse(part)))
        v?.variation != null -> Text(pourcent(v.variation!!) + " aujourd'hui", style = mots(27, teinteBourse(v.variation)))
        t?.jourPct != null -> Text(pourcent(t.jourPct!!) + " aujourd'hui", style = mots(27, teinteBourse(t.jourPct)))
    }
    if (pts.size >= 2) Courbe205(pts, e.bougies && v != null, teinteBourse(pts.last().c - pts.first().c), Modifier.padding(top = 18.u, bottom = 14.u)) { doigt = it }
    else Box(Modifier.fillMaxWidth().padding(top = 18.u, bottom = 14.u).aspectRatio(640f / if (e.courbeErreur == null) 300f else 130f), contentAlignment = Alignment.Center) {
        Text(e.courbeErreur ?: "Lecture de la courbe…", style = mots(24, Tons.pale), textAlign = TextAlign.Center)
    }
    val choix = PERIODES_205.filter { p -> l.periodes.any { it.first == p.first } }
    if (choix.isNotEmpty()) Segments(choix.map { it.second }, choix.indexOfFirst { it.first == e.periode }) { g.onPeriode(choix[it].first) }
    Discrets {
        l.periodes.filter { p -> choix.none { it.first == p.first } }.forEach { (k, n) -> Discret(n, couleur = if (k == e.periode) Tons.clair else Tons.pale) { g.onPeriode(k) } }
        if (v != null && e.bougies) Discret("Une bougie = ${LectureBourse.UNITE_BOUGIE[e.periode] ?: "un intervalle"} · revoir la courbe") { g.onBougies(!e.bougies) }
    }
}

/** La courbe, d'un bord à l'autre de la page ; le doigt qui glisse y lit chaque instant (un cran par point), levé il revient à la fin. */
@Composable
private fun Courbe205(pts: List<PointBourse>, bougies: Boolean, couleur: Color, modifier: Modifier, onDoigt: (Int?) -> Unit) {
    val change by rememberUpdatedState(onDoigt)
    var ou by remember(pts) { mutableStateOf<Int?>(null) }
    val c = crans(ou?.let { it.toFloat() / (pts.size - 1) }, 1f / minOf(pts.size - 1, 40))
    Canvas(modifier.debord(28.u).fillMaxWidth().aspectRatio(640f / 300f).semantics { contentDescription = "Courbe" }.pointerInput(pts) {
        awaitEachGesture {
            val bas = awaitFirstDown(requireUnconsumed = false)
            val d = awaitHorizontalTouchSlopOrCancellation(bas.id) { e, _ -> e.consume() } ?: return@awaitEachGesture
            fun va(x: Float) { val p = (x / size.width).coerceIn(0f, 1f); c.glisse(p); ou = (p * (pts.size - 1)).roundToInt(); change(ou) }
            va(d.position.x)
            horizontalDrag(d.id) { e -> e.consume(); va(e.position.x) }
            ou = null; change(null)
        }
    }) {
        val u = size.width / 640f
        val mn = if (bougies) pts.minOf { it.l } else pts.minOf { it.c }; val mx = if (bougies) pts.maxOf { it.h } else pts.maxOf { it.c }
        val ecart = (mx - mn).takeIf { it > 0 } ?: 1.0
        fun y(v: Double) = ((260 - (v - mn) / ecart * 230) * u).toFloat()
        if (bougies) {
            val pas = size.width / pts.size; val corps = (pas * .6f).coerceAtLeast(1f)
            pts.forEachIndexed { i, q ->
                val x = i * pas + pas / 2; val t = if (q.c >= q.o) Tons.vert else Tons.orange
                drawLine(t, Offset(x, y(q.h)), Offset(x, y(q.l)), 1.5f * u)
                val haut = minOf(y(q.o), y(q.c)); drawRect(t, Offset(x - corps / 2, haut), Size(corps, maxOf(maxOf(y(q.o), y(q.c)) - haut, 1f)))
            }
        } else {
            val dx = size.width / (pts.size - 1)
            val p = Path().apply { pts.forEachIndexed { i, q -> if (i == 0) moveTo(0f, y(q.c)) else lineTo(i * dx, y(q.c)) } }
            val f = Path().apply { addPath(p); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            drawPath(f, Brush.verticalGradient(listOf(couleur.copy(alpha = .4f), couleur.copy(alpha = 0f)), startY = 30 * u))
            drawPath(p, couleur, style = Stroke(4f * u, join = StrokeJoin.Round))
        }
        val i = ou ?: (pts.size - 1)
        val x = if (bougies) (i + .5f) * size.width / pts.size else i * size.width / (pts.size - 1)
        if (!bougies || ou != null) drawCircle(Tons.clair, 11f * u, Offset(x.coerceAtMost(622 * u), y(pts[i].c)))
    }
}

@Composable
private fun LigneValeur205(v: LigneBourse, p: Portefeuille?, choisie: Boolean, onClick: () -> Unit) {
    val mienne = p?.lignes?.firstOrNull { it.valeur == v.nom }
    val teinte = teinteBourse(v.variation)
    Row(
        Modifier.fillMaxWidth().then(if (choisie) Modifier.debord(16.u).clip(RoundedCornerShape(26.u)).background(Color.White.copy(alpha = .06f)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.u) else Modifier.clickable(role = Role.Button, onClick = onClick)).heightIn(min = 92.u),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.u),
    ) {
        Column(Modifier.weight(1f)) {
            Text(v.nom, style = mots(27, Tons.clair, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sous = mienne?.let { SaisiePortefeuille.texte(it.parts) + (if (it.parts > 1) " parts" else " part") + (it.plusValuePct?.let { x -> " · " + pourcent(x) } ?: "") } ?: if (v.ouvert) "marché ouvert" else "marché fermé"
            Text(sous, style = mots(21, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.u))
        }
        if (v.mini.size >= 2) Canvas(Modifier.size(110.u, 34.u)) {
            val bas = v.mini.min(); val ecart = (v.mini.max() - bas).takeIf { it > 0 } ?: 1.0; val t = size.height * .1f
            val chemin = Path().apply { v.mini.forEachIndexed { i, m -> val y = (size.height - t - (size.height - 2 * t) * (m - bas) / ecart).toFloat(); if (i == 0) moveTo(0f, y) else lineTo(i * size.width / (v.mini.size - 1), y) } }
            drawPath(chemin, teinte, style = Stroke(size.height * 3f / 34f, join = StrokeJoin.Round))
        }
        Column(Modifier.width(136.u), horizontalAlignment = Alignment.End) {
            val actuelle = mienne?.valeurActuelle
            Text(if (actuelle != null) montant(actuelle, mienne.devise ?: p.devise) else montant(v.cours, v.devise), style = chiffres(28, Tons.clair), maxLines = 1, softWrap = false)
            Text(v.variation?.let(::pourcent) ?: "—", style = mots(22, teinte), maxLines = 1)
        }
    }
}
