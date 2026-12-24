package work.igor.explorer.ecrans.bloc

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.BiasAlignment
import kotlinx.coroutines.delay
import work.igor.theme.rememberHauteurVolet
import work.igor.theme.epouse
import work.igor.theme.HauteurVolet
import android.animation.ValueAnimator
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.flow.combine
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.bloc.CameraBloc
import work.igor.commun.explorer.bloc.FamilleBloc
import work.igor.commun.explorer.bloc.FormeTelephone
import work.igor.commun.explorer.bloc.ReperesBloc
import work.igor.commun.explorer.bloc.SceneBloc
import work.igor.commun.explorer.Formats
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.SorteFiche
import work.igor.explorer.ecrans.etat.allerVers
import work.igor.explorer.ecrans.etat.choisisLieu
import work.igor.explorer.ecrans.panneaux.ContenuPanneau
import work.igor.explorer.ecrans.ui.BandeauCourse
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.LocalTeinte
import work.igor.explorer.ecrans.ui.PastilleDepart
import work.igor.explorer.ecrans.ui.Texte

/*
 * Explorer sur le téléphone (croquis 200) : le bloc de ville sous son volet, ou la ville en plein écran quand le volet est
 * rangé. L'écran suit [PiloteBloc] ; tout ce que les panneaux d'Explorer savent faire reste dans le volet.
 */

/** Où l'écran se pose : les mesures du croquis, moins ce que le système prend en haut et en bas. */
internal data class PlaceBloc(val forme: FormeTelephone, val w: Dp, val h: Dp, val haut: Dp, val bas: Dp) {
    val d get() = forme == FormeTelephone.DEPLIE
}

/** Le pilote des captures (rien ne tourne) ; null : l'écran crée le sien. */
internal val LocalPiloteBloc = staticCompositionLocalOf<PiloteBloc?> { null }

/** Le volet qui monte ou se repose : il dépasse d'un rien, comme un objet qu'on pose. */
private val COURBE_VOLET = CubicBezierEasing(.25f, 1.12f, .35f, 1f)

/** « .apparait » et le passage d'un volet à l'autre : la courbe du croquis. */
internal val COURBE_BLOC = CubicBezierEasing(.2f, .8f, .3f, 1f)

/** Ce que prend la poignée, au-dessus de ce que porte le volet. */
private val POIGNEE = 24.dp

/** Où commence le volet posé, plein : la place prévue par le croquis. */
private fun poseDe(pl: PlaceBloc) = maxOf(minOf(520.dp, pl.h - 394.dp), pl.haut + 356.dp)

private enum class Cote { BAS, COTE, VILLE }

/** Ce morceau s'en va avec le volet, ou vient quand il est rangé : tout suit le doigt, sans fondu. */
private fun Modifier.glisse(pilote: PiloteBloc, cote: Cote) = graphicsLayer {
    val p = pilote.part.toFloat(); val a = min(1f, p / .85f)
    when (cote) {
        Cote.BAS -> translationY = 420.dp.toPx() * a
        Cote.COTE -> translationX = 400.dp.toPx() * a
        Cote.VILLE -> translationY = 360.dp.toPx() * (1 - CameraBloc.doux(((p - .55f) / .45f).coerceIn(0f, 1f).toDouble()).toFloat())
    }
    alpha = if (cote == Cote.VILLE) (if (p <= .55f) 0f else 1f) else if (p > .995f) 0f else 1f
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/**
 * La poignée : au doigt, le volet suit ; lâchée, il finit seul. Un toucher simple fait [toucher]. [ouvert] : un panneau occupe
 * le volet, tirer vers le bas le ferme (comme les feuilles d'Explorer) sans bouger le bloc. [monte] : ce volet se tire
 * aussi vers le haut (croquis 211).
 */
private fun Modifier.poignee(pilote: PiloteBloc, couchee: Boolean, nom: String, ouvert: Boolean, fermer: () -> Unit, monte: Boolean = false, toucher: () -> Unit) = composed {
    val o by rememberUpdatedState(ouvert); val f by rememberUpdatedState(fermer); val t by rememberUpdatedState(toucher); val m by rememberUpdatedState(monte)
    pointerInput(pilote, couchee) {
        val etendue = (if (couchee) 380.dp else 370.dp).toPx()
        awaitEachGesture {
            val d = awaitFirstDown()
            val vite = VelocityTracker(); vite.addPosition(d.uptimeMillis, d.position)
            val depart = pilote.part; var chemin = 0f; var tenu = false; var leve = false
            while (true) {
                val e = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                val dx = e.positionChange().let { if (couchee) it.y else it.x }
                chemin += dx; vite.addPosition(e.uptimeMillis, e.position)
                if (abs(chemin) / etendue >= .02f) tenu = true
                if (tenu) {
                    e.consume()
                    // Vers le haut depuis le volet posé, ou dès qu'il est monté : il change de hauteur, le bloc reste là.
                    leve = m && (pilote.monte || (chemin < 0 && depart == 0.0))
                    if (leve) pilote.leve(chemin.toDp().value.toDouble()) else { pilote.monte(false); if (!o) pilote.tire(depart + chemin / etendue) }
                }
                if (!e.pressed) break
            }
            val v = vite.calculateVelocity().let { if (couchee) it.y else it.x }
            if (!tenu) t() else if (leve) pilote.leveFini(chemin.toDp().value.toDouble()) else if (o) { if (chemin > 60.dp.toPx() || v > 900) f() } else pilote.lache((v / etendue / 1000).toDouble())
        }
    }.semantics { contentDescription = nom; this[androidx.compose.ui.semantics.SemanticsProperties.Role] = Role.Button; this.onClickSimple { t() } }
}
private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.onClickSimple(f: () -> Unit) { this[androidx.compose.ui.semantics.SemanticsActions.OnClick] = androidx.compose.ui.semantics.AccessibilityAction(null) { f(); true } }

/** Une couche qui arrive : 14 dp plus bas, puis à sa place, en 300 ms ([cle] change : elle revient). */
@Composable
internal fun Modifier.apparait(cle: Any?): Modifier {
    val a = remember { Animatable(1f) }
    var vu by remember { mutableStateOf(cle) }
    LaunchedEffect(cle) { if (vu != cle) { vu = cle; a.snapTo(0f); a.animateTo(1f, tween(300, easing = COURBE_BLOC)) } }
    return graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 14.dp.toPx(); compositingStrategy = CompositingStrategy.ModulateAlpha }
}

/** Ce qui défile s'efface en douceur au bord où il continue : rien n'est tranché derrière la barre du bas. */
internal fun Modifier.efface(haut: () -> Boolean, bas: () -> Boolean) = graphicsLayer {
    compositingStrategy = if (haut() || bas()) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}.drawWithContent {
    drawContent()
    val e = 14.dp.toPx()
    if (haut()) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, e), size = Size(size.width, e), blendMode = BlendMode.DstIn)
    if (bas()) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - e, size.height), Offset(0f, size.height - e), Size(size.width, e), blendMode = BlendMode.DstIn)
}

/** Le même effacement, à gauche et à droite d'un rang de pilules (12 dp de marge de chaque côté). */
internal fun Modifier.effaceCotes(gauche: () -> Boolean, droite: () -> Boolean) = graphicsLayer {
    compositingStrategy = if (gauche() || droite()) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}.drawWithContent {
    drawContent()
    val e = 24.dp.toPx(); val w = size.width
    if (gauche()) drawRect(Brush.horizontalGradient(0f to Color.Transparent, .4f to Color.Transparent, 1f to Color.Black, startX = 0f, endX = e), size = Size(e, size.height), blendMode = BlendMode.DstIn)
    if (droite()) drawRect(Brush.horizontalGradient(0f to Color.Black, .6f to Color.Transparent, 1f to Color.Transparent, startX = w - e, endX = w), Offset(w - e, 0f), Size(e, size.height), blendMode = BlendMode.DstIn)
}

/** « 3D » du croquis est en Barlow demi-gras, comme nulle part ailleurs dans Explorer. */
private val FORTE = androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(work.igor.explorer.ecrans.R.font.barlow_semibold, FontWeight.SemiBold))

/** Les grands textes légers du croquis (Barlow 300), chiffres de même largeur. */
@Composable
internal fun Leger(t: String, taille: TextUnit, modifier: Modifier = Modifier, couleur: Color = CLAIR, lignes: Int = 1, hauteur: TextUnit = TextUnit.Unspecified, poids: FontWeight = FontWeight.Light, police: androidx.compose.ui.text.font.FontFamily = work.igor.explorer.ecrans.ui.Barlow) =
    androidx.compose.material3.Text(t, modifier, style = androidx.compose.ui.text.TextStyle(fontFamily = police, color = couleur, fontSize = taille, fontWeight = poids,
        fontFeatureSettings = "tnum", lineHeight = hauteur,
        // La hauteur de ligne du croquis, même plus petite que celle de la police.
        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None)), maxLines = lignes, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)

/** L'écran par-dessus la carte. [place] : la forme et la place libre. */
@Composable
internal fun BoxScope.EcranBloc(etat: ExplorerEtat, ctx: ContexteExplorer, moteur: MoteurBloc, place: PlaceBloc, positionPermise: Boolean) {
    val pose = LocalPiloteBloc.current
    val pilote = pose ?: remember(moteur) { PiloteBloc(moteur) { ValueAnimator.areAnimatorsEnabled() } }
    val ouvert by etat.panneaux.ouvert.collectAsState()
    val lieu by etat.lieu.lieu.collectAsState()
    val guidage by etat.guidage.actif.collectAsState()
    val arrivee by etat.guidage.arrivee.collectAsState()
    val position by etat.carte.position.collectAsState()
    val suivi by etat.carte.suivi.collectAsState()
    val it = etat.itineraires
    val destination by it.destination.collectAsState()
    val manoeuvre by etat.guidage.manoeuvre.collectAsState()
    val depart by it.depart.collectAsState()
    val fini = arrivee.takeIf { !guidage }
    val scene = remember(ouvert, guidage) {
        if (guidage) SceneBloc.GUIDAGE else if (etat.panneaux.contient(Panneau.ITINERAIRES) || ouvert == Panneau.BOUT) SceneBloc.ITINERAIRE else SceneBloc.EXPLORER
    }
    val choisi = lieu.takeIf { remember(ouvert) { etat.panneaux.contient(Panneau.LIEU) } && fini == null }
    if (pose == null) {
        LaunchedEffect(pilote) {
            pilote.surDepart = etat.carte::arreteSuivi
            pilote.surNom = { n -> n.lieu?.let(etat::choisisLieu) ?: pilote.touche(n) }
            pilote.surRange = { oui -> if (oui && etat.panneaux.ouvert.value.let { p -> p != null && p != Panneau.LIEU }) etat.fermePanneaux() }
            pilote.vis { withFrameMillis { t -> t } }
        }
        LaunchedEffect(pilote, place) { pilote.telephone(place.forme); pilote.encarts(place.haut.value.toDouble(), place.bas.value.toDouble()) }
        LaunchedEffect(pilote, position) { pilote.position(position?.point) }
        // Au guidage, la flèche et la prochaine manœuvre (à la fin, l'arrivée) éclairent un peu la rue.
        LaunchedEffect(pilote, scene, position, manoeuvre, destination) { if (scene == SceneBloc.GUIDAGE) pilote.eclaireRoute(position?.point, manoeuvre ?: destination?.position) }
        // Les lieux d'igor-geo, et les cases de « Lieux » : ils valent ici comme en route.
        LaunchedEffect(pilote) { etat.chercher.couche.alentour.collect { pilote.complete(it) } }
        LaunchedEffect(pilote) { etat.chercher.couche.let { c -> combine(c.eteintes, c.modesTransport) { e, m -> e to m } }.collect { (e, m) -> pilote.allume(e, m) } }
        LaunchedEffect(pilote, scene, fini) { pilote.arrive(fini?.let { a -> NomPose(a.nom, a.position, but = true) }); pilote.scene(scene) }
        LaunchedEffect(pilote, suivi) { if (suivi) pilote.suis() else pilote.lacheSuivi() }
        LaunchedEffect(pilote, choisi, scene) { pilote.choisit(choisi) }
        LaunchedEffect(pilote, ouvert) {
            val panneau = ouvert != null && ouvert != Panneau.LIEU
            if (panneau && scene == SceneBloc.EXPLORER && pilote.ville) pilote.range(false)
        }
        val ici = position?.point
        LaunchedEffect(pilote, destination, depart, ici == null) {
            val d = destination
            pilote.bouts(if (d == null) emptyList() else buildList {
                (depart?.let { x -> NomPose(x.nom, x.position) } ?: ici?.let { p -> NomPose("Départ", p) })?.let(::add)
                d.etapes.forEach { e -> add(NomPose(e.nom, e.position)) }
                add(NomPose(d.nom, d.position, but = true))
            })
        }
    }
    BackHandler(enabled = pilote.monte && ouvert == null && scene == SceneBloc.EXPLORER && fini == null) { pilote.monte(false) }
    // Retour, la ville en plein écran et rien d'ouvert : le bloc revient avant qu'Explorer se ferme.
    BackHandler(enabled = pilote.ville && ouvert == null && scene == SceneBloc.EXPLORER && fini == null) { pilote.range(false) }

    VoileDuHaut(pilote); Bille(pilote)
    PositionSurCarte(pilote, position?.point.takeIf { positionPermise })
    NomsSurCarte(pilote) { n -> val l = n.lieu; if (l != null) etat.choisisLieu(l) else pilote.touche(n) }

    CompositionLocalProvider(LocalTeinte provides TEINTE_BLOC) {
        when {
            scene == SceneBloc.GUIDAGE -> GuidageBloc(etat, ctx, pilote, place, positionPermise)
            fini != null -> ArriveeBloc(etat, fini, place)
            scene == SceneBloc.ITINERAIRE -> ItineraireBloc(etat, ctx, pilote, place, positionPermise)
            else -> Exploration(etat, ctx, moteur, pilote, place, positionPermise, ouvert, choisi)
        }
    }
}

@Composable
private fun BoxScope.Exploration(etat: ExplorerEtat, ctx: ContexteExplorer, moteur: MoteurBloc, pilote: PiloteBloc, pl: PlaceBloc, permise: Boolean, ouvert: Panneau?, choisi: Lieu?) {
    val mini = rememberMini(moteur, choisi)
    val panneau = ouvert.takeIf { it != Panneau.LIEU }
    val recherche = panneau == Panneau.RECHERCHE
    val depart by etat.guidage.depart.collectAsState()
    val fermer = etat::fermePanneaux
    // Le plan de la ville au volet rangé n'existe qu'à partir de la moitié du chemin.
    val ville by remember(pilote) { derivedStateOf { pilote.part > .5 } }
    val versMoi = { if (ouvert == Panneau.LIEU) etat.panneaux.fermeTout(); if (permise) { etat.carte.suivre(); pilote.suis() } else ctx.actions.demandePosition() }
    val h = pl.h
    val calques = { etat.onglet(Panneau.CALQUES) }
    val hauteur = rememberHauteurVolet(fige = LocalPiloteBloc.current != null)
    val clavier = (WindowInsets.ime.asPaddingValues().calculateBottomPadding() - 78.dp - pl.bas).coerceAtLeast(0.dp)
    val densite = LocalDensity.current
    // Monté pour rien (son contenu tient déjà posé), le volet se comporte comme posé.
    val monte = pilote.monte && with(densite) { hauteur.contenu == HauteurVolet.ENTIER || hauteur.contenu.toDp() + POIGNEE > h - 82.dp - poseDe(pl) }
    val geste = if (panneau != null) "Fermer" else if (monte) "Rabaisser le volet" else "Voir la ville en grand"
    val toucher = { if (panneau != null) fermer() else if (monte) pilote.monte(false) else pilote.range(true) }
    // Croquis 211 : seuls le volet et le nom d'où l'on est glissent ; la recherche, les boutons et les hauteurs ne bougent jamais.
    if (!pl.d) {
        val fond = h - 82.dp
        val sousBoutons = pl.haut + 356.dp
        val pose = poseDe(pl)
        // Le volet de la carte, et « Sur la carte », se posent ou montent ; un autre panneau prend la place jusqu'aux boutons.
        val libre = panneau == null || panneau == Panneau.CALQUES
        val but = if (recherche) pl.haut + 104.dp else if (!libre || pilote.monte) sousBoutons else pose
        val doigt = pilote.leve.takeIf { libre }
        // Le doigt prend le volet là où on le voit : un contenu court le pose plus bas que prévu.
        val pris = remember(doigt != null) { if (doigt == null) but else Snapshot.withoutReadObservation { with(densite) { maxOf(but, fond - POIGNEE - hauteur.affiche.coerceAtLeast(0).toDp()) } } }
        val top by animateDpAsState(if (doigt == null) but else (pris + doigt.dp).coerceIn(sousBoutons - 16.dp, maxOf(pose, pris) + 20.dp), if (doigt == null) tween(420, easing = COURBE_VOLET) else snap(), label = "volet")
        // Il épouse ce qu'il porte, posé sur la barre du bas ; la recherche, elle, pend sous son champ, au-dessus du clavier.
        val pend by animateFloatAsState(if (recherche) -1f else 1f, tween(420, easing = COURBE_BLOC), label = "ancre")
        if (libre && !pilote.monte && doigt == null && !ville) LaunchedEffect(pilote, hauteur.contenu, fond, pose) {
            delay(600)
            val vu = with(densite) { if (hauteur.contenu == HauteurVolet.ENTIER) fond - pose else minOf(fond - pose, hauteur.contenu.toDp() + POIGNEE) }
            pilote.basVolet((vu + 90.dp).value.toDouble())
        }
        Box(Modifier.offset(8.dp, top).size(pl.w - 16.dp, (fond - top - if (recherche) clavier else 0.dp).coerceAtLeast(0.dp)), BiasAlignment(0f, pend)) {
        Column(Modifier.fillMaxWidth().glisse(pilote, Cote.BAS).verreBloc(28.dp).padding(top = 4.dp)) {
            Box(Modifier.fillMaxWidth().height(20.dp).poignee(pilote, true, geste, panneau != null, fermer, libre, toucher), contentAlignment = Alignment.TopCenter) { TraitPoignee(Modifier.padding(top = 8.dp)) }
            Box(Modifier.epouse(hauteur)) { Volet(etat, ctx, pilote, pl, panneau, choisi, mini.takeIf { !ville }, bas = 12.dp + if (recherche) 0.dp else clavier) }
        }
        }
        if (ville) RangeeVille(etat, pilote, pl, choisi, mini)
        if (!recherche) {
            BoutonsBloc(pilote, permise, pl.w - 62.dp, pl.haut + 104.dp, versMoi, panneau == Panneau.CALQUES, calques)
            Column(Modifier.offset(12.dp, pl.haut + 104.dp).width(pl.w - 86.dp)) { Annonces(etat, ctx, depart) }
        }
        BarreCherche(etat, ctx, recherche, Modifier.offset(12.dp, pl.haut + 38.dp).width(pl.w - 24.dp))
        Hauteurs(etat, pilote, Modifier.offset(12.dp, h - 74.dp).width(pl.w - 24.dp))
    } else {
        if (ville) RangeeVille(etat, pilote, pl, choisi, mini)
        BoutonsBloc(pilote, permise, 18.dp, pl.haut + 30.dp, versMoi, panneau == Panneau.CALQUES, calques)
        Column(Modifier.offset(78.dp, pl.haut + 30.dp).width(pl.w - 395.dp - 96.dp)) { Annonces(etat, ctx, depart) }
        Box(Modifier.offset(18.dp, h - 148.dp).width(pl.w - 428.dp).glisse(pilote, Cote.BAS)) { NomIci(pilote) }
        val x = pl.w - 382.dp; val haut = (h - pl.haut - 108.dp - clavier).coerceAtLeast(120.dp)
        Box(Modifier.offset(x, pl.haut + 92.dp).width(366.dp).heightIn(max = haut).glisse(pilote, Cote.COTE).verreBloc(28.dp)) {
            Box(Modifier.epouse(hauteur)) { Volet(etat, ctx, pilote, pl, panneau, choisi, mini.takeIf { !ville }, bas = 14.dp) }
            Box(Modifier.matchParentSize().wrapContentWidth(Alignment.Start).width(16.dp).poignee(pilote, false, geste, panneau != null, fermer, toucher = toucher), contentAlignment = Alignment.CenterStart) { TraitPoignee(Modifier.padding(start = 6.dp), debout = true) }
        }
        BarreCherche(etat, ctx, recherche, Modifier.offset(x, pl.haut + 24.dp).width(366.dp))
        Hauteurs(etat, pilote, Modifier.offset(18.dp, h - 74.dp).width(pl.w - 428.dp))
    }
}

/** « Partir à l'heure » et le partenaire de course : sous la recherche, seulement quand ils ont quelque chose à dire. */
@Composable
private fun Annonces(etat: ExplorerEtat, ctx: ContexteExplorer, depart: work.igor.commun.explorer.guidage.ProchainDepart?) {
    depart?.let { d -> PastilleDepart(d, System.currentTimeMillis(), etat.itineraires::yAller, etat.guidage::fermeDepart, Modifier.fillMaxWidth()) }
    BandeauCourse(etat, ctx.carte, Modifier.padding(top = if (depart != null) 10.dp else 0.dp).fillMaxWidth())
}

/** Nord, 3D ou 2D, la position et les calques, en colonne. */
@Composable
private fun BoutonsBloc(pilote: PiloteBloc, permise: Boolean, x: Dp, y: Dp, versMoi: () -> Unit, tenu: Boolean, calques: () -> Unit) =
    BoutonsCarte(Modifier.offset(x, y), { pilote.vue.value?.cap ?: 0.0 }, pilote.deuxD, pilote::nord, pilote::bascule2D, permise, versMoi, tenu, calques)

@Composable
internal fun BoutonsCarte(modifier: Modifier, cap: () -> Double, deuxD: Boolean, nord: () -> Unit, vue: () -> Unit, permise: Boolean, versMoi: () -> Unit, tenu: Boolean, calques: () -> Unit, nomNord: String = "Carte orientée au nord") =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        RondVerre(nomNord, nord) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AiguilleNord(cap)
                Texte("Nord", CLAIR, 11.sp, poids = FontWeight.Medium, hauteurLigne = 11.5.sp, lignes = 1)
            }
        }
        RondVerre(if (deuxD) "Passer en 3D" else "Passer en 2D", vue) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Leger(if (deuxD) "2D" else "3D", 15.sp, hauteur = 15.75.sp, poids = FontWeight.SemiBold, police = FORTE)
                Texte("vue", CLAIR, 11.sp, poids = FontWeight.Medium, hauteurLigne = 11.5.sp, lignes = 1)
            }
        }
        RondVerre("Suivre ma position", versMoi) { Trait("cible", if (permise) CLAIR else DOUX, 20.dp) }
        RondVerre("Calques", calques, Modifier.semantics { selected = tenu }, tenu = tenu) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Trait("couches", CLAIR, 20.dp)
                Texte("Calques", CLAIR, 10.sp, poids = FontWeight.Medium, hauteurLigne = 10.5.sp, lignes = 1)
            }
        }
    }

/** L'aiguille : la pointe rouge montre le nord, même quand la carte tourne. */
@Composable
private fun AiguilleNord(cap: () -> Double) = Canvas(Modifier.size(20.dp)) {
    val u = size.width / 24
    fun triangle(y0: Float, y1: Float) = Path().apply { moveTo(12 * u, y0 * u); lineTo(16 * u, y1 * u); lineTo(8 * u, y1 * u); close() }
    rotate(-cap().toFloat()) { drawPath(triangle(4f, 13f), ROUGE); drawPath(triangle(21f, 13f), CASSE) }
}

/** La ville en plein écran : le volet n'est plus que le nom d'où l'on est (sa poignée le ressort) ; et la fiche du lieu touché. */
@Composable
private fun BoxScope.RangeeVille(etat: ExplorerEtat, pilote: PiloteBloc, pl: PlaceBloc, choisi: Lieu?, mini: MiniBloc?) {
    // Plié, la fiche prend la place du nom.
    if (pl.d || choisi == null) Box(Modifier.align(Alignment.BottomStart).offset(0.dp, -(if (pl.d) 84.dp else 88.dp) - pl.bas).width(if (pl.d) 395.dp else pl.w).glisse(pilote, Cote.VILLE), Alignment.Center) {
        Box(Modifier.height(52.dp).widthIn(150.dp, 236.dp).verreBloc(26.dp).poignee(pilote, true, "Revenir au bloc", false, {}) { pilote.range(false) }, contentAlignment = Alignment.TopCenter) {
            TraitPoignee(Modifier.padding(top = 8.dp), longueur = 34.dp)
            Leger(pilote.ou?.nom.orEmpty(), 19.sp, Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp), hauteur = 23.sp)
        }
    }
    if (choisi != null) Box(Modifier.align(Alignment.BottomStart).offset(if (pl.d) pl.w - 382.dp else 12.dp, -(if (pl.d) 16.dp else 84.dp) - pl.bas).width(if (pl.d) 366.dp else pl.w - 24.dp).glisse(pilote, Cote.VILLE)) {
        Box(Modifier.matchParentSize().verreBloc())
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)) { FicheBloc(etat, choisi, mini, haute = true) }
    }
}

/** « Où allez-vous ? » : la maison (les tableaux), la recherche, l'œil ; ouverte, la barre devient la saisie. */
@Composable
private fun BarreCherche(etat: ExplorerEtat, ctx: ContexteExplorer, saisie: Boolean, modifier: Modifier) {
    if (saisie) { SaisieRecherche(etat, modifier); return }
    Row(modifier.height(56.dp).verreBloc(28.dp).clickable(role = Role.Button, onClickLabel = "Chercher") { etat.panneaux.ouvre(Panneau.RECHERCHE) }.padding(end = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(51.dp, 56.dp).clickable(role = Role.Button, onClick = ctx.actions::maison).semantics { contentDescription = "Maison" }, contentAlignment = Alignment.CenterStart) { Trait("maison", CASSE, 21.dp, Modifier.padding(start = 18.dp)) }
        Texte("Où allez-vous ?", CASSE, 16.5.sp, Modifier.weight(1f), lignes = 1)
        Box(Modifier.size(42.dp).clickable(role = Role.Button, onClick = ctx.actions::parlerAIgor).semantics { contentDescription = "Parler à Igor" }) { OeilBloc() }
    }
}

/** Ce que porte le volet : un panneau, la fiche d'un lieu, ou où l'on regarde et ce qu'il y a autour. */
@Composable
private fun Volet(etat: ExplorerEtat, ctx: ContexteExplorer, pilote: PiloteBloc, pl: PlaceBloc, panneau: Panneau?, choisi: Lieu?, mini: MiniBloc?, bas: Dp) {
    key(panneau, choisi?.id) {
        val defile = rememberScrollState()
        Column(Modifier.fillMaxWidth().apparait(panneau to choisi?.id).efface({ defile.canScrollBackward }, { defile.canScrollForward }).verticalScroll(defile)
            .padding(start = 16.dp, end = 16.dp, top = if (pl.d) 16.dp else 0.dp, bottom = bas)) {
            if (panneau != null) {
                if (!contenuDuBloc(panneau)) ContenuPanneau(panneau, etat, ctx)
                else ContenuBloc(panneau, etat, ctx, pilote)
                return@Column
            }
            if (!pl.d && choisi == null) NomIci(pilote)
            if (pl.d || choisi == null) Puces(etat, pilote)
            if (choisi != null) FicheBloc(etat, choisi, mini, haute = false)
            if (pilote.deHaut) Texte("Touchez un nom pour y descendre, ou pincez la carte.", DOUX, 15.5.sp, Modifier.padding(horizontal = 2.dp, vertical = 4.dp), hauteurLigne = 21.7.sp)
            else {
                if ((pl.d || choisi != null) && pilote.proches.isNotEmpty()) Etiquette("LES PLUS PROCHES", Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 7.dp))
                val monte = pilote.monte || pilote.leve != null
                val n = if (pl.d) (if (choisi != null) 7 else 10) else if (choisi != null) (if (monte) 5 else 2) else if (monte) 8 else 3
                // Les stations disent leur prix ; dessous, la liste complète, son carburant et son tri.
                val prix = choisi == null && pilote.famille == FamilleBloc.STATIONS
                Proches(etat, pilote, pilote.proches.take(n), if (prix) ({ etat.panneaux.ouvre(Panneau.STATIONS) }) else null)
            }
            // Tout ce que la fiche d'Explorer dit et fait de plus, en faisant défiler.
            if (choisi != null) SuiteFiche(etat, ctx)
        }
    }
}

/** « Quartier », et son nom. */
@Composable
private fun NomIci(pilote: PiloteBloc) = Column {
    Etiquette(pilote.ou?.titre.orEmpty())
    Leger(pilote.ou?.nom.orEmpty(), 28.sp, hauteur = 33.6.sp)
}

/** « Quartier · Ville · Pays · La Terre », toujours sous la main. */
@Composable
private fun Hauteurs(etat: ExplorerEtat, pilote: PiloteBloc, modifier: Modifier) = BarreHauteurs(listOf("Quartier", "Ville", "Pays", "La Terre"), pilote.ou?.echelle ?: 0, modifier) { i ->
    if (etat.panneaux.ouvert.value == Panneau.LIEU) etat.panneaux.fermeTout()
    pilote.echelle(i)
}

/** Les six familles, d'un bord à l'autre du volet. */
@Composable
internal fun Puces(etat: ExplorerEtat, pilote: PiloteBloc) = RangDefilant(5.dp, 9.dp) {
    for (f in pilote.familles) {
        // Celle que l'on choisit vient entière sous les yeux.
        val vue = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }; val la = f == pilote.famille
        LaunchedEffect(la) { if (la) vue.bringIntoView() }
        Pilule(f.nom, pictoDe(f), if (la) f.couleur else null, Modifier.bringIntoViewRequester(vue).semantics { selected = la }) {
        if (etat.panneaux.ouvert.value == Panneau.LIEU) etat.panneaux.fermeTout()
        pilote.famille(f)
        }
    }
}

/** Les lieux de la famille les plus proches de ce que l'on regarde ; leur distance est celle qui vous en sépare. */
@Composable
internal fun Proches(etat: ExplorerEtat, pilote: PiloteBloc, l: List<Lieu>, prix: (() -> Unit)? = null) {
    if (l.isEmpty() && prix == null) return
    val stations by etat.stations.lignes.collectAsState(); val carburant by etat.stations.carburant.collectAsState()
    if (prix != null) LaunchedEffect(Unit) { etat.stations.cherche() }
    val ici = etat.carte.position.collectAsState().value?.point
    Lignes {
        l.forEachIndexed { i, x ->
            Ligne(i == 0, onClick = { etat.choisisLieu(x) }) {
                val f = FamilleBloc.de(x) ?: pilote.famille
                Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) { Trait(pictoDe(f), f.couleur, 21.dp, lettre = 15.sp) }
                val station = if (prix != null) stationDe(stations, x) else null
                Column(Modifier.weight(1f)) {
                    Texte(x.nom, CLAIR, 16.sp, lignes = 1)
                    if (station != null) Texte("${carburant.nom} · ${station.prixTexte}", if (station.moinsChere) VERT else DOUX, 13.sp, Modifier.padding(top = 1.dp), lignes = 1, hauteurLigne = 15.6.sp)
                }
                ici?.let { p -> Texte(Formats.distance(work.igor.commun.explorer.Distance.metres(p, x.position)), DOUX, 14.5.sp, lignes = 1) }
            }
        }
        if (prix != null) Ligne(l.isEmpty(), onClick = prix) {
            Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) { Trait("pompe", DOUX, 21.dp) }
            Texte("Comparer les prix", CLAIR, 16.sp, Modifier.weight(1f), lignes = 1)
        }
    }
}

/** Le petit bloc de la fiche : une seule petite carte, créée au premier lieu touché, gardée tant que l'écran est là. */
@Composable
private fun rememberMini(moteur: MoteurBloc, choisi: Lieu?): MiniBloc? {
    val contexte = LocalContext.current
    // Les captures n'ont qu'une image : leur petit bloc est là dès la première.
    val fige = LocalPiloteBloc.current != null
    var mini by remember(moteur) { mutableStateOf(if (fige && choisi != null) moteur.mini(contexte) else null) }
    var essaye by remember(moteur) { mutableStateOf(false) }
    LaunchedEffect(moteur, choisi?.id) {
        val l = choisi ?: return@LaunchedEffect
        if (!essaye && mini == null) { essaye = true; mini = runCatching { moteur.mini(contexte) }.getOrNull() }
        val f = FamilleBloc.de(l)
        mini?.montre(l.position, f?.rouge ?: 37, f?.vert ?: 169, f?.bleu ?: 220)
    }
    DisposableEffect(moteur) { onDispose { mini?.ferme(); mini = null } }
    return mini
}

/** La fiche d'un lieu : son petit bloc que l'on tourne au doigt, son genre, son nom, sa distance, « Y aller ». */
@Composable
private fun FicheBloc(etat: ExplorerEtat, l: Lieu, mini: MiniBloc?, haute: Boolean) {
    val sorte by etat.lieu.sorte.collectAsState()
    val fiche by etat.lieu.fiche.collectAsState()
    val aLaMaison by etat.chercher.aLaMaison.collectAsState()
    val ici = etat.carte.position.collectAsState().value?.point
    val vue = remember(l, fiche, ici) { work.igor.commun.explorer.Fiches.vue(l, fiche, ici, java.time.LocalDateTime.now()) }
    val genre = when (sorte) { SorteFiche.MAISON -> "Maison"; SorteFiche.CE_POINT -> "Ce point"; SorteFiche.INCIDENT -> "Sur la route"; SorteFiche.LIEU -> vue.genre.nom }
    Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp).apparait(l.id), Arrangement.spacedBy(6.dp)) {
        if (mini != null) {
            var vu by remember(l.id) { mutableStateOf(false) }
            val mot by animateFloatAsState(if (vu) 0f else 1f, tween(300), label = "mot")
            Box(Modifier.offset(x = (-8).dp).size(172.dp, 168.dp)) {
                key(mini) { AndroidView({ (mini.vue.parent as? ViewGroup)?.removeView(mini.vue); mini.vue }, Modifier.offset(y = if (haute) (-24).dp else 0.dp).size(172.dp, 168.dp)) }
                Box(Modifier.matchParentSize().pointerInput(mini) {
                    val d = density
                    detectHorizontalDragGestures(onDragStart = { vu = true }) { c, dx -> c.consume(); mini.tourne(-dx / d * .8) }
                }.semantics { contentDescription = "Le quartier de ${l.nom}, en petit" })
                Texte("glissez pour tourner", DOUX, 11.5.sp, Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = mot }, lignes = 1)
            }
        }
        Column(Modifier.weight(1f).heightIn(min = 168.dp).padding(top = 4.dp), Arrangement.SpaceBetween) {
            Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Etiquette(genre.uppercase(java.util.Locale.FRENCH), Modifier.weight(1f))
                Box(Modifier.size(36.dp).poseBloc(18.dp).clickable(role = Role.Button, onClick = etat::fermePanneaux).semantics { contentDescription = "Fermer" }, contentAlignment = Alignment.Center) { Trait("croix", CLAIR, 20.dp) }
            }
            Leger(vue.nom, 24.sp, Modifier.padding(top = 2.dp), lignes = 2, hauteur = 26.9.sp)
            if (vue.distance != null && !(sorte == SorteFiche.MAISON && aLaMaison)) Texte("à ${vue.distance}, à vol d'oiseau", DOUX, 14.sp, Modifier.padding(top = 5.dp), lignes = 1)
            }
            if (sorte != SorteFiche.INCIDENT && !(sorte == SorteFiche.MAISON && aLaMaison)) BoutonOr("Y aller", "partir", Modifier.fillMaxWidth().padding(top = 10.dp)) { etat.allerVers(l) }
        }
    }
}

/** La station des prix du ministère qui est ce lieu de la carte : la plus proche, à 80 m au plus, si l'on connaît son prix ou sa rupture. */
internal fun stationDe(lignes: List<work.igor.commun.explorer.guidage.LigneStation>, lieu: Lieu) = lignes.filter { it.prix != null || it.rupture != null }
    .map { it to work.igor.commun.explorer.Distance.metres(it.station.position, lieu.position) }.filter { it.second <= 80 }.minByOrNull { it.second }?.first
