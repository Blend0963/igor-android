package work.igor.commun

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.GesteTrajetWire

/*
 * What Igor may ask the phone (contrat téléphone-IA, § 2 and 3): the closed
 * list of actions and of their arguments, read strictly from the stream's
 * `event: action`; the shapes of the results; the answer (`/reponse`); the
 * phone's side of the round trip (capability, expiry, once, the time allowed,
 * ten SMS an hour). Nothing of Android: the application runs the actions.
 */

/** What the person turned on, one by one (off by default). */
enum class Capability(val wire: String) {
    Contacts("contacts"), Calls("appels"), CallLog("journal_appels"), Sms("sms"), Notifications("notifications"),
    Sound("son"), Timer("minuteur"), Calendar("agenda"), Media("medias"), Torch("lampe"), Apps("applications"),
    /** The car radio may drive this phone (contrat § 5). */
    Remote("telecommande");

    companion object {
        fun of(w: String?): Capability? = entries.firstOrNull { it.wire == w }
    }
}

/** The closed list of the error codes (contrat § 2). */
enum class ActionError(val wire: String) {
    Offline("hors_ligne"), Timeout("delai"), Refused("refuse"), NotFound("introuvable"), Invalid("invalide"), Limit("limite"), Failed("echec"),
    /** L'application n'offre pas de réponse rapide (un message lu par l'autoradio). */
    NoReply("pas_de_reponse");

    companion object {
        fun of(w: String?): ActionError? = entries.firstOrNull { it.wire == w }
    }
}

/** The actions, with their capability (null: always) and whether the car radio may ask them (contrat § 5). */
enum class ActionName(val wire: String, val capability: Capability?, val remote: Boolean = false) {
    ContactsSearch("contacts_chercher", Capability.Contacts, true),
    Dial("appeler", Capability.Calls, true),
    Pickup("appel_repondre", Capability.Calls, true),
    HangUp("appel_raccrocher", Capability.Calls, true),
    CurrentCall("appel_en_cours", Capability.Calls, true),
    CallLog("appels_journal", Capability.CallLog, true),
    SendSms("sms_envoyer", Capability.Sms),
    ReadSms("sms_lire", Capability.Sms),
    ReadNotifications("notifications_lire", Capability.Notifications),
    ReplyNotification("notification_repondre", Capability.Notifications),
    ClearNotifications("notifications_vider", Capability.Notifications),
    SetSound("son_regler", Capability.Sound),
    Timer("minuteur", Capability.Timer),
    SetAlarm("reveil_regler", Capability.Timer),
    NextAlarm("reveil_prochain", Capability.Timer),
    ReadCalendar("agenda_lire", Capability.Calendar),
    CreateEvent("agenda_creer", Capability.Calendar),
    Media("medias", Capability.Media, true),
    MediaState("medias_etat", Capability.Media, true),
    Torch("lampe", Capability.Torch),
    OpenApp("application_ouvrir", Capability.Apps),
    State("etat", null),
    /** Une position fraîche du téléphone (« Retrouver mon téléphone ») ; jamais demandée par l'autoradio ([PositionDemandee]). */
    Position("position", null),
    /** Le trajet demandé par l'autoradio (guidage, contrat § 5.3) : y aller, une étape, choisir un itinéraire, arrêter. */
    TrajetAller(GesteTrajetWire.ALLER, Capability.Remote, true),
    TrajetEtape(GesteTrajetWire.ETAPE, Capability.Remote, true),
    TrajetChoisir(GesteTrajetWire.CHOISIR, Capability.Remote, true),
    TrajetArreter(GesteTrajetWire.ARRETER, Capability.Remote, true),
    TrajetOuvrir(GesteTrajetWire.OUVRIR, Capability.Remote, true),
    TrajetCarte(GesteTrajetWire.CARTE, Capability.Remote, true),
    TrajetEtapes(GesteTrajetWire.ETAPES, Capability.Remote, true),
    TrajetContourner(GesteTrajetWire.CONTOURNER, Capability.Remote, true),
    /** Un message lu par l'autoradio : y répondre par la réponse rapide, ou le marquer lu ([MessagesWire]). */
    MessageReply("message_repondre", Capability.Notifications, true),
    MessageRead("message_lu", Capability.Notifications, true);

    companion object {
        fun of(w: String?): ActionName? = entries.firstOrNull { it.wire == w }
    }
}

enum class SoundMode(val wire: String) {
    Normal("normal"), Vibrate("vibreur"), Silent("silencieux"), DoNotDisturb("ne_pas_deranger");

    companion object { fun of(w: String?): SoundMode? = entries.firstOrNull { it.wire == w } }
}

enum class MediaCommand(val wire: String) {
    Play("lecture"), Pause("pause"), Toggle("basculer"), Next("suivant"), Previous("precedent");

    companion object { fun of(w: String?): MediaCommand? = entries.firstOrNull { it.wire == w } }
}

/** An action and its arguments, checked. */
sealed interface PhoneAction {
    val name: ActionName

    data class Contacts(val query: String) : PhoneAction { override val name get() = ActionName.ContactsSearch }
    data class Dial(val number: String, val hautParleur: Boolean = false) : PhoneAction { override val name get() = ActionName.Dial }
    data class Pickup(val hautParleur: Boolean = false) : PhoneAction { override val name get() = ActionName.Pickup }
    data object HangUp : PhoneAction { override val name get() = ActionName.HangUp }
    data object CurrentCall : PhoneAction { override val name get() = ActionName.CurrentCall }
    data class CallLog(val limit: Int) : PhoneAction { override val name get() = ActionName.CallLog }
    data class SendSms(val number: String, val text: String) : PhoneAction { override val name get() = ActionName.SendSms }
    data class ReadSms(val number: String?, val limit: Int) : PhoneAction { override val name get() = ActionName.ReadSms }
    data class ReadNotifications(val app: String?, val limit: Int) : PhoneAction { override val name get() = ActionName.ReadNotifications }
    data class ReplyNotification(val key: String, val text: String) : PhoneAction { override val name get() = ActionName.ReplyNotification }
    data class ClearNotifications(val app: String?) : PhoneAction { override val name get() = ActionName.ClearNotifications }
    data class SetSound(val mode: SoundMode?, val ring: Int?, val media: Int?) : PhoneAction { override val name get() = ActionName.SetSound }
    data class Timer(val seconds: Int, val label: String?) : PhoneAction { override val name get() = ActionName.Timer }
    /** `days`: 1 (Monday) to 7 (Sunday), empty for once. */
    data class SetAlarm(val hour: Int, val minute: Int, val label: String?, val days: List<Int>) : PhoneAction { override val name get() = ActionName.SetAlarm }
    data object NextAlarm : PhoneAction { override val name get() = ActionName.NextAlarm }
    data class ReadCalendar(val start: Long, val end: Long) : PhoneAction { override val name get() = ActionName.ReadCalendar }
    data class CreateEvent(val title: String, val start: Long, val end: Long, val place: String?, val allDay: Boolean) : PhoneAction { override val name get() = ActionName.CreateEvent }
    data class Media(val command: MediaCommand) : PhoneAction { override val name get() = ActionName.Media }
    data object MediaState : PhoneAction { override val name get() = ActionName.MediaState }
    data class Torch(val on: Boolean) : PhoneAction { override val name get() = ActionName.Torch }
    data class OpenApp(val label: String) : PhoneAction { override val name get() = ActionName.OpenApp }
    data object State : PhoneAction { override val name get() = ActionName.State }
    /** La position fraîche : GPS puis réseau, 20 s au plus, sinon la dernière connue ([RecherchePosition]). */
    data object Position : PhoneAction { override val name get() = ActionName.Position }
    /** [id] : celui que le téléphone a donné au message (jamais la clé d'Android). */
    data class MessageReply(val id: String, val text: String) : PhoneAction { override val name get() = ActionName.MessageReply }
    data class MessageRead(val id: String) : PhoneAction { override val name get() = ActionName.MessageRead }
    /** Un geste de l'autoradio sur le trajet (les quatre actions `trajet_*`). */
    data class Trajet(val geste: GesteTrajet) : PhoneAction {
        override val name get() = when (geste) {
            is GesteTrajet.Aller -> ActionName.TrajetAller
            is GesteTrajet.Etape -> ActionName.TrajetEtape
            is GesteTrajet.Choisir -> ActionName.TrajetChoisir
            GesteTrajet.Arreter -> ActionName.TrajetArreter
            GesteTrajet.Ouvrir -> ActionName.TrajetOuvrir
            is GesteTrajet.Carte -> ActionName.TrajetCarte
            is GesteTrajet.Etapes -> ActionName.TrajetEtapes
            is GesteTrajet.Contourner -> ActionName.TrajetContourner
        }
    }
}

/** `event: action` as read: `action` null when it is not one of the contract (answered `invalide`, never guessed). */
data class ActionRequest(val id: String, val wireName: String?, val action: PhoneAction?, val at: Long, val expire: Long) {
    fun expired(siteNow: Long): Boolean = siteNow > expire
}

/** Reading and writing the actions' arguments, strictly: an unknown key, a wrong type, a bound passed is invalid. */
object Actions {
    /** Le nom d'une capacité, tel que l'écran « Capacités » le montre. */
    fun nomCapacite(c: Capability): String = when (c) {
        Capability.Contacts -> "Contacts"; Capability.Calls -> "Appels"; Capability.CallLog -> "Journal des appels"
        Capability.Sms -> "SMS"; Capability.Notifications -> "Notifications"; Capability.Sound -> "Son"
        Capability.Timer -> "Minuteur"; Capability.Calendar -> "Agenda"; Capability.Media -> "Musique"
        Capability.Torch -> "Lampe"; Capability.Apps -> "Applications"; Capability.Remote -> "Télécommande"
    }

    /** Pourquoi une capacité n'est pas là : éteinte dans Igor ([voulue] faux), sinon l'accès d'Android manque. */
    fun refusCapacite(c: Capability, voulue: Boolean): String = when {
        !voulue -> "La capacité « ${nomCapacite(c)} » est éteinte dans Igor sur le téléphone."
        c == Capability.Notifications || c == Capability.Media -> "L'accès aux notifications n'est pas accordé à Igor dans Android."
        else -> "Android n'a pas accordé à Igor la permission pour « ${nomCapacite(c)} »."
    }

    /** The longest life of a request (contrat § 2: `expire = at + 20000`). */
    const val LIFE_MS = 20_000L
    /** A request dated further ahead than this (site's clock) is refused: its life would be stretched. */
    const val AHEAD_MS = 60_000L
    private const val DAY_MS = 86_400_000L

    /** A phone number: digits, an optional leading +, spaces, dots, dashes, brackets; never `*` or `#` (no service code). */
    private val NUMBER = Regex("^\\+?[0-9 .()-]{2,30}$")
    fun validNumber(n: String): Boolean = NUMBER.matches(n) && n.count(Char::isDigit) in 2..20

    /** GSM 03.38: the basic alphabet (one septet) and its extension (two). */
    private const val GSM = "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
    private const val GSM_EXT = "^{}\\[~]|€\u000C"

    /** The parts an SMS is cut into: 160 (153 once cut) in the GSM alphabet, else 70 (67) in UTF-16. */
    fun smsParts(text: String): Int {
        val gsm = text.all { it in GSM || it in GSM_EXT }
        val size = if (gsm) text.sumOf { if (it in GSM_EXT) 2L else 1L }.toInt() else text.length
        val (one, cut) = if (gsm) 160 to 153 else 70 to 67
        return if (size <= one) 1 else (size + cut - 1) / cut
    }

    fun request(o: JsonObject): ActionRequest? {
        val id = (o["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(Inbox.ID::matches) ?: return null
        val nom = (o["nom"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val at = o.long("at")
        val expire = o.long("expire")
        val timed = at != null && expire != null && expire > at && expire - at <= LIFE_MS
        val args = o["arguments"] as? JsonObject
        val action = if (timed && nom != null && args != null) decode(nom, args) else null
        return ActionRequest(id, nom, action, at ?: 0, expire ?: 0)
    }

    fun decode(nom: String, a: JsonObject): PhoneAction? = runCatching { read(ActionName.of(nom) ?: return null, Args(a)) }.getOrNull()

    private fun read(n: ActionName, a: Args): PhoneAction? = when (n) {
        ActionName.ContactsSearch -> a.only("requete") { PhoneAction.Contacts(a.text("requete", 60)!!) }
        ActionName.Dial -> a.only("numero", "hautParleur") { PhoneAction.Dial(a.number("numero")!!, a.bool("hautParleur") ?: false) }
        ActionName.Pickup -> a.only("hautParleur") { PhoneAction.Pickup(a.bool("hautParleur") ?: false) }
        ActionName.HangUp -> a.only { PhoneAction.HangUp }
        ActionName.CurrentCall -> a.only { PhoneAction.CurrentCall }
        ActionName.CallLog -> a.only("limite") { PhoneAction.CallLog(a.int("limite", 1..20, optional = true) ?: 10) }
        ActionName.SendSms -> a.only("numero", "texte") { PhoneAction.SendSms(a.number("numero")!!, a.text("texte", 480)!!) }
        ActionName.ReadSms -> a.only("numero", "limite") {
            PhoneAction.ReadSms(if (a.has("numero")) a.number("numero")!! else null, a.int("limite", 1..10, optional = true) ?: 5)
        }
        ActionName.ReadNotifications -> a.only("application", "limite") {
            PhoneAction.ReadNotifications(a.text("application", 100, optional = true), a.int("limite", 1..20, optional = true) ?: 10)
        }
        ActionName.ReplyNotification -> a.only("cle", "texte") { PhoneAction.ReplyNotification(a.text("cle", 300)!!, a.text("texte", 480)!!) }
        ActionName.ClearNotifications -> a.only("application") { PhoneAction.ClearNotifications(a.text("application", 100, optional = true)) }
        ActionName.SetSound -> a.only("mode", "sonnerie", "medias") {
            val mode = if (a.has("mode")) SoundMode.of(a.text("mode", 30)) ?: fail() else null
            PhoneAction.SetSound(mode, a.int("sonnerie", 0..100, optional = true), a.int("medias", 0..100, optional = true))
        }
        ActionName.Timer -> a.only("secondes", "nom") { PhoneAction.Timer(a.int("secondes", 1..86_400)!!, a.text("nom", 40, optional = true)) }
        ActionName.SetAlarm -> a.only("heure", "minute", "nom", "jours") {
            val days = if (a.has("jours")) a.ints("jours", 1..7) else emptyList()
            if (days.toSet().size != days.size) fail()
            PhoneAction.SetAlarm(a.int("heure", 0..23)!!, a.int("minute", 0..59)!!, a.text("nom", 40, optional = true), days)
        }
        ActionName.NextAlarm -> a.only { PhoneAction.NextAlarm }
        ActionName.ReadCalendar -> a.only("debut", "fin") {
            val start = a.ms("debut"); val end = a.ms("fin")
            if (end < start || end - start > 31 * DAY_MS) fail()
            PhoneAction.ReadCalendar(start, end)
        }
        ActionName.CreateEvent -> a.only("titre", "debut", "fin", "lieu", "journee") {
            val start = a.ms("debut"); val end = a.ms("fin")
            if (end < start) fail()
            PhoneAction.CreateEvent(a.text("titre", 100)!!, start, end, a.text("lieu", 100, optional = true), a.bool("journee") ?: false)
        }
        ActionName.Media -> a.only("commande") { PhoneAction.Media(MediaCommand.of(a.text("commande", 20)) ?: fail()) }
        ActionName.MediaState -> a.only { PhoneAction.MediaState }
        ActionName.Torch -> a.only("allumee") { PhoneAction.Torch(a.bool("allumee") ?: fail()) }
        ActionName.OpenApp -> a.only("nom") { PhoneAction.OpenApp(a.text("nom", 40)!!) }
        ActionName.State -> a.only { PhoneAction.State }
        ActionName.Position -> a.only { PhoneAction.Position }
        ActionName.MessageReply -> a.only("id", "texte") { PhoneAction.MessageReply(a.idMessage(), a.text("texte", MessagesWire.TEXTE_MAX)!!) }
        ActionName.MessageRead -> a.only("id") { PhoneAction.MessageRead(a.idMessage()) }
        ActionName.TrajetAller, ActionName.TrajetEtape, ActionName.TrajetChoisir, ActionName.TrajetArreter, ActionName.TrajetOuvrir,
        ActionName.TrajetCarte, ActionName.TrajetEtapes, ActionName.TrajetContourner ->
            GesteTrajetWire.lire(n.wire, a.o)?.let(PhoneAction::Trajet)
    }

    /** The name and the arguments, as the contract writes them (the car radio's remote sends them). */
    fun encode(a: PhoneAction): Pair<String, JsonObject> {
        val m = linkedMapOf<String, JsonElement>()
        fun put(k: String, v: Any?) {
            when (v) {
                null -> {}
                is String -> m[k] = JsonPrimitive(v)
                is Number -> m[k] = JsonPrimitive(v)
                is Boolean -> m[k] = JsonPrimitive(v)
                is List<*> -> m[k] = JsonArray(v.map { JsonPrimitive(it as Int) })
            }
        }
        when (a) {
            is PhoneAction.Contacts -> put("requete", a.query)
            is PhoneAction.Dial -> { put("numero", a.number); if (a.hautParleur) put("hautParleur", true) }
            is PhoneAction.Pickup -> if (a.hautParleur) put("hautParleur", true)
            is PhoneAction.CallLog -> put("limite", a.limit)
            is PhoneAction.SendSms -> { put("numero", a.number); put("texte", a.text) }
            is PhoneAction.ReadSms -> { put("numero", a.number); put("limite", a.limit) }
            is PhoneAction.ReadNotifications -> { put("application", a.app); put("limite", a.limit) }
            is PhoneAction.ReplyNotification -> { put("cle", a.key); put("texte", a.text) }
            is PhoneAction.ClearNotifications -> put("application", a.app)
            is PhoneAction.SetSound -> { put("mode", a.mode?.wire); put("sonnerie", a.ring); put("medias", a.media) }
            is PhoneAction.Timer -> { put("secondes", a.seconds); put("nom", a.label) }
            is PhoneAction.SetAlarm -> { put("heure", a.hour); put("minute", a.minute); put("nom", a.label); if (a.days.isNotEmpty()) put("jours", a.days) }
            is PhoneAction.ReadCalendar -> { put("debut", a.start); put("fin", a.end) }
            is PhoneAction.CreateEvent -> { put("titre", a.title); put("debut", a.start); put("fin", a.end); put("lieu", a.place); put("journee", a.allDay) }
            is PhoneAction.Media -> put("commande", a.command.wire)
            is PhoneAction.Torch -> put("allumee", a.on)
            is PhoneAction.OpenApp -> put("nom", a.label)
            is PhoneAction.MessageReply -> { put("id", a.id); put("texte", a.text) }
            is PhoneAction.MessageRead -> put("id", a.id)
            is PhoneAction.Trajet -> return GesteTrajetWire.ecrire(a.geste)
            PhoneAction.HangUp, PhoneAction.CurrentCall, PhoneAction.NextAlarm, PhoneAction.MediaState, PhoneAction.State, PhoneAction.Position -> {}
        }
        return a.name.wire to JsonObject(m)
    }

    private class Invalid : Exception()
    private fun fail(): Nothing = throw Invalid()

    private class Args(val o: JsonObject) {
        fun has(k: String) = o.containsKey(k)

        /** Only these keys: anything else makes the whole action invalid. */
        fun <T> only(vararg keys: String, block: () -> T): T {
            if (!keys.toSet().containsAll(o.keys)) fail()
            return block()
        }

        private fun prim(k: String): JsonPrimitive? = o[k]?.let { it as? JsonPrimitive ?: fail() }

        /** Plain text, not blank, `max` characters at most; null only when optional and absent. */
        fun text(k: String, max: Int, optional: Boolean = false): String? {
            val p = prim(k) ?: return if (optional) null else fail()
            if (!p.isString) fail()
            val s = Inbox.plain(p.content, Int.MAX_VALUE)
            if (s.isEmpty() || s.length > max) fail()
            return s
        }

        fun number(k: String): String? = text(k, 30)?.takeIf(::validNumber) ?: fail()

        fun idMessage(): String = (prim("id")?.takeIf { it.isString }?.content ?: fail()).takeIf(MessagesWire.ID::matches) ?: fail()

        fun int(k: String, range: IntRange, optional: Boolean = false): Int? {
            val p = prim(k) ?: return if (optional) null else fail()
            return integral(p)?.takeIf { it in range.first.toLong()..range.last.toLong() }?.toInt() ?: fail()
        }

        fun ints(k: String, range: IntRange): List<Int> {
            val arr = o[k] as? JsonArray ?: fail()
            if (arr.size > 7) fail()
            return arr.map { e -> integral(e as? JsonPrimitive ?: fail())?.takeIf { it in range.first.toLong()..range.last.toLong() }?.toInt() ?: fail() }
        }

        fun ms(k: String): Long = integral(prim(k) ?: fail())?.takeIf { it >= 0 } ?: fail()

        fun bool(k: String): Boolean? {
            val p = prim(k) ?: return null
            if (p.isString) fail()
            return p.booleanOrNull ?: fail()
        }

        private fun integral(p: JsonPrimitive): Long? {
            if (p.isString) return null
            p.longOrNull?.let { return it }
            val d = p.doubleOrNull ?: return null
            return if (d == Math.floor(d) && !d.isInfinite() && kotlin.math.abs(d) < 1e15) d.toLong() else null
        }
    }

    private fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
}

/** What running an action gave. */
sealed interface ActionOutcome {
    data class Ok(val result: JsonObject) : ActionOutcome
    data class Err(val error: ActionError, val message: String? = null) : ActionOutcome
}

/** The answer to the site (`POST /site/app/reponse`), under the site's 64 KB. */
object ActionReplyWire {
    const val MAX_BYTES = 60 * 1024

    /** Too long: a result made of one list keeps its first entries (halved until it fits); anything else is `echec`. */
    fun body(id: String, o: ActionOutcome): ByteArray {
        var cur = o
        while (true) {
            val b = raw(id, cur)
            if (b.size <= MAX_BYTES) return b
            cur = shorter(cur) ?: return raw(id, ActionOutcome.Err(ActionError.Failed, "Réponse trop longue."))
        }
    }

    private fun shorter(o: ActionOutcome): ActionOutcome? {
        val r = (o as? ActionOutcome.Ok)?.result ?: return null
        val lists = r.entries.filter { it.value is JsonArray }
        if (lists.size != 1) return null
        val (k, v) = lists.single()
        val arr = v as JsonArray
        if (arr.size <= 1) return null
        return ActionOutcome.Ok(JsonObject(r + (k to JsonArray(arr.take(arr.size / 2)))))
    }

    private fun raw(id: String, o: ActionOutcome): ByteArray {
        val m = linkedMapOf<String, JsonElement>("id" to JsonPrimitive(id))
        when (o) {
            is ActionOutcome.Ok -> { m["ok"] = JsonPrimitive(true); m["resultat"] = o.result }
            is ActionOutcome.Err -> {
                m["ok"] = JsonPrimitive(false)
                m["erreur"] = JsonPrimitive(o.error.wire)
                o.message?.let { m["message"] = JsonPrimitive(Inbox.plain(it, 200)) }
            }
        }
        return JsonObject(m).toString().toByteArray()
    }

    /** `{ok, resultat | erreur, message?}` as the site relays it to the car radio. */
    fun read(o: JsonObject): ActionOutcome? {
        val ok = (o["ok"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: return null
        if (ok) return ActionOutcome.Ok(o["resultat"] as? JsonObject ?: JsonObject(emptyMap()))
        val e = ActionError.of((o["erreur"] as? JsonPrimitive)?.takeIf { it.isString }?.content) ?: return null
        val msg = (o["message"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { Inbox.plain(it, 200) }
        return ActionOutcome.Err(e, msg)
    }
}

/**
 * At most ten sends in an hour (contrat § 3, `limite`): each part of an SMS and
 * each reply to a notification; kept between runs. Also the calls' quota ([CallGuard]).
 */
class SmsLimit(private val max: Int = 10, private val windowMs: Long = 3_600_000, private val clock: () -> Long = System::currentTimeMillis) {
    private val times = ArrayDeque<Long>()

    /** What one request took: given back as such, never another's. */
    data class Taken(val at: Long, val count: Int)

    /** `count` places at once, or null (and nothing taken) when they would pass the limit. */
    @Synchronized fun take(count: Int = 1): Taken? {
        val now = clock()
        while (times.isNotEmpty() && now - times.first() > windowMs) times.removeFirst()
        if (count < 1 || times.size + count > max) return null
        repeat(count) { times.addLast(now) }
        return Taken(now, count)
    }

    /** A send that surely did not go gives back the places of this request, and only them. */
    @Synchronized fun giveBack(t: Taken) {
        repeat(t.count) { val i = times.lastIndexOf(t.at); if (i >= 0) times.removeAt(i) }
    }

    @Synchronized fun encode(): String = times.joinToString(",")

    companion object {
        fun decode(s: String?, clock: () -> Long = System::currentTimeMillis, max: Int = 10, windowMs: Long = 3_600_000): SmsLimit =
            SmsLimit(max, windowMs, clock).apply {
                s?.split(',')?.mapNotNull { it.toLongOrNull() }?.sorted()?.takeLast(max)?.forEach { times.addLast(it) }
            }
    }
}

/**
 * The phone's side of the round trip: an expired request is left alone, one
 * already seen (kept between runs) is not run twice, an unreadable one or one
 * dated more than a minute ahead is `invalide`, one whose capability is not
 * announced is `refuse`, an emergency number is `refuse`, the eleventh send of
 * the hour or the sixth call of ten minutes is `limite`; the rest runs within
 * `timeoutMs` (under the site's 15 s), and is always answered.
 */
class ActionDispatcher(
    private val capabilities: () -> Set<Capability>,
    private val execute: suspend (PhoneAction) -> ActionOutcome,
    private val reply: suspend (String, ActionOutcome) -> Unit,
    private val siteNow: () -> Long,
    private val smsLimit: SmsLimit = SmsLimit(),
    private val timeoutMs: Long = 12_000,
    /** Called when the SMS count changed (to keep it between runs). */
    private val onSms: (SmsLimit) -> Unit = {},
    /** The parts an SMS is cut into (Android's own count on the phone). */
    private val smsParts: (String) -> Int = Actions::smsParts,
    private val seen: SeenIds = SeenIds(200),
    /** Called when an id was seen (to keep them between runs). */
    private val onSeen: (SeenIds) -> Unit = {},
    private val callLimit: SmsLimit = CallGuard.quota(null),
    private val onCall: (SmsLimit) -> Unit = {},
    /** Android's own emergency numbers (the fixed list is always checked). */
    private val isEmergency: (String) -> Boolean = { false },
    /** Pourquoi une capacité n'est pas annoncée (éteinte, ou accès d'Android absent), dit en clair ([Actions.refusCapacite]). */
    private val refusal: (Capability) -> String = { "Capacité éteinte sur le téléphone, ou permission d'Android absente." },
) {
    suspend fun handle(r: ActionRequest) {
        if (r.action != null && r.expired(siteNow())) return
        if (!seen.add(r.id)) return
        onSeen(seen)
        reply(r.id, outcome(r))
    }

    private suspend fun outcome(r: ActionRequest): ActionOutcome {
        val a = r.action ?: return ActionOutcome.Err(ActionError.Invalid, "Action ou arguments hors du contrat.")
        if (r.at > siteNow() + Actions.AHEAD_MS) return ActionOutcome.Err(ActionError.Invalid, "Demande datée dans le futur.")
        val cap = a.name.capability
        if (cap != null && cap !in capabilities()) return ActionOutcome.Err(ActionError.Refused, refusal(cap))
        if (a is PhoneAction.Dial) {
            if (CallGuard.emergency(a.number) || runCatching { isEmergency(a.number) }.getOrDefault(true)) {
                return ActionOutcome.Err(ActionError.Refused, CallGuard.EMERGENCY_REFUSAL)
            }
            if (callLimit.take() == null) return ActionOutcome.Err(ActionError.Limit, "Cinq appels en dix minutes : c'est la limite.")
            onCall(callLimit)
        }
        val sends = when (a) {
            is PhoneAction.SendSms -> runCatching { smsParts(a.text) }.getOrDefault(Actions.smsParts(a.text)).coerceAtLeast(1)
            is PhoneAction.ReplyNotification, is PhoneAction.MessageReply -> 1
            else -> 0
        }
        val ticket = if (sends > 0) smsLimit.take(sends) ?: return ActionOutcome.Err(ActionError.Limit, "Dix envois dans l'heure (SMS et réponses) : c'est la limite.") else null
        if (ticket != null) onSms(smsLimit)
        // Only an answer of the phone itself says the send did not go: a timeout or a crash may have sent it.
        var sure = false
        val o = try {
            // La position cherche jusqu'à 20 s (le site l'attend 25 s) ; les autres actions gardent leur délai.
            withTimeout(if (a is PhoneAction.Position) maxOf(timeoutMs, RecherchePosition.DELAI_ACTION_MS) else timeoutMs) { execute(a) }.also { sure = true }
        } catch (e: TimeoutCancellationException) {
            ActionOutcome.Err(ActionError.Timeout, "Le téléphone a mis trop de temps.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ActionOutcome.Err(ActionError.Failed, e.message?.take(120))
        }
        if (ticket != null && sure && o is ActionOutcome.Err && o.error != ActionError.Timeout) { smsLimit.giveBack(ticket); onSms(smsLimit) }
        return o
    }
}

/* ----- The results (contrat § 3), bounded so that an answer stays under 16 KB. ----- */

data class ContactNumber(val number: String, val type: String)
data class Contact(val name: String, val numbers: List<ContactNumber>)

enum class CallKind(val wire: String) {
    Incoming("entrant"), Outgoing("sortant"), Missed("manque"), Rejected("refuse");
    companion object { fun of(w: String?) = entries.firstOrNull { it.wire == w } }
}
data class CallLogEntry(val number: String, val name: String?, val kind: CallKind, val at: Long, val durationS: Long)

enum class CallStatus(val wire: String) {
    None("aucun"), Ringing("sonne"), InCall("en_cours");
    companion object { fun of(w: String?) = entries.firstOrNull { it.wire == w } }
}
data class CallInfo(val status: CallStatus, val number: String?, val name: String?)

data class SmsEntry(val from: String, val name: String?, val text: String, val at: Long)
data class NotificationEntry(val key: String, val app: String, val title: String, val text: String, val at: Long, val canReply: Boolean) {
    /** Ni la clé d'Android, ni le titre, ni le texte dans une trace (l'égalité reste celle de la classe). */
    override fun toString() = "NotificationEntry(masqué, at=$at, canReply=$canReply)"
}
data class SoundState(val mode: SoundMode, val ring: Int, val media: Int)
data class CalendarEvent(val title: String, val start: Long, val end: Long, val place: String?, val allDay: Boolean)
data class MediaInfo(val app: String?, val title: String?, val artist: String?, val playing: Boolean)

enum class Network(val wire: String) { Wifi("wifi"), Mobile("mobile"), None("aucun") }
data class PhoneStatus(val battery: Int?, val charging: Boolean?, val network: Network?, val soundMode: SoundMode?, val capabilities: List<Capability>)

object Results {
    private fun t(s: String, max: Int) = Inbox.plain(s, max)
    /** Bounded with « … » when cut (the site refuses a notification's text past 900). */
    private fun cut(s: String, max: Int): String = Inbox.plain(s, Int.MAX_VALUE).let { if (it.length <= max) it else it.take(max - 1) + "…" }
    private fun obj(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(pairs.mapNotNull { (k, v) ->
        when (v) {
            null -> null
            is JsonElement -> k to v
            is String -> k to JsonPrimitive(v)
            is Number -> k to JsonPrimitive(v)
            is Boolean -> k to JsonPrimitive(v)
            else -> null
        }
    }.toMap(LinkedHashMap()))

    fun empty() = JsonObject(emptyMap())

    fun contacts(list: List<Contact>) = obj("contacts" to JsonArray(list.take(10).map { c ->
        obj("nom" to t(c.name, 100), "numeros" to JsonArray(c.numbers.take(6).map { obj("numero" to t(it.number, 30), "type" to t(it.type, 30)) }))
    }))

    fun callLog(list: List<CallLogEntry>) = obj("appels" to JsonArray(list.take(20).map {
        obj("numero" to t(it.number, 30), "nom" to it.name?.let { n -> t(n, 100) }, "type" to it.kind.wire, "at" to it.at, "duree_s" to it.durationS)
    }))

    fun call(c: CallInfo) = obj("etat" to c.status.wire, "numero" to c.number?.let { t(it, 30) }, "nom" to c.name?.let { t(it, 100) })

    fun sms(list: List<SmsEntry>) = obj("sms" to JsonArray(list.take(10).map {
        obj("de" to t(it.from, 60), "nom" to it.name?.let { n -> t(n, 100) }, "texte" to t(it.text, 800), "at" to it.at)
    }))

    fun notifications(list: List<NotificationEntry>) = obj("notifications" to JsonArray(list.take(20).map {
        obj("cle" to t(it.key, 300), "application" to t(it.app, 60), "titre" to t(it.title, 100), "texte" to cut(it.text, 900), "at" to it.at, "repondre" to it.canReply)
    }))

    fun sound(s: SoundState) = obj("mode" to s.mode.wire, "sonnerie" to s.ring.coerceIn(0, 100), "medias" to s.media.coerceIn(0, 100))

    fun nextAlarm(at: Long?) = obj("at" to at)

    fun calendar(list: List<CalendarEvent>) = obj("evenements" to JsonArray(list.take(50).map {
        obj("titre" to t(it.title, 100), "debut" to it.start, "fin" to it.end, "lieu" to it.place?.let { p -> t(p, 100) }, "journee" to it.allDay)
    }))

    fun media(m: MediaInfo) = obj("application" to m.app?.let { t(it, 60) }, "titre" to m.title?.let { t(it, 120) }, "artiste" to m.artist?.let { t(it, 120) }, "lecture" to m.playing)

    fun opened(label: String) = obj("ouverte" to t(label, 60))

    fun state(s: PhoneStatus) = obj(
        "batterie" to s.battery?.coerceIn(0, 100), "en_charge" to s.charging, "reseau" to s.network?.wire, "mode_son" to s.soundMode?.wire,
        "capacites" to JsonArray(s.capabilities.map { JsonPrimitive(it.wire) }),
    )

    /* What the car radio reads back (null: not the shape of the contract). */

    private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.l(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
    private fun JsonObject.b(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
    private fun JsonObject.list(k: String): List<JsonObject>? = (this[k] as? JsonArray)?.map { it as? JsonObject ?: return null }

    fun readContacts(o: JsonObject): List<Contact>? = o.list("contacts")?.map { c ->
        Contact(t(c.s("nom") ?: return null, 100), c.list("numeros")?.map { n -> ContactNumber(t(n.s("numero") ?: return null, 30), t(n.s("type") ?: "", 30)) } ?: return null)
    }?.take(10)

    fun readCallLog(o: JsonObject): List<CallLogEntry>? = o.list("appels")?.map { c ->
        CallLogEntry(t(c.s("numero") ?: return null, 30), c.s("nom")?.let { t(it, 100) }, CallKind.of(c.s("type")) ?: return null, c.l("at") ?: return null, c.l("duree_s") ?: 0)
    }?.take(20)

    fun readCall(o: JsonObject): CallInfo? = CallInfo(CallStatus.of(o.s("etat")) ?: return null, o.s("numero")?.let { t(it, 30) }, o.s("nom")?.let { t(it, 100) })

    fun readMedia(o: JsonObject): MediaInfo? =
        MediaInfo(o.s("application")?.let { t(it, 60) }, o.s("titre")?.let { t(it, 120) }, o.s("artiste")?.let { t(it, 120) }, o.b("lecture") ?: return null)
}

/* ----- The phone's state for the car radio (contrat § 4, `/telephone` and `event: telephone`). ----- */

/**
 * [messages] : seulement « Lire mes messages dans la voiture » allumé ([MessagesWire]) ; null sinon. [absent] : le
 * téléphone a quitté la voiture ([CarReport.EMPTY], `{}` sur le fil) ; distinct d'un téléphone posé où rien ne joue.
 */
data class PhoneState(
    val call: CallInfo,
    val media: MediaInfo,
    val messages: MessagesTelephone? = null,
    val absent: Boolean = false,
    /** Posé sur le socle (en charge sans fil) ; null : on ne sait pas (téléphone ou site plus ancien). Croquis 144. */
    val socle: Boolean? = null,
) {
    /** Ni le numéro, ni la musique, ni les messages dans une trace (l'égalité reste celle de la classe). */
    override fun toString() = "PhoneState(masqué, appel=${call.status}, messages=${messages?.liste?.size ?: 0})"
}

object PhoneStateWire {
    /** [avecSocle] faux : un site plus ancien, qui refuse la clé `socle` (son schéma est strict). */
    fun body(s: PhoneState, avecSocle: Boolean = true): ByteArray {
        // Sorti de la voiture : un état sans appel ni musique (le site le relaie tel quel à l'autoradio).
        if (s.absent) return "{}".toByteArray()
        val m = linkedMapOf<String, JsonElement>("appel" to Results.call(s.call), "media" to Results.media(s.media))
        s.messages?.let { m["messages"] = MessagesWire.json(it) }
        if (avecSocle) s.socle?.let { m["socle"] = JsonPrimitive(it) }
        return JsonObject(m).toString().toByteArray()
    }

    fun read(o: JsonObject): PhoneState? {
        if (o["appel"] == null && o["media"] == null) return CarReport.EMPTY
        val call = (o["appel"] as? JsonObject)?.let(Results::readCall) ?: return null
        val media = (o["media"] as? JsonObject)?.let(Results::readMedia) ?: return null
        val socle = (o["socle"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
        return PhoneState(call, media, MessagesWire.read(o["messages"] as? JsonObject), socle = socle)
    }
}

/** At most one send every `everyMs`: how long to wait before the next (0: now). */
class Throttle(private val everyMs: Long) {
    private var last: Long? = null
    fun wait(now: Long): Long = last?.let { (it + everyMs - now).coerceAtLeast(0) } ?: 0
    fun sent(now: Long) { last = now }
}

/* ----- The phone's triggers (contrat § 4, `/declencheur`). ----- */

enum class Trigger(val wire: String) {
    Car("voiture"), Charger("chargeur"), HomeWifi("wifi_maison"), Home("maison");
    companion object { fun of(w: String?) = entries.firstOrNull { it.wire == w } }
}

object TriggerWire {
    fun body(t: Trigger, active: Boolean, at: Long): ByteArray =
        JsonObject(mapOf("nom" to JsonPrimitive(t.wire), "actif" to JsonPrimitive(active), "at" to JsonPrimitive(at))).toString().toByteArray()
}

/** A trigger goes on a change only, at most once every 2 s per name (the site's own bound). */
class TriggerGate(private val floorMs: Long = 2_000) {
    sealed interface Verdict {
        data object Send : Verdict
        data object Same : Verdict
        data class Later(val ms: Long) : Verdict
    }

    private val last = HashMap<Trigger, Pair<Boolean, Long>>()

    @Synchronized fun offer(t: Trigger, active: Boolean, now: Long): Verdict {
        val (was, at) = last[t] ?: return Verdict.Send
        if (was == active) return Verdict.Same
        val wait = at + floorMs - now
        return if (wait > 0) Verdict.Later(wait) else Verdict.Send
    }

    @Synchronized fun sent(t: Trigger, active: Boolean, now: Long) { last[t] = active to now }

    /**
     * Allumé depuis [RAPPEL_MS] : à redire. Le site oublie « dans la voiture » après 10 min sans nouvelles du
     * téléphone ; sans musique ni messages, seul ce rappel le tient à bord tant que le Bluetooth est connecté.
     */
    @Synchronized fun rappel(t: Trigger, now: Long): Boolean {
        val (on, at) = last[t] ?: return false
        return on && now - at >= RAPPEL_MS
    }

    companion object { const val RAPPEL_MS = 4 * 60_000L }
}

/**
 * « maison »: arrived as soon as the home Wi-Fi is there; left only after
 * `graceMs` without it (a Wi-Fi that drops a moment is not a departure).
 * Simple and safe: no geofence.
 */
class HomePresence(private val graceMs: Long = 5 * 60_000L) {
    private var home = false
    private var lostAt: Long? = null

    fun feed(homeWifi: Boolean, now: Long): Boolean {
        if (homeWifi) { home = true; lostAt = null; return true }
        if (!home) return false
        val since = lostAt ?: now.also { lostAt = it }
        if (now - since > graceMs) { home = false; lostAt = null }
        return home
    }
}

/**
 * Never read to Igor (conception § 4 bis, « écarté exprès »): a message that
 * looks like a one-time code (a 4 to 8 digit code with a word of the kind).
 * Its text is replaced, the rest of the entry stays.
 */
object Privacy {
    const val HIDDEN = "(code à usage unique : masqué)"
    private val CODE = Regex("(?<![0-9])[0-9][0-9 -]{2,8}[0-9](?![0-9])")
    private val WORDS = Regex(
        "code|otp|2fa|v[ée]rification|verification|mot de passe|password|passcode|authentif|s[ée]curit[ée]|confirm|ne le (communiquez|partagez)|one[- ]time|login|connexion",
        RegexOption.IGNORE_CASE,
    )

    fun oneTimeCode(text: String): Boolean = WORDS.containsMatchIn(text) && CODE.findAll(text).any { it.value.count(Char::isDigit) in 4..8 }

    fun shown(text: String): String = if (oneTimeCode(text)) HIDDEN else text

    /**
     * Une notification : le mot (« Code de vérification ») est souvent dans le titre et le code dans le texte. Décidé
     * sur les deux ensemble ; un code détecté masque le titre ET le texte.
     */
    fun masque(title: String, text: String): Pair<String, String> =
        if (oneTimeCode("$title $text")) HIDDEN to HIDDEN else title to text
}
