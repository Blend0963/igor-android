package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RelanceTunnelTest {
    private fun etat(id: String, s: String, a: String = "{}") = mapOf(id to EntityState(id, s, Json.parseToJsonElement(a).jsonObject))

    @Test fun `sans le script, ou script indisponible, pas de bouton`() {
        assertNull(relanceTunnel(emptyMap()))
        assertNull(relanceTunnel(etat("script.autre", "off")))
        assertNull(relanceTunnel(etat("script.relancer_vpn", "unavailable")))
    }

    @Test fun `le nom, la derniere relance et la relance en cours`() {
        val r = relanceTunnel(etat("script.relancer_vpn", "on", """{"friendly_name":"Relancer le VPN","last_triggered":"2026-12-28T09:12:00.123456+00:00"}"""))
        assertEquals(RelanceTunnel("script.relancer_vpn", "Relancer le VPN", true, 1798449120123L), r)
        assertEquals(RelanceTunnel("script.relancer_tunnel", "Relancer le tunnel", false, null), relanceTunnel(etat("script.relancer_tunnel", "off", """{"last_triggered":null}""")))
    }
}
