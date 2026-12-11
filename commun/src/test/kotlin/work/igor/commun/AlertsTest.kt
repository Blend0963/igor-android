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

    @Test fun `un detecteur de fuite indisponible et restored (cle Zigbee debranchee) reste dans « A regarder »`() {
        val fuite = s("binary_sensor.fuite_cuisine", "unavailable", """{"friendly_name":"Fuite cuisine","device_class":"moisture","restored":true}""")
        assertEquals(listOf("Fuite cuisine ne répond plus"), alertsOf(mapOf(fuite.entityId to fuite), setOf(fuite.entityId)))
    }

    @Test fun `restored ne tait jamais une entite surveillee, quel que soit son domaine (sauf les lecteurs)`() {
        val states = listOf(
            s("switch.debian", "unavailable", """{"friendly_name":"debian","restored":true}"""),
            s("lock.entree", "unavailable", """{"friendly_name":"Serrure","restored":true}"""),
            s("script.bonsoir", "unavailable", """{"friendly_name":"Bonsoir","restored":true}"""),
            s("media_player.ps5", "unavailable", """{"friendly_name":"PlayStation 5","restored":true}"""),
        ).associateBy { it.entityId }
        assertEquals(listOf("Serrure ne répond plus", "Bonsoir ne répond plus", "debian ne répond plus"), alertsOf(states, states.keys))
    }

    @Test fun `un lecteur ou une console en veille (media_player indisponible) n'est pas signale`() {
        val states = listOf(s("media_player.ps5", "unavailable", """{"friendly_name":"PlayStation 5"}""")).associateBy { it.entityId }
        assertEquals(emptyList<String>(), alertsOf(states, setOf("media_player.ps5")))
    }

    @Test fun `pile faible et alerte restent dites meme restored`() {
        val states = listOf(
            s("sensor.vieille_pile", "3", """{"friendly_name":"Pile","device_class":"battery","restored":true}"""),
            s("binary_sensor.fumee", "on", """{"friendly_name":"Fumée","device_class":"smoke","restored":true}"""),
        ).associateBy { it.entityId }
        assertEquals(listOf("Alerte · Fumée", "Pile faible · Pile · 3 %"), alertsOf(states, emptySet()))
    }

    @Test fun `orpheline - restored vrai, et seulement les domaines anodins`() {
        for (d in listOf("media_player", "remote", "update", "button", "scene", "script"))
            assertEquals(d, true, s("$d.x", "unavailable", """{"restored":true}""").orpheline)
        for (d in listOf("binary_sensor", "sensor", "lock", "alarm_control_panel", "cover", "climate", "light", "switch"))
            assertEquals(d, false, s("$d.x", "unavailable", """{"restored":true}""").orpheline)
        assertEquals(false, s("update.a", "unavailable", """{"restored":"true"}""").orpheline)
        assertEquals(false, s("update.a", "unavailable", """{"restored":false}""").orpheline)
    }

    @Test fun `le tableau d'accueil montre une lumiere restored (elle compte)`() {
        val d = Dashboard.of(listOf(
            s("light.fantome", "unavailable", """{"friendly_name":"Fantôme","restored":true}"""),
            s("light.salon", "unavailable", """{"friendly_name":"Salon"}"""),
        ), java.time.LocalDateTime.of(2026, 12, 11, 10, 0))
        assertEquals(listOf("light.fantome", "light.salon"), d.tiles.map { it.entityId })
    }
}

class VeilleOrphelineTest {
    @Test fun `la veille du mur tait une orpheline anodine, jamais un interrupteur restored`() {
        val card = StandbyCard(emptyList(), emptyList(), listOf(
            Watch("switch.debian", listOf("unavailable"), "debian ne répond plus"),
            Watch("update.vieux", listOf("unavailable"), "mise à jour ne répond plus"),
        ), emptyList(), null)
        val r = """{"restored":true}"""
        val sw = EntityState("switch.debian", "unavailable", Json.parseToJsonElement(r) as JsonObject)
        val up = EntityState("update.vieux", "unavailable", Json.parseToJsonElement(r) as JsonObject)
        assertEquals(listOf("debian ne répond plus"), standbyLook(card, mapOf(sw.entityId to sw, up.entityId to up)).sentences)
        assertEquals(listOf("Tout va bien à la maison."), standbyLook(card, mapOf(up.entityId to up)).sentences)
    }
}
