package work.igor.commun

import work.igor.commun.guidage.GuidageAncienSite
import work.igor.commun.guidage.Recu
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.TrameGuidageWire
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.Base64

/** How a request reaches the site (HttpURLConnection on the phone, a script in tests). */
interface Transport {
    suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer
    /** An answer kept as bytes (a camera's picture); a transport without it reads no picture. */
    suspend fun fetch(method: String, url: String, headers: Map<String, String>): BinaryAnswer =
        throw SiteException(0, "Pas d'images sur cet appareil.")
    /** A body sent, the answer kept as bytes (Igor's voice, an MP3); a transport without it gets no sound. */
    suspend fun exchange(method: String, url: String, headers: Map<String, String>, body: ByteArray, contentType: String): BinaryAnswer =
        throw SiteException(0, "Pas de son sur cet appareil.")
}

data class Answer(val status: Int, val body: String)

sealed interface Paired {
    /** Claimed: the owner now compares this print with the site's, and confirms. */
    data class Waiting(val deviceId: String, val fingerprint: String) : Paired
    data class Refused(val reason: String) : Paired
}

data class Me(
    val id: String, val name: String, val role: String, val disarm: Boolean, val talk: Boolean, val locked: Boolean,
    /** The owner's own device: every view, everything its role lists. */
    val admin: Boolean = false,
    /** The only views this device shows (the tablet of switches), or null for all. */
    val views: List<String>? = null,
    val dashboards: List<String> = emptyList(),
    /** Where it lands ("/igor-admin" or "/igor-admin/commandes"). */
    val home: String? = null,
    /** The dashboards it may change: an administrator's only. */
    val edit: List<String> = emptyList(),
    /** Le rôle a les droits de la voiture (l'autoradio) : mesures, file, carnet, ordres `obd`. Faux sur un site ancien. */
    val vehicle: Boolean = false,
    /** Les mises à jour : appareil administrateur confirmé, et le site les a branchées. Faux sur un site ancien. */
    val updates: Boolean = false,
    /**
     * La clé de la maison est retirée : le rôle actuel ([role]) est celui de la clé retirée (contrat « son et
     * tablette », § 2). Faux sur un site plus ancien.
     */
    val verrouillee: Boolean = false,
    /** Le rôle donné à l'appairage ; null sur un site plus ancien (ou illisible). */
    val roleAppaire: String? = null,
) {
    /** Le rôle qui décide du mode de l'appareil (tablette, autoradio…) : celui de l'appairage quand le site le donne. */
    val roleDuMode: String? get() = DeviceRules.roleDuMode(role, roleAppaire)
}

/** A dashboard the device may open. */
data class BoardRef(val urlPath: String, val title: String)

/** A dashboard as the site gives it: its views as Home Assistant keeps them, and the drawing of each icon it names. */
data class RawBoard(val title: String, val views: List<JsonElement>, val icons: Map<String, String>)

data class EntityState(val entityId: String, val state: String, val attributes: JsonObject) {
    val name: String get() = (attributes["friendly_name"] as? JsonPrimitive)?.contentOrNull ?: entityId
    val unit: String? get() = (attributes["unit_of_measurement"] as? JsonPrimitive)?.contentOrNull
    val domain: String get() = entityId.substringBefore('.')
}

sealed interface Outcome {
    data object Done : Outcome
    data class Failed(val reason: String) : Outcome
}

sealed interface Disarm {
    data object Done : Disarm
    data class Wrong(val left: Int) : Disarm
    /** Three wrong codes: only the owner gives it back, on the site. */
    data object Locked : Disarm
    /** Not a code (4 to 12 digits): nothing was sent. */
    data object Invalid : Disarm
    data class Failed(val reason: String) : Disarm
}

/** Igor's answer, what he did as short labels, and the cards that answer (as the dashboards keep them). */
/** [ecouteMusique] : Igor a compris qu'il faut écouter la musique (la puce `musique`, [work.igor.commun.musique.MusiqueParIgor]). */
/**
 * [modele] : « local », « en_ligne », « aiguille » ou « repli » (en ligne, et pourquoi), quand le cœur dit qui a répondu à un tour d'appareil (lot 2) ; [ms] : la durée
 * totale côté serveur (mesure du temps).
 */
data class Reply(
    val text: String, val done: List<String>, val scene: List<JsonObject> = emptyList(), val ecouteMusique: Boolean = false,
    val modele: String? = null, val ms: Long? = null,
    /** Les pièces d'Igor de la réponse (`composition`), quand l'écran les a annoncées ; null : texte seul. */
    val composition: work.igor.commun.coeur.Composition? = null,
)

/** `error`: the site's own word for a refusal (« refused », « replayed »…), when it gave one. */
class SiteException(val status: Int, message: String, val error: String? = null) : Exception(message)

/** L'adresse et les en-têtes signés d'une lecture à ouvrir tout de suite. */
class LectureSignee(val url: String, val entetes: Map<String, String>)

/**
 * The phone's side of the site's door for applications (/site/app). Every
 * request but pairing is signed; the clock is taken from the site when the
 * phone's is wrong.
 */
class SiteClient(
    private val site: SiteAddress,
    private val signer: Signer,
    private val transport: Transport,
    deviceId: String?,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Site time minus phone time, as last learnt (kept by the app between runs). */
    clockOffset: Long = 0,
    /** How the stream of changes is opened (/site/app/evenements); none, no stream. */
    private val stream: StreamTransport? = null,
    /** Nothing at all read on the stream for this long (the site speaks every 25 s): it is dead, let go. */
    private val streamIdleMs: Long = 45_000,
    /**
     * Les types de pièces d'Igor que cet écran dessine (`X-Igor-Pieces`, coeur/PiecesIgor.kt), annoncés sur les questions à
     * Igor et les messages des fils seulement ; null : rien n'est annoncé (le cœur répond alors en texte seul).
     */
    private val piecesAnnoncees: String? = null,
) : HouseSource, LinkSource {
    var deviceId: String? = deviceId
        private set
    var clockOffset: Long = clockOffset
        private set

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun pair(code: String): Paired {
        val body = JsonObject(mapOf(
            "code" to JsonPrimitive(Protocol.normalizeCode(code)),
            "publicKey" to JsonPrimitive(Base64.getEncoder().encodeToString(signer.publicKey)),
        )).toString().toByteArray()
        val a = transport.send("POST", "${site.base}/site/app/pair", mapOf("Content-Type" to "application/json"), body)
        return when (a.status) {
            200 -> {
                val id = obj(a.body)["deviceId"]?.jsonPrimitive?.contentOrNull ?: return Paired.Refused("Réponse du site illisible.")
                if (!Regex("^[0-9a-f]{24}$").matches(id)) return Paired.Refused("Réponse du site illisible.")
                deviceId = id
                // The print shown is computed here, from this phone's own key: never the one the site says.
                Paired.Waiting(id, Protocol.fingerprint(signer.publicKey))
            }
            429 -> Paired.Refused("Trop d'essais : réessayez dans dix minutes.")
            403 -> Paired.Refused("Code faux ou périmé.")
            404 -> Paired.Refused("Ce site n'ouvre pas encore sa porte aux applications.")
            else -> Paired.Refused("Le site a répondu ${a.status}.")
        }
    }

    /** The device as the site knows it, or null while the owner has not confirmed it. */
    suspend fun me(): Me? {
        val a = signed("GET", "/site/app/me", null)
        // Waiting for the owner reads as a plain refusal; anything else is said.
        if (a.status == 401 && errorOf(a.body) == "refused") return null
        val o = obj(ok(a).body)
        val admin = o.bool("admin")
        return Me(
            id = o.str("id"), name = o.str("name"), role = o.str("role"),
            disarm = o.bool("disarm"), talk = o.bool("talk"), locked = o.bool("locked"),
            admin = admin,
            views = (o["views"] as? JsonArray)?.let { names(it, VIEW) },
            dashboards = (o["dashboards"] as? JsonArray)?.let { names(it, BOARD) } ?: emptyList(),
            home = o.str("home").takeIf { HOME.matches(it) },
            // Only an administrator edits, whatever the answer says.
            edit = if (admin) (o["edit"] as? JsonArray)?.let { names(it, BOARD) } ?: emptyList() else emptyList(),
            vehicle = o.flag("vehicle"), updates = o.flag("updates"),
            verrouillee = o.flag("verrouillee"),
            roleAppaire = (o["roleAppaire"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(AppareilsWire.ROLE::matches),
        )
    }

    /** La porte signée, pour les clients écrits hors d'ici (Porte.kt) : la voiture, les mises à jour, le lieu touché. */
    fun porte(): Porte = object : Porte, work.igor.commun.coeur.PorteStt, PorteOctets {
        override suspend fun appel(method: String, path: String, body: ByteArray?) = signed(method, path, body)
        override suspend fun appelBrut(method: String, path: String, body: ByteArray, contentType: String) = signed(method, path, body, contentType)
        override suspend fun octets(path: String): BinaryAnswer =
            geoOctets(path) ?: throw SiteException(503, "Le site vient de redémarrer : réessayez dans deux minutes.")
    }

    /**
     * Le flux signé d'un envoi (`POST`, la réponse en `text/event-stream`) : la réponse d'Igor dans un fil (K3).
     * L'horloge du site est apprise au besoin, comme pour les autres appels ; la réponse est rendue telle quelle.
     */
    fun porteFlux(): work.igor.commun.coeur.PorteFlux = work.igor.commun.coeur.PorteFlux { m, p, b ->
        val s = stream ?: throw SiteException(0, "Pas de flux sur cet appareil.")
        val id = deviceId ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
        val corps = b ?: ByteArray(0)
        var a: StreamAnswer? = null
        for (attempt in 0..1) {
            val headers = Protocol.headers(signer, id, m, site.host, p, corps, clock() + clockOffset) + mapOf("Content-Type" to "application/json") + pieces(p)
            val r = s.post(site.base + p, headers, corps)
            val serverTime = if (r.status == 401) clockRefusal(r.body) else null
            a = r
            if (serverTime == null || attempt == 1) break
            r.close()
            clockOffset = serverTime - clock()
        }
        a!!
    }

    /** Le jeton public de Mapbox et le style, pour Explorer (le rôle doit avoir droit à la carte). */
    suspend fun carte(): CarteMapbox {
        val a = signed("GET", "/site/app/geo/mapbox", null)
        if (a.status == 403) throw SiteException(403, "Ce téléphone n'a pas le droit d'ouvrir la carte.", errorOf(a.body))
        // No such route: a site older than the map's door.
        if (a.status == 404) throw SiteException(404, "Le site n'a pas encore la carte : mettez Igor à jour (0.63.0 ou plus).", errorOf(a.body))
        if (a.status == 503) throw SiteException(503, "La carte (igor-geo) ne répond pas.", errorOf(a.body))
        return CarteMapbox.lis(ok(a).body)
    }

    /**
     * igor-geo par la porte signée (/site/app/geo/…), pour Explorer : chemins jugés comme le site les juge
     * (explorer/Geo.kt), requêtes signées, et les en-têtes signés des tuiles que le moteur de carte demande lui-même.
     */
    fun geo(): work.igor.commun.explorer.Geo = work.igor.commun.explorer.GeoSite(
        hote = site.host, racine = site.base,
        demande = { m, p, b -> signed(m, p, b) },
        telecharge = { p -> geoOctets(p) },
        signe = { m, p -> deviceId?.let { id -> Protocol.headers(signer, id, m, site.host, p, ByteArray(0), clock() + clockOffset) } },
    )

    private suspend fun geoOctets(path: String): BinaryAnswer? {
        val id = deviceId ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
        for (attempt in 0..1) {
            val a = transport.fetch("GET", site.base + path, Protocol.headers(signer, id, "GET", site.host, path, ByteArray(0), clock() + clockOffset))
            if (a.status == 401) {
                val serverTime = clockRefusal(a.bytes.decodeToString())
                if (serverTime != null) { clockOffset = serverTime - clock(); continue }
            }
            return a
        }
        return null
    }

    /** Les appareils et les rôles (§ 8, appareil administrateur) ; décodage strict dans Appareils.kt. */
    suspend fun appareils(): DeviceList {
        val a = signed("GET", "/site/app/appareils", null)
        if (a.status != 200) throw SiteException(a.status, AppareilsWire.refusal(a.status, null, false), errorOf(a.body))
        return AppareilsWire.list(a.body)
    }

    /** Le code à saisir sur l'autre appareil ; rien n'est envoyé sans nom ni avec un rôle illisible. */
    suspend fun appareilCode(nom: String, role: String): PairingCode {
        val name = AppareilsWire.cleanName(nom)
        if (name.isEmpty()) throw SiteException(0, "Donnez un nom à l'appareil.")
        if (!AppareilsWire.ROLE.matches(role)) throw SiteException(0, "Choisissez un rôle.")
        val body = JsonObject(mapOf("nom" to JsonPrimitive(name), "role" to JsonPrimitive(role))).toString().toByteArray()
        val a = signed("POST", "/site/app/appareils/code", body)
        if (a.status != 200) throw SiteException(a.status, AppareilsWire.refusal(a.status, null, false, errorOf(a.body)), errorOf(a.body))
        return AppareilsWire.code(a.body)
    }

    /** Confirmer, déverrouiller, révoquer, notification d'essai. */
    suspend fun appareilGeste(geste: DeviceGesture, id: String): Outcome {
        if (!AppareilsWire.ID.matches(id)) return Outcome.Failed("Appareil inconnu.")
        val a = signed("POST", "/site/app/appareils/${geste.path}", JsonObject(mapOf("id" to JsonPrimitive(id))).toString().toByteArray())
        return if (a.status == 200) Outcome.Done else Outcome.Failed(AppareilsWire.refusal(a.status, geste, id == deviceId, errorOf(a.body)))
    }

    /** Les clés des services, réglées ou non (appareil administrateur) ; jamais leur valeur. Décodage strict dans Reglages.kt. */
    suspend fun reglagesCles(): List<ServiceKey> {
        val a = signed("GET", "/site/app/reglages/cles", null)
        if (a.status != 200) throw SiteException(a.status, ReglagesWire.refusal(a.status), ReglagesWire.word(errorOf(a.body)))
        return ReglagesWire.keys(a.body)
    }

    /** « Overpass de la maison » (croquis 157, planche C), lecture seule ; appareil administrateur. */
    suspend fun etatOverpass(): EtatOverpass {
        val a = signed("GET", "/site/app/reglages/overpass", null)
        if (a.status != 200) throw SiteException(a.status, ReglagesWire.refusal(a.status), ReglagesWire.word(errorOf(a.body)))
        return OverpassWire.lire(a.body) ?: throw SiteException(200, "Réponse du site illisible.")
    }

    /**
     * Remplace une clé ([value]) ou l'efface (null). Rien n'est envoyé pour une clé
     * hors de la liste fermée ou une valeur que le site refuserait. La valeur
     * n'apparaît dans aucune exception.
     */
    suspend fun reglageCle(name: String, value: String?): KeyState {
        if (name !in ReglagesWire.NAMES) throw SiteException(0, "Clé inconnue.")
        if (value != null) ReglagesWire.problem(name, value)?.let { throw SiteException(0, it) }
        val a = signed("POST", "/site/app/reglages/cles", ReglagesWire.body(name, value))
        if (a.status != 200) throw SiteException(a.status, ReglagesWire.refusal(a.status), ReglagesWire.word(errorOf(a.body)))
        return ReglagesWire.state(name, a.body)
    }

    suspend fun tableaux(): List<BoardRef> {
        val list = runCatching { json.parseToJsonElement(ok(signed("GET", "/site/app/tableaux", null)).body) as JsonArray }
            .getOrElse { if (it is SiteException) throw it else throw SiteException(200, "Réponse du site illisible.") }
        return list.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val path = o.str("url_path").takeIf { BOARD.matches(it) } ?: return@mapNotNull null
            BoardRef(path, o.str("title").ifBlank { path })
        }
    }

    suspend fun tableau(name: String): RawBoard {
        if (!BOARD.matches(name)) throw SiteException(0, "Nom de tableau illisible.")
        val a = signed("GET", "/site/app/tableau/$name", null)
        if (a.status == 404) throw SiteException(404, "Ce tableau n'est pas ouvert à cet appareil.")
        val o = runCatching { json.parseToJsonElement(ok(a).body) as JsonObject }
            .getOrElse { if (it is SiteException) throw it else throw SiteException(200, "Réponse du site illisible.") }
        val views = (o["views"] as? JsonArray)?.toList() ?: throw SiteException(200, "Réponse du site illisible.")
        val icons = (o["icons"] as? JsonObject)?.mapNotNull { (k, v) ->
            val path = (v as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (path != null && ICON.matches(k)) k to path else null
        }?.toMap() ?: emptyMap()
        return RawBoard(o.str("title").ifBlank { name }, views, icons)
    }

    /** What was said, as the site heard it (the recording is sent as it is, signed). */
    suspend fun transcribe(audio: ByteArray, mime: String): String {
        if (audio.isEmpty() || !AUDIO.matches(mime)) throw SiteException(0, "Enregistrement illisible.")
        val a = signed("POST", "/site/app/igor/stt", audio, mime)
        when (a.status) {
            200 -> {}
            413 -> throw SiteException(413, "L'enregistrement est trop long.")
            502 -> throw SiteException(502, "La transcription ne répond pas.")
            else -> ok(a)
        }
        return obj(a.body).str("text")
    }

    /**
     * La voix d'Igor (`POST /site/app/igor/tts`, signé) : [texte] (600 caractères au plus) rendu en MP3. Jamais
     * d'exception pour une réponse du site : le MP3, ou pourquoi il n'y en a pas (404 : site trop ancien ; 503 : aucune
     * voix réglée ; 403 ; 429 ; 400 ; 502), pour que le guidage passe à la voix du téléphone. Une erreur de réseau
     * reste une exception (comme partout ici) : à qui appelle de la prendre pour un refus.
     */
    suspend fun tts(texte: String): work.igor.commun.explorer.guidage.Synthese {
        val voix = work.igor.commun.explorer.guidage.VoixIgor
        val refus = work.igor.commun.explorer.guidage.Synthese::Refus
        val t = voix.texte(texte) ?: return refus(work.igor.commun.explorer.guidage.RefusVoix.PHRASE)
        val id = deviceId ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
        val path = "/site/app/igor/tts"
        val body = JsonObject(mapOf("text" to JsonPrimitive(t))).toString().toByteArray()
        for (attempt in 0..1) {
            val headers = Protocol.headers(signer, id, "POST", site.host, path, body, clock() + clockOffset)
            val a = transport.exchange("POST", site.base + path, headers, body, "application/json")
            if (a.status == 401) {
                val serverTime = clockRefusal(a.bytes.decodeToString())
                if (serverTime != null && attempt == 0) { clockOffset = serverTime - clock(); continue }
            }
            if (a.status != 200) return refus(voix.refus(a.status))
            val type = a.type?.substringBefore(';')?.trim()?.lowercase()
            if (type != "audio/mpeg" || a.bytes.isEmpty() || a.bytes.size > voix.MP3_MAX) return refus(work.igor.commun.explorer.guidage.RefusVoix.PANNE)
            return work.igor.commun.explorer.guidage.Synthese.Audio(a.bytes)
        }
        return refus(work.igor.commun.explorer.guidage.RefusVoix.PANNE)
    }

    /**
     * La carte du tracé d'un trajet (igor-geo `POST /geo/trace.png`, croquis 147) : l'image PNG, ou null (pas de jeton
     * Mapbox, droit refusé, réponse illisible). Une erreur de réseau reste une exception.
     */
    suspend fun carteTrace(trace: List<work.igor.commun.explorer.PointGeo>): ByteArray? {
        val body = work.igor.commun.voiture.CarteTrace.corps(trace) ?: return null
        val id = deviceId ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
        val path = work.igor.commun.voiture.CarteTrace.CHEMIN
        for (attempt in 0..1) {
            val headers = Protocol.headers(signer, id, "POST", site.host, path, body, clock() + clockOffset)
            val a = transport.exchange("POST", site.base + path, headers, body, "application/json")
            if (a.status == 401 && attempt == 0) {
                val serverTime = clockRefusal(a.bytes.decodeToString())
                if (serverTime != null) { clockOffset = serverTime - clock(); continue }
            }
            return work.igor.commun.voiture.CarteTrace.image(a)
        }
        return null
    }

    /** Ce que cette application sait lire de plus dans le flux : sans cet en-tête, le site retire les alertes et les aires de la trame (croquis 247). */
    private fun capacites(path: String): Map<String, String> = if (path == "/site/app/evenements") mapOf("x-igor-route" to "alertes") else emptyMap()

    /** Un flux signé (`text/event-stream`), tel quel : qui l'ouvre le ferme. L'horloge du site est apprise au besoin. */
    suspend fun flux(path: String): StreamAnswer {
        val s = stream ?: throw SiteException(0, "Pas de flux sur cet appareil.")
        val id = deviceId ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
        for (attempt in 0..1) {
            val a = s.open(site.base + path, Protocol.headers(signer, id, "GET", site.host, path, ByteArray(0), clock() + clockOffset) + capacites(path))
            val serverTime = (if (a.status == 401) clockRefusal(a.body) else null) ?: return a
            clockOffset = serverTime - clock()
        }
        throw SiteException(503, "Le site vient de redémarrer : réessayez dans deux minutes.")
    }

    /** Une lecture que l'appelant ouvre lui-même (le son de l'enceinte, trop long pour être gardé) ; null : non appairé. */
    fun lectureSignee(path: String): LectureSignee? =
        deviceId?.let { LectureSignee(site.base + path, Protocol.headers(signer, it, "GET", site.host, path, ByteArray(0), clock() + clockOffset)) }

    /** Le corps d'un 401 : vrai s'il donnait l'heure du site (apprise ici, la lecture est à refaire). */
    fun apprendHeure(corps: String): Boolean {
        val t = clockRefusal(corps) ?: return false
        clockOffset = t - clock()
        return true
    }

    /**
     * The changes of state as they happen. Ends when the site closes the
     * stream; the caller then reads everything again and opens it anew.
     */
    override fun events(): Flow<Event> = flow {
        val a = flux("/site/app/evenements")
        when (a.status) {
            200 -> {}
            404 -> { a.close(); throw SiteException(404, "Le site ne donne pas encore les changements en direct.") }
            else -> { a.close(); ok(Answer(a.status, a.body)) }
        }
        // Closed however this ends: the site closed it, the screen left, or the reader stopped before reading.
        try {
            emit(Event.Opened)
            val parser = SseParser()
            a.lines.idleLimit(streamIdleMs).collect { line -> parser.feed(line)?.let { emit(it) } }
        } finally {
            a.close()
        }
    }

    /** Acknowledges messages and orders (/recu): the site no longer sends them again. 100 at most. */
    override suspend fun received(ids: List<String>) {
        val body = JsonObject(mapOf("ids" to JsonArray(ids.take(100).map(::JsonPrimitive))))
        ok(signed("POST", "/site/app/recu", body.toString().toByteArray()))
    }

    override fun siteNow(): Long = clock() + clockOffset

    override suspend fun states(): List<EntityState> {
        val list = runCatching { json.parseToJsonElement(ok(signed("GET", "/site/app/states", null)).body) as JsonArray }
            .getOrElse { if (it is SiteException) throw it else throw SiteException(200, "Réponse du site illisible.") }
        return list.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o.str("entity_id").takeIf { Regex("^[a-z_]+\\.[a-z0-9_]+$").matches(it) } ?: return@mapNotNull null
            EntityState(id, o.str("state"), (o["attributes"] as? JsonObject) ?: JsonObject(emptyMap()))
        }
    }

    suspend fun service(service: String, entityIds: List<String>, data: Map<String, Any?> = emptyMap()): Outcome {
        val body = JsonObject(mapOf(
            "service" to JsonPrimitive(service),
            "entity_id" to JsonArray(entityIds.map(::JsonPrimitive)),
            "data" to toJson(data),
        ))
        val a = signed("POST", "/site/app/service", body.toString().toByteArray())
        return when (a.status) {
            200 -> Outcome.Done
            403 -> Outcome.Failed("Ce téléphone n'a pas le droit de le faire.")
            502 -> Outcome.Failed("Home Assistant ne répond pas.")
            else -> Outcome.Failed("Le site a répondu ${a.status}.")
        }
    }

    /**
     * Les sources affichées d'un lecteur, sur ses tuiles (« Sources affichées › ») : pour tous les écrans.
     * Rien ne part pour ce que le site refuserait (pas un lecteur, aucune source, plus de vingt).
     */
    suspend fun sourcesAffichees(entity: String, visibles: List<String>): Outcome {
        if (!Regex("^media_player\\.[a-z0-9_]{1,100}$").matches(entity)) return Outcome.Failed("Ce n'est pas un lecteur.")
        if (visibles.isEmpty() || visibles.size > SourcesAffichees.MAX_VISIBLES || visibles.any { !SourcesAffichees.acceptee(it) }) return Outcome.Failed("Le site a refusé ce réglage.")
        val body = JsonObject(mapOf("entity_id" to JsonPrimitive(entity), "visibles" to JsonArray(visibles.map(::JsonPrimitive))))
        val a = signed("POST", "/site/app/sources", body.toString().toByteArray())
        return when (a.status) {
            200 -> Outcome.Done
            403 -> Outcome.Failed("Cet appareil n'a pas le droit de régler ce lecteur.")
            404 -> Outcome.Failed("Ce lecteur n'est sur aucune tuile des tableaux de cet appareil.")
            429 -> Outcome.Failed("Trop de réglages d'un coup : réessayez dans quelques minutes.")
            503 -> Outcome.Failed("Le site ne peut pas encore écrire les tableaux : réglez son compte d'écriture.")
            502 -> Outcome.Failed("Home Assistant ne répond pas.")
            400 -> Outcome.Failed("Le site a refusé ce réglage.")
            else -> Outcome.Failed("Le site a répondu ${a.status}.")
        }
    }

    suspend fun disarm(code: String): Disarm {
        if (!Regex("^\\d{4,12}$").matches(code)) return Disarm.Invalid
        val a = signed("POST", "/site/app/alarme/desarmer", JsonObject(mapOf("code" to JsonPrimitive(code))).toString().toByteArray())
        return when (a.status) {
            200 -> Disarm.Done
            403 -> obj(a.body)["left"]?.jsonPrimitive?.intOrNull?.let { Disarm.Wrong(it) } ?: Disarm.Failed("Ce téléphone ne peut pas désarmer.")
            423 -> Disarm.Locked
            // Refused after sending (a request retried by the network, a removal): it may have been done.
            401 -> Disarm.Failed("Réponse incertaine du site : vérifiez l'état de l'alarme avant de réessayer.")
            429 -> Disarm.Failed("Trop d'essais à la maison : réessayez dans quelques minutes.")
            503 -> Disarm.Failed("Aucun code n'est réglé dans Home Assistant.")
            502 -> Disarm.Failed("Home Assistant ne répond pas : l'essai est compté.")
            else -> Disarm.Failed("Le site a répondu ${a.status}.")
        }
    }

    /**
     * Une question à Igor ; [images] (contrat K3 : 4 au plus, 8 Mo en tout, JPEG, PNG ou WebP) vérifiées avant
     * l'envoi. Sans image, le corps reste celui d'avant.
     */
    suspend fun ask(text: String, images: List<work.igor.commun.coeur.ImageJointe> = emptyList(), voix: Boolean = false): Reply {
        work.igor.commun.coeur.Images.probleme(images)?.let { throw SiteException(0, it) }
        val body = JsonObject(buildMap {
            put("text", JsonPrimitive(text))
            if (images.isNotEmpty()) put("images", work.igor.commun.coeur.Images.json(images))
            // Une question dite au micro, ou posée à l'assistant vocal (que du vocal, même tapée) : le cœur répond dans
            // le style de la voix (courte, sans Markdown). La conversation écrite n'envoie jamais ce champ.
            if (voix) put("voix", JsonPrimitive(true))
        })
        val a = signed("POST", "/site/app/igor/ask", body.toString().toByteArray())
        when (a.status) {
            413 -> throw SiteException(413, "Les images sont trop lourdes (8 Mo en tout au plus).")
            415 -> throw SiteException(415, "Seules les photos JPEG, PNG ou WebP passent.")
            429 -> throw SiteException(429, "Trop de questions : attendez une minute.")
            502 -> throw SiteException(502, "Igor ne répond pas.")
        }
        val o = obj(ok(a).body)
        val done = (o["actions"] as? JsonArray)?.mapNotNull { ((it as? JsonObject)?.get("label") as? JsonPrimitive)?.contentOrNull } ?: emptyList()
        val scene = (o["scene"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
        val vrai = { k: String -> (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true }
        // « en_ligne » se précise : « aiguille » (une demande que seul le modèle en ligne sait faire), « repli » (le local trop lent).
        val modele = (o["modele"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it == "local" || it == "en_ligne" }
            ?.let { if (it == "en_ligne" && vrai("repli")) "repli" else if (it == "en_ligne" && vrai("aiguille")) "aiguille" else it }
        val ms = (o["ms"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }?.toLong()
        return Reply(o.str("answer"), done, scene, work.igor.commun.musique.MusiqueParIgor.demandee(o["actions"] as? JsonArray), modele = modele, ms = ms, composition = work.igor.commun.coeur.PiecesIgor.lis(o["composition"]))
    }

    /**
     * Une phrase d'Igor sans aucun outil (`POST /site/app/igor/phrase`), pour Explorer : [question], les mots de
     * l'utilisateur (500 caractères au plus) ; [contexte], les données venues d'ailleurs (4000 au plus), que le site
     * traite comme des données. null : le site est plus ancien que cette route (404) ; rien d'autre n'est essayé.
     */
    suspend fun phrase(question: String?, contexte: String, format: work.igor.commun.explorer.FormatPhrase): String? {
        val c = contexte.trim().take(work.igor.commun.explorer.DemandePhrase.CONTEXTE_MAX)
        if (c.isEmpty()) throw SiteException(0, "Rien à demander à Igor.")
        val q = question?.trim()?.take(work.igor.commun.explorer.DemandePhrase.QUESTION_MAX)?.takeIf { it.isNotEmpty() }
        val body = JsonObject(buildMap {
            if (q != null) put("question", JsonPrimitive(q))
            put("contexte", JsonPrimitive(c))
            put("format", JsonPrimitive(format.cle))
        }).toString().toByteArray()
        val a = signed("POST", "/site/app/igor/phrase", body)
        when (a.status) {
            404 -> return null
            429 -> throw SiteException(429, "Trop de questions : attendez une minute.")
            502 -> throw SiteException(502, "Igor ne répond pas.")
        }
        val o = obj(ok(a).body)
        if (!o.bool("ok")) throw SiteException(200, "Igor n'a pas pu répondre.", o.str("error").ifEmpty { null })
        return o.str("text")
    }

    /**
     * This device's position (plan 5, `POST /position`, for the roles that
     * send it); a fix without a usable place is not sent. The site answers
     * 429 under 5 s: [Delivery.TooSoon], never retried here.
     */
    suspend fun sendPosition(fix: Fix): Delivery {
        val body = PositionWire.body(fix) ?: return Delivery.Failed("Position illisible.")
        return delivery(signed("POST", "/site/app/position", body))
    }

    /**
     * Les transports favoris, pour les « Prochains passages » du mur (`POST /transports/favoris`, le téléphone du
     * propriétaire seulement) : la liste entière, des arrêts publics, jamais la position du téléphone. Un site plus
     * ancien ou sans mur répond 404 : rien à refaire.
     */
    suspend fun sendFavoris(l: List<work.igor.commun.explorer.FavoriTransport>): Delivery {
        val a = signed("POST", "/site/app/transports/favoris", ("{\"favoris\":" + work.igor.commun.explorer.Favoris.ecris(l) + "}").toByteArray())
        return if (a.status == 404) Delivery.NotAllowed else delivery(a)
    }

    /** Battery, charging, screen (plan 5, `POST /etat`); 429 under 2 s: [Delivery.TooSoon]. */
    suspend fun sendState(state: DeviceState): Delivery {
        val dit = if (sansRinger) state.copy(ringer = null) else state
        val body = DeviceStateWire.body(dit) ?: return Delivery.Failed("Rien à dire.")
        val a = signed("POST", "/site/app/etat", body)
        // Un site plus ancien (schéma strict) refuse tout l'état pour le champ `ringer` qu'il ne connaît pas : l'état
        // repart sans lui, et ce client ne le joint plus. Le refus (400) vient avant le compte des 2 s.
        if (a.status == 400 && dit.ringer != null) {
            sansRinger = true
            val sans = DeviceStateWire.body(dit.copy(ringer = null)) ?: return delivery(a)
            return delivery(signed("POST", "/site/app/etat", sans))
        }
        return delivery(a)
    }

    /** Ce site a refusé un état qui portait `ringer` ([sendState]). */
    @Volatile private var sansRinger = false

    /** The phone's answer to an action (contrat téléphone-IA § 2, `POST /reponse`); 404: no longer waited for. */
    suspend fun answer(id: String, outcome: ActionOutcome): Delivery = delivery(signed("POST", "/site/app/reponse", ActionReplyWire.body(id, outcome)))

    /** A trigger of the phone (contrat § 4, `POST /declencheur`); 429 under 2 s per name. */
    suspend fun sendTrigger(t: Trigger, active: Boolean, at: Long): Delivery = delivery(signed("POST", "/site/app/declencheur", TriggerWire.body(t, active, at)))

    /** La sonnerie demandée par Igor est finie (« Je l'ai », la notification, la durée) : le PC cesse de dire « Il sonne ». */
    suspend fun sendSonnerieFinie(): Delivery = delivery(signed("POST", "/site/app/sonnerie/finie", "{}".encodeToByteArray()))

    /** The call and the music, for the car radio (contrat § 4, `POST /telephone`); 429 under 1 s. */
    suspend fun sendPhoneState(s: PhoneState): Delivery {
        val avec = s.socle != null && !siteSansSocle
        val a = signed("POST", "/site/app/telephone", PhoneStateWire.body(s, avecSocle = avec))
        // Un site plus ancien refuse la clé `socle` (400) : l'état repart sans elle, et ne la porte plus ensuite.
        if (a.status == 400 && avec) {
            siteSansSocle = true
            return delivery(signed("POST", "/site/app/telephone", PhoneStateWire.body(s, avecSocle = false)))
        }
        return delivery(a)
    }

    /** Le site a refusé `socle` dans l'état du téléphone : il est plus ancien que le croquis 144. */
    @Volatile private var siteSansSocle = false

    /**
     * Le guidage, pour l'autoradio (`POST /site/app/guidage`, une trame par seconde au plus : 429 en dessous).
     * La réponse `{ ok, recu }` dit combien d'autoradios écoutent ; un refus, un autre téléphone qui guide (409),
     * une réponse illisible ou une trame hors du contrat (jamais envoyée) comptent zéro : le téléphone garde la voix.
     * Une panne du réseau se lève comme pour les envois voisins.
     */
    suspend fun sendGuidage(t: TrameGuidage): Recu {
        // Croquis 147 : un site d'avant la 0.98 refuse le prix des péages (400) ; la trame repart sans, et le téléphone
        // s'en souvient jusqu'à la fin du guidage (une trame sans guidage remet à zéro).
        if (!t.guide) { GuidageAncienSite.sansPrixPeage = false; GuidageAncienSite.sansAlertes = false }
        var envoyee = if (GuidageAncienSite.sansPrixPeage) TrameGuidageWire.sansPrixPeage(t) else t
        if (GuidageAncienSite.sansAlertes) envoyee = TrameGuidageWire.sansAlertes(envoyee)
        val body = TrameGuidageWire.body(envoyee) ?: return Recu(0, Delivery.Failed("Trame de guidage hors du contrat."))
        var a = signed("POST", "/site/app/guidage", body)
        // Croquis 247 : un site d'avant la 0.141 refuse les alertes et les aires ; elles partent d'abord.
        if (a.status == 400 && TrameGuidageWire.aAlertes(envoyee)) {
            GuidageAncienSite.sansAlertes = true
            envoyee = TrameGuidageWire.sansAlertes(envoyee)
            a = signed("POST", "/site/app/guidage", TrameGuidageWire.body(envoyee) ?: return Recu(0, Delivery.Failed("Trame de guidage hors du contrat.")))
        }
        if (a.status == 400 && TrameGuidageWire.aPrixPeage(envoyee)) {
            GuidageAncienSite.sansPrixPeage = true
            val sans = TrameGuidageWire.body(TrameGuidageWire.sansPrixPeage(envoyee)) ?: return Recu(0, Delivery.Failed("Trame de guidage hors du contrat."))
            a = signed("POST", "/site/app/guidage", sans)
        }
        if (a.status == 409) return Recu(0, Delivery.Failed("Un autre téléphone guide déjà."))
        val envoi = delivery(a)
        return if (envoi == Delivery.Done) Recu(TrameGuidageWire.recu(a.body), envoi, TrameGuidageWire.alertesLues(a.body)) else Recu(0, envoi)
    }

    /**
     * La route du guidage pour le cœur (croquis 157, `POST /site/app/guidage/trace`) : les outils de la voiture
     * cherchent sur elle. Faux : pas arrivée (réseau, refus, site d'avant la 0.100 : 404) ; on retentera.
     */
    suspend fun sendTrace(t: work.igor.commun.guidage.TraceGuidage): Boolean {
        val body = work.igor.commun.guidage.TraceGuidageWire.body(t) ?: return false
        return signed("POST", "/site/app/guidage/trace", body).status == 200
    }

    /**
     * « Sur le trajet » à l'autoradio (croquis 157, planche B) : le cœur cherche sur la route du téléphone du même
     * propriétaire. Rend le statut (404 : pas de guidage ; 429 : trop tôt) et la réponse lue (200 seulement).
     */
    suspend fun leLongAutoradio(genres: List<String>): Pair<Int, work.igor.commun.explorer.ReponseLeLong?> {
        val corps = JsonObject(mapOf("genres" to kotlinx.serialization.json.JsonArray(genres.distinct().take(4).map(::JsonPrimitive)))).toString().toByteArray()
        val a = signed("POST", "/site/app/guidage/le-long", corps)
        val r = if (a.status == 200) runCatching { (json.parseToJsonElement(a.body) as? JsonObject)?.let(work.igor.commun.explorer.LeLongWire::lire) }.getOrNull() else null
        return a.status to r
    }

    /** La fin du guidage : le site oublie la route. */
    suspend fun clearTrace(): Boolean = signed("DELETE", "/site/app/guidage/trace", null).status == 200

    /**
     * The car radio drives the owner's phone (contrat § 5, `POST /telecommande`):
     * the reduced list only, never sent otherwise.
     */
    suspend fun remote(action: PhoneAction): ActionOutcome {
        if (!action.name.remote) return ActionOutcome.Err(ActionError.Refused, "L'autoradio ne peut pas le demander.")
        val (nom, args) = Actions.encode(action)
        val a = signed("POST", "/site/app/telecommande", JsonObject(mapOf("nom" to JsonPrimitive(nom), "arguments" to args)).toString().toByteArray())
        val read = runCatching { json.parseToJsonElement(a.body) as? JsonObject }.getOrNull()?.let(ActionReplyWire::read)
        if (read != null) return read
        return when (a.status) {
            401, 403 -> ActionOutcome.Err(ActionError.Refused, "Cet autoradio n'a pas le droit de piloter le téléphone.")
            429 -> ActionOutcome.Err(ActionError.Limit, "Trop de demandes : réessayez dans un instant.")
            else -> ActionOutcome.Err(ActionError.Failed, "Le site a répondu ${a.status}.")
        }
    }

    // ----- What the cards read (contract § 7). -----

    /** A reading service's answer (`resultat`, null when the service gave none); only the closed list is asked. */
    suspend fun lire(service: String, data: JsonObject = JsonObject(emptyMap())): JsonElement {
        if (service !in READ_SERVICES) throw SiteException(0, "Service de lecture inconnu.")
        val body = JsonObject(mapOf("service" to JsonPrimitive(service), "data" to data)).toString().toByteArray()
        val o = runCatching { json.parseToJsonElement(ok(signed("POST", "/site/app/lire", body)).body) as JsonObject }
            .getOrElse { if (it is SiteException) throw it else throw SiteException(200, "Réponse du site illisible.") }
        return o["resultat"] ?: throw SiteException(200, "Réponse du site illisible.")
    }

    /** A few entities over the last hours (8 at most, 1 to 168 h). */
    suspend fun historique(entities: List<String>, hours: Int): Map<String, List<Point>> {
        val ids = entities.filter(ENTITY::matches).distinct().take(8)
        if (ids.isEmpty()) return emptyMap()
        val a = signed("GET", "/site/app/historique?entites=${ids.joinToString(",")}&heures=${hours.coerceIn(1, 168)}", null)
        return CardWire.series(answerObject(a))
    }

    /** Home Assistant's statistics, by hour or by day (8 entities, 1 to 2160 h). */
    suspend fun statistiques(entities: List<String>, period: String, hours: Int): Map<String, List<Stat>> {
        val ids = entities.filter(ENTITY::matches).distinct().take(8)
        if (ids.isEmpty()) return emptyMap()
        val body = JsonObject(mapOf(
            "entites" to JsonArray(ids.map(::JsonPrimitive)),
            "periode" to JsonPrimitive(if (period == "day") "day" else "hour"),
            "heures" to JsonPrimitive(hours.coerceIn(1, 2160)),
        )).toString().toByteArray()
        return CardWire.stats(answerObject(signed("POST", "/site/app/statistiques", body)))
    }

    /** A camera's (or an image entity's) picture, JPEG or PNG, 4 MB at most; null when there is none. */
    suspend fun image(entity: String): ByteArray? {
        if (!PICTURE.matches(entity)) throw SiteException(0, "Pas une caméra.")
        val id = deviceId ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
        val path = "/site/app/image?entity=$entity"
        for (attempt in 0..1) {
            val a = transport.fetch("GET", site.base + path, Protocol.headers(signer, id, "GET", site.host, path, ByteArray(0), clock() + clockOffset))
            if (a.status == 401) {
                val serverTime = clockRefusal(a.bytes.decodeToString())
                if (serverTime != null) { clockOffset = serverTime - clock(); continue }
            }
            if (a.status != 200) return null
            val type = a.type?.substringBefore(';')?.trim()?.lowercase()
            if (type != "image/jpeg" && type != "image/png") return null
            return a.bytes.takeIf { it.isNotEmpty() && it.size <= 4 * 1024 * 1024 }
        }
        return null
    }

    /** The rooms and each entity's device (Docker, Proxmox, the alarm clock find theirs by it). */
    suspend fun registre(): Registry = CardWire.registry(answerObject(signed("GET", "/site/app/registre", null)))

    private fun answerObject(a: Answer): JsonObject = runCatching { json.parseToJsonElement(ok(a).body) as JsonObject }
        .getOrElse { if (it is SiteException) throw it else throw SiteException(200, "Réponse du site illisible.") }

    private fun delivery(a: Answer): Delivery = when (a.status) {
        200, 204 -> Delivery.Done
        403 -> Delivery.NotAllowed
        429 -> Delivery.TooSoon
        401 -> Delivery.Failed("Cet appareil n'est pas (ou plus) reconnu par le site.")
        else -> Delivery.Failed("Le site a répondu ${a.status}.")
    }

    private suspend fun signed(method: String, path: String, body: ByteArray?, contentType: String = "application/json"): Answer {
        val id = deviceId ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
        var answer: Answer? = null
        for (attempt in 0..1) {
            val headers = Protocol.headers(signer, id, method, site.host, path, body ?: ByteArray(0), clock() + clockOffset) +
                (if (body != null) mapOf("Content-Type" to contentType) else emptyMap()) + pieces(path)
            val a = transport.send(method, site.base + path, headers, body)
            val serverTime = if (a.status == 401) clockRefusal(a.body) else null
            if (serverTime == null) return a
            clockOffset = serverTime - clock()
            answer = a
        }
        // Twice the clock, with the site's own time: the site has just started and refuses what it cannot vouch for.
        throw SiteException(503, "Le site vient de redémarrer : réessayez dans deux minutes.")
    }

    /** `X-Igor-Pieces` sur `/igor/ask` et `/fils/:id/message` seulement (hors de la signature : il ne change que la forme de la réponse). */
    private fun pieces(path: String): Map<String, String> {
        val a = piecesAnnoncees?.takeIf { it.isNotEmpty() } ?: return emptyMap()
        return if (path == "/site/app/igor/ask" || FILS_MESSAGE.matches(path)) mapOf(work.igor.commun.coeur.PiecesIgor.ENTETE to a) else emptyMap()
    }

    private fun errorOf(body: String): String? = runCatching { obj(body)["error"]?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun clockRefusal(body: String): Long? = runCatching {
        val o = obj(body)
        if (o["error"]?.jsonPrimitive?.contentOrNull == "clock") o["serverTime"]?.jsonPrimitive?.longOrNull else null
    }.getOrNull()

    private fun ok(a: Answer): Answer {
        if (a.status == 200) return a
        val why = when (a.status) {
            401 -> "Ce téléphone n'est pas (ou plus) reconnu par le site."
            403 -> "Ce téléphone n'a pas le droit de le faire."
            429 -> "Trop de demandes : réessayez dans une minute."
            502 -> "Home Assistant ne répond pas."
            else -> "Le site a répondu ${a.status}."
        }
        throw SiteException(a.status, why, errorOf(a.body))
    }

    private fun names(a: JsonArray, shape: Regex) = a.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.takeIf(shape::matches) }

    private companion object {
        val BOARD = Regex("^igor-[a-z0-9-]{1,40}$")
        val VIEW = Regex("^[a-z0-9-]{1,60}$")
        val HOME = Regex("^/igor-[a-z0-9-]{1,40}(/[a-z0-9-]{1,60})?$")
        val ICON = Regex("^mdi:[a-z0-9-]{1,64}$")
        val AUDIO = Regex("^audio/[a-z0-9.+-]{1,40}$")
        val PICTURE = Regex("^(camera|image)\\.[a-z0-9_]+$")
        val FILS_MESSAGE = Regex("^/site/app/fils/[A-Za-z0-9_:.-]{1,100}/message$")
    }

    private fun obj(text: String): JsonObject = runCatching { json.parseToJsonElement(text).jsonObject }.getOrElse { JsonObject(emptyMap()) }
    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull ?: ""
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
    /** Un vrai booléen JSON, rien d'autre ("true" entre guillemets ne vaut pas oui). */
    private fun JsonObject.flag(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: false

    private fun toJson(v: Any?): JsonElement = when (v) {
        null -> JsonNull
        is JsonElement -> v
        is Number -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is String -> JsonPrimitive(v)
        is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k.toString() to toJson(x) })
        is List<*> -> JsonArray(v.map(::toJson))
        else -> JsonPrimitive(v.toString())
    }
}
