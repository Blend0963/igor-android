package work.igor.commun

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.OffsetDateTime

/**
 * Relancer le tunnel d'internet : un script de Home Assistant, que chacun écrit pour son routeur. Comme les cartes du
 * mur (cards/src/shared/relance-tunnel.js), le bouton n'existe que si le script porte l'un de ces noms. Pendant qu'il
 * tourne, l'état du script est « on » ; `last_triggered` dit la dernière relance, automatique comprise.
 */
data class RelanceTunnel(val script: String, val nom: String, val enCours: Boolean, val derniere: Long?)

private val RELANCES = listOf("script.relancer_tunnel", "script.relancer_vpn", "script.relancer_wireguard")

fun relanceTunnel(states: Map<String, EntityState>): RelanceTunnel? {
    val s = RELANCES.firstNotNullOfOrNull { id -> states[id]?.takeIf { it.state != "unavailable" } } ?: return null
    val nom = (s.attributes["friendly_name"] as? JsonPrimitive)?.contentOrNull?.take(60) ?: "Relancer le tunnel"
    val derniere = (s.attributes["last_triggered"] as? JsonPrimitive)?.contentOrNull
        ?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }
    return RelanceTunnel(s.entityId, nom, s.state == "on", derniere)
}
