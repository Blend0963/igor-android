package work.igor.telephone.voiture

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId
import work.igor.commun.voiture.ClientSante
import work.igor.commun.voiture.ConsoTrajet
import work.igor.commun.voiture.CourbesTrajet
import work.igor.commun.voiture.LigneVoiture
import work.igor.commun.voiture.MotsSante
import work.igor.commun.voiture.PointTendance
import work.igor.commun.voiture.RepereTrajet
import work.igor.commun.voiture.SerieTrajet
import work.igor.commun.voiture.Ton
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Champ
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.TitreFeuille
import work.igor.telephone.coeur.chiffres
import work.igor.telephone.coeur.txt
import work.igor.theme.verre

/* Ce que la voiture a dit d'un trajet (croquis 245, A) : les vues seules, sans réseau. */

internal val sousVoiture = txt.copy(fontSize = 14.sp, lineHeight = 18.sp, color = IgorColors.pale)
private val COULEURS = mapOf("vitesse" to Color(0xFFECE7DE), "eau" to Color(0xFFE8A27C), "turbo" to Color(0xFF6FB2E4), "tension" to Color(0xFF7FC79A))
private val ICONES = mapOf("conduite" to "moteur", "batterie" to "batterie", "demarrage" to "batterie", "charge" to "batterie", "montee" to "eau", "air" to "moteur", "codes" to "pdf", "calendrier" to "calendar", "coche" to "check")
internal fun iconeVoiture(cle: String): String = "mdi:" + (ICONES[cle] ?: cle)
internal fun teinte(t: Ton): Color = when (t) { Ton.BON -> IgorColors.vert; Ton.ATTENTION -> IgorColors.ambre; Ton.NEUTRE -> IgorColors.pale }

/** Une ligne : son icône, son nom et sa valeur, puis son détail. */
@Composable
internal fun LigneDeVoiture(l: LigneVoiture, onClick: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)).heightIn(min = 48.dp).padding(vertical = 8.dp),
) {
    MdiIcon(iconeVoiture(l.cle), teinte(l.ton), 24.dp)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(l.nom, style = txt.copy(fontSize = 17.sp))
        if (l.detail.isNotEmpty()) Text(l.detail, style = sousVoiture, modifier = Modifier.padding(top = 2.dp))
    }
    if (l.valeur.isNotEmpty()) Text(l.valeur, style = txt.copy(fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Light), maxLines = 1)
    if (onClick != null) MdiIcon("mdi:chevron-right", IgorColors.sourd, 18.dp, Modifier.padding(start = 6.dp, top = 4.dp))
}

@Composable
internal fun CarteVoiture(lignes: List<LigneVoiture>, conso: ConsoTrajet?, onConso: () -> Unit) {
    if (lignes.isEmpty() && conso == null) return
    Column(Modifier.fillMaxWidth().verre(28.dp).padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text("Voiture", style = sousVoiture, modifier = Modifier.padding(bottom = 4.dp))
        lignes.forEach { LigneDeVoiture(it) }
        conso?.let { LigneDeVoiture(LigneVoiture("pompe", "Consommation", "à comparer à l'ordinateur de bord", MotsSante.mesure(it.corrigee, "L/100", 1), Ton.NEUTRE), onConso) }
    }
}

/**
 * Les quatre courbes à la même échelle de temps. Un doigt qui glisse de côté déplace l'instant lu ; vers le haut ou le
 * bas, c'est la page qui défile.
 */
@Composable
internal fun CarteCourbes(c: CourbesTrajet, zone: ZoneId) {
    val depart = remember(c) { c.reperes.firstOrNull()?.a?.coerceIn(c.debut, c.fin) ?: ((c.debut + c.fin) / 2) }
    var t by remember(c) { mutableLongStateOf(depart) }
    val duree = (c.fin - c.debut).toFloat()
    fun lis(x: Float, l: Int) { t = c.debut + ((x / l.coerceAtLeast(1)).coerceIn(0f, 1f) * duree).toLong() }
    Column(Modifier.fillMaxWidth().verre(28.dp).padding(horizontal = 20.dp, vertical = 16.dp)) {
        Column(
            Modifier.fillMaxWidth()
                .semantics {
                    contentDescription = "Courbes du trajet"
                    stateDescription = MotsSante.heure(t, zone) + c.series.joinToString("") { s -> s.valeur(t)?.let { ", ${s.nom} ${MotsSante.mesure(it, s.unite, s.decimales)}" }.orEmpty() }
                    progressBarRangeInfo = ProgressBarRangeInfo((t - c.debut) / duree, 0f..1f)
                    setProgress { t = c.debut + (it.coerceIn(0f, 1f) * duree).toLong(); true }
                }
                .pointerInput(c) { detectTapGestures { lis(it.x, size.width) } }
                .pointerInput(c) { detectHorizontalDragGestures(onDragStart = { lis(it.x, size.width) }) { p, _ -> p.consume(); lis(p.position.x, size.width) } },
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text("Courbes", style = sousVoiture); Text(MotsSante.heure(t, zone), style = chiffres.copy(fontSize = 15.sp))
            }
            for (s in c.series) UneCourbe(s, c, { t })
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween) {
                for (a in listOf(c.debut, (c.debut + c.fin) / 2, c.fin)) Text(MotsSante.heure(a, zone), style = chiffres.copy(fontSize = 13.sp, color = IgorColors.pale))
            }
        }
        if (c.reperes.isNotEmpty()) Spacer(Modifier.height(8.dp))
        for (r in c.reperes) Repere(r, zone) { t = r.a.coerceIn(c.debut, c.fin) }
    }
}

@Composable
private fun UneCourbe(s: SerieTrajet, c: CourbesTrajet, t: () -> Long) {
    val k = COULEURS[s.cle] ?: IgorColors.texte
    val traits = remember(s, c) { s.traits(c.debut, c.fin, 180) }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(k))
        Text(s.nom, style = sousVoiture, modifier = Modifier.weight(1f).padding(start = 8.dp))
        Text(buildAnnotatedString { append(s.valeur(t())?.let { MotsSante.nombre(it, s.decimales) } ?: "—"); withStyle(SpanStyle(fontSize = 14.sp, color = IgorColors.pale)) { append(" ${s.unite}") } }, style = chiffres.copy(fontSize = 21.sp), maxLines = 1)
    }
    fun part(a: Long) = (a - c.debut).toFloat() / (c.fin - c.debut)
    Box(
        Modifier.fillMaxWidth().height(62.dp).drawWithCache {
            val bord = 3.dp.toPx(); val h = size.height - 2 * bord
            val chemin = Path(); val seuls = ArrayList<Offset>()
            for (l in traits) {
                l.forEachIndexed { i, (x, y) -> val px = x * size.width; val py = bord + (1 - y) * h; if (i == 0) chemin.moveTo(px, py) else chemin.lineTo(px, py) }
                if (l.size == 1) seuls.add(Offset(l[0].first * size.width, bord + (1 - l[0].second) * h))
            }
            val trait = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round); val pointille = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            onDrawBehind {
                drawLine(Color.White.copy(alpha = 0.11f), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                for (r in c.reperes) part(r.a).coerceIn(0f, 1f).let { drawLine(if (r.code) IgorColors.ambre else IgorColors.pale, Offset(it * size.width, 0f), Offset(it * size.width, size.height), 1.5.dp.toPx(), pathEffect = pointille) }
                drawPath(chemin, k, style = trait)
                seuls.forEach { drawCircle(k, 1.dp.toPx(), it) }
            }
        }.drawBehind { val x = part(t()) * size.width; drawLine(Color.White.copy(alpha = 0.55f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()) },
    )
}

@Composable
private fun Repere(r: RepereTrajet, zone: ZoneId, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Voir cet instant", onClick = onClick).heightIn(min = 48.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    MdiIcon(if (r.code) "mdi:alerte" else "mdi:bulle", if (r.code) IgorColors.ambre else IgorColors.pale, 22.dp)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(r.titre, style = txt.copy(fontSize = 16.sp))
        if (r.detail.isNotEmpty()) Text(r.detail, style = sousVoiture)
    }
    Text(MotsSante.heure(r.a, zone), style = chiffres.copy(fontSize = 15.sp, color = IgorColors.pale))
}

/** La petite courbe d'une tendance, son dernier point marqué. */
@Composable
internal fun PetiteCourbe(l: List<PointTendance>, etendue: Double, k: Color, modifier: Modifier = Modifier) = Canvas(modifier.width(68.dp).height(40.dp)) {
    val v = l.takeLast(40).map { it.v }
    if (v.isEmpty()) return@Canvas
    val m = 4.5.dp.toPx()
    val milieu = (v.max() + v.min()) / 2; val e = maxOf(v.max() - v.min(), etendue)
    fun o(i: Int) = Offset(if (v.size == 1) size.width - m else m + (size.width - 2 * m) * i / (v.size - 1), size.height / 2 - ((v[i] - milieu) / e).toFloat() * (size.height - 2 * m))
    drawPath(Path().apply { v.indices.forEach { i -> val q = o(i); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }, k, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(IgorColors.carte, 4.5.dp.toPx(), o(v.lastIndex)); drawCircle(k, 3.dp.toPx(), o(v.lastIndex))
}

/** « Moyenne de la voiture » : ce que l'ordinateur de bord affichait à la fin du trajet. À poser dans une feuille. */
@Composable
internal fun SaisieMoyenne(conso: ConsoTrajet, dit: String?, enCours: Boolean, onEnregistrer: (Double) -> Unit) {
    var v by remember { mutableStateOf("") }
    val l = decimal(v)?.takeIf { it in ClientSante.L100_MIN..ClientSante.L100_MAX }
    TitreFeuille("Moyenne de la voiture", "Celle de l'ordinateur de bord à la fin de ce trajet")
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Champ(v, { v = it.take(5) }, "L/100 (ex. ${MotsSante.nombre(conso.corrigee, 1)})", clavier = KeyboardType.Decimal, erreur = v.isNotBlank() && l == null)
        Text(dit ?: if (v.isNotBlank() && l == null) ClientSante.HORS_BORNES else "Corrige la consommation jusqu'au prochain plein", style = sousVoiture.copy(color = if (dit != null || v.isNotBlank() && l == null) IgorColors.ambre else IgorColors.pale))
        Bouton("Enregistrer", { l?.let(onEnregistrer) }, Modifier.fillMaxWidth(), SorteBouton.PRINCIPAL, actif = l != null && !enCours)
    }
}
