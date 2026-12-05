package work.igor.voiture.ecrans.parler

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Oeil
import work.igor.voiture.ecrans.Picto
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import kotlin.math.cos
import kotlin.math.sin

/*
 * Croquis 68, écran 7 : « Parler à Igor » sur l'autoradio, la voix seule (aucun clavier). Animation A (décision du
 * 5 décembre) : l'œil au centre, une couronne de traits qui suit le niveau du micro ; un arc tourne pendant la
 * réflexion ; à la réponse, l'œil se range à gauche et la phrase s'écrit en très grand. De C, l'avertissement : quand
 * la voix reste sous le seuil plus d'une seconde, la couronne passe à l'ambre et « Je vous entends mal : parlez plus
 * fort » s'affiche. « Arrêter » (72) toujours au même endroit. Mouvements réduits : la couronne ne fait que changer
 * d'intensité, l'arc ne tourne pas.
 */

/** Ce que l'écran montre ; l'hôte le fait avancer (micro, envoi au site, réponse). */
sealed interface EtatParler {
    /** [phrase] : ce qui a été compris jusqu'ici, s'il y a lieu (sinon rien). */
    data class Ecoute(val micro: LectureMicro, val phrase: String? = null) : EtatParler
    data class Reflechit(val texte: String = "") : EtatParler
    /** [ouiNon] : Igor attend « oui » ou « non » (l'hôte réécoute aussitôt). */
    data class Repond(val texte: String, val ouiNon: Boolean = false) : EtatParler
    /** Rien entendu, site injoignable… : dit sans bloquer. */
    data class Echec(val texte: String) : EtatParler
}

/** Ce que l'écran dit sous la phrase quand la voix est trop faible (croquis, animation C). */
const val PARLEZ_PLUS_FORT = "Je vous entends mal : parlez plus fort"

/** Le mot de l'état, dans la puce en haut. */
internal fun motEtat(e: EtatParler): String = when (e) {
    is EtatParler.Ecoute -> "écoute"
    is EtatParler.Reflechit -> "réfléchit"
    is EtatParler.Repond -> "répond"
    is EtatParler.Echec -> "pas compris"
}

/**
 * L'écran entier de la voix. [heure] : « 17:54 » ; [onArreter] : l'écoute s'arrête, rien n'est envoyé, l'écran se
 * ferme ; [mouvementsReduits] : le réglage d'accessibilité d'Android (l'hôte le lit).
 */
@Composable
fun EcranParler(etat: EtatParler, heure: String, onArreter: () -> Unit, mouvementsReduits: Boolean = false, modifier: Modifier = Modifier) {
    val faible = (etat as? EtatParler.Ecoute)?.micro?.faible == true
    Box(
        modifier.fillMaxSize().background(Couleurs.fond)
            .background(Brush.radialGradient(listOf(Couleurs.rouge.copy(alpha = 0.10f), Color.Transparent), radius = 900f)),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Oeil(20.dp)
            Texte("Parler à Igor", 17, modifier = Modifier.padding(start = 9.dp), lignes = 1)
            Box(Modifier.padding(start = 12.dp).clip(RoundedCornerShape(9.dp)).background(Couleurs.carte2).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Texte(motEtat(etat), 14, if (faible) Couleurs.ambre else Couleurs.pale, lignes = 1)
            }
            Spacer(Modifier.weight(1f))
            Texte(heure, 26, poids = FontWeight.Light, lignes = 1)
        }
        when (etat) {
            is EtatParler.Ecoute -> Ecoute(etat, mouvementsReduits)
            is EtatParler.Reflechit -> Reflechit(etat, mouvementsReduits)
            is EtatParler.Repond -> Reponse(etat.texte, if (etat.ouiNon) "dites « oui » ou « non »" else "", Couleurs.texte)
            is EtatParler.Echec -> Reponse(etat.texte, "touchez « Parler à Igor » pour recommencer", Couleurs.ambre)
        }
        Box(Modifier.fillMaxSize().padding(22.dp), contentAlignment = Alignment.BottomEnd) {
            val forme = RoundedCornerShape(14.dp)
            Row(
                Modifier.height(72.dp).width(150.dp).clip(forme).background(Couleurs.teinte(Couleurs.rouge, 0.10f)).border(1.5.dp, Couleurs.rouge.copy(alpha = 0.65f), forme)
                    .cible("Arrêter", onClick = onArreter),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Picto(Icone.Fermer, Couleurs.rouge, 22.dp, Modifier.padding(end = 8.dp))
                Texte("Arrêter", 19, Couleurs.rouge, lignes = 1)
            }
        }
    }
}

@Composable
private fun Ecoute(e: EtatParler.Ecoute, reduits: Boolean) {
    val m = e.micro
    val k = if (m.faible) Couleurs.ambre else Couleurs.rouge
    Column(Modifier.fillMaxSize().padding(top = 62.dp, bottom = 22.dp, start = 180.dp, end = 180.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Couronne(m, k, reduits, Modifier.size(300.dp))
            Oeil(118.dp)
        }
        when {
            m.faible -> {
                Texte(PARLEZ_PLUS_FORT, 26, Couleurs.ambre, lignes = 1, centre = true)
                Texte("ou approchez-vous du micro de l'autoradio", 15, Couleurs.pale, lignes = 1, centre = true)
            }
            !e.phrase.isNullOrBlank() -> Texte("« ${e.phrase} »", 24, lignes = 2, centre = true)
            else -> Texte("Je vous écoute…", 24, Couleurs.pale, lignes = 1, centre = true)
        }
        BarreMicro(m, Modifier.padding(top = 14.dp))
    }
}

/** La couronne : 60 traits autour de l'œil, leur longueur suit le niveau (et bouge un peu à chaque lecture). */
@Composable
private fun Couronne(m: LectureMicro, k: Color, reduits: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r0 = size.minDimension * 0.25f
        val longueurMax = size.minDimension * 0.22f
        val n = 60
        for (i in 0 until n) {
            val angle = (i.toDouble() / n * 2 * Math.PI).toFloat()
            val (long, alpha) = if (reduits) {
                longueurMax * 0.45f to (0.25f + 0.75f * m.niveau)
            } else {
                val bouge = 0.65f + 0.35f * sin(m.tick * 1.3f + i * 2.17f) * cos(i * 0.9f + m.tick * 0.4f)
                (longueurMax * (0.12f + 0.88f * m.niveau * bouge)).coerceAtLeast(longueurMax * 0.1f) to 1f
            }
            val dx = cos(angle); val dy = sin(angle)
            drawLine(k.copy(alpha = alpha), Offset(c.x + dx * r0, c.y + dy * r0), Offset(c.x + dx * (r0 + long), c.y + dy * (r0 + long)), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/** La petite barre « micro » : le niveau, le trait du seuil, et ce qu'il en est. */
@Composable
internal fun BarreMicro(m: LectureMicro, modifier: Modifier = Modifier) {
    val (mot, k) = when {
        m.faible -> "trop faible" to Couleurs.ambre
        m.niveau >= m.seuil && m.niveau > 0f -> "bon niveau" to Couleurs.vert
        else -> "" to Couleurs.pale
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Texte("micro", 14, Couleurs.pale, lignes = 1)
        Canvas(Modifier.padding(horizontal = 10.dp).width(240.dp).height(14.dp)) {
            val h = size.height
            drawRoundRect(Couleurs.trait, size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
            val w = size.width * m.niveau.coerceIn(0f, 1f)
            if (w > 0f) drawRoundRect(if (m.faible) Couleurs.ambre else if (m.niveau >= m.seuil) Couleurs.vert else Couleurs.pale, size = Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
            val x = size.width * m.seuil.coerceIn(0f, 1f)
            drawLine(Couleurs.texte, Offset(x, -3f), Offset(x, h + 3f), strokeWidth = 2.dp.toPx())
        }
        Texte(mot, 14, k, lignes = 1, modifier = Modifier.width(90.dp))
    }
}

@Composable
private fun Reflechit(e: EtatParler.Reflechit, reduits: Boolean) {
    val angle = if (reduits) 300f else {
        val t = rememberInfiniteTransition(label = "réflexion")
        t.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "arc").value
    }
    Column(Modifier.fillMaxSize().padding(top = 62.dp, bottom = 22.dp, start = 180.dp, end = 180.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(210.dp)) {
                val e2 = 5.dp.toPx()
                drawCircle(Couleurs.trait, radius = size.minDimension / 2 - e2, style = Stroke(e2))
                drawArc(Couleurs.rouge, angle, 70f, false, Offset(e2, e2), Size(size.width - 2 * e2, size.height - 2 * e2), style = Stroke(e2, cap = StrokeCap.Round))
            }
            Oeil(118.dp)
        }
        Texte(e.texte.ifBlank { "Je réfléchis…" }, 24, Couleurs.pale, lignes = 2, centre = true, modifier = Modifier.padding(bottom = 40.dp))
    }
}

@Composable
private fun Reponse(texte: String, sous: String, k: Color) {
    Row(Modifier.fillMaxSize().padding(top = 80.dp, bottom = 110.dp, start = 40.dp, end = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Oeil(110.dp)
        Column(Modifier.padding(start = 34.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            Texte(texte, 34, k, FontWeight.Light, lignes = 5)
            if (sous.isNotEmpty()) Texte(sous, 17, Couleurs.pale, modifier = Modifier.padding(top = 18.dp), lignes = 1)
        }
    }
}
