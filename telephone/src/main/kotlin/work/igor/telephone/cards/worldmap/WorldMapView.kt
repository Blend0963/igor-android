package work.igor.telephone.cards.worldmap

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.WorldMapCard
import work.igor.commun.reseau.CarteDns
import work.igor.commun.reseau.Fenetre
import work.igor.commun.reseau.Fond
import work.igor.commun.reseau.Pt
import work.igor.commun.reseau.VueMonde
import work.igor.commun.reseau.paysTouche
import work.igor.commun.reseau.vueMonde
import work.igor.telephone.IgorColors
import work.igor.telephone.R
import work.igor.telephone.cards.CardColors
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.cards.Chip
import work.igor.telephone.cards.Frame
import work.igor.telephone.cards.Meter
import work.igor.telephone.cards.Quiet
import work.igor.telephone.cards.dataOf
import work.igor.telephone.cards.rememberRead
import work.igor.telephone.cards.text
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * La carte du monde des connexions (custom:igor-map-card), comme la carte du mur : un arc de la maison vers
 * chaque pays où pointent les réponses DNS des `minutes` passées, épais selon leur nombre ; « − + », l'Europe,
 * le monde, deux doigts pour zoomer, un doigt pour glisser ; un toucher sur un pays ou sa ligne : ses appareils,
 * ses opérateurs, ses domaines. Relue toutes les `interval` secondes (30 par défaut) par /site/app/lire.
 * Le fond (Natural Earth, domaine public) est embarqué : res/raw/igor_world.json, le fichier du mur.
 */

private val small = text.copy(fontSize = 12.sp, color = IgorColors.pale)

/** Le fond et son contour, lus une fois pour toute l'application. */
private object Monde {
    @Volatile private var lu: Pair<Fond, Path>? = null

    fun de(c: Context): Pair<Fond, Path>? = lu ?: synchronized(this) {
        lu ?: runCatching {
            val fond = Fond.of(c.resources.openRawResource(R.raw.igor_world).bufferedReader().use { it.readText() }) ?: return null
            (fond to PathParser().parsePathString(fond.terres).toPath()).also { lu = it }
        }.getOrNull()
    }
}

@Composable
fun WorldMapView(card: WorldMapCard, env: CardEnv) {
    val contexte = LocalContext.current
    val monde = remember { Monde.de(contexte) }
    val lu = rememberRead("dnsmap:${card.minutes}", card.interval * 1000L, env) { it.read("nives.dns_map", dataOf("minutes" to card.minutes)) }
    val carte = remember(lu.value) { CarteDns.of(lu.value) }
    var sel by remember { mutableStateOf("") }
    var fenetre by remember { mutableStateOf(Fenetre.MONDE) }
    val vue = remember(carte, monde, sel, card.names) { vueMonde(carte, monde?.first, card.names, sel) }

    Frame(card.title ?: "le monde · ${card.minutes} min") {
        if (vue.resume.isNotEmpty()) Text(vue.resume, style = small, modifier = Modifier.padding(bottom = 6.dp))
        Carte(vue, monde?.second, fenetre, sel, card.animate, onFenetre = { fenetre = it }, onPays = { cc -> sel = if (cc == null || cc == sel) "" else cc })
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            vue.vide?.let { Quiet(it) }
            vue.lignes.forEach { l ->
                Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { sel = if (sel == l.cc) "" else l.cc }.padding(vertical = 3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.nom, style = text.copy(fontSize = 13.sp, color = if (l.cc == sel) IgorColors.ambre else IgorColors.texte),
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${l.nombre}", style = small)
                    }
                    Meter(l.part, CardColors.acc, Modifier.padding(top = 2.dp))
                }
            }
            vue.detail?.let { dt ->
                Text(dt.titre, style = text.copy(fontSize = 14.sp), modifier = Modifier.padding(top = 10.dp))
                dt.parties.forEach { (titre, lignes) ->
                    Text(titre.uppercase(), style = small.copy(fontSize = 11.sp, color = IgorColors.sourd, letterSpacing = 1.sp), modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                    lignes.forEach { Text(it, style = text.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(vue.note, style = small.copy(fontSize = 10.sp, color = IgorColors.sourd))
                // L'attribution que demandent les bases de DB-IP (CC BY 4.0) ; Natural Earth pour le fond.
                Text("IP Geolocation by DB-IP · Natural Earth", style = small.copy(fontSize = 10.sp, color = IgorColors.sourd))
            }
        }
    }
}

@Composable
private fun Carte(vue: VueMonde, terres: Path?, fenetre: Fenetre, sel: String, anime: Boolean, onFenetre: (Fenetre) -> Unit, onPays: (String?) -> Unit) {
    val phase = if (anime) {
        val t = rememberInfiniteTransition(label = "arcs")
        t.animateFloat(0f, -11f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "tirets").value
    } else 0f
    val f by rememberUpdatedState(fenetre)
    val change by rememberUpdatedState(onFenetre)
    val choisit by rememberUpdatedState(onPays)
    val arcs by rememberUpdatedState(vue.arcs)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val h = max(160f, min(maxWidth.value * 150f / 360f * 1.25f, 420f))
        Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(10.dp)).background(IgorColors.fond).border(1.dp, IgorColors.trait, RoundedCornerShape(10.dp))) {
            Canvas(Modifier.fillMaxWidth().height(h.dp).pointerInput(Unit) {
                // Comme « meet » en SVG : la fenêtre entière, centrée.
                fun echelle(w: Fenetre) = min(size.width / w.w, size.height / w.h)
                fun versMonde(o: Offset, w: Fenetre): Pt {
                    val s = echelle(w)
                    return Pt(w.x - (size.width / s - w.w) / 2 + o.x / s, w.y - (size.height / s - w.h) / 2 + o.y / s)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var bouge = false; var cumul = Offset.Zero
                    while (true) {
                        val ev = awaitPointerEvent()
                        val presses = ev.changes.filter { it.pressed }
                        if (presses.isEmpty()) break
                        val w = f
                        val s = echelle(w)
                        if (presses.size >= 2) {
                            bouge = true
                            val z = ev.calculateZoom(); val c = ev.calculateCentroid()
                            if (z > 0f && c != Offset.Unspecified) { val p = versMonde(c, w); change(w.zoom(1f / z, p.x, p.y)) }
                        } else {
                            val dlt = presses.first().positionChange()
                            cumul += dlt
                            if (!bouge && abs(cumul.x) + abs(cumul.y) < viewConfiguration.touchSlop) continue
                            val pas = if (!bouge) cumul else dlt
                            bouge = true
                            change(w.deplace(-pas.x / s, -pas.y / s))
                        }
                        ev.changes.forEach { if (it.positionChange() != Offset.Zero) it.consume() }
                    }
                    if (!bouge) {
                        val w = f
                        choisit(paysTouche(versMonde(down.position, w), arcs, 14f / echelle(w)))
                    }
                }
            }) {
                val s = min(size.width / fenetre.w, size.height / fenetre.h)
                val ox = (size.width - fenetre.w * s) / 2 - fenetre.x * s
                val oy = (size.height - fenetre.h * s) / 2 - fenetre.y * s
                val zs = max(fenetre.w / 360f, 0.15f)
                withTransform({ translate(ox, oy); scale(s, s, Offset.Zero) }) {
                    terres?.let {
                        drawPath(it, IgorColors.trait)
                        drawPath(it, IgorColors.sourd.copy(alpha = 0.6f), style = Stroke(1f / s))
                    }
                    // Les arcs, du plus petit au plus grand ; leur épaisseur en points d'écran, quel que soit le zoom.
                    vue.arcs.asReversed().forEach { a ->
                        val choisi = a.cc == sel
                        val c = if (choisi) IgorColors.ambre else CardColors.acc
                        a.controle?.let { k ->
                            val p = Path().apply { moveTo(a.de.x, a.de.y); quadraticTo(k.x, k.y, a.vers.x, a.vers.y) }
                            val w = a.epaisseur * density / s
                            drawPath(p, c.copy(alpha = if (choisi) 1f else 0.75f), style = Stroke(w, cap = StrokeCap.Round,
                                pathEffect = if (anime) PathEffect.dashPathEffect(floatArrayOf(4f * density / s, 7f * density / s), phase * density / s) else null))
                        }
                        drawCircle(c, a.rayon * zs, Offset(a.vers.x, a.vers.y))
                    }
                    val m = vue.maison
                    drawCircle(IgorColors.texte.copy(alpha = 0.5f), 2.4f * zs, Offset(m.x, m.y), style = Stroke(0.3f * zs))
                    drawCircle(IgorColors.texte, 0.9f * zs, Offset(m.x, m.y))
                }
            }
            Row(Modifier.align(Alignment.TopEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Chip("−") { onFenetre(fenetre.zoom(1.5f)) }
                Chip("+") { onFenetre(fenetre.zoom(1 / 1.5f)) }
                Chip("Europe", on = fenetre == Fenetre.EUROPE) { onFenetre(Fenetre.EUROPE) }
                Chip("monde", on = fenetre == Fenetre.MONDE) { onFenetre(Fenetre.MONDE) }
            }
        }
    }
}
