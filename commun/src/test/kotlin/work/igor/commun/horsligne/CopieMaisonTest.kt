package work.igor.commun.horsligne

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.Me
import work.igor.commun.RawBoard

class CopieMaisonTest {
    private val me = Me("abc", "Téléphone", "telephone", disarm = true, talk = true, locked = false, admin = true,
        views = null, dashboards = listOf("igor-admin", "igor-banque"), home = "/igor-admin/commandes", edit = listOf("igor-admin"),
        vehicle = false, updates = true)
    private val board = RawBoard("Maison", listOf(JsonObject(mapOf("path" to JsonPrimitive("commandes")))), mapOf("mdi:lamp" to "M0 0"))
    private val states = listOf(EntityState("light.salon", "on", JsonObject(mapOf("friendly_name" to JsonPrimitive("Salon")))))

    @Test fun `aller et retour, a l'identique`() {
        val c = CopieMaison(me, board, states, 1_765_000_000_000)
        assertEquals(c, CopieMaison.lis(c.texte()))
    }

    @Test fun `la tablette garde ses vues, un tableau absent reste absent`() {
        val c = CopieMaison(me.copy(views = listOf("commandes"), admin = false, edit = emptyList()), null, emptyList(), 5)
        assertEquals(c, CopieMaison.lis(c.texte()))
    }

    @Test fun `une copie abimee ou d'une autre forme est ignoree`() {
        assertNull(CopieMaison.lis(""))
        assertNull(CopieMaison.lis("{"))
        assertNull(CopieMaison.lis("[]"))
        assertNull(CopieMaison.lis("""{"v":99,"me":{}}"""))
        assertNull(CopieMaison.lis("""{"v":1,"lu":1}"""))
    }

    @Test fun `un etat mal forme est laisse de cote, pas toute la copie`() {
        val t = CopieMaison(me, board, states, 7).texte().replace("\"etats\":[", "\"etats\":[{\"entity_id\":\"pas un id\",\"state\":\"x\"},")
        assertEquals(states, CopieMaison.lis(t)!!.etats)
    }

    @Test fun `seules les entites nommees par le tableau sont gardees`() {
        val tous = listOf(
            EntityState("light.salon", "on", JsonObject(emptyMap())),
            EntityState("sensor.inutile", "3", JsonObject(emptyMap())),
            EntityState("switch.prise", "off", JsonObject(emptyMap())),
        )
        val c = CopieMaison.pour(me, board, tous, setOf("light.salon", "switch.prise"), 9)
        assertEquals(listOf("light.salon", "switch.prise"), c.etats.map { it.entityId })
    }

    @Test fun `un plafond en nombre et en taille, meme sans tableau`() {
        val beaucoup = (1..2_500).map { EntityState("sensor.s$it", "1", JsonObject(emptyMap())) }
        assertEquals(CopieMaison.MAX_ENTITES, CopieMaison.pour(me, null, beaucoup, null, 1).etats.size)
        val gros = JsonObject(mapOf("x" to JsonPrimitive("a".repeat(5_000))))
        val lourds = (1..1_000).map { EntityState("sensor.g$it", "1", gros) }
        val c = CopieMaison.pour(me, null, lourds, null, 1)
        assert(c.texte().toByteArray().size <= CopieMaison.MAX_OCTETS) { "copie trop grande" }
        assert(c.etats.isNotEmpty())
        // Relue, une copie trop longue est aussi bornée.
        val t = CopieMaison(me, null, beaucoup, 1).texte()
        assertEquals(CopieMaison.MAX_ENTITES, CopieMaison.lis(t)!!.etats.size)
    }
}

class CopieMaisonJetonsTest {
    @Test fun `ni access_token ni image a jeton dans la copie ecrite`() {
        val me = Me("abc", "T", "telephone", disarm = false, talk = true, locked = false)
        val attrs = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"friendly_name":"Salon","access_token":"jeton-invente","entity_picture":"/api/camera_proxy/camera.x?token=jeton-invente"}""",
        ) as JsonObject
        val propre = JsonObject(mapOf("friendly_name" to JsonPrimitive("Salon"), "entity_picture" to JsonPrimitive("/local/salon.png")))
        val t = CopieMaison(me, null, listOf(EntityState("camera.salon", "idle", attrs), EntityState("light.salon", "on", propre)), 1).texte()
        org.junit.Assert.assertFalse(t.contains("jeton-invente"))
        org.junit.Assert.assertFalse(t.contains("access_token"))
        val lu = CopieMaison.lis(t)!!
        assertEquals(JsonObject(mapOf("friendly_name" to JsonPrimitive("Salon"))), lu.etats[0].attributes)
        assertEquals(propre, lu.etats[1].attributes)
    }
}
