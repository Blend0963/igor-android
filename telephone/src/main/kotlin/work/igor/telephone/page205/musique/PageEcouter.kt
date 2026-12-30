package work.igor.telephone.page205.musique

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import work.igor.telephone.coeur.ombre
import work.igor.telephone.coeur.plein
import work.igor.telephone.musique.PageMusiqueTel
import work.igor.telephone.musique.ReglesPartoutTel
import work.igor.telephone.page205.*
import work.igor.theme.AppuiIgor
import work.igor.theme.RangeeSansCouper
import work.igor.theme.degradeEnBiais
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.SelectionVue
import work.igor.voiture.musique.TypeMusique

/** Le violet des pièces pleines du croquis 239. */
internal val PLEIN = degradeEnBiais(150f, Color(0xFFCDB4F3), Color(0xFF9775D0))
internal val LUEUR = Color(0x669A78D2)
internal val ENCRE = Color(0xFF1C1230)

/** L'accueil de la musique : reprendre là où l'on en était, où que ce soit ; ce qu'Igor a préparé ; les dernières écoutes ; les radios. */
@Composable
internal fun Ecouter(x: Partout, suite: @Composable () -> Unit) {
    val e = x.e; val p = x.p; val m = LocalMargesSocle.current; val bord = if (LocalForme.current.deplie) 0.c else 24.c
    val radios = remember(e.favorites, e.rayons[Rayon.Radios], e.rayons[Rayon.Podcasts]) { radiosEtPodcasts((e.mesStations as? ListeMusique.Elements)?.elements.orEmpty(), (e.rayons[Rayon.Podcasts] as? ListeMusique.Elements)?.elements.orEmpty()) }
    val carte = ReglesPartoutTel.carte(p.vue)
    Liste(rememberLazyListState(), pied(e), m.haut + if (carte != null) 14.c else 0.dp) {
        if (carte != null) item(key = "reprendre") { Reprendre(x, carte, Modifier.padding(horizontal = bord)) }
        e.panne?.let { t -> item(key = "panne") { Text(t, style = lettres(17f, Tons.ambre), modifier = Modifier.padding(start = bord + 4.c, end = bord + 4.c, top = 24.c)) } }
        if (p.selections.isNotEmpty()) item(key = "selections") {
            Intitule("Préparés par Igor", bord + 4.c)
            Rangee(bord, p.selections.withIndex().toList()) { (i, s) -> Selection(s, i) { x.g.fais { p.joueSelection(e, s) } } }
        }
        if (e.recents.isNotEmpty()) item(key = "recents") {
            Intitule("Écoutés récemment", bord + 4.c)
            Recents(x.g, bord)
        }
        if (radios.isNotEmpty()) item(key = "radios") {
            Intitule("Radios et podcasts", bord + 4.c)
            Rangee(bord, radios) { Antenne(x.g, it) }
        }
        if (carte == null && p.selections.isEmpty() && e.recents.isEmpty() && radios.isEmpty() && e.panne == null) item { Dit(if (p.vue == null) "Chargement" else "Aucune écoute récente") }
        item(key = "suite") { Box(Modifier.padding(start = bord, end = bord, top = 32.c)) { suite() } }
    }
}

/** Une station, un podcast, une station… : les deux se voient sans défiler. */
internal fun radiosEtPodcasts(radios: List<ElementMusique>, podcasts: List<ElementMusique>): List<ElementMusique> =
    (0 until maxOf(radios.size, podcasts.size)).flatMap { listOfNotNull(radios.getOrNull(it), podcasts.getOrNull(it)) }.take(16)

/** Des cartes en ligne ; seules celles à l'écran existent. */
@Composable
internal fun <T> Rangee(bord: androidx.compose.ui.unit.Dp, l: List<T>, carte: @Composable (T) -> Unit) =
    RangeeSansCouper(Modifier.fillMaxWidth(), bord = PaddingValues(horizontal = if (bord > 0.dp) bord + 4.c else 0.dp), espace = 18.c, fondu = 56.dp) { items(l) { carte(it) } }

/** Les derniers écoutés ; un titre sans artiste garde la hauteur des autres. */
@Composable
internal fun Recents(g: Gestes, bord: androidx.compose.ui.unit.Dp) {
    val l = g.e.recents; val deux = l.any { it.artiste != null }
    Rangee(bord, l) { CarteElement(g, it, Modifier.width(158.c), it.artiste ?: if (deux) "" else null) }
}

/** La grande carte : la musique d'ailleurs vient sur ce téléphone, à la même seconde. */
@Composable
private fun Reprendre(x: Partout, c: EnceintePartout, modifier: Modifier) {
    val p = x.p; val e = x.e; val tel = p.vue?.enceintes?.firstOrNull { it.genre == GenreEnceinte.Telephone }
    LaunchedEffect(c.pochette) { p.litPochette(c) }
    val image = c.pochette?.let { p.pochettes[it] } ?: e.pochette?.takeIf { e.lecture?.lecteur == c.lecteur }
    val quoi = if (p.enRoute != null) "Déplacement vers le téléphone" else ReglesPartoutTel.reprendre(c)
    Box(
        modifier.fillMaxWidth().height(206.c).ombre(Color(0x99000000), 12.dp, 26.dp, (-6).dp, 30.c).clip(RoundedCornerShape(30.c)).background(degradeEnBiais(150f, Color(0xFF4A3D70), Color(0xFF211C30)))
            .semantics(mergeDescendants = true) { contentDescription = "$quoi : ${c.titre}" }.clickable(null, AppuiIgor, enabled = p.enRoute == null, role = Role.Button) {
                x.g.fais { cl ->
                    if (c.ici || tel == null) { p.telephone.lecture(); (cl.commande("lecture", a = c.lecteur) as? work.igor.voiture.musique.ReponseMusique.Refus)?.let { e.avis = it.phrase } }
                    else if (p.deplace(e, tel, c, lecture = true)) x.va(PageMusiqueTel.Lecture)
                }
            },
    ) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().drawWithContent { drawRect(Brush.verticalGradient(.25f to Color.Transparent, .8f to Color(0xCC17151A), 1f to Color(0xCC17151A))) })
        Row(Modifier.align(Alignment.BottomStart).padding(start = 20.c, end = 16.c, bottom = 16.c), Arrangement.spacedBy(14.c), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(quoi, style = lettres(14.5f, Color(0xFFE2DCD2)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(c.titre.orEmpty(), style = lettres(24f, CLAIR, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(56.c).plein(28.c, PLEIN, LUEUR), contentAlignment = Alignment.Center) { Picto(if (p.enRoute != null) Traits205.sablier else Traits205.lecture, ENCRE, 26.c) }
        }
    }
}

private val TEINTES = listOf(0xFF7F6BB8 to 0xFF2F2647, 0xFF8FAE7B to 0xFF2C3D30, 0xFF4F93AA to 0xFF1D3540, 0xFFB97F5C to 0xFF40291F, 0xFFA65F83 to 0xFF3A2030)

/** Une sélection d'Igor : sa teinte et son nom ; la toucher la joue. */
@Composable
private fun Selection(s: SelectionVue, rang: Int, onClick: () -> Unit) {
    val (a, b) = TEINTES[rang % TEINTES.size]
    Box(
        Modifier.width(168.c).height(104.c).ombre(Color(0x77000000), 8.dp, 16.dp, (-3).dp, 24.c).clip(RoundedCornerShape(24.c)).background(degradeEnBiais(140f, Color(a), Color(b)))
            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull("Écouter : ${s.titre}", s.sous).joinToString(", ") }.clickable(null, AppuiIgor, role = Role.Button, onClick = onClick).padding(16.c),
        contentAlignment = Alignment.BottomStart,
    ) { Text(s.titre, style = lettres(17f, Color.White), maxLines = 2, overflow = TextOverflow.Ellipsis) }
}

/** Une radio ou un podcast. */
@Composable
private fun Antenne(g: Gestes, x: ElementMusique) = Column(Modifier.width(158.c).semantics(mergeDescendants = true) { contentDescription = nomDe(x) }.clickable(null, AppuiIgor, role = Role.Button) { g.touche(x) }) {
    Pochette(imageDe(g, x), traitDe(x.type), Modifier.fillMaxWidth().aspectRatio(1f), 18.c, 40.c)
    Text(x.nom, style = lettres(17f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.c))
    Text(if (x.type == TypeMusique.Radio) "En direct" else "Podcast", style = lettres(14.5f, Tons.pale), maxLines = 1, modifier = Modifier.padding(top = 2.c))
}
