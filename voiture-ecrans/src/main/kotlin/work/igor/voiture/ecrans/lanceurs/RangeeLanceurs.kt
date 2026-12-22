package work.igor.voiture.ecrans.lanceurs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import work.igor.voiture.ecrans.verreBouton
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.GenreApplication
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Oeil
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.ecrans.icone
import work.igor.voiture.ecrans.route.PictoTrace
import work.igor.voiture.ecrans.route.TracesRoute

/** Le pictogramme d'un lanceur : celui de son genre (jamais un logo), ou celui de l'écran d'Igor. */
internal fun traceLanceur(v: LanceurVu): String = v.picto?.trace ?: when (val l = v.lanceur) {
    is Lanceur.Application -> icone(v.genre ?: GenreApplication.Autre).trace
    is Lanceur.Ecran -> when (l.ecran) {
        EcranLanceur.Telephone -> Icone.Telephone.trace
        EcranLanceur.Chercher -> TracesRoute.CHERCHER
        EcranLanceur.Stations -> TracesRoute.POMPE
        EcranLanceur.Telemetrie -> Icone.Jauge.trace
        EcranLanceur.Diagnostic -> Icone.Moteur.trace
        EcranLanceur.Carnet -> Icone.Journal.trace
        EcranLanceur.Reglages -> Icone.Reglages.trace
    }
}

/**
 * La rangée des lanceurs en bas de l'écran Route : « Parler à Igor », les lanceurs visibles
 * ([BarreLanceurs.visibles]), « Plus ». Moins de six lanceurs : les tuiles s'élargissent. [parlerActif] : faux hors
 * ligne (« Parler à Igor » grisé, croquis 68 écran 9).
 */
@Composable
fun RangeeLanceurs(
    lanceurs: List<LanceurVu>, onLanceur: (Lanceur) -> Unit, onParler: () -> Unit, onPlus: () -> Unit,
    parlerActif: Boolean = true, modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val m = Modifier.weight(1f).fillMaxHeight()
        // Croquis 170 : « Arrêté » ou « Annulé » y reste 1,5 s quand la zone de la voix y rentre.
        TuileLanceur(work.igor.voiture.ecrans.LocalMotParler.current ?: "Parler à Igor", null, m, actif = parlerActif, oeil = true, onClick = onParler)
        for (v in lanceurs.take(BarreLanceurs.PLACES)) TuileLanceur(v.nom, traceLanceur(v), m) { onLanceur(v.lanceur) }
        TuileLanceur("Plus", Icone.Plus.trace, m, onClick = onPlus)
    }
}

/**
 * Une tuile de lanceur, pictogramme au-dessus du nom. [choisie] : liserée cyan (réglage) ; [vide] : une place libre,
 * en pointillés ; [detail] : un mot dessous (« fixe »).
 */
@Composable
internal fun TuileLanceur(
    nom: String, trace: String?, modifier: Modifier, actif: Boolean = true, oeil: Boolean = false, choisie: Boolean = false,
    vide: Boolean = false, detail: String = "", onClick: (() -> Unit)? = null,
) {
    val forme = RoundedCornerShape(16.dp)
    // « Parler à Igor » : le seul bouton rouge de l'écran (croquis 172, planche C), l'œil et le mot en blanc.
    val rouge = oeil && actif
    var m = modifier.clip(forme)
    m = when {
        vide -> m.drawBehind {
            drawRoundRect(if (choisie) Couleurs.cyan else Couleurs.sourd, cornerRadius = CornerRadius(16.dp.toPx()),
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
        }
        choisie -> m.background(Couleurs.teinte(Couleurs.cyan, 0.2f)).border(1.5.dp, Couleurs.cyan.copy(alpha = 0.8f), forme)
        rouge -> m.background(Brush.verticalGradient(ROUGE_IGOR)).drawBehind {
            drawRect(Color.White.copy(alpha = 0.3f), topLeft = Offset(16.dp.toPx(), 0f), size = Size(size.width - 32.dp.toPx(), 1.dp.toPx()))
        }
        else -> m.verreBouton(16.dp)
    }
    if (onClick != null) m = m.cible(nom, actif, onClick)
    val couleurNom: Color = if (!actif) Couleurs.sourd else if (vide) Couleurs.sourd else if (rouge) Color.White else Couleurs.texte
    Column(m.padding(horizontal = 4.dp, vertical = 6.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            oeil -> if (actif) Oeil(26.dp, couleur = Color.White) else OeilEteint()
            trace != null -> PictoTrace(trace, if (!actif) Couleurs.sourd else if (choisie) Couleurs.cyan else Couleurs.pale, 25.dp)
        }
        Spacer(Modifier.height(5.dp))
        Text(nom, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = work.igor.voiture.ecrans.styleTexte(14, couleurNom, FontWeight.Medium, centre = true).copy(fontSize = 14.5.sp))
        if (detail.isNotEmpty()) Texte(detail, 12, Couleurs.sourd, lignes = 1, centre = true)
    }
}

/** Le rouge du bouton d'Igor (« .c-l.ig » du croquis 172). */
internal val ROUGE_IGOR = listOf(Color(0xFFEF4049), Color(0xFFD42630))

/** L'œil grisé (hors ligne). */
@Composable
private fun OeilEteint() {
    Canvas(Modifier.padding(0.dp).height(26.dp).fillMaxWidth(0.3f)) {
        val s = size.minDimension
        val c = center
        drawCircle(Couleurs.sourd, radius = s * 105f / 256f, center = c, style = Stroke(s * 36f / 256f))
        drawCircle(Couleurs.sourd, radius = s * 46f / 256f, center = c)
    }
}
