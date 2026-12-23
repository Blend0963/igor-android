package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.guidage.BoutTrajet
import work.igor.commun.explorer.guidage.DepartTrajet
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.chercheBout
import work.igor.explorer.ecrans.etat.choisisBout
import work.igor.explorer.ecrans.etat.ecrit
import work.igor.theme.verre

/** Le bleu de « Votre position » (croquis 180), et du départ choisi quand on y est. */
private val BleuPosition = Color(0xFF62B6EE)

/** Ce que l'en-tête prend en haut de l'écran : 14 de marge, ses deux lignes, et l'air dessous. */
internal val PLACE_EN_TETE_TRAJET = 126.dp

/**
 * L'en-tête des itinéraires (croquis 180) : le départ et l'arrivée, deux lignes que l'on touche, et le bouton qui les
 * échange. Pendant qu'un bout se choisit, sa ligne devient la saisie.
 */
@Composable
fun EnTeteItineraires(etat: ExplorerEtat, modifier: Modifier = Modifier) {
    val it = etat.itineraires
    val d by it.destination.collectAsState()
    val depart by it.depart.collectAsState()
    val ici by etat.carte.position.collectAsState()
    val ouvert by etat.panneaux.ouvert.collectAsState()
    val bout by it.bout.collectAsState()
    val saisie = bout.takeIf { ouvert == Panneau.BOUT }
    val place = DepartTrajet.place(depart?.position, ici?.point)
    Box(modifier.fillMaxWidth().verreCarte(RoundedCornerShape(24.dp)).padding(start = 14.dp, end = 8.dp, top = 5.dp, bottom = 5.dp)) {
        Column {
            LigneBout(etat, BoutTrajet.DEPART, depart?.nom ?: DepartTrajet.VOTRE_POSITION, if (saisie != BoutTrajet.DEPART && DepartTrajet.peutPartir(place)) BleuPosition else Couleurs.texte, false, saisie)
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.11f)))
            LigneBout(etat, BoutTrajet.ARRIVEE, d?.nom ?: "", Couleurs.rouge, true, saisie)
        }
        val possible = depart != null || ici != null
        // 38 dp dessinés (croquis), 48 dp sous le doigt.
        Box(Modifier.align(Alignment.CenterEnd).size(48.dp).clip(CircleShape).clickable(enabled = possible, role = Role.Button) { it.inverse() }
            .semantics { contentDescription = "Inverser le départ et l'arrivée" }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(38.dp).verre(19.dp), contentAlignment = Alignment.Center) { Fleches(if (possible) Couleurs.texte else Couleurs.sourd) }
        }
    }
}

/** Les deux flèches, haut et bas, au trait. */
@Composable
private fun Fleches(k: Color) = Canvas(Modifier.size(18.dp)) {
    val u = size.width / 18; val e = 1.8f * u
    fun trait(x0: Float, y0: Float, x1: Float, y1: Float) = drawLine(k, Offset(x0 * u, y0 * u), Offset(x1 * u, y1 * u), e, StrokeCap.Round)
    trait(5.5f, 2.5f, 5.5f, 15f); trait(2.5f, 5.5f, 5.5f, 2.5f); trait(8.5f, 5.5f, 5.5f, 2.5f)
    trait(12.5f, 3f, 12.5f, 15.5f); trait(9.5f, 12.5f, 12.5f, 15.5f); trait(15.5f, 12.5f, 12.5f, 15.5f)
}

@Composable
private fun LigneBout(etat: ExplorerEtat, b: BoutTrajet, nom: String, k: Color, plein: Boolean, saisie: BoutTrajet?) {
    val ecriture = saisie == b
    val action = if (b == BoutTrajet.DEPART) "Changer le départ" else "Changer l'arrivée"
    Row(Modifier.fillMaxWidth().padding(end = 50.dp).then(if (ecriture) Modifier else Modifier.clickable(onClickLabel = action, role = Role.Button) { etat.choisisBout(b) })
        .height(46.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(11.dp).clip(CircleShape).then(if (plein) Modifier.background(k) else Modifier).border(3.dp, k, CircleShape))
        Spacer(Modifier.width(12.dp))
        if (!ecriture) Texte(nom, Couleurs.texte, 16.sp, Modifier.weight(1f), FontWeight.Medium, lignes = 1)
        else {
            val texte by etat.recherche.texte.collectAsState()
            val surCarte by etat.itineraires.boutSurCarte.collectAsState()
            val focus = remember { FocusRequester() }
            LaunchedEffect(b) { runCatching { focus.requestFocus() } }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (texte.isEmpty()) Texte(if (surCarte) "Appui long sur la carte" else if (b == BoutTrajet.DEPART) "D'où partez-vous ?" else "Où allez-vous ?", Couleurs.pale, 16.sp, lignes = 1)
                if (!surCarte) BasicTextField(texte, etat::ecrit, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = action }, singleLine = true,
                    textStyle = TextStyle(fontFamily = Barlow, color = Couleurs.texte, fontSize = 16.sp, fontWeight = FontWeight.Medium), cursorBrush = SolidColor(Couleurs.rouge),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { etat.chercheBout() }))
            }
        }
    }
}
