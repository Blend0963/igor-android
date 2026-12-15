package work.igor.commun

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RID = "3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c"

private fun req(nom: String, args: String, id: String = RID, at: Long = 1_000, expire: Long = 21_000): ActionRequest =
    Actions.request(Json.parseToJsonElement("""{"id":"$id","nom":"$nom","arguments":$args,"at":$at,"expire":$expire}""").jsonObject)!!

private fun id(i: Int) = "3f2b8c1e-5a7d-4e2f-9b1c-%012d".format(i)

/** The third security review: the phone's own guards (SMS, calls, requests, state for the car radio). */
class Review3DispatcherTest {
    private val sent = mutableListOf<Pair<String, ActionOutcome>>()
    private var now = 2_000L
    private var caps = setOf(Capability.Sms, Capability.Notifications, Capability.Calls)
    private val ran = mutableListOf<PhoneAction>()

    private fun dispatcher(
        limit: SmsLimit = SmsLimit(clock = { now }),
        calls: SmsLimit = CallGuard.quota(null, clock = { now }),
        seen: SeenIds = SeenIds(200),
        onSeen: (SeenIds) -> Unit = {},
        parts: (String) -> Int = Actions::smsParts,
        emergency: (String) -> Boolean = { false },
        run: suspend (PhoneAction) -> ActionOutcome = { ran += it; ActionOutcome.Ok(JsonObject(emptyMap())) },
    ) = ActionDispatcher(
        capabilities = { caps }, execute = run, reply = { id, o -> sent += id to o }, siteNow = { now },
        smsLimit = limit, timeoutMs = 50, smsParts = parts, seen = seen, onSeen = onSeen,
        callLimit = calls, isEmergency = emergency,
    )

    private fun lastError() = (sent.last().second as ActionOutcome.Err).error

    @Test fun `a reply to a notification counts in the same ten an hour as the SMS`() = runTest {
        val d = dispatcher()
        repeat(6) { i -> d.handle(req("sms_envoyer", """{"numero":"0612345678","texte":"m$i"}""", id(i))) }
        repeat(4) { i -> d.handle(req("notification_repondre", """{"cle":"k","texte":"r$i"}""", id(10 + i))) }
        assertEquals(10, ran.size)
        d.handle(req("notification_repondre", """{"cle":"k","texte":"une de trop"}""", id(20)))
        assertEquals(ActionError.Limit, lastError())
        d.handle(req("sms_envoyer", """{"numero":"0612345678","texte":"une de trop"}""", id(21)))
        assertEquals(ActionError.Limit, lastError())
        assertEquals(10, ran.size)
    }

    @Test fun `a long SMS counts each of its parts`() = runTest {
        val d = dispatcher(parts = { 4 })
        d.handle(req("sms_envoyer", """{"numero":"0612345678","texte":"long"}""", id(1)))
        d.handle(req("sms_envoyer", """{"numero":"0612345678","texte":"long"}""", id(2)))
        // 8 parts taken: a third of 4 would pass ten.
        d.handle(req("sms_envoyer", """{"numero":"0612345678","texte":"long"}""", id(3)))
        assertEquals(ActionError.Limit, lastError())
        assertEquals(2, ran.size)
    }

    @Test fun `the parts of an SMS, as the network cuts them`() {
        assertEquals(1, Actions.smsParts("a".repeat(160)))
        assertEquals(2, Actions.smsParts("a".repeat(161)))
        assertEquals(4, Actions.smsParts("a".repeat(480)))
        // An accent the GSM alphabet lacks: 70 by part, 67 once cut.
        assertEquals(1, Actions.smsParts("ç".repeat(70)))
        assertEquals(2, Actions.smsParts("ç".repeat(71)))
        assertEquals(8, Actions.smsParts("ê".repeat(480)))
    }

    @Test fun `a timeout never gives the place back, a failure gives back its own only`() = runTest {
        val limit = SmsLimit(clock = { now })
        dispatcher(limit = limit) { delay(10_000); ActionOutcome.Ok(JsonObject(emptyMap())) }
            .handle(req("sms_envoyer", """{"numero":"0612345678","texte":"m"}""", id(1)))
        assertEquals(ActionError.Timeout, lastError())
        assertEquals(1, limit.encode().split(',').size)
        // Taken at another time, then failed: its own time goes, not the timed out one.
        now = 3_000
        dispatcher(limit = limit) { ActionOutcome.Err(ActionError.Failed, "réseau") }
            .handle(req("sms_envoyer", """{"numero":"0612345678","texte":"m"}""", id(2)))
        assertEquals("2000", limit.encode())
        // Broken (thrown): it may have gone, the place is kept.
        dispatcher(limit = limit) { error("boum") }.handle(req("sms_envoyer", """{"numero":"0612345678","texte":"m"}""", id(3)))
        assertEquals("2000,3000", limit.encode())
    }

    @Test fun `giving back takes this request's times only`() {
        var t = 1L
        val l = SmsLimit(clock = { t })
        val a = l.take(2)!!
        t = 5
        val b = l.take(1)!!
        l.giveBack(a)
        assertEquals("5", l.encode())
        l.giveBack(b)
        assertEquals("", l.encode())
        assertNull(SmsLimit(clock = { t }).take(11))
    }

    @Test fun `a request dated more than a minute ahead is refused`() = runTest {
        now = 2_000
        val d = dispatcher()
        d.handle(req("etat", "{}", id(1), at = 2_000 + 61_000, expire = 2_000 + 61_000 + 20_000))
        assertEquals(ActionError.Invalid, lastError())
        assertTrue(ran.isEmpty())
        d.handle(req("etat", "{}", id(2), at = 2_000 + 59_000, expire = 2_000 + 59_000 + 20_000))
        assertTrue(sent.last().second is ActionOutcome.Ok)
    }

    @Test fun `the ids already seen are kept between runs, the last 200`() = runTest {
        var kept: String? = null
        val d1 = dispatcher(onSeen = { kept = it.encode() })
        d1.handle(req("etat", "{}", id(1)))
        assertEquals(1, ran.size)
        val d2 = dispatcher(seen = SeenIds.decode(kept, 200))
        d2.handle(req("etat", "{}", id(1)))
        assertEquals(1, ran.size)
        val many = SeenIds(200)
        repeat(250) { many.add(id(it)) }
        assertEquals(200, SeenIds.decode(many.encode(), 200).encode().split(',').size)
    }

    @Test fun `no emergency call, ever, and five calls in ten minutes`() = runTest {
        val d = dispatcher()
        for ((i, n) in listOf("112", "15", "17", "18", "114", "115", "119", "116000", "191", "196", "197", "1 1 2", "+112").withIndex()) {
            d.handle(req("appeler", """{"numero":"$n"}""", id(100 + i)))
            val e = sent.last().second as ActionOutcome.Err
            assertEquals(n, ActionError.Refused, e.error)
            assertEquals("Igor ne passe pas d'appel d'urgence : appelez vous-même.", e.message)
        }
        // Android's own list as well.
        dispatcher(emergency = { it == "0999" }).handle(req("appeler", """{"numero":"0999"}""", id(200)))
        assertEquals(ActionError.Refused, lastError())
        assertTrue(ran.isEmpty())
        repeat(5) { i -> d.handle(req("appeler", """{"numero":"0612345678"}""", id(i))) }
        assertEquals(5, ran.size)
        d.handle(req("appeler", """{"numero":"0612345678"}""", id(9)))
        assertEquals(ActionError.Limit, lastError())
        now += 600_001
        d.handle(req("appeler", """{"numero":"0612345678"}""", id(10), at = now, expire = now + 20_000))
        assertEquals(6, ran.size)
    }

    @Test fun `the call quota is kept between runs`() {
        var t = 0L
        val q = CallGuard.quota(null, clock = { t })
        repeat(5) { assertNotNull(q.take()) }
        assertNull(CallGuard.quota(q.encode(), clock = { t }).take())
        t = 600_001
        assertNotNull(CallGuard.quota(q.encode(), clock = { t }).take())
    }
}

class Review3WireTest {
    @Test fun `the phone's state goes to the car radio only while in the car, then once empty`() {
        val s = PhoneState(CallInfo(CallStatus.Ringing, "0612", "Paul"), MediaInfo("Spotify", "Titre", "Artiste", true))
        // Hors de la voiture, rien à dire (état vide, sans appel) tant que rien n'est parti.
        assertNull(CarReport.next(inCar = false, current = CarReport.EMPTY, last = null))
        assertEquals(s, CarReport.next(inCar = true, current = s, last = null))
        assertNull(CarReport.next(inCar = true, current = s, last = s))
        // Rien n'a changé, mais une minute est passée : il repart (l'autoradio qui se reconnecte le retrouve).
        assertNull(CarReport.next(inCar = true, current = s, last = s, depuisMs = 59_999))
        assertEquals(s, CarReport.next(inCar = true, current = s, last = s, depuisMs = 60_000))
        // Hors de la voiture : jamais de rappel.
        assertNull(CarReport.next(inCar = false, current = CarReport.EMPTY, last = CarReport.EMPTY, depuisMs = 600_000))
        // Out of the car: once empty, then nothing.
        val empty = CarReport.next(inCar = false, current = CarReport.EMPTY, last = s)!!
        assertEquals(CallInfo(CallStatus.None, null, null), empty.call)
        assertEquals(MediaInfo(null, null, null, false), empty.media)
        assertNull(CarReport.next(inCar = false, current = CarReport.EMPTY, last = empty))
        // Sur le fil : un objet vide (ni appel ni musique), que l'autoradio lit « absent ».
        assertEquals("{}", String(PhoneStateWire.body(empty)))
    }

    @Test fun `hors de la voiture, l'appel part des qu'il change, sans musique ni messages, puis sa fin`() {
        val aucun = CallInfo(CallStatus.None, null, null)
        val sonne = CallInfo(CallStatus.Ringing, "0612", "Paul")
        val enCours = CallInfo(CallStatus.InCall, "0612", "Paul")
        val rien = MediaInfo(null, null, null, false)
        // Rien ne se passe, rien ne part.
        assertEquals(CarReport.EMPTY, CarReport.horsVoiture(aucun, null))
        assertNull(CarReport.next(false, CarReport.horsVoiture(aucun, null), null))
        // Le téléphone sonne : l'état part, avec l'appel et sans musique, non « absent ».
        val s1 = CarReport.next(false, CarReport.horsVoiture(sonne, null), null)!!
        assertEquals(PhoneState(sonne, rien), s1)
        assertEquals(false, s1.absent)
        assertEquals("sonne", PhoneStateWire.body(s1).decodeToString().substringAfter("\"etat\":\"").substringBefore("\""))
        // Pas de renvoi sans changement, même une heure plus tard (le rappel d'une minute est pour la voiture).
        assertNull(CarReport.next(false, CarReport.horsVoiture(sonne, s1), s1, depuisMs = 3_600_000))
        // On décroche : nouvel état.
        val s2 = CarReport.next(false, CarReport.horsVoiture(enCours, s1), s1)!!
        assertEquals(enCours, s2.call)
        // On raccroche : d'abord « aucun » (non absent), puis l'état vide, puis rien.
        val s3 = CarReport.next(false, CarReport.horsVoiture(aucun, s2), s2)!!
        assertEquals(PhoneState(aucun, rien), s3)
        assertEquals(CarReport.EMPTY, CarReport.horsVoiture(aucun, s3))
        assertEquals(CarReport.EMPTY, CarReport.next(false, CarReport.horsVoiture(aucun, s3), s3))
        assertNull(CarReport.next(false, CarReport.horsVoiture(aucun, CarReport.EMPTY), CarReport.EMPTY))
    }

    @Test fun `phone actions belong to the telephone role only`() {
        assertTrue(DeviceRules.phoneActions(DeviceRules.PHONE))
        for (r in listOf(null, "", "tablette", "autoradio", "admin", "proprietaire", "inconnu")) assertFalse("$r", DeviceRules.phoneActions(r))
    }

    @Test fun `a picture is cut down to 1920 px a side, refused past 40 Mpx`() {
        assertEquals(1, ImageSampling.sample(1920, 1080))
        assertEquals(2, ImageSampling.sample(3840, 2160))
        assertEquals(4, ImageSampling.sample(4000, 7000))
        assertEquals(16, ImageSampling.sample(16_000, 2_000))
        assertNull(ImageSampling.sample(8000, 6000))
        assertNull(ImageSampling.sample(10_000, 5_000))
        assertNull(ImageSampling.sample(0, 10))
        assertNull(ImageSampling.sample(-1, 10))
    }

    @Test fun `a link in markdown shows where it goes`() {
        val md = markdown("[ma banque](https://exemple.fr/connexion) et https://site.example/page et [https://a.b/c](https://a.b/c)")
        val links = md[0].spans.filter { it.link != null }
        assertEquals("ma banque (exemple.fr)", links[0].text)
        assertEquals("https://site.example/page", links[1].text)
        assertEquals("https://a.b/c", links[2].text)
    }

    @Test fun `a notification's text is cut at 900 with an ellipsis`() {
        val n = Results.notifications(listOf(NotificationEntry("k", "A", "T", "x".repeat(2_000), 1, false), NotificationEntry("k2", "A", "T", "court", 1, false)))
        val t = n["notifications"]!!.jsonArray[0].jsonObject["texte"]!!.jsonPrimitive.content
        assertEquals(900, t.length)
        assertTrue(t.endsWith("…"))
        assertEquals("court", n["notifications"]!!.jsonArray[1].jsonObject["texte"]!!.jsonPrimitive.content)
    }

    @Test fun `a long list is shortened to fit the answer rather than lost`() {
        val list = List(20) { NotificationEntry("k$it-" + "€".repeat(290), "Appli", "€".repeat(100), "€".repeat(2_000), 1, false) }
        val b = ActionReplyWire.body(RID, ActionOutcome.Ok(Results.notifications(list)))
        assertTrue(b.size <= ActionReplyWire.MAX_BYTES)
        assertTrue(ActionReplyWire.MAX_BYTES <= 64 * 1024)
        val o = Json.parseToJsonElement(String(b)).jsonObject
        val kept = o["resultat"]!!.jsonObject["notifications"]!!.jsonArray
        assertTrue(kept.size in 1..19)
        assertTrue(kept[0].jsonObject["cle"]!!.jsonPrimitive.content.startsWith("k0-"))
        // Nothing to shorten: failed, still bounded.
        val huge = ActionReplyWire.body(RID, ActionOutcome.Ok(JsonObject(mapOf("x" to JsonPrimitive("a".repeat(70_000))))))
        assertTrue(huge.size <= ActionReplyWire.MAX_BYTES)
        assertEquals("echec", Json.parseToJsonElement(String(huge)).jsonObject["erreur"]!!.jsonPrimitive.content)
        assertTrue(JsonArray(emptyList()).isEmpty())
    }

    @Test fun `the site pairs the administrator roles itself, and nobody unlocks himself`() {
        assertEquals(
            "Un appareil administrateur s'appaire depuis la page Appareils du site, pas depuis l'application.",
            AppareilsWire.refusal(403, null, false, "admin roles are paired from the site"),
        )
        assertEquals(
            "Un appareil administrateur s'appaire depuis la page Appareils du site, pas depuis l'application.",
            AppareilsWire.refusal(403, DeviceGesture.Confirm, false, "admin roles are paired from the site"),
        )
        assertEquals("Cet appareil n'est pas administrateur.", AppareilsWire.refusal(403, DeviceGesture.Unlock, false, null))
        assertEquals("Cet appareil ne peut pas se déverrouiller lui-même : faites-le depuis un autre appareil administrateur ou depuis le site.",
            AppareilsWire.refusal(409, DeviceGesture.Unlock, true, null))
        assertEquals("Cet appareil ne peut pas se révoquer lui-même.", AppareilsWire.refusal(409, DeviceGesture.Revoke, true, null))
        assertTrue(AdminRole("telephone", true).pairedFromSite)
        assertFalse(AdminRole("tablette", false).pairedFromSite)
    }
}
