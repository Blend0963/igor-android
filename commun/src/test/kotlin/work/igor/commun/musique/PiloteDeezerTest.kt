package work.igor.commun.musique

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.DeviceOrder
import work.igor.commun.DeviceRules
import work.igor.commun.Event
import work.igor.commun.Inbox

/** L'essai de pilotage de Deezer sur l'autoradio : la logique seule (Android n'est pas touché ici). */
class PiloteDeezerTest {
    private fun ordre(corps: String) = Inbox.order(Json.parseToJsonElement(corps) as JsonObject)

    @Test fun lesOrdresDuCoeurSontLus() {
        assertEquals(Event.Order("o-1", 5, DeviceOrder.Deezer(CommandeDeezer.PAUSE)), ordre("""{"id":"o-1","kind":"deezer","at":5,"value":"pause"}"""))
        for (v in listOf("lecture", "suivant", "precedent")) {
            assertTrue(v, (ordre("""{"id":"o-1","kind":"deezer","at":5,"value":"$v"}""") as Event.Order).order is DeviceOrder.Deezer)
        }
        assertEquals(
            Event.Order("o-2", 5, DeviceOrder.Deezer(CommandeDeezer.CHERCHER, "Les Néons de minuit")),
            ordre("""{"id":"o-2","kind":"deezer","at":5,"value":"chercher","texte":"  Les Néons de minuit "}"""),
        )
    }

    @Test fun lesOrdresMalFormesSontSeulementAcquittes() {
        assertEquals(Event.Ignored("o-3"), ordre("""{"id":"o-3","kind":"deezer","at":5,"value":"volume"}"""))
        // Chercher sans texte, avec un texte vide ou trop long : rien.
        assertEquals(Event.Ignored("o-4"), ordre("""{"id":"o-4","kind":"deezer","at":5,"value":"chercher"}"""))
        assertEquals(Event.Ignored("o-5"), ordre("""{"id":"o-5","kind":"deezer","at":5,"value":"chercher","texte":"   "}"""))
        val long = "a".repeat(201)
        assertEquals(Event.Ignored("o-6"), ordre("""{"id":"o-6","kind":"deezer","at":5,"value":"chercher","texte":"$long"}"""))
    }

    @Test fun laSessionDeDeezerEstChoisieEtAucuneAutre() {
        assertEquals(1, PiloteDeezer.choisit(listOf("com.android.fmradio", PiloteDeezer.PAQUET, "work.igor.telephone")))
        assertNull(PiloteDeezer.choisit(listOf("com.android.fmradio", "com.spotify.music")))
        assertNull(PiloteDeezer.choisit(emptyList()))
    }

    @Test fun laRechercheDonneLesExtrasDAndroid() {
        val e = PiloteDeezer.extrasRecherche("Clara Vesper")
        assertEquals("Clara Vesper", e["query"])
        assertEquals("vnd.android.cursor.item/*", e["android.intent.extra.focus"])
    }

    @Test fun seulementSurLAutoradioEtLeReglageAllume() {
        assertTrue(PiloteDeezer.suit(DeviceRules.CAR, allume = true))
        assertFalse(PiloteDeezer.suit(DeviceRules.CAR, allume = false))
        assertFalse(PiloteDeezer.suit(DeviceRules.PHONE, allume = true))
        assertFalse(PiloteDeezer.suit(null, allume = true))
    }

    @Test fun ceQueDitLeJournal() {
        assertEquals("Deezer : pause", DeviceOrder.Deezer(CommandeDeezer.PAUSE).label)
        assertEquals("Deezer : chercher « Clara »", DeviceOrder.Deezer(CommandeDeezer.CHERCHER, "Clara").label)
    }
}
