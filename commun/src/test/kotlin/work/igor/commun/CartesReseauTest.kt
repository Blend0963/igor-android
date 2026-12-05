package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Les cartes du schéma du réseau et du monde, lues comme le mur les écrit. */
class CartesReseauTest {
    private fun card(json: String): Card = Card.of(Json.parseToJsonElement(json) as JsonObject)

    @Test fun `le schema du reseau, ses reglages bornes comme le mur`() {
        assertEquals(NetMapCard("schéma", 5, mapOf("192.0.2.20" to "nas", "AA:BB:CC:00:00:01" to "tv"), true),
            card("""{"type":"custom:igor-netmap-card","title":"schéma","interval":1,"names":{"192.0.2.20":"nas","aa:bb:cc:00:00:01":"tv"},"key":"mur"}"""))
        assertEquals(300, (card("""{"type":"custom:igor-netmap-card","interval":9999}""") as NetMapCard).interval)
        assertEquals(false, (card("""{"type":"custom:igor-netmap-card","animate":false}""") as NetMapCard).animate)
    }

    @Test fun `la carte du monde, sa fenetre de 1 a 120 minutes, sa lecture de 10 s a 10 min`() {
        assertEquals(WorldMapCard("le monde", 120, 10, emptyMap(), false),
            card("""{"type":"custom:igor-map-card","title":"le monde","minutes":500,"interval":2,"animate":false,"big":true}"""))
        assertEquals(WorldMapCard(null, 15, 30, emptyMap(), true), card("""{"type":"custom:igor-map-card","minutes":"x"}"""))
        assertEquals(1, (card("""{"type":"custom:igor-map-card","minutes":0.5}""") as WorldMapCard).minutes)
        assertEquals(15, (card("""{"type":"custom:igor-map-card","minutes":0}""") as WorldMapCard).minutes)
    }
}
