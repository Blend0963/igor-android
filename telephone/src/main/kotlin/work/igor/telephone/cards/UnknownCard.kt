package work.igor.telephone.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.Card
import work.igor.telephone.IgorColors

private val KINDS = mapOf(
    "energy" to "énergie", "bank" to "banque", "music" to "musique", "security" to "sécurité", "camera" to "caméra",
    "notifications" to "notifications", "history" to "historique", "docker-manage" to "docker", "wifi" to "wi-fi",
    "wifi-scan" to "wi-fi voisins", "netmap" to "schéma du réseau", "net" to "réseau", "journal" to "journal",
    "news" to "actualités", "talkers" to "qui parle sur le réseau", "map" to "carte", "dns" to "dns", "proxmox" to "proxmox",
    "entities" to "entités", "history-graph" to "historique",
)

/** A card not drawn here yet: said plainly, with the way to the site (never on the tablet). */
@Composable
fun UnknownCard(card: Card.Unknown, env: CardEnv) {
    val kind = card.type.removePrefix("custom:").removePrefix("igor-").removeSuffix("-card")
    val name = card.title ?: KINDS[kind] ?: kind.replace('-', ' ').ifBlank { "carte" }
    Frame(name) {
        Text("À venir dans l'application.", style = text.copy(fontSize = 14.sp, color = IgorColors.pale))
        if (!env.tablet) Text(
            "Ouvrir sur le site ↗",
            style = text.copy(fontSize = 14.sp, color = IgorColors.ambre),
            modifier = Modifier.clickable(onClick = env.onSite).padding(top = 8.dp, bottom = 2.dp),
        )
    }
}
