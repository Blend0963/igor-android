package work.igor.telephone.page205.musique

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import work.igor.telephone.musique.EtatPartout
import work.igor.telephone.musique.PageMusiqueTel
import work.igor.telephone.musique.ReglesPartoutTel
import work.igor.telephone.page205.*
import work.igor.theme.AppuiIgor
import work.igor.theme.CourbeIgor
import work.igor.theme.animationsReduites
import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.verre
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.GenreEnceinte

/*
 * La musique partout (croquis 239, planche 2). Plié : trois onglets, « Écouter », « Lecture », « Bibliothèque » ; depuis
 * Lecture s'ouvrent « Paroles », « À suivre » et « Enceintes ». Déplié : ce qui joue à gauche, le reste à droite.
 */

/** Ce que partagent les nouvelles pages. [horloge] : l'heure, à la milliseconde ; [visible] : la page est regardée. */
internal class Partout(val g: Gestes, val p: EtatPartout, val visible: Boolean, val horloge: () -> Long) {
    val e get() = g.e
    fun va(q: PageMusiqueTel) = p.montre(e, q)
}

@Composable
internal fun PagesPartout(x: Partout, suite: @Composable () -> Unit) {
    val e = x.e; val p = x.p; val sous = !p.page.onglet
    if (LocalOnBackPressedDispatcherOwner.current != null) BackHandler(enabled = x.visible && (e.ouvert != null || e.recherche || sous)) { if (sous) x.va(PageMusiqueTel.Lecture) else e.retour() }
    // La loupe d'« Écouter » mène au champ de la bibliothèque, prêt à écrire.
    val champ = remember { FocusRequester() }; var cherche by remember { mutableStateOf(false) }
    LaunchedEffect(cherche, p.page) { if (cherche && p.page == PageMusiqueTel.Bibliotheque) { cherche = false; runCatching { champ.requestFocus() } } }
    val onCherche = { x.va(PageMusiqueTel.Bibliotheque); cherche = true }
    Box(Modifier.fillMaxSize()) {
        FondVivant(e, anime = x.visible && e.lecture?.etat == EtatLecture.Lecture)
        if (LocalForme.current.deplie) Deplie(x, champ, onCherche, suite) else {
            Vues(x, p.page, champ, suite)
            val lecteur = p.page == PageMusiqueTel.Ecouter || p.page == PageMusiqueTel.Bibliotheque
            if (lecteur && e.lecture?.titre != null && !clavierLeve()) LecteurDuBas(x.g, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalMargesSocle.current.bas - 46.u + 12.c))
            Tete(x, p.page, PageMusiqueTel.entries.filter { it.onglet }, onCherche)
        }
    }
}

@Composable
private fun Deplie(x: Partout, champ: FocusRequester, onCherche: () -> Unit, suite: @Composable () -> Unit) {
    val e = x.e; val m = LocalMargesSocle.current
    val droite = if (x.p.page == PageMusiqueTel.Lecture) PageMusiqueTel.Ecouter else x.p.page
    Row(Modifier.fillMaxSize().auDessusDuClavier().padding(horizontal = 44.u)) {
        BoxWithConstraints(Modifier.width(360.c).fillMaxHeight().padding(top = 40.c, bottom = m.bas - 20.u), contentAlignment = Alignment.TopCenter) {
            // Une fenêtre basse : la pochette cède la place aux commandes.
            val cote = minOf(maxWidth, (maxHeight - 330.c).coerceAtLeast(120.c))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Pochette(e.pochette, Traits205.note, Modifier.size(cote), 28.c, 90.c)
                Column(Modifier.fillMaxWidth().padding(top = 22.c), verticalArrangement = Arrangement.spacedBy(16.c)) { Commandes239(x, 30f, coeur = true) }
            }
        }
        Spacer(Modifier.width(40.c))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Vues(x, droite, champ, suite)
            if (e.ouvert == null) Tete(x, droite, listOf(PageMusiqueTel.Ecouter, PageMusiqueTel.Bibliotheque), onCherche)
        }
    }
}

@Composable
private fun Vues(x: Partout, page: PageMusiqueTel, champ: FocusRequester, suite: @Composable () -> Unit) {
    val reduites = LocalInspectionMode.current || animationsReduites(); val m = LocalMargesSocle.current
    val ou: Any = x.e.ouvert?.element?.takeIf { page.onglet } ?: page
    AnimatedContent(ou, Modifier.fillMaxSize(), label = "musique", transitionSpec = {
        if (reduites) (fadeIn(tween(0)) togetherWith fadeOut(tween(0))).using(SizeTransform(clip = false))
        else { val sens = if (rang(targetState) >= rang(initialState)) 1 else -1; (fadeIn(tween(280)) + slideInHorizontally(tween(380, easing = CourbeIgor)) { sens * it / 14 } togetherWith fadeOut(tween(160))).using(SizeTransform(clip = false)) }
    }) { v ->
        when (v) {
            is ElementMusique -> Contenu(x.g, v)
            PageMusiqueTel.Lecture -> Lecture(x)
            PageMusiqueTel.Bibliotheque -> Bibliotheque(x.g, rememberLazyListState(), haut = m.haut + 14.c, recents = false, champ = Modifier.focusRequester(champ).focusGroup())
            PageMusiqueTel.Paroles -> Paroles(x)
            PageMusiqueTel.Suite -> ASuivre(x)
            PageMusiqueTel.Enceintes -> Enceintes(x)
            else -> Ecouter(x, suite)
        }
    }
}

private fun rang(v: Any) = (v as? PageMusiqueTel)?.ordinal ?: PageMusiqueTel.Bibliotheque.ordinal

/** En haut : les onglets et leur outil ; une page ouverte depuis Lecture : son retour et son nom. */
@Composable
private fun BoxScope.Tete(x: Partout, page: PageMusiqueTel, onglets: List<PageMusiqueTel>, onCherche: () -> Unit) {
    val e = x.e; val m = LocalMargesSocle.current; val bord = if (LocalForme.current.deplie) 0.c else 24.c
    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(start = bord, end = (bord - 10.c).coerceAtLeast(0.dp), top = m.haut - 92.u).height(48.c), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (!page.onglet) {
            Nu(Traits205.chevronGauche, "Retour", Modifier.layoutAGauche()) { x.va(PageMusiqueTel.Lecture) }
            Text(page.nom, style = lettres(19f, CLAIR, FontWeight.Medium), textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(48.c)); return@Row
        }
        if (e.ouvert != null) { Nu(Traits205.chevronGauche, "Retour", Modifier.layoutAGauche()) { e.ouvert = null }; return@Row }
        Row(horizontalArrangement = Arrangement.spacedBy(22.c)) {
            onglets.forEach { v ->
                val ici = v == page
                Box(Modifier.height(48.c).semantics { selected = ici }.clickable(null, AppuiIgor, role = Role.Tab) { x.va(v) }, contentAlignment = Alignment.Center) {
                    Text(v.nom, style = lettres(19f, if (ici) Color.White else Color(0xB3FFFFFF), if (ici) FontWeight.Medium else FontWeight.Normal), maxLines = 1)
                }
            }
        }
        if (page == PageMusiqueTel.Ecouter) Nu(Traits205.loupe, "Rechercher", onClick = onCherche)
        else if (page == PageMusiqueTel.Lecture && e.lecture?.titre != null) Nu(Traits205.coeur, e.motCoeur, couleur = if (e.gardee) VIOLET else CLAIR) { x.g.fais { e.favori(it) } }
    }
}

// ── Lecture ──

@Composable
private fun Lecture(x: Partout) {
    val e = x.e; val m = LocalMargesSocle.current; val etat = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val haut = maxHeight
        PochetteFondue(e.pochette, 500.c, etat)
        Liste(etat, m.bas - 46.u + 8.c, 0.dp) { item {
            Column(Modifier.fillMaxWidth().heightIn(min = haut - m.bas + 46.u - 32.c).padding(start = 28.c, end = 28.c, top = m.haut + 40.c), Arrangement.spacedBy(21.c, Alignment.Bottom)) {
                if (e.pochette == null) Box(Modifier.fillMaxWidth().height(200.c), contentAlignment = Alignment.Center) { Picto(Traits205.note, Tons.eteint, 90.c) }
                Commandes239(x, 39f)
            }
        } }
    }
}

/** Le titre, l'avancée, les boutons ; dessous, où elle joue, les paroles, la suite. */
@Composable
private fun Commandes239(x: Partout, taille: Float, coeur: Boolean = false) {
    val p = x.p; val nom = ReglesPartoutTel.nom(p.vue) ?: x.e.lecture?.enceinte?.nom ?: p.vue?.enceintes?.firstOrNull { p.choisie(it) }?.nom ?: "Enceintes"
    TitreMusique(x.g, taille, coeur)
    AvanceeMusique(x.g)
    BoutonsMusique(x.g)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.c), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).height(62.c).verre(31.c).semantics { contentDescription = "Enceintes : $nom" }.clickable(null, AppuiIgor, role = Role.Button) { x.va(PageMusiqueTel.Enceintes) }.padding(horizontal = 20.c), Arrangement.spacedBy(14.c), Alignment.CenterVertically) {
            Picto(traitDe(p.vue?.joue?.genre ?: p.vue?.enceintes?.firstOrNull { p.choisie(it) }?.genre ?: GenreEnceinte.Maison), CLAIR, 23.c)
            Text(if (p.enRoute != null) "Déplacement" else nom, style = lettres(17f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Rond(Traits205.paroles, "Paroles", 62 * 1.65f, picto = 24 * 1.65f) { x.va(PageMusiqueTel.Paroles) }
        Rond(Traits205.ensuite, "À suivre", 62 * 1.65f, picto = 24 * 1.65f) { x.va(PageMusiqueTel.Suite) }
    }
}

internal fun traitDe(g: GenreEnceinte): Trait205 = when (g) { GenreEnceinte.Telephone -> Traits205.mobile; GenreEnceinte.Voiture -> Traits205.voiture; GenreEnceinte.Pc -> Traits205.pc; GenreEnceinte.Maison -> Traits205.enceinte }
