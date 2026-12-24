package work.igor.explorer.ecrans.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.explorer.CarteSport
import work.igor.commun.explorer.ClientCarteSport
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.montre.CollectionSommets
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.MoteurIgorSport
import work.igor.explorer.ecrans.etat.ResultatCourse
import work.igor.explorer.ecrans.sport.*
import androidx.compose.ui.unit.em
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset


private fun couleur(hex: String) = Color(android.graphics.Color.parseColor(hex))

/** Un texte du mode Sport : Barlow Condensed italique. */
@Composable
private fun TexteSport(t: String, couleur: Color = Couleurs.texte, taille: TextUnit = 15.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE) =
    TitreSport(t, couleur, taille, modifier, lignes)

/**
 * Ce qui fait vivre la carte d'Igor Sport : le moteur (départs, stations, tracés, choix) et le coup senti sous le doigt quand
 * une épingle est touchée. Ce qui se voit est dans le cadre du croquis 207 (sport/appli : CadreSport, PagesCarte).
 */
@Composable
fun EcranIgorSport(etat: ExplorerEtat, ctx: ContexteExplorer, largeurCarte: Dp, hauteurCarte: Dp) {
    val s = etat.sport
    val client = remember(ctx.geo) { ctx.geo?.let { ClientCarteSport(it) } }
    // La taille de la carte (dp), pour cadrer le tracé choisi au-dessus de sa feuille.
    val taille by androidx.compose.runtime.rememberUpdatedState(largeurCarte.value.toInt() to hauteurCarte.value.toInt())
    val contexte = androidx.compose.ui.platform.LocalContext.current
    // Le nom d'une station est dessiné dans l'image de son épingle : il lui faut l'écriture d'Igor Sport.
    remember(contexte) { EpinglesSport.polices(contexte) }
    val moteur = remember(ctx, client) { MoteurIgorSport(etat, client, ctx.igor, ctx.carte, { taille }, work.igor.explorer.ecrans.etat.MemoirePreferences(contexte)) }
    androidx.compose.runtime.DisposableEffect(moteur) { s.chercheur = moteur::cherche; onDispose { s.chercheur = null } }
    LaunchedEffect(moteur) { moteur.suis() }
    // Une épingle touchée sur la carte se sent sous le doigt, une fois ; une carte de la liste a déjà donné son coup de bouton.
    val retourHaptique = work.igor.theme.retour()
    val dejaTouchees = remember(s) { s.epingles.value }
    val epingles by s.epingles.collectAsState()
    LaunchedEffect(epingles) { if (epingles != dejaTouchees) retourHaptique.appui() }
}


@Composable
internal fun ListeLieux(noms: List<String>, modifier: Modifier, onLieu: (Int) -> Unit) {
    Column(modifier.fillMaxWidth().flottant(20.dp)) {
        noms.forEachIndexed { i, n ->
            if (i > 0) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(TenueSport.filet))
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { onLieu(i) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                PictoSport("terrain", TenueSport.sourd, 18.dp); Courant(n, TenueSport.texte, 15.sp, Modifier.padding(start = 10.dp), lignes = 1)
            }
        }
    }
}

/** Un médaillon à débloquer (planche G) : un filet et un halo ambre, l'anneau au trait. */
@Composable
internal fun Medaille(picto: String, titre: String, sous: String) {
    val forme = RoundedCornerShape(16.dp)
    Row(Modifier.widthIn(min = 196.dp).clip(forme).background(Color(0x08FFFFFF))
        .drawBehind { drawRect(Brush.radialGradient(0f to TenueSport.ambre.copy(alpha = 0.15f), 0.6f to Color.Transparent, center = Offset.Zero, radius = size.maxDimension * 1.2f)) }
        .border(1.dp, TenueSport.ambre.copy(alpha = 0.38f), forme)
        .padding(start = 11.dp, end = 15.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).border(1.5.dp, TenueSport.ambre.copy(alpha = 0.75f), CircleShape), contentAlignment = Alignment.Center) {
            PictoSport(picto, TenueSport.ambre, 18.dp)
        }
        Column(Modifier.padding(start = 11.dp)) {
            TitreSport(titre, TenueSport.texte, 16.sp, Modifier.offset(y = (-1).dp), lignes = 1)
            Courant(sous, TenueSport.pale, 12.sp, Modifier.offset(y = (-0.5).dp), lignes = 1)
        }
    }
}

@Composable
internal fun Titre(t: String, haut: Dp = 11.dp) = Etiquette(t, Modifier.padding(top = haut, bottom = 10.dp))

@Composable
internal fun Ligne(picto: String, c: Color, t: String) =
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        PictoSport(picto, c, 16.dp); Courant(t, TenueSport.texte, 14.5.sp, Modifier.padding(start = 9.dp))
    }
