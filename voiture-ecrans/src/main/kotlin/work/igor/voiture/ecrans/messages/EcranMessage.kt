package work.igor.voiture.ecrans.messages

import work.igor.theme.fondEcran
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.Bouton
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Oeil
import work.igor.voiture.ecrans.Picto
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible

/**
 * Le déroulé d'un message à l'écran : seulement de courtes indications (« Lecture… », « Je vous écoute »,
 * « Envoyer ? »), jamais le texte du message ni de la réponse. Une question montre deux gros boutons Oui / Non ;
 * « Arrêter » est toujours là. Pensé pour 1024 × 600 et 1280 × 720 (la planche est mise à l'échelle).
 */
@Composable
fun EcranMessage(e: EtapeMessage, onOui: () -> Unit, onNon: () -> Unit, onArreter: () -> Unit) {
    if (!pleinEcran(e)) return BandeLecture(e, onArreter)
    Box(Modifier.fillMaxSize().background(fondEcran(autoradio = true)), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Oeil(34.dp)
                Texte("Messages", 20, Couleurs.pale, FontWeight.Medium, modifier = Modifier.padding(start = 12.dp), lignes = 1)
            }
            Spacer(Modifier.height(10.dp))
            Texte(e.qui, 24, Couleurs.texte, lignes = 1, centre = true)
            Spacer(Modifier.height(26.dp))
            val (mot, k) = indication(e)
            Texte(mot, 52, k, FontWeight.Light, lignes = 2, centre = true)
            Spacer(Modifier.height(34.dp))
            if (e is EtapeMessage.Question) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    GrosBouton("Oui", Couleurs.vert, onOui)
                    GrosBouton("Non", Couleurs.ambre, onNon)
                }
                Spacer(Modifier.height(22.dp))
            }
            if (e !is EtapeMessage.Fin) Bouton("Arrêter", Icone.Fermer, onClick = onArreter)
        }
    }
}

/** Le mot du moment et sa couleur. */
internal fun indication(e: EtapeMessage): Pair<String, Color> = when (e) {
    is EtapeMessage.Question -> e.question.ecran to Couleurs.texte
    is EtapeMessage.Lecture -> "Lecture…" to Couleurs.violet
    is EtapeMessage.Dictee -> "Je vous écoute" to Couleurs.cyan
    is EtapeMessage.Envoi -> "Envoi…" to Couleurs.pale
    is EtapeMessage.Fin -> e.phrase to (if (e.ok) Couleurs.vert else Couleurs.ambre)
}

@Composable
private fun GrosBouton(nom: String, k: Color, onClick: () -> Unit) {
    val forme = RoundedCornerShape(20.dp)
    Box(
        Modifier.width(240.dp).height(120.dp).clip(forme).background(Couleurs.teinte(k, 0.22f)).border(2.dp, k.copy(alpha = 0.7f), forme).cible(nom, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picto(if (nom == "Oui") Icone.Coche else Icone.Fermer, k, 36.dp, Modifier.padding(end = 12.dp))
            Texte(nom, 44, k, FontWeight.Medium, lignes = 1)
        }
    }
}

/**
 * La lecture d'un message ne prend plus tout l'écran (demande de l'utilisateur, 6 décembre : « un écran énorme qui
 * affiche lecture en cours ») : une petite bande en bas suffit. La question (Oui / Non), la dictée, l'envoi et la fin
 * gardent le plein écran.
 */
fun pleinEcran(e: EtapeMessage): Boolean = e !is EtapeMessage.Lecture

/** La bande de la lecture : « Lecture · Paul · WhatsApp », et « Arrêter » (une cible de 60 sur la planche, 48 dp au moins). */
@Composable
private fun BandeLecture(e: EtapeMessage, onArreter: () -> Unit) {
    val forme = RoundedCornerShape(16.dp)
    // Posée juste au-dessus de la rangée des lanceurs (72 + marges), qui restent à portée pendant la lecture.
    Box(Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier.widthIn(max = 640.dp).clip(forme).background(Couleurs.carte).border(1.dp, Couleurs.violet.copy(alpha = 0.55f), forme)
                .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Oeil(22.dp)
            Texte("Lecture", 18, Couleurs.violet, FontWeight.Medium, lignes = 1, modifier = Modifier.padding(start = 10.dp))
            if (e.qui.isNotEmpty()) Texte(" · ${e.qui}", 16, Couleurs.pale, lignes = 1, modifier = Modifier.weight(1f, fill = false))
            Bouton("Arrêter", Icone.Fermer, modifier = Modifier.padding(start = 14.dp).height(CIBLE), onClick = onArreter)
        }
    }
}
