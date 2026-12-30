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
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.MusicCard
import work.igor.commun.View
import work.igor.commun.favoriteCall
import work.igor.commun.nowPlaying
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.coeur.Feuille
import work.igor.telephone.coeur.ombre
import work.igor.telephone.coeur.plein
import work.igor.telephone.musique.MusiqueTelephone
import work.igor.telephone.musique.ReglesEnceintes
import work.igor.theme.AppuiIgor
import work.igor.theme.CourbeIgor
import work.igor.theme.animationsReduites
import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.clavier.placeDuClavier
import work.igor.theme.creux
import work.igor.theme.defileEnLigne
import work.igor.theme.degradeEnBiais
import work.igor.theme.verre
import work.igor.voiture.ecrans.musique.CommandeLecteur
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.ecrans.musique.ReglesMusique
import work.igor.voiture.ecrans.musique.SourceRadio
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.ModeJouer
import work.igor.voiture.musique.Repetition
import work.igor.voiture.musique.TypeMusique

/*
 * La musique de la maison (croquis 238, planche 2). Plié : Lecture, la pochette fondue dans la page ; Bibliothèque ; une
 * playlist ouverte ; la feuille Enceintes. Déplié : ce qui joue à gauche, la bibliothèque à droite. L'état et les demandes
 * sont ceux de l'autoradio ([EtatMusique]). Gardés de la page d'avant : les favoris de la carte, les musiques reconnues.
 */

/** Une distance du croquis 238, dessiné à 412 de large (le socle compte à 680). */
private val Number.c: Dp @Composable get() = (toFloat() * 1.65f).u
@Composable private fun lettres(taille: Float, couleur: Color = CLAIR, graisse: FontWeight = FontWeight.Normal, ligne: Float = 1.2f) = mots(taille * 1.65f, couleur, graisse, ligne)
@Composable private fun nombres(taille: Float, couleur: Color = Tons.pale) = chiffres(taille * 1.65f, couleur)
private val CLAIR = Color(0xFFF4EFE6)
private val VIOLET = Color(0xFFC4A8EE)
private const val RELECTURE_MS = 3_000L
private const val PAUSE_MS = 350L
private const val AVIS_MS = 4_000L
/** Les genres d'une recherche ; null : tous. */
private val GENRES = listOf<TypeMusique?>(null) + TypeMusique.entries

/** Ce que les vues font faire à Igor. */
private class Gestes(val m: MusiqueTelephone, val maintenant: Long, val fais: (suspend (ClientMusique) -> Unit) -> Unit, val enceintes: () -> Unit) {
    val e get() = m.etat
    fun commande(k: CommandeLecteur) = fais { e.commande(it, k) }
    fun touche(x: ElementMusique) = if (ReglesMusique.sOuvre(x)) e.ouvre(x) else fais { e.joue(it, x) }
    fun ensuite(x: ElementMusique) = fais { e.joue(it, x, ModeJouer.Ensuite) }
}

@Composable
internal fun PageMusiqueMaison(m: MusiqueTelephone, vue: View, carte: MusicCard, env: CardEnv, visible: Boolean) {
    val e = m.etat; val client = m.client
    val portee = rememberCoroutineScope()
    val horloge = { env.now().toInstant().toEpochMilli() }
    var maintenant by remember { mutableLongStateOf(horloge()) }
    var enceintes by remember { mutableStateOf(false) }
    if (client != null && visible) {
        val cycle = LocalLifecycleOwner.current
        LaunchedEffect(client) { cycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { while (true) { delay(1_000); maintenant = horloge() } }
            while (true) { e.litLecture(client, horloge); delay(RELECTURE_MS) }
        } }
        LaunchedEffect(client) { e.litRecents(client) }
        LaunchedEffect(client) { e.litStations(client) }
        LaunchedEffect(client, e.rayon, e.relance) { e.litRayon(client) }
        LaunchedEffect(client, e.texte, e.genre, e.rayon) { if (e.recherche) { delay(PAUSE_MS); e.litRecherche(client) } }
        LaunchedEffect(client, e.ouvert?.element) { e.litContenu(client) }
    }
    LaunchedEffect(e.avis) { if (e.avis != null) { delay(AVIS_MS); e.avis = null } }
    val g = Gestes(m, maintenant, { f -> if (client != null) portee.launch { f(client); delay(500); e.litLecture(client, horloge) } }) { enceintes = true }
    if (LocalOnBackPressedDispatcherOwner.current != null) BackHandler(enabled = visible && (e.ouvert != null || e.recherche)) { e.retour() }
    val suite: @Composable () -> Unit = { Reste(vue, carte, env, e) }
    Box(Modifier.fillMaxSize()) {
        if (LocalForme.current.deplie) Deplie(g, suite) else Plie(g, suite)
        // Ce que le dernier geste a donné : sous les vues, sur sa propre pièce, lisible devant toute pochette.
        e.avis?.let { a -> Box(Modifier.align(Alignment.TopCenter).padding(top = LocalMargesSocle.current.haut + 6.c, start = 28.c, end = 28.c).flottant(22.c).padding(horizontal = 22.c, vertical = 11.c)) { Text(a, style = lettres(16f), maxLines = 2, overflow = TextOverflow.Ellipsis) } }
    }
    if (enceintes) FeuilleEnceintes(m, g.fais) { enceintes = false }
}

/** Ce que la page d'avant avait en plus : les favoris de la carte, les musiques reconnues, les autres cartes de la vue. */
@Composable
private fun Reste(vue: View, carte: MusicCard, env: CardEnv, e: EtatMusique) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.u)) {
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

@Composable private fun clavierLeve(): Boolean = placeDuClavier().getBottom(LocalDensity.current) > 0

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

@Composable private fun Modifier.layoutAGauche(): Modifier { val d = 10.c; return graphicsLayer { translationX = -d.toPx() } }

// ── Lecture ──

/** La pochette pleine largeur, fondue dans la page ; elle suit le défilement et s'efface. */
@Composable
private fun PochetteFondue(image: ImageBitmap?, hauteur: Dp, liste: LazyListState) {
    if (image == null) return
    Image(
        image, null, contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().height(hauteur).graphicsLayer {
            val y = defile(liste); translationY = -y * .6f; alpha = (1f - y / size.height).coerceIn(0f, 1f); compositingStrategy = CompositingStrategy.Offscreen
        }.drawWithContent {
            drawContent()
            // Sombre en haut (les vues) et vers le bas (le titre) : ils se lisent aussi sur une pochette claire.
            drawRect(Brush.verticalGradient(0f to Color(0xC4000000), .16f to Color(0x99000000), .42f to Color.Transparent))
            drawRect(Brush.verticalGradient(.38f to Color.Transparent, .8f to Color(0x99202020)))
            drawRect(Brush.verticalGradient(*(0..16).map { val t = it / 16f; val x = ((t - .42f) / .58f).coerceIn(0f, 1f); t to Color.Black.copy(alpha = 1f - x * x * (3 - 2 * x)) }.toTypedArray()), blendMode = BlendMode.DstIn)
        },
    )
}

private fun defile(l: LazyListState): Float = if (l.firstVisibleItemIndex > 0) 1e5f else l.firstVisibleItemScrollOffset.toFloat()

/** Le contenu s'efface tout entier au-dessus de ce qui flotte en bas : [pied], ce qu'il faut laisser libre. */
@Composable
private fun Modifier.sEffaceSur(pied: Dp): Modifier { val f = 60.c; return drawWithContent {
    drawContent()
    val y = size.height - pied.toPx(); val a = AIR_COTES.toPx()
    drawRect(Brush.verticalGradient((0..16).map { val x = it / 16f; Color.Black.copy(alpha = 1f - x * x * (3 - 2 * x)) }, startY = y - f.toPx(), endY = y), Offset(-a, y - f.toPx()), Size(size.width + 2 * a, size.height), blendMode = BlendMode.DstIn)
} }

/** La liste d'une vue : elle passe sous les vues d'en haut et sous ce qui flotte en bas, en s'effaçant. */
@Composable
private fun Liste(etat: LazyListState, pied: Dp?, haut: Dp, contenu: LazyListScope.() -> Unit) {
    val m = LocalMargesSocle.current
    LazyColumn(
        Modifier.fillMaxSize().effaceAuxBords(m.haut, if (pied == null) m.bas else 0.dp) { defile(etat) }.then(if (pied != null) Modifier.sEffaceSur(pied) else Modifier).then(if (LocalForme.current.deplie) Modifier else Modifier.auDessusDuClavier()),
        etat, PaddingValues(top = haut, bottom = (pied ?: m.bas) + 24.c), content = contenu,
    )
}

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
    val e = g.e; val l = e.lecture; val joue = l?.etat == EtatLecture.Lecture
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(l?.titre ?: if (l == null && e.panne == null) "" else "Aucune musique", style = lettres(taille, CLAIR, FontWeight.Light, 1.08f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            (e.panne ?: l?.artiste)?.let { Text(it, style = lettres(19f, if (e.panne != null) Tons.ambre else Color(0xFFBDB6AA)), maxLines = if (e.panne != null) 3 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.c)) }
        }
        if (coeur && l?.titre != null) Nu(Traits205.coeur, e.motCoeur, couleur = if (e.gardee) VIOLET else CLAIR) { g.fais { e.favori(it) } }
    }
    Avancee(g)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Nu(Traits205.aleatoire, "Lecture aléatoire", allume = l?.aleatoire == true) { g.commande(CommandeLecteur.Aleatoire) }
        Rond(Traits205.precedent, "Morceau précédent", 62 * 1.65f, picto = 28 * 1.65f) { g.commande(CommandeLecteur.Precedent) }
        Rond(if (joue) Traits205.pause else Traits205.lecture, if (joue) "Pause" else "Lecture", 86 * 1.65f, fort = true, picto = 38 * 1.65f) { g.commande(CommandeLecteur.Basculer) }
        Rond(Traits205.suivant, "Morceau suivant", 62 * 1.65f, picto = 28 * 1.65f) { g.commande(CommandeLecteur.Suivant) }
        val r = l?.repetition ?: Repetition.Non
        Nu(if (r == Repetition.Un) Traits205.repetitionUn else Traits205.repetition, when (r) { Repetition.Non -> "Répéter la file"; Repetition.Tout -> "Répéter ce titre"; Repetition.Un -> "Arrêter la répétition" }, allume = r != Repetition.Non) { g.commande(CommandeLecteur.Repetition) }
    }
    if (l != null) Row(Modifier.fillMaxWidth().height(62.c).verre(31.c).padding(end = 20.c), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.fillMaxHeight().semantics { contentDescription = "Enceintes" }.clickable(null, AppuiIgor, role = Role.Button, onClick = g.enceintes).padding(start = 20.c, end = 14.c), Arrangement.spacedBy(14.c), Alignment.CenterVertically) {
            Picto(Traits205.enceinte, CLAIR, 23.c)
            Text(ReglesEnceintes.nom(l), style = lettres(17f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(largeurDuNom(110.c, ReglesEnceintes.nom(l))))
        }
        Volume(l.volume, "Volume", Modifier.weight(1f)) { v -> g.fais { c -> g.m.volume(c, l.lecteur, v) } }
    }
}

/** La largeur du nom, au plus [max] : le curseur garde la place. */
@Composable
private fun largeurDuNom(max: Dp, texte: String): Dp {
    val mesure = androidx.compose.ui.text.rememberTextMeasurer(); val style = lettres(17f); val d = LocalDensity.current
    return minOf(max, with(d) { remember(texte, style) { mesure.measure(texte, style, maxLines = 1, softWrap = false).size.width + 1 }.toDp() })
}

@Composable
private fun Volume(volume: Int?, nom: String, modifier: Modifier, onPose: (Int) -> Unit) {
    var tenu by remember(volume) { mutableStateOf<Float?>(null) }
    val v = tenu ?: volume?.let { it / 100f }
    Row(modifier, Arrangement.spacedBy(14.c), Alignment.CenterVertically) {
        Curseur(v ?: 0f, VIOLET, nom, Modifier.weight(1f), hauteur = 7 * 1.65f, bouton = 20 * 1.65f, actif = volume != null, onChange = { tenu = it }) { tenu = it; onPose((it * 100).roundToInt()) }
        Text(v?.let { "${(it * 100).roundToInt()}" } ?: "–", style = nombres(16f), maxLines = 1)
    }
}

@Composable
private fun Avancee(g: Gestes) {
    val e = g.e; val l = e.lecture
    val duree = l?.dureeS?.takeIf { it > 0 }; val p = l?.let { ReglesMusique.position(it, e.recueA, g.maintenant) }
    var tenue by remember(l?.titre) { mutableStateOf<Float?>(null) }
    // La place choisie reste montrée jusqu'à ce qu'Igor redise où il en est.
    LaunchedEffect(tenue) { if (tenue != null) { delay(2_500); tenue = null } }
    Column {
        if (duree != null && p != null) Curseur(tenue ?: (p.toFloat() / duree), VIOLET, "Avancée du morceau", hauteur = 8 * 1.65f, bouton = 24 * 1.65f, onChange = { tenue = it }) { v -> tenue = v; g.fais { c -> e.va(c, (v * duree).toInt()) { System.currentTimeMillis() } } }
        else Box(Modifier.fillMaxWidth().height(8.c).creux(4.c))
        Row(Modifier.fillMaxWidth().padding(top = 8.c), Arrangement.SpaceBetween) {
            Text((if (duree != null) tenue?.let { (it * duree).toInt() } ?: p else p)?.let(ReglesMusique::duree) ?: "", style = nombres(14.5f))
            if (duree != null) Text(ReglesMusique.duree(duree), style = nombres(14.5f)) else if (l?.etat == EtatLecture.Lecture) Text("en direct", style = lettres(14.5f, Tons.pale))
        }
    }
}

/** Ce qui joue, posé au-dessus de la barre ; le toucher ramène à Lecture. */
@Composable
private fun LecteurDuBas(g: Gestes, modifier: Modifier) {
    val e = g.e; val l = e.lecture ?: return; val joue = l.etat == EtatLecture.Lecture
    val part = l.dureeS?.takeIf { it > 0 }?.let { d -> ReglesMusique.position(l, e.recueA, g.maintenant)?.let { it.toFloat() / d } }
    Row(
        modifier.padding(horizontal = 22.u).fillMaxWidth().height(70.c).flottant(35.c)
            .drawWithContent { drawContent(); if (part != null) drawRect(VIOLET, Offset(0f, size.height - 2.5.dp.toPx()), Size(size.width * part, 2.5.dp.toPx())) }
            .semantics { contentDescription = "Voir la lecture" }.clickable(role = Role.Button) { e.montre(VueMusique.Lecture) }.padding(horizontal = 10.c),
        Arrangement.spacedBy(14.c), Alignment.CenterVertically,
    ) {
        Pochette(e.pochette, Traits205.note, Modifier.size(50.c), 25.c, 24.c)
        Column(Modifier.weight(1f)) {
            Text(l.titre.orEmpty(), style = lettres(16.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            l.artiste?.let { Text(it, style = lettres(14f, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Nu(if (joue) Traits205.pause else Traits205.lecture, if (joue) "Pause" else "Lecture") { g.commande(CommandeLecteur.Basculer) }
        Nu(Traits205.suivant, "Morceau suivant") { g.commande(CommandeLecteur.Suivant) }
    }
}

// ── Bibliothèque ──

/** Ce qu'il faut laisser libre sous une liste ; null : la barre seule. */
@Composable
private fun pied(e: EtatMusique): Dp? = if (LocalForme.current.deplie || e.lecture?.titre == null) null else if (clavierLeve()) 0.dp else LocalMargesSocle.current.bas - 46.u + 84.c

@Composable
private fun Bibliotheque(g: Gestes, etat: LazyListState, suite: (@Composable () -> Unit)? = null) {
    val e = g.e; val m = LocalMargesSocle.current; val deplie = LocalForme.current.deplie; val bord = if (deplie) 0.c else 28.c
    Liste(etat, pied(e), if (deplie) 46.c else m.haut + 14.c) {
        item(key = "champ") {
            ChampCreux(e.texte, if (e.enRadio) "Station de radio" else "Titre, artiste, album, podcast", Modifier.padding(horizontal = if (deplie) 0.dp else 24.c), hauteur = 54 * 1.65f, droite = {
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
        if (e.recents.isNotEmpty()) {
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

/** Un mot parmi quelques-uns, en ligne ; celui choisi est en creux. */
@Composable
private fun <T> Choix(mots: List<T>, choisi: T, nom: (T) -> String, bord: Dp, haut: Dp = 30.c, onChoisit: (T) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = haut, bottom = 22.c).defileEnLigne(rememberScrollState(), fondu = 56.dp).padding(horizontal = (bord - 4.c).coerceAtLeast(0.dp)), Arrangement.spacedBy(10.c)) {
        mots.forEach { x ->
            val ici = x == choisi
            Box(Modifier.height(48.c).then(if (ici) Modifier.creux(24.c) else Modifier).semantics { selected = ici }.clickable(null, AppuiIgor, role = Role.Tab) { onChoisit(x) }.padding(horizontal = 19.c), contentAlignment = Alignment.Center) {
                Text(nom(x), style = lettres(16.5f, if (ici) CLAIR else Tons.pale), maxLines = 1)
            }
        }
    }

/** Mes stations, ou une source où en trouver d'autres. */
@Composable
private fun Sources(e: EtatMusique, bord: Dp, haut: Dp = 30.c) = Choix(SourceRadio.entries, e.source, { it.nom }, bord, haut) { s -> if (s == SourceRadio.Mes) e.ecrit(""); e.source = s }

private fun mot(l: ListeMusique, vide: String) = when (l) { is ListeMusique.Refus -> l.phrase; ListeMusique.EnCours -> "Chargement"; else -> vide }

@Composable private fun Dit(t: String) = Text(t, style = lettres(17f, Tons.pale), modifier = Modifier.padding(horizontal = 28.c, vertical = 24.c))
@Composable private fun Intitule(t: String, bord: Dp = 28.c) = Text(t, style = lettres(18f, CLAIR, FontWeight.Medium), modifier = Modifier.padding(start = bord, end = bord, top = 28.c, bottom = 16.c))

/** Une pochette et son nom : le toucher l'ouvre ou le joue. */
@Composable
private fun CarteElement(g: Gestes, x: ElementMusique, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) { contentDescription = nomDe(x) }.clickable(null, AppuiIgor, role = Role.Button) { g.touche(x) }) {
    Pochette(imageDe(g, x), traitDe(x.type), Modifier.fillMaxWidth().aspectRatio(1f), 18.c, 40.c)
    Text(x.nom, style = lettres(17f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.c))
    x.artiste?.let { Text(it, style = lettres(14.5f, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.c)) }
}

private fun nomDe(x: ElementMusique) = (if (ReglesMusique.sOuvre(x)) "Ouvrir : " else "Écouter : ") + x.nom
private fun traitDe(t: TypeMusique) = if (t == TypeMusique.Radio || t == TypeMusique.Podcast) Traits205.son else Traits205.note

@Composable
private fun imageDe(g: Gestes, x: ElementMusique): ImageBitmap? {
    val id = x.image ?: return null; val c = g.m.client
    if (c != null) LaunchedEffect(id) { g.e.litImage(c, id) }
    return g.e.images[id]
}

/** Une ligne ; celle qui joue est en creux, son nom en violet. [genre] : « Album », dans une recherche ; [station] : une radio y porte son cœur. */
@Composable
private fun LigneTitre(g: Gestes, x: ElementMusique, joue: Boolean, numero: Int?, genre: String?, station: Boolean = false) {
    val touchable = x.uri.isNotEmpty()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (LocalForme.current.deplie) 0.dp else 12.c).height(68.c).then(if (joue) Modifier.creux(20.c) else Modifier)
            .then(if (touchable) Modifier.semantics { contentDescription = nomDe(x) }.clickable(null, AppuiIgor, role = Role.Button) { g.touche(x) } else Modifier).padding(start = 12.c, end = 4.c),
        Arrangement.spacedBy(15.c), Alignment.CenterVertically,
    ) {
        if (numero != null && x.image == null) Box(Modifier.width(30.c), contentAlignment = Alignment.Center) { Text("$numero", style = nombres(15f), maxLines = 1) }
        else Pochette(imageDe(g, x), traitDe(x.type), Modifier.size(50.c), 12.c, 22.c)
        Column(Modifier.weight(1f)) {
            Text(x.nom, style = lettres(18f, if (joue) VIOLET else CLAIR), maxLines = 1, overflow = TextOverflow.Ellipsis)
            listOfNotNull(genre, x.artiste).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), style = lettres(14.5f, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        x.dureeS?.takeIf { it > 0 }?.let { Text(ReglesMusique.duree(it), style = nombres(15f), maxLines = 1) }
        if (touchable && x.type == TypeMusique.Titre) Nu(Traits205.ensuite, "Écouter ensuite : ${x.nom}", couleur = Tons.pale) { g.ensuite(x) }
        else if (station && x.type == TypeMusique.Radio) { val gardee = g.e.estFavorite(x); Nu(Traits205.coeur, (if (gardee) "Retirer de mes stations : " else "Ajouter à mes stations : ") + x.nom, allume = gardee) { g.fais { g.e.station(it, x) } } }
        else Spacer(Modifier.width(8.c))
    }
}

/** Une playlist, un album ou un artiste ouvert. */
@Composable
private fun Contenu(g: Gestes, x: ElementMusique) {
    val e = g.e; val m = LocalMargesSocle.current; val deplie = LocalForme.current.deplie; val etat = rememberLazyListState(); val image = imageDe(g, x)
    val liste = e.ouvert?.takeIf { it.element == x }?.liste ?: ListeMusique.EnCours
    val l = (liste as? ListeMusique.Elements)?.elements
    Box(Modifier.fillMaxSize()) {
        if (!deplie) PochetteFondue(image, 400.c, etat)
        Liste(etat, pied(e), if (deplie) 46.c else m.haut) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = if (deplie) 0.dp else 28.c)) {
                    if (deplie) Row(Modifier.padding(bottom = 18.c), Arrangement.spacedBy(12.c), Alignment.CenterVertically) { Nu(Traits205.chevronGauche, "Retour") { e.ouvert = null }; Pochette(image, traitDe(x.type), Modifier.size(110.c), 18.c, 40.c) }
                    else Spacer(Modifier.height(170.c))
                    Text(x.nom, style = lettres(39f, CLAIR, FontWeight.Light, 1.08f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val n = l?.size ?: 0
                    Text(listOfNotNull(x.artiste, if (n == 0) null else if (l!!.all(ReglesMusique::sOuvre)) (if (n > 1) "$n albums" else "1 album") else if (n > 1) "$n titres" else "1 titre").joinToString(" · "), style = lettres(18f, Color(0xFFBDB6AA)), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.c))
                    Row(Modifier.padding(top = 18.c, bottom = 20.c), Arrangement.spacedBy(12.c)) {
                        Gros("Écouter", Traits205.lecture, true) { g.fais { e.ecoute(it, x, false) } }
                        Gros("Aléatoire", Traits205.aleatoire, false) { g.fais { e.ecoute(it, x, true) } }
                    }
                }
            }
            if (l.isNullOrEmpty()) item { Dit(mot(liste, "Aucun titre")) }
            else itemsIndexed(l) { i, t -> LigneTitre(g, t, ReglesMusique.joue(t, e.lecture), i + 1, null) }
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

// ── Pièces ──

/** Un dessin à toucher, sans pièce derrière ; la cible fait 48 points. */
@Composable
private fun Nu(t: Trait205, nom: String, modifier: Modifier = Modifier, allume: Boolean? = null, couleur: Color = CLAIR, onClick: () -> Unit) =
    Box(modifier.size(48.c).clip(RoundedCornerShape(24.c)).semantics { contentDescription = nom; if (allume != null) stateDescription = if (allume) "activé" else "désactivé" }.clickable(null, AppuiIgor, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Picto(t, if (allume == true) VIOLET else if (allume == false) Tons.pale else couleur, 25.c)
    }

@Composable
private fun Gros(mot: String, t: Trait205, fort: Boolean, onClick: () -> Unit) {
    val encre = if (fort) Color(0xFF1C1230) else CLAIR
    Row(
        Modifier.height(54.c).then(if (fort) Modifier.plein(27.c, degradeEnBiais(145f, Color(0xFFD3BFF5), Color(0xFF9F7FE0)), Color(0x73B79CF0)) else Modifier.verre(27.c)).semantics { contentDescription = mot }.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 26.c),
        Arrangement.spacedBy(12.c), Alignment.CenterVertically,
    ) { Picto(t, encre, 22.c); Text(mot, style = lettres(18f, encre, FontWeight.Medium), maxLines = 1) }
}

/** Une pochette et son ombre ; sans image : le creux et le pictogramme de son genre. */
@Composable
private fun Pochette(image: ImageBitmap?, sinon: Trait205, modifier: Modifier, rayon: Dp, picto: Dp) =
    Box(if (image == null) modifier.creux(rayon) else modifier.ombre(Color(0x99000000), 8.dp, 16.dp, (-3).dp, rayon).clip(RoundedCornerShape(rayon)), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Picto(sinon, Tons.eteint, picto)
    }
