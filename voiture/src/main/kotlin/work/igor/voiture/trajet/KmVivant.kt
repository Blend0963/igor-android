package work.igor.voiture.trajet

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.voiture.Memoire
import work.igor.voiture.Trajet

/** Ce qu'est devenu un recalage mis dans la file : il attend, il est fait (ou sorti de la file), ou le site l'a refusé. */
enum class SortRecalage { EnAttente, Fait, MisDeCote }

/**
 * Le kilométrage vivant, pour les écrans. [km] : celui de la voiture maintenant (null tant qu'aucun carnet ne l'a
 * donné). [depuisLecture] : de combien il a bougé depuis le carnet montré (à retirer des « reste N km » de ses
 * échéances, que la maison a calculés avec son kilométrage d'alors). [recalageEnAttente] : la valeur saisie sur
 * l'autoradio, tant que la maison ne l'a pas.
 */
data class KmVu(val km: Double?, val depuisLecture: Double, val recalageEnAttente: Int?, /** Lu ou rattrapé sur la voiture. */ val voiture: Boolean = false)

/**
 * Le compteur de l'autoradio, recalé par le carnet d'Igor (fonctions pures autour d'une [Memoire], essayées par
 * KmVivantTest). L'autoradio compte lui-même la distance roulée ([suit] : celle que [SuiviTrajet] intègre de la
 * vitesse), et garde une référence : un kilométrage et la distance comptée à cet instant. Le kilométrage vivant est
 * `référence + distance roulée depuis`.
 *
 * La règle, simple et sûre : Home Assistant n'ajoute à son kilométrage que des trajets de cet autoradio, en retard
 * parfois, jamais en trop. Le kilométrage d'un nouveau carnet est donc toujours au plus le vrai. On ne le reprend
 * comme référence que s'il dit autre chose qu'un retard :
 *  - au premier carnet ;
 *  - s'il dépasse le kilométrage vivant de plus de [TOLERANCE_KM] (recalé à la hausse chez la maison, ou des trajets
 *    que l'autoradio n'a pas comptés) ;
 *  - s'il a baissé depuis le carnet précédent de plus de [TOLERANCE_KM] (recalé à la baisse chez la maison).
 * Sinon (la maison a enregistré un trajet, ou pas encore) la référence reste : un trajet n'est jamais compté deux
 * fois, puisque ce que la maison ajoute n'est pas ajouté ici.
 *
 * Le recalage saisi sur l'autoradio ([recale]) devient la référence tout de suite ; tant qu'il attend dans la file,
 * les carnets ne la changent pas. Fait, la lecture suivante est encore laissée (elle a pu partir avant le réglage) ;
 * refusé par le site, le carnet suivant redevient la référence.
 *
 * Pas fait pour plusieurs fils sans verrou : chaque méthode est `@Synchronized`.
 */
class KmVivant(private val memoire: Memoire, private val sort: (String) -> SortRecalage) {
    private var d = 0.0
    private var kRef: Double? = null
    private var dRef = 0.0
    private var kLu: Double? = null
    private var dLu = 0.0
    private var aLu = 0L
    private var kPrec: Double? = null
    private var enAttente: Pair<String, Int>? = null
    private var laisserUne = false
    private var forcer = false
    private var premier = true
    private var voiture = false
    /** Les derniers trajets vus et leur plus grande distance comptée. */
    private val vus = LinkedHashMap<Long, Double>()
    private var dEcrit = 0.0

    init { lit() }

    /** Les trajets du suivi (en cours et dernier fini), à chaque mesure : la distance nouvelle s'ajoute au compteur. */
    @Synchronized fun suit(trajets: List<Trajet>) {
        var change = false
        for (t in trajets.distinctBy { it.id }) {
            val dist = t.distanceKm.takeIf { it.isFinite() && it >= 0 } ?: continue
            val vu = vus[t.id]
            when {
                // Un trajet jamais vu : compté en entier s'il roule (il vient de partir), laissé s'il est déjà fini
                // (un ancien, retrouvé au premier suivi) ; au tout premier suivi, rien n'est compté.
                vu == null -> { if (!premier && t.active) d += dist; vus[t.id] = dist; change = true }
                dist > vu -> { d += dist - vu; vus[t.id] = dist }
            }
        }
        while (vus.size > VUS_MAX) vus.remove(vus.keys.first())
        val etaitPremier = premier
        premier = false
        if (change || etaitPremier || d - dEcrit >= ECRIT_KM) ecrit()
    }

    /** Un carnet reçu du site ([a] : l'heure du site quand il l'a lu ; une copie déjà vue ne change rien). */
    @Synchronized fun carnet(km: Double?, a: Long) {
        resout()
        if (a <= aLu) return
        aLu = a; dLu = d; kLu = km
        if (km != null && km.isFinite()) {
            when {
                enAttente != null -> Unit
                laisserUne -> laisserUne = false
                else -> {
                    val vivant = vivant()
                    val baisse = kPrec?.let { km < it - TOLERANCE_KM } == true
                    if (forcer || vivant == null || baisse || km > vivant + TOLERANCE_KM) { kRef = km; dRef = d; forcer = false }
                    kPrec = km
                }
            }
        }
        ecrit()
    }

    /** Le kilométrage saisi sur l'autoradio ([id] : celui de l'élément de la file qui le porte à la maison). */
    @Synchronized fun recale(km: Int, id: String) {
        kRef = km.toDouble(); dRef = d
        enAttente = id to km
        laisserUne = false; forcer = false
        ecrit()
    }

    /** Les kilomètres comptés par l'autoradio, en tout : le repère de [work.igor.voiture.can.RattrapageKm]. */
    @get:Synchronized val compte: Double get() = d

    /** Des kilomètres que la voiture a faits sans Igor. Faux : aucun kilométrage de départ, ou un recalage est en route. */
    @Synchronized fun rattrape(km: Double): Boolean {
        resout()
        val k = kRef ?: return false
        if (enAttente != null || !km.isFinite() || km <= 0) return false
        kRef = k + km; voiture = true
        ecrit()
        return true
    }

    /** Le compteur lu sur la voiture : il fait foi, sauf s'il est absurde ou si un recalage est en route. */
    @Synchronized fun lu(km: Double): Boolean {
        resout()
        val v = vivant()
        if (enAttente != null || !km.isFinite() || km !in 1.0..2_000_000.0 || v != null && kotlin.math.abs(km - v) > LU_ECART_KM) return false
        if (voiture && v != null && kotlin.math.abs(km - v) < TOLERANCE_KM) return true
        kRef = km; dRef = d; voiture = true
        ecrit()
        return true
    }

    @Synchronized fun vu(): KmVu {
        resout()
        val vivant = vivant()
        val depuis = if (vivant != null && kLu != null) vivant - kLu!! else d - dLu
        return KmVu(vivant, depuis, enAttente?.second, voiture)
    }

    /** « Oublier cet appareil » : le kilométrage venait du carnet de la maison. */
    @Synchronized fun oublie() {
        d = 0.0; kRef = null; dRef = 0.0; kLu = null; dLu = 0.0; aLu = 0; kPrec = null
        enAttente = null; laisserUne = false; forcer = false; premier = true; voiture = false; vus.clear(); dEcrit = 0.0
        memoire.ecrit(CLE, null)
    }

    private fun vivant(): Double? = kRef?.let { it + (d - dRef) }

    private fun resout() {
        val (id, km) = enAttente ?: return
        when (sort(id)) {
            SortRecalage.EnAttente -> return
            SortRecalage.Fait -> { kPrec = km.toDouble(); laisserUne = true }
            SortRecalage.MisDeCote -> forcer = true
        }
        enAttente = null
        ecrit()
    }

    private fun ecrit() {
        dEcrit = d
        memoire.ecrit(CLE, buildJsonObject {
            put("v", JsonPrimitive(1)); put("d", JsonPrimitive(d))
            put("kRef", kRef?.let(::JsonPrimitive) ?: JsonNull); put("dRef", JsonPrimitive(dRef))
            put("kLu", kLu?.let(::JsonPrimitive) ?: JsonNull); put("dLu", JsonPrimitive(dLu)); put("aLu", JsonPrimitive(aLu))
            put("kPrec", kPrec?.let(::JsonPrimitive) ?: JsonNull)
            put("attente", enAttente?.let { (id, km) -> buildJsonObject { put("id", JsonPrimitive(id)); put("km", JsonPrimitive(km)) } } ?: JsonNull)
            put("laisser", JsonPrimitive(laisserUne)); put("forcer", JsonPrimitive(forcer)); put("premier", JsonPrimitive(premier)); put("voiture", JsonPrimitive(voiture))
            put("vus", buildJsonArray { vus.forEach { (id, km) -> add(buildJsonArray { add(JsonPrimitive(id)); add(JsonPrimitive(km)) }) } })
        }.toString())
    }

    private fun lit() {
        val o = try { memoire.lit(CLE)?.let { Json.parseToJsonElement(it) as? JsonObject } } catch (_: Exception) { null } ?: return
        fun n(c: String) = (o[c] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
        fun b(c: String) = (o[c] as? JsonPrimitive)?.booleanOrNull == true
        d = n("d") ?: return
        kRef = n("kRef"); dRef = n("dRef") ?: d; kLu = n("kLu"); dLu = n("dLu") ?: d
        aLu = (o["aLu"] as? JsonPrimitive)?.longOrNull ?: 0L; kPrec = n("kPrec")
        enAttente = (o["attente"] as? JsonObject)?.let { a ->
            val id = (a["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val km = (a["km"] as? JsonPrimitive)?.intOrNull
            if (id != null && km != null) id to km else null
        }
        laisserUne = b("laisser"); forcer = b("forcer"); premier = b("premier"); voiture = b("voiture")
        (o["vus"] as? JsonArray)?.forEach { e ->
            val p = e as? JsonArray ?: return@forEach
            val id = (p.getOrNull(0) as? JsonPrimitive)?.longOrNull
            val km = (p.getOrNull(1) as? JsonPrimitive)?.doubleOrNull
            if (id != null && km != null && km.isFinite()) vus[id] = km
        }
        dEcrit = d
    }

    companion object {
        /** Les arrondis de la maison (capteur au km près, trajets au dixième) : en deçà, rien n'est repris. */
        const val TOLERANCE_KM = 1.0
        /** Le compteur est écrit tous les 100 m au plus (et à chaque changement de trajet, carnet, recalage). */
        const val ECRIT_KM = 0.1
        /** Plus loin, ce n'est pas le compteur de cette voiture. */
        const val LU_ECART_KM = 20_000.0
        private const val VUS_MAX = 8
        private const val CLE = "km.vivant"
    }
}
