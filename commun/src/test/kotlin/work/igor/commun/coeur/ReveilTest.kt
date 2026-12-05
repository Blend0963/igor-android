package work.igor.commun.coeur

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.RegEntry
import work.igor.commun.Registry

/** Le réveil (intégration Alarm Clocks, comme la tuile `alarm` du mur) : entités inventées. */
class ReveilTest {
    private fun e(device: String?, nom: String = "Réveil") = RegEntry(null, null, null, device, nom)
    private val reg = Registry(emptyMap(), mapOf(
        "switch.reveil_chambre_enabled" to e("dev1", "Réveil de la chambre"),
        "time.reveil_chambre_alarm_time" to e("dev1", "Réveil de la chambre"),
        "sensor.reveil_chambre_next_alarm" to e("dev1", "Réveil de la chambre"),
        "sensor.reveil_chambre_state" to e("dev1", "Réveil de la chambre"),
        "button.reveil_chambre_snooze" to e("dev1", "Réveil de la chambre"),
        "button.reveil_chambre_dismiss" to e("dev1", "Réveil de la chambre"),
        "switch.reveil_chambre_monday" to e("dev1", "Réveil de la chambre"),
        "switch.reveil_chambre_friday" to e("dev1", "Réveil de la chambre"),
        "switch.reveil_chambre_sunday" to e("dev1", "Réveil de la chambre"),
        "light.salon" to e("dev2", "Salon"),
        "switch.prise_enabled" to e("dev3", "Prise"),
    ))

    private fun st(id: String, s: String, attrs: Map<String, String> = emptyMap()) =
        id to EntityState(id, s, JsonObject(attrs.mapValues { JsonPrimitive(it.value) }))

    private val etats = mapOf(
        st("switch.reveil_chambre_enabled", "on"),
        st("time.reveil_chambre_alarm_time", "07:30:00"),
        st("sensor.reveil_chambre_next_alarm", "2026-12-07T07:30:00+01:00"),
        st("sensor.reveil_chambre_state", "off"),
        st("switch.reveil_chambre_monday", "on"),
        st("switch.reveil_chambre_friday", "on"),
        st("switch.reveil_chambre_sunday", "off"),
    )

    @Test fun `an alarm clock is found by its time entity, the rest by its device`() {
        val r = Reveils.trouve(reg)
        assertEquals(1, r.size)
        val a = r[0]
        assertEquals("dev1", a.appareil)
        assertEquals("Réveil de la chambre", a.nom)
        assertEquals("switch.reveil_chambre_enabled", a.actif)
        assertEquals("time.reveil_chambre_alarm_time", a.heure)
        assertEquals(mapOf(1 to "switch.reveil_chambre_monday", 5 to "switch.reveil_chambre_friday", 7 to "switch.reveil_chambre_sunday"), a.jours)
        assertEquals("button.reveil_chambre_snooze", a.repeter)
    }

    @Test fun `its state reads the time, the days and whether it rings`() {
        val a = Reveils.trouve(reg)[0]
        val s = Reveils.etat(a, etats::get)
        assertEquals(EtatReveil(actif = true, heure = "07:30", jours = setOf(1, 5), sonne = false), s)
        assertEquals("lun, ven", Reveils.joursTexte(s.jours))
        assertEquals("tous les jours", Reveils.joursTexte((1..7).toSet()))
        assertEquals("aucun jour", Reveils.joursTexte(emptySet()))
    }

    @Test fun `changing it makes only the calls needed, through the ordinary services`() {
        val a = Reveils.trouve(reg)[0]
        val avant = EtatReveil(true, "07:30", setOf(1, 5), false)
        val apres = EtatReveil(false, "06:45", setOf(1, 7), false)
        val appels = Reveils.appels(a, avant, apres)
        assertEquals(listOf(
            "switch.turn_off switch.reveil_chambre_enabled",
            "time.set_value time.reveil_chambre_alarm_time",
            "switch.turn_off switch.reveil_chambre_friday",
            "switch.turn_on switch.reveil_chambre_sunday",
        ), appels.map { "${it.service} ${it.entityId}" })
        assertEquals(JsonPrimitive("06:45:00"), appels[1].data["time"])
        assertTrue(Reveils.appels(a, avant, avant).isEmpty())
    }

    @Test fun `an hour that is not one is never sent`() {
        val a = Reveils.trouve(reg)[0]
        assertNull(Reveils.heure("25:61"))
        assertEquals("06:05", Reveils.heure("6:5"))
        val appels = Reveils.appels(a, EtatReveil(true, "07:30", emptySet(), false), EtatReveil(true, "nuit", emptySet(), false))
        assertTrue(appels.isEmpty())
    }
}
