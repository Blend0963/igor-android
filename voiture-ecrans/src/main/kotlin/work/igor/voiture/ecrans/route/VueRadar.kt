package work.igor.voiture.ecrans.route

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import work.igor.frise.*
import work.igor.frise.PictoRoute
import work.igor.voiture.ecrans.Fluidite
import work.igor.voiture.ecrans.Jauge
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.Pan
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.lettres
import work.igor.voiture.guidage.NiveauRadar
import work.igor.voiture.guidage.PanneauRadar
import work.igor.voiture.guidage.VueRadar

/*
 * Le radar en gros, au milieu de l'écran Route (la frise reste dessous) : le panneau rond de la limite (« ? » sans limite),
 * ou le triangle de danger pour un feu rouge ou un passage à niveau. Sans téléphone : la note « position de l'autoradio,
 * moins précise ». Aucun geste.
 */

/**
 * Le radar à venir (croquis 201) : le grand panneau dans son disque, la nature, la distance, la jauge qui se remplit et ce
 * qu'il y a à faire. Rouge au-dessus de la limite, ambre sinon.
 */
@Composable
fun CadreRadar(vue: VueRadar, modifier: Modifier = Modifier) {
    val rouge = vue.niveau == NiveauRadar.Rouge
    val k = if (rouge) Tons.rougeMot else Tons.or
    Row(modifier, Arrangement.spacedBy(42.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Box(Modifier.size(236.dp).bosse(118.dp), Alignment.Center) { Panneau(vue, 192.dp) }
        // La colonne garde la largeur de la jauge : le panneau reste à sa place, quel que soit le message.
        Column(Modifier.width(250.dp)) {
            Mot(vue.quoi, 22f, k, FontWeight.Medium)
            val (chiffre, unite) = coupeDistance(vue.distance)
            Nombre(chiffre, 82, unite, interligne = 1.05f, tailleUnite = 26f)
            // La barre glisse d'une seconde à l'autre (le pilote la donne une fois par seconde) au lieu de sauter.
            Jauge(vue.barre.toFloat(), if (rouge) Tons.rouge else Tons.or, Modifier.padding(top = 10.dp, bottom = 12.dp).width(250.dp), Fluidite.SUIVI_MS)
            // Ce qui commande, dans la couleur de l'alerte.
            val (dit, fais) = phraseRadar(vue.message)
            Text(buildAnnotatedString {
                append(dit)
                if (fais.isNotEmpty()) { append(" : "); withStyle(SpanStyle(color = k, fontWeight = FontWeight.Medium)) { append(fais) } }
            }, Modifier.wrapContentWidth(Alignment.Start, unbounded = true).widthIn(max = 280.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = lettres(20f))
            vue.note?.let { Mot(it, 15f, Tons.gris, modifier = Modifier.padding(top = 4.dp).wrapContentWidth(Alignment.Start, unbounded = true).widthIn(max = 280.dp), lignes = 2) }
        }
    }
}

/** Le panneau : rond de limitation (blanc cerclé de rouge), ou triangle de danger (feu tricolore, train). */
@Composable
private fun Panneau(vue: VueRadar, taille: Dp) {
    when (vue.panneau) {
        PanneauRadar.Limite -> Pan(vue.limite?.toString() ?: "?", taille, 22.dp, 84f, creuse = true)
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

/** « 96 km/h · ralentissez de 6 km/h » se lit « Vous roulez à 96 : 6 de trop » ; un autre message reste tel quel. */
internal fun phraseRadar(m: String): Pair<String, String> {
    val v = Regex("""^(\d+) km/h · (.+)$""").find(m) ?: return m to ""
    val trop = Regex("""^ralentissez de (\d+) km/h$""").find(v.groupValues[2])
    return "Vous roulez à ${v.groupValues[1]}" to (trop?.let { "${it.groupValues[1]} de trop" } ?: v.groupValues[2])
}
