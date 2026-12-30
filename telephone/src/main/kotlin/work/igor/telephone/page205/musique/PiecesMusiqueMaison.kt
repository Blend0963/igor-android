package work.igor.telephone.page205.musique

import work.igor.theme.couleurVivante
import work.igor.theme.placeDeChoix
import work.igor.theme.PlacesChoix
import work.igor.theme.MatiereGlissante
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import work.igor.telephone.coeur.ombre
import work.igor.telephone.coeur.plein
import work.igor.telephone.musique.MusiqueTelephone
import work.igor.telephone.page205.*
import work.igor.theme.AppuiIgor
import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.clavier.placeDuClavier
import work.igor.theme.creux
import work.igor.theme.defileEnLigne
import work.igor.theme.degradeEnBiais
import work.igor.theme.verre
import work.igor.voiture.ecrans.musique.CommandeLecteur
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.ReglesMusique
import work.igor.voiture.ecrans.musique.SourceRadio
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.ModeJouer
import work.igor.voiture.musique.Repetition
import work.igor.voiture.musique.TypeMusique

/* Les pièces des pages Musique du téléphone (croquis 238 et 239), communes à toutes leurs vues. */

/** Une distance du croquis 238, dessiné à 412 de large (le socle compte à 680). */
internal val Number.c: Dp @Composable get() = (toFloat() * 1.65f).u
@Composable internal fun lettres(taille: Float, couleur: Color = CLAIR, graisse: FontWeight = FontWeight.Normal, ligne: Float = 1.2f) = mots(taille * 1.65f, couleur, graisse, ligne)
@Composable internal fun nombres(taille: Float, couleur: Color = Tons.pale) = chiffres(taille * 1.65f, couleur)
internal val CLAIR = Color(0xFFF4EFE6)
internal val VIOLET = Color(0xFFC4A8EE)

/** Ce que les vues font faire à Igor. */
internal class Gestes(
    val m: MusiqueTelephone, val maintenant: Long, val enceintes: () -> Unit = {}, val vaLecture: () -> Unit = { m.etat.montre(VueMusique.Lecture) },
    /** Choisit où jouer, quand aucune musique n'est en cours ; faux : le geste s'arrête là. */
    val avantDeJouer: suspend () -> Boolean = { true }, val fais: (suspend (ClientMusique) -> Unit) -> Unit,
) {
    val e get() = m.etat
    fun commande(k: CommandeLecteur) = fais { if (k != CommandeLecteur.Basculer || m.partout?.bascule(e) != true) e.commande(it, k) }
    fun touche(x: ElementMusique) { if (ReglesMusique.sOuvre(x)) e.ouvre(x) else lit(x) }
    fun lit(x: ElementMusique) = fais { if (avantDeJouer()) e.joue(it, x) }
    fun ensuite(x: ElementMusique) = fais { if (avantDeJouer()) e.joue(it, x, ModeJouer.Ensuite) }
    fun mix(x: ElementMusique) = fais { if (avantDeJouer()) e.mix(it, x) }
    fun ecoute(x: ElementMusique, auHasard: Boolean) = fais { if (avantDeJouer()) e.ecoute(it, x, auHasard) }
}

@Composable internal fun clavierLeve(): Boolean = placeDuClavier().getBottom(LocalDensity.current) > 0

@Composable internal fun Modifier.layoutAGauche(): Modifier { val d = 10.c; return graphicsLayer { translationX = -d.toPx() } }

/** La pochette pleine largeur, fondue dans la page ; elle suit le défilement et s'efface. */
@Composable
internal fun PochetteFondue(image: ImageBitmap?, hauteur: Dp, liste: LazyListState) {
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

internal fun defile(l: LazyListState): Float = if (l.firstVisibleItemIndex > 0) 1e5f else l.firstVisibleItemScrollOffset.toFloat()

/** Le contenu s'efface tout entier au-dessus de ce qui flotte en bas : [pied], ce qu'il faut laisser libre ; [reste] : ce qui est encore caché dessous, en pixels. */
@Composable
internal fun Modifier.sEffaceSur(pied: Dp, reste: () -> Float = { 1e5f }): Modifier { val f = 60.c; return drawWithContent {
    drawContent()
    val part = (reste() / f.toPx()).coerceIn(0f, 1f); if (part <= 0f) return@drawWithContent
    val y = size.height - pied.toPx(); val a = AIR_COTES.toPx()
    drawRect(Brush.verticalGradient((0..16).map { val x = it / 16f; Color.Black.copy(alpha = 1f - part * x * x * (3 - 2 * x)) }, startY = y - f.toPx(), endY = y), Offset(-a, y - f.toPx()), Size(size.width + 2 * a, size.height), blendMode = BlendMode.DstIn)
} }

/** Ce que la liste a encore sous son bord utile, en pixels. */
internal fun resteDessous(l: LazyListState): Float {
    val i = l.layoutInfo; val d = i.visibleItemsInfo.lastOrNull() ?: return 0f
    return if (d.index < i.totalItemsCount - 1) 1e5f else (d.offset + d.size - (i.viewportEndOffset - i.afterContentPadding)).toFloat()
}

/** La liste d'une vue : elle passe sous les vues d'en haut et sous ce qui flotte en bas, en s'effaçant. */
@Composable
internal fun Liste(etat: LazyListState, pied: Dp?, haut: Dp, contenu: LazyListScope.() -> Unit) {
    val m = LocalMargesSocle.current
    LazyColumn(
        Modifier.fillMaxSize().effaceAuxBords(m.haut, if (pied == null) m.bas else 0.dp) { defile(etat) }.then(if (pied != null) Modifier.sEffaceSur(pied) { resteDessous(etat) } else Modifier).then(if (LocalForme.current.deplie) Modifier else Modifier.auDessusDuClavier()),
        etat, PaddingValues(top = haut, bottom = (pied ?: m.bas) + 24.c), content = contenu,
    )
}

/** La largeur du nom, au plus [max] : le curseur garde la place. */
@Composable
internal fun largeurDuNom(max: Dp, texte: String): Dp {
    val mesure = androidx.compose.ui.text.rememberTextMeasurer(); val style = lettres(17f); val d = LocalDensity.current
    return minOf(max, with(d) { remember(texte, style) { mesure.measure(texte, style, maxLines = 1, softWrap = false).size.width + 1 }.toDp() })
}

@Composable
internal fun Volume(volume: Int?, nom: String, modifier: Modifier, onPose: (Int) -> Unit) {
    var tenu by remember(volume) { mutableStateOf<Float?>(null) }
    val v = tenu ?: volume?.let { it / 100f }
    Row(modifier, Arrangement.spacedBy(14.c), Alignment.CenterVertically) {
        Curseur(v ?: 0f, VIOLET, nom, Modifier.weight(1f), hauteur = 7 * 1.65f, bouton = 20 * 1.65f, actif = volume != null, onChange = { tenu = it }) { tenu = it; onPose((it * 100).roundToInt()) }
        Text(v?.let { "${(it * 100).roundToInt()}" } ?: "–", style = nombres(16f), maxLines = 1)
    }
}

@Composable
internal fun AvanceeMusique(g: Gestes) {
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
internal fun LecteurDuBas(g: Gestes, modifier: Modifier) {
    val e = g.e; val l = e.lecture ?: return; val joue = l.etat == EtatLecture.Lecture
    val part = l.dureeS?.takeIf { it > 0 }?.let { d -> ReglesMusique.position(l, e.recueA, g.maintenant)?.let { it.toFloat() / d } }
    Row(
        modifier.padding(horizontal = 22.u).fillMaxWidth().height(70.c).flottant(35.c)
            .drawWithContent { drawContent(); if (part != null) drawRect(VIOLET, Offset(0f, size.height - 2.5.dp.toPx()), Size(size.width * part, 2.5.dp.toPx())) }
            .semantics { contentDescription = "Voir la lecture" }.clickable(role = Role.Button) { g.vaLecture() }.padding(horizontal = 10.c),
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

/** Ce qu'il faut laisser libre sous une liste ; null : la barre seule. */
@Composable
internal fun pied(e: EtatMusique): Dp? = if (LocalForme.current.deplie || e.lecture?.titre == null) null else if (clavierLeve()) 0.dp else LocalMargesSocle.current.bas - 46.u + 84.c

/** Un mot parmi quelques-uns, en ligne ; celui choisi est en creux. */
@Composable
internal fun <T> Choix(mots: List<T>, choisi: T, nom: (T) -> String, bord: Dp, haut: Dp = 30.c, onChoisit: (T) -> Unit) =
    Box(Modifier.fillMaxWidth().padding(top = haut, bottom = 22.c).defileEnLigne(rememberScrollState(), fondu = 56.dp).padding(horizontal = (bord - 4.c).coerceAtLeast(0.dp))) {
        val places = remember { PlacesChoix() }
        MatiereGlissante(places, mots.indexOf(choisi), mots.size, Modifier.creux(24.c))
        Row(horizontalArrangement = Arrangement.spacedBy(10.c)) {
            mots.forEachIndexed { i, x ->
                val ici = x == choisi
                Box(Modifier.placeDeChoix(places, i).height(48.c).semantics { selected = ici }.clickable(null, AppuiIgor, role = Role.Tab) { onChoisit(x) }.padding(horizontal = 19.c), contentAlignment = Alignment.Center) {
                    Text(nom(x), style = lettres(16.5f, couleurVivante(if (ici) CLAIR else Tons.pale)), maxLines = 1)
                }
            }
        }
    }

/** Mes stations, ou une source où en trouver d'autres. */
@Composable
internal fun Sources(e: EtatMusique, bord: Dp, haut: Dp = 30.c) = Choix(SourceRadio.entries, e.source, { it.nom }, bord, haut) { s -> if (s != SourceRadio.Mes && !e.recherche) e.ouvreRecherche(source = s, clavier = false) else e.choisitSource(s) }

internal fun mot(l: ListeMusique, vide: String) = when (l) { is ListeMusique.Refus -> l.phrase; ListeMusique.EnCours -> "Chargement"; else -> vide }

@Composable internal fun Dit(t: String) = Text(t, style = lettres(17f, Tons.pale), modifier = Modifier.padding(horizontal = 28.c, vertical = 24.c))
@Composable internal fun Intitule(t: String, bord: Dp = 28.c) = Text(t, style = lettres(18f, CLAIR, FontWeight.Medium), modifier = Modifier.padding(start = bord, end = bord, top = 28.c, bottom = 16.c))

/** Une pochette et son nom : le toucher l'ouvre ou le joue. */
@Composable
internal fun CarteElement(g: Gestes, x: ElementMusique, modifier: Modifier, dessous: String? = x.artiste) = Column(modifier.semantics(mergeDescendants = true) { contentDescription = nomDe(x) }.clickable(null, AppuiIgor, role = Role.Button) { g.touche(x) }) {
    Pochette(imageDe(g, x), traitDe(x.type), Modifier.fillMaxWidth().aspectRatio(1f), 18.c, 40.c)
    Text(x.nom, style = lettres(17f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.c))
    dessous?.let { Text(it, style = lettres(14.5f, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.c)) }
}

internal fun nomDe(x: ElementMusique) = (if (ReglesMusique.sOuvre(x)) "Ouvrir : " else "Écouter : ") + x.nom
internal fun traitDe(t: TypeMusique) = if (t == TypeMusique.Radio || t == TypeMusique.Podcast || t == TypeMusique.Episode) Traits205.son else Traits205.note

@Composable
internal fun imageDe(g: Gestes, x: ElementMusique): ImageBitmap? {
    val id = x.image ?: return null; val c = g.m.client
    if (c != null) LaunchedEffect(id) { g.e.suisImage(c, id) }
    return g.e.images[id]
}

/** Une ligne ; celle qui joue est en creux, son nom en violet. [genre] : « Album », dans une recherche ; [station] : une radio y porte son cœur ;
 * [dessous] : une autre deuxième ligne. Au bout, « Écouter après » et « Mix » ; la durée leur laisse la place, un nom garde la moitié de la ligne. */
@Composable
internal fun LigneTitre(g: Gestes, x: ElementMusique, joue: Boolean, numero: Int?, genre: String?, station: Boolean = false, dessous: String? = null) {
    val touchable = x.uri.isNotEmpty(); val apres = ReglesMusique.apres(x); val mix = ReglesMusique.mixable(x); val episode = x.type == TypeMusique.Episode
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val duree = x.dureeS?.takeIf { it > 0 }?.let(ReglesMusique::duree); val gestes = if (mix) 2 else if (apres) 1 else 0
    // Marges, pochette, gestes et durée, à leurs cotes d'en dessous.
    val large = gestes == 0 || (maxWidth - (105 + 48 * gestes + 65).c) * 2 >= maxWidth
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (LocalForme.current.deplie) 0.dp else 12.c).height(if (x.type == TypeMusique.Episode) 86.c else 68.c).then(if (joue) Modifier.creux(20.c) else Modifier)
            .then(if (touchable) Modifier.semantics { contentDescription = nomDe(x) }.clickable(null, AppuiIgor, role = Role.Button) { g.touche(x) } else Modifier).padding(start = 12.c, end = if (gestes > 0) 0.dp else 4.c),
        Arrangement.spacedBy(15.c), Alignment.CenterVertically,
    ) {
        if (numero != null && x.image == null) Box(Modifier.width(30.c), contentAlignment = Alignment.Center) { Text("$numero", style = nombres(15f), maxLines = 1) }
        else Pochette(imageDe(g, x), traitDe(x.type), Modifier.size(50.c), 12.c, 22.c)
        Column(Modifier.weight(1f)) {
            Text(x.nom, style = lettres(18f, if (joue) VIOLET else CLAIR), maxLines = if (x.type == TypeMusique.Episode) 2 else 1, overflow = TextOverflow.Ellipsis)
            (dessous ?: listOfNotNull(genre, ReglesMusique.jour(x.date) ?: x.artiste, duree.takeIf { episode && !large }).joinToString(" · ")).takeIf { it.isNotEmpty() }?.let { Text(it, style = lettres(14.5f, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (duree != null && large) Text(duree, style = nombres(15f), maxLines = 1)
        if (apres) Row { Apres(g, x); if (mix) Mix(g, x) }
        else if (station && x.type == TypeMusique.Radio) { val gardee = g.e.estFavorite(x); Nu(Traits205.coeur, (if (gardee) "Retirer de mes stations : " else "Ajouter à mes stations : ") + x.nom, allume = gardee) { g.fais { g.e.station(it, x) } } }
        else Spacer(Modifier.width(8.c))
    }
    }
}

@Composable internal fun Apres(g: Gestes, x: ElementMusique) = Nu(Traits205.ensuite, "Écouter après : ${x.nom}", couleur = Tons.pale) { g.ensuite(x) }
@Composable internal fun Mix(g: Gestes, x: ElementMusique, couleur: Color = Tons.pale) = Nu(Traits205.mix, "Mix : ${x.nom}", couleur = couleur) { g.mix(x) }

// ── Pièces ──

/** Un dessin à toucher, sans pièce derrière ; la cible fait 48 points. */
@Composable
internal fun Nu(t: Trait205, nom: String, modifier: Modifier = Modifier, allume: Boolean? = null, couleur: Color = CLAIR, onClick: () -> Unit) =
    Box(modifier.size(48.c).clip(RoundedCornerShape(24.c)).semantics { contentDescription = nom; if (allume != null) stateDescription = if (allume) "activé" else "désactivé" }.clickable(null, AppuiIgor, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Picto(t, if (allume == true) VIOLET else if (allume == false) Tons.pale else couleur, 25.c)
    }

@Composable
internal fun Gros(mot: String, t: Trait205?, fort: Boolean, onClick: () -> Unit) {
    val encre = if (fort) Color(0xFF1C1230) else CLAIR
    Row(
        Modifier.height(54.c).then(if (fort) Modifier.plein(27.c, degradeEnBiais(145f, Color(0xFFD3BFF5), Color(0xFF9F7FE0)), Color(0x73B79CF0)) else Modifier.verre(27.c)).semantics { contentDescription = mot }.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 26.c),
        Arrangement.spacedBy(12.c), Alignment.CenterVertically,
    ) { if (t != null) Picto(t, encre, 22.c); Text(mot, style = lettres(18f, encre, FontWeight.Medium), maxLines = 1) }
}

/** Une pochette et son ombre ; sans image : le creux et le pictogramme de son genre. */
@Composable
internal fun Pochette(image: ImageBitmap?, sinon: Trait205, modifier: Modifier, rayon: Dp, picto: Dp) =
    Box(if (image == null) modifier.creux(rayon) else modifier.ombre(Color(0x99000000), 8.dp, 16.dp, (-3).dp, rayon).clip(RoundedCornerShape(rayon)), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Picto(sinon, Tons.eteint, picto)
    }

/** Le titre et l'artiste, ou pourquoi il n'y en a pas ; [coeur] : à droite. */
@Composable
internal fun TitreMusique(g: Gestes, taille: Float, coeur: Boolean = false) {
    val e = g.e; val l = e.lecture
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(l?.titre ?: if (l == null && e.panne == null) "" else "Aucune musique", style = lettres(taille, CLAIR, FontWeight.Light, 1.08f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            (e.panne ?: l?.artiste)?.let { Text(it, style = lettres(19f, if (e.panne != null) Tons.ambre else Color(0xFFBDB6AA)), maxLines = if (e.panne != null) 3 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.c)) }
        }
        e.aMixer?.let { Mix(g, it, CLAIR) }
        if (coeur && l?.titre != null) Nu(Traits205.coeur, e.motCoeur, couleur = if (e.gardee) VIOLET else CLAIR) { g.fais { e.favori(it) } }
    }
}

/** Les cinq boutons du lecteur. */
@Composable
internal fun BoutonsMusique(g: Gestes) {
    val l = g.e.lecture; val joue = l?.etat == EtatLecture.Lecture
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Nu(Traits205.aleatoire, "Lecture aléatoire", allume = l?.aleatoire == true) { g.commande(CommandeLecteur.Aleatoire) }
        Rond(Traits205.precedent, "Morceau précédent", 62 * 1.65f, picto = 28 * 1.65f) { g.commande(CommandeLecteur.Precedent) }
        Rond(if (joue) Traits205.pause else Traits205.lecture, if (joue) "Pause" else "Lecture", 86 * 1.65f, fort = true, picto = 38 * 1.65f) { g.commande(CommandeLecteur.Basculer) }
        Rond(Traits205.suivant, "Morceau suivant", 62 * 1.65f, picto = 28 * 1.65f) { g.commande(CommandeLecteur.Suivant) }
        val r = l?.repetition ?: Repetition.Non
        Nu(if (r == Repetition.Un) Traits205.repetitionUn else Traits205.repetition, when (r) { Repetition.Non -> "Répéter la file"; Repetition.Tout -> "Répéter ce titre"; Repetition.Un -> "Arrêter la répétition" }, allume = r != Repetition.Non) { g.commande(CommandeLecteur.Repetition) }
    }
}
