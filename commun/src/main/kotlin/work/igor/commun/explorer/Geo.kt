package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import work.igor.commun.Answer
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * igor-geo, tel qu'Explorer le voit : toujours par le site d'Igor, porte signée des appareils
 * (/site/app/geo/<chemin d'igor-geo sans « /geo/ »>). Les chemins sont ceux d'igor-geo (geo/igor_geo/areas) :
 * « places/info », « trips », « spare/style.json »… ; un service est appelé par son nom (« route », « car_status »).
 */
interface Geo {
    /** L'adresse de la porte, « https://<site>/site/app/geo/ » : ce que le moteur de carte demande sous elle est signé ([entetes]). */
    val base: String

    suspend fun get(chemin: String, parametres: Map<String, String> = emptyMap()): JsonElement
    suspend fun post(chemin: String, corps: JsonElement): JsonElement
    /** DELETE (un lieu gardé : « saved/<id> ») ; une porte qui ne le sait pas refuse. */
    suspend fun supprime(chemin: String): JsonElement = throw GeoException(405, "La carte ne sait pas retirer ceci.")
    /** Un service d'igor-geo (POST /geo/call/<nom>) ; la réponse est toujours un objet. */
    suspend fun appel(service: String, donnees: JsonObject = JsonObject(emptyMap())): JsonObject
    /** Des octets (l'aperçu d'un souvenir…) ; null si igor-geo n'en a pas (404, autre chose qu'une image…). */
    suspend fun octets(chemin: String, parametres: Map<String, String> = emptyMap()): ByteArray?

    /**
     * Les en-têtes signés d'une requête GET que le moteur de carte fait lui-même (tuiles, polices, style du fond d'Igor),
     * ou null si l'adresse n'est pas exactement sous [base] (autre hôte, autre port, http, chemin refusé par le site)
     * ou pas sous un fond du moteur ([GeoChemin.FONDS_DU_MOTEUR]) : rien d'autre n'est jamais signé.
     */
    fun entetes(methode: String, url: String): Map<String, String>?
}

/**
 * Un refus de la carte, dit en français ([RaisonGeo]). `status` 0 : refusé avant de partir (chemin, nom de service) ;
 * [RaisonGeo.CONNEXION] (-1) : la requête n'est pas arrivée au site (réseau) ; sinon l'état HTTP.
 */
class GeoException(val status: Int, message: String) : Exception(message)

/**
 * Comment Explorer atteint igor-geo : l'application (module téléphone) branche ici son client du site au démarrage,
 * comme pour [work.igor.commun.SourceCarte].
 */
object SourceGeo {
    /** Branché par l'application : un accès neuf, ou null si l'appareil n'est pas appairé. */
    @Volatile var ouvre: (() -> Geo?)? = null

    /** L'accès à igor-geo, à prendre une fois à l'ouverture d'Explorer (il garde l'heure du site qu'il apprend). */
    var geo: Geo?
        get() = ouvre?.invoke()
        set(v) { ouvre = v?.let { g -> { g } } }
}

/** Les chemins, jugés comme geo-relay.ts (geoPath) les juge : ce que le site refuserait ne part pas. */
object GeoChemin {
    const val PORTE = "/site/app/geo/"
    private val SEGMENT = Regex("^[A-Za-z0-9._~,%+-]+$")
    private val MOT_CACHE = Regex("%(?:[46][1-9a-f]|[57][0-9a]|3[0-9]|2[de]|5f|7e)", RegexOption.IGNORE_CASE)
    private val INTERDIT = Regex("[/\\\\{}\\x00-\\x1f\\x7f]")
    private val REQUETE = Regex("^[\\x21-\\x22\\x24-\\x7e]*$")
    val SERVICE = Regex("^[a-z][a-z0-9_]{0,39}$")

    fun valide(chemin: String): Boolean {
        if (chemin.isEmpty() || chemin.length > 512 || chemin.contains("..")) return false
        val segments = chemin.split('/')
        for (s in segments) {
            if (!SEGMENT.matches(s)) return false
            val clair = runCatching { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrNull() ?: return false
            if (clair == "." || clair == ".." || INTERDIT.containsMatchIn(clair)) return false
            if (MOT_CACHE.containsMatchIn(s)) return false
        }
        val premier = runCatching { URLDecoder.decode(segments[0].replace("+", "%2B"), "UTF-8") }.getOrDefault(segments[0])
        return premier.lowercase() != "internal"
    }

    fun requeteValide(requete: String): Boolean = REQUETE.matches(requete)

    /**
     * Les seuls coins de la porte que le moteur de carte demande lui-même, donc les seuls qu'il fait signer
     * ([Geo.entetes]) : les fonds d'igor-geo, tels que CarteMapbox et StylesCarte les produisent —
     * « basemap/{z}/{x}/{y}.png » (TomTom), « spare/… » (carte d'Igor : tuiles, polices, style),
     * « offline/… » (hors ligne), et les tuiles d'Igor Sport « sport/tuiles/{z}/{x}/{y}.pbf » ([duMoteur]). Jamais les lieux gardés, les trajets, les services, les souvenirs, la voiture.
     */
    val FONDS_DU_MOTEUR = setOf("basemap", "spare", "offline")

    /** Le chemin (déjà [valide]) est-il sous un fond du moteur ? (premier segment exact, et quelque chose dessous) */
    fun duMoteur(chemin: String): Boolean {
        val segments = chemin.split('/')
        if (segments.size == 5 && segments[0] == "sport") return TUILE_SPORT.matches(chemin)
        return segments.size >= 2 && segments[0] in FONDS_DU_MOTEUR && segments.drop(1).all { it.isNotEmpty() }
    }

    /** Les tuiles d'Igor Sport (croquis 156) : seulement « sport/tuiles/z/x/y.pbf », rien d'autre sous « sport/ ». */
    private val TUILE_SPORT = Regex("^sport/tuiles/\\d{1,2}/\\d{1,6}/\\d{1,6}\\.pbf$")

    /** « /site/app/geo/<chemin>?<paramètres encodés> » ; le chemin doit être [valide]. */
    fun adresse(chemin: String, parametres: Map<String, String>): String {
        if (!valide(chemin)) throw GeoException(0, "Adresse de carte refusée : $chemin")
        val q = parametres.entries.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        return PORTE + chemin + if (q.isEmpty()) "" else "?$q"
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

/**
 * La porte branchée sur un client du site : [demande] fait une requête signée (et reprend l'heure du site s'il le faut),
 * [telecharge] lit des octets signés, [signe] donne les en-têtes signés d'une adresse (chemin et requête).
 */
class GeoSite(
    private val hote: String,
    racine: String,
    private val demande: suspend (methode: String, chemin: String, corps: ByteArray?) -> Answer,
    private val telecharge: suspend (chemin: String) -> work.igor.commun.BinaryAnswer?,
    private val signe: (methode: String, chemin: String) -> Map<String, String>?,
) : Geo {
    override val base: String = racine.trimEnd('/') + GeoChemin.PORTE
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement =
        lis(envoie("GET", GeoChemin.adresse(chemin, parametres), null))

    override suspend fun post(chemin: String, corps: JsonElement): JsonElement =
        lis(envoie("POST", GeoChemin.adresse(chemin, emptyMap()), corps.toString().toByteArray()))

    override suspend fun supprime(chemin: String): JsonElement =
        lis(envoie("DELETE", GeoChemin.adresse(chemin, emptyMap()), null))

    /** La requête signée ; ce qui l'empêche d'arriver (réseau, appairage perdu) devient un [GeoException] qui dit pourquoi. */
    private suspend fun envoie(methode: String, chemin: String, corps: ByteArray?): Answer =
        try { demande(methode, chemin, corps) }
        catch (x: kotlinx.coroutines.CancellationException) { throw x }
        catch (x: Exception) { throw RaisonGeo.echec(x) }

    override suspend fun appel(service: String, donnees: JsonObject): JsonObject {
        if (!GeoChemin.SERVICE.matches(service)) throw GeoException(0, "Service de carte refusé : $service")
        return post("call/$service", donnees) as? JsonObject ?: JsonObject(emptyMap())
    }

    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? {
        val a = telecharge(GeoChemin.adresse(chemin, parametres)) ?: return null
        if (a.status != 200 || a.bytes.isEmpty()) return null
        return a.bytes
    }

    override fun entetes(methode: String, url: String): Map<String, String>? {
        if (methode != "GET" && methode != "HEAD") return null
        if (url.contains('#') || url.length > 4096) return null
        val prefixe = "https://$hote${GeoChemin.PORTE}"
        if (!url.startsWith(prefixe)) return null
        val reste = url.substring(prefixe.length)
        val chemin = reste.substringBefore('?')
        val requete = if ('?' in reste) reste.substringAfter('?') else ""
        if (!GeoChemin.valide(chemin) || !GeoChemin.requeteValide(requete) || !GeoChemin.duMoteur(chemin)) return null
        return signe(methode, GeoChemin.PORTE + reste)
    }

    private fun lis(a: Answer): JsonElement {
        if (a.status != 200) throw GeoException(a.status, RaisonGeo.refus(a.status, a.body))
        return runCatching { json.parseToJsonElement(a.body) }.getOrElse { throw GeoException(200, "Réponse de la carte illisible.") }
    }
}

/**
 * Une seule chose posée à la fois dans un endroit global (l'intercepteur du moteur de carte, un par processus) :
 * [pose] rend un jeton ; [retire] n'enlève que si ce jeton est encore celui qui est posé. Une ancienne Explorer qui
 * finit après l'ouverture d'une nouvelle ne lui retire donc rien.
 */
class PoseUnique<T : Any>(private val applique: (T?) -> Unit) {
    @Volatile var posee: T? = null
        private set

    @Synchronized fun pose(t: T?): T? {
        if (t == null) return null
        posee = t
        applique(t)
        return t
    }

    @Synchronized fun retire(t: T?) {
        if (t == null || posee !== t) return
        posee = null
        applique(null)
    }
}
