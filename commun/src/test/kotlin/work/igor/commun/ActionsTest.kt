package work.igor.commun

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

private const val AID = "3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c"

private fun sse(event: String, data: String): Event? {
    val p = SseParser()
    p.feed("event: $event")
    p.feed("data: $data")
    return p.feed("")
}

private fun action(nom: String, args: String, at: Long = 1_000, expire: Long = 21_000): ActionRequest =
    (sse("action", """{"id":"$AID","nom":"$nom","arguments":$args,"at":$at,"expire":$expire}""") as Event.Action).request

private fun json(b: ByteArray) = Json.parseToJsonElement(String(b)).jsonObject

/** The closed list of actions (contrat § 3), read strictly. */
class ActionDecodeTest {
    @Test fun `every action of the contract is known, with its capability`() {
        val names = ActionName.entries.map { it.wire }
        assertEquals(33, names.size)
        assertEquals(names.size, names.toSet().size)
        assertEquals(Capability.Calls, ActionName.of("appeler")!!.capability)
        assertEquals(Capability.CallLog, ActionName.of("appels_journal")!!.capability)
        assertEquals(Capability.Timer, ActionName.of("reveil_prochain")!!.capability)
        assertNull(ActionName.of("etat")!!.capability)
        assertNull(ActionName.of("formater_le_telephone"))
        assertEquals(
            setOf("contacts_chercher", "appeler", "appel_repondre", "appel_raccrocher", "appel_en_cours", "medias", "medias_etat", "appels_journal",
                "trajet_aller", "trajet_etape", "trajet_choisir", "trajet_arreter", "trajet_ouvrir", "trajet_carte", "trajet_etapes", "trajet_contourner", "message_repondre", "message_lu"),
            ActionName.entries.filter { it.remote }.map { it.wire }.toSet(),
        )
        assertEquals(
            listOf("contacts", "appels", "journal_appels", "sms", "notifications", "son", "minuteur", "agenda", "medias", "lampe", "applications", "telecommande"),
            Capability.entries.map { it.wire },
        )
    }

    @Test fun `the arguments are read as the contract writes them`() {
        assertEquals(PhoneAction.Contacts("Paul"), action("contacts_chercher", """{"requete":"Paul"}""").action)
        assertEquals(PhoneAction.Dial("+33 6 12 34 56 78"), action("appeler", """{"numero":"+33 6 12 34 56 78"}""").action)
        assertEquals(PhoneAction.Pickup(), action("appel_repondre", "{}").action)
        assertEquals(PhoneAction.Dial("0612345678", true), action("appeler", """{"numero":"0612345678","hautParleur":true}""").action)
        assertEquals(PhoneAction.Dial("0612345678", false), action("appeler", """{"numero":"0612345678","hautParleur":false}""").action)
        assertEquals(PhoneAction.Pickup(true), action("appel_repondre", """{"hautParleur":true}""").action)
        assertEquals(PhoneAction.Pickup(false), action("appel_repondre", """{"hautParleur":false}""").action)
        assertEquals("appeler" to """{"numero":"0612","hautParleur":true}""", Actions.encode(PhoneAction.Dial("0612", true)).let { it.first to it.second.toString() })
        assertEquals("""{}""", Actions.encode(PhoneAction.Pickup()).second.toString())
        assertEquals(PhoneAction.HangUp, action("appel_raccrocher", "{}").action)
        assertEquals(PhoneAction.CurrentCall, action("appel_en_cours", "{}").action)
        assertEquals(PhoneAction.CallLog(10), action("appels_journal", "{}").action)
        assertEquals(PhoneAction.CallLog(3), action("appels_journal", """{"limite":3}""").action)
        assertEquals(PhoneAction.SendSms("0612345678", "J'arrive"), action("sms_envoyer", """{"numero":"0612345678","texte":"J'arrive"}""").action)
        assertEquals(PhoneAction.ReadSms(null, 5), action("sms_lire", "{}").action)
        assertEquals(PhoneAction.ReadSms("0612345678", 2), action("sms_lire", """{"numero":"0612345678","limite":2}""").action)
        assertEquals(PhoneAction.ReadNotifications("WhatsApp", 10), action("notifications_lire", """{"application":"WhatsApp"}""").action)
        assertEquals(PhoneAction.ReplyNotification("0|com.whatsapp|1|x|10", "J'arrive"), action("notification_repondre", """{"cle":"0|com.whatsapp|1|x|10","texte":"J'arrive"}""").action)
        assertEquals(PhoneAction.ClearNotifications(null), action("notifications_vider", "{}").action)
        assertEquals(PhoneAction.SetSound(SoundMode.Vibrate, null, 40), action("son_regler", """{"mode":"vibreur","medias":40}""").action)
        assertEquals(PhoneAction.Timer(300, "pâtes"), action("minuteur", """{"secondes":300,"nom":"pâtes"}""").action)
        assertEquals(PhoneAction.SetAlarm(7, 30, null, listOf(1, 2, 3, 4, 5)), action("reveil_regler", """{"heure":7,"minute":30,"jours":[1,2,3,4,5]}""").action)
        assertEquals(PhoneAction.NextAlarm, action("reveil_prochain", "{}").action)
        assertEquals(PhoneAction.ReadCalendar(0, 86_400_000), action("agenda_lire", """{"debut":0,"fin":86400000}""").action)
        assertEquals(PhoneAction.CreateEvent("Dentiste", 1_000, 2_000, "Lyon", false), action("agenda_creer", """{"titre":"Dentiste","debut":1000,"fin":2000,"lieu":"Lyon"}""").action)
        assertEquals(PhoneAction.Media(MediaCommand.Next), action("medias", """{"commande":"suivant"}""").action)
        assertEquals(PhoneAction.MediaState, action("medias_etat", "{}").action)
        assertEquals(PhoneAction.Torch(true), action("lampe", """{"allumee":true}""").action)
        assertEquals(PhoneAction.OpenApp("Spotify"), action("application_ouvrir", """{"nom":"Spotify"}""").action)
        assertEquals(PhoneAction.State, action("etat", "{}").action)
    }

    @Test fun `anything outside the contract is invalid, never guessed`() {
        val bad = listOf(
            "inconnue" to "{}",
            "contacts_chercher" to """{"requete":""}""",
            "contacts_chercher" to """{"requete":"${"a".repeat(61)}"}""",
            "contacts_chercher" to """{"requete":"Paul","en_plus":1}""",
            "contacts_chercher" to """{"requete":12}""",
            // No service code (USSD) nor letters as a number.
            "appeler" to """{"numero":"*#06#"}""",
            "appeler" to """{"numero":"tel:0612"}""",
            "appeler" to """{"numero":"1"}""",
            "appel_repondre" to """{"x":1}""",
            "appel_repondre" to """{"hautParleur":"oui"}""",
            "appeler" to """{"numero":"0612345678","hautParleur":1}""",
            "appels_journal" to """{"limite":21}""",
            "appels_journal" to """{"limite":2.5}""",
            "appels_journal" to """{"limite":"3"}""",
            "sms_envoyer" to """{"numero":"0612345678","texte":"${"a".repeat(481)}"}""",
            "sms_envoyer" to """{"numero":"0612345678","texte":" "}""",
            "sms_lire" to """{"limite":11}""",
            "notifications_lire" to """{"limite":0}""",
            "notification_repondre" to """{"cle":"k"}""",
            "son_regler" to """{"mode":"fort"}""",
            "son_regler" to """{"sonnerie":101}""",
            "minuteur" to """{"secondes":0}""",
            "minuteur" to """{"secondes":86401}""",
            "minuteur" to """{"secondes":60,"nom":"${"a".repeat(41)}"}""",
            "reveil_regler" to """{"heure":24,"minute":0}""",
            "reveil_regler" to """{"heure":7,"minute":0,"jours":[0]}""",
            "reveil_regler" to """{"heure":7,"minute":0,"jours":[1,1]}""",
            "agenda_lire" to """{"debut":0,"fin":${32L * 86_400_000}}""",
            "agenda_lire" to """{"debut":10,"fin":5}""",
            "agenda_creer" to """{"titre":"","debut":1,"fin":2}""",
            "agenda_creer" to """{"titre":"a","debut":3,"fin":2}""",
            "medias" to """{"commande":"avance_rapide"}""",
            "lampe" to """{"allumee":"oui"}""",
            "application_ouvrir" to """{"nom":"${"a".repeat(41)}"}""",
            "etat" to """{"x":true}""",
        )
        for ((nom, args) in bad) assertNull("$nom $args", action(nom, args).action)
        // Arguments that are not an object: invalid as well.
        assertNull((sse("action", """{"id":"$AID","nom":"etat","arguments":[],"at":1,"expire":2}""") as Event.Action).request.action)
    }

    @Test fun `an action without a readable id is dropped, and its life is at most 20 s`() {
        assertNull(sse("action", """{"id":"../x","nom":"etat","arguments":{},"at":1,"expire":2}"""))
        assertNull(sse("action", """{"nom":"etat","arguments":{},"at":1,"expire":2}"""))
        assertNull(sse("action", "pas du json"))
        val r = action("etat", "{}", at = 1_000, expire = 21_000)
        assertFalse(r.expired(20_999))
        assertTrue(r.expired(21_001))
        // A life longer than the contract's, or none: refused as invalid (answered, never followed).
        assertNull(action("etat", "{}", at = 1_000, expire = 60_000).action)
        assertNull(action("etat", "{}", at = 1_000, expire = 1_000).action)
        val noTime = (sse("action", """{"id":"$AID","nom":"etat","arguments":{}}""") as Event.Action).request
        assertNull(noTime.action)
    }

    @Test fun `the arguments are written back as they are read (the car radio sends them)`() {
        val all = listOf(
            PhoneAction.Contacts("Paul"), PhoneAction.Dial("0612345678"), PhoneAction.Pickup(), PhoneAction.HangUp, PhoneAction.CurrentCall,
            PhoneAction.CallLog(4), PhoneAction.Media(MediaCommand.Toggle), PhoneAction.MediaState,
            PhoneAction.SetAlarm(6, 5, "Lever", listOf(6, 7)), PhoneAction.SetSound(SoundMode.DoNotDisturb, 0, 100),
            PhoneAction.CreateEvent("Réunion", 1, 2, null, true),
        )
        for (a in all) {
            val (nom, args) = Actions.encode(a)
            assertEquals(a, Actions.decode(nom, args))
        }
    }
}

/** What the phone answers (/reponse), and the results' shapes. */
class ActionReplyTest {
    @Test fun `an answer carries the id, ok and the result, or the error's code`() {
        val ok = json(ActionReplyWire.body(AID, ActionOutcome.Ok(JsonObject(mapOf("a" to JsonPrimitive(1))))))
        assertEquals(AID, ok["id"]!!.jsonPrimitive.content)
        assertTrue(ok["ok"]!!.jsonPrimitive.boolean)
        assertEquals(1L, ok["resultat"]!!.jsonObject["a"]!!.jsonPrimitive.long)
        val no = json(ActionReplyWire.body(AID, ActionOutcome.Err(ActionError.Refused, "Capacité éteinte")))
        assertFalse(no["ok"]!!.jsonPrimitive.boolean)
        assertEquals("refuse", no["erreur"]!!.jsonPrimitive.content)
        assertEquals("Capacité éteinte", no["message"]!!.jsonPrimitive.content)
        assertNull(json(ActionReplyWire.body(AID, ActionOutcome.Err(ActionError.Invalid)))["message"])
        assertEquals(listOf("hors_ligne", "delai", "refuse", "introuvable", "invalide", "limite", "echec", "pas_de_reponse"), ActionError.entries.map { it.wire })
    }

    @Test fun `an answer never passes the site's 64 KB`() {
        val huge = ActionOutcome.Ok(JsonObject(mapOf("x" to JsonPrimitive("a".repeat(70_000)))))
        val b = ActionReplyWire.body(AID, huge)
        assertTrue(b.size <= 64 * 1024)
        assertEquals("echec", json(b)["erreur"]!!.jsonPrimitive.content)
    }

    @Test fun `the results, as the contract writes them, bounded`() {
        val contacts = Results.contacts(List(12) { Contact("Paul $it", listOf(ContactNumber("0612", "mobile"))) })
        assertEquals(10, contacts["contacts"]!!.jsonArray.size)
        val c0 = contacts["contacts"]!!.jsonArray[0].jsonObject
        assertEquals("Paul 0", c0["nom"]!!.jsonPrimitive.content)
        assertEquals("mobile", c0["numeros"]!!.jsonArray[0].jsonObject["type"]!!.jsonPrimitive.content)

        val log = Results.callLog(listOf(CallLogEntry("0612", null, CallKind.Missed, 5, 0)))
        val l0 = log["appels"]!!.jsonArray[0].jsonObject
        assertEquals("manque", l0["type"]!!.jsonPrimitive.content)
        assertNull(l0["nom"])
        assertEquals(0L, l0["duree_s"]!!.jsonPrimitive.long)

        val call = Results.call(CallInfo(CallStatus.Ringing, "0612", "Paul"))
        assertEquals("sonne", call["etat"]!!.jsonPrimitive.content)
        assertEquals(setOf("etat"), Results.call(CallInfo(CallStatus.None, null, null)).keys)

        val notes = Results.notifications(listOf(NotificationEntry("k", "WhatsApp", "Paul", "x".repeat(2_000), 9, true)))
        val n0 = notes["notifications"]!!.jsonArray[0].jsonObject
        assertTrue(n0["repondre"]!!.jsonPrimitive.boolean)
        assertTrue(n0["texte"]!!.jsonPrimitive.content.length <= 900)

        val events = Results.calendar(List(60) { CalendarEvent("R$it", 1, 2, null, false) })
        assertEquals(50, events["evenements"]!!.jsonArray.size)
        assertEquals(setOf("titre", "debut", "fin", "journee"), events["evenements"]!!.jsonArray[0].jsonObject.keys)

        val media = Results.media(MediaInfo("Spotify", "Titre", null, true))
        assertEquals(setOf("application", "titre", "lecture"), media.keys)

        val sound = Results.sound(SoundState(SoundMode.Normal, 50, 30))
        assertEquals("normal", sound["mode"]!!.jsonPrimitive.content)

        val state = Results.state(PhoneStatus(80, true, Network.Wifi, SoundMode.Silent, listOf(Capability.Contacts, Capability.Remote)))
        assertEquals("wifi", state["reseau"]!!.jsonPrimitive.content)
        assertEquals("silencieux", state["mode_son"]!!.jsonPrimitive.content)
        assertEquals(listOf("contacts", "telecommande"), state["capacites"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(setOf("capacites"), Results.state(PhoneStatus(null, null, null, null, emptyList())).keys)

        assertEquals(setOf("at"), Results.nextAlarm(5).keys)
        assertEquals(emptySet<String>(), Results.nextAlarm(null).keys)
        assertEquals("Spotify", Results.opened("Spotify")["ouverte"]!!.jsonPrimitive.content)
        assertEquals(1, Results.sms(listOf(SmsEntry("0612", "Paul", "Salut", 3)))["sms"]!!.jsonArray.size)
    }

    @Test fun `one-time codes are never read to Igor`() {
        assertTrue(Privacy.oneTimeCode("Votre code de vérification est 482913"))
        assertTrue(Privacy.oneTimeCode("G-123456 is your Google verification code"))
        assertTrue(Privacy.oneTimeCode("Ne le communiquez à personne : 1234"))
        assertFalse(Privacy.oneTimeCode("Rendez-vous à 18 h au 12 rue des Lilas"))
        assertFalse(Privacy.oneTimeCode("Le code est sur la porte"))
        assertEquals(Privacy.HIDDEN, Privacy.shown("Code : 9876"))
        assertEquals("J'arrive", Privacy.shown("J'arrive"))
    }

    @Test fun `the car radio reads back what the phone answered`() {
        val list = Results.readContacts(Results.contacts(listOf(Contact("Paul", listOf(ContactNumber("0612", "mobile"))))))
        assertEquals("Paul", list!![0].name)
        assertEquals(CallInfo(CallStatus.InCall, "0612", null), Results.readCall(Results.call(CallInfo(CallStatus.InCall, "0612", null))))
        assertEquals(MediaInfo(null, "T", "A", false), Results.readMedia(Results.media(MediaInfo(null, "T", "A", false))))
        val log = Results.readCallLog(Results.callLog(listOf(CallLogEntry("0612", "Paul", CallKind.Incoming, 7, 30))))
        assertEquals(CallLogEntry("0612", "Paul", CallKind.Incoming, 7, 30), log!![0])
        assertNull(Results.readCall(JsonObject(mapOf("etat" to JsonPrimitive("explose")))))
    }
}

/** The phone's side: capability, expiry, once, the time allowed, the SMS limit. */
class ActionDispatcherTest {
    private val sent = mutableListOf<Pair<String, ActionOutcome>>()
    private var now = 2_000L
    private var caps = setOf(Capability.Sms, Capability.Contacts)
    private val ran = mutableListOf<PhoneAction>()

    private fun dispatcher(run: suspend (PhoneAction) -> ActionOutcome = { ran += it; ActionOutcome.Ok(JsonObject(emptyMap())) }) =
        ActionDispatcher(
            capabilities = { caps },
            execute = run,
            reply = { id, o -> sent += id to o },
            siteNow = { now },
            smsLimit = SmsLimit(clock = { now }),
            timeoutMs = 50,
        )

    @Test fun `an allowed action runs and is answered once, even if the site sends it again`() = runTest {
        val d = dispatcher()
        val r = action("contacts_chercher", """{"requete":"Paul"}""")
        d.handle(r)
        d.handle(r)
        assertEquals(listOf(PhoneAction.Contacts("Paul")), ran)
        assertEquals(1, sent.size)
        assertTrue(sent[0].second is ActionOutcome.Ok)
    }

    @Test fun `an expired action is left alone`() = runTest {
        now = 30_000
        dispatcher().handle(action("contacts_chercher", """{"requete":"Paul"}"""))
        assertTrue(ran.isEmpty())
        assertTrue(sent.isEmpty())
    }

    @Test fun `a capability turned off is refused, an unreadable action is invalid`() = runTest {
        val d = dispatcher()
        d.handle(action("appeler", """{"numero":"0612345678"}"""))
        assertEquals(ActionError.Refused, (sent.last().second as ActionOutcome.Err).error)
        d.handle(action("appeler", """{"numero":"*#06#"}""").copy(id = "b"))
        assertEquals(ActionError.Invalid, (sent.last().second as ActionOutcome.Err).error)
        // « etat » needs no capability.
        d.handle(action("etat", "{}").copy(id = "c"))
        assertTrue(sent.last().second is ActionOutcome.Ok)
        assertEquals(listOf<PhoneAction>(PhoneAction.State), ran)
    }

    @Test fun `le refus dit si la capacite est eteinte ou si Android n'a pas donne l'acces`() = runTest {
        caps = emptySet()
        var voulues = emptySet<Capability>()
        val d = ActionDispatcher(
            capabilities = { caps }, execute = { ActionOutcome.Ok(JsonObject(emptyMap())) }, reply = { id, o -> sent += id to o }, siteNow = { now },
            refusal = { c -> Actions.refusCapacite(c, c in voulues) },
        )
        d.handle(action("notifications_lire", "{}"))
        assertEquals("La capacité « Notifications » est éteinte dans Igor sur le téléphone.", (sent.last().second as ActionOutcome.Err).message)
        voulues = setOf(Capability.Notifications)
        d.handle(action("notifications_lire", "{}").copy(id = "b"))
        assertEquals("L'accès aux notifications n'est pas accordé à Igor dans Android.", (sent.last().second as ActionOutcome.Err).message)
        assertEquals("Android n'a pas accordé à Igor la permission pour « SMS ».", Actions.refusCapacite(Capability.Sms, voulue = true))
    }

    @Test fun `ten SMS an hour, the eleventh refused with limite`() = runTest {
        val d = dispatcher()
        repeat(11) { i -> d.handle(action("sms_envoyer", """{"numero":"0612345678","texte":"m$i"}""").copy(id = "s$i")) }
        assertEquals(10, ran.size)
        assertEquals(ActionError.Limit, (sent.last().second as ActionOutcome.Err).error)
        // A reading does not count.
        d.handle(action("sms_lire", "{}").copy(id = "r"))
        assertTrue(sent.last().second is ActionOutcome.Ok)
    }

    @Test fun `a failed SMS gives its place back`() = runTest {
        val d = dispatcher { ActionOutcome.Err(ActionError.Failed, "réseau") }
        repeat(12) { i -> d.handle(action("sms_envoyer", """{"numero":"0612345678","texte":"m$i"}""").copy(id = "s$i")) }
        assertTrue(sent.all { (it.second as ActionOutcome.Err).error == ActionError.Failed })
    }

    @Test fun `too long, or broken, answered all the same`() = runTest {
        dispatcher { delay(10_000); ActionOutcome.Ok(JsonObject(emptyMap())) }.handle(action("etat", "{}"))
        assertEquals(ActionError.Timeout, (sent.last().second as ActionOutcome.Err).error)
        dispatcher { error("boum") }.handle(action("etat", "{}").copy(id = "z"))
        assertEquals(ActionError.Failed, (sent.last().second as ActionOutcome.Err).error)
    }

    @Test fun `the SMS limit is kept between runs`() {
        var t = 0L
        val l = SmsLimit(clock = { t })
        repeat(10) { assertTrue(l.take() != null) }
        assertNull(l.take())
        val again = SmsLimit.decode(l.encode(), clock = { t })
        assertNull(again.take())
        t = 3_600_001
        assertTrue(again.take() != null)
    }
}

/** The phone's state for the car radio, the triggers, the orders lien and texte, the capabilities in the state. */
class PhoneWireTest {
    @Test fun `the phone's state goes out and comes back as the same`() {
        val s = PhoneState(CallInfo(CallStatus.Ringing, "0612", "Paul"), MediaInfo("Spotify", "Titre", "Artiste", true))
        val body = json(PhoneStateWire.body(s))
        assertEquals("sonne", body["appel"]!!.jsonObject["etat"]!!.jsonPrimitive.content)
        assertTrue(body["media"]!!.jsonObject["lecture"]!!.jsonPrimitive.boolean)
        val e = sse("telephone", String(PhoneStateWire.body(s))) as Event.Phone
        assertEquals(s, e.state)
        // Malformed: nothing.
        assertNull(sse("telephone", """{"appel":{"etat":"explose"},"media":{"lecture":true}}"""))
        assertNull(sse("telephone", """{"appel":{"etat":"aucun"}}"""))
    }

    @Test fun `the phone's state is sent at most once a second, the last one kept`() {
        val g = Throttle(1_000)
        assertEquals(0L, g.wait(0))
        g.sent(0)
        assertEquals(600L, g.wait(400))
        assertEquals(0L, g.wait(1_000))
    }

    @Test fun `a trigger, as the contract writes it`() {
        val b = json(TriggerWire.body(Trigger.HomeWifi, true, 42))
        assertEquals("wifi_maison", b["nom"]!!.jsonPrimitive.content)
        assertTrue(b["actif"]!!.jsonPrimitive.boolean)
        assertEquals(42L, b["at"]!!.jsonPrimitive.long)
        assertEquals(listOf("voiture", "chargeur", "wifi_maison", "maison"), Trigger.entries.map { it.wire })
    }

    @Test fun `a trigger goes only on a change, at most once every 2 s per name`() {
        val g = TriggerGate()
        assertEquals(TriggerGate.Verdict.Send, g.offer(Trigger.Charger, true, 0))
        g.sent(Trigger.Charger, true, 0)
        assertEquals(TriggerGate.Verdict.Same, g.offer(Trigger.Charger, true, 100))
        assertEquals(TriggerGate.Verdict.Later(1_500), g.offer(Trigger.Charger, false, 500))
        assertEquals(TriggerGate.Verdict.Send, g.offer(Trigger.Car, true, 500))
        assertEquals(TriggerGate.Verdict.Send, g.offer(Trigger.Charger, false, 2_000))
    }

    @Test fun `the car trigger is said again every 4 minutes while on so the site keeps the phone in the car`() {
        val g = TriggerGate()
        // Jamais envoyé : pas de rappel (le premier envoi passe par offer).
        assertFalse(g.rappel(Trigger.Car, 0))
        g.sent(Trigger.Car, true, 0)
        assertFalse(g.rappel(Trigger.Car, TriggerGate.RAPPEL_MS - 1))
        assertTrue(g.rappel(Trigger.Car, TriggerGate.RAPPEL_MS))
        // Le site oublie la voiture apres 10 min sans nouvelles : le rappel passe bien avant.
        assertTrue(TriggerGate.RAPPEL_MS < 10 * 60_000L)
        // Eteint : rien a redire.
        g.sent(Trigger.Car, false, 1_000)
        assertFalse(g.rappel(Trigger.Car, 1_000 + TriggerGate.RAPPEL_MS))
    }

    @Test fun `home, arrived with the home Wi-Fi, left only after 5 minutes without it`() {
        val h = HomePresence(graceMs = 300_000)
        assertEquals(false, h.feed(false, 0))
        assertEquals(true, h.feed(true, 10))
        // A Wi-Fi that drops a moment is not a departure.
        assertEquals(true, h.feed(false, 20))
        assertEquals(true, h.feed(false, 200_000))
        assertEquals(true, h.feed(true, 250_000))
        assertEquals(true, h.feed(false, 260_000))
        assertEquals(false, h.feed(false, 560_001))
    }

    @Test fun `the orders lien (https only) and texte`() {
        fun order(kind: String, value: String) = sse("ordre", """{"id":"$AID","kind":"$kind","value":${JsonPrimitive(value)},"at":5}""")
        assertEquals(Event.Order(AID, 5, DeviceOrder.Link("https://example.org/a?b=c")), order("lien", "https://example.org/a?b=c"))
        assertEquals(Event.Ignored(AID), order("lien", "http://example.org"))
        assertEquals(Event.Ignored(AID), order("lien", "javascript:alert(1)"))
        assertEquals(Event.Ignored(AID), order("lien", "https://"))
        assertEquals(Event.Ignored(AID), order("lien", "https://example.org/ a"))
        assertEquals(Event.Ignored(AID), order("lien", "https://example.org/" + "a".repeat(2_000)))
        assertEquals(Event.Order(AID, 5, DeviceOrder.Text("Code du portail : 1234")), order("texte", "Code du portail : 1234"))
        assertEquals(Event.Ignored(AID), order("texte", "   "))
        assertEquals(Event.Ignored(AID), order("texte", "a".repeat(1_001)))
        assertEquals("Ouvrir un lien", DeviceOrder.Link("https://a.b").label)
    }

    @Test fun `the capabilities belong to the phone, the remote to the car radio`() {
        assertTrue(DeviceRules.phoneActions("telephone"))
        assertFalse(DeviceRules.phoneActions("tablette"))
        assertFalse(DeviceRules.phoneActions("autoradio"))
        assertTrue(DeviceRules.phoneRemote("autoradio"))
        assertFalse(DeviceRules.phoneRemote("telephone"))
    }

    @Test fun `the health tab belongs to the phone alone`() {
        assertTrue(DeviceRules.healthTab("telephone", wall = false))
        // La tablette, le mur et l'autoradio ne montrent jamais la santé, même avec le rôle « telephone ».
        assertFalse(DeviceRules.healthTab("telephone", wall = true))
        assertFalse(DeviceRules.healthTab("tablette", wall = false))
        assertFalse(DeviceRules.healthTab("autoradio", wall = false))
        assertFalse(DeviceRules.healthTab(null, wall = false))
    }

    @Test fun `the state tells the capabilities and the triggers`() {
        val b = json(DeviceStateWire.body(DeviceState(50, false, true, listOf(Capability.Sms, Capability.Remote), listOf(Trigger.Car, Trigger.Home)))!!)
        assertEquals(listOf("sms", "telecommande"), b["capacites"]!!.jsonArray.map { it.jsonPrimitive.content })
        // The names of the triggers turned on (the site's own reading).
        assertEquals(listOf("voiture", "maison"), b["declencheurs"]!!.jsonArray.map { it.jsonPrimitive.content })
        // Without them, the state stays as before.
        assertEquals(setOf("battery", "charging", "screen"), json(DeviceStateWire.body(DeviceState(50, false, true))!!).keys)
        // A capability turned on goes at once.
        val p = StatePolicy()
        val s = DeviceState(50, false, true, emptyList())
        p.sent(s, 0)
        assertTrue(p.shouldSend(s.copy(capacites = listOf(Capability.Sms)), 10_000))
    }
}

/** The car radio's remote (/telecommande) and the other new requests, signed. */
class PhoneClientTest {
    private class Scripted(vararg answers: Pair<Int, String>) : Transport {
        val urls = mutableListOf<String>()
        val bodies = mutableListOf<String?>()
        private val queue = ArrayDeque(answers.toList())
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
            urls += "$method $url"; bodies += body?.let { String(it) }
            val (s, t) = queue.removeFirst()
            return Answer(s, t)
        }
    }

    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(t: Transport) = SiteClient(site, JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1_000_000L })

    @Test fun `the remote sends the action's name and arguments, and reads ok or the error`() = runTest {
        val t = Scripted(
            200 to """{"ok":true,"resultat":{"etat":"sonne","numero":"0612"}}""",
            200 to """{"ok":false,"erreur":"hors_ligne"}""",
            403 to """{"error":"forbidden"}""",
        )
        val c = client(t)
        val ok = c.remote(PhoneAction.CurrentCall) as ActionOutcome.Ok
        assertEquals("POST https://igor.example/site/app/telecommande", t.urls[0])
        val sentBody = Json.parseToJsonElement(t.bodies[0]!!).jsonObject
        assertEquals("appel_en_cours", sentBody["nom"]!!.jsonPrimitive.content)
        assertEquals(JsonObject(emptyMap()), sentBody["arguments"])
        assertEquals(CallStatus.Ringing, Results.readCall(ok.result)!!.status)
        assertEquals(ActionError.Offline, (c.remote(PhoneAction.Media(MediaCommand.Next)) as ActionOutcome.Err).error)
        assertEquals(ActionError.Refused, (c.remote(PhoneAction.Pickup()) as ActionOutcome.Err).error)
    }

    @Test fun `the remote never sends what the car radio may not ask`() = runTest {
        val t = Scripted()
        val e = client(t).remote(PhoneAction.SendSms("0612", "x")) as ActionOutcome.Err
        assertEquals(ActionError.Refused, e.error)
        assertTrue(t.urls.isEmpty())
    }

    @Test fun `answer, trigger and phone state go to their routes`() = runTest {
        val t = Scripted(200 to "{}", 200 to "{}", 429 to "{}")
        val c = client(t)
        assertEquals(Delivery.Done, c.answer(AID, ActionOutcome.Ok(JsonObject(emptyMap()))))
        assertEquals("POST https://igor.example/site/app/reponse", t.urls[0])
        assertEquals(Delivery.Done, c.sendTrigger(Trigger.Car, true, 5))
        assertEquals("POST https://igor.example/site/app/declencheur", t.urls[1])
        assertEquals(Delivery.TooSoon, c.sendPhoneState(PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false))))
        assertEquals("POST https://igor.example/site/app/telephone", t.urls[2])
        assertEquals(JsonArray(emptyList()).size, 0)
    }

    @Test fun `an older site that refuses the dock flag gets the state again without it, and from then on`() = runTest {
        val t = Scripted(400 to "{}", 200 to "{}", 200 to "{}")
        val c = client(t)
        val pose = PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false), socle = true)
        assertEquals(Delivery.Done, c.sendPhoneState(pose))
        assertTrue(t.bodies[0]!!.contains("socle"))
        assertFalse(t.bodies[1]!!.contains("socle"))
        assertEquals(Delivery.Done, c.sendPhoneState(pose))
        assertEquals(3, t.urls.size)
        assertFalse(t.bodies[2]!!.contains("socle"))
    }
}
