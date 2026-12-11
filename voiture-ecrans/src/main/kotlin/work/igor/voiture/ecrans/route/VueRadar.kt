package work.igor.voiture.ecrans.route

import work.igor.frise.*

import work.igor.voiture.ecrans.BarreFluide
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.guidage.NiveauRadar
import work.igor.voiture.guidage.PanneauRadar
import work.igor.voiture.guidage.VueRadar

/*
 * Le radar en gros (croquis 68, écran 3 ; igor-drive-card de l'original, n° 38 à 40) : le panneau rond de la limite
 * (« ? » sans limite), ou le triangle de danger pour un feu rouge ou un passage à niveau ; la nature (« Radar fixe »),
 * la distance, la barre qui se remplit en approchant, « 96 km/h · ralentissez de 6 km/h ». Fond ambre à la limite,
 * rouge au-dessus. Sans téléphone : la note « position de l'autoradio, moins précise ». Aucun geste.
 *
 * Montage (assembleur) : tout le milieu (la frise reste dessous), quand `VueMilieu.vue(…).milieu` est
 * `Milieu.Radar` (`CadreRadar(milieu.vue)`).
 */

/** Le radar à venir, sur toute la place donnée ; tout se resserre quand elle manque (la planche du croquis : 360 dp de haut). */
@Composable
fun CadreRadar(vue: VueRadar, modifier: Modifier = Modifier) {
    val k = if (vue.niveau == NiveauRadar.Rouge) Couleurs.rouge else Couleurs.ambre
    val fond = if (vue.niveau == NiveauRadar.Rouge) Color(0xFF200F10) else Color(0xFF211A10)
    val forme = RoundedCornerShape(16.dp)
    BoxWithConstraints(modifier.clip(forme).background(fond).border(2.dp, k, forme)) {
        val e = (maxHeight.value / 360f).coerceIn(0.55f, 1f)
        Texte("radar", 13, Couleurs.texte, FontWeight.Medium, lignes = 1, modifier = Modifier.padding(start = 14.dp, top = 10.dp))
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = (12 * e).dp), verticalArrangement = Arrangement.spacedBy((8 * e).dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Panneau(vue, (128 * e).dp)
                Column(Modifier.padding(start = (26 * e).dp)) {
                    Texte(vue.quoi, (22 * e).toInt(), k, FontWeight.Medium, lignes = 1)
                    val (chiffre, unite) = coupeDistance(vue.distance)
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontSize = (64 * e).sp, fontWeight = FontWeight.Light)) { append(chiffre) }
                            if (unite.isNotEmpty()) withStyle(SpanStyle(color = Couleurs.pale, fontSize = (22 * e).sp)) { append(" $unite") }
                        },
                        maxLines = 1, softWrap = false, style = TextStyle(color = Couleurs.texte, fontFamily = Barlow, lineHeight = (66 * e).sp),
                    )
                }
            }
            // La barre glisse d'une seconde à l'autre (le pilote la donne une fois par seconde) au lieu de sauter.
            BarreFluide(vue.barre.toFloat(), k, Modifier.fillMaxWidth(0.82f).height((14 * e).dp), fond = Color.White.copy(alpha = 0.08f), rayon = 7.dp)
            Text(vue.message, maxLines = 2, style = TextStyle(color = k, fontSize = (24 * e).sp, fontFamily = Barlow, textAlign = TextAlign.Center, lineHeight = (28 * e).sp))
            vue.note?.let { Texte(it, 14, Couleurs.pale, lignes = 1, centre = true) }
        }
    }
}

/** Le panneau : rond de limitation (blanc cerclé de rouge), ou triangle de danger (feu tricolore, train). */
@Composable
private fun Panneau(vue: VueRadar, taille: Dp) {
    when (vue.panneau) {
        PanneauRadar.Limite -> Box(
            Modifier.size(taille).clip(RoundedCornerShape(50)).background(Color(0xFFC8102E)).padding(taille * 0.1f).clip(RoundedCornerShape(50)).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            val t = vue.limite?.toString() ?: "?"
            Text(t, maxLines = 1, style = TextStyle(color = Color(0xFF111111), fontSize = (taille.value * (if (t.length >= 3) 0.32f else 0.4f)).sp, fontWeight = FontWeight.Medium, fontFamily = Barlow))
        }
        PanneauRadar.Feu, PanneauRadar.PassageANiveau -> Box(Modifier.size(taille), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(taille)) {
                val w = size.width
                val tri = Path().apply { moveTo(w / 2, w * 0.08f); lineTo(w * 0.96f, w * 0.88f); lineTo(w * 0.04f, w * 0.88f); close() }
                drawPath(tri, Color.White)
                drawPath(tri, Color(0xFFC8102E), style = Stroke(w * 0.08f, join = StrokeJoin.Round))
                if (vue.panneau == PanneauRadar.Feu) {
                    // Le feu tricolore : un boîtier noir, trois feux.
                    val bw = w * 0.16f
                    val bh = w * 0.4f
                    val x = w / 2 - bw / 2
                    val y = w * 0.38f
                    drawRoundRect(Color(0xFF111111), Offset(x, y), Size(bw, bh), CornerRadius(bw * 0.25f))
                    listOf(Color(0xFFE0372F), Color(0xFFE2A94A), Color(0xFF5CC28F)).forEachIndexed { i, c ->
                        drawCircle(c, bw * 0.3f, Offset(w / 2, y + bh * (0.18f + 0.32f * i)))
                    }
                }
            }
            if (vue.panneau == PanneauRadar.PassageANiveau) PictoRoute("train", Color(0xFF111111), taille * 0.36f, Modifier.padding(top = taille * 0.2f))
        }
    }
}
