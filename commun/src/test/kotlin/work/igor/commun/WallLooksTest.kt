package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class WallLooksTest {
    private fun j(s: String): JsonElement = Json.parseToJsonElement(s)
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private val paris = ZoneId.of("Europe/Paris")
    private val now = ZonedDateTime.of(2026, 12, 3, 10, 0, 0, 0, paris)
    private val ms = now.toInstant().toEpochMilli()

    @Test fun `the journal, newest first, its badge, what was done and failed, the day in figures`() {
        val r = j("""{"entries":[
            {"at":"2026-12-02T20:00:00+01:00","words":"hier","answer":"oui","done":[],"trace":[]},
            {"at":"2026-12-03T09:00:00+01:00","words":"allume le salon","answer":"C'est fait.","done":["light.salon turn_on"],"trace":[{"step":"local","where":"local","ms":800}]},
            {"at":1796286600000,"words":"quel temps","answer":"Il pleut.","silent":true,"done":[],"trace":[{"step":"web","where":"online","ms":2000},{"step":"x","detail":"météo · échec"}]}
        ]}""")
        val states = mapOf("light.salon" to s("light.salon", "on", """{"friendly_name":"Salon"}"""))
        val look = journalLook(r, states, ms, paris)
        assertEquals(listOf("quel temps", "allume le salon", "hier"), look.rows.map { it.words })
        val failed = look.rows[0]
        assertEquals(Level.Bad, failed.level)
        assertEquals("échec · 2,0 s", failed.badge)
        assertNull(failed.answer)
        assertEquals(listOf("météo · échec"), failed.failures)
        val ok = look.rows[1]
        assertEquals("09:00", ok.time)
        assertEquals("local · 0,8 s", ok.badge)
        assertEquals(listOf("Salon allumé"), ok.chips)
        assertEquals(Triple("2", "1", "0,8 s"), look.today)
        assertEquals("Aucun échange pour l'instant.", journalLook(j("""{"entries":[]}"""), states, ms, paris).empty)
    }

    @Test fun `the news, today by the hour, older by the day, links https only`() {
        val r = j("""{"source":"AFP","items":[{"title":"Un","at":"2026-12-03T08:15:00+01:00","link":"https://ex.org/1"},
            {"title":"Deux","at":"2026-12-01T08:15:00+01:00","link":"javascript:alert(1)"},{"title":"Trois","at":"","link":""}]}""")
        val look = newsLook(r, ms, paris)
        assertEquals("AFP", look.source)
        assertEquals(NewsRow("08:15", "Un", "https://ex.org/1", false), look.rows[0])
        assertEquals(NewsRow("01/12", "Deux", null, true), look.rows[1])
        assertEquals(NewsRow("", "Trois", null, true), look.rows[2])
        assertEquals("Flux indisponible (unreachable)", newsLook(j("""{"source":"","items":[],"error":"unreachable"}"""), ms, paris).empty)
        assertEquals("Aucune dépêche.", newsLook(j("null"), ms, paris).empty)
    }

    @Test fun `the sent notifications, their channel, newest first as the service gives them`() {
        val r = j("""{"entries":[{"at":"2026-12-03T09:30:00+01:00","service":"notify.mobile_app_tel","target":"mobile_app_tel","title":"Porte","message":"**ouverte**"},
            {"at":"2026-12-02T09:30:00+01:00","service":"telegram_bot.send_message","target":"","title":"","message":"Bonjour"},
            {"at":"2026-12-02T09:00:00+01:00","service":"notify.persistent_notification","title":"Mise à jour"}]}""")
        val rows = notificationsLook(r, ms, paris)
        assertEquals(SentRow("09:30", "Porte", "**ouverte**", "téléphone", java.time.Instant.parse("2026-12-03T08:30:00Z").toEpochMilli()), rows[0])
        assertEquals(SentRow("02/12 09:30", "", "Bonjour", "telegram", java.time.Instant.parse("2026-12-02T08:30:00Z").toEpochMilli()), rows[1])
        assertEquals("ha", rows[2].channel)
    }

    @Test fun `an alarm clock found by its device, its days, when it rings next`() {
        val reg = Registry(emptyMap(), listOf("switch.r_enabled", "sensor.r_next_alarm", "sensor.r_state", "time.r_alarm_time", "button.r_snooze", "button.r_dismiss",
            "switch.r_monday", "switch.r_friday", "switch.autre_enabled").associateWith { RegEntry(null, null, null, if (it.contains("autre")) "z" else "d", null) })
        val states = listOf(s("switch.r_enabled", "on"), s("sensor.r_next_alarm", "2026-12-03T11:30:00+01:00"), s("sensor.r_state", "idle"),
            s("time.r_alarm_time", "07:30:00"), s("switch.r_monday", "on"), s("switch.r_friday", "on")).associateBy { it.entityId }
        val look = alarmClockLook(AlarmClockCard("d", null), reg, states, ms)
        assertEquals("Réveil · 07:30", look.main)
        assertEquals("lun ven · dans 1 h 30", look.sub)
        assertTrue(look.on)
        assertEquals("switch.r_enabled", look.enabled)
        assertEquals(false, look.ringing)
        val ringing = alarmClockLook(AlarmClockCard("d", "Matin"), reg, states + ("sensor.r_state" to s("sensor.r_state", "ringing")), ms)
        assertEquals("sonne", ringing.sub)
        assertEquals("button.r_snooze" to "button.r_dismiss", ringing.snooze to ringing.dismiss)
    }

    @Test fun `the clock, the time and the day`() {
        assertEquals("10:00" to "jeudi 3 décembre", clockLook(now))
    }

    @Test fun `the standby sentence, the figures and the lights`() {
        val card = StandbyCard(listOf(Glance("weather.m", "Dehors", null, null), Glance("sensor.t", "Dedans", null, null)), listOf(Dot("light.s", "Salon")),
            listOf(Watch("binary_sensor.cle", listOf("off"), "La clé n'est pas là.")), listOf(Phrase("sensor.demain", "Demain : {}°.")), null)
        val states = listOf(s("weather.m", "rainy", """{"temperature":6.4}"""), s("sensor.t", "21.35", """{"unit_of_measurement":"°C"}"""),
            s("light.s", "on"), s("binary_sensor.cle", "on"), s("sensor.demain", "4")).associateBy { it.entityId }
        val calm = standbyLook(card, states)
        assertEquals(listOf("Tout va bien à la maison.", "Demain : 4°."), calm.sentences)
        assertEquals(listOf(Triple("Dehors", "6°", ""), Triple("Dedans", "21,4", "°")), calm.glance)
        assertEquals(listOf("Salon" to true), calm.dots)
        val wrong = standbyLook(card, states + ("binary_sensor.cle" to s("binary_sensor.cle", "off")))
        assertEquals(listOf("La clé n'est pas là."), wrong.sentences)
    }

    @Test fun `points spread on even steps, the last value held`() {
        val pts = listOf(Point(0, 1.0, "1"), Point(1800_000, 3.0, "3"), Point(2700_000, null, "unavailable"))
        assertEquals(listOf(1.0, 3.0, 3.0), resample(pts, 1, 3, 3600_000))
        assertEquals(emptyList<Double>(), resample(emptyList(), 1, 3, 3600_000))
    }

    @Test fun `the day's power, hour by hour, and its energy`() {
        val midnight = now.toLocalDate().atStartOfDay(paris).toInstant().toEpochMilli()
        val stats = listOf(Stat(midnight, 500.0, null, null, null), Stat(midnight + 3_600_000, 1500.0, null, null, null), Stat(midnight - 3_600_000, 99.0, null, null, null))
        val day = energyDay(stats, "W", ms, paris)
        assertEquals(500.0, day.hours[0]!!, 0.0)
        assertEquals(1500.0, day.hours[1]!!, 0.0)
        assertNull(day.hours[2])
        assertEquals("aujourd'hui 2,0 kWh", day.total)
        assertEquals(9, day.current)
    }

    @Test fun `history lines on their own scale, percentages from 0 to 100`() {
        val sc = historyScales(listOf(listOf(2.0, 20.0), listOf(500.0, 900.0)), allPercent = false, shared = false)
        assertEquals(0.0, sc[0].first, 0.0)
        assertTrue(sc[1].first in 460.0..500.0)
        assertEquals(listOf(0.0 to 100.0, 0.0 to 100.0), historyScales(listOf(listOf(10.0), listOf(50.0)), allPercent = true, shared = false))
    }
}
