package work.igor.telephone.page205.musique

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import work.igor.telephone.Haptics
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.musique.RangFile
import work.igor.telephone.musique.ReglesPartoutTel
import work.igor.telephone.page205.*
import work.igor.theme.AppuiIgor
import work.igor.theme.animationsReduites
import work.igor.theme.creux
import work.igor.voiture.musique.ArretMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.TypeMusique

private const val RELECTURE_FILE_MS = 8_000L

/** La file : la poignée d'un titre le déplace, la croix le retire ; dessous, l'arrêt programmé. */
@Composable
internal fun ASuivre(x: Partout) {
    val e = x.e; val p = x.p; val m = LocalMargesSocle.current; val l = e.lecture; val lecteur = l?.lecteur
    LaunchedEffect(lecteur, l?.titre, x.visible) { if (x.visible && lecteur != null) while (true) { p.litFile(lecteur); delay(RELECTURE_FILE_MS) } }
    // Page fermée, un titre encore tenu : la file doit pouvoir se relire ensuite.
    DisposableEffect(p) { onDispose { p.fileTenue = false } }
    val f = p.file; val etat = rememberLazyListState(); val reduites = LocalInspectionMode.current || animationsReduites()
    val rangs = remember(f?.elements) { ReglesPartoutTel.rangs(f?.elements ?: l?.suivants.orEmpty()) }
    var ordre by remember(rangs) { mutableStateOf(rangs) }
    var tenu by remember { mutableStateOf<String?>(null) }; var decale by remember { mutableFloatStateOf(0f) }
    val haut = 68.c; val h = with(LocalDensity.current) { haut.toPx() }; val vue = LocalView.current
    val modifiable = f?.modifiable == true
    fun envoie(o: List<RangFile>) { if (lecteur != null && o != rangs) x.g.fais { p.range(e, lecteur, o.map { it.element }) } }
    fun bouge(c: String, vers: Int) {
        val i = ordre.indexOfFirst { it.cle == c }; if (i < 0 || vers !in ordre.indices || i == vers) return
        // Le premier titre visible change de place : la liste ne doit pas le suivre.
        etat.requestScrollToItem(etat.firstVisibleItemIndex, etat.firstVisibleItemScrollOffset)
        ordre = ReglesPartoutTel.deplace(ordre, i, vers)
    }
    fun franchit(c: String) { val i = ordre.indexOfFirst { it.cle == c }; if (decale > h / 2 && i < ordre.lastIndex) { bouge(c, i + 1); decale -= h; Haptics.touch(vue) } else if (decale < -h / 2 && i > 0) { bouge(c, i - 1); decale += h; Haptics.touch(vue) } }
    // Un titre tenu près d'un bord fait défiler la file.
    LaunchedEffect(tenu) { val c = tenu ?: return@LaunchedEffect; while (true) {
        withFrameNanos { }
        val i = etat.layoutInfo; val v = i.visibleItemsInfo.firstOrNull { it.key == c } ?: continue
        val y = v.offset + decale; val bas = i.viewportEndOffset - i.afterContentPadding - 2 * h
        val pas = if (y < h * .3f) -h / 6 else if (y > bas) h / 6 else 0f
        if (pas != 0f) { decale += etat.scrollBy(pas); franchit(c) }
    } }
    val pied = m.bas - 46.u + 90.c
    Box(Modifier.fillMaxSize()) {
        Liste(etat, pied, m.haut + 14.c) {
            val courant = f?.courant ?: l?.titre?.let { ElementMusique("", TypeMusique.Titre, it, l.artiste, l.album, l.dureeS) }
            if (courant != null) item(key = "courant") { Box(Modifier.padding(bottom = 10.c)) { LigneCourante(x, courant) } }
            if (ordre.isEmpty()) item(key = "vide") { Dit(p.fileRefus?.takeIf { f == null } ?: if (f == null && lecteur != null) "Chargement" else "Aucun titre à suivre") }
            else if (!modifiable) {
                itemsIndexed(ordre, key = { _, r -> r.cle }) { _, r -> LigneTitre(x.g, r.element, false, null, null) }
                if (f != null) item(key = "pourquoi") { Dit(if (l?.aleatoire == true) "Ordre à changer hors de la lecture aléatoire" else if (f.total > ordre.size) "Ordre fixe au-delà de 200 titres" else "Ordre fixe pour cette file") }
            } else items(ordre, key = { it.cle }) { r ->
                val tient = tenu == r.cle; val i = ordre.indexOf(r); val t by rememberUpdatedState(r)
                LigneFile(
                    x, r.element, Modifier.zIndex(if (tient) 1f else 0f).then(if (reduites || tient) Modifier else Modifier.animateItem()).graphicsLayer { if (tenu == r.cle) { translationY = decale; scaleX = 1.02f; scaleY = 1.02f } }.then(if (tient) Modifier.flottant(20.c) else Modifier),
                    poignee = Modifier.pointerInput(r.cle) {
                        detectVerticalDragGestures(
                            onDragStart = { p.fileTenue = true; decale = 0f; tenu = t.cle; Haptics.long(vue) },
                            onDragEnd = { tenu = null; decale = 0f; p.fileTenue = false; envoie(ordre) }, onDragCancel = { tenu = null; decale = 0f; p.fileTenue = false; ordre = rangs },
                        ) { c, dy -> c.consume(); decale += dy; franchit(t.cle) }
                    },
                    onMonte = if (i > 0) ({ bouge(r.cle, i - 1); envoie(ordre) }) else null, onDescend = if (i < ordre.lastIndex) ({ bouge(r.cle, i + 1); envoie(ordre) }) else null,
                    onRetire = if (ReglesPartoutTel.retirable(ordre.size)) ({ ordre = ordre - r; envoie(ordre) }) else null,
                )
            }
        }
        ArretProgramme(x, Modifier.align(Alignment.BottomCenter).padding(bottom = m.bas - 46.u + 12.c))
    }
}

/** Ce qui joue, en creux. */
@Composable
private fun LigneCourante(x: Partout, c: ElementMusique) = Row(
    Modifier.fillMaxWidth().padding(horizontal = if (LocalForme.current.deplie) 0.c else 12.c).height(68.c).creux(20.c).padding(horizontal = 12.c), Arrangement.spacedBy(15.c), Alignment.CenterVertically,
) {
    Pochette(x.e.pochette ?: imageDe(x.g, c), Traits205.note, Modifier.size(50.c), 12.c, 22.c)
    Noms(c, VIOLET, Modifier.weight(1f))
    c.dureeS?.takeIf { it > 0 }?.let { Text(work.igor.voiture.ecrans.musique.ReglesMusique.duree(it), style = nombres(15f), maxLines = 1) }
}

@Composable
private fun Noms(c: ElementMusique, couleur: androidx.compose.ui.graphics.Color, modifier: Modifier) = Column(modifier) {
    Text(c.nom, style = lettres(18f, couleur), maxLines = 1, overflow = TextOverflow.Ellipsis)
    c.artiste?.let { Text(it, style = lettres(14.5f, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Un titre à suivre : le toucher le joue, sa poignée le déplace, sa croix le retire ; les mêmes gestes en actions d'accessibilité. */
@Composable
private fun LigneFile(x: Partout, t: ElementMusique, modifier: Modifier, poignee: Modifier, onMonte: (() -> Unit)?, onDescend: (() -> Unit)?, onRetire: (() -> Unit)?) = Row(
    Modifier.padding(horizontal = if (LocalForme.current.deplie) 0.c else 12.c).then(modifier).fillMaxWidth().height(68.c)
        .semantics { contentDescription = nomDe(t); customActions = listOfNotNull(onMonte?.let { f -> CustomAccessibilityAction("Monter") { f(); true } }, onDescend?.let { f -> CustomAccessibilityAction("Descendre") { f(); true } }) }
        .clickable(null, AppuiIgor, role = Role.Button) { x.g.touche(t) }.padding(start = 12.c), Arrangement.spacedBy(15.c), Alignment.CenterVertically,
) {
    Pochette(imageDe(x.g, t), Traits205.note, Modifier.size(50.c), 12.c, 22.c)
    Noms(t, CLAIR, Modifier.weight(1f))
    Row {
        if (onRetire != null) Nu(Traits205.croix, "Retirer de la file : ${t.nom}", couleur = Tons.eteint, onClick = onRetire)
        Box(poignee.size(48.c), contentAlignment = Alignment.Center) { Picto(Traits205.poignee, Tons.pale, 22.c) }
    }
}

/** Quand la musique s'arrêtera d'elle-même. */
@Composable
private fun ArretProgramme(x: Partout, modifier: Modifier) {
    val p = x.p; val e = x.e; var ouvert by remember { mutableStateOf(false) }; val a = p.vue?.arret; val mot = ReglesPartoutTel.arret(a, x.horloge())
    Row(
        modifier.padding(horizontal = if (LocalForme.current.deplie) 0.c else 24.c).fillMaxWidth().height(64.c).flottant(30.c).semantics(mergeDescendants = true) { contentDescription = "Arrêt programmé : $mot" }
            .clickable(null, AppuiIgor, role = Role.Button) { ouvert = true }.padding(horizontal = 22.c), Arrangement.spacedBy(16.c), Alignment.CenterVertically,
    ) { Picto(Traits205.lune, CLAIR, 23.c); Text("Arrêt programmé", style = lettres(16.5f), modifier = Modifier.weight(1f)); Text(mot, style = lettres(16.5f, if (a != null) VIOLET else Tons.pale)) }
    if (ouvert) FeuilleArret(a, { ouvert = false }) { c -> ouvert = false; x.g.fais { when (c) { is ChoixArret.Dans -> p.programme(e, c.minutes, x.horloge()); ChoixArret.Fin -> p.programmeFin(e); ChoixArret.Annuler -> p.programmeAnnule(e) } } }
}

internal sealed interface ChoixArret { data class Dans(val minutes: Int) : ChoixArret; data object Fin : ChoixArret; data object Annuler : ChoixArret }

@Composable
internal fun FeuilleArret(a: ArretMusique?, onFerme: () -> Unit, onChoix: (ChoixArret) -> Unit) = Feuille(onFerme) {
    val choix = listOf(15, 30, 45, 60).map { "Dans $it min" to ChoixArret.Dans(it) } + ("Fin du titre" to ChoixArret.Fin) + if (a != null) listOf("Annuler l'arrêt" to ChoixArret.Annuler) else emptyList()
    ChoixDeFeuille("Arrêt programmé", choix.map { it.first }, choix.indexOfFirst { it.second == ChoixArret.Fin }.takeIf { a == ArretMusique.FinDuTitre }) { onChoix(choix[it].second) }
}
