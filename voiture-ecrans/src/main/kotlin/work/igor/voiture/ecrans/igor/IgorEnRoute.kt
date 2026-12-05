package work.igor.voiture.ecrans.igor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Oeil
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.igor.ActionIgor
import work.igor.voiture.igor.Forme
import work.igor.voiture.igor.MessageIgor
import work.igor.voiture.igor.SortieIgor
import work.igor.voiture.igor.Ton
import work.igor.voiture.igor.Urgence

/*
 * Croquis 69 : les trois formes d'Igor qui prend la parole seul. La couleur du message dit son urgence (information
 * en bleu, conseil en ambre, alerte en rouge) ; l'œil reste rouge ; le vert reste aux bonnes valeurs et le cyan au
 * guidage, comme au croquis 68.
 */

/** La couleur d'une urgence. */
fun couleurIgor(u: Urgence): Color = when (u) { Urgence.Info -> Couleurs.bleu; Urgence.Conseil -> Couleurs.ambre; Urgence.Alerte -> Couleurs.rouge }

private fun couleurTon(t: Ton): Color = when (t) {
    Ton.Bon -> Couleurs.vert; Ton.Info -> Couleurs.bleu; Ton.Conseil -> Couleurs.ambre; Ton.Alerte -> Couleurs.rouge
    Ton.Conduite -> Couleurs.cyan; Ton.Neutre -> Couleurs.pale
}

private fun pictoUrgence(u: Urgence): TraceIgor = when (u) { Urgence.Info -> TraceIgor.Info; Urgence.Conseil -> TraceIgor.Conseil; Urgence.Alerte -> TraceIgor.Alerte }

/** Le bandeau a quelque chose d'Igor à montrer à la place des onglets : une bulle, ou « Igor parle ». */
fun SortieIgor.occupeBandeau(): Boolean = bulle != null || parle

/** Le fond du bandeau : rougi pendant la voix d'une alerte (dégradé vers le fond, comme au croquis). */
fun Modifier.fondBandeauIgor(rougi: Boolean): Modifier =
    if (!rougi) this else background(Brush.horizontalGradient(0f to Color(0xFF3A1513), 0.55f to Color(0xFF1B1211), 1f to Couleurs.fond))

/**
 * L'œil du bandeau : l'œil d'Igor, avec le point de couleur d'un message non lu ; quand Igor parle, deux anneaux
 * autour. [onTouche] : l'œil touché rend le dernier message non lu ([work.igor.voiture.igor.IgorRoute.toucheOeil]).
 */
@Composable
fun OeilIgor(s: SortieIgor, taille: Dp = 26.dp, onTouche: (() -> Unit)? = null) {
    var m: Modifier = Modifier
    if (onTouche != null && s.pointNonLu != null) m = m.cible("Message d'Igor non lu", onClick = onTouche)
    Box(m, contentAlignment = Alignment.Center) {
        if (s.parle) {
            Canvas(Modifier.size(taille * 1.7f)) {
                val r = size.minDimension / 2
                drawCircle(Couleurs.rouge.copy(alpha = 0.25f), radius = r * 0.98f, style = Stroke(r * 0.06f))
                drawCircle(Couleurs.rouge.copy(alpha = 0.5f), radius = r * 0.8f, style = Stroke(r * 0.06f))
            }
        }
        Box {
            Oeil(taille)
            val p = s.pointNonLu
            if (p != null && !s.parle) Box(
                Modifier.align(Alignment.TopEnd).padding(0.dp).size(11.dp).clip(CircleShape).background(Couleurs.fond).padding(2.dp).clip(CircleShape).background(couleurIgor(p)),
            )
        }
    }
}

/**
 * Le milieu du bandeau quand [SortieIgor.occupeBandeau] : la bulle qui sort de l'œil (une ligne, 8 s, sans son ;
 * touchée, elle s'ouvre en encart), ou « Igor parle » et les sous-titres s'ils sont réglés.
 */
@Composable
fun BandeauIgor(s: SortieIgor, modifier: Modifier = Modifier, onToucheBulle: () -> Unit) {
    val b = s.bulle
    if (s.parle) {
        Row(modifier.padding(start = 6.dp).height(CIBLE), verticalAlignment = Alignment.CenterVertically) {
            Texte("Igor parle", 15, Couleurs.rouge, FontWeight.Medium, lignes = 1)
            s.sousTitre?.let { Texte(it, 15, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 10.dp).widthIn(max = 520.dp)) }
        }
    } else if (b != null) {
        Box(modifier.height(CIBLE).cible("Ouvrir le message d'Igor", onClick = onToucheBulle), contentAlignment = Alignment.CenterStart) {
            Bulle(b)
        }
    }
}

@Composable
private fun Bulle(m: MessageIgor) {
    val k = couleurIgor(m.urgence)
    val forme = RoundedCornerShape(20.dp)
    Row(
        Modifier.padding(start = 14.dp).widthIn(max = 640.dp).height(40.dp)
            .drawBehind {
                // La pointe vers l'œil.
                val h = size.height / 2
                val p = Path().apply { moveTo(-8.dp.toPx(), h); lineTo(1.dp.toPx(), h - 7.dp.toPx()); lineTo(1.dp.toPx(), h + 7.dp.toPx()); close() }
                drawPath(p, k)
            }
            .clip(forme).background(Couleurs.carte2).border(1.5.dp, k, forme).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PictoIgorDessin(pictoUrgence(m.urgence), k, 20.dp)
        Texte(m.titre, 17, lignes = 1, modifier = Modifier.padding(start = 10.dp).weight(1f, fill = false))
        if (m.pied.isNotEmpty()) Texte(m.pied, 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 10.dp))
        Box(Modifier.padding(start = 10.dp).size(30.dp).clip(CircleShape).background(Couleurs.teinte(k, 0.22f)), contentAlignment = Alignment.Center) {
            PictoIgorDessin(TraceIgor.Chevron, k, 22.dp)
        }
    }
}

/**
 * L'encart, dans la vue du milieu (à la place du trajet ou du moteur) : en-tête « Igor · conseil · quand », titre,
 * trois lignes au plus, deux actions au plus, et le trait du temps qui reste ([reste], null : il reste affiché).
 * Une alerte a la même forme, en rouge, et reste jusqu'à « J'ai compris ».
 */
@Composable
fun EncartIgor(m: MessageIgor, reste: Float?, modifier: Modifier = Modifier, onAction: (ActionIgor) -> Unit) {
    val k = couleurIgor(m.urgence)
    val forme = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(forme)
            .background(Brush.horizontalGradient(0f to Couleurs.teinte(k, 0.13f), 0.6f to Couleurs.carte))
            .drawBehind { drawRect(k, size = size.copy(width = 4.dp.toPx())) }
            .padding(start = 17.dp, end = 13.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Oeil(18.dp)
            Texte("Igor · ${m.urgence.nom}", 14, k, FontWeight.Medium, lignes = 1, modifier = Modifier.padding(start = 8.dp))
            Texte(" · ${m.quand}", 14, Couleurs.pale, lignes = 1)
            Spacer(Modifier.weight(1f))
            if (m.pied.isNotEmpty()) Texte(m.pied, 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 8.dp))
        }
        Texte(m.titre, 24, lignes = 2)
        for (l in m.lignes.take(3)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Couleurs.carte2).padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PictoIgorDessin(TraceIgor.de(l.picto), couleurTon(l.ton), 22.dp)
                Texte(l.texte, 16, lignes = 2, modifier = Modifier.padding(start = 10.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        val actions = m.actions.take(2).ifEmpty { listOf(if (m.forme == Forme.Alerte) ActionIgor.JaiCompris else ActionIgor.Fermer) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // La principale prend plus de place : son libellé est le plus long (« Me guider vers la station »).
            for (a in actions) {
                val p = a.principale || actions.size == 1
                ActionEncart(a, k, p, Modifier.weight(if (p && actions.size > 1) 1.5f else 1f)) { onAction(a) }
            }
        }
        if (reste != null) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.trait)) {
                Box(Modifier.fillMaxWidth(reste).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(k))
            }
        }
    }
}

@Composable
private fun ActionEncart(a: ActionIgor, k: Color, principale: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    val fond = if (principale) Couleurs.teinte(k, 0.22f) else Couleurs.carte2
    val bord = if (principale) k.copy(alpha = 0.65f) else Couleurs.trait
    val texte = if (principale) k else Couleurs.texte
    Row(
        modifier.height(CIBLE).clip(forme).background(fond).border(1.dp, bord, forme).cible(a.libelle, onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        PictoIgorDessin(TraceIgor.de(a), if (principale) k else Couleurs.pale, 22.dp)
        Texte(a.libelle, 16, texte, lignes = 2, modifier = Modifier.padding(start = 8.dp))
    }
}
