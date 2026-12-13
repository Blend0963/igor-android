package work.igor.telephone.musique

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.musique.AppareilReconnu
import work.igor.commun.musique.LecteurMontre
import work.igor.commun.musique.JourReconnues
import work.igor.commun.musique.MusiquesAEcouter
import work.igor.commun.musique.Reconnue
import work.igor.commun.musique.VueReconnues
import work.igor.telephone.Barlow
import work.igor.telephone.IgorColors
import work.igor.telephone.iconPath
import java.time.ZoneId
import kotlin.math.roundToInt

/*
 * Les vues des musiques reconnues (croquis 101, disposition A), sans état ni réseau : la carte sous le lecteur, la page
 * « Tout voir », la fiche, le bandeau. Les captures les dessinent telles quelles (ReconnuesShots). Pochettes : des
 * initiales sur un dégradé de la palette d'Igor, jamais de vraie pochette ni de logo.
 */

/** Le violet de la musique (le croquis : la puce, la ligne nouvelle, l'état vide). */
val VIOLET_MUSIQUE = Color(0xFFB48CE0)

private val st = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** Les dégradés des pochettes, dans la palette d'Igor. */
private val DEGRADES = listOf(
    Color(0xFFB48CE0) to Color(0xFF59D0E0),
    Color(0xFF59D0E0) to Color(0xFF5CC28F),
    Color(0xFFE2A94A) to Color(0xFFE8833A),
    Color(0xFFE8833A) to Color(0xFFE0372F),
    Color(0xFF5CC28F) to Color(0xFFE2A94A),
    Color(0xFFE0372F) to Color(0xFFB48CE0),
)

/** Les pictogrammes (tracés 24 × 24, Material Design Icons, licence Apache 2.0). */
internal object Pictos {
    const val NOTE_MUSIQUE = "M12 3V13.55C11.41 13.21 10.73 13 10 13C7.79 13 6 14.79 6 17S7.79 21 10 21 14 19.21 14 17V7H18V3H12Z"
    const val TELEPHONE = "M17,19H7V5H17M17,1H7C5.89,1 5,1.89 5,3V21A2,2 0 0,0 7,23H17A2,2 0 0,0 19,21V3C19,1.89 18.1,1 17,1Z"
    const val VOITURE = "M5,11L6.5,6.5H17.5L19,11M17.5,16A1.5,1.5 0 0,1 16,14.5A1.5,1.5 0 0,1 17.5,13A1.5,1.5 0 0,1 19,14.5A1.5,1.5 0 0,1 17.5,16M6.5,16A1.5,1.5 0 0,1 5,14.5A1.5,1.5 0 0,1 6.5,13A1.5,1.5 0 0,1 8,14.5A1.5,1.5 0 0,1 6.5,16M18.92,6C18.72,5.42 18.16,5 17.5,5H6.5C5.84,5 5.28,5.42 5.08,6L3,12V20A1,1 0 0,0 4,21H5A1,1 0 0,0 6,20V19H18V20A1,1 0 0,0 19,21H20A1,1 0 0,0 21,20V12L18.92,6Z"
    const val MAISON = "M12 5.69L17 10.19V18H15V12H9V18H7V10.19L12 5.69M12 3L2 12H5V20H11V14H13V20H19V12H22L12 3Z"
    const val SUPPRIMER = "M6,19A2,2 0 0,0 8,21H16A2,2 0 0,0 18,19V7H6V19M8,9H16V19H8V9M15.5,4L14.5,3H9.5L8.5,4H5V6H19V4H15.5Z"
    const val OUVRIR = "M5,17.59L15.59,7H9V5H19V15H17V8.41L6.41,19L5,17.59Z"
    const val ENCEINTE = "M12,12A3,3 0 0,0 9,15A3,3 0 0,0 12,18A3,3 0 0,0 15,15A3,3 0 0,0 12,12M12,20A5,5 0 0,1 7,15A5,5 0 0,1 12,10A5,5 0 0,1 17,15A5,5 0 0,1 12,20M12,4A2,2 0 0,1 14,6A2,2 0 0,1 12,8C10.89,8 10,7.1 10,6C10,4.89 10.89,4 12,4M17,2H7C5.89,2 5,2.89 5,4V20A2,2 0 0,0 7,22H17A2,2 0 0,0 19,20V4C19,2.89 18.1,2 17,2Z"
    const val ETOILE = "M12,15.39L8.24,17.66L9.23,13.38L5.91,10.5L10.29,10.13L12,6.09L13.71,10.13L18.09,10.5L14.77,13.38L15.76,17.66M22,9.24L14.81,8.63L12,2L9.19,8.63L2,9.24L7.45,13.97L5.82,21L12,17.27L18.18,21L16.54,13.97L22,9.24Z"
    const val FILE = "M3 16H10V14H3M18 14V10H16V14H12V16H16V20H18V16H22V14M14 6H3V8H14M14 10H3V12H14V10Z"
    const val NOTE = "M5,3C3.89,3 3,3.89 3,5V19C3,20.11 3.89,21 5,21H19C20.11,21 21,20.11 21,19V5C21,3.89 20.11,3 19,3H5M5,5H19V19H5V5M7,7V9H17V7H7M7,11V13H17V11H7M7,15V17H14V15H7Z"
    const val LOUPE = "M9.5,3A6.5,6.5 0 0,1 16,9.5C16,11.11 15.41,12.59 14.44,13.73L14.71,14H15.5L20.5,19L19,20.5L14,15.5V14.71L13.73,14.44C12.59,15.41 11.11,16 9.5,16A6.5,6.5 0 0,1 3,9.5A6.5,6.5 0 0,1 9.5,3M9.5,5C7,5 5,7 5,9.5C5,12 7,14 9.5,14C12,14 14,12 14,9.5C14,7 12,5 9.5,5Z"
    const val POINTS = "M16,12A2,2 0 0,1 18,10A2,2 0 0,1 20,12A2,2 0 0,1 18,14A2,2 0 0,1 16,12M10,12A2,2 0 0,1 12,10A2,2 0 0,1 14,12A2,2 0 0,1 12,14A2,2 0 0,1 10,12M4,12A2,2 0 0,1 6,10A2,2 0 0,1 8,12A2,2 0 0,1 6,14A2,2 0 0,1 4,12Z"
    const val RETOUR = "M15.41,16.58L10.83,12L15.41,7.41L14,6L8,12L14,18L15.41,16.58Z"
    const val SUITE = "M8.59,16.58L13.17,12L8.59,7.41L10,6L16,12L10,18L8.59,16.58Z"
    const val FERMER = "M19,6.41L17.59,5L12,10.59L6.41,5L5,6.41L10.59,12L5,17.59L6.41,19L12,13.41L17.59,19L19,17.59L13.41,12L19,6.41Z"

    fun de(a: AppareilReconnu) = when (a) {
        AppareilReconnu.TELEPHONE -> TELEPHONE
        AppareilReconnu.VOITURE -> VOITURE
        AppareilReconnu.MAISON -> MAISON
    }
}

@Composable
internal fun Picto(trace: String, teinte: Color, taille: Dp, modifier: Modifier = Modifier) {
    val p = remember(trace) { iconPath(trace) }
    Canvas(modifier.size(taille)) {
        if (p != null) scale(size.minDimension / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawPath(p, teinte) }
    }
}

/** La pochette : les initiales sur un dégradé de la palette, la même teinte pour un même artiste. */
@Composable
fun PochetteReconnue(r: Reconnue, taille: Dp = 48.dp) {
    val (a, b) = DEGRADES[VueReconnues.teinte(r, DEGRADES.size)]
    Box(
        Modifier.size(taille).clip(RoundedCornerShape(taille * 0.22f)).background(Brush.linearGradient(listOf(a, b))),
        contentAlignment = Alignment.Center,
    ) {
        Text(VueReconnues.initiales(r), style = st.copy(color = IgorColors.fond, fontSize = (taille.value * 0.38f).sp, fontWeight = FontWeight.Medium), maxLines = 1)
    }
}

/** Le bouton « Deezer ↗ » d'une ligne : le texte seul, ni logo ni couleurs de Deezer. */
@Composable
private fun BoutonDeezer(onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, IgorColors.trait, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp)
            .semantics { contentDescription = "Ouvrir dans Deezer" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Deezer", style = st.copy(fontSize = 13.sp), maxLines = 1)
        Picto(Pictos.OUVRIR, IgorColors.texte, 13.dp, Modifier.padding(start = 4.dp))
    }
}

/**
 * La carte « Reconnues » sous le lecteur (A1, A2, A4) : les 3 derniers morceaux, ou l'état vide. [liste] null : rien de
 * connu encore (ni copie, ni réponse). [nouvelle] : la ligne mise en avant, juste après une reconnaissance faite ici.
 */
@Composable
fun CarteReconnuesVue(
    liste: List<Reconnue>?, maintenant: Long, zone: ZoneId, nouvelle: String? = null, horsLigne: Boolean = false,
    onToutVoir: () -> Unit = {}, onLigne: (Reconnue) -> Unit = {}, onDeezer: (Reconnue) -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IgorColors.carte).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picto(Pictos.NOTE_MUSIQUE, IgorColors.pale, 15.dp)
            Text("Reconnues", style = st.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(start = 6.dp), maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (!liste.isNullOrEmpty()) Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onToutVoir).padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tout voir", style = st.copy(fontSize = 14.sp), maxLines = 1)
                Picto(Pictos.SUITE, IgorColors.texte, 16.dp)
            }
        }
        if (horsLigne) Text("Hors ligne : la dernière liste lue.", style = st.copy(color = IgorColors.ambre, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp), maxLines = 1)
        when {
            liste == null -> Text("…", style = st.copy(color = IgorColors.sourd, fontSize = 14.sp), modifier = Modifier.padding(vertical = 10.dp))
            liste.isEmpty() -> Vide()
            else -> Column(Modifier.padding(top = 8.dp)) {
                liste.take(LIGNES_CARTE).forEachIndexed { i, r ->
                    if (i > 0 && r.id != nouvelle && liste[i - 1].id != nouvelle) Box(Modifier.fillMaxWidth().height(1.dp).background(IgorColors.trait))
                    LigneCarte(r, "${VueReconnues.quand(r.a, maintenant, zone)} · ${r.appareil.nom}", r.id == nouvelle, { onLigne(r) }, { onDeezer(r) })
                }
            }
        }
    }
}

/** Le croquis, décision de l'utilisateur : 3 lignes. */
const val LIGNES_CARTE = 3

@Composable
private fun LigneCarte(r: Reconnue, meta: String, nouvelle: Boolean, onClick: () -> Unit, onDeezer: () -> Unit) {
    val bord = if (nouvelle) Modifier.padding(vertical = 4.dp).drawBehind {
        drawRoundRect(VIOLET_MUSIQUE, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))), cornerRadius = CornerRadius(12.dp.toPx()))
    }.padding(horizontal = 8.dp) else Modifier
    Row(
        Modifier.fillMaxWidth().then(bord).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PochetteReconnue(r, 48.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(r.titre, style = st.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(VueReconnues.artiste(r), style = st.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picto(Pictos.de(r.appareil), IgorColors.sourd, 12.dp)
                Text(meta, style = st.copy(fontSize = 12.sp, color = IgorColors.sourd), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 5.dp).weight(1f, fill = false))
                // « ×2 » à part : jamais coupé, même quand la ligne l'est.
                if (r.fois > 1) Text(" · ×${r.fois}", style = st.copy(fontSize = 12.sp, color = IgorColors.sourd), maxLines = 1)
            }
        }
        BoutonDeezer(onDeezer)
    }
}

/** A4 : rien de reconnu encore. */
@Composable
private fun Vide() {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(34.dp)) {
            val e = size.minDimension * 0.12f
            drawCircle(VIOLET_MUSIQUE, radius = size.minDimension / 2 - e / 2, style = Stroke(e))
            drawCircle(VIOLET_MUSIQUE, radius = size.minDimension * 0.2f)
        }
        Text("Rien de reconnu pour l'instant.", style = st.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(top = 12.dp), textAlign = TextAlign.Center)
        Text("Demandez : « Igor, c'est quoi cette chanson ? »", style = st.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 4.dp), textAlign = TextAlign.Center)
        Text("au téléphone, dans la voiture ou à la maison", style = st.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center)
    }
}

/** Le filtre de la page : tout, ou un appareil. */
private val FILTRES = listOf<Pair<AppareilReconnu?, String>>(null to "Tout", AppareilReconnu.TELEPHONE to "Téléphone", AppareilReconnu.VOITURE to "Voiture", AppareilReconnu.MAISON to "Maison")

/**
 * La page « Tout voir » (A3) : groupée par jour, recherche, filtre téléphone / voiture / maison ; balayer vers la
 * gauche supprime. [suite] : il reste des pages plus anciennes ([onSuite] les demande en bas de la liste).
 */
@Composable
fun PageReconnuesVue(
    jours: List<JourReconnues>?, zone: ZoneId,
    recherche: String?, onRecherche: (String?) -> Unit,
    filtre: AppareilReconnu?, onFiltre: (AppareilReconnu?) -> Unit,
    horsLigne: Boolean = false, probleme: String? = null, suite: Boolean = false,
    onRetour: () -> Unit = {}, onLigne: (Reconnue) -> Unit = {}, onSupprime: (Reconnue) -> Unit = {}, onSuite: () -> Unit = {},
    onMenu: () -> Unit = {}, menu: @Composable () -> Unit = {},
    etat: LazyListState = rememberLazyListState(),
) {
    Column(Modifier.fillMaxSize().background(IgorColors.fond)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Rond(Pictos.RETOUR, "Retour", onRetour)
            if (recherche == null) {
                Text("Reconnues", style = st.copy(fontSize = 22.sp), modifier = Modifier.weight(1f).padding(start = 10.dp), maxLines = 1)
                Rond(Pictos.LOUPE, "Chercher", { onRecherche("") }, fond = false)
            } else {
                Row(
                    Modifier.weight(1f).padding(start = 10.dp).height(42.dp).clip(RoundedCornerShape(21.dp)).background(IgorColors.carte).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Picto(Pictos.LOUPE, IgorColors.pale, 18.dp)
                    Box(Modifier.weight(1f).padding(start = 8.dp)) {
                        if (recherche.isEmpty()) Text("Titre, artiste, album", style = st.copy(color = IgorColors.sourd, fontSize = 15.sp), maxLines = 1)
                        BasicTextField(recherche, { onRecherche(it.take(60)) }, singleLine = true, textStyle = st.copy(fontSize = 15.sp), cursorBrush = SolidColor(IgorColors.texte), modifier = Modifier.fillMaxWidth())
                    }
                }
                Rond(Pictos.FERMER, "Fermer la recherche", { onRecherche(null) }, fond = false)
            }
            Box {
                Rond(Pictos.POINTS, "Plus", onMenu, fond = false)
                menu()
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FILTRES.forEach { (a, nom) ->
                val on = a == filtre
                Row(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) VIOLET_MUSIQUE.copy(alpha = .22f) else IgorColors.carte)
                        .border(1.dp, if (on) VIOLET_MUSIQUE.copy(alpha = .7f) else IgorColors.trait, RoundedCornerShape(18.dp))
                        .clickable(role = Role.Tab) { onFiltre(a) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (a != null) Picto(Pictos.de(a), IgorColors.texte, 15.dp, Modifier.padding(end = 5.dp))
                    Text(nom, style = st.copy(fontSize = 14.sp), maxLines = 1)
                }
            }
        }
        if (horsLigne) Text("Hors ligne : la dernière liste lue.", style = st.copy(color = IgorColors.ambre, fontSize = 13.sp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        if (probleme != null) Text(probleme, style = st.copy(color = IgorColors.ambre, fontSize = 13.sp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        when {
            jours == null -> Text("…", style = st.copy(color = IgorColors.sourd), modifier = Modifier.padding(16.dp))
            jours.isEmpty() -> Text(
                if (!recherche.isNullOrBlank() || filtre != null) "Rien ne correspond." else "Rien de reconnu pour l'instant.",
                style = st.copy(color = IgorColors.pale, fontSize = 15.sp), modifier = Modifier.padding(16.dp),
            )
            else -> LazyColumn(Modifier.fillMaxSize(), state = etat) {
                jours.forEach { j ->
                    item(key = "jour-" + j.titre) {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(j.titre, style = st.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = IgorColors.pale), modifier = Modifier.weight(1f), maxLines = 1)
                            Text(j.compte, style = st.copy(fontSize = 12.sp, color = IgorColors.sourd), maxLines = 1)
                        }
                    }
                    items(j.reconnues, key = { it.id }) { r -> LignePage(r, zone, { onLigne(r) }, { onSupprime(r) }) }
                }
                if (suite) item(key = "suite") {
                    androidx.compose.runtime.LaunchedEffect(jours) { onSuite() }
                    Text("Plus anciens…", style = st.copy(color = IgorColors.sourd, fontSize = 13.sp), modifier = Modifier.padding(16.dp))
                }
                item(key = "fin") { Spacer(Modifier.height(96.dp)) }
            }
        }
    }
}

@Composable
private fun Rond(trace: String, nom: String, onClick: () -> Unit, fond: Boolean = true) {
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(if (fond) IgorColors.carte else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom },
        contentAlignment = Alignment.Center,
    ) { Picto(trace, IgorColors.texte, 22.dp) }
}

/** Une ligne de la page ; balayée vers la gauche au-delà du tiers, elle part (« Annuler » 5 s dans le bandeau). */
@Composable
private fun LignePage(r: Reconnue, zone: ZoneId, onClick: () -> Unit, onSupprime: () -> Unit) {
    val decale = remember(r.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth()) {
        if (decale.value < 0f) Row(
            Modifier.matchParentSize().background(IgorColors.rouge.copy(alpha = .85f)).padding(end = 18.dp),
            horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically,
        ) {
            Picto(Pictos.SUPPRIMER, IgorColors.texte, 18.dp)
            Text("Supprimer", style = st.copy(fontSize = 14.sp), modifier = Modifier.padding(start = 6.dp), maxLines = 1)
        }
        Column(
            Modifier.fillMaxWidth().offset { IntOffset(decale.value.roundToInt(), 0) }.background(IgorColors.fond)
                .pointerInput(r.id) {
                    val largeur = size.width.toFloat()
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (decale.value < -largeur / 3) { decale.animateTo(-largeur); onSupprime() } else decale.animateTo(0f)
                            }
                        },
                        onDragCancel = { scope.launch { decale.animateTo(0f) } },
                    ) { _, d -> scope.launch { decale.snapTo((decale.value + d).coerceIn(-largeur, 0f)) } }
                }
                .clickable(onClick = onClick),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                PochetteReconnue(r, 48.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                    Text(r.titre, style = st.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(VueReconnues.artiste(r), style = st.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Picto(Pictos.de(r.appareil), IgorColors.sourd, 12.dp)
                        Text(VueReconnues.metaPage(r), style = st.copy(fontSize = 12.sp, color = IgorColors.sourd), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 5.dp))
                    }
                }
                Text(VueReconnues.heure(r.a, zone), style = st.copy(fontSize = 14.sp, color = IgorColors.pale), maxLines = 1)
            }
            Box(Modifier.padding(start = 76.dp, end = 16.dp).fillMaxWidth().height(1.dp).background(IgorColors.trait))
        }
    }
}

/**
 * La fiche d'un morceau (commun au croquis) : Deezer, « Jouer à la maison », « Ajouter à mes favoris » et « Mettre dans
 * la file » (demandés à Igor, [onFavori] et [onFile] ; null : pas proposés), la note « Musiques à écouter », supprimer.
 * [lecteurs] : ceux que l'application montre déjà ; aucun, pas de « Jouer » ; un seul, il joue d'un appui ; plusieurs,
 * l'appui déplie le choix ([choix] : déplié d'emblée, pour les captures).
 */
@Composable
fun FicheReconnueVue(
    r: Reconnue, maintenant: Long, zone: ZoneId, lecteurs: List<LecteurMontre>, choix: Boolean = false,
    onDeezer: () -> Unit = {}, onJouer: (LecteurMontre) -> Unit = {}, onNote: () -> Unit = {}, onSupprimer: () -> Unit = {},
    onFavori: (() -> Unit)? = null, onFile: (() -> Unit)? = null,
) {
    var deplie by remember(r.id) { mutableStateOf(choix) }
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(IgorColors.carte)
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.sourd))
        Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            PochetteReconnue(r, 88.dp)
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Text(r.titre, style = st.copy(fontSize = 22.sp, fontWeight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(VueReconnues.artiste(r), style = st.copy(fontSize = 15.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                val d = VueReconnues.details(r)
                if (d.isNotEmpty()) Text(d, style = st.copy(fontSize = 13.sp, color = IgorColors.sourd), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Row(Modifier.padding(top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Picto(Pictos.de(r.appareil), IgorColors.pale, 15.dp)
            Text(VueReconnues.reconnueLe(r, maintenant, zone), style = st.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(start = 8.dp), maxLines = 2)
        }
        Action(Pictos.OUVRIR, "Ouvrir dans Deezer", if (r.deezer == null) "recherche « ${r.titre} »" else null, onClick = onDeezer)
        when (lecteurs.size) {
            0 -> Unit
            1 -> Action(Pictos.ENCEINTE, "Jouer à la maison", lecteurs[0].nom) { onJouer(lecteurs[0]) }
            else -> {
                Action(Pictos.ENCEINTE, "Jouer à la maison", if (deplie) "choisissez l'enceinte" else "${lecteurs.size} enceintes") { deplie = !deplie }
                if (deplie) lecteurs.forEach { l ->
                    Text(
                        l.nom, style = st.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 52.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { onJouer(l) }.padding(horizontal = 12.dp, vertical = 11.dp),
                    )
                }
            }
        }
        onFavori?.let { Action(Pictos.ETOILE, "Ajouter à mes favoris", "demandé à Igor", onClick = it) }
        onFile?.let { Action(Pictos.FILE, "Mettre dans la file", "la musique de la maison, demandé à Igor", onClick = it) }
        Action(Pictos.NOTE, "Ajouter à « ${MusiquesAEcouter.TITRE} »", "une note de l'onglet Notes", onClick = onNote)
        Action(Pictos.SUPPRIMER, "Supprimer", null, IgorColors.rouge, onClick = onSupprimer)
    }
}

@Composable
private fun ColumnScope.Action(trace: String, titre: String, sous: String?, k: Color = IgorColors.texte, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(IgorColors.trait))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(IgorColors.carte2), contentAlignment = Alignment.Center) { Picto(trace, k, 19.dp) }
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            Text(titre, style = st.copy(fontSize = 16.sp, color = k), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sous != null) Text(sous, style = st.copy(fontSize = 13.sp, color = IgorColors.sourd), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Le bandeau en bas : « Morceau supprimé · Annuler », ou un mot. */
@Composable
fun BandeauReconnues(b: Bandeau, onAnnuler: () -> Unit = {}) {
    Row(
        Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)).background(IgorColors.carte2)
            .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(b.texte, style = st.copy(fontSize = 15.sp), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (b.annuler) Text(
            "Annuler", style = st.copy(fontSize = 15.sp, color = VIOLET_MUSIQUE, fontWeight = FontWeight.Medium),
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onAnnuler).padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

/** « Tout effacer ? » : la confirmation, en feuille. [n] : le nombre connu, ou null (la liste a d'autres pages). */
@Composable
fun ConfirmeToutEffacer(n: Int?, onAnnuler: () -> Unit, onEfface: () -> Unit) {
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(IgorColors.carte)
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.sourd))
        Text("Tout effacer ?", style = st.copy(fontSize = 22.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(top = 18.dp))
        val qui = when (n) { null -> "Tous les morceaux reconnus seront supprimés"; 1 -> "Le morceau reconnu sera supprimé"; else -> "Les $n morceaux reconnus seront supprimés" }
        Text("$qui d'Igor. La note « ${MusiquesAEcouter.TITRE} » n'est pas touchée.", style = st.copy(fontSize = 15.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Annuler", style = st.copy(fontSize = 16.sp, textAlign = TextAlign.Center),
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(IgorColors.carte2).clickable(role = Role.Button, onClick = onAnnuler).padding(vertical = 14.dp),
            )
            Text(
                "Tout effacer", style = st.copy(fontSize = 16.sp, textAlign = TextAlign.Center),
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(IgorColors.rouge).clickable(role = Role.Button, onClick = onEfface).padding(vertical = 14.dp),
            )
        }
    }
}
