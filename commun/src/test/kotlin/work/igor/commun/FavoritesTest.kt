package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoritesTest {
    private fun card(json: String): Card = Card.of(Json.parseToJsonElement(json) as JsonObject)
    private fun music(favorites: String) =
        card("""{"type":"custom:igor-music-card","players":["media_player.enceinte_du_salon"],"favorites":$favorites}""") as MusicCard

    @Test fun `the favourites of the example are read, in order`() {
        val m = music("""[
            {"name":"FIP","media_id":"FIP","media_type":"radio","icon":"mdi:radio"},
            {"name":"Deezer · Top France","media_id":"deezer://playlist/1109890291","media_type":"playlist","icon":"mdi:music-box-multiple"}]""")
        assertEquals(listOf(
            Favorite("FIP", "FIP", "radio", "mdi:radio"),
            Favorite("Deezer · Top France", "deezer://playlist/1109890291", "playlist", "mdi:music-box-multiple"),
        ), m.favorites)
    }

    @Test fun `without favourites, the card is read as before`() {
        val m = card("""{"type":"custom:igor-music-card","players":["media_player.a"]}""") as MusicCard
        assertEquals(emptyList<Favorite>(), m.favorites)
        assertEquals(emptyList<Favorite>(), music("\"FIP\"").favorites)
    }

    @Test fun `the type is « music » by default, the icon optional`() {
        assertEquals(listOf(Favorite("A", "a", "music", null)), music("""[{"name":"A","media_id":"a"}]""").favorites)
        // A bad icon is left out, not the favourite.
        assertEquals(listOf(Favorite("A", "a", "music", null)), music("""[{"name":"A","media_id":"a","media_type":null,"icon":"https://x"}]""").favorites)
    }

    @Test fun `a malformed favourite is left out, not the card`() {
        val long = "x".repeat(301)
        val m = music("""[
            "FIP", 3, {"media_id":"a"}, {"name":"","media_id":"a"}, {"name":"  ","media_id":"a"},
            {"name":"A"}, {"name":"A","media_id":""}, {"name":"A","media_id":3}, {"name":4,"media_id":"a"},
            {"name":"A","media_id":"$long"}, {"name":"A","media_id":"a","media_type":5}, {"name":"A","media_id":"a","media_type":""},
            {"name":"Bon","media_id":"${"y".repeat(300)}"}]""")
        assertEquals(listOf(Favorite("Bon", "y".repeat(300), "music", null)), m.favorites)
    }

    @Test fun `twenty-four favourites at most`() {
        val many = (1..30).joinToString(",", "[", "]") { """{"name":"F$it","media_id":"m$it"}""" }
        val f = music(many).favorites
        assertEquals(24, f.size)
        assertEquals("F1", f.first().name)
        assertEquals("F24", f.last().name)
    }

    @Test fun `the media id is kept exactly, never cut`() {
        val id = "deezer://playlist/" + "9".repeat(250)
        assertEquals(id, music("""[{"name":"Long","media_id":"$id"}]""").favorites.single().mediaId)
    }

    @Test fun `a favourite plays on the chosen player, with exactly the id and the type`() {
        val c = favoriteCall("media_player.enceinte_du_salon", Favorite("Deezer · Top France", "deezer://playlist/1109890291", "playlist", "mdi:x"))
        assertEquals("media_player.play_media", c.service)
        assertEquals("media_player.enceinte_du_salon", c.entityId)
        assertEquals(
            JsonObject(mapOf("media_content_id" to JsonPrimitive("deezer://playlist/1109890291"), "media_content_type" to JsonPrimitive("playlist"))),
            c.data,
        )
        assertEquals(setOf("media_content_id", "media_content_type"), c.data.keys)
        assertNull(c.aim)
    }

    @Test fun `the real dashboard's music card has its favourites`() {
        val o = Json.parseToJsonElement(javaClass.getResource("/igor-admin.json")!!.readText()) as JsonObject
        val b = Board.of(RawBoard("T", (o["views"] as JsonArray).toList(), emptyMap()))
        val m = b.views.flatMap { it.columns.flatten() }.filterIsInstance<MusicCard>().single()
        assertTrue(m.favorites.size >= 3)
        assertEquals(Favorite("FIP", "x", "radio", "mdi:radio"), m.favorites.first { it.name == "FIP" })
    }
}
