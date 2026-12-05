package work.igor.telephone.cards.netmap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.NetMapCard
import work.igor.commun.reseau.Disposition
import work.igor.commun.reseau.Fiche
import work.igor.commun.reseau.Modele
import work.igor.commun.reseau.ModeSchema
import work.igor.commun.reseau.Pt
import work.igor.commun.reseau.SchemaReseau
import work.igor.commun.reseau.Trace
import work.igor.commun.reseau.Vue
import work.igor.commun.reseau.ajuster
import work.igor.commun.reseau.correspond
import work.igor.commun.reseau.deplacer
import work.igor.commun.reseau.disposer
import work.igor.commun.reseau.epaisseur
import work.igor.commun.reseau.estPale
import work.igor.commun.reseau.fiche
import work.igor.commun.reseau.figer
import work.igor.commun.reseau.fluxMontres
import work.igor.commun.reseau.implique
import work.igor.commun.reseau.liens
import work.igor.commun.reseau.premier
import work.igor.commun.reseau.refusMontres
import work.igor.commun.reseau.refusParBloc
import work.igor.commun.reseau.resume
import work.igor.commun.reseau.touche
import work.igor.commun.reseau.trace
import work.igor.telephone.Barlow
import work.igor.telephone.IgorColors
import work.igor.telephone.cards.CardColors
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.cards.Chip
import work.igor.telephone.cards.Frame
import work.igor.telephone.cards.Quiet
import work.igor.telephone.cards.rememberRead
import work.igor.telephone.cards.text
import kotlin.math.abs

/*
 * Le schéma du réseau complet (custom:igor-netmap-card), comme la carte du mur : OPNsense en haut, un bloc par
 * réseau, internet à droite ; par VLAN, en arbre ou libre ; zoom (deux doigts, « − + », « ajuster »), déplacement
 * (un doigt sur le fond), un appareil ou un bloc qui se déplace au doigt (le schéma passe en « libre ») ;
 * recherche, réseaux montrés, internet, trafic, refusé ; un toucher : la fiche. Relu toutes les `interval`
 * secondes (10 par défaut) par /site/app/lire. Tout ce qui décide est dans work.igor.commun.reseau.
 */

private val small = text.copy(fontSize = 12.sp, color = IgorColors.pale)
private val Choix = IgorColors.ambre
private val Refuse = CardColors.bad

/** Ce que l'on règle sur le schéma : gardé tant que l'application vit (comme la page, au mur). */
private data class Reglages(
    val mode: ModeSchema = ModeSchema.Vlan,
    val gardees: Map<String, Pt> = emptyMap(),
    val caches: Set<String> = emptySet(),
    /** Null : selon la largeur (un téléphone commence sans internet : la carte du monde le montre). */
    val internet: Boolean? = null,
    val trafic: Boolean = true,
    val refuse: Boolean = true,
)

private const val GARDE = "netmap-reglages"

@Composable
fun NetMapView(card: NetMapCard, env: CardEnv) {
    val lu = rememberRead("netmap", card.interval * 1000L, env) { it.read("nives.net_map") }
    val schema = remember(lu.value) { SchemaReseau.of(lu.value) }
    val modele = remember(schema, card.names) { schema?.let { Modele(it, card.names) } }
    var r by remember(env.data) { mutableStateOf(env.data.kept(GARDE) as? Reglages ?: Reglages()) }
    fun regle(n: Reglages) { r = n; env.data.keep(GARDE, n) }
    var vue by remember { mutableStateOf<Vue?>(null) }
    var sel by remember { mutableStateOf("") }
    var q by remember { mutableStateOf("") }

    Frame(card.title ?: "schéma · en direct") {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val w = maxWidth.value
            val h = if (maxWidth >= 600.dp) 520f else 420f
            val internet = r.internet ?: (w >= 600f)
            val d = remember(modele, r, w, internet) { modele?.let { disposer(it, r.mode, w, h, internet, r.caches, r.gardees) } }
            Column {
                if (modele != null && modele.schema.erreur == null && modele.schema.noeuds.isNotEmpty()) Text(resume(modele, r.caches), style = small, modifier = Modifier.padding(bottom = 6.dp))
                Outils(r, internet, modele, q,
                    onMode = { m -> regle(if (m == ModeSchema.Libre && r.mode != ModeSchema.Libre && d != null) r.copy(mode = m, gardees = r.gardees + figer(d)) else r.copy(mode = m)); vue = null },
                    onZoom = { f -> d?.let { vue = (vue ?: ajuster(it, w, h, true)).zoom(f, w / 2, h / 2) } },
                    onAjuster = { d?.let { vue = ajuster(it, w, h, false) } },
                    onReseau = { v -> regle(r.copy(caches = if (v in r.caches) r.caches - v else r.caches + v)) },
                    onInternet = { regle(r.copy(internet = !internet)) },
                    onTrafic = { regle(r.copy(trafic = !r.trafic)) },
                    onRefuse = { regle(r.copy(refuse = !r.refuse)) },
                    onCherche = { q = it.take(40) },
                    onTrouve = {
                        val m = modele; val dd = d
                        if (m != null && dd != null) premier(m, q, dd)?.let { id ->
                            sel = id
                            val p = dd.pos.getValue(id); val k = (vue ?: ajuster(dd, w, h, true)).k
                            vue = Vue(k, w / 2 - p.x * k, h / 2 - p.y * k)
                        }
                    },
                    onReinitialiser = { regle(Reglages(internet = r.internet)); vue = null },
                )
                val erreur = schema?.erreur
                when {
                    modele == null || d == null -> Scene(h) { Quiet("Lecture…", Modifier.padding(12.dp)) }
                    erreur != null -> Scene(h) { Quiet("Indisponible : $erreur", Modifier.padding(12.dp)) }
                    modele.schema.noeuds.isEmpty() -> Scene(h) { Quiet("Lecture…", Modifier.padding(12.dp)) }
                    else -> {
                        val v = vue ?: ajuster(d, w, h, true)
                        Dessin(modele, d, v, r, internet, sel, q, h,
                            onVue = { vue = it },
                            onToucher = { cible -> sel = if (cible == null || cible == sel) "" else cible },
                            onDeplacer = { cible, dx, dy ->
                                val base = if (r.mode == ModeSchema.Libre) r else r.copy(mode = ModeSchema.Libre, gardees = r.gardees + figer(d))
                                val dl = if (r.mode == ModeSchema.Libre) d else disposer(modele, ModeSchema.Libre, w, h, internet, r.caches, base.gardees)
                                regle(base.copy(gardees = deplacer(base.gardees, dl, modele, cible, dx, dy)))
                            },
                        )
                        FicheVue(fiche(modele, sel, fluxMontres(modele, d, r.caches, internet)), modele) { sel = it }
                    }
                }
            }
        }
    }
}

@Composable
private fun Scene(h: Float, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(10.dp)).background(IgorColors.fond).border(1.dp, IgorColors.trait, RoundedCornerShape(10.dp))) { content() }
}

@Composable
private fun Outils(
    r: Reglages, internet: Boolean, modele: Modele?, q: String,
    onMode: (ModeSchema) -> Unit, onZoom: (Float) -> Unit, onAjuster: () -> Unit, onReseau: (String) -> Unit,
    onInternet: () -> Unit, onTrafic: () -> Unit, onRefuse: () -> Unit, onCherche: (String) -> Unit, onTrouve: () -> Unit, onReinitialiser: () -> Unit,
) {
    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("Par VLAN", on = r.mode == ModeSchema.Vlan) { onMode(ModeSchema.Vlan) }
            Chip("Arbre", on = r.mode == ModeSchema.Arbre) { onMode(ModeSchema.Arbre) }
            Chip("Libre", on = r.mode == ModeSchema.Libre) { onMode(ModeSchema.Libre) }
            Spacer(Modifier.width(4.dp))
            Chip("−") { onZoom(1 / 1.25f) }
            Chip("+") { onZoom(1.25f) }
            Chip("ajuster") { onAjuster() }
            Spacer(Modifier.width(4.dp))
            Chip("internet", on = internet) { onInternet() }
            Chip("trafic", on = r.trafic) { onTrafic() }
            Chip("refusé", on = r.refuse) { onRefuse() }
            Chip("réinitialiser") { onReinitialiser() }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Recherche(q, onCherche, onTrouve)
            modele?.vlans?.forEach { v ->
                val c = CardColors.nets[modele.couleur(v).coerceAtLeast(0)]
                Chip(v.ifBlank { "?" }, colour = if (v in r.caches) c.copy(alpha = 0.35f) else c) { onReseau(v) }
            }
        }
    }
}

@Composable
private fun Recherche(q: String, onCherche: (String) -> Unit, onTrouve: () -> Unit) {
    Box(Modifier.widthIn(min = 130.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2).padding(horizontal = 10.dp, vertical = 6.dp)) {
        if (q.isEmpty()) Text("⌕ appareil…", style = text.copy(fontSize = 13.sp, color = IgorColors.sourd))
        BasicTextField(
            q, onCherche, singleLine = true, textStyle = text.copy(fontSize = 13.sp), cursorBrush = SolidColor(IgorColors.texte),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onTrouve() }),
            modifier = Modifier.width(130.dp),
        )
    }
}

/** Le dessin : les blocs, les liens, les flux, le refusé, les nœuds ; un doigt déplace ou choisit, deux doigts zooment. */
@Composable
private fun Dessin(
    m: Modele, d: Disposition, vue: Vue, r: Reglages, internet: Boolean, sel: String, q: String, h: Float,
    onVue: (Vue) -> Unit, onToucher: (String?) -> Unit, onDeplacer: (String, Float, Float) -> Unit,
) {
    val mesure = rememberTextMeasurer()
    val densite = LocalDensity.current
    // Le texte est écrit en unités du dessin : 10,5 comme le mur, agrandi avec le zoom.
    val taille = with(densite) { 10.5f.toSp() }
    val vueActuelle by rememberUpdatedState(vue)
    val disposition by rememberUpdatedState(d)
    val toucher by rememberUpdatedState(onToucher)
    val deplace by rememberUpdatedState(onDeplacer)
    val change by rememberUpdatedState(onVue)
    val flux = fluxMontres(m, d, r.caches, internet)
    val refus = refusMontres(m, d, r.caches, internet)
    Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(10.dp)).background(IgorColors.fond).border(1.dp, IgorColors.trait, RoundedCornerShape(10.dp))) {
        Canvas(Modifier.fillMaxWidth().height(h.dp).pointerInput(m) {
            val dp = density
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val v0 = vueActuelle
                val debut = v0.versDessin(down.position.x / dp, down.position.y / dp)
                val cible = touche(debut, m, disposition, v0.k)?.takeIf { it != "router" }
                var bouge = false; var deuxDoigts = false; var cumul = Offset.Zero
                while (true) {
                    val ev = awaitPointerEvent()
                    val presses = ev.changes.filter { it.pressed }
                    if (presses.isEmpty()) break
                    if (presses.size >= 2) {
                        deuxDoigts = true; bouge = true
                        val z = ev.calculateZoom(); val c = ev.calculateCentroid()
                        var v = vueActuelle
                        val dpan = presses.fold(Offset.Zero) { a, ch -> a + ch.positionChange() } / presses.size.toFloat()
                        v = v.deplace(dpan.x / dp, dpan.y / dp)
                        if (c != Offset.Unspecified) v = v.zoom(z, c.x / dp, c.y / dp)
                        change(v)
                    } else if (!deuxDoigts) {
                        val ch = presses.first()
                        val dlt = ch.positionChange()
                        cumul += dlt
                        if (!bouge && abs(cumul.x) + abs(cumul.y) < viewConfiguration.touchSlop) continue
                        val pas = if (!bouge) cumul else dlt
                        bouge = true
                        val v = vueActuelle
                        if (cible == null) change(v.deplace(pas.x / dp, pas.y / dp))
                        else deplace(cible, pas.x / dp / v.k, pas.y / dp / v.k)
                    }
                    ev.changes.forEach { if (it.positionChange() != Offset.Zero) it.consume() }
                }
                if (!bouge) toucher(cible ?: touche(debut, m, disposition, v0.k))
            }
        }) {
            withTransform({ translate(vue.x * densite.density, vue.y * densite.density); scale(vue.k * densite.density, vue.k * densite.density, Offset.Zero) }) {
                dessine(m, d, r, internet, sel, q, flux, refus, mesure, taille)
            }
        }
    }
}

private fun Pt.o() = Offset(x, y)

private fun DrawScope.dessine(
    m: Modele, d: Disposition, r: Reglages, internet: Boolean, sel: String, q: String,
    flux: List<work.igor.commun.reseau.Flux>, refus: List<work.igor.commun.reseau.Refus>, mesure: TextMeasurer, taille: TextUnit,
) {
    val selV = if (sel.startsWith("vlan:")) sel.removePrefix("vlan:") else ""
    fun couleur(v: String) = m.couleur(v).let { if (it < 0) CardColors.acc else CardColors.nets[it] }
    fun ecrit(t: String, x: Float, ybase: Float, c: Color, finAlignee: Boolean = false) {
        val l = mesure.measure(t, TextStyle(fontFamily = Barlow, fontSize = taille, color = c), maxLines = 1)
        val left = if (finAlignee) x - l.size.width else x
        drawText(l, topLeft = Offset(left, ybase - l.firstBaseline))
    }
    fun ligne(points: List<Pt>, c: Color, w: Float, effet: PathEffect? = null) {
        if (points.size < 2) return
        val p = Path().apply { moveTo(points[0].x, points[0].y); points.drop(1).forEach { lineTo(it.x, it.y) } }
        drawPath(p, c, style = Stroke(w, pathEffect = effet))
    }
    val vis = m.vlans.filter { it !in r.caches }
    // Les blocs (par VLAN, libre), leur en-tête et leur refusé.
    if (d.mode != ModeSchema.Arbre) {
        val badges = refusParBloc(m, refus, d)
        for (v in vis) {
            val b = d.blocs[v] ?: continue
            val c = couleur(v)
            drawRect(c.copy(alpha = 0.08f), Offset(b.x, b.y), Size(b.w, b.h))
            drawRect(c.copy(alpha = 0.13f), Offset(b.x, b.y), Size(b.w, 26f))
            drawRect(if (selV == v) Choix else c, Offset(b.x, b.y), Size(b.w, b.h), style = Stroke(1f))
            ecrit(v.uppercase(), b.x + 18f, b.y + 17f, c)
            val n = m.appareils.getValue(v).size
            val droite = (m.passerelles[v]?.takeIf { it.isNotBlank() }?.let { "$it · " } ?: "") + n
            ecrit(if (18 + v.length * 7.2 + 14 + droite.length * 6.4 + 8 > b.w) "$n" else droite, b.x + b.w - 8f, b.y + 17f, IgorColors.pale, finAlignee = true)
            badges[v]?.let { ecrit("refusé ×$it", b.x + b.w - 8f, b.y + b.h - 6f, Refuse, finAlignee = true) }
        }
    }
    // Les liens fixes, internet en pointillés.
    liens(m, d, r.caches).forEach { ligne(it, IgorColors.trait, 1.2f) }
    val hub = d.pos["net:hub"]; val routeur = d.pos["router"]
    if (hub != null && routeur != null) {
        ligne(listOf(routeur, hub), IgorColors.sourd, 1.2f, PathEffect.dashPathEffect(floatArrayOf(3f, 3f)))
        m.distants.forEach { rm -> d.pos[rm.id]?.let { p -> ligne(listOf(Pt(hub.x, hub.y + 12f), Pt(hub.x, p.y), Pt(p.x - 6f, p.y)), IgorColors.trait, 1.2f) } }
    }
    // Les flux, par OPNsense, épais selon le trafic.
    if (r.trafic) {
        val plusGros = flux.maxOfOrNull { it.octets } ?: 1.0
        for (e in flux) {
            val t = trace(e.a, e.b, m, d) ?: continue
            val on = implique(e.a, e.b, sel, m)
            val c = couleur(m.vlanDe(e.a)).copy(alpha = if (!on) 0.12f else if (sel.isNotEmpty()) 1f else 0.45f)
            chemin(t, c, epaisseur(e.octets, plusGros), null)
        }
    }
    // Ce que le pare-feu a refusé : des tirets.
    if (r.refuse) for (e in refus) {
        val t = trace(e.a, e.b, m, d) ?: continue
        val on = implique(e.a, e.b, sel, m)
        chemin(t, Refuse.copy(alpha = if (on) 0.85f else 0.12f), (1 + minOf(2.5, kotlin.math.log10(1.0 + e.nombre))).toFloat(), PathEffect.dashPathEffect(floatArrayOf(5f, 5f)))
    }
    // Les moyeux de l'arbre.
    if (d.mode == ModeSchema.Arbre) for (v in vis) {
        val p = d.moyeux[v] ?: continue
        val c = couleur(v)
        drawCircle(c.copy(alpha = 0.2f), 11f, p.o())
        drawCircle(if (selV == v) Choix else c, 11f, p.o(), style = Stroke(2f))
        ecrit(v, p.x + 16f, p.y - 9f + 4f, c)
        ecrit((m.passerelles[v] ?: "") + " · " + m.appareils.getValue(v).size, p.x + 16f, p.y + 19f, IgorColors.pale)
    }
    // Les nœuds.
    fun anneau(id: String, p: Pt, r0: Float) {
        val n = m.parId[id] ?: return
        if (sel == id) drawCircle(Choix, r0 + 3f, p.o(), style = Stroke(2.5f))
        else if (correspond(m, n, q)) drawCircle(CardColors.acc, r0 + 3f, p.o(), style = Stroke(2.5f))
    }
    routeur?.let { p ->
        drawCircle(IgorColors.fond, 17f, p.o()); drawCircle(if (sel == "router") Choix else IgorColors.texte, 17f, p.o(), style = Stroke(2f))
        // L'œil d'Igor au cœur du routeur.
        drawCircle(IgorColors.rouge, 8.2f, p.o(), style = Stroke(2.8f)); drawCircle(IgorColors.rouge, 3.6f, p.o())
        ecrit("OPNsense", p.x + 22f, p.y - 8f + 4f, IgorColors.texte)
    }
    if (hub != null) {
        drawCircle(if (sel == "net:hub") Choix else IgorColors.pale, 12f, hub.o(), style = Stroke(1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 2f))))
        ecrit("internet", hub.x + 18f, hub.y + 4f, IgorColors.texte)
        m.distants.forEach { n ->
            val p = d.pos[n.id] ?: return@forEach
            val pale = estPale(n.id, sel, m)
            drawCircle(IgorColors.pale.copy(alpha = if (pale) 0.2f else 1f), 5f, p.o(), style = Stroke(1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 2f))))
            anneau(n.id, p, 5f)
            ecrit(m.nom(n).take(20) + (if (n.cc.isNotEmpty()) " · ${n.cc}" else ""), p.x + 10f, p.y + 4f, IgorColors.pale.copy(alpha = if (pale) 0.3f else 1f))
        }
    }
    for (v in vis) for (n in m.appareils.getValue(v)) {
        val p = d.pos[n.id] ?: continue
        val pale = estPale(n.id, sel, m)
        val a = if (pale) 0.15f else 1f
        drawCircle(couleur(v).copy(alpha = a), 6f, p.o())
        val vpn = n.vpn
        if (vpn != null) drawCircle((if (vpn.enLigne) CardColors.ok else IgorColors.sourd).copy(alpha = a), 10f, p.o(), style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 2f))))
        anneau(n.id, p, if (vpn != null) 10f else 6f)
        val nom = m.nom(n)
        val etiquette = (if (nom.length > 24) nom.take(23) + "…" else nom) + (vpn?.let { if (it.enLigne) " ↗ " + it.cc.ifBlank { "dehors" } else " · hors ligne" } ?: "")
        val terne = nom == n.ip || (vpn != null && !vpn.enLigne)
        ecrit(etiquette, p.x + if (vpn != null) 14f else 11f, p.y + 4f, (if (terne) IgorColors.sourd else IgorColors.pale).copy(alpha = if (pale) 0.3f else 1f))
    }
}

private fun DrawScope.chemin(t: Trace, c: Color, w: Float, effet: PathEffect?) {
    val p = Path()
    when (t) {
        is Trace.Courbe -> { p.moveTo(t.a.x, t.a.y); p.quadraticTo(t.c.x, t.c.y, t.b.x, t.b.y) }
        is Trace.Ligne -> { p.moveTo(t.points[0].x, t.points[0].y); t.points.drop(1).forEach { p.lineTo(it.x, it.y) } }
    }
    drawPath(p, c, style = Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round, pathEffect = effet))
}

/** La fiche, sous le schéma : un toucher sur une ligne choisit ce qu'elle nomme. */
@Composable
private fun FicheVue(f: Fiche, m: Modele, onChoix: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(f.titre, style = text.copy(fontSize = 15.sp))
        f.sous.forEach { Text(it, style = small, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        f.sections.forEach { s ->
            s.titre?.let { Text(it.uppercase(), style = small.copy(fontSize = 11.sp, color = IgorColors.sourd, letterSpacing = 1.sp), modifier = Modifier.padding(top = 10.dp, bottom = 3.dp)) }
            s.vide?.let { Text(it, style = small) }
            s.lignes.forEach { l ->
                Row(
                    Modifier.fillMaxWidth().let { mm -> l.va?.let { va -> mm.clickable(role = Role.Button) { onChoix(va) } } ?: mm }.padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    l.vlan?.let { v -> Box(Modifier.size(8.dp).clip(CircleShape).background(CardColors.nets[m.couleur(v).coerceAtLeast(0)])); Spacer(Modifier.width(6.dp)) }
                    Text(l.gauche, style = text.copy(fontSize = 13.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (l.droite.isNotEmpty()) Text(l.droite, style = small, modifier = Modifier.padding(start = 6.dp))
                }
            }
            s.alertes.forEach { Text(it, style = small.copy(color = IgorColors.ambre)) }
            s.pied?.let { Text(it, style = small.copy(color = IgorColors.sourd), modifier = Modifier.padding(top = 6.dp)) }
        }
    }
}
