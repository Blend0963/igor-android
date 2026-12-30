package work.igor.telephone.page205.musique

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import work.igor.telephone.musique.ParolesTel
import work.igor.telephone.musique.ReglesPartoutTel
import work.igor.telephone.page205.*
import work.igor.theme.AppuiIgor
import work.igor.theme.CourbeIgor
import work.igor.theme.animationsReduites
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.LigneParoles
import work.igor.voiture.musique.ParolesVue

/** Après un défilement au doigt, les paroles se remettent à suivre. */
private const val REPRISE_MS = 4_000L

/** Les paroles suivent la chanson ; toucher une ligne y va. */
@Composable
internal fun Paroles(x: Partout) {
    val e = x.e; val p = x.p; val m = LocalMargesSocle.current; val deplie = LocalForme.current.deplie; val l = e.lecture
    val lecteur = l?.lecteur; val titre = l?.titre
    LaunchedEffect(lecteur, titre, x.visible) { if (x.visible && lecteur != null && titre != null) while (p.paroles.de != "$lecteur|$titre" || p.paroles.aRedire && p.paroles.vue == null) { p.litParoles(lecteur, titre); if (p.paroles.aRedire) delay(5_000) } }
    val lues = p.paroles.takeIf { it.de == "$lecteur|$titre" } ?: ParolesTel()
    val pied = if (deplie) null else m.bas - 46.u + 217.c
    Box(Modifier.fillMaxSize()) {
        val v = lues.vue
        if (v != null) (if (v.synchro) Suivies(x, v, pied) else Simples(v, pied))
        else Text(
            if (titre == null) "Aucune musique" else if (p.vue?.paroles == false) "Paroles à activer dans les réglages d'Igor" else lues.phrase ?: "Recherche des paroles",
            style = lettres(20f, Tons.pale, ligne = 1.35f), modifier = Modifier.padding(start = if (deplie) 0.c else 28.c, end = 28.c, top = m.haut + 120.c),
        )
        if (!deplie) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 28.c, end = 28.c, bottom = m.bas - 46.u + 27.c), Arrangement.spacedBy(20.c)) { AvanceeMusique(x.g); BoutonsMusique(x.g) }
    }
}

/** La ligne chantée est en blanc, à hauteur des yeux ; les autres, pâles. */
@Composable
private fun Suivies(x: Partout, v: ParolesVue, pied: androidx.compose.ui.unit.Dp?) {
    val e = x.e; val p = x.p; val l = e.lecture; val fige = LocalInspectionMode.current; val reduites = fige || animationsReduites()
    val joue = l?.etat == EtatLecture.Lecture
    fun ou(t: Long): Int { val ici = if (ReglesPartoutTel.joueIci(p.vue, l?.lecteur)) p.telephone.position() else null; return ReglesPartoutTel.ligne(v.lignes, ici ?: p.horlogeParoles.position(t)) }
    // Avant le premier calcul de la ligne, l'horloge connaît la position.
    remember(l?.titre, l?.positionS, e.recueA, joue) { l?.positionS?.let { p.horlogeParoles.recale(l.titre, it, e.recueA, joue) }; 0 }
    var ligne by remember(v) { mutableIntStateOf(ou(x.horloge())) }
    if (!fige) LaunchedEffect(v, x.visible, joue) { while (x.visible) { ligne = ou(x.horloge()); delay(if (joue) 120 else 600) } }
    val etat = rememberLazyListState(ligne.coerceAtLeast(0))
    var mainA by remember { mutableLongStateOf(0L) }; var tenue by remember { mutableStateOf(false) }
    LaunchedEffect(etat) { etat.interactionSource.interactions.collect { tenue = it is DragInteraction.Start; mainA = x.horloge() } }
    LaunchedEffect(ligne, tenue) {
        if (fige || tenue) return@LaunchedEffect
        delay((mainA + REPRISE_MS - x.horloge()).coerceIn(0, REPRISE_MS))
        val i = ligne.coerceAtLeast(0)
        if (reduites) etat.scrollToItem(i) else etat.animateScrollToItem(i)
    }
    Liste(etat, pied, LocalMargesSocle.current.haut + 206.c) {
        itemsIndexed(v.lignes) { i, t -> Ligne239(t, i == ligne, reduites) { t.ms?.let { ms -> mainA = 0; ligne = i; x.g.fais { p.vaA(e, ms, x.horloge()) } } } }
        // La dernière ligne monte elle aussi à hauteur des yeux.
        item { Box(Modifier.padding(top = 160.c)) }
    }
}

@Composable
private fun Ligne239(t: LigneParoles, ici: Boolean, reduites: Boolean, onClick: () -> Unit) {
    val couleur by animateColorAsState(if (ici) Color.White else Color(0x59FFFFFF), if (reduites) snap() else tween(500), label = "ligne")
    val part by animateFloatAsState(if (ici) 1.04f else 1f, if (reduites) snap() else tween(500, easing = CourbeIgor), label = "ligne")
    val bord = if (LocalForme.current.deplie) 0.c else 28.c
    val pause = t.texte.isBlank()
    Box(
        Modifier.fillMaxWidth().then(if (t.ms != null) Modifier.semantics { selected = ici; if (pause) contentDescription = "Passage sans paroles" }.clickable(null, AppuiIgor, role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = bord, end = bord + 8.c, top = 11.c, bottom = 11.c).graphicsLayer { scaleX = part; scaleY = part; transformOrigin = TransformOrigin(0f, .5f) },
    ) { if (pause) Picto(Traits205.note, couleur, 30.c) else Text(t.texte, style = lettres(30f, couleur, FontWeight.Medium, 1.18f)) }
}

/** Sans heure pour chaque ligne : le texte, à lire. */
@Composable
private fun Simples(v: ParolesVue, pied: androidx.compose.ui.unit.Dp?) {
    val bord = if (LocalForme.current.deplie) 0.c else 28.c
    Liste(rememberLazyListState(), pied, LocalMargesSocle.current.haut + 20.c) { itemsIndexed(v.lignes) { _, t -> Text(t.texte, style = lettres(21f, CLAIR, ligne = 1.35f), modifier = Modifier.padding(horizontal = bord, vertical = 4.c)) } }
}
