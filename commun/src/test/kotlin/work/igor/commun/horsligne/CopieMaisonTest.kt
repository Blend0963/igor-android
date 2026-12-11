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
}
