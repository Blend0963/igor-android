package work.igor.telephone.page205

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.ecran.MesuresCroquis
import work.igor.commun.maquette.AppareilsMaquette
import work.igor.commun.maquette.PageMaquette
import work.igor.commun.maquette.Pastille
import work.igor.commun.maquette.Placable
import work.igor.commun.maquette.Place3
import work.igor.commun.maquette.Placer
import work.igor.commun.maquette.PlanMaison
import work.igor.telephone.Haptics
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.maquette.LocalPlacables
import work.igor.telephone.maquette.MaquettePrete
import work.igor.telephone.maquette.MaquetteVue
import work.igor.telephone.maquette.PlanMaquette
import work.igor.telephone.maquette.Projection
import work.igor.telephone.maquette.RondPastille
import work.igor.telephone.maquette.airPastille
import work.igor.telephone.maquette.bordABord
import work.igor.telephone.maquette.parSonMilieu
import work.igor.telephone.maquette.tailleDe
import work.igor.telephone.maquette.trait
import work.igor.telephone.margesBas
import work.igor.telephone.margesHaut
import work.igor.theme.mouvementOuRien
import work.igor.theme.verre
import work.igor.theme.animationsReduites
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * « Placer » (croquis 208) : les lampes, les appareils et les meubles se posent du doigt sur la maquette, comme au mur. Tout se
 * passe sur une copie : « Annuler » la jette, « Terminé » l'enregistre sur le site, et le mur la relit.
 */

/** Ce qu'on est en train de placer, parti de la maquette [source] à la révision [rev]. */
@Stable
internal class EtatPlacer(val source: MaquettePrete, val rev: String) {
    val prete = source.copie()
    private val depart = source.geometrie.plan
    var plan by mutableStateOf(depart); private set
    var meubles by mutableStateOf(false); private set
    var choisi by mutableStateOf<String?>(null); private set
    var meuble by mutableStateOf<Int?>(null); private set
    /** L'appareil sous le doigt ; [duBac] : il en vient ; [dehors] : lâché là, il y retourne. */
    var tenu by mutableStateOf<String?>(null); private set
    var duBac by mutableStateOf(false); private set
    var dehors by mutableStateOf(false); private set
    val change: Boolean get() = Placer.arrondi(plan) != Placer.arrondi(depart)
    /** Ce qui était posé à l'ouverture : retiré, il va au bac même si le site ne le nomme pas. */
    val poses: Set<String> = depart.places.keys

    fun outil(meubles: Boolean) { if (meubles != this.meubles) { this.meubles = meubles; choisi = null; meuble = null } }
    fun touche(id: String) { choisi = id }

    fun prend(id: String, duBac: Boolean = false) { choisi = id; tenu = id; this.duBac = duBac; dehors = false }
    /** L'appareil tenu passe en ([x], [y]) du plan. */
    fun mene(x: Float, y: Float) {
        val id = tenu ?: return
        val p = Placer.pose(plan, x, y, hauteur(id)); dehors = p.dehors
        plan = plan.copy(places = plan.places + (id to p.place))
    }
    fun lache() { val id = tenu ?: return; tenu = null; duBac = false; if (dehors) retire(id); dehors = false }
    fun retire(id: String) { plan = plan.copy(places = plan.places - id); if (choisi == id) choisi = null }

    fun hauteur(id: String): Float = plan.places[id]?.z ?: Placer.hauteurDeDepart(id)
    fun hauteur(id: String, z: Float) { val p = plan.places[id] ?: return; plan = plan.copy(places = plan.places + (id to Place3(p.x, p.y, z))) }

    fun prendMeuble(m: Int) { meuble = m }
    fun glisse(dx: Float, dy: Float) { bouge(Placer.glisse(plan, meuble ?: return, dx, dy)) }
    fun tourne() { bouge(Placer.tourne(plan, meuble ?: return)); quarts++ }
    var quarts by mutableStateOf(0); private set
    private fun bouge(p: PlanMaison) { plan = p; prete.bouge(p) }

    /** Ce qui partira : au dixième, comme le site le gardera ; la maquette montre alors exactement cela. */
    fun arrondi(): PlanMaison { bouge(Placer.arrondi(plan)); return plan }
}

/** L'écran « Placer », entier, par-dessus la page de la maison. */
@Composable
internal fun EcranPlacer(e: EtatPlacer, env: CardEnv, onFini: () -> Unit) {
    val ctx = LocalContext.current; val portee = rememberCoroutineScope()
    val deplie = LocalForme.current.deplie; val marge = if (deplie) 44.u else 28.u
    val essai = LocalPlacables.current
    var liste by remember(e) { mutableStateOf(essai) }
    var lue by remember(e) { mutableStateOf(essai != null) }
    LaunchedEffect(e) { if (!lue) { liste = PlanMaquette.appareils(ctx); lue = true } }
    var refus by remember(e) { mutableStateOf<String?>(null) }
    var envoi by remember(e) { mutableStateOf(false) }
    fun termine() {
        if (envoi) return
        if (!e.change) return onFini()
        envoi = true; refus = null
        val neuf = e.arrondi()
        portee.launch {
            withContext(Dispatchers.Default) { e.prete.ombres(neuf) }
            refus = PlanMaquette.enregistre(ctx, e.prete, neuf, e.source, e.rev); envoi = false
            if (refus == null) { env.onDire("Enregistré : le mur est à jour aussi."); onFini() }
        }
    }
    if (LocalOnBackPressedDispatcherOwner.current != null) BackHandler { if (!envoi) onFini() }

    val haut = maxOf(MesuresCroquis.ONGLETS_HAUT.u, margesHaut().asPaddingValues().calculateTopPadding() + 4.dp)
    val bas = margesBas().asPaddingValues().calculateBottomPadding() + 20.u
    val sousTitre = haut + MesuresCroquis.ONGLETS_HAUTEUR.u + 6.u + if (refus != null) 34.u else 0.dp
    val liens = remember(e) { LiensPlacer() }; val colonne = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Text("Placer", style = mots(50, Tons.clair, FontWeight.Light), maxLines = 1, modifier = Modifier.padding(start = marge, top = haut))
        Row(Modifier.align(Alignment.TopEnd).padding(top = haut - 2.u, end = marge), horizontalArrangement = Arrangement.spacedBy(14.u)) {
            Pilule("Annuler", hauteur = 80, actif = !envoi, onClick = onFini)
            Pilule("Terminé", ton = TonPilule.FORT, hauteur = 80, actif = !envoi, onClick = ::termine)
        }
        refus?.let { Text(it, style = mots(21, Tons.ambre), modifier = Modifier.padding(start = marge, end = marge, top = haut + MesuresCroquis.ONGLETS_HAUTEUR.u)) }
        if (!deplie) BoxWithConstraints(Modifier.fillMaxSize().padding(start = marge, end = marge, top = sousTitre, bottom = bas)) {
            // Les cartes gardent leur place ; la maquette prend le reste, jusqu'à sa taille du croquis.
            val trou = (maxHeight - 476.u).coerceIn(360.u, 806.u)
            Column(Modifier.fillMaxSize()) {
                Outils(e)
                Trou(e, env, liens, liste, Modifier.padding(top = 14.u).bordABord(28.u).height(trou))
                Column(Modifier.weight(1f).verticalScroll(colonne).padding(top = 14.u), verticalArrangement = Arrangement.spacedBy(18.u)) { Cartes(e, env, liens, liste, lue, colonne) }
            }
        } else Row(Modifier.fillMaxSize().padding(start = marge, end = marge, top = sousTitre), horizontalArrangement = Arrangement.spacedBy(14.u)) {
            BoxWithConstraints(Modifier.width(760.u).fillMaxHeight().padding(bottom = bas)) {
                val trou = (maxHeight - 94.u).coerceIn(240.u, 1220.u)
                Column { Outils(e); Trou(e, env, liens, liste, Modifier.padding(top = 14.u).bordABord(44.u).height(trou)) }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(colonne).heightIn(min = maxHeight).padding(bottom = min(180f, maxHeight.value / LocalUnite.current * .15f).u),
                    verticalArrangement = Arrangement.spacedBy(18.u, Alignment.CenterVertically),
                ) { Cartes(e, env, liens, liste, lue, colonne) }
            }
        }
    }
}

/** Ce que le bac et la maquette partagent pendant un geste : où est la maquette, et comment elle se projette. */
private class LiensPlacer { var trou: LayoutCoordinates? = null; var projection: Projection? = null }

@Composable
private fun Outils(e: EtatPlacer) = Segments(listOf("Lampes et appareils", "Meubles"), if (e.meubles) 1 else 0, hauteur = 66) { e.outil(it == 1) }

@Composable
private fun pastilles(places: Map<String, Place3>, env: CardEnv, liste: List<Placable>?): List<Pastille> =
    remember(places, env.states, liste) { AppareilsMaquette.aPlacer(places, env.states, liste.orEmpty().associate { it.id to it.nom }) }

@Composable
private fun Trou(e: EtatPlacer, env: CardEnv, liens: LiensPlacer, liste: List<Placable>?, modifier: Modifier) {
    val vue = LocalView.current
    val plan = e.plan
    val lampes = remember(plan.places, env.states) { AppareilsMaquette.lampes(plan, env.states) }
    // L'ombre au pied des meubles : refaite une fois le meuble lâché.
    var ombres by remember(e) { mutableStateOf(0) }; val portee = rememberCoroutineScope()
    fun refais() { val p = e.plan; portee.launch { withContext(Dispatchers.Default) { e.prete.ombres(p) }; ombres++ } }
    LaunchedEffect(e, e.quarts) { if (e.quarts > 0) refais() }
    Box(modifier.onPlaced { liens.trou = it }.pointerInput(e) {
        awaitEachGesture {
            val d = awaitFirstDown(pass = PointerEventPass.Initial)
            val pr = liens.projection
            if (!e.meubles || pr == null) return@awaitEachGesture
            val m = Placer.meubleSous(e.plan) { z -> pr.sol(d.position, z) } ?: return@awaitEachGesture
            // Le meuble sous le doigt le suit ; ailleurs, la maquette tourne.
            Haptics.touch(vue); e.prendMeuble(m); d.consume()
            var avant = pr.sol(d.position, 0f); var bouge = false; val seuil = viewConfiguration.touchSlop
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial); ev.changes.forEach { it.consume() }
                val c = ev.changes.firstOrNull { it.id == d.id } ?: break
                if (!c.pressed) break
                if (!bouge && (c.position - d.position).getDistance() < seuil) continue
                val s = pr.sol(c.position, 0f) ?: continue
                bouge = true
                avant?.let { a -> e.glisse(s.first - a.first, s.second - a.second) }
                avant = s
            }
            if (bouge) refais()
        }
    }) {
        MaquetteVue(
            e.prete, Placer.ANGLE, lampes, AppareilsMaquette.jour(env.states, env.now().hour), AppareilsMaquette.volet(plan, env.states), true, Modifier.fillMaxSize(),
            depart = PageMaquette.MAISON.angle, revient = false, tenue = e.tenu, change = plan.meubles to ombres,
        ) { projection ->
            liens.projection = projection
            if (!e.meubles) pastilles(plan.places, env, liste).forEach { p -> key(p.id) { PastilleAPlacer(e, p, projection, liens) } }
        }
    }
}

/** Une pastille qu'on déplace : prise où on la touche, puis levée au-dessus du doigt dans les premiers millimètres. */
@Composable
private fun BoxScope.PastilleAPlacer(e: EtatPlacer, p: Pastille, projection: Projection, liens: LiensPlacer) {
    val vue = LocalView.current; val u = with(androidx.compose.ui.platform.LocalDensity.current) { 1.u.toPx() }
    val tenue = e.tenu == p.id; val choisie = e.choisi == p.id
    var appuyee by remember { mutableStateOf(false) }
    val taille by animateFloatAsState(if (tenue || appuyee) 74f else tailleDe(p).toFloat(), mouvementOuRien(150, animationsReduites()), label = "tenue")
    val place by rememberUpdatedState(p.place)
    var ici by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val air = airPastille(tailleDe(p).u)
    Box(
        Modifier.align(Alignment.TopStart).zIndex(if (tenue) 3f else if (choisie) 1f else 0f).offset {
            val o = projection.ecran(p.place.x, p.place.y, p.place.z)
            if (o == null) IntOffset(-10_000, 0) else IntOffset(o.x.roundToInt(), o.y.roundToInt())
        }.parSonMilieu().size(taille.u + air * 2).onPlaced { ici = it }.semantics { contentDescription = p.nom; stateDescription = p.detail; selected = choisie }
            .pointerInput(e, projection) {
                fun auTrou(o: Offset): Offset? { val t = liens.trou; val m = ici; return if (t != null && m != null && t.isAttached && m.isAttached) t.localPositionOf(m, o) else null }
                awaitEachGesture {
                    val d = awaitFirstDown(); d.consume()
                    val doigt0 = auTrou(d.position) ?: return@awaitEachGesture
                    val milieu = projection.ecran(place.x, place.y, place.z) ?: return@awaitEachGesture
                    Haptics.touch(vue); e.touche(p.id); appuyee = true
                    val ecart = milieu - doigt0; var leve = 0f; var bouge = false
                    try {
                        while (true) {
                            val ev = awaitPointerEvent(); ev.changes.forEach { it.consume() }
                            val c = ev.changes.firstOrNull { it.id == d.id } ?: break
                            if (!c.pressed) break
                            val o = auTrou(c.position) ?: continue
                            val n = (o - doigt0).getDistance() / u
                            if (!bouge && n < 6f) continue
                            if (!bouge) { bouge = true; e.prend(p.id) }
                            leve = maxOf(leve, min(1f, n / Placer.MONTEE))
                            projection.sol(Offset(o.x + ecart.x * (1 - leve), o.y + ecart.y * (1 - leve) - Placer.LEVEE * u * leve), e.hauteur(p.id))?.let { (x, y) -> e.mene(x, y) }
                        }
                    } finally { appuyee = false; if (bouge) e.lache() }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val anneau = 4.u; val loin = 7.u
        RondPastille(p, taille.u, Modifier.graphicsLayer { alpha = if (tenue && e.dehors) .4f else 1f; compositingStrategy = CompositingStrategy.ModulateAlpha }.then(if (!choisie) Modifier else Modifier.drawBehind {
            drawCircle(Tons.clair, size.minDimension / 2 + loin.toPx() + anneau.toPx() / 2, style = Stroke(anneau.toPx()))
        }))
    }
}

/** Les deux cartes : ce qui reste à placer, et ce qu'on a choisi. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Cartes(e: EtatPlacer, env: CardEnv, liens: LiensPlacer, liste: List<Placable>?, lue: Boolean, defileColonne: ScrollState) {
    if (e.meubles) {
        CartePlacer(158) { Vide("Les murs", "Les murs, la cuisine et la salle de bain viennent de votre plan : ils ne bougent pas ici.") }
        CartePlacer(206) {
            val m = e.meuble
            if (m == null) Vide("Un meuble", "Touchez un meuble et faites-le glisser.")
            else {
                EnTeteChoix(e.plan.groupes[m].nom.ifEmpty { "Meuble" }, "") { Pilule("Tourner", trait = Traits205.repetition, hauteur = 80) { e.tourne() } }
                Explique("Un quart de tour à chaque appui.")
            }
        }
        return
    }
    CartePlacer(158) {
        Etiquette("À placer · faites glisser sur le plan")
        val ids = (liste.orEmpty().map { it.id } + e.poses).distinct().filter { it !in e.plan.places || (it == e.tenu && e.duBac) }
        val defile = rememberScrollState()
        val reste = pastilles(ids.associateWith { Place3(0f, 0f, 0f) }, env, liste)
        when {
            reste.isNotEmpty() && LocalForme.current.deplie -> FlowRow(Modifier.padding(top = 12.u), horizontalArrangement = Arrangement.spacedBy(26.u), verticalArrangement = Arrangement.spacedBy(14.u)) { reste.forEach { p -> key(p.id) { DuBac(e, p, liens, defileColonne) } } }
            reste.isNotEmpty() -> Row(Modifier.padding(top = 12.u).bordABord(26.u).horizontalScroll(defile, enabled = defile.maxValue in 1 until Int.MAX_VALUE).padding(horizontal = 26.u), horizontalArrangement = Arrangement.spacedBy(26.u)) { reste.forEach { p -> key(p.id) { DuBac(e, p, liens, defile) } } }
            else -> Box(Modifier.padding(top = 12.u).heightIn(min = 76.u), contentAlignment = Alignment.CenterStart) {
                Text(if (!lue) "Je cherche vos appareils…" else if (liste == null) "La liste de vos appareils ne vient pas. Ceux du plan se déplacent quand même." else "Tout est placé.", style = mots(25, Tons.chiffre, ligne = 1.4f))
            }
        }
    }
    CartePlacer(206) {
        val p = e.choisi?.let { id -> e.plan.places[id]?.let { pastilles(mapOf(id to it), env, liste).first() } }
        if (p == null) Vide("Un appareil", "Touchez une pastille du plan et faites-la glisser là où l'appareil est vraiment.")
        else {
            val piece = Placer.piece(e.plan, p.place.x, p.place.y).lowercase()
            EnTeteChoix(p.nom, if (e.tenu == p.id && e.dehors) "lâchez pour le retirer" else if (piece == p.nom.lowercase()) "" else piece) { Pilule("Retirer", hauteur = 80) { e.retire(p.id) } }
            Segments(Placer.HAUTEURS.map { it.first }, Placer.HAUTEURS.indexOfFirst { abs(it.second - p.place.z) < .5f }, hauteur = 66) { e.hauteur(p.id, Placer.HAUTEURS[it].second) }
        }
    }
}

@Composable
private fun CartePlacer(hauteur: Int, contenu: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().verre(36.u).heightIn(min = hauteur.u).padding(horizontal = 26.u, vertical = 20.u)) { contenu() }

@Composable
private fun Vide(titre: String, texte: String) { Etiquette(titre); Explique(texte) }

@Composable
private fun Explique(texte: String) = Text(texte, style = mots(25, Tons.chiffre, ligne = 1.4f), modifier = Modifier.padding(top = 12.u))

/** Le nom de ce qu'on a choisi, où il est, et son bouton. */
@Composable
private fun EnTeteChoix(nom: String, ou: String, bouton: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(bottom = 16.u), verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.weight(1f)) {
        Text(nom, style = mots(40, Tons.clair, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
        if (ou.isNotEmpty()) Text(ou, style = mots(25, Tons.pale), maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 16.u).alignByBaseline())
    }
    Spacer(Modifier.width(16.u)); bouton()
}

/**
 * Un appareil du bac. Le doigt qui part vers le plan (vers le haut, plié ; de côté, déplié), ou qui le tient un instant, l'emporte ;
 * dans l'autre sens, il fait défiler le bac, s'il y a une suite.
 */
@Composable
private fun DuBac(e: EtatPlacer, p: Pastille, liens: LiensPlacer, defile: ScrollState) {
    val vue = LocalView.current; val u = with(androidx.compose.ui.platform.LocalDensity.current) { 1.u.toPx() }
    val deplie = LocalForme.current.deplie
    var ici by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var pris by remember { mutableStateOf(false) }
    val c = Color(p.couleur.first, p.couleur.second, p.couleur.third)
    Row(
        Modifier.onPlaced { ici = it }.pointerInput(e, deplie) {
            awaitEachGesture {
                val d = awaitFirstDown(); val t0 = d.uptimeMillis; var dernier = d.position
                try {
                    while (true) {
                        // Tenu sans bouger : il est pris, d'où que parte le doigt ensuite.
                        val ev = if (pris) awaitPointerEvent() else withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { awaitPointerEvent() }
                        if (ev == null) { pris = true; Haptics.long(vue); continue }
                        val x = ev.changes.firstOrNull { it.id == d.id } ?: break
                        if (!x.pressed) { if (pris) x.consume(); break }
                        dernier = x.position
                        if (!pris) {
                            if (x.isConsumed) break
                            val v = dernier - d.position
                            if (v.getDistance() > viewConfiguration.touchSlop && (defile.maxValue !in 1 until Int.MAX_VALUE || if (deplie) abs(v.x) * 2 >= abs(v.y) else abs(v.y) * 2 >= abs(v.x))) { pris = true; Haptics.touch(vue) } else if (x.uptimeMillis - t0 < viewConfiguration.longPressTimeoutMillis) continue else { pris = true; Haptics.long(vue) }
                        }
                        ev.changes.forEach { it.consume() }
                        val t = liens.trou; val m = ici; val pr = liens.projection
                        if (t == null || m == null || pr == null || !t.isAttached || !m.isAttached) continue
                        val o = t.localPositionOf(m, dernier)
                        val s = pr.sol(Offset(o.x, o.y - Placer.LEVEE * u), e.hauteur(p.id)) ?: continue
                        val k = e.plan.cadre
                        if (e.tenu != p.id) { if (s.second < k.y1 - 10 && s.second > k.y0 - 12) e.prend(p.id, duBac = true) else continue }
                        e.mene(s.first, s.second)
                    }
                } finally { pris = false; if (e.tenu == p.id) e.lache() }
            }
        }.alpha(if (pris) .35f else 1f).clip(RoundedCornerShape(50.u)).background(Color.White.copy(alpha = .045f)).padding(start = 6.u, top = 6.u, bottom = 6.u, end = 26.u).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.u),
    ) {
        Box(Modifier.size(76.u).clip(CircleShape).drawBehind { drawRect(Brush.radialGradient(listOf(Color(0xFFFFF3D8), c), center = Offset(size.width * .4f, size.height * .3f), radius = size.width * .92f)) }, contentAlignment = Alignment.Center) { Picto(trait(p.signe), Color(0xFF1A1408), 32.u) }
        Text(p.nom, style = mots(26, Tons.clair), maxLines = 1)
    }
}
