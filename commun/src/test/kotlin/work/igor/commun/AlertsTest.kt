package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertsTest {
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)

    @Test fun `danger first, then batteries, then what no longer answers`() {
        val states = listOf(
            s("light.a", "unavailable", """{"friendly_name":"Salon"}"""),
            s("light.b", "unavailable"),
            s("sensor.p", "9", """{"device_class":"battery","friendly_name":"Pile TH"}"""),
            s("sensor.q", "80", """{"device_class":"battery"}"""),
            s("binary_sensor.f", "on", """{"device_class":"smoke","friendly_name":"Fumée"}"""),
            s("binary_sensor.m", "on", """{"device_class":"motion"}"""),
        ).associateBy { it.entityId }
        assertEquals(listOf("Alerte · Fumée", "Pile faible · Pile TH · 9 %", "Salon ne répond plus"), alertsOf(states, setOf("light.a")))
    }

    @Test fun `all is well`() {
        assertEquals(emptyList<String>(), alertsOf(mapOf("light.a" to s("light.a", "on")), setOf("light.a")))
    }

    @Test fun `the entities a board shows`() {
        val b = Board(
            "T",
            listOf(View("a", "A", null, listOf(listOf(
                Card.Tiles(listOf(TileSpec("light.a", null, null), TileSpec(null, "Réveil", null, alarm = true)), TileSize.Big, 2, false),
                Card.Facts(null, listOf(FactRow("n", count = listOf("light.b", "light.c")))),
                Card.Grid(2, listOf(Card.Mini("sensor.t", null, null))),
            )))),
            emptyMap(),
        )
        assertEquals(setOf("light.a", "light.b", "light.c", "sensor.t"), b.entities())
        assertEquals(setOf("light.a"), b.controlled())
    }

    @Test fun `only the house, no « problem » probe of the homelab, no train line`() {
        val states = listOf(
            s("binary_sensor.ligne_j", "on", """{"device_class":"problem","friendly_name":"J - Gare"}"""),
            s("binary_sensor.qemu_vm_home_sante", "on", """{"device_class":"problem"}"""),
            s("binary_sensor.eau", "on", """{"device_class":"moisture","friendly_name":"Fuite sous l'évier"}"""),
            s("sensor.gateway_4g", "unavailable", """{"friendly_name":"OPNsense Gateway"}"""),
        ).associateBy { it.entityId }
        assertEquals(listOf("Alerte · Fuite sous l'évier"), alertsOf(states, emptySet()))
    }
}

class AlertsOrphelinesTest {
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)

    @Test fun `une entite orpheline de Home Assistant (restored) ne dit jamais « ne repond plus »`() {
        val states = listOf(
            s("switch.debian", "unavailable", """{"friendly_name":"debian","restored":true}"""),
            s("light.salon", "unavailable", """{"friendly_name":"Salon"}"""),
        ).associateBy { it.entityId }
        assertEquals(listOf("Salon ne répond plus"), alertsOf(states, setOf("switch.debian", "light.salon")))
    }

    @Test fun `un lecteur ou une console en veille (media_player indisponible) n'est pas signale`() {
        val states = listOf(s("media_player.ps5", "unavailable", """{"friendly_name":"PlayStation 5"}""")).associateBy { it.entityId }
        assertEquals(emptyList<String>(), alertsOf(states, setOf("media_player.ps5")))
    }

    @Test fun `ni pile faible ni alerte pour une orpheline`() {
        val states = listOf(
            s("sensor.vieille_pile", "3", """{"device_class":"battery","restored":true}"""),
            s("binary_sensor.vieille_fumee", "on", """{"device_class":"smoke","restored":true}"""),
        ).associateBy { it.entityId }
        assertEquals(emptyList<String>(), alertsOf(states, emptySet()))
    }

    @Test fun `« restored » doit etre un vrai booleen vrai`() {
        val states = listOf(s("light.a", "unavailable", """{"friendly_name":"A","restored":"true"}""")).associateBy { it.entityId }
        assertEquals(listOf("A ne répond plus"), alertsOf(states, setOf("light.a")))
        assertEquals(false, s("light.a", "unavailable", """{"restored":false}""").orpheline)
        assertEquals(true, s("light.a", "unavailable", """{"restored":true}""").orpheline)
    }

    @Test fun `le tableau d'accueil ne montre pas une orpheline injoignable`() {
        val d = Dashboard.of(listOf(
            s("light.fantome", "unavailable", """{"friendly_name":"Fantôme","restored":true}"""),
            s("light.salon", "unavailable", """{"friendly_name":"Salon"}"""),
        ), java.time.LocalDateTime.of(2026, 12, 11, 10, 0))
        assertEquals(listOf("light.salon"), d.tiles.map { it.entityId })
    }
}

class VeilleOrphelineTest {
    @Test fun `la veille du mur ne signale pas une orpheline`() {
        val card = StandbyCard(emptyList(), emptyList(), listOf(Watch("switch.debian", listOf("unavailable"), "debian ne répond plus")), emptyList(), null)
        val o = EntityState("switch.debian", "unavailable", Json.parseToJsonElement("""{"restored":true}""") as JsonObject)
        assertEquals(listOf("Tout va bien à la maison."), standbyLook(card, mapOf(o.entityId to o)).sentences)
        val vraie = EntityState("switch.debian", "unavailable", JsonObject(emptyMap()))
        assertEquals(listOf("debian ne répond plus"), standbyLook(card, mapOf(vraie.entityId to vraie)).sentences)
    }
}
