package work.igor.telephone.page205.musique

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.telephone.coeur.plein
import work.igor.telephone.page205.*
import work.igor.theme.AppuiIgor
import work.igor.theme.creux
import work.igor.voiture.ecrans.musique.EtatArtiste
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.GroupeMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.ReglesMusique
import work.igor.voiture.ecrans.musique.ReglesRecherche
import work.igor.voiture.ecrans.musique.chezLui
import work.igor.voiture.ecrans.musique.nom
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.TypeMusique

/* La recherche groupée et la page d'artiste du téléphone (croquis 240, planche 1) : une seule recherche, quel que soit l'onglet. */

/** Le champ, puis ce qui est trouvé : le meilleur résultat, ses groupes ; ou un seul groupe, tout entier. */
@Composable
internal fun Recherche(g: Gestes) {
    val e = g.e; val m = LocalMargesSocle.current; val deplie = LocalForme.current.deplie; val bord = if (deplie) 0.c else 24.c
    val r = e.groupes; val groupes = r?.let(ReglesRecherche::groupes).orEmpty(); val seul = e.groupe != null || e.enRadio
    val etat = if (seul) remember(e.groupe, e.source) { LazyListState() } else e.defileGroupes
    val clavier = LocalFocusManager.current
    // La liste qui bouge replie le clavier : le doigt cherche dans les résultats.
    LaunchedEffect(etat) { snapshotFlow { etat.isScrollInProgress }.collect { if (it) clavier.clearFocus() } }
    Box(Modifier.fillMaxSize()) {
        Liste(etat, pied(e), m.haut + 26.c) {
            if (e.enRadio) item(key = "sources") { Sources(e, if (deplie) 0.c else 28.c, 0.dp) }
            if (seul) {
                val l = (e.trouves as? ListeMusique.Elements)?.elements
                e.groupe?.let { item(key = "nom") { Partie(it.nom, bord) } }
                if (l.isNullOrEmpty()) item { Dit(if (e.texte.trim().length < 2) "" else mot(e.trouves, "Aucun résultat")) }
                else itemsIndexed(l) { _, x -> LigneTitre(g, x, ReglesMusique.joue(x, e.lecture), null, if (x.type == TypeMusique.Radio) ReglesMusique.sousNom(x) else null, station = true, dessous = if (x.type == TypeMusique.Radio) null else ReglesRecherche.sous(x)) }
                return@Liste
            }
            if (r?.premier == null && groupes.isEmpty()) { item { Dit(if (e.texte.trim().length < 2) "" else mot(e.resultats, "Aucun résultat")) }; return@Liste }
            r?.premier?.let { x -> item(key = "premier") { Premier(g, x, Modifier.padding(horizontal = bord)) } }
            groupes.forEach { (genre, l) ->
                item(key = genre) { Partie(r!!.nom(genre), bord, "Tout afficher") { e.afficheTout(genre) } }
                when (genre) {
                    GroupeMusique.Titres -> titres(g, l.take(ReglesRecherche.TITRES), r!!.chezLui)
                    GroupeMusique.Artistes -> item { Artistes(g, l, bord) }
                    else -> item { Cartes(g, l, bord) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = if (deplie) 0.dp else 16.c, end = if (deplie) 0.dp else 20.c, top = m.haut - 92.u).height(52.c), Arrangement.spacedBy(4.c), Alignment.CenterVertically) {
            Nu(Traits205.chevronGauche, "Retour") { e.retour() }
            Champ(e, Modifier.weight(1f)) { clavier.clearFocus(); e.valide() }
        }
    }
}

@Composable
private fun Champ(e: EtatMusique, modifier: Modifier, onLance: () -> Unit) {
    val foyer = remember { FocusRequester() }; val invite = if (e.enRadio) "Station de radio" else "Titre, artiste, album, podcast"
    LaunchedEffect(e.champAttendu) { if (e.champAttendu) { e.champAttendu = false; runCatching { foyer.requestFocus() } } }
    Row(modifier.fillMaxHeight().creux(26.c).padding(start = 20.c, end = 4.c), Arrangement.spacedBy(12.c), Alignment.CenterVertically) {
        Picto(Traits205.loupe, CLAIR, 20.c)
        BasicTextField(
            e.texte, { e.ecrit(it) }, Modifier.weight(1f).focusRequester(foyer).semantics { contentDescription = invite }, singleLine = true, textStyle = lettres(18f), cursorBrush = SolidColor(VIOLET),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onLance() }),
            decorationBox = { champ -> Box(contentAlignment = Alignment.CenterStart) { if (e.texte.isEmpty()) Text(invite, style = lettres(18f, Tons.eteint), maxLines = 1, overflow = TextOverflow.Ellipsis); champ() } },
        )
        if (e.texte.isNotEmpty()) Nu(Traits205.croix, "Effacer") { e.ecrit(""); runCatching { foyer.requestFocus() } } else Spacer(Modifier.width(12.c))
    }
}

/** Le meilleur résultat, en grand ; le toucher l'ouvre ou le joue, son bouton le lit. */
@Composable
private fun Premier(g: Gestes, x: ElementMusique, modifier: Modifier) = Column(
    modifier.fillMaxWidth().flottant(30.c).semantics(mergeDescendants = false) { contentDescription = nomDe(x) }.clickable(null, AppuiIgor, role = Role.Button) { g.touche(x) }.padding(16.c), Arrangement.spacedBy(14.c),
) {
  Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.c), Alignment.CenterVertically) {
    Pochette(imageDe(g, x), traitDe(x.type), Modifier.size(92.c), if (x.type == TypeMusique.Artiste) 46.c else 20.c, 36.c)
    Column(Modifier.weight(1f)) {
        Text(ReglesMusique.genre(x.type), style = lettres(15f, Tons.pale), maxLines = 1)
        Text(x.nom, style = lettres(27f, CLAIR, FontWeight.Light, 1.1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Lire(g, x, 56.c, 26.c)
  }
  if (ReglesMusique.apres(x)) Row(horizontalArrangement = Arrangement.spacedBy(12.c)) {
      Pilule("Écouter après", Traits205.ensuite, x) { g.ensuite(x) }
      if (ReglesMusique.mixable(x)) Pilule("Mix", Traits205.mix, x) { g.mix(x) }
  }
}

@Composable
private fun Pilule(mot: String, t: Trait205, x: ElementMusique, onClick: () -> Unit) = Row(
    Modifier.height(48.c).creux(24.c).semantics { contentDescription = "$mot : ${x.nom}" }.clickable(null, AppuiIgor, role = Role.Button, onClick = onClick).padding(start = 16.c, end = 20.c), Arrangement.spacedBy(10.c), Alignment.CenterVertically,
) { Picto(t, CLAIR, 22.c); Text(mot, style = lettres(16f), maxLines = 1) }

/** Le rond violet : un artiste ou une liste prend la place de ce qui joue. */
@Composable
private fun Lire(g: Gestes, x: ElementMusique, cote: Dp, picto: Dp) =
    Box(Modifier.size(cote).plein(cote / 2, PLEIN, LUEUR).semantics { contentDescription = "Lire : ${x.nom}" }.clickable(role = Role.Button) { if (x.type == TypeMusique.Artiste) g.ecoute(x, false) else g.lit(x) }, contentAlignment = Alignment.Center) { Picto(Traits205.lecture, ENCRE, picto) }

/** Le nom d'une partie, et à droite de quoi la voir tout entière. */
@Composable
private fun Partie(nom: String, bord: Dp, mot: String? = null, onTout: () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(start = bord + 4.c, end = bord + 4.c, top = 14.c).height(48.c), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Text(nom, style = lettres(18f, CLAIR, FontWeight.Medium), maxLines = 1)
    if (mot != null) Box(Modifier.fillMaxHeight().semantics { contentDescription = "$mot : $nom" }.clickable(null, AppuiIgor, role = Role.Button, onClick = onTout), contentAlignment = Alignment.Center) { Text(mot, style = lettres(15.5f, Tons.pale), maxLines = 1) }
}

private fun LazyListScope.titres(g: Gestes, l: List<ElementMusique>, chezLui: Boolean) = itemsIndexed(l) { _, x -> LigneTitre(g, x, ReglesMusique.joue(x, g.e.lecture), null, null, dessous = ReglesRecherche.sous(x, chezLui)) }

@Composable
private fun Cartes(g: Gestes, l: List<ElementMusique>, bord: Dp) = Box(Modifier.padding(top = 6.c)) { Rangee(bord, l) { CarteElement(g, it, Modifier.width(158.c), ReglesRecherche.sous(it)) } }

@Composable
private fun Artistes(g: Gestes, l: List<ElementMusique>, bord: Dp) = Box(Modifier.padding(top = 6.c)) {
    Rangee(bord, l) { x ->
            Column(Modifier.width(104.c).semantics(mergeDescendants = true) { contentDescription = nomDe(x) }.clickable(null, AppuiIgor, role = Role.Button) { g.touche(x) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Pochette(imageDe(g, x), Traits205.note, Modifier.size(104.c), 52.c, 34.c)
                Text(x.nom, style = lettres(15.5f).copy(textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.c))
            }
    }
}

/** La page d'un artiste : son portrait et son nom tout de suite, le reste dès qu'Igor répond. */
@Composable
internal fun PageArtiste(g: Gestes, a: EtatArtiste) {
    val e = g.e; val x = a.element; val v = a.vue; val m = LocalMargesSocle.current; val deplie = LocalForme.current.deplie; val bord = if (deplie) 0.c else 24.c
    Box(Modifier.fillMaxSize()) {
        Liste(a.defile, pied(e), if (deplie) 46.c else 0.dp) {
            item(key = "portrait") { Portrait(g, a) }
            if (v == null) { item { Dit(a.refus ?: "Chargement") }; return@Liste }
            if (v.vide) { item { Dit(if (a.prepare) "Chargement" else a.refus ?: "Aucune musique de cet artiste") }; return@Liste }
            /** [montre] : combien s'en voient avant « Tout afficher ». */
            fun partie(nom: String, l: List<ElementMusique>, montre: Int, contenu: LazyListScope.(Boolean) -> Unit) {
                if (l.isEmpty()) return
                val entiere = nom in a.entieres
                item(key = nom) { Partie(nom, bord, if (l.size <= montre) null else if (entiere) "Réduire" else "Tout afficher") { a.bascule(nom) } }
                contenu(entiere)
            }
            fun albums(nom: String, l: List<ElementMusique>) = partie(nom, l, 2) { entiere ->
                if (!entiere) item { Cartes(g, l, bord) } else itemsIndexed(l.chunked(2)) { _, deux ->
                    Row(Modifier.fillMaxWidth().padding(start = bord + 4.c, end = bord + 4.c, top = 6.c, bottom = 18.c), Arrangement.spacedBy(20.c)) { deux.forEach { CarteElement(g, it, Modifier.weight(1f), ReglesRecherche.sous(it)) }; if (deux.size == 1) Spacer(Modifier.weight(1f)) }
                }
            }
            partie("Meilleurs titres", v.meilleurs, ReglesRecherche.TITRES) { entiere -> titres(g, if (entiere) v.meilleurs else v.meilleurs.take(ReglesRecherche.TITRES), true) }
            albums("Albums", v.albums); albums("Singles et EP", v.singles); albums("Apparitions", v.apparitions)
            a.apropos?.let { t -> item(key = "apropos") { Partie("À propos", bord) }; item { Presentation(a, t, Modifier.padding(horizontal = bord)) } }
            if (v.proches.isNotEmpty()) { item(key = "proches") { Partie("Artistes proches", bord) }; item { Artistes(g, v.proches, bord) } }
            if (a.prepare) item(key = "suite") { Dit("Chargement") }
        }
        Box(Modifier.padding(start = if (deplie) 14.c else 16.c, top = if (deplie) 60.c else m.haut - 92.u).size(48.c).clip(CircleShape).background(Color(0x66000000)).semantics { contentDescription = "Retour" }.clickable(null, AppuiIgor, role = Role.Button) { e.retour() }, contentAlignment = Alignment.Center) {
            Picto(Traits205.chevronGauche, CLAIR, 24.c)
        }
    }
}

@Composable
private fun Portrait(g: Gestes, a: EtatArtiste) {
    val deplie = LocalForme.current.deplie; val x = a.element; val image = imageDe(g, x.copy(image = a.image)); val m = LocalMargesSocle.current
    Box(Modifier.fillMaxWidth().height(if (image == null) m.haut + 130.c else if (deplie) 360.c else 430.c)) {
        if (image != null) Image(
            image, null, contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.64f),
            modifier = Modifier.fillMaxSize().then(if (deplie) Modifier.clip(RoundedCornerShape(topStart = 28.c, topEnd = 28.c)) else Modifier).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                // Le nom se lit aussi sur un portrait clair.
                drawRect(Brush.verticalGradient(.45f to Color.Transparent, .85f to Color(0x99202020)))
                drawRect(Brush.verticalGradient(*(0..16).map { val t = it / 16f; val v = ((t - .55f) / .45f).coerceIn(0f, 1f); t to Color.Black.copy(alpha = 1f - v * v * (3 - 2 * v)) }.toTypedArray()), blendMode = BlendMode.DstIn)
            },
        )
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = if (deplie) 20.c else 28.c), Arrangement.spacedBy(14.c), Alignment.Bottom) {
            Text(a.vue?.nom ?: x.nom, style = lettres(44f, CLAIR, FontWeight.Light, 1.05f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Rond(Traits205.aleatoire, "Aléatoire", 52 * 1.65f, picto = 23 * 1.65f) { g.ecoute(x, true) }
            Lire(g, x, 68.c, 30.c)
        }
    }
}

/** Quelques lignes ; le toucher déplie le reste sur place. */
@Composable
private fun Presentation(a: EtatArtiste, texte: String, modifier: Modifier) {
    var coupe by remember(texte) { mutableStateOf(false) }; val mot = if (a.deplie) "Réduire" else "Lire la suite"; val touchable = coupe || a.deplie
    Column(modifier.fillMaxWidth().flottant(28.c).then(if (touchable) Modifier.clickable(null, AppuiIgor, onClickLabel = mot, role = Role.Button) { a.deplie = !a.deplie } else Modifier).padding(horizontal = 22.c, vertical = 20.c)) {
        Text(texte, style = lettres(17f, Tons.clair, ligne = 1.45f), maxLines = if (a.deplie) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis, onTextLayout = { if (!a.deplie) coupe = it.hasVisualOverflow })
        Row(Modifier.fillMaxWidth().padding(top = 12.c), Arrangement.SpaceBetween) { Text("Wikipédia", style = lettres(15f, Tons.pale)); if (touchable) Text(mot, style = lettres(15f, VIOLET)) }
    }
}
