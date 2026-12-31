package work.igor.commun.voiture

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie

/*
 * Le plein proposé après un arrêt dans une station (croquis 242) : ce que le téléphone et l'autoradio partagent.
 * Rien n'est jamais noté seul : un montant lu remplit la proposition, la personne la valide. Pur, sauf [ClientPompe].
 */

/** La station où la voiture est arrêtée ; [prix] : le litre du carburant choisi, null s'il n'est pas connu. */
data class StationPlein(val nom: String, val prix: Double?)

object PleinPropose {
    /** Au-delà, la station n'est pas celle où l'on est. */
    const val STATION_M = 50.0
    const val MONTANT_MIN = 3.0
    const val MONTANT_MAX = 300.0
    /** Moins que cela brûlé depuis le dernier plein : l'arrêt était pour autre chose. */
    const val LITRES_MIN = 5.0
    /** La proposition du téléphone s'efface seule. */
    const val ATTENTE_MS = 4 * 3_600_000L

    /** « Plein à… » : la marque, ou « la station » quand elle n'est pas connue. */
    fun lieu(nom: String): String = nom.trim().takeIf { it.isNotEmpty() && !it.startsWith("station", ignoreCase = true) } ?: nom.trim().replaceFirst(Regex("(?i)^station(-service)?"), "la station").ifEmpty { "la station" }

    fun montantValable(eur: Double?): Double? = eur?.takeIf { it.isFinite() && it in MONTANT_MIN..MONTANT_MAX }

    /** Les litres payés, au centième ; null sans prix, ou hors des bornes du carnet. */
    fun litres(eur: Double?, prix: Double?): Double? {
        if (montantValable(eur) == null || prix == null || !prix.isFinite() || prix !in 0.3..4.0) return null
        return ((eur!! / prix) * 100).roundToLong().div(100.0).takeIf { it in 0.1..100.0 }
    }

    /** Un nombre tapé (« 77,70 », « 77.7 € ») ; null : illisible ou hors bornes. */
    fun tape(s: String): Double? = montantValable(s.replace("€", "").replace(Regex("[\\s\u00a0\u202f]"), "").replace(',', '.').takeIf { Regex("\\d{1,3}(\\.\\d{1,2})?").matches(it) }?.toDoubleOrNull())

    fun eur(v: Double): String = "%.2f €".format(Locale.FRENCH, v)
    fun nombre(v: Double, d: Int): String = "%.${d}f".format(Locale.FRENCH, v)

    /** La station la plus proche, à [STATION_M] au plus. */
    fun <T> laPlusProche(l: List<T>, ou: PointGeo, position: (T) -> PointGeo): T? =
        l.map { it to Geodesie.distance(position(it), ou) }.filter { it.second <= STATION_M }.minByOrNull { it.second }?.first
}

/**
 * Le montant d'un paiement, lu dans une notification ; appelé seulement quand un plein est attendu. Au moindre doute, null :
 * plusieurs sommes, un message, un virement reçu, ou la somme que bloque un automate avant de servir.
 */
object MontantPaye {
    /** Les portefeuilles sans contact : leur notification n'est qu'un paiement (le commerçant, la somme, la carte). */
    val PORTEFEUILLES = setOf("com.google.android.apps.walletnfcrel", "com.google.android.gms", "com.samsung.android.spay")
    private val SOMME = Regex("(?:(?:EUR|€)\\s?(\\d{1,3}(?:[.,]\\d{2})?)(?![\\d.,]*\\d))|(?:(?<![\\d.,\\s])|(?<=^)|(?<=\\D\\s))(\\d{1,3}(?:[.,]\\d{2})?)\\s?(?:€|EUR|euros?)", RegexOption.IGNORE_CASE)
    private val PAIEMENT = Regex("pay[ée]|paiement|achat|d[ée]bit|carte|transaction|purchase|paid|spent", RegexOption.IGNORE_CASE)
    private val AUTRE = Regex("rembours|re[çc]u de|virement|vous a envoy|refus|solde|autorisation|pr[ée]autorisation|r[ée]serv|bloqu|promo|cr[ée]dit[ée]|offre|[ée]chou|[ée]chec|annul|[àa] confirmer|confirmez|[àa] valider|validez|pas abouti|non abouti", RegexOption.IGNORE_CASE)
    /** Un paiement plus tardif que cela n'est plus celui de la pompe. */
    const val APRES_MS = 45 * 60_000L
    /** L'arrêt est parfois reconnu quelques minutes après le paiement. */
    const val AVANT_MS = 10 * 60_000L
    private const val ECART_L = 10.0
    private val MESSAGES = setOf("msg", "email", "social", "call", "promo")

    fun lit(paquet: String, categorie: String?, titre: String, texte: String, prix: Double?, litresEstimes: Double?): Double? {
        if (categorie in MESSAGES) return null
        val tout = "$titre\n|\n$texte".take(600).replace(Regex("[\u00a0\u202f]"), " ")
        if (AUTRE.containsMatchIn(tout)) return null
        if (paquet !in PORTEFEUILLES && !PAIEMENT.containsMatchIn(tout)) return null
        val sommes = SOMME.findAll(tout).mapNotNull { m -> m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.replace(',', '.')?.toDoubleOrNull() }.toSet()
        val eur = PleinPropose.montantValable(sommes.singleOrNull()) ?: return null
        val l = PleinPropose.litres(eur, prix)
        if (prix != null && (l ?: 0.0) < PleinPropose.LITRES_MIN) return null
        // Bien plus que ce qui a été brûlé : c'est un autre achat.
        if (l != null && litresEstimes != null && l > litresEstimes + ECART_L) return null
        return eur.takeIf { vraisemblable(it, prix, litresEstimes) }
    }

    /**
     * Un automate ouvert jour et nuit bloque une somme ronde (souvent 90 à 200 €) avant de servir : elle n'est crue que si elle
     * tombe sur les litres attendus. Et jamais plus que ce qu'un réservoir contient.
     */
    fun vraisemblable(eur: Double, prix: Double?, litresEstimes: Double?): Boolean {
        val l = if (prix == null) null else PleinPropose.litres(eur, prix) ?: return false
        val ronde = eur >= 80 && abs(eur - eur.roundToInt()) < 0.005 && eur.roundToInt() % 5 == 0
        return !ronde || (l != null && litresEstimes != null && abs(l - litresEstimes) <= 3)
    }
}

/** Ce qu'un ticket de station dit ; chaque valeur null : pas lue. */
data class TicketPlein(val montant: Double?, val litres: Double?, val prix: Double?)

/** Le ticket, à partir du texte reconnu sur la photo : trois nombres qui se tiennent (litres × prix = montant) valent mieux que les mots. */
object LectureTicket {
    private val NOMBRE = Regex("(?<![\\d.,])(\\d{1,3})\\s?[.,]\\s?(\\d{2,3})(?!\\d|[.,/]\\d)")
    private val TOTAL = Regex("total|montant|payer|pay[ée]|net|ttc|\\bcb\\b|carte", RegexOption.IGNORE_CASE)

    fun lit(texte: String): TicketPlein? {
        val lignes = texte.take(4_000).lines()
        val nombres = lignes.flatMap { l -> NOMBRE.findAll(l).map { m -> "${m.groupValues[1]}.${m.groupValues[2]}".toDouble() to m.groupValues[2].length }.toList() }.distinct().take(40)
        val prix = nombres.filter { (v, _) -> v in 0.6..3.5 }.map { it.first }
        val montants = nombres.filter { (v, d) -> d == 2 && v in PleinPropose.MONTANT_MIN..PleinPropose.MONTANT_MAX }.map { it.first }
        val litres = nombres.filter { (v, _) -> v in 1.0..100.0 }.map { it.first }
        // Le plus gros montant d'abord : la TVA et le hors taxe se tiennent parfois aussi avec un autre nombre.
        for (m in montants.sortedDescending()) for (p in prix) for (l in litres)
            if (l != p && l != m && abs(l * p - m) <= 0.011 + 0.0006 * l) return TicketPlein(m, l, p)
        val dits = lignes.filter(TOTAL::containsMatchIn).flatMap { l -> NOMBRE.findAll(l).filter { it.groupValues[2].length == 2 }.map { "${it.groupValues[1]}.${it.groupValues[2]}".toDouble() }.toList() }
        return dits.filter { it in montants }.maxOrNull()?.let { TicketPlein(it, null, null) }
    }
}

/** Le plein que le téléphone propose de noter, gardé jusqu'à la validation (4 h au plus). [id] : le même à chaque envoi. */
data class PleinAttendu(
    val id: String, val a: Long, val station: StationPlein, val km: Int? = null, val litresEstimes: Double? = null, val montant: Double? = null,
) {
    val litres: Double? get() = PleinPropose.litres(montant, station.prix)
    fun vivant(maintenant: Long) = maintenant - a in 0 until PleinPropose.ATTENTE_MS
    /** Prêt à noter ; null : il manque le montant, le prix ou le compteur. */
    fun plein(): PleinTelephone? { val l = litres; return if (l == null || km == null) null else PleinTelephone(id, l, station.prix, km).takeIf { it.json() != null } }

    fun ecrit(): String = buildJsonObject {
        put("id", id); put("a", a); put("nom", station.nom); station.prix?.let { put("prix", it) }
        km?.let { put("km", it) }; litresEstimes?.let { put("litres", it) }; montant?.let { put("montant", it) }
    }.toString()

    companion object {
        fun lit(s: String?): PleinAttendu? = runCatching {
            val o = Json.parseToJsonElement(s ?: return null) as JsonObject
            fun n(k: String) = (o[k] as? JsonPrimitive)?.doubleOrNull
            PleinAttendu((o["id"] as JsonPrimitive).content, n("a")!!.toLong(), StationPlein((o["nom"] as JsonPrimitive).content, n("prix")), n("km")?.toInt(), n("litres"), n("montant"))
        }.getOrNull()
    }
}

/** Le dernier plein noté, vu du site : [a] est l'heure du site. */
data class PleinNote(val litres: Double, val eur: Double?, val a: Long)

/** `GET /voiture/pompe` : de quoi remplir la proposition. [at] : l'heure du site. */
data class Pompe(val at: Long, val plein: Boolean, val km: Int?, val litres: Double?, val montant: Double?, val note: PleinNote?) {
    /** Un plein noté depuis moins de [ms] (aux heures du site : celle de l'appareil n'entre pas en compte). */
    fun noteDepuis(ms: Long) = note != null && at - note.a in 0..ms

    companion object {
        fun lit(corps: String): Pompe? = runCatching {
            val o = Json.parseToJsonElement(corps.takeIf { it.length < 4_096 } ?: return null) as JsonObject
            fun JsonObject.n(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
            val m = o["montant"] as? JsonObject; val p = o["note"] as? JsonObject
            Pompe(
                o.n("at")?.toLong() ?: return null, (o["plein"] as? JsonPrimitive)?.booleanOrNull == true,
                o.n("km")?.takeIf { it in 0.0..999_999.0 }?.toInt(), o.n("litres")?.takeIf { it in 0.0..100.0 }, PleinPropose.montantValable(m?.n("eur")),
                p?.let { x -> x.n("litres")?.let { l -> PleinNote(l, x.n("eur"), x.n("a")?.toLong() ?: return@let null) } },
            )
        }.getOrNull()
    }
}

/** La pompe, sur la porte signée du site ; un site plus ancien ne la connaît pas : tout reste sans estimation. */
class ClientPompe(private val porte: Porte) {
    suspend fun lit(): Pompe? = demande("GET", null)?.takeIf { it.status == 200 }?.let { Pompe.lit(it.body) }
    /** Le montant payé, pour que l'autoradio le propose (le téléphone seulement). */
    suspend fun montant(eur: Double): Boolean =
        PleinPropose.montantValable(eur) != null && demande("POST", "{\"v\":1,\"eur\":${"%.2f".format(Locale.ROOT, eur)}}")?.status == 200

    private suspend fun demande(methode: String, corps: String?): Answer? = try {
        porte.appel(methode, CHEMIN, corps?.toByteArray())
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }

    private companion object { const val CHEMIN = "/site/app/voiture/pompe" }
}

/**
 * L'autoradio : quand proposer. Le moteur s'arrête, l'écran s'éteint souvent avec lui ; la place de l'arrêt est donc gardée
 * au fur et à mesure, et la question se pose au redémarrage. [garde]/[lit] : la mémoire de l'appareil.
 */
class ArretStation(private val lit: () -> String?, private val garde: (String?) -> Unit) {
    data class Arret(val ou: PointGeo, val a: Long)

    /** L'arrêt d'avant, lu une fois ; tant que le moteur n'a pas redémarré, l'arrêt est celui-ci. */
    private var arret: Arret? = lis(lit())
    private var tournait = false
    private var arreteA: Long? = null
    private var ecritA = 0L
    /** La dernière fois que le moteur a été vu tournant. */
    private var vuA: Long? = null

    /** L'autoradio change de propriétaire. */
    fun oublie() { arret = null; arreteA = null; vuA = null; tournait = false; garde(null) }

    /**
     * À chaque relevé : [moteur] null quand rien n'est lu (adaptateur coupé). Rend l'arrêt à examiner, une seule fois, au
     * redémarrage du moteur : moins de 3 h, et plus de 90 s quand la durée est connue. Beaucoup d'autoradios s'endorment avec le
     * contact sans avoir lu un régime à zéro : un silence de 30 s vaut un moteur arrêté.
     */
    fun tic(moteur: Boolean?, vitesseKmh: Double?, ou: PointGeo?, t: Long): Arret? {
        val vu = vuA
        if (moteur != false && tournait && vu != null && t - vu > SILENCE_MS) { tournait = false; arreteA = vu }
        if (moteur == true) {
            vuA = t
            val redemarre = !tournait
            tournait = true
            val depuis = arreteA; arreteA = null
            if (redemarre) {
                val x = arret; arret = null; garde(null)
                if (x != null && t - x.a in 0..ARRET_MS && (depuis == null || t - depuis >= COURT_MS)) return x
            }
            // En marche : la place gardée suit la voiture, presque arrêtée seulement (la pompe, pas la route).
            if (ou != null && (vitesseKmh ?: 99.0) < 3.0) retient(ou, t)
            else if (arret != null && (vitesseKmh ?: 0.0) > 15.0) { arret = null; garde(null) }
        } else if (moteur == false) {
            if (tournait) { tournait = false; arreteA = t }
            if (arreteA != null && ou != null) retient(ou, t)
        }
        return null
    }

    private fun retient(ou: PointGeo, t: Long) {
        val neuf = arret == null
        arret = Arret(ou, t)
        if (neuf || t - ecritA !in 0..10_000) { ecritA = t; garde("%.6f;%.6f;%d".format(Locale.ROOT, ou.lat, ou.lon, t)) }
    }

    companion object {
        const val ARRET_MS = 3 * 3_600_000L
        const val COURT_MS = 90_000L
        const val SILENCE_MS = 30_000L
        internal fun lis(s: String?): Arret? = runCatching {
            val (a, b, t) = s!!.split(';')
            Arret(PointGeo(a.toDouble(), b.toDouble()), t.toLong()).takeIf { it.ou.lat in -90.0..90.0 && it.ou.lon in -180.0..180.0 }
        }.getOrNull()
    }
}
