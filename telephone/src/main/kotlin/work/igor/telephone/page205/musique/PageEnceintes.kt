package work.igor.telephone.page205.musique

import work.igor.theme.couleurVivante
import work.igor.theme.placeDeChoix
import work.igor.theme.PlacesChoix
import work.igor.theme.MatiereGlissante
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.telephone.Haptics
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.coeur.plein
import work.igor.telephone.musique.ReglesPartoutTel
import work.igor.telephone.page205.*
import work.igor.theme.AppuiIgor
import work.igor.theme.CourbeIgor
import work.igor.theme.animationsReduites
import work.igor.theme.creux
import work.igor.theme.defileEnLigne
import work.igor.theme.verre
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.SuiteMusique

/** Le geste central : la pochette glisse vers un appareil, ou l'appareil est touché ; la musique y continue. */
@Composable
internal fun Enceintes(x: Partout) {
    val p = x.p; val e = x.e; val m = LocalMargesSocle.current; val defile = rememberScrollState()
    if (x.visible) LaunchedEffect(Unit) { while (true) { p.volumeTelephone?.lis(); delay(1_000) } }
    val l = ReglesPartoutTel.rangees(p.vue)
    val onVers = { a: EnceintePartout -> x.g.fais { if (p.ensemble && ReglesPartoutTel.groupable(p.vue)) p.groupe(e, a) else p.deplace(e, a) } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val haut = maxHeight
        Column(Modifier.fillMaxSize().effaceAuxBords(m.haut, 0.dp) { defile.value.toFloat() }.sEffaceSur(m.bas - 46.u) { (defile.maxValue - defile.value).toFloat() }.verticalScroll(defile).heightIn(min = haut).padding(top = m.haut + 2.c, bottom = m.bas - 46.u + 12.c)) {
            if (l.isEmpty()) Dit(e.panne ?: "Recherche des enceintes") else Scene(x, l.take(ReglesPartoutTel.PLACES), onVers)
            val reste = l.drop(ReglesPartoutTel.PLACES)
            if (reste.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(vertical = 10.c).defileEnLigne(rememberScrollState(), fondu = 56.dp).padding(horizontal = 24.c), Arrangement.spacedBy(12.c)) {
                val la = ReglesPartoutTel.ensemble(p.vue).map { it.cle }
                reste.forEach { a -> Pilule(a.nom, ton = if (a.cle in la) TonPilule.CHOISI else TonPilule.ORDINAIRE, trait = traitDe(a.genre)) { onVers(a) } }
            }
            Spacer(Modifier.weight(1f))
            if (ReglesPartoutTel.groupable(p.vue)) Modes(x)
            Dessous(x)
        }
    }
}

@Composable
private fun Scene(x: Partout, l: List<EnceintePartout>, onVers: (EnceintePartout) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().height(520.c)) {
    val p = x.p; val e = x.e; val d = LocalDensity.current; val vue = LocalView.current; val portee = rememberCoroutineScope()
    val reduites = LocalInspectionMode.current || animationsReduites()
    val large = maxWidth; val c1 = with(d) { 1.c.toPx() }; val largePx = with(d) { large.toPx() }
    val places = ReglesPartoutTel.places(l.size)
    // Le milieu du rond de chaque appareil, et celui de la pochette.
    val centres = places.map { (px, py) -> px * largePx to (py + 44) * c1 }; val milieu = largePx / 2 to 250 * c1
    val la = ReglesPartoutTel.ensemble(p.vue).map { it.cle }
    var tenue by remember { mutableStateOf(false) }; var doigt by remember { mutableStateOf(Offset.Zero) }; var vise by remember { mutableStateOf<Int?>(null) }
    val vol = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val vers = l.indexOfFirst { it.cle == p.enRoute }
    val but = if (vers < 0 || reduites) Offset.Zero else Offset(centres[vers].first - milieu.first, centres[vers].second - milieu.second)
    LaunchedEffect(but) { if (!tenue) { if (reduites) vol.snapTo(but) else vol.animateTo(but, tween(620, easing = CourbeIgor)) } }
    val taille by animateFloatAsState(if (tenue) .8f else if (but != Offset.Zero) .5f else 1f, if (reduites) snap() else tween(320, easing = CourbeIgor), label = "pochette")
    val courants by rememberUpdatedState(l); val geste by rememberUpdatedState(onVers); val centresA by rememberUpdatedState(centres); val milieuA by rememberUpdatedState(milieu)

    Ondes(e.lecture?.etat == EtatLecture.Lecture && x.visible && !reduites)
    l.forEachIndexed { i, a -> Lieu(x, a, a.cle in la || p.choisie(a), i == vise, Modifier.offset(x = large * places[i].first - 64.c, y = places[i].second.c)) { onVers(a) } }
    Pochette(
        e.pochette, Traits205.note,
        Modifier.align(Alignment.TopCenter).offset(y = 176.c).size(148.c).zIndex(3f).graphicsLayer { translationX = vol.value.x; translationY = vol.value.y; scaleX = taille; scaleY = taille }
            .semantics { contentDescription = "Pochette : ${e.lecture?.titre ?: "aucune musique"}" }
            .pointerInput(Unit) {
                fun lache(fait: Boolean) {
                    val a = vise?.let(courants::getOrNull); tenue = false; vise = null
                    if (fait && a != null) { geste(a) }
                    portee.launch { if (p.enRoute == null) { if (reduites) vol.snapTo(Offset.Zero) else vol.animateTo(Offset.Zero, spring(.6f, 380f)) } }
                }
                detectDragGestures(onDragStart = { tenue = true; doigt = vol.value; Haptics.long(vue) }, onDragEnd = { lache(true) }, onDragCancel = { lache(false) }) { ch, pas ->
                    ch.consume(); val n = doigt + pas; doigt = n
                    portee.launch { vol.snapTo(n) }
                    val v = ReglesPartoutTel.vise(milieuA.first + n.x, milieuA.second + n.y, centresA, 92 * c1)
                    if (v != vise) { vise = v; if (v != null) Haptics.touch(vue) }
                }
            },
        34.c, 60.c,
    )
}

/** Des ondes partent de la pochette tant que la musique joue ; une seule, immobile, sinon. */
@Composable
private fun Ondes(anime: Boolean) {
    var t by remember { mutableFloatStateOf(.55f) }
    if (anime) LaunchedEffect(Unit) { var avant = 0L; while (true) withFrameNanos { n -> if (avant != 0L) t += (n - avant) / 3e9f; avant = n } }
    val u = 1.c
    Canvas(Modifier.fillMaxSize()) {
        for (k in if (anime) listOf(0f, .5f) else listOf(0f)) { val v = (t + k) % 1f; val w = 1 - (1 - v) * (1 - v); drawCircle(Color.White.copy(alpha = .09f * (1 - v)), (75 + 140 * w) * u.toPx(), Offset(size.width / 2, 250 * u.toPx()), style = Stroke(1.5f * u.toPx())) }
    }
}

/** Un appareil : son rond, violet quand la musique y est, son nom, ce qu'il fait. */
@Composable
private fun Lieu(x: Partout, a: EnceintePartout, ici: Boolean, vise: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = x.p; val enRoute = p.enRoute == a.cle; val reduites = LocalInspectionMode.current || animationsReduites()
    val sous = when {
        enRoute -> if (a.present) "Déplacement" else "Réveil"
        ici && p.vue?.joue == null -> "Choisi pour jouer"
        a.etat == EtatLecture.Lecture -> "En lecture"
        ici -> "En pause"
        !a.present -> "En veille"
        a.etat == EtatLecture.Indisponible -> "Hors ligne"
        else -> ""
    }
    val g by animateFloatAsState(if (vise) 1.14f else 1f, if (reduites) snap() else tween(300, easing = CourbeIgor), label = "lieu")
    Column(
        modifier.width(128.c).graphicsLayer { scaleX = g; scaleY = g; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, .3f) }
            .semantics(mergeDescendants = true) { selected = ici; contentDescription = if (p.ensemble && ReglesPartoutTel.groupable(p.vue)) (if (ici) "Retirer : ${a.nom}" else "Ajouter : ${a.nom}") else if (p.vue?.joue == null) "Écouter sur : ${a.nom}" else "Déplacer vers : ${a.nom}"; stateDescription = sous }
            .clickable(null, AppuiIgor, enabled = p.enRoute == null, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(88.c).then(if (ici) Modifier.plein(44.c, PLEIN, LUEUR) else Modifier.verre(44.c)).then(if (vise || enRoute) Modifier.border(3.c, VIOLET, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
            Picto(traitDe(a.genre), if (ici) ENCRE else if (a.present) CLAIR else Tons.eteint, 38.c)
        }
        Text(a.nom, style = lettres(17f, if (a.present || ici) CLAIR else Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.c))
        Text(sous, style = lettres(14f, Tons.pale), maxLines = 1, modifier = Modifier.padding(top = 1.c))
    }
}

/** « Déplacer » ou « Écouter ensemble », et ce qu'il faut savoir du second. */
@Composable
private fun Modes(x: Partout) = Column(Modifier.fillMaxWidth().padding(bottom = 14.c), horizontalAlignment = Alignment.CenterHorizontally) {
    val p = x.p
    if (p.ensemble) Text("Décalage possible hors de la maison", style = lettres(14.5f, Tons.pale), modifier = Modifier.padding(bottom = 10.c))
    val places = remember { PlacesChoix() }
    Box(Modifier.creux(28.c).padding(4.c)) {
        MatiereGlissante(places, if (p.ensemble) 1 else 0, 2, Modifier.plein(24.c, PLEIN, LUEUR))
        Row { listOf(false to "Déplacer", true to "Écouter ensemble").forEachIndexed { i, (v, mot) ->
            val ici = p.ensemble == v
            Box(Modifier.placeDeChoix(places, i).height(48.c).semantics { selected = ici }.clickable(null, AppuiIgor, role = Role.Tab) { p.ensemble = v }.padding(horizontal = 22.c), contentAlignment = Alignment.Center) {
                Text(mot, style = lettres(16f, couleurVivante(if (ici) ENCRE else Tons.pale)), maxLines = 1)
            }
        } }
    }
}

/** En bas : l'attente d'un réveil, le volume de celles qui en donnent un, et le réglage « Continuer là où je suis ». */
@Composable
private fun Dessous(x: Partout) {
    val p = x.p; val e = x.e; val m = x.g.m; val v = p.vue
    val la = ReglesPartoutTel.ensemble(v).ifEmpty { v?.enceintes.orEmpty().filter(p::choisie) }
    val ailleurs = v?.enceintes.orEmpty().filter { a -> a.lecteur != null && a.etat == EtatLecture.Lecture && la.none { it.cle == a.cle } }
    var reglage by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = if (LocalForme.current.deplie) 0.c else 24.c).fillMaxWidth().flottant(30.c).padding(horizontal = 22.c, vertical = 6.c)) {
        val route = v?.enceintes?.firstOrNull { it.cle == p.enRoute }
        if (route != null) Text(if (route.present) "Déplacement vers : ${route.nom}" else "Réveil de : ${route.nom}, 15 secondes au plus", style = lettres(16.5f, VIOLET), modifier = Modifier.heightIn(min = 44.c).padding(vertical = 11.c).semantics { liveRegion = LiveRegionMode.Polite })
        la.forEach { a ->
            val tel = p.volumeTelephone.takeIf { a.ici }
            val vol = tel?.volume ?: a.lecteur?.let { m.volumes[it] } ?: a.volume ?: return@forEach
            Row(Modifier.fillMaxWidth().height(44.c), Arrangement.spacedBy(16.c), Alignment.CenterVertically) {
                Picto(traitDe(a.genre), CLAIR, 23.c)
                if (la.size > 1 || a.genre == work.igor.voiture.musique.GenreEnceinte.Maison) Text(a.nom, style = lettres(16f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(76.c))
                Volume(vol, "Volume : ${a.nom}", Modifier.weight(1f)) { n -> if (tel != null) tel.pose(n) else a.lecteur?.let { id -> x.g.fais { m.volume(it, id, n) } } }
            }
        }
        ailleurs.forEach { a ->
            val commandee = a.lecteur == e.enceinte
            Row(Modifier.fillMaxWidth().height(48.c), Arrangement.spacedBy(16.c), Alignment.CenterVertically) {
                Picto(traitDe(a.genre), Tons.pale, 23.c)
                Text(a.nom, style = lettres(16f, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Valeur(if (commandee) "Commandée ici" else "Commander", "Commander à part : ${a.nom}") { p.commandeAPart(e, a) }
            }
        }
        if (v != null) Row(Modifier.fillMaxWidth().height(48.c), Arrangement.spacedBy(16.c), Alignment.CenterVertically) {
            Text("Continuer là où je suis", style = lettres(16.5f), modifier = Modifier.weight(1f))
            Valeur(ReglesPartoutTel.suite(v.suite), "Continuer là où je suis : ${ReglesPartoutTel.suite(v.suite)}", VIOLET) { reglage = true }
        }
    }
    if (reglage && v != null) FeuilleContinuer(v.suite, { reglage = false }) { s -> reglage = false; x.g.fais { p.poseSuite(e, s) } }
}

@Composable
private fun Valeur(mot: String, nom: String, couleur: Color = Tons.pale, onClick: () -> Unit) =
    Box(Modifier.height(48.c).semantics { contentDescription = nom }.clickable(null, AppuiIgor, role = Role.Button, onClick = onClick), contentAlignment = Alignment.CenterEnd) { Text(mot, style = lettres(16.5f, couleur), maxLines = 1) }

@Composable
internal fun FeuilleContinuer(s: SuiteMusique, onFerme: () -> Unit, onChoix: (SuiteMusique) -> Unit) = Feuille(onFerme) {
    ChoixDeFeuille("Continuer là où je suis", SuiteMusique.entries.map(ReglesPartoutTel::suite), s.ordinal, listOf("Une carte pour continuer, en voiture comme ici", "En montant en voiture, la musique suit d'elle-même", "Aucune proposition")) { onChoix(SuiteMusique.entries[it]) }
}

/** Les choix d'une feuille, l'un sous l'autre ; celui en place porte une coche. */
@Composable
internal fun ColumnScope.ChoixDeFeuille(titre: String, mots: List<String>, choisi: Int?, details: List<String> = emptyList(), onChoix: (Int) -> Unit) {
    Text(titre, style = lettres(26f, CLAIR, androidx.compose.ui.text.font.FontWeight.Light), modifier = Modifier.padding(bottom = 10.c))
    mots.forEachIndexed { i, t ->
        Row(Modifier.fillMaxWidth().heightIn(min = 56.c).semantics(mergeDescendants = true) { selected = i == choisi }.clickable(null, AppuiIgor, role = Role.RadioButton) { onChoix(i) }.padding(vertical = 8.c), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(t, style = lettres(18f, if (i == choisi) VIOLET else CLAIR)); details.getOrNull(i)?.let { Text(it, style = lettres(14.5f, Tons.pale)) } }
            if (i == choisi) Picto(Traits205.coche, VIOLET, 24.c)
        }
    }
}
