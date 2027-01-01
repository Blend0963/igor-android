package work.igor.commun

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs

/*
 * The permanent connection (plan 5): what the site sends a device on its
 * stream besides the states (messages, orders, positions), read and checked
 * here, without anything of Android; and the loop that keeps the stream open,
 * shows each message once, follows the fresh orders and acknowledges them.
 */

/**
 * A notification from Igor: plain text, never HTML, bounded (80 and 1000 characters). [trace] : le message `retour`
 * du mur (M2), le tracé seul d'une séance qui finit à la maison, pour les tablettes ([RetourMur]) ; null sinon.
 * [ouvre] : la note ou l'événement que son toucher ouvre ([Ouvre], forme fermée) ; null : l'application seulement.
 */
data class DeviceMessage(
    val id: String, val title: String, val text: String, val at: Long,
    val trace: List<work.igor.commun.explorer.PointGeo>? = null, val ouvre: Ouvre? = null,
    /** La sourdine, le mode invité ou l'alarme (lot « la maison qui écoute ») : null pour un message ordinaire. */
    val maison: work.igor.commun.maison.MessageMaison? = null,
)

/** Where « ouvrir » leads: the conversation, or a board (and one of its views). */
sealed interface OpenTarget {
    val text: String

    data object Conversation : OpenTarget { override val text = "conversation" }
    data class Board(val name: String, val view: String?) : OpenTarget {
        override val text get() = "tableau/$name" + (view?.let { "/$it" } ?: "")
    }

    companion object {
        private val BOARD = Regex("^tableau/([a-z0-9-]{1,40})(?:/([a-z0-9-]{1,60}))?$")

        /** Checked again wherever it is used (an intent may come from elsewhere). */
        fun parse(v: String?): OpenTarget? {
            if (v == null) return null
            if (v == "conversation") return Conversation
            val m = BOARD.matchEntire(v) ?: return null
            return Board(m.groupValues[1], m.groupValues[2].ifEmpty { null })
        }
    }
}

/** What Igor asks the device to do. */
sealed interface DeviceOrder {
    /** [douce] : la veille du bouton du mur (« ecran veille ») : éteint sans dire « la maison dort ». */
    data class Screen(val on: Boolean, val douce: Boolean = false) : DeviceOrder
    /** 0 to 100. */
    data class Brightness(val percent: Int) : DeviceOrder
    data object Home : DeviceOrder
    data object Ring : DeviceOrder
    /** « silence » (Igor sur le PC) : arrête la sonnerie. Un ordre à part : une version plus ancienne l'ignore au lieu de sonner. */
    data object Silence : DeviceOrder
    /** « enceinte » (la musique partout) : le téléphone allume son enceinte, la musique arrive. Ailleurs, sans effet. */
    data object Enceinte : DeviceOrder
    data class Open(val target: OpenTarget) : DeviceOrder
    /** A link to open on the phone (https only, 2000 characters at most). */
    data class Link(val url: String) : DeviceOrder
    /** A text to copy on the phone (1000 characters at most). */
    data class Text(val text: String) : DeviceOrder
    /** La voiture (plan 7) : « effacer » ou « relire » les défauts ([OBD_VALUES]) ; suivi par l'autoradio seulement. */
    data class Obd(val value: String) : DeviceOrder
    /** Un moment noté (« la voiture vibre en accélérant », croquis 245) : montré par l'autoradio seulement. */
    data class Moment(val texte: String) : DeviceOrder
    /** « Rentrer » (conception « Finir la montre », § 3) : l'itinéraire vers la maison, envoyé à la montre. */
    data class Rentrer(val mode: work.igor.commun.montre.ModeRentrer) : DeviceOrder
    /** L'essai de pilotage de Deezer sur l'autoradio ([work.igor.commun.musique.PiloteDeezer]) ; [recherche] pour « chercher ». */
    data class Deezer(val commande: work.igor.commun.musique.CommandeDeezer, val recherche: String? = null) : DeviceOrder
    /**
     * « Itinéraire vers … » (contrat L3 ↔ L6) : une notification qui ouvre le choix du trajet dans Explorer, mode
     * présélectionné ; rien ne part seul. Le site ne l'envoie qu'aux téléphones « tout » du propriétaire.
     */
    data class Destination(val trajet: work.igor.commun.explorer.TrajetDemande) : DeviceOrder

    /** In words, for the person (the notification that brings Igor in front). */
    val label: String get() = when (this) {
        is Screen -> if (on) "Allumer l'écran" else if (douce) "Mettre l'écran en veille" else "Éteindre l'écran"
        is Brightness -> "Luminosité à $percent %"
        Home -> "Revenir à l'accueil"
        Ring -> "Faire sonner l'appareil"
        Silence -> "Arrêter la sonnerie"
        Enceinte -> "Allumer l'enceinte"
        is Open -> when (val t = target) {
            OpenTarget.Conversation -> "Ouvrir la conversation"
            is OpenTarget.Board -> "Ouvrir le tableau ${t.name}" + (t.view?.let { " ($it)" } ?: "")
        }
        is Link -> "Ouvrir un lien"
        is Text -> "Un texte d'Igor"
        is Obd -> if (value == "effacer") "Effacer les défauts de la voiture" else "Relire les défauts de la voiture"
        is Moment -> "Un moment noté"
        is Rentrer -> "Rentrer à la maison (${mode.dit})"
        is Deezer -> "Deezer : " + (recherche?.let { "chercher « $it »" } ?: commande.mot)
        is Destination -> work.igor.commun.explorer.TrajetsDemandes.titre(trajet)
    }

    companion object {
        /** Ce que l'ordre `obd` sait demander, et rien d'autre. */
        val OBD_VALUES = setOf("effacer", "relire")
        const val MOMENT_MAX = 160

        /** Older than two minutes (an « allume l'écran » of the evening must not fall in the night), or too far ahead: not followed. */
        fun fresh(at: Long, siteNow: Long): Boolean = siteNow - at <= 120_000 && at - siteNow <= 5 * 60_000

        /** `https:` with a host, no space nor control character, 2000 characters at most; checked again where it is opened. */
        fun safeLink(v: String?): String? {
            if (v == null || v.length > 2_000 || v.any { it.isWhitespace() || it.isISOControl() }) return null
            val u = runCatching { java.net.URI(v) }.getOrNull() ?: return null
            if (u.scheme != "https" || u.host.isNullOrEmpty() || u.rawUserInfo != null) return null
            return v
        }
    }
}

/** Reading the events of the permanent connection: anything malformed is dropped, or only acknowledged when it has an id. */
internal object Inbox {
    val ID = Regex("^[A-Za-z0-9-]{1,64}$")

    /** Plain text: no control character but the line break, bounded. */
    fun plain(s: String, max: Int): String =
        s.filter { it == '\n' || !it.isISOControl() }.trim().take(max)

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.num(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
    private fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
    private fun JsonObject.id(): String? = str("id")?.takeIf(ID::matches)

    fun message(o: JsonObject): Event? {
        val id = o.id() ?: return null
        // Le retour à la maison sur le mur : seulement des coordonnées, lues strictement ; le reste du message est ignoré.
        if (o.str("kind") == "retour") return RetourMur.points(o)?.let { Event.Message(DeviceMessage(id, "", "", o.long("at") ?: 0, trace = it)) } ?: Event.Ignored(id)
        // La maison (sourdine, mode invité, alarme) : son propre affichage sur le téléphone ([work.igor.commun.maison]).
        work.igor.commun.maison.MaisonWire.message(o)?.let { m ->
            val titre = (m as? work.igor.commun.maison.MessageMaison.Alarme)?.titre ?: "Igor"
            return Event.Message(DeviceMessage(id, titre, "", o.long("at") ?: 0, maison = m))
        }
        if (o.str("kind") != "notification") return Event.Ignored(id)
        val title = plain(o.str("title") ?: "", 80)
        val text = plain(o.str("text") ?: "", 1000)
        if (title.isEmpty() && text.isEmpty()) return Event.Ignored(id)
        return Event.Message(DeviceMessage(id, title.ifEmpty { "Igor" }, text, o.long("at") ?: 0, ouvre = Ouvre.lis(o.str("ouvre"))))
    }

    fun order(o: JsonObject): Event? {
        val id = o.id() ?: return null
        val at = o.long("at") ?: return Event.Ignored(id)
        val order: DeviceOrder? = when (o.str("kind")) {
            "ecran" -> when (EcranOrdre.lis(o.str("value"))) {
                EcranOrdre.ALLUME -> DeviceOrder.Screen(true); EcranOrdre.ETEINT -> DeviceOrder.Screen(false)
                EcranOrdre.VEILLE -> DeviceOrder.Screen(false, douce = true); null -> null
            }
            "luminosite" -> o.num("value")?.takeIf { it in 0.0..100.0 && it == Math.floor(it) }?.let { DeviceOrder.Brightness(it.toInt()) }
            "accueil" -> DeviceOrder.Home
            "sonner" -> DeviceOrder.Ring
            // Le site l'envoie avec `value: null` ; la valeur n'est pas lue.
            "silence" -> DeviceOrder.Silence
            "enceinte" -> DeviceOrder.Enceinte
            "ouvrir" -> OpenTarget.parse(o.str("value"))?.let(DeviceOrder::Open)
            "lien" -> DeviceOrder.safeLink(o.str("value"))?.let(DeviceOrder::Link)
            "texte" -> o.str("value")?.takeIf { it.length <= 1_000 }?.let { plain(it, 1_000) }?.takeIf { it.isNotEmpty() }?.let(DeviceOrder::Text)
            "obd" -> o.str("value")?.takeIf { it in DeviceOrder.OBD_VALUES }?.let(DeviceOrder::Obd)
            // Sur une ligne, sans caractère de commande ; vide : seulement acquitté.
            "moment" -> o.str("value")?.map { if (it.isWhitespace() || it.isISOControl()) ' ' else it }?.joinToString("")?.replace(Regex(" +"), " ")?.trim()
                ?.let { if (it.codePointCount(0, it.length) <= DeviceOrder.MOMENT_MAX) it else it.substring(0, it.offsetByCodePoints(0, DeviceOrder.MOMENT_MAX)).trim() }
                ?.takeIf { it.isNotEmpty() }?.let(DeviceOrder::Moment)
            // Le site envoie toujours « pied » ou « velo » ; toute autre valeur, ou aucune : seulement acquitté.
            "rentrer" -> work.igor.commun.montre.ModeRentrer.lis(o.str("value"))?.let(DeviceOrder::Rentrer)
            "deezer" -> deezer(o)
            // Lu strictement (TrajetsDemandes) ; mal formé : seulement acquitté, et noté au journal sans nom ni position.
            "destination" -> work.igor.commun.explorer.TrajetsDemandes.lis(o)?.let(DeviceOrder::Destination)
            else -> null
        }
        return order?.let { Event.Order(id, at, it) } ?: Event.Ignored(id)
    }

    /** « chercher » demande un texte (1 à 200 caractères, sans caractère de contrôle) ; les autres commandes, aucun. */
    private fun deezer(o: JsonObject): DeviceOrder? {
        val c = work.igor.commun.musique.CommandeDeezer.lis(o.str("value")) ?: return null
        if (c != work.igor.commun.musique.CommandeDeezer.CHERCHER) return DeviceOrder.Deezer(c)
        val t = o.str("texte")?.takeIf { it.length <= work.igor.commun.musique.PiloteDeezer.MAX_RECHERCHE }
            ?.let { plain(it, work.igor.commun.musique.PiloteDeezer.MAX_RECHERCHE).replace('\n', ' ') }?.takeIf { it.isNotBlank() } ?: return null
        return DeviceOrder.Deezer(c, t)
    }

    /** Bounds only, the site's own ([PositionWire.read]); the age is the car radio's business ([RelayPolicy]). */
    fun position(o: JsonObject): Event? = PositionWire.read(o)?.let { Event.Position(it.from, it.fix) }
}

/** The ids already shown or done, so that what the site sends again is not shown twice; kept between runs. */
class SeenIds(private val max: Int = 500) {
    private val ids = LinkedHashSet<String>()

    /** False when already seen. */
    @Synchronized fun add(id: String): Boolean {
        if (!ids.add(id)) return false
        while (ids.size > max) ids.remove(ids.first())
        return true
    }

    @Synchronized fun encode(): String = ids.joinToString(",")

    companion object {
        fun decode(text: String?, max: Int = 500): SeenIds = SeenIds(max).apply {
            text?.split(',')?.filter(Inbox.ID::matches)?.forEach { add(it) }
        }
    }
}

/** What is left to acknowledge (/recu), a hundred at a time; bounded, the oldest give way. */
class AckQueue(private val max: Int = 1_000) {
    private val ids = LinkedHashSet<String>()
    val size: Int @Synchronized get() = ids.size

    @Synchronized fun add(id: String) {
        ids.add(id)
        while (ids.size > max) ids.remove(ids.first())
    }

    @Synchronized fun next(): List<String> = ids.take(100)

    @Synchronized fun done(sent: List<String>) { ids.removeAll(sent.toSet()) }
}

/**
 * The wait before opening the stream again: 1 s, doubled each time, a minute
 * at most. It starts again from 1 s only after a stream that held `stableMs`
 * (a site that closes it at once is not hammered).
 */
class Backoff(
    private val firstMs: Long = 1_000,
    private val maxMs: Long = 60_000,
    private val stableMs: Long = 30_000,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var nextMs = firstMs
    private var openedAt: Long? = null

    fun opened() { openedAt = clock() }

    /** The network is surely back: the waits start again from the first. */
    fun reset() { nextMs = firstMs }

    fun next(): Long {
        val o = openedAt
        if (o != null && clock() - o >= stableMs) nextMs = firstMs
        openedAt = null
        val wait = nextMs
        nextMs = (nextMs * 2).coerceAtMost(maxMs)
        return wait
    }
}

enum class LinkStatus {
    /** Not started (the switch is off, or the phone is not paired). */
    Off,
    Connecting,
    /** The stream is open. */
    Connected,
    /** Fallen: opened again after a wait. */
    Waiting,
    /** The site no longer knows this device: pairing again is the only way. */
    Refused,
}

/** Where the connection reads and acknowledges (the site's client; a script in tests). */
interface LinkSource {
    fun events(): Flow<Event>
    /** Acknowledges (100 ids at most); throws when it did not pass. */
    suspend fun received(ids: List<String>)
    /** The site's clock, as the device knows it (to judge an order fresh). */
    fun siteNow(): Long
}

/** What the device does with what comes (Android in the application; a recorder in tests). */
interface LinkHandler {
    suspend fun message(m: DeviceMessage)
    suspend fun order(o: DeviceOrder)
    /** A position relayed by the site (the car's head unit receives the phone's). */
    fun position(from: String, fix: Fix) {}
    /** Le guidage du téléphone, relayé par le site (l'autoradio l'affiche et le dit) ; rien à acquitter. */
    fun guidage(t: work.igor.commun.guidage.TrameGuidage) {}
    /** Un message d'Igor pour l'autoradio (objet brut, à lire strictement) ; rien à acquitter. */
    fun igor(message: kotlinx.serialization.json.JsonObject) {}
    /** The rest: Opened, the states, Reload. */
    fun other(e: Event) {}
}

/**
 * The permanent connection: opens the stream, gives each message once and
 * each fresh order once to the handler, acknowledges everything that has an
 * id (done, already seen, too old, unknown), and opens it again after a
 * growing wait when it falls. Returns only when the site refuses the device
 * (or the caller stops it).
 */
class DeviceLink(
    private val source: LinkSource,
    private val handler: LinkHandler,
    private val seen: SeenIds,
    private val backoff: Backoff = Backoff(),
    private val pause: suspend (Long) -> Unit = { delay(it) },
    /** Called when an id is newly seen (to keep the list between runs). */
    private val onSeen: (SeenIds) -> Unit = {},
) {
    private val acks = AckQueue()
    private var voitureA = Long.MIN_VALUE
    private var autoradioA = Long.MIN_VALUE
    private val VOITURE_FRAIS_MS = 120_000L
    private val _status = MutableStateFlow(LinkStatus.Connecting)
    val status: StateFlow<LinkStatus> = _status.asStateFlow()
    private val reveil = Channel<Unit>(Channel.CONFLATED)

    /** Le chemin vers le site est revenu (le tunnel remonté) : l'essai suivant est immédiat. Sans effet sur un flux ouvert. */
    fun reveille() { reveil.trySend(Unit) }

    private suspend fun attends() = coroutineScope {
        val fin = launch { pause(backoff.next()) }
        select { fin.onJoin {}; reveil.onReceive { backoff.reset() } }
        fin.cancel()
    }

    suspend fun run() {
        while (true) {
            _status.value = LinkStatus.Connecting
            try {
                source.events().collect { e -> handle(e) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (refused(e)) { _status.value = LinkStatus.Refused; return }
            }
            _status.value = LinkStatus.Waiting
            attends()
        }
    }

    private suspend fun handle(e: Event) {
        when (e) {
            Event.Opened -> { _status.value = LinkStatus.Connected; backoff.opened(); handler.other(e) }
            is Event.Message -> {
                if (seen.add(e.message.id)) { onSeen(seen); safely { handler.message(e.message) } }
                acks.add(e.message.id)
            }
            is Event.Order -> {
                if (DeviceOrder.fresh(e.at, source.siteNow()) && seen.add(e.id)) { onSeen(seen); safely { handler.order(e.order) } }
                acks.add(e.id)
            }
            is Event.Ignored -> acks.add(e.id)
            is Event.Position -> { safely { handler.position(e.from, e.fix) }; return }
            is Event.Guidage -> { safely { handler.guidage(e.trame) }; return }
            is Event.Igor -> { safely { handler.igor(e.message) }; return }
            // La voiture tourne ou non : seulement frais (2 min, à l'heure du site) et jamais plus vieux que le précédent.
            is Event.Voiture -> {
                if (abs(source.siteNow() - e.a) <= VOITURE_FRAIS_MS && e.a >= voitureA) { voitureA = e.a; handler.other(e) }
                return
            }
            // L'autoradio en ligne : un état qui peut dater (en ligne depuis des heures), jamais plus vieux que le précédent.
            is Event.Autoradio -> {
                if (e.a >= autoradioA) { autoradioA = e.a; handler.other(e) }
                return
            }
            else -> { handler.other(e); return }
        }
        // Acquitter seulement quand un id arrive (ou à l'ouverture) : un /recu en échec n'est pas
        // retenté à chaque état de la maison, mais au prochain message, ordre ou à la reconnexion.
        flush()
    }

    private suspend fun safely(block: suspend () -> Unit) {
        try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    private suspend fun flush() {
        while (acks.size > 0) {
            val batch = acks.next()
            try {
                source.received(batch)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return
            }
            acks.done(batch)
        }
    }

    /** Removed or not given a role; a restart (503), a replayed request, a wrong clock are not. */
    private fun refused(e: Throwable) = e is SiteException && (e.status == 403 || (e.status == 401 && e.error != "replayed" && e.error != "clock"))
}

/** In words, for the settings and the permanent notification. */
val LinkStatus.text: String get() = when (this) {
    LinkStatus.Off -> "Éteinte"
    LinkStatus.Connecting -> "Connexion…"
    LinkStatus.Connected -> "Igor connecté"
    LinkStatus.Waiting -> "Coupée : nouvel essai bientôt"
    LinkStatus.Refused -> "Cet appareil n'est plus reconnu par le site"
}

/** The device's own rules, by role (the tablet that replaces Fully). */
object DeviceRules {
    const val TABLET = "tablette"
    const val CAR = "autoradio"
    const val PHONE = "telephone"

    /** Le retour à la maison sur le mur (M2) : le tracé seul, sur la tablette seulement (jamais le téléphone ni l'autoradio). */
    fun retourMur(role: String?): Boolean = role == TABLET

    /** « Position du téléphone » is offered to every role but the tablet and the car radio (an unknown role: a phone). */
    fun sendsOwnPosition(role: String?): Boolean = role != TABLET && role != CAR

    /**
     * « Ce qu'Igor peut faire sur ce téléphone » (contrat téléphone-IA § 1, `phone: "tout"`): a phone only,
     * never the tablet nor the car radio nor an unknown role: the « telephone » role only, by name (the site decides in the end).
     */
    fun phoneActions(role: String?): Boolean = role == PHONE

    /**
     * « Réglages d'Igor » (clés des services) : un appareil administrateur, jamais la tablette
     * ni l'autoradio, même administrateurs (plan 2026-12-03-reglages-cles). Le site décide en dernier.
     */
    fun siteSettings(role: String?, admin: Boolean): Boolean = admin && role != TABLET && role != CAR

    /** Le mode dégradé avec Mistral (11 décembre 2026) : le téléphone et l'autoradio, jamais la tablette ni le mur. */
    fun modeDegrade(role: String?): Boolean = role == PHONE || role == CAR

    /** La clé Mistral du mode dégradé se saisit sur le téléphone administrateur seulement (l'autoradio la reçoit du site). */
    fun cleDegradeeSaisie(role: String?, admin: Boolean): Boolean = admin && role == PHONE

    /**
     * L'onglet « Santé » au bout des onglets de la maison (la montre : santé, sport, réglages) : le téléphone seulement.
     * Jamais la tablette, le mur ni l'autoradio : les données de santé n'y vont pas ([wall] : un appareil aux vues
     * imposées ou en kiosque, même avec le rôle « telephone »).
     */
    fun healthTab(role: String?, wall: Boolean): Boolean = role == PHONE && !wall

    /** The « Téléphone » screen that drives the owner's phone (`phone: "telecommande"`): the car radio only. */
    fun phoneRemote(role: String?): Boolean = role == CAR

    /** Les écrans de la voiture et la lecture OBD (plan 7) : l'autoradio seulement ; rien ne démarre ailleurs. */
    fun car(role: String?): Boolean = role == CAR

    /**
     * « Mises à jour » (plan 7) : un appareil administrateur, jamais la tablette ni l'autoradio, même administrateurs.
     * Le site décide en dernier (403 pour tout appareil non administrateur ou non confirmé).
     */
    fun updates(role: String?, admin: Boolean): Boolean = admin && role != TABLET && role != CAR

    /** « Relais GPS »: the car radio only. */
    fun relaysGps(role: String?): Boolean = role == CAR

    /**
     * L'application comme écran d'accueil d'Android : la tablette et l'autoradio, et seulement à la demande. L'autoradio
     * garde une sortie vers son lanceur d'origine (« Plus », « Ancien écran d'accueil »).
     */
    fun homeScreen(role: String?, wanted: Boolean, vues: Boolean = false): Boolean = (modeTablette(role, vues) || role == CAR) && wanted

    /** L'ordre « destination » (« Itinéraire vers … ») : un téléphone seulement, jamais la tablette ni l'autoradio. */
    fun destination(role: String?): Boolean = role != null && role != TABLET && role != CAR

    /** Full screen, always on, the way out behind the eye and the lock. */
    fun kiosk(role: String?): Boolean = role == TABLET

    /**
     * Le rôle qui décide du mode de l'appareil : celui donné à l'appairage quand le site le dit (`roleAppaire`), sinon
     * le rôle actuel. La clé retirée change le rôle actuel (« tablette-verrouillee »), jamais le mode de la tablette.
     */
    fun roleDuMode(role: String?, roleAppaire: String?): String? = roleAppaire?.takeIf { it.isNotBlank() } ?: role

    /** Le mode tablette (l'écran d'accueil possible, la section « Tablette ») : le rôle tablette, ou des vues imposées. */
    fun modeTablette(role: String?, vues: Boolean): Boolean = role == TABLET || vues

    /** « Maison verrouillée · remettez la clé » : la clé de la maison est retirée (le site le dit dans /me). */
    fun maisonVerrouillee(me: Me?): Boolean = me?.verrouillee == true

    /** Pendant le verrou, /me est relu à ce rythme (et à chaque reconnexion du flux). */
    const val RELIRE_VERROU_MS = 10_000L

    /** Ses tuiles remplissent tout l'écran, sans largeur de lecture ni rien autour (la tablette, l'autoradio). */
    fun fillsScreen(role: String?): Boolean = role == TABLET || role == CAR

    /** The window's brightness (0.01 to 1), or -1 for Android's own; never 0, a black screen looks dead. */
    fun windowBrightness(percent: Int?, follow: Boolean): Float =
        if (!follow || percent == null) -1f else percent.coerceIn(1, 100) / 100f

    /** A message's notification number: stable, and above those the application keeps for itself (under 1000). */
    fun notificationId(id: String): Int = 1_000 + (id.hashCode() and 0x3fffffff)
}

/**
 * Où en est l'écran d'accueil de la tablette, tel qu'Android le voit (mur complet, L6) ; [bouton] : « En faire l'écran
 * d'accueil » est proposé.
 */
enum class EtatAccueil(val texte: String, val bouton: Boolean) {
    ACCUEIL("Igor est l'écran d'accueil de cette tablette.", false),
    A_CHOISIR("Igor est proposé à Android : choisissez-le comme « Application d'accueil ».", true),
    AUTRE("Igor n'est pas l'écran d'accueil de cette tablette.", true),
}

/** Ce que fait le toggle « Écran d'accueil ». */
enum class GesteAccueil { Allumer, Eteindre, ChoisirCode }

/**
 * L'écran d'accueil de la tablette : sa sortie est gardée par le verrou de l'application. L'allumer sans verrou ouvre
 * d'abord le choix du code, puis l'allume (aucun message qui refuse).
 */
object EcranAccueil {
    fun geste(allumer: Boolean, verrou: Boolean): GesteAccueil = when {
        !allumer -> GesteAccueil.Eteindre
        verrou -> GesteAccueil.Allumer
        else -> GesteAccueil.ChoisirCode
    }

    /** Le code a été choisi pour l'écran d'accueil ([attendu]) : il s'allume ; un choix abandonné, rien. */
    fun allumerApresCode(attendu: Boolean, codeChoisi: Boolean): Boolean = attendu && codeChoisi

    /** Retirer le verrou laisserait la tablette sans sortie gardée : refusé tant que son écran d'accueil est voulu. */
    fun verrouRetirable(modeTablette: Boolean, accueilVoulu: Boolean): Boolean = !(modeTablette && accueilVoulu)

    /** [declare] : l'alias « Accueil » est allumé ; [parDefaut] : Android lance Igor au bouton Accueil (null : illisible). */
    fun etat(declare: Boolean, parDefaut: Boolean?): EtatAccueil = when {
        parDefaut == true -> EtatAccueil.ACCUEIL
        declare -> EtatAccueil.A_CHOISIR
        else -> EtatAccueil.AUTRE
    }
}
