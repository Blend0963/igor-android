package work.igor.explorer.ecrans.sport.appli

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.PlaceCasier
import work.igor.commun.sport.Silhouette

/* ----- La silhouette du casier (croquis 148, planche E, écran ouvert) : le personnage porte votre matériel ----- */

private fun teinteDe(p: PlaceCasier) = when (p) {
    PlaceCasier.TETE, PlaceCasier.MONTRE -> TeintesAppli.or
    PlaceCasier.HAUT, PlaceCasier.SAC -> TeintesAppli.menthe
    PlaceCasier.BATONS -> TeintesAppli.glace
    PlaceCasier.MAINS, PlaceCasier.BAS -> TeintesAppli.rose
    else -> TeintesAppli.orange
}

/** Où se pose l'étiquette de chaque place, en fraction de la hauteur, et de quel côté (vrai : à gauche). */
private val POSES = mapOf(
    PlaceCasier.TETE to (0.08f to true), PlaceCasier.HAUT to (0.28f to true), PlaceCasier.MONTRE to (0.46f to true),
    PlaceCasier.BAS to (0.64f to true), PlaceCasier.PIEDS to (0.86f to true),
    PlaceCasier.SAC to (0.28f to false), PlaceCasier.MAINS to (0.46f to false), PlaceCasier.BATONS to (0.64f to false),
)

@Composable
internal fun SilhouetteCasier(s: Silhouette, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(440.dp)) {
            val h = maxHeight
            Canvas(Modifier.fillMaxWidth().height(h)) { personnage(s) }
            for ((p, pose) in POSES) {
                val porte = s.porte[p] != null
                val c = if (porte) teinteDe(p) else TeintesAppli.trait
                Box(Modifier.align(if (pose.second) Alignment.TopStart else Alignment.TopEnd).offset(y = h * pose.first - 26.dp)
                    .width(72.dp).height(52.dp).clip(RoundedCornerShape(12.dp)).background(TeintesAppli.panneau)
                    .border(1.5.dp, c, RoundedCornerShape(12.dp)).padding(4.dp), contentAlignment = Alignment.Center) {
                    TexteSport(s.etiquette(p), if (porte) TeintesAppli.texte else TeintesAppli.sourd, 11.sp, lignes = 2)
                }
            }
        }
        TexteSport(if (s.portes > 0) "PRÊT POUR LA SORTIE" else "LE PERSONNAGE ATTEND", TeintesAppli.or, 20.sp, Modifier.padding(top = 8.dp))
        TexteCourant(s.phrase, TeintesAppli.pale, 13.sp, Modifier.padding(top = 2.dp))
    }
}

/** Le personnage, dessiné au centre : le corps en trait, chaque place portée prend sa couleur. */
private fun DrawScope.personnage(s: Silhouette) {
    val cx = size.width / 2
    val u = size.height / 22f
    val corps = TeintesAppli.panneau2
    val trait = Stroke(width = 2.dp.toPx())
    val bord = TeintesAppli.trait
    fun porte(p: PlaceCasier) = s.porte[p] != null
    // tête
    drawCircle(corps, u * 1.4f, Offset(cx, u * 2.2f))
    drawCircle(bord, u * 1.4f, Offset(cx, u * 2.2f), style = trait)
    if (porte(PlaceCasier.TETE)) drawArc(teinteDe(PlaceCasier.TETE), 200f, 140f, false, Offset(cx - u * 1.5f, u * 0.6f), Size(u * 3f, u * 3f), style = Stroke(u * 0.4f))
    // sac (derrière le buste)
    if (porte(PlaceCasier.SAC)) drawRoundRect(teinteDe(PlaceCasier.SAC).copy(alpha = 0.35f), Offset(cx - u * 2.3f, u * 4.3f), Size(u * 4.6f, u * 5.4f), CornerRadius(u))
    // buste et bras
    val buste = if (porte(PlaceCasier.HAUT)) teinteDe(PlaceCasier.HAUT) else corps
    drawRoundRect(buste, Offset(cx - u * 1.8f, u * 4f), Size(u * 3.6f, u * 6.4f), CornerRadius(u * 0.8f))
    drawRoundRect(bord, Offset(cx - u * 1.8f, u * 4f), Size(u * 3.6f, u * 6.4f), CornerRadius(u * 0.8f), style = trait)
    for (sg in listOf(-1f, 1f)) {
        drawLine(corps, Offset(cx + sg * u * 2.1f, u * 4.4f), Offset(cx + sg * u * 3.2f, u * 10f), strokeWidth = u * 0.9f)
        if (porte(PlaceCasier.MAINS)) drawCircle(teinteDe(PlaceCasier.MAINS), u * 0.5f, Offset(cx + sg * u * 3.2f, u * 10.4f))
    }
    if (porte(PlaceCasier.MONTRE)) drawCircle(teinteDe(PlaceCasier.MONTRE), u * 0.45f, Offset(cx - u * 3.05f, u * 9.3f))
    if (porte(PlaceCasier.BATONS)) for (sg in listOf(-1f, 1f))
        drawLine(teinteDe(PlaceCasier.BATONS), Offset(cx + sg * u * 3.4f, u * 9.6f), Offset(cx + sg * u * 4.2f, u * 19.5f), strokeWidth = u * 0.22f)
    // jambes
    val jambe = if (porte(PlaceCasier.BAS)) teinteDe(PlaceCasier.BAS) else corps
    for (sg in listOf(-1f, 1f)) drawRoundRect(jambe, Offset(cx + (if (sg < 0) -u * 1.7f else u * 0.2f), u * 10.6f), Size(u * 1.5f, u * 8.6f), CornerRadius(u * 0.5f))
    // pieds
    val pied = if (porte(PlaceCasier.PIEDS)) teinteDe(PlaceCasier.PIEDS) else bord
    for (sg in listOf(-1f, 1f)) drawRoundRect(pied, Offset(cx + (if (sg < 0) -u * 2.2f else u * 0.2f), u * 19.2f), Size(u * 2f, u * 0.8f), CornerRadius(u * 0.3f))
    // le socle
    drawOval(TeintesAppli.feu.copy(alpha = 0.25f), Offset(cx - u * 4f, u * 19.9f), Size(u * 8f, u * 1.4f))
}

