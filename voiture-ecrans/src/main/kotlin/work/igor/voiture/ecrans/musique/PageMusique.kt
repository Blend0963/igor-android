package work.igor.voiture.ecrans.musique

import work.igor.theme.couleurVivante
import work.igor.theme.placeDeChoix
import work.igor.theme.PlacesChoix
import work.igor.theme.MatiereGlissante
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.theme.CourbeIgor
import work.igor.theme.ListeSansCouper
import work.igor.theme.animationsReduites
import work.igor.theme.clavier.ClavierIgor
import work.igor.theme.creux
import work.igor.theme.RangeeSansCouper
import work.igor.theme.fonduBas
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.CotesAnciennes
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Chiffre
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.route.ReglesChercher
import work.igor.voiture.ecrans.touche
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ClientPartout
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.ModeJouer
import work.igor.voiture.musique.Repetition
import work.igor.voiture.musique.TypeMusique

private const val RELECTURE_MS = 3_000L
private const val AVIS_MS = 4_000L

/** Ce que les vues font faire à Igor. */
internal class GestesMusique(val commande: (CommandeLecteur) -> Unit, val va: (Int) -> Unit, val favori: () -> Unit, val son: () -> Unit, val station: (ElementMusique) -> Unit, val joue: (ElementMusique) -> Unit, val lit: (ElementMusique) -> Unit, val ensuite: (ElementMusique) -> Unit, val menu: (ElementMusique) -> Unit, val suit: (ElementMusique) -> Unit, val ecoute: (ElementMusique, Boolean) -> Unit, val suite: () -> Unit)

/**
 * La page Musique de l'autoradio (croquis 238) : la musique de la maison, jouée ici même. Quatre vues, une chose à la fois : ce
 * qui joue, la bibliothèque, les radios, la suite ; la recherche prend tout l'écran. [client] null dans les captures : rien n'est demandé.
 */
@Composable
fun PageMusique(e: EtatMusique, client: ClientMusique?, horsLigne: Boolean, onFerme: () -> Unit, horloge: () -> Long = System::currentTimeMillis, partout: ClientPartout? = null) {
    val portee = rememberCoroutineScope()
    fun fais(f: suspend (ClientMusique) -> Unit) { if (client != null) portee.launch { f(client); delay(500); e.litLecture(client, horloge) } }
    var maintenant by remember { mutableLongStateOf(horloge()) }
    if (client != null && !horsLigne) {
        LaunchedEffect(client) { while (true) { e.litLecture(client, horloge); delay(RELECTURE_MS) } }
        LaunchedEffect(client) { while (true) { delay(1_000); maintenant = horloge() } }
        LaunchedEffect(client) { e.litStations(client) }
        LaunchedEffect(client, e.rayon, e.relance, e.vue) { if (e.vue == VueMusique.Bibliotheque || e.vue == VueMusique.Radios) e.litRayon(client) }
        LaunchedEffect(client, e.texte, e.relance, e.source, e.recherche) { if (e.recherche) { if (e.clavierOuvert) delay(ReglesChercher.PAUSE_MS); e.litRecherche(client) } }
        LaunchedEffect(client, e.ouvert?.element) { e.litContenu(client) }
        LaunchedEffect(client, e.artiste) { e.artiste?.lit(client) }
    }
    if (partout != null && !horsLigne && e.enceintes) LaunchedEffect(partout) { while (true) { e.partout.lit(partout); delay(RELECTURE_MS) } }
    LaunchedEffect(e.avis) { if (e.avis != null) { delay(AVIS_MS); e.avis = null } }
    val g = GestesMusique(
        { k -> fais { e.commande(it, k) } }, { s -> fais { e.va(it, s, horloge) } }, { fais { e.favori(it) } }, { fais { e.retablitSon(it) } }, { x -> fais { e.station(it, x) } },
        { x -> if (ReglesMusique.sOuvre(x)) e.ouvre(x) else fais { e.joue(it, x) } }, { x -> fais { e.joue(it, x) } }, { x -> fais { e.joue(it, x, ModeJouer.Ensuite) } }, { x -> e.menu.ouvre(x) }, { x -> fais { e.suis(it, x) } }, { x, h -> fais { e.ecoute(it, x, h) } }, { fais { e.litSuite(it) } },
    )
    val reduites = animationsReduites()
    val teinte by animateColorAsState(e.teinte ?: Color.Transparent, tween(if (reduites) 0 else 800), label = "lueur")
    val lecture = e.vue == VueMusique.Lecture && e.dessus == null && !e.recherche; val cote = e.recherche || e.artiste != null
    val enceintes = e.enceintes && e.dessus == null && !e.recherche
    Box(Modifier.fillMaxSize().lueurPochette({ teinte }, if (lecture) .2f else if (cote) .14f else .08f, if (lecture) .45f else if (cote) .5f else .8f)) {
        if (horsLigne) Mot("Igor est hors ligne", 30f, Tons.or, FontWeight.Light, Modifier.align(Alignment.Center))
        else {
            val ou: Any = if (e.recherche && e.dessus == null) "recherche" else e.dessusDe ?: if (enceintes) "enceintes" else e.vue
            AnimatedContent(
                ou, Modifier.fillMaxSize(), label = "musique", transitionSpec = {
                    if (reduites) (fadeIn(tween(0)) togetherWith fadeOut(tween(0))).using(SizeTransform(clip = false))
                    else {
                        val sens = if (rang(targetState) >= rang(initialState)) 1 else -1
                        (fadeIn(tween(280)) + slideInHorizontally(tween(380, easing = CourbeIgor)) { sens * it / 16 } togetherWith fadeOut(tween(160))).using(SizeTransform(clip = false))
                    }
                },
            ) { v ->
                Box(Modifier.fillMaxSize()) {
                    when (v) {
                        is ElementMusique -> Contenu(e, client, v, g)
                        is EtatArtiste -> PageArtiste(e, client, v, g)
                        VueMusique.Lecture -> Lecture(e, maintenant, g)
                        VueMusique.Bibliotheque -> Bibliotheque(e, client, g)
                        VueMusique.Radios -> Radios(e, client, g)
                        VueMusique.Suite -> Suite(e, client)
                        "enceintes" -> Enceintes(e.partout, { e.enceintes = false }) { x -> if (partout != null) portee.launch { e.partout.deplace(partout, x) } }
                        else -> Recherche(e, client, g)
                    }
                }
            }
            val mini = !lecture && !enceintes && !e.clavierOuvert && (e.recherche || e.vue != VueMusique.Suite) || e.dessus != null
            if (mini && e.lecture?.titre != null) LecteurDuBas(e, maintenant, g, Modifier.align(Alignment.BottomCenter))
        }
        Haut(e, horsLigne, onFerme)
        MenuVoiture(e, client, { a -> fais { e.agit(it, a) } }) { p -> fais { e.ajoute(it, p) } }
        e.avis?.let { a ->
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = if (e.clavierOuvert) 290.dp else if (lecture || e.vue == VueMusique.Suite && e.dessus == null) 10.dp else 126.dp).relief(23.dp).padding(horizontal = 24.dp, vertical = 10.dp)) { Mot(a, 20f, Tons.texte, lignes = 2, centre = true) }
        }
    }
}

private fun rang(v: Any): Int = when (v) { "enceintes" -> 5; is VueMusique -> v.ordinal; is ElementMusique, is EtatArtiste -> 5; else -> 4 }

/** En haut : le retour, les vues, la loupe ; pendant une recherche, le champ. */
@Composable
private fun BoxScope.Haut(e: EtatMusique, horsLigne: Boolean, onFerme: () -> Unit) {
    val seule = e.dessus == null && !e.recherche && !e.enceintes
    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 24.dp).height(66.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Rond(if (seule) "Fermer la musique" else "Retour", Trait.Retour, 66.dp, 30.dp) { if (seule) onFerme() else { if (e.dessus != null) e.fermeDessus() else if (e.recherche) e.fermeRecherche() else e.enceintes = false } }
        if (horsLigne) return@Row
        if (e.artiste != null) { Mot("Artiste", 26f, poids = FontWeight.Light); Rond("Rechercher", Trait.Loupe, 66.dp, 30.dp) { e.ouvreRecherche() }; return@Row }
        if (e.recherche && e.dessus == null) {
            Row(Modifier.padding(start = 20.dp).weight(1f).height(66.dp).creux(33.dp).touche("Rechercher une musique") { e.clavierOuvert = true }.padding(start = 26.dp, end = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                AuTrait(Trait.Loupe, Tons.gris, 26.dp)
                if (e.texte.isEmpty()) Mot(if (e.enRadio) "Station de radio" else "Titre, artiste, album, podcast", 26f, Color(0xFF8F897F))
                else {
                    Mot(e.texte, 26f, modifier = Modifier.widthIn(max = 880.dp))
                    if (e.clavierOuvert) Box(Modifier.offset(x = (-12).dp).width(2.dp).height(30.dp).drawBehind { drawRect(VIOLET_CLAIR) })
                    Box(Modifier.weight(1f)); Rond("Effacer", Trait.Croix, 60.dp, 26.dp, nu = true) { e.ecrit(""); e.clavierOuvert = true }
                }
            }
            return@Row
        }
        val places = remember { PlacesChoix() }
        Box {
            // Le trait violet glisse d'un mot à l'autre.
            MatiereGlissante(places, if (e.enceintes) -1 else VueMusique.entries.indexOf(e.vue), VueMusique.entries.size, Modifier.drawBehind {
                val l = 26.dp.toPx(); val h = 4.dp.toPx(); drawRoundRect(VIOLET_CLAIR, Offset((size.width - l) / 2, size.height - 12.dp.toPx()), Size(l, h), CornerRadius(h / 2))
            })
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { for (v in VueMusique.entries) {
                val ici = v == e.vue && !e.enceintes
                Box(
                    Modifier.placeDeChoix(places, v.ordinal).height(66.dp).semantics { selected = ici }.touche(v.nom) { e.montre(v) }.padding(horizontal = 12.dp), Alignment.Center,
                ) { Mot(v.nom, 25f, couleurVivante(if (ici) Color(0xFFF4EFE6) else Color(0xFF8F897F))) }
            } }
        }
        Rond("Rechercher", Trait.Loupe, 66.dp, 30.dp) { e.ouvreRecherche() }
    }
}

// ── Lecture ──

@Composable
private fun Lecture(e: EtatMusique, maintenant: Long, g: GestesMusique) {
    val l = e.lecture
    val joue = l?.etat == EtatLecture.Lecture
    Row(Modifier.fillMaxSize().padding(start = 86.dp, end = 86.dp, top = 122.dp, bottom = 58.dp), Arrangement.spacedBy(78.dp), Alignment.CenterVertically) {
        Pochette(e.pochette, Trait.Note, Modifier.fillMaxHeight().padding(vertical = 10.dp).aspectRatio(1f, matchHeightConstraintsFirst = true), 30.dp, grande = true)
        Column(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp), Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
              Column(Modifier.weight(1f)) {
                Mot(l?.titre ?: if (l == null && e.panne == null) "" else "Aucune musique", 54f, Color(0xFFF4EFE6), FontWeight.Light, lignes = 2, interligne = 1.1f)
                Mot(e.panne ?: l?.artiste ?: "", if (e.panne != null) 22f else 27f, if (e.panne != null) Tons.or else Tons.gris, modifier = Modifier.padding(top = 10.dp), lignes = if (e.panne != null) 2 else 1)
                if (l != null && (l.muet || l.volume == 0)) Box(Modifier.padding(top = 14.dp).height(66.dp).relief(33.dp).touche("Rétablir le son", onClick = g.son).padding(horizontal = 30.dp), contentAlignment = Alignment.Center) { Mot("Rétablir le son", 22f) }
              }
              if (l?.titre != null) Rond(e.motCoeur, if (e.gardee) Trait.CoeurPlein else Trait.Coeur, 66.dp, 31.dp, nu = true, allume = e.gardee, onClick = g.favori)
            }
            Avancee(e, maintenant, g.va)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Rond("Lecture aléatoire", Trait.Aleatoire, 66.dp, 31.dp, nu = true, allume = l?.aleatoire == true) { g.commande(CommandeLecteur.Aleatoire) }
                Rond("Morceau précédent", Trait.Prec, 88.dp, 38.dp) { g.commande(CommandeLecteur.Precedent) }
                Rond(if (joue) "Pause" else "Lecture", if (joue) Trait.Pause else Trait.Lecture, 124.dp, 54.dp, fort = true) { g.commande(CommandeLecteur.Basculer) }
                Rond("Morceau suivant", Trait.Suiv, 88.dp, 38.dp) { g.commande(CommandeLecteur.Suivant) }
                val rep = l?.repetition ?: Repetition.Non
                Rond(when (rep) { Repetition.Non -> "Répéter la file"; Repetition.Tout -> "Répéter ce titre"; Repetition.Un -> "Arrêter la répétition" }, if (rep == Repetition.Un) Trait.RepeteUn else Trait.Repete, 66.dp, 31.dp, nu = true, allume = rep != Repetition.Non) { g.commande(CommandeLecteur.Repetition) }
            }
            // Où joue la musique (croquis 239) : ici, sur l'autoradio ; le toucher montre les autres enceintes.
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Pilule("Autoradio", Trait.Voiture, "Enceintes") { e.enceintes = true }
                l?.courant?.takeIf(e::aUnMenu)?.let { x -> Rond("Autres actions : ${x.nom}", Trait.Points, 66.dp, 30.dp) { g.menu(x) } }
            }
        }
    }
}

@Composable
private fun Pilule(mot: String, t: Trait, nom: String, onClick: () -> Unit) =
    Row(Modifier.height(66.dp).relief(33.dp).touche(nom, onClick = onClick).padding(horizontal = 28.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { AuTrait(t, Tons.texte, 27.dp); Mot(mot, 22f) }

/** Où en est le morceau. Une radio n'a pas de durée : « en direct ». */
@Composable
private fun Avancee(e: EtatMusique, maintenant: Long, onVa: (Int) -> Unit) {
    val l = e.lecture
    val duree = l?.dureeS?.takeIf { it > 0 }
    var tient by remember { mutableStateOf<Float?>(null) }
    val p = l?.let { ReglesMusique.position(it, e.recueA, maintenant) }
    Column(Modifier.fillMaxWidth()) {
        Curseur(if (duree != null && p != null) p.toFloat() / duree else null, "Avancée du morceau", Modifier.fillMaxWidth(), { tient = it }) { if (duree != null) onVa((it * duree).toInt()) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            val vue = if (duree != null) tient?.let { (it * duree).toInt() } ?: p else p
            Chiffre(vue?.let(ReglesMusique::duree) ?: "", 19, Tons.gris)
            if (duree != null) Chiffre(ReglesMusique.duree(duree), 19, Tons.gris) else Mot(if (l?.etat == EtatLecture.Lecture) "en direct" else "", 19f, Tons.gris)
        }
    }
}

/** Ce qui joue, posé en bas des autres vues ; le toucher ramène à Lecture. */
@Composable
private fun LecteurDuBas(e: EtatMusique, maintenant: Long, g: GestesMusique, modifier: Modifier) {
    val l = e.lecture ?: return
    val joue = l.etat == EtatLecture.Lecture
    val part = l.dureeS?.takeIf { it > 0 }?.let { d -> ReglesMusique.position(l, e.recueA, maintenant)?.let { it.toFloat() / d } }
    Row(
        modifier.padding(start = 32.dp, end = 32.dp, bottom = 22.dp).fillMaxWidth().height(92.dp).relief(46.dp)
            .drawWithContent { drawContent(); if (part != null) drawRect(VIOLET_CLAIR, Offset(0f, size.height - 3.dp.toPx()), Size(size.width * part, 3.dp.toPx())) }
            .touche("Voir la lecture") { e.montre(VueMusique.Lecture) }.padding(start = 14.dp, end = 16.dp),
        Arrangement.spacedBy(20.dp), Alignment.CenterVertically,
    ) {
        Pochette(e.pochette, Trait.Note, Modifier.size(66.dp), 33.dp)
        Column(Modifier.weight(1f)) { Mot(l.titre.orEmpty(), 23f); l.artiste?.let { Mot(it, 18f, Tons.gris) } }
        Rond(if (joue) "Pause" else "Lecture", if (joue) Trait.Pause else Trait.Lecture, 66.dp, 30.dp, nu = true) { g.commande(CommandeLecteur.Basculer) }
        Rond("Morceau suivant", Trait.Suiv, 66.dp, 30.dp, nu = true) { g.commande(CommandeLecteur.Suivant) }
    }
}

// ── Bibliothèque ──

@Composable
private fun BoxScope.Bibliotheque(e: EtatMusique, client: ClientMusique?, g: GestesMusique) {
    // Les radios ont leur vue à elles.
    Choix(Rayon.entries.filter { it != Rayon.Radios }, e.rayon, { it.nom }, Modifier.padding(start = 64.dp, top = 124.dp)) { e.choisit(it) }
    key(e.rayon) { Rangee(e, client, e.liste, 244, genre = false, Modifier.padding(top = 214.dp), "Aucun élément dans ce rayon", g) }
}

/** Un mot parmi quelques-uns ; celui choisi est en creux. */
@Composable
private fun <T> Choix(mots: List<T>, choisi: T, nom: (T) -> String, modifier: Modifier, onChoisit: (T) -> Unit) = Box(modifier) {
    val places = remember { PlacesChoix() }
    MatiereGlissante(places, mots.indexOf(choisi), mots.size, Modifier.creux(30.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { for ((i, x) in mots.withIndex()) {
        val ici = x == choisi
        Box(Modifier.placeDeChoix(places, i).height(60.dp).semantics { selected = ici }.touche(nom(x)) { onChoisit(x) }.padding(horizontal = 26.dp), Alignment.Center) { Mot(nom(x), 22f, couleurVivante(if (ici) Color(0xFFF4EFE6) else Tons.gris)) }
    } }
}

// ── Radios ──

/** Mes stations, ou une source où en trouver d'autres : la choisir ouvre la recherche. */
@Composable
private fun Sources(e: EtatMusique, modifier: Modifier) = Choix(SourceRadio.entries, e.source, { it.nom }, modifier) { e.choisitSource(it) }

@Composable
private fun BoxScope.Radios(e: EtatMusique, client: ClientMusique?, g: GestesMusique) {
    Sources(e, Modifier.padding(start = 64.dp, top = 124.dp))
    Rangee(e, client, e.mesStations, 244, genre = false, Modifier.padding(top = 214.dp), "Aucune station : Radio Browser et Deezer pour en ajouter", g)
}

/** Une rangée de pochettes qui défile de côté et s'efface aux bords. */
@Composable
private fun Rangee(e: EtatMusique, client: ClientMusique?, liste: ListeMusique, cote: Int, genre: Boolean, modifier: Modifier, vide: String, g: GestesMusique) {
    val l = (liste as? ListeMusique.Elements)?.elements
    if (l.isNullOrEmpty()) { Mot(when (liste) { is ListeMusique.Refus -> liste.phrase; ListeMusique.EnCours -> "Chargement"; else -> vide }, 24f, if (liste is ListeMusique.Refus) Tons.or else Tons.gris, modifier = modifier.padding(start = 90.dp, top = 40.dp)); return }
    RangeeSansCouper(modifier.fillMaxWidth(), bord = PaddingValues(horizontal = 64.dp), espace = if (genre) 30.dp else 34.dp, fondu = 110.dp) {
        items(l) { x -> CarteMusique(e, client, x, cote.dp, genre, { g.joue(x) }, { g.ensuite(x) }, if (x.type == TypeMusique.Radio && (e.recherche || e.estFavorite(x))) ({ g.station(x) }) else null) }
    }
}

/** Une playlist, un album, un artiste ou un podcast ouvert : sa pochette à gauche, ses titres ou ses épisodes à droite. */
@Composable
private fun Contenu(e: EtatMusique, client: ClientMusique?, x: ElementMusique, g: GestesMusique) {
    val o = e.ouvert?.takeIf { it.element == x }; val liste = o?.liste ?: ListeMusique.EnCours; val podcast = x.type == TypeMusique.Podcast
    val l = (liste as? ListeMusique.Elements)?.elements
    val bas = if (e.lecture?.titre != null) 128.dp else 24.dp
    Row(Modifier.fillMaxSize().padding(start = 76.dp, end = 60.dp, top = 126.dp), Arrangement.spacedBy(56.dp)) {
        Column(Modifier.width(330.dp)) {
            Pochette(imageDe(e, client, x), traitDe(x.type), Modifier.size(330.dp), 26.dp, grande = true)
            Mot(x.nom, 34f, poids = FontWeight.Light, modifier = Modifier.padding(top = 22.dp))
            Mot(listOfNotNull(x.artiste, ReglesMusique.combien(o)).joinToString(" · "), 21f, Tons.gris, modifier = Modifier.padding(top = 4.dp))
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(bottom = bas)) {
            Row(Modifier.padding(bottom = 18.dp), Arrangement.spacedBy(16.dp)) {
                GrosBouton(if (podcast) "Lire" else "Écouter", Trait.Lecture, fort = true) { if (podcast) g.lit(x) else g.ecoute(x, false) }
                if (podcast) { val s = e.suivi(x); GrosBouton(if (s) "Suivi" else "Suivre", if (s) Trait.CoeurPlein else Trait.Coeur, fort = false) { g.suit(x) } } else GrosBouton("Aléatoire", Trait.Aleatoire, fort = false) { g.ecoute(x, true) }
                if (e.aUnMenu(x)) Rond("Autres actions : ${x.nom}", Trait.Points, 64.dp, 28.dp) { g.menu(x) }
            }
            if (l.isNullOrEmpty()) Mot(when (liste) { is ListeMusique.Refus -> liste.phrase; ListeMusique.EnCours -> "Chargement"; else -> if (podcast) "Aucun épisode" else "Aucun titre" }, 22f, if (liste is ListeMusique.Refus) Tons.or else Tons.gris, modifier = Modifier.padding(20.dp))
            else {
                val etat = rememberLazyListState()
                ListeSansCouper(Modifier.fillMaxWidth().weight(1f).fonduBas(64.dp) { etat.canScrollForward }, etat) {
                    items(l.size) { i -> val t = l[i]; val episode = t.type == TypeMusique.Episode; LigneMusique(t, ReglesMusique.joue(t, e.lecture), if (episode) null else i + 1, if (episode) imageDe(e, client, t) else null, { g.joue(t) }, g) }
                    if (o?.suite == true) item(key = "suite") { Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), Alignment.Center) { if (o.suiteEnCours) Box(Modifier.height(64.dp), Alignment.Center) { Mot("Chargement", 22f, Tons.gris) } else GrosBouton("Afficher la suite", null, fort = false, onClick = g.suite) } }
                }
            }
        }
    }
}

// ── À suivre ──

@Composable
private fun BoxScope.Suite(e: EtatMusique, client: ClientMusique?) {
    val l = e.lecture
    if (l?.titre == null) { Mot(e.panne ?: "Aucune musique", 26f, if (e.panne != null) Tons.or else Tons.gris, modifier = Modifier.align(Alignment.Center)); return }
    val etat = rememberLazyListState()
    Column(Modifier.fillMaxSize().padding(start = 150.dp, end = 150.dp, top = 122.dp)) {
        ListeSansCouper(Modifier.fillMaxWidth().weight(1f).fonduBas(90.dp) { etat.canScrollForward }, etat) {
            item { LigneMusique(ElementMusique("", TypeMusique.Titre, l.titre!!, l.artiste, dureeS = l.dureeS), true, null, e.pochette, null, null) }
            items(l.suivants.size) { i -> val x = l.suivants[i]; LigneMusique(x, false, null, imageDe(e, client, x), null, null) }
            if (l.suivants.isEmpty()) item { Mot("Aucun titre à suivre", 22f, Tons.gris, modifier = Modifier.padding(20.dp)) }
            item { Box(Modifier.height(24.dp)) }
        }
    }
}

// ── Recherche ──

@Composable
private fun BoxScope.Recherche(e: EtatMusique, client: ClientMusique?, g: GestesMusique) {
    val rien = ReglesChercher.aChercher(e.texte) == null; val r = e.groupes
    // Le clavier ouvert : une seule rangée au-dessus de lui ; replié : tout, groupé.
    if (!rien && (e.enRadio || e.clavierOuvert)) key(e.source) { Rangee(e, client, if (e.enRadio) e.trouves else if (r != null) ListeMusique.Elements(ReglesRecherche.apercu(r)) else e.resultats, if (e.clavierOuvert) 178 else 244, genre = true, Modifier.padding(top = if (e.clavierOuvert) 122.dp else 204.dp), "Aucun résultat", g) }
    else if (!rien) Trouve(e, client, g)
    if (!e.clavierOuvert && e.enRadio) Sources(e, Modifier.padding(start = 64.dp, top = 114.dp))
    if (e.clavierOuvert) CotesAnciennes {
        Box(Modifier.align(Alignment.BottomCenter).padding(start = 26.dp, end = 26.dp, bottom = 18.dp)) { ClavierIgor(e.clavier, "Rechercher", teinte = listOf(Color(0xFFCDB4F3), Color(0xFF9775D0))) { e.touche(it) } }
    }
}
