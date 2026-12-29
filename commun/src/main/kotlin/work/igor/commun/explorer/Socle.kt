package work.igor.commun.explorer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.security.SecureRandom

/*
 * Le trajet en voiture (conception igor-geo-explorer-socle § 4 ; croquis 64 ; croquis 153) : le téléphone connecté en
 * Bluetooth à la voiture enregistre le trajet (GPS en arrière-plan, notification permanente), qu'il charge ou non. Le
 * socle (la charge, la voiture connectée) ne fait que basculer l'écran vers la carte ([PoseSocle]). La logique est ici,
 * en Kotlin pur ; le téléphone (module telephone) n'y met que la charge, le Bluetooth, le GPS et le réseau.
 */

sealed interface EvenementSocle {
    data class Commence(val t: Long) : EvenementSocle
    /** Le Bluetooth revenu avant 3 minutes : le même trajet continue (station-service, péage). */
    data class Reprend(val t: Long) : EvenementSocle
    /** [fin] : quand le Bluetooth a disparu (ou le bouton « Terminer »). */
    data class Termine(val fin: Long) : EvenementSocle
}

/** Le Bluetooth de la voiture et la minuterie de 3 minutes. [tic] doit être appelé régulièrement (chaque minute suffit à peu près). */
class DetecteurSocle(private val graceMs: Long = GRACE_MS) {
    private var debut: Long? = null
    private var perduDepuis: Long? = null
    /** Terminé à la main : on attend que le Bluetooth soit perdu avant d'en recommencer un. */
    private var attendDepart = false

    val enTrajet: Boolean get() = debut != null
    /** En trajet, le Bluetooth perdu (le moteur coupé) depuis moins de 3 min : la notification offre « Fin de trajet » (croquis 154). */
    val horsVoiture: Boolean get() = debut != null && perduDepuis != null

    /** [voiture] : connecté au Bluetooth de la voiture (croquis 153 : la charge ne compte plus). */
    fun etat(voiture: Boolean, t: Long): EvenementSocle? {
        val sur = voiture
        if (!sur) {
            attendDepart = false
            if (debut != null && perduDepuis == null) perduDepuis = t
            return null
        }
        if (attendDepart) return null
        if (debut == null) { debut = t; perduDepuis = null; return EvenementSocle.Commence(t) }
        if (perduDepuis != null) { perduDepuis = null; return EvenementSocle.Reprend(t) }
        return null
    }

    fun tic(t: Long): EvenementSocle? {
        val p = perduDepuis ?: return null
        if (t - p < graceMs) return null
        debut = null; perduDepuis = null
        return EvenementSocle.Termine(p)
    }

    /** Le bouton « Terminer ». */
    fun termine(t: Long): EvenementSocle? {
        if (debut == null) return null
        val fin = perduDepuis ?: t
        debut = null; perduDepuis = null; attendDepart = true
        return EvenementSocle.Termine(fin)
    }

    companion object { const val GRACE_MS = 3 * 60_000L }
}

/** Une position du trajet : instant (ms), degrés, vitesse (m/s), précision (m). */
data class PointTrajet(val t: Long, val lat: Double, val lon: Double, val vitesse: Double?, val precision: Double?) {
    val point get() = PointGeo(lat, lon)
}

/** Un point par seconde au plus, à 5 m au moins du précédent gardé ; une position trop imprécise (> 50 m) est laissée. */
class Enregistreur(val debut: Long, deja: List<PointTrajet> = emptyList()) {
    private val _points = ArrayList(deja)
    val points: List<PointTrajet> get() = _points
    var distanceM: Double = deja.zipWithNext { a, b -> Sentiers.distanceM(a.point, b.point) }.sum(); private set

    fun ajoute(p: PointTrajet): Boolean {
        if (!p.lat.isFinite() || !p.lon.isFinite() || p.lat !in -90.0..90.0 || p.lon !in -180.0..180.0) return false
        if ((p.precision ?: 0.0) > PRECISION_MAX_M) return false
        val avant = _points.lastOrNull()
        if (avant != null) {
            if (p.t - avant.t < PAS_MS) return false
            val d = Sentiers.distanceM(avant.point, p.point)
            if (d < ECART_M) return false
            distanceM += d
        }
        _points += p
        return true
    }

    companion object {
        const val PAS_MS = 1_000L
        const val ECART_M = 5.0
        const val PRECISION_MAX_M = 50.0
    }
}

/** La simplification à la fermeture (Douglas-Peucker) : un écart de moins de [toleranceM] au tracé ne se voit pas. */
object Simplification {
    fun simplifie(points: List<PointTrajet>, toleranceM: Double = 4.0): List<PointTrajet> {
        if (points.size < 3) return points
        val garde = BooleanArray(points.size)
        garde[0] = true; garde[points.lastIndex] = true
        val pile = ArrayDeque<Pair<Int, Int>>()
        pile.addLast(0 to points.lastIndex)
        while (pile.isNotEmpty()) {
            val (a, b) = pile.removeLast()
            var loin = -1; var dMax = toleranceM
            for (i in a + 1 until b) {
                val d = Sentiers.distanceAuSegment(points[i].point, points[a].point, points[b].point)
                if (d > dMax) { dMax = d; loin = i }
            }
            if (loin >= 0) { garde[loin] = true; pile.addLast(a to loin); pile.addLast(loin to b) }
        }
        return points.filterIndexed { i, _ -> garde[i] }
    }
}

/** Un trajet fermé, prêt pour POST trips (geo/igor_geo/areas/trips.py : id, started_at, ended_at, points [t, lat, lon, vitesse?]). */
data class TrajetFerme(val id: String, val debut: Long, val fin: Long, val points: List<PointTrajet>) {
    val distanceM: Double get() = points.zipWithNext { a, b -> Sentiers.distanceM(a.point, b.point) }.sum()

    fun corps(): JsonObject = buildJsonObject {
        put("id", id); put("started_at", debut); put("ended_at", fin)
        put("points", buildJsonArray {
            for (p in points) add(buildJsonArray {
                add(JsonPrimitive(p.t)); add(JsonPrimitive(Math.round(p.lat * 1e6) / 1e6)); add(JsonPrimitive(Math.round(p.lon * 1e6) / 1e6))
                p.vitesse?.takeIf { it.isFinite() && it in 0.0..200.0 }?.let { add(JsonPrimitive(Math.round(it * 10) / 10.0)) }
            })
        })
    }

    companion object {
        val ID = Regex("^[A-Za-z0-9_-]{1,64}$")
        const val POINTS_MAX = 30_000
        const val DUREE_MAX_MS = 24 * 3_600_000L
        private val hasard = SecureRandom()

        fun nouvelId(t: Long): String = "t$t-" + (1..6).map { "abcdefghijkmnpqrstuvwxyz23456789"[hasard.nextInt(32)] }.joinToString("")

        /** Simplifié, borné (24 h, 30 000 points) ; null s'il n'y a pas de quoi faire un trajet (moins de deux points). */
        fun de(id: String, debut: Long, fin: Long, points: List<PointTrajet>): TrajetFerme? {
            if (!ID.matches(id)) return null
            val dans = points.filter { it.t >= debut && it.t - debut <= DUREE_MAX_MS }
            if (dans.size < 2) return null
            var s = Simplification.simplifie(dans)
            if (s.size > POINTS_MAX) { val pas = s.size / POINTS_MAX + 1; s = s.filterIndexed { i, _ -> i % pas == 0 || i == s.lastIndex } }
            val f = maxOf(fin, s.last().t).coerceAtMost(debut + DUREE_MAX_MS).let { if (it <= debut) debut + 1 else it }
            return TrajetFerme(id, debut, f, s)
        }

        fun lis(e: JsonElement): TrajetFerme? {
            val o = e as? JsonObject ?: return null
            val id = (o["id"] as? JsonPrimitive)?.content ?: return null
            val pts = (o["points"] as? JsonArray).orEmpty().mapNotNull { p ->
                val a = p as? JsonArray ?: return@mapNotNull null
                val t = (a.getOrNull(0) as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
                val la = (a.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                val lo = (a.getOrNull(2) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                PointTrajet(t, la, lo, (a.getOrNull(3) as? JsonPrimitive)?.doubleOrNull, null)
            }
            val s = (o["started_at"] as? JsonPrimitive)?.longOrNull ?: return null
            val f = (o["ended_at"] as? JsonPrimitive)?.longOrNull ?: return null
            return if (ID.matches(id) && pts.size >= 2) TrajetFerme(id, s, f, pts) else null
        }
    }
}

/** Un trajet de la file, résumé pour « Mes trajets » (« en attente »). */
data class TrajetLocal(val id: String, val debut: Long, val fin: Long, val distanceM: Double, val trace: List<PointGeo>)

data class BilanEnvoi(val envoyes: Int, val restants: Int, val horsLigne: Boolean)

/**
 * La file des trajets, dans un dossier du téléphone :
 * - `en-cours.txt` : le trajet qui s'enregistre, ligne à ligne (rien n'est perdu si Android arrête l'application) ;
 * - `attente-<id>.json` : fermé, simplifié, à envoyer ;
 * - `envoye-<instant>-<id>.json` : reçu par Igor (gardé 30 jours) ; `refuse-<instant>-<id>.json` : refusé pour de bon.
 */
class FileTrajets(private val dossier: File, private val horloge: () -> Long = System::currentTimeMillis) {
    private val enCoursF get() = File(dossier, "en-cours.txt")
    private val json = Json { ignoreUnknownKeys = true }

    init { dossier.mkdirs() }

    @Synchronized fun ouvre(id: String, debut: Long) {
        require(TrajetFerme.ID.matches(id))
        enCoursF.writeText("$id $debut\n")
    }

    @Synchronized fun ajoute(p: PointTrajet) {
        if (!enCoursF.exists()) return
        enCoursF.appendText("${p.t} ${p.lat} ${p.lon} ${p.vitesse ?: "-"} ${p.precision ?: "-"}\n")
    }

    data class EnCours(val id: String, val debut: Long, val points: List<PointTrajet>)

    @Synchronized fun enCours(): EnCours? {
        val l = runCatching { enCoursF.takeIf { it.exists() }?.readLines() }.getOrNull() ?: return null
        val tete = l.firstOrNull()?.split(' ') ?: return null
        val id = tete.getOrNull(0)?.takeIf { TrajetFerme.ID.matches(it) } ?: return null
        val debut = tete.getOrNull(1)?.toLongOrNull() ?: return null
        val pts = l.drop(1).mapNotNull { s ->
            val x = s.split(' ')
            if (x.size < 3) return@mapNotNull null
            PointTrajet(x[0].toLongOrNull() ?: return@mapNotNull null, x[1].toDoubleOrNull() ?: return@mapNotNull null,
                x[2].toDoubleOrNull() ?: return@mapNotNull null, x.getOrNull(3)?.toDoubleOrNull(), x.getOrNull(4)?.toDoubleOrNull())
        }
        return EnCours(id, debut, pts)
    }

    /** Ferme le trajet en cours : simplifié et mis dans la file ; null s'il était trop court (alors oublié). */
    @Synchronized fun ferme(fin: Long): TrajetFerme? {
        val e = enCours()
        enCoursF.delete()
        e ?: return null
        val t = TrajetFerme.de(e.id, e.debut, fin, e.points) ?: return null
        File(dossier, "attente-${t.id}.json").writeText(t.corps().toString())
        return t
    }

    @Synchronized fun abandonne() { enCoursF.delete() }

    private fun fichiers(prefixe: String) = (dossier.listFiles() ?: emptyArray()).filter { it.name.startsWith(prefixe) && it.name.endsWith(".json") }.sortedBy { it.name }

    private fun lis(f: File): TrajetFerme? = runCatching { TrajetFerme.lis(json.parseToJsonElement(f.readText())) }.getOrNull()

    /** Les trajets pas encore reçus par Igor, du plus ancien au plus récent ; un fichier illisible est mis de côté. */
    @Synchronized fun enAttente(): List<TrajetLocal> = fichiers("attente-").mapNotNull { f ->
        val t = lis(f) ?: run { f.renameTo(File(dossier, "refuse-${horloge()}-${f.name.removePrefix("attente-")}")); return@mapNotNull null }
        TrajetLocal(t.id, t.debut, t.fin, t.distanceM, t.points.map { it.point })
    }.sortedBy { it.debut }

    @Synchronized fun envoyes(): List<String> = fichiers("envoye-").map { it.name }

    /** Envoie la file dans l'ordre ; s'arrête au premier refus passager (réseau, 429, site en panne). */
    suspend fun envoie(post: suspend (JsonObject) -> JsonElement): BilanEnvoi {
        val file = enAttente()
        var n = 0
        for (r in file) {
            val f = File(dossier, "attente-${r.id}.json")
            val t = synchronized(this) { lis(f) } ?: continue
            val reponse = try {
                post(t.corps())
            } catch (e: GeoException) {
                if (e.status == 400) { marque(f, "refuse"); continue }
                return BilanEnvoi(n, file.size - n, e.status <= 0 || e.status >= 500)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                return BilanEnvoi(n, file.size - n, true)
            }
            if (((reponse as? JsonObject)?.get("ok") as? JsonPrimitive)?.booleanOrNull == true) { marque(f, "envoye"); n++ }
            else return BilanEnvoi(n, file.size - n, false)
        }
        return BilanEnvoi(n, enAttente().size, false)
    }

    @Synchronized private fun marque(f: File, etat: String) {
        f.renameTo(File(dossier, "$etat-${horloge()}-${f.name.removePrefix("attente-")}"))
    }

    /** Oublie les trajets reçus (ou refusés) depuis plus de 30 jours. */
    @Synchronized fun purge() {
        val limite = horloge() - GARDE_MS
        (fichiers("envoye-") + fichiers("refuse-")).forEach { f ->
            val quand = f.name.split('-').getOrNull(1)?.toLongOrNull() ?: 0
            if (quand < limite) f.delete()
        }
    }

    companion object { const val GARDE_MS = 30L * 86_400_000 }
}

/** Ce que le socle montre d'un trajet qui s'enregistre (Explorer en mode trajet, la notification). */
data class TrajetEnCoursInfo(val debut: Long, val distanceM: Double, val trace: List<PointGeo>, val horsLigne: Boolean)

/**
 * Le pont entre l'enregistreur du téléphone (module telephone) et Explorer (explorer-ecrans), dans la même application :
 * le trajet en cours, le bouton « Terminer », la file « en attente ».
 */
object SocleTrajets {
    val enCours = MutableStateFlow<TrajetEnCoursInfo?>(null)
    @Volatile var termine: (() -> Unit)? = null
    @Volatile var enAttente: () -> List<TrajetLocal> = { emptyList() }
}

/**
 * Le socle (croquis 153) : le téléphone posé sur le chargeur sans fil pendant qu'il est connecté au Bluetooth de la voiture.
 * Un câble ne compte pas : brancher le téléphone n'ouvre pas la carte. Il ne fait
 * que basculer l'écran vers la carte (Explorer en mode trajet), une fois par pose ; il ne calcule rien et n'allume pas
 * le GPS (c'est le Bluetooth qui le fait).
 */
class PoseSocle {
    private var pose = false

    /** Vrai seulement au moment où le téléphone est posé (le chargeur sans fil et le Bluetooth réunis, et ils ne l'étaient pas). */
    fun etat(surSocle: Boolean, voiture: Boolean): Boolean {
        val avant = pose
        pose = surSocle && voiture
        return pose && !avant
    }
}

object Socle {
    /** Dans la voiture, le téléphone pas sur le socle : la carte ne s'ouvre pas d'elle-même, elle est proposée. */
    const val CARTE_TITRE = "Afficher le GPS"
    const val CARTE_TEXTE = "Touchez cette notification, ou posez le téléphone sur le socle."

    fun notification(distanceM: Double, dureeMs: Long): String = "Trajet en cours · ${Formats.distance(distanceM)} · ${Formats.duree(dureeMs / 1000.0)}"

    /**
     * Le téléphone est « dans la voiture » : connecté au Bluetooth de la voiture (l'appareil choisi), seulement. Posé sur un
     * chargeur sans fil pendant que la voiture tourne ou que l'autoradio est en ligne, il ne fait que demander cette
     * connexion ([MonteeVoiture]) ; il ne suffit plus à lui seul.
     */
    fun dansLaVoiture(bluetooth: Boolean): Boolean = bluetooth

    /**
     * Le guidage se croit « dans la voiture » (il publie pour l'autoradio et accepte ses gestes) : le Bluetooth de la
     * voiture, seulement. Croquis 153 : le socle ne fait que montrer la carte ; il ne fait plus guider.
     */
    fun guidageEnVoiture(bluetooth: Boolean): Boolean = bluetooth

    /** L'appareil Bluetooth choisi, pour le vérifier : son nom et son adresse (en majuscules) ; l'adresse seule sans nom. */
    fun appareil(nom: String?, adresse: String?): String? {
        val a = adresse?.uppercase() ?: return null
        return nom?.takeIf { it.isNotBlank() }?.let { "« $it » ($a)" } ?: a
    }
}
