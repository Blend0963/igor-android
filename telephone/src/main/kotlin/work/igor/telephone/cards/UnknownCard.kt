package work.igor.telephone.cards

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

/** The cards still to come here (the network drawn, the world map): said plainly, without a way elsewhere. */
private val COMING = setOf("netmap", "map", "dns-map")

/** A card not drawn here: one still to come is said plainly; any other shows only its title, discreetly. */
@Composable
fun UnknownCard(card: Card.Unknown, env: CardEnv) {
    val kind = card.type.removePrefix("custom:").removePrefix("igor-").removeSuffix("-card")
    val name = card.title ?: KINDS[kind] ?: kind.replace('-', ' ').ifBlank { "carte" }
    if (kind in COMING) Frame(name) { Text("À venir dans l'application.", style = text.copy(fontSize = 14.sp, color = IgorColors.pale)) }
    else Text(name, style = text.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp), maxLines = 1)
}
