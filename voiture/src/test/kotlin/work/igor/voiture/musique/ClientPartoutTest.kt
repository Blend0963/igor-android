package work.igor.voiture.musique

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClientPartoutTest {
    @Test fun `lit les enceintes, celle qui joue et celle à proposer`() {
        val v = ClientPartout.vue(Json.parseToJsonElement("""{"enceintes":[
            {"genre":"voiture","nom":"Autoradio","lecteur":"media_player.autoradio","etat":"arret","ici":true,"present":true},
            {"genre":"inconnu","nom":"X"},
            {"genre":"telephone","nom":"Téléphone","etat":"lecture","ici":false,"present":true,"titre":"Un","duree":200,"position":92,"pochette":"abc","volume":140}],
            "joue":2,"proposer":2,"suite":"proposer","arret":{"a":1798000000000},"paroles":true}""").jsonObject)
        assertEquals(2, v.enceintes.size)
        assertEquals(GenreEnceinte.Telephone, v.proposer?.genre)
        assertEquals(listOf<Any?>("telephone", 92, 100), listOf(v.joue?.cle, v.joue?.positionS, v.joue?.volume))
        assertEquals("voiture", v.ici?.cle); assertEquals("media_player.autoradio", v.ici?.lecteur)
        assertEquals(ArretMusique.A(1_798_000_000_000), v.arret)
    }
    @Test fun `une réponse vide ne propose rien`() {
        val v = ClientPartout.vue(Json.parseToJsonElement("{}").jsonObject)
        assertNull(v.joue); assertNull(v.proposer); assertEquals(SuiteMusique.Proposer, v.suite)
    }
}
