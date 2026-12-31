package work.igor.telephone.page205.musique

import work.igor.theme.couleurVivante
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import work.igor.telephone.AskActivity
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
import work.igor.voiture.ecrans.musique.EtatArtiste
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
    if (LocalOnBackPressedDispatcherOwner.current != null) BackHandler(enabled = x.visible && (e.dessus != null || e.recherche || sous)) { if (sous) x.va(PageMusiqueTel.Lecture) else e.retour() }
    val onCherche = { e.ouvreRecherche(clavier = false) }
    Box(Modifier.fillMaxSize()) {
        FondVivant(e, anime = x.visible && e.lecture?.etat == EtatLecture.Lecture)
        if (LocalForme.current.deplie) Deplie(x, onCherche, suite) else {
            Vues(x, p.page, suite)
            val lecteur = p.page.onglet && (p.page != PageMusiqueTel.Lecture || e.dessus != null || e.recherche)
            if (lecteur && e.lecture?.titre != null && !clavierLeve()) LecteurDuBas(x.g, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalMargesSocle.current.bas - 46.u + 12.c))
            Tete(x, p.page, PageMusiqueTel.entries.filter { it.onglet }, onCherche)
        }
    }
}

@Composable
private fun Deplie(x: Partout, onCherche: () -> Unit, suite: @Composable () -> Unit) {
    val e = x.e; val m = LocalMargesSocle.current
    val droite = if (x.p.page == PageMusiqueTel.Lecture) PageMusiqueTel.Ecouter else x.p.page
    Row(Modifier.fillMaxSize().auDessusDuClavier().padding(horizontal = 44.u)) {
        BoxWithConstraints(Modifier.width(360.c).fillMaxHeight().padding(top = 40.c, bottom = m.bas - 20.u), contentAlignment = Alignment.TopCenter) {
            // Une fenêtre basse : la pochette cède la place aux commandes.
            val cote = minOf(maxWidth, (maxHeight - 330.c).coerceAtLeast(120.c))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Vignette(x.g, cote, remember { Rangement() }, null)
                Column(Modifier.fillMaxWidth().padding(top = 22.c), verticalArrangement = Arrangement.spacedBy(16.c)) { Commandes239(x, 30f, coeur = true) }
            }
        }
        Spacer(Modifier.width(40.c))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Vues(x, droite, suite)
            if (e.dessus == null && !e.recherche) Tete(x, droite, listOf(PageMusiqueTel.Ecouter, PageMusiqueTel.Bibliotheque), onCherche)
        }
    }
}

@Composable
private fun Vues(x: Partout, page: PageMusiqueTel, suite: @Composable () -> Unit) {
    val reduites = LocalInspectionMode.current || animationsReduites(); val m = LocalMargesSocle.current
    val ou: Any = if (!page.onglet) page else x.e.dessusDe ?: if (x.e.recherche) RECHERCHE else page
    AnimatedContent(ou, Modifier.fillMaxSize(), label = "musique", transitionSpec = {
        if (reduites) (fadeIn(tween(0)) togetherWith fadeOut(tween(0))).using(SizeTransform(clip = false))
        else { val sens = if (rang(targetState) >= rang(initialState)) 1 else -1; (fadeIn(tween(280)) + slideInHorizontally(tween(380, easing = CourbeIgor)) { sens * it / 14 } togetherWith fadeOut(tween(160))).using(SizeTransform(clip = false)) }
    }) { v ->
        when (v) {
            is ElementMusique -> Contenu(x.g, v)
            is EtatArtiste -> PageArtiste(x.g, v)
            RECHERCHE -> Recherche(x.g)
            PageMusiqueTel.Lecture -> Lecture(x)
            PageMusiqueTel.Bibliotheque -> Bibliotheque(x.g, rememberLazyListState(), haut = m.haut + 14.c, recents = false)
            PageMusiqueTel.Paroles -> Paroles(x)
            PageMusiqueTel.Suite -> ASuivre(x)
            PageMusiqueTel.Enceintes -> Enceintes(x)
            else -> Ecouter(x, suite)
        }
    }
}

/** À la place d'une vue : la recherche. */
internal const val RECHERCHE = "recherche"
private fun rang(v: Any) = (v as? PageMusiqueTel)?.ordinal ?: if (v == RECHERCHE) PageMusiqueTel.Bibliotheque.ordinal else PageMusiqueTel.entries.size

/** En haut : les onglets et leur outil ; une page ouverte depuis Lecture : son retour et son nom. */
@Composable
private fun BoxScope.Tete(x: Partout, page: PageMusiqueTel, onglets: List<PageMusiqueTel>, onCherche: () -> Unit) {
    val e = x.e; val m = LocalMargesSocle.current; val bord = if (LocalForme.current.deplie) 0.c else 24.c
    // La recherche et la page d'artiste ont leur propre retour.
    if (page.onglet && (e.artiste != null || e.recherche && e.dessus == null)) return
    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(start = bord, end = (bord - 10.c).coerceAtLeast(0.dp), top = m.haut - 92.u).height(48.c), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (!page.onglet) {
            Nu(Traits205.chevronGauche, "Retour", Modifier.layoutAGauche()) { x.va(PageMusiqueTel.Lecture) }
            Text(page.nom, style = lettres(19f, CLAIR, FontWeight.Medium), textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(48.c)); return@Row
        }
        if (e.ouvert != null) { Nu(Traits205.chevronGauche, "Retour", Modifier.layoutAGauche()) { e.retour() }; return@Row }
        Row(horizontalArrangement = Arrangement.spacedBy(22.c)) {
            onglets.forEach { v ->
                val ici = v == page
                Box(Modifier.height(48.c).semantics { selected = ici }.clickable(null, AppuiIgor, role = Role.Tab) { x.va(v) }, contentAlignment = Alignment.Center) {
                    Text(v.nom, style = lettres(19f, couleurVivante(if (ici) Color.White else Color(0xB3FFFFFF)), if (ici) FontWeight.Medium else FontWeight.Normal), maxLines = 1)
                }
            }
        }
        if (page == PageMusiqueTel.Ecouter) Row {
            val ctx = LocalContext.current
            Nu(Traits205.ecoute, "Reconnaître une musique") { AskActivity.reconnait(ctx) }
            Nu(Traits205.loupe, "Rechercher", onClick = onCherche)
        }
        else if (page == PageMusiqueTel.Lecture && e.lecture?.titre != null) Nu(Traits205.chevronBas, "Ranger le lecteur") { x.p.range(e) }
    }
}

// ── Lecture ──

@Composable
private fun Lecture(x: Partout) = PageLecture({ x.p.range(x.e) }, x.g) { Commandes239(x, 33f, coeur = true) }

/** La vignette de ce qui joue et ses commandes, sur la couleur de la pochette ; glissée vers le bas, la page se range ([onRange]). */
@Composable
internal fun PageLecture(onRange: () -> Unit, g: Gestes, dessous: (LazyListScope.() -> Unit)? = null, commandes: @Composable () -> Unit) {
    val m = LocalMargesSocle.current; val etat = rememberLazyListState(); val r = remember { Rangement() }
    BoxWithConstraints(Modifier.fillMaxSize().suitLeRangement(r)) {
        val haut = maxHeight - m.bas + 46.u - 32.c
        // Tout tient sans défiler : la vignette prend ce que les commandes lui laissent.
        val cote = minOf(maxWidth - 64.c, haut - m.haut - COMMANDES.c).coerceAtLeast(170.c)
        Liste(etat, m.bas - 46.u + 8.c, 0.dp) {
            item {
                Column(Modifier.fillMaxWidth().heightIn(min = haut).padding(start = 28.c, end = 28.c, top = m.haut + 6.c), Arrangement.spacedBy(20.c, Alignment.Bottom), Alignment.CenterHorizontally) {
                    Box(Modifier.padding(bottom = 12.c)) { Vignette(g, cote, r, onRange) { etat.firstVisibleItemIndex == 0 && etat.firstVisibleItemScrollOffset == 0 } }
                    commandes()
                }
            }
            dessous?.invoke(this)
        }
    }
}

/** La place des commandes sous la vignette, un titre sur deux lignes compris. */
private const val COMMANDES = 412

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
