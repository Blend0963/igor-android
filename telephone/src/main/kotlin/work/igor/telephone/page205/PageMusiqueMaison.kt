package work.igor.telephone.page205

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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.MusicCard
import work.igor.commun.View
import work.igor.commun.favoriteCall
import work.igor.commun.nowPlaying
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.coeur.plein
import work.igor.telephone.musique.MusiqueTelephone
import work.igor.telephone.musique.PageMusiqueTel
import work.igor.telephone.musique.ReglesEnceintes
import work.igor.telephone.page205.musique.*
import work.igor.theme.AppuiIgor
import work.igor.theme.CourbeIgor
import work.igor.theme.animationsReduites
import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.creux
import work.igor.theme.defileEnLigne
import work.igor.theme.degradeEnBiais
import work.igor.theme.verre
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.ecrans.musique.ReglesMusique
import work.igor.voiture.ecrans.musique.SourceRadio
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.TypeMusique

/*
 * La musique de la maison (croquis 238, planche 2). Plié : Lecture, la pochette fondue dans la page ; Bibliothèque ; une
 * playlist ouverte ; la feuille Enceintes. Déplié : ce qui joue à gauche, la bibliothèque à droite. L'état et les demandes
 * sont ceux de l'autoradio ([EtatMusique]). Un Igor qui connaît la musique partout ouvre les pages du croquis 239
 * ([PagesPartout]) ; celles-ci restent pour un Igor plus ancien. Gardés de la page d'avant : les favoris de la carte, les musiques reconnues.
 */

private const val RELECTURE_MS = 3_000L
private const val PAUSE_MS = 350L
private const val AVIS_MS = 4_000L
/** Les genres d'une recherche ; null : tous. */
private val GENRES = listOf<TypeMusique?>(null) + TypeMusique.CHERCHES

@Composable
internal fun PageMusiqueMaison(m: MusiqueTelephone, horloge: () -> Long, visible: Boolean, suite: @Composable () -> Unit = {}) {
    val e = m.etat; val client = m.client; val p = m.partout; val partout = p != null && !p.ancien
    val portee = rememberCoroutineScope()
    var maintenant by remember { mutableLongStateOf(horloge()) }
    var enceintes by remember { mutableStateOf(false) }
    if (client != null && visible) {
        val cycle = LocalLifecycleOwner.current
        LaunchedEffect(client) { cycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { while (true) { delay(1_000); maintenant = horloge() } }
            while (true) { p?.litVue(e); p?.vue?.let(m::noteVolumes); e.litLecture(client, horloge); delay(RELECTURE_MS) }
        } }
        LaunchedEffect(client) { e.litRecents(client) }
        // Page ouverte : ce téléphone écoute les ordres, la musique peut y venir.
        if (p != null && partout) {
            LaunchedEffect(p, cycle) { cycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { p.pageOuverte() } }
            LaunchedEffect(p) { p.litSelections(); p.litRadios(e) }
        }
        LaunchedEffect(client) { e.litStations(client) }
        LaunchedEffect(client, e.rayon, e.relance) { e.litRayon(client) }
        LaunchedEffect(client, e.texte, e.genre, e.rayon) { if (e.recherche) { delay(PAUSE_MS); e.litRecherche(client) } }
        LaunchedEffect(client, e.ouvert?.element) { e.litContenu(client) }
    }
    LaunchedEffect(e.avis) { if (e.avis != null) { delay(AVIS_MS); e.avis = null } }
    val g = Gestes(m, maintenant, { enceintes = true }, if (p != null && partout) ({ p.montre(e, PageMusiqueTel.Lecture) }) else ({ e.montre(VueMusique.Lecture) }), { p == null || p.ancien || p.avantDeJouer(e) }) { f ->
        if (client != null) portee.launch { f(client); delay(500); p?.litVue(e); e.litLecture(client, horloge) }
    }
    if (!partout && LocalOnBackPressedDispatcherOwner.current != null) BackHandler(enabled = visible && (e.ouvert != null || e.recherche)) { e.retour() }
    Box(Modifier.fillMaxSize()) {
        if (p != null && partout) PagesPartout(Partout(g, p, visible, horloge), suite) else if (LocalForme.current.deplie) Deplie(g, suite) else Plie(g, suite)
        // Ce que le dernier geste a donné : sous les vues, sur sa propre pièce, lisible devant toute pochette.
        e.avis?.let { a -> Box(Modifier.align(Alignment.TopCenter).padding(top = LocalMargesSocle.current.haut + 6.c, start = 28.c, end = 28.c).flottant(22.c).padding(horizontal = 22.c, vertical = 11.c)) { Text(a, style = lettres(16f), maxLines = 2, overflow = TextOverflow.Ellipsis) } }
    }
    if (enceintes) FeuilleEnceintes(m, g.fais) { enceintes = false }
}

/** Ce que la page d'avant avait en plus : les favoris de la carte, les musiques reconnues, les autres cartes de la vue. */
@Composable
internal fun Reste(vue: View, carte: MusicCard, env: CardEnv, e: EtatMusique) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.u)) {
    val lecteur = e.lecture?.lecteur?.takeIf { it in carte.players } ?: carte.players.firstOrNull()
    if (lecteur != null && carte.favorites.isNotEmpty()) Carte("Favoris de la maison") {
        val absent = nowPlaying(lecteur, env.states[lecteur]).gone
        Pilules { carte.favorites.forEach { f -> Pilule(f.name, actif = !absent) { env.onCall(favoriteCall(lecteur, f)) } } }
    }
    env.sousLecteur?.let { f -> carte.players.firstOrNull()?.let { f(it) } }
    AutresCartes(vue, listOf(carte), env)
}

// ── Les deux formes ──

@Composable
private fun Plie(g: Gestes, suite: @Composable () -> Unit) {
    val e = g.e; val m = LocalMargesSocle.current
    val reduites = LocalInspectionMode.current || animationsReduites()
    Box(Modifier.fillMaxSize()) {
        val ou: Any = e.ouvert?.element ?: if (e.vue == VueMusique.Lecture) VueMusique.Lecture else VueMusique.Bibliotheque
        AnimatedContent(ou, Modifier.fillMaxSize(), label = "musique", transitionSpec = {
            if (reduites) (fadeIn(tween(0)) togetherWith fadeOut(tween(0))).using(SizeTransform(clip = false))
            else { val sens = if (rang(targetState) >= rang(initialState)) 1 else -1; (fadeIn(tween(280)) + slideInHorizontally(tween(380, easing = CourbeIgor)) { sens * it / 14 } togetherWith fadeOut(tween(160))).using(SizeTransform(clip = false)) }
        }) { v ->
            when (v) {
                is ElementMusique -> Contenu(g, v)
                VueMusique.Lecture -> Lecture(g, suite)
                else -> Bibliotheque(g, rememberLazyListState())
            }
        }
        if (ou != VueMusique.Lecture && e.lecture?.titre != null && !clavierLeve()) LecteurDuBas(g, Modifier.align(Alignment.BottomCenter).padding(bottom = m.bas - 46.u + 12.c))
        Tete(g)
    }
}

private fun rang(v: Any) = when (v) { VueMusique.Lecture -> 0; VueMusique.Bibliotheque -> 1; else -> 2 }

@Composable
private fun Deplie(g: Gestes, suite: @Composable () -> Unit) {
    val e = g.e; val m = LocalMargesSocle.current
    Row(Modifier.fillMaxSize().auDessusDuClavier().padding(horizontal = 44.u)) {
        Box(Modifier.width(360.c).fillMaxHeight().padding(top = 40.c, bottom = m.bas - 20.u), contentAlignment = Alignment.TopCenter) {
            val seul = rememberScrollState()
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Une fenêtre basse : la pochette cède la place aux commandes.
                val cote = minOf(maxWidth, (maxHeight - 330.c).coerceAtLeast(120.c))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Pochette(e.pochette, Traits205.note, Modifier.size(cote), 28.c, 90.c)
                    Column(Modifier.fillMaxWidth().padding(top = 22.c), verticalArrangement = Arrangement.spacedBy(16.c)) { Commandes(g, 30f, coeur = true) }
                }
            }
        }
        Spacer(Modifier.width(40.c))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            val liste = rememberLazyListState()
            val x = e.ouvert?.element
            if (x != null) Contenu(g, x) else Bibliotheque(g, liste, suite)
        }
    }
}

/** En haut : les deux vues, et le cœur ou la loupe ; une playlist ouverte n'a que son retour. */
@Composable
private fun BoxScope.Tete(g: Gestes) {
    val e = g.e; val m = LocalMargesSocle.current
    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(start = 24.c, end = 14.c, top = m.haut - 92.u).height(48.c), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (e.ouvert != null) { Nu(Traits205.chevronGauche, "Retour", Modifier.layoutAGauche()) { e.ouvert = null }; return@Row }
        Row(horizontalArrangement = Arrangement.spacedBy(26.c)) {
            listOf(VueMusique.Lecture, VueMusique.Bibliotheque).forEach { v ->
                val ici = (e.vue == VueMusique.Lecture) == (v == VueMusique.Lecture)
                Box(Modifier.height(48.c).semantics { selected = ici }.clickable(null, AppuiIgor, role = Role.Tab) { e.montre(v) }, contentAlignment = Alignment.Center) {
                    Text(v.nom, style = lettres(20f, if (ici) Color.White else Color(0xB3FFFFFF), if (ici) FontWeight.Medium else FontWeight.Normal), maxLines = 1)
                }
            }
        }
        if (e.vue == VueMusique.Lecture && e.lecture?.titre != null) Nu(Traits205.coeur, e.motCoeur, couleur = if (e.gardee) VIOLET else CLAIR) { g.fais { e.favori(it) } }
    }
}

// ── Lecture ──

@Composable
private fun Lecture(g: Gestes, suite: @Composable () -> Unit) {
    val e = g.e; val l = e.lecture; val m = LocalMargesSocle.current; val etat = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val haut = maxHeight
        PochetteFondue(e.pochette, 500.c, etat)
        Liste(etat, null, 0.dp) {
            item {
                Column(Modifier.fillMaxWidth().heightIn(min = haut).padding(start = 28.c, end = 28.c, top = m.haut + 40.c, bottom = m.bas), Arrangement.spacedBy(25.c, Alignment.Bottom)) {
                    if (e.pochette == null) Box(Modifier.fillMaxWidth().weight(1f, fill = false).height(200.c), contentAlignment = Alignment.Center) { Picto(Traits205.note, Tons.eteint, 90.c) }
                    Commandes(g, 39f)
                }
            }
            val suivants = l?.suivants.orEmpty()
            if (suivants.isNotEmpty()) {
                item { Intitule("À suivre") }
                itemsIndexed(suivants) { _, x -> LigneTitre(g, x, false, null, null) }
            }
            item { Box(Modifier.padding(start = 28.u, end = 28.u, top = 24.c)) { suite() } }
        }
    }
}

/** Le titre, l'avancée, les boutons, l'enceinte. */
@Composable
private fun Commandes(g: Gestes, taille: Float, coeur: Boolean = false) {
    val l = g.e.lecture
    TitreMusique(g, taille, coeur)
    AvanceeMusique(g)
    BoutonsMusique(g)
    if (l != null) Row(Modifier.fillMaxWidth().height(62.c).verre(31.c).padding(end = 20.c), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.fillMaxHeight().semantics { contentDescription = "Enceintes" }.clickable(null, AppuiIgor, role = Role.Button, onClick = g.enceintes).padding(start = 20.c, end = 14.c), Arrangement.spacedBy(14.c), Alignment.CenterVertically) {
            Picto(Traits205.enceinte, CLAIR, 23.c)
            Text(ReglesEnceintes.nom(l), style = lettres(17f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(largeurDuNom(110.c, ReglesEnceintes.nom(l))))
        }
        Volume(l.volume, "Volume", Modifier.weight(1f)) { v -> g.fais { c -> g.m.volume(c, l.lecteur, v) } }
    }
}

// ── Bibliothèque ──

@Composable
internal fun Bibliotheque(g: Gestes, etat: LazyListState, suite: (@Composable () -> Unit)? = null, haut: Dp? = null, recents: Boolean = true, champ: Modifier = Modifier) {
    val e = g.e; val m = LocalMargesSocle.current; val deplie = LocalForme.current.deplie; val bord = if (deplie) 0.c else 28.c
    Liste(etat, pied(e), haut ?: if (deplie) 46.c else m.haut + 14.c) {
        item(key = "champ") {
            ChampCreux(e.texte, if (e.enRadio) "Station de radio" else "Titre, artiste, album, podcast", champ.padding(horizontal = if (deplie) 0.dp else 24.c), hauteur = 54 * 1.65f, droite = {
                if (e.texte.isEmpty()) Box(Modifier.size(48.c), contentAlignment = Alignment.Center) { Picto(Traits205.loupe, Tons.eteint, 22.c) } else Nu(Traits205.croix, "Effacer") { e.ecrit("") }
            }) { e.ecrit(it) }
        }
        if (e.recherche) {
            val l = (e.trouves as? ListeMusique.Elements)?.elements
            item(key = "choix") { if (e.enRadio) Sources(e, bord) else Choix(GENRES, e.genre, { it?.let(ReglesMusique::genres) ?: "Tout" }, bord) { e.choisitGenre(it) } }
            if (l.isNullOrEmpty()) item { Dit(if (e.texte.trim().length < 2) "" else mot(e.trouves, "Aucun résultat")) }
            else itemsIndexed(l) { _, x -> LigneTitre(g, x, ReglesMusique.joue(x, e.lecture), null, ReglesMusique.sousNom(x), station = true) }
            return@Liste
        }
        if (recents && e.recents.isNotEmpty()) {
            item(key = "recents") {
                Intitule("Écoutés récemment", bord)
                Row(Modifier.fillMaxWidth().defileEnLigne(rememberScrollState(), fondu = 56.dp).padding(horizontal = bord), Arrangement.spacedBy(18.c)) { e.recents.forEach { x -> CarteElement(g, x, Modifier.width(158.c)) } }
            }
        }
        item(key = "rayons") {
            Choix(Rayon.entries, e.rayon, { it.nom }, bord) { e.choisit(it) }
        }
        if (e.rayon == Rayon.Radios) {
            item(key = "sources") { Sources(e, bord, 0.dp) }
            val s = (e.mesStations as? ListeMusique.Elements)?.elements
            if (e.source != SourceRadio.Mes) item { Dit("Nom d'une station à saisir en haut") }
            else if (s.isNullOrEmpty()) item { Dit(mot(e.mesStations, "Aucune station : Radio Browser et Deezer pour en ajouter")) }
            else itemsIndexed(s) { _, x -> LigneTitre(g, x, false, null, ReglesMusique.sousNom(x), station = e.estFavorite(x)) }
            if (suite != null) item(key = "suite") { Box(Modifier.padding(top = 16.c)) { suite() } }
            return@Liste
        }
        val l = (e.liste as? ListeMusique.Elements)?.elements
        if (l.isNullOrEmpty()) item { Dit(mot(e.liste, "Aucun élément dans ce rayon")) }
        else if (e.rayon.type == TypeMusique.Titre) itemsIndexed(l) { _, x -> LigneTitre(g, x, ReglesMusique.joue(x, e.lecture), null, null) }
        else itemsIndexed(l.chunked(2)) { _, deux ->
            Row(Modifier.fillMaxWidth().padding(start = bord, end = bord, bottom = 24.c), Arrangement.spacedBy(20.c)) { deux.forEach { CarteElement(g, it, Modifier.weight(1f)) }; if (deux.size == 1) Spacer(Modifier.weight(1f)) }
        }
        if (suite != null) item(key = "suite") { Box(Modifier.padding(top = 16.c)) { suite() } }
    }
}

/** Une playlist, un album, un artiste ou un podcast ouvert. */
@Composable
internal fun Contenu(g: Gestes, x: ElementMusique) {
    val e = g.e; val m = LocalMargesSocle.current; val deplie = LocalForme.current.deplie; val etat = rememberLazyListState(); val image = imageDe(g, x)
    val o = e.ouvert?.takeIf { it.element == x }; val liste = o?.liste ?: ListeMusique.EnCours; val podcast = x.type == TypeMusique.Podcast
    val l = (liste as? ListeMusique.Elements)?.elements
    Box(Modifier.fillMaxSize()) {
        if (!deplie) PochetteFondue(image, 400.c, etat)
        Liste(etat, pied(e), if (deplie) 46.c else m.haut) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = if (deplie) 0.dp else 28.c)) {
                    if (deplie) Row(Modifier.padding(bottom = 18.c), Arrangement.spacedBy(12.c), Alignment.CenterVertically) { Nu(Traits205.chevronGauche, "Retour") { e.ouvert = null }; Pochette(image, traitDe(x.type), Modifier.size(110.c), 18.c, 40.c) }
                    else Spacer(Modifier.height(170.c))
                    Text(x.nom, style = lettres(39f, CLAIR, FontWeight.Light, 1.08f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(x.artiste, ReglesMusique.combien(o)).joinToString(" · "), style = lettres(18f, Color(0xFFBDB6AA)), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.c))
                    Row(Modifier.padding(top = 18.c, bottom = 20.c), Arrangement.spacedBy(12.c)) {
                        if (podcast) Gros("Lire", Traits205.lecture, true) { g.lit(x) }
                        else { Gros("Écouter", Traits205.lecture, true) { g.ecoute(x, false) }; Gros("Aléatoire", Traits205.aleatoire, false) { g.ecoute(x, true) } }
                    }
                }
            }
            if (l.isNullOrEmpty()) item { Dit(mot(liste, if (podcast) "Aucun épisode" else "Aucun titre")) }
            else itemsIndexed(l) { i, t -> LigneTitre(g, t, ReglesMusique.joue(t, e.lecture), i + 1, null) }
            if (o?.suite == true) item(key = "suite") {
                Box(Modifier.fillMaxWidth().padding(vertical = 18.c).height(54.c), contentAlignment = Alignment.Center) { if (o.suiteEnCours) Text("Chargement", style = lettres(17f, Tons.pale)) else Gros("Afficher la suite", null, false) { g.fais { e.litSuite(it) } } }
            }
        }
    }
}

// ── Enceintes ──

@Composable
internal fun FeuilleEnceintes(m: MusiqueTelephone, fais: (suspend (ClientMusique) -> Unit) -> Unit, onFerme: () -> Unit) {
    val l = m.etat.lecture; val c = m.client
    if (c != null) LaunchedEffect(l?.lecteurs?.map { it.lecteur }) { m.litVolumes(c) }
    Feuille(onFerme) { Enceintes(m, fais, onFerme) }
}

@Composable
private fun ColumnScope.Enceintes(m: MusiqueTelephone, fais: (suspend (ClientMusique) -> Unit) -> Unit, onFerme: () -> Unit) {
    val l = m.etat.lecture
    Text("Enceintes", style = lettres(26f, CLAIR, FontWeight.Light), modifier = Modifier.padding(bottom = 10.c))
    if (l == null) { Text("Aucune enceinte", style = lettres(17f, Tons.pale), modifier = Modifier.padding(vertical = 16.c)); return }
    val (ensemble, autres) = ReglesEnceintes.partage(l); val chef = ReglesEnceintes.chef(l)
    ensemble.forEach { x ->
        Row(Modifier.fillMaxWidth().padding(vertical = 12.c), Arrangement.spacedBy(16.c), Alignment.CenterVertically) {
            RondEnceinte(true)
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 30.c), verticalAlignment = Alignment.CenterVertically) {
                    Text(x.nom, style = lettres(17f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (x.lecteur != chef) Action("Retirer", x.nom) { fais { m.groupe(it, x.lecteur, false) } }
                }
                Volume(if (x.lecteur == l.lecteur) l.volume else m.volumes[x.lecteur], "Volume : ${x.nom}", Modifier.fillMaxWidth()) { v -> fais { m.volume(it, x.lecteur, v) } }
            }
        }
    }
    autres.forEach { x ->
        val la = x.etat != EtatLecture.Indisponible
        Row(Modifier.fillMaxWidth().padding(vertical = 8.c), Arrangement.spacedBy(16.c), Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).semantics { contentDescription = "Commander : ${x.nom}" }.then(if (la) Modifier.clickable(null, AppuiIgor, role = Role.Button) { m.etat.choisitEnceinte(x.lecteur); fais { }; onFerme() } else Modifier),
                Arrangement.spacedBy(16.c), Alignment.CenterVertically,
            ) {
                RondEnceinte(false)
                Column {
                    Text(x.nom, style = lettres(17f, if (la) CLAIR else Tons.eteint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val etat = when (x.etat) { EtatLecture.Lecture -> "En lecture"; EtatLecture.Indisponible -> "Hors ligne"; else -> null }
                    if (etat != null) Text(etat, style = lettres(14.5f, Tons.pale), maxLines = 1)
                }
            }
            if (la) Action("Ajouter", x.nom) { fais { m.groupe(it, x.lecteur, true) } }
        }
    }
}

@Composable
private fun Action(mot: String, enceinte: String, onClick: () -> Unit) = Box(Modifier.height(48.c).semantics { contentDescription = "$mot : $enceinte" }.clickable(null, AppuiIgor, role = Role.Button, onClick = onClick).padding(horizontal = 8.c), contentAlignment = Alignment.CenterEnd) { Text(mot, style = lettres(16.5f, Tons.pale), maxLines = 1) }

@Composable
private fun RondEnceinte(joue: Boolean) = Box(Modifier.size(50.c).then(if (joue) Modifier.plein(25.c, degradeEnBiais(145f, Color(0xFFD3BFF5), Color(0xFF9F7FE0)), Color(0x73B79CF0)) else Modifier.creux(25.c)), contentAlignment = Alignment.Center) { Picto(Traits205.enceinte, if (joue) Color(0xFF17111F) else CLAIR, 24.c) }

