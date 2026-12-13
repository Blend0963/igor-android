package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.DeviceOrder
import work.igor.commun.Event
import work.igor.commun.Inbox
import work.igor.commun.explorer.guidage.ModeTrajet

/** L'ordre « destination » (contrat L3 ↔ L6) : lu strictement ; mal formé, seulement acquitté et noté au journal. */
class TrajetDemandeTest {
    private fun ordre(corps: String) = Inbox.order(Json.parseToJsonElement(corps) as JsonObject)
    private val notes = mutableListOf<String>()

    init { TrajetsDemandes.journal = { notes += it } }

    @After fun oublie() { TrajetsDemandes.journal = {} }

    @Test fun lExempleDuContratEstLu() {
        val e = ordre("""{"id":"o-1","at":5,"kind":"destination","value":"transit","nom":"Avenue de la Porte d'Orléans","lat":48.82345,"lon":2.32567}""")
        assertEquals(
            Event.Order("o-1", 5, DeviceOrder.Destination(TrajetDemande("Avenue de la Porte d'Orléans", PointGeo(48.82345, 2.32567), ModeTrajet.TRANSPORTS))),
            e,
        )
        assertTrue(notes.isEmpty())
    }

    @Test fun chaqueModeDuContratEstPreselectionne() {
        val attendus = mapOf("car" to ModeTrajet.VOITURE, "transit" to ModeTrajet.TRANSPORTS, "pedestrian" to ModeTrajet.A_PIED, "bicycle" to ModeTrajet.VELO)
        for ((cle, mode) in attendus) {
            val e = ordre("""{"id":"o-2","at":5,"kind":"destination","value":"$cle","nom":"Gare","lat":48.8,"lon":2.3}""") as Event.Order
            assertEquals(cle, mode, (e.order as DeviceOrder.Destination).trajet.mode)
        }
    }

    @Test fun leNomEstNettoyeEtLeLibelleLeDit() {
        val e = ordre("""{"id":"o-3","at":5,"kind":"destination","value":"car","nom":"  Place\nde la Gare\u0007 ","lat":-12.5,"lon":-170}""") as Event.Order
        val d = e.order as DeviceOrder.Destination
        assertEquals("Place de la Gare", d.trajet.nom)
        assertEquals(PointGeo(-12.5, -170.0), d.trajet.point)
        assertEquals("Itinéraire vers Place de la Gare", d.label)
        assertEquals("Itinéraire vers Place de la Gare", TrajetsDemandes.titre(d.trajet))
    }

    @Test fun lesBornesSontAcceptees() {
        assertTrue(ordre("""{"id":"o-4","at":5,"kind":"destination","value":"car","nom":"Pôle","lat":90,"lon":180}""") is Event.Order)
        assertTrue(ordre("""{"id":"o-5","at":5,"kind":"destination","value":"car","nom":"Pôle","lat":-90,"lon":-180}""") is Event.Order)
        assertTrue(ordre("""{"id":"o-6","at":5,"kind":"destination","value":"car","nom":"${"a".repeat(120)}","lat":0,"lon":0}""") is Event.Order)
    }

    @Test fun unOrdreMalFormeEstSeulementAcquitteEtNote() {
        val mauvais = listOf(
            """"value":"plane","nom":"Gare","lat":48.8,"lon":2.3""",
            """"nom":"Gare","lat":48.8,"lon":2.3""",
            """"value":"car","lat":48.8,"lon":2.3""",
            """"value":"car","nom":"   ","lat":48.8,"lon":2.3""",
            """"value":"car","nom":"${"a".repeat(121)}","lat":48.8,"lon":2.3""",
            """"value":"car","nom":"Gare","lat":"48.8","lon":2.3""",
            """"value":"car","nom":"Gare","lat":90.0001,"lon":2.3""",
            """"value":"car","nom":"Gare","lat":48.8,"lon":-180.5""",
            """"value":"car","nom":"Gare","lon":2.3""",
            """"value":"car","nom":42,"lat":48.8,"lon":2.3""",
            """"value":"car","nom":"Gare","lat":48.8,"lon":null""",
        )
        mauvais.forEachIndexed { i, champs ->
            assertEquals(champs, Event.Ignored("m-$i"), ordre("""{"id":"m-$i","at":5,"kind":"destination",$champs}"""))
        }
        assertEquals(mauvais.size, notes.size)
        // Le journal ne garde ni le nom ni la position (vie privée) : seulement que l'ordre est mal formé.
        assertTrue(notes.all { it == TrajetsDemandes.MAL_FORME })
    }

    @Test fun lesExtrasDeLIntentionSontRelusAvecLeJetonDuProcessus() {
        val j = TrajetsDemandes.jeton
        val t = TrajetDemande("Gare", PointGeo(48.8, 2.3), ModeTrajet.VELO)
        assertEquals(t, TrajetsDemandes.depuisExtras(j, "Gare", 48.8, 2.3, "bicycle"))
        // Sans le bon jeton (une autre application qui ouvre Explorer, ou une notification d'un processus précédent) : rien.
        assertNull(TrajetsDemandes.depuisExtras(null, "Gare", 48.8, 2.3, "bicycle"))
        assertNull(TrajetsDemandes.depuisExtras("autre", "Gare", 48.8, 2.3, "bicycle"))
        // Les mêmes bornes que l'ordre.
        assertNull(TrajetsDemandes.depuisExtras(j, "Gare", 91.0, 2.3, "bicycle"))
        assertNull(TrajetsDemandes.depuisExtras(j, "Gare", Double.NaN, 2.3, "bicycle"))
        assertNull(TrajetsDemandes.depuisExtras(j, "", 48.8, 2.3, "bicycle"))
        assertNull(TrajetsDemandes.depuisExtras(j, "Gare", 48.8, 2.3, "trottinette"))
        assertNull(TrajetsDemandes.depuisExtras(j, "Gare", null, 2.3, "car"))
        assertTrue(j.length >= 32)
    }

    @Test fun seulUnTelephoneMontreLaNotification() {
        assertTrue(work.igor.commun.DeviceRules.destination("telephone"))
        assertTrue(work.igor.commun.DeviceRules.destination("tout"))
        org.junit.Assert.assertFalse(work.igor.commun.DeviceRules.destination("tablette"))
        org.junit.Assert.assertFalse(work.igor.commun.DeviceRules.destination("autoradio"))
        org.junit.Assert.assertFalse(work.igor.commun.DeviceRules.destination(null))
    }
}
