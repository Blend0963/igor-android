package work.igor.voiture.ecrans.musique

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import work.igor.theme.ListeSansCouper
import work.igor.theme.creux
import work.igor.theme.RangeeSansCouper
import work.igor.theme.fonduBas
import work.igor.voiture.ecrans.Chiffre
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.lettres
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.touche
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.TypeMusique

/* La recherche groupée et la page d'artiste de l'autoradio (croquis 240, planche 3) : le principal à gauche, le reste défile à droite. */

/** Ce qu'une recherche a trouvé, clavier replié. */
@Composable
internal fun BoxScope.Trouve(e: EtatMusique, client: ClientMusique?, g: GestesMusique) {
    val r = e.groupes; val groupes = r?.let(ReglesRecherche::groupes).orEmpty(); val x = r?.premier
    if (x == null && groupes.isEmpty()) { Etat(e.resultats, "Aucun résultat", Modifier.padding(start = 90.dp, top = 154.dp)); return }
    if (x != null) CarteCote(x.nom, ReglesMusique.genre(x.type), imageDe(e, client, x), x.type, { g.joue(x) }, { Suite(x, g) }) { if (x.type == TypeMusique.Artiste) g.ecoute(x, false) else g.lit(x) }
    Droite(e.defileGroupes, if (x != null) 446 else 64) {
        groupes.forEachIndexed { i, (genre, l) ->
            item(key = genre) { Titre(r!!.nom(genre), i == 0) }
            when (genre) {
                GroupeMusique.Titres -> items(l.size) { n -> LigneTrouvee(e, client, l[n], r!!.chezLui, g) }
                GroupeMusique.Artistes -> item { Artistes(e, client, l, g) }
                else -> item { Pochettes(e, client, l, g) }
            }
        }
    }
}

/** Un artiste : ses titres, ses albums, ses apparitions, sa présentation, les artistes proches. */
@Composable
internal fun BoxScope.PageArtiste(e: EtatMusique, client: ClientMusique?, a: EtatArtiste, g: GestesMusique) {
    val x = a.element; val v = a.vue
    CarteCote(x.nom, a.sous, imageDe(e, client, x.copy(image = a.image)), TypeMusique.Artiste, null, {}) { g.ecoute(x, false) }
    if (v == null || v.vide) { Etat(a.refus?.let { ListeMusique.Refus(it) } ?: if (v == null || a.prepare) ListeMusique.EnCours else ListeMusique.Elements(emptyList()), "Aucune musique de cet artiste", Modifier.padding(start = 466.dp, top = 154.dp)); return }
    Droite(a.defile, 446) {
        var premiere = true
        fun partie(nom: String, l: List<*>, contenu: LazyListScope.() -> Unit) { if (l.isEmpty()) return; val p = premiere; premiere = false; item(key = nom) { Titre(nom, p) }; contenu() }
        partie("Meilleurs titres", v.meilleurs) { v.meilleurs.take(ReglesRecherche.TITRES).let { l -> items(l.size) { n -> LigneTrouvee(e, client, l[n], true, g) } } }
        partie("Albums", v.albums) { item { Pochettes(e, client, v.albums, g) } }
        partie("Singles et EP", v.singles) { item { Pochettes(e, client, v.singles, g) } }
        partie("Apparitions", v.apparitions) { item { Pochettes(e, client, v.apparitions, g) } }
        a.apropos?.let { t -> partie("À propos", listOf(t)) { item { Presentation(a, t) } } }
        partie("Artistes proches", v.proches) { item { Artistes(e, client, v.proches, g) } }
        if (a.prepare) item(key = "suite") { Etat(ListeMusique.EnCours, "", Modifier.padding(start = 20.dp, top = 26.dp)) }
    }
}

/** Ce qu'une liste vide a à dire. */
@Composable
private fun Etat(l: ListeMusique, vide: String, modifier: Modifier) =
    Mot(when (l) { is ListeMusique.Refus -> l.phrase; ListeMusique.EnCours -> "Chargement"; else -> vide }, 24f, if (l is ListeMusique.Refus) Tons.or else Tons.gris, modifier = modifier, lignes = 2)

/** À gauche : le portrait ou la pochette, le nom, « Lire » ; [onOuvre] : la carte entière ouvre ou joue. */
@Composable
private fun CarteCote(nom: String, sous: String, image: ImageBitmap?, type: TypeMusique, onOuvre: (() -> Unit)?, suites: @Composable () -> Unit, onLit: () -> Unit) = Column(
    Modifier.padding(start = 64.dp, top = 128.dp, bottom = 140.dp).width(350.dp).fillMaxHeight().relief(36.dp)
        .then(if (onOuvre != null) Modifier.touche((if (type == TypeMusique.Titre || type == TypeMusique.Radio) "Écouter : " else "Ouvrir : ") + nom, onClick = onOuvre) else Modifier).padding(30.dp),
    Arrangement.SpaceBetween, Alignment.CenterHorizontally,
) {
    Pochette(image, traitDe(type), Modifier.size(210.dp), if (type == TypeMusique.Artiste) 105.dp else 26.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Un nom long : deux lignes plus petites, la carte ne grandit pas.
        if (nom.length <= 17) Mot(nom, 36f, poids = FontWeight.Light, interligne = 1.1f, centre = true) else Mot(nom, 27f, poids = FontWeight.Light, lignes = 2, interligne = 1.1f, centre = true)
        Mot(sous, 22f, Tons.gris, modifier = Modifier.padding(top = 4.dp))
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { GrosBouton("Lire", Trait.Lecture, fort = true, Modifier.weight(1f), onLit); suites() }
}

/** Le meilleur résultat est un titre : l'écouter après, et son menu. */
@Composable
private fun Suite(x: ElementMusique, g: GestesMusique) {
    if (ReglesMusique.apres(x)) Rond("Écouter après : ${x.nom}", Trait.Ensuite, 60.dp, 27.dp) { g.ensuite(x) }
    if (ReglesMusique.mixable(x)) Rond("Autres actions : ${x.nom}", Trait.Points, 60.dp, 27.dp) { g.menu(x) }
}

/** À droite : ce qui défile, effacé en haut et en bas seulement s'il y a une suite. */
@Composable
private fun Droite(etat: LazyListState, debut: Int, contenu: LazyListScope.() -> Unit) = Box(Modifier.fillMaxSize().padding(start = debut.dp, end = 48.dp, top = 128.dp, bottom = 122.dp)) {
    ListeSansCouper(Modifier.fillMaxSize().fonduBas(70.dp) { etat.canScrollForward }, etat) { contenu(); item { Box(Modifier.height(24.dp)) } }
}

@Composable
private fun Titre(nom: String, premier: Boolean) = Mot(nom, 22f, poids = FontWeight.Medium, modifier = Modifier.padding(start = 20.dp, top = if (premier) 0.dp else 26.dp, bottom = 8.dp))

/** Un titre : le toucher le joue sans quitter la page. */
@Composable
private fun LigneTrouvee(e: EtatMusique, client: ClientMusique?, x: ElementMusique, chezLui: Boolean, g: GestesMusique) {
    val joue = ReglesMusique.joue(x, e.lecture)
    Row(
        Modifier.fillMaxWidth().height(80.dp).then(if (joue) Modifier.creux(22.dp) else Modifier).touche("Écouter : ${x.nom}") { g.joue(x) }.padding(horizontal = 20.dp),
        Arrangement.spacedBy(24.dp), Alignment.CenterVertically,
    ) {
        Pochette(imageDe(e, client, x), Trait.Note, Modifier.size(64.dp), 14.dp)
        Column(Modifier.weight(1f)) { Mot(x.nom, 24f, if (joue) VIOLET_CLAIR else Tons.texte); ReglesRecherche.sous(x, chezLui).takeIf { it.isNotEmpty() }?.let { Mot(it, 18.5f, Tons.gris) } }
        x.dureeS?.takeIf { it > 0 }?.let { Chiffre(ReglesMusique.duree(it), 19, Tons.gris) }
        Suites(x, g)
    }
}

@Composable
private fun EnLigne(l: List<ElementMusique>, carte: @Composable (ElementMusique) -> Unit) = RangeeSansCouper(Modifier.fillMaxWidth(), bord = PaddingValues(start = 20.dp, end = 100.dp, top = 10.dp, bottom = 10.dp), espace = 24.dp, fondu = 110.dp) { items(l) { carte(it) } }

@Composable
private fun Pochettes(e: EtatMusique, client: ClientMusique?, l: List<ElementMusique>, g: GestesMusique) = EnLigne(l) { x ->
    Column(Modifier.width(178.dp).touche((if (ReglesMusique.sOuvre(x)) "Ouvrir : " else "Écouter : ") + x.nom) { g.joue(x) }) {
        Pochette(imageDe(e, client, x), traitDe(x.type), Modifier.size(178.dp), 18.dp)
        Mot(x.nom, 21f, modifier = Modifier.padding(top = 12.dp)); Mot(ReglesRecherche.sous(x), 18f, Tons.gris, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun Artistes(e: EtatMusique, client: ClientMusique?, l: List<ElementMusique>, g: GestesMusique) = EnLigne(l) { x ->
    Column(Modifier.width(178.dp).touche("Ouvrir : ${x.nom}") { g.joue(x) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Pochette(imageDe(e, client, x), Trait.Note, Modifier.size(104.dp), 52.dp)
        Mot(x.nom, 21f, centre = true, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun Presentation(a: EtatArtiste, texte: String) {
    var coupe by remember(texte) { mutableStateOf(false) }; val mot = if (a.deplie) "Réduire" else "Lire la suite"
    Column(Modifier.padding(vertical = 8.dp).fillMaxWidth().relief(28.dp).then(if (coupe || a.deplie) Modifier.touche(mot) { a.deplie = !a.deplie } else Modifier).padding(horizontal = 22.dp, vertical = 20.dp)) {
        Text(texte, style = lettres(21f, Tons.texte, FontWeight.Normal, 1.45f, false), maxLines = if (a.deplie) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis, onTextLayout = { if (!a.deplie) coupe = it.hasVisualOverflow })
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) { Mot("Wikipédia", 19f, Tons.gris); if (coupe || a.deplie) Mot(mot, 19f, VIOLET_CLAIR) }
    }
}
