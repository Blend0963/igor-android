package work.igor.voiture.ecrans.igor

import work.igor.theme.verreFlottant
import work.igor.voiture.ecrans.relief
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.scale
import work.igor.theme.verre
import work.igor.frise.*

import work.igor.voiture.ecrans.BarreFluide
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
import androidx.compose.foundation.layout.wrapContentSize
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
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import work.igor.voiture.ecrans.Etiquette
import work.igor.voiture.ecrans.HAUTEUR_BOUTON
import work.igor.voiture.ecrans.RAYON_CARTE
import work.igor.voiture.ecrans.styleTexte
import work.igor.voiture.ecrans.verreBouton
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
    // La zone tactile (60, invisible) déborde de l'œil sans déplacer « Igor » à côté de lui (croquis 175 : 10 entre les deux).
    Box(contentAlignment = Alignment.Center) {
        if (onTouche != null && s.pointNonLu != null) Box(Modifier.matchParentSize().wrapContentSize(unbounded = true).size(CIBLE).cible("Message d'Igor non lu", onClick = onTouche))
        // Quand Igor parle : les deux ondes autour de l'œil, dessinées en débord (elles ne poussent pas « Igor » à côté).
        Box(Modifier.drawBehind {
            if (s.parle) {
                // 1,48 fois l'œil : l'onde du dehors s'arrête à 3 dp du mot « Igor » (10 entre l'œil et lui).
                val r = taille.toPx() * 1.48f / 2
                drawCircle(Couleurs.rouge.copy(alpha = 0.25f), radius = r * 0.98f, style = Stroke(r * 0.06f))
                drawCircle(Couleurs.rouge.copy(alpha = 0.5f), radius = r * 0.8f, style = Stroke(r * 0.06f))
            }
        }) {
            Oeil(taille, anneau = taille * 0.125f, pupille = taille * (10f / 28f))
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
            // « .c-parle » du croquis 172 : en capitales, le rouge clair.
            Text("IGOR PARLE", Modifier.padding(start = 8.dp), maxLines = 1, softWrap = false, style = styleTexte(14, Color(0xFFFF6B73), FontWeight.Medium).copy(letterSpacing = 0.56.sp))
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
            .verreFlottant(20.dp, k).padding(start = 14.dp, end = 6.dp),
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
    // « .c-enc » du croquis 172 : le verre allumé de la couleur de l'urgence (halo qui vient du coin, liseré teinté),
    // le titre léger en grand, un seul rang de boutons en pastille, et le filet du délai tout en bas, bord à bord.
    // Au croquis 175 l'encart garde son fond sombre et son halo du coin (17 % puis 2 %), liseré teinté, dans le relief d'une carte.
    Column(modifier.relief(RAYON_CARTE).drawBehind {
        drawRect(work.igor.theme.Teintes.feuilleBas)
        // « radial-gradient(130% 120% at 0% 0%) » : une ellipse depuis le coin haut gauche.
        val rx = size.width * 1.3f; val ry = size.height * 1.2f
        scale(1f, ry / rx, Offset.Zero) {
            drawRect(Brush.radialGradient(0f to k.copy(alpha = 0.17f), 0.6f to k.copy(alpha = 0.02f), 1f to k.copy(alpha = 0.02f), center = Offset.Zero, radius = rx), size = Size(size.width, size.height * rx / ry))
        }
    }.border(1.dp, k.copy(alpha = 0.45f), RoundedCornerShape(RAYON_CARTE))) {
        Column(Modifier.fillMaxWidth().weight(1f).padding(start = 19.dp, end = 19.dp, top = 15.dp, bottom = 12.dp)) {
            Row(Modifier.height(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Oeil(18.dp, anneau = 2.5.dp, pupille = 6.dp)
                Etiquette("Igor · ${m.urgence.nom}", k, Modifier.padding(start = 7.dp))
                Text("· ${m.quand}", Modifier.padding(start = 7.dp), maxLines = 1, softWrap = false, style = styleTexte(13, Couleurs.pale).copy(fontSize = 13.5.sp, letterSpacing = 0.135.sp))
                Spacer(Modifier.weight(1f))
                if (m.pied.isNotEmpty()) Text(m.pied, Modifier.padding(start = 8.dp), maxLines = 1, style = styleTexte(13, Couleurs.pale).copy(fontSize = 13.5.sp))
            }
            Text(m.titre, Modifier.padding(top = 12.dp, bottom = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = styleTexte(30, Couleurs.texte, FontWeight.Light).copy(lineHeight = 36.sp, letterSpacing = (-0.3f).sp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (l in m.lignes.take(3)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        PictoIgorDessin(TraceIgor.de(l.picto), couleurTon(l.ton).let { if (it == Couleurs.pale) k else it }, 23.dp)
                        Text(l.texte, Modifier.padding(start = 11.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = styleTexte(18).copy(lineHeight = 24.3.sp))
                    }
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
        }
        if (reste != null) {
            BarreFluide(reste, k, Modifier.fillMaxWidth().padding(start = 1.dp, end = 1.dp, bottom = 1.dp).height(4.dp), fond = k.copy(alpha = 0.16f), rayon = 0.dp)
        }
    }
}

@Composable
private fun ActionEncart(a: ActionIgor, k: Color, principale: Boolean, modifier: Modifier, onClick: () -> Unit) {
    // « .c-enc .c-b » au croquis 175 : le relief d'un bouton ; la principale teintée (14 %) et liserée de la couleur de l'urgence.
    val forme = RoundedCornerShape(32.dp)
    val fond = if (principale) Modifier.relief(32.dp, filet = k.copy(alpha = 0.5f), fond = androidx.compose.ui.graphics.SolidColor(k.copy(alpha = 0.14f)), translucide = true) else Modifier.verreBouton(32.dp)
    val texte = if (principale) k else Couleurs.texte
    Row(
        modifier.height(HAUTEUR_BOUTON).then(fond).cible(a.libelle, onClick = onClick).padding(horizontal = 15.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        PictoIgorDessin(TraceIgor.de(a), if (principale) k else Couleurs.pale, 22.dp)
        Texte(a.libelle, 18, texte, FontWeight.Medium, lignes = 2, modifier = Modifier.padding(start = 10.dp))
    }
}
