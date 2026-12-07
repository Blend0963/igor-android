package work.igor.commun.montre

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import work.igor.commun.explorer.PointGeo
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.PointJour
import work.igor.connect.contrat.SPORTS
import work.igor.connect.contrat.Seance
import work.igor.connect.contrat.TypePhase
import work.igor.connect.contrat.Wire
import java.time.LocalDate

/*
 * Les lectures du site pour la montre, en un seul fichier : leur forme n'était pas figée quand ce code a été écrit
 * (le site, lot G, est fait en parallèle). Chaque lecteur est strict sur la forme générale (un objet JSON, sinon null)
 * et tolérant sur les champs : un champ absent ou faux devient null (ou une liste vide), un élément de liste illisible
 * est sauté, jamais une exception. Les champs inconnus sont ignorés.
 *
 * La forme supposée (un objet peut aussi porter "ok":true) :
 *
 * GET montre/resume?de=AAAA-MM-JJ&a=AAAA-MM-JJ
 *   { "jours": [ { "date":"2026-12-06", "repos":54, "pas":8412, "calories":2100, "bpmMin":49, "bpmMax":152,
 *                  "stress":23, "energie":62, "spo2":95, "spo2Min":91,
 *                  "points":[ {"t":<ms>,"bpm":68,"stress":20,"energie":60,"spo2":96,"respiration":14.5,"pas":1200} ] } ],
 *     "nuits": [ { "id":"n-…", "debut":<ms>, "fin":<ms>, "score":80, "phases":[{"debut":<ms>,"fin":<ms>,"type":"Profond"}] } ],
 *     "charge": { "j7":320, "j28":1100 },                     // minutes pondérées par zone
 *     "objectifs": { "pas":10000, "kmSemaine":30, "pasFaits":8412, "kmFaits":12.3 } }
 *
 * GET montre/seances?avant=<ms>&n=<≤50>
 *   { "seances": [ { "id", "sport", "debut", "dureeS", "distanceM", "dPlus", "poulsMoy",
 *                    "apercu": [[lat,lon], …] /* 200 points au plus, pour la miniature */ } ],
 *     "records": [ { "titre":"5 km", "valeur":"24:51" } ] }
 *
 * GET montre/seance/<id>
 *   { "seance": <une Seance du contrat, avec ou sans "v" et "type">,
 *     "meteo": { "temp":12.5, "condition":"nuageux", "vent":15, "pluie":0 },
 *     "portions": [ { "nom":"…", "dureeS":312, "meilleurS":298 } ],
 *     "phrase": "…" /* une phrase d'Igor, facultative */ }
 *
 * GET / POST montre/reglages
 *   { "zonesMax"?, "seuilHaut", "seuilBas", "minutes", "objectifPas"?, "objectifKmSemaine"? }  (à plat, ou dans "reglages")
 */

data class JourResume(
    val date: String,
    val repos: Int? = null, val pas: Int? = null, val calories: Int? = null,
    val bpmMin: Int? = null, val bpmMax: Int? = null,
    val stress: Int? = null, val energie: Int? = null, val spo2: Int? = null, val spo2Min: Int? = null,
    val points: List<PointJour> = emptyList(),
)

data class Charge(val j7: Int?, val j28: Int?)
data class Objectifs(val pas: Int?, val kmSemaine: Double?, val pasFaits: Int?, val kmFaits: Double?)
data class ResumeMontre(val jours: List<JourResume>, val nuits: List<Nuit>, val charge: Charge?, val objectifs: Objectifs?)

data class SeanceResume(
    val id: String, val sport: String, val debut: Long, val dureeS: Int,
    val distanceM: Double? = null, val dPlus: Double? = null, val poulsMoy: Int? = null,
    val apercu: List<PointGeo> = emptyList(),
)

data class Record(val titre: String, val valeur: String)
data class ListeSeances(val seances: List<SeanceResume>, val records: List<Record>)

data class Meteo(val temp: Double?, val condition: String?, val vent: Double?, val pluie: Double?)
data class Portion(val nom: String?, val dureeS: Int?, val meilleurS: Int?)
data class SeanceDetail(val seance: Seance, val meteo: Meteo? = null, val portions: List<Portion> = emptyList(), val phrase: String? = null)

/** Les réglages de la montre gardés sur le site : zones, seuils d'alerte, objectifs. */
data class ReglagesSite(
    val zonesMax: Int? = null,
    val seuilHaut: Int = 110,
    val seuilBas: Int = 40,
    val minutes: Int = 10,
    val objectifPas: Int? = null,
    val objectifKmSemaine: Double? = null,
) {
    fun seuils() = Seuils(seuilHaut, seuilBas, minutes)

    fun json(): String = buildJsonObject {
        zonesMax?.let { put("zonesMax", it) }
        put("seuilHaut", seuilHaut); put("seuilBas", seuilBas); put("minutes", minutes)
        objectifPas?.let { put("objectifPas", it) }
        objectifKmSemaine?.let { put("objectifKmSemaine", it) }
    }.toString()
}

object LecturesSite {
    /** Au-delà, une réponse n'est pas lue (une séance réduite fait moins de 1 Mo). */
    const val MAX_OCTETS = 8 * 1024 * 1024

    fun resume(s: String): ResumeMontre? {
        val o = objet(s) ?: return null
        return ResumeMontre(
            jours = liste(o["jours"]).mapNotNull { jour(it as? JsonObject) },
            nuits = liste(o["nuits"]).mapNotNull { nuit(it as? JsonObject) },
            charge = (o["charge"] as? JsonObject)?.let { Charge(it.entier("j7"), it.entier("j28")) },
            objectifs = (o["objectifs"] as? JsonObject)?.let { Objectifs(it.entier("pas"), it.reel("kmSemaine"), it.entier("pasFaits"), it.reel("kmFaits")) },
        )
    }

    fun seances(s: String): ListeSeances? {
        val o = objet(s) ?: return null
        return ListeSeances(
            seances = liste(o["seances"]).mapNotNull { resumeSeance(it as? JsonObject) },
            records = liste(o["records"]).mapNotNull { r ->
                val x = r as? JsonObject ?: return@mapNotNull null
                val t = x.texte("titre"); val v = x.texte("valeur")
                if (t == null || v == null) null else Record(t.take(60), v.take(60))
            },
        )
    }

    fun seance(s: String): SeanceDetail? {
        val o = objet(s) ?: return null
        val brute = o["seance"] as? JsonObject ?: return null
        val avecVersion = buildJsonObject {
            put("v", 1); put("type", "seance")
            brute.forEach { (k, v) -> if (k != "v" && k != "type") put(k, v) }
        }
        val seance = Wire.decodeSeance(avecVersion.toString()) ?: return null
        return SeanceDetail(
            seance = seance,
            meteo = (o["meteo"] as? JsonObject)?.let { Meteo(it.reel("temp"), it.texte("condition")?.take(60), it.reel("vent"), it.reel("pluie")) },
            portions = liste(o["portions"]).mapNotNull { p ->
                val x = p as? JsonObject ?: return@mapNotNull null
                Portion(x.texte("nom")?.take(80), x.entier("dureeS"), x.entier("meilleurS")).takeIf { it.dureeS != null || it.meilleurS != null }
            },
            phrase = o.texte("phrase")?.take(500),
        )
    }

    fun reglages(s: String): ReglagesSite? {
        val brut = objet(s) ?: return null
        val o = brut["reglages"] as? JsonObject ?: brut
        val d = ReglagesSite()
        return ReglagesSite(
            zonesMax = o.entier("zonesMax")?.takeIf { it in 100..240 },
            seuilHaut = o.entier("seuilHaut")?.takeIf { it in 60..220 } ?: d.seuilHaut,
            seuilBas = o.entier("seuilBas")?.takeIf { it in 20..80 } ?: d.seuilBas,
            minutes = o.entier("minutes")?.takeIf { it in 1..120 } ?: d.minutes,
            objectifPas = o.entier("objectifPas")?.takeIf { it in 1..200_000 },
            objectifKmSemaine = o.reel("objectifKmSemaine")?.takeIf { it > 0 && it <= 2_000 },
        )
    }

    // --- les morceaux ---

    private fun jour(o: JsonObject?): JourResume? {
        o ?: return null
        val date = o.texte("date")?.takeIf { DATE.matches(it) && runCatching { LocalDate.parse(it) }.isSuccess } ?: return null
        return JourResume(
            date = date, repos = o.entier("repos"), pas = o.entier("pas"), calories = o.entier("calories"),
            bpmMin = o.entier("bpmMin"), bpmMax = o.entier("bpmMax"), stress = o.entier("stress"), energie = o.entier("energie"),
            spo2 = o.entier("spo2"), spo2Min = o.entier("spo2Min"),
            points = liste(o["points"]).take(5_000).mapNotNull { p ->
                val x = p as? JsonObject ?: return@mapNotNull null
                val t = x.long("t") ?: return@mapNotNull null
                PointJour(t, x.entier("bpm"), x.entier("stress"), x.entier("energie"), x.entier("spo2"), x.reel("respiration"), x.entier("pas"))
            }.sortedBy { it.t },
        )
    }

    private fun nuit(o: JsonObject?): Nuit? {
        o ?: return null
        val id = o.texte("id") ?: return null
        val debut = o.long("debut") ?: return null
        val fin = o.long("fin")?.takeIf { it >= debut } ?: return null
        val phases = liste(o["phases"]).take(2_000).mapNotNull { p ->
            val x = p as? JsonObject ?: return@mapNotNull null
            val type = TypePhase.entries.firstOrNull { it.name == x.texte("type") } ?: return@mapNotNull null
            val d = x.long("debut") ?: return@mapNotNull null
            val f = x.long("fin")?.takeIf { it >= d } ?: return@mapNotNull null
            Phase(d, f, type)
        }.sortedBy { it.debut }
        return Nuit(id.take(100), debut, fin, phases, o.entier("score"))
    }

    private fun resumeSeance(o: JsonObject?): SeanceResume? {
        o ?: return null
        val id = o.texte("id")?.takeIf { ClientMontre.ID.matches(it) } ?: return null
        val debut = o.long("debut") ?: return null
        return SeanceResume(
            id = id, sport = o.texte("sport")?.takeIf { it in SPORTS } ?: "autre", debut = debut, dureeS = o.entier("dureeS") ?: 0,
            distanceM = o.reel("distanceM"), dPlus = o.reel("dPlus"), poulsMoy = o.entier("poulsMoy"),
            apercu = liste(o["apercu"]).take(200).mapNotNull { p ->
                val a = p as? JsonArray ?: return@mapNotNull null
                val la = (a.getOrNull(0) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
                val lo = (a.getOrNull(1) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
                if (la == null || lo == null || la !in -90.0..90.0 || lo !in -180.0..180.0) null else PointGeo(la, lo)
            },
        )
    }

    private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    private fun objet(s: String): JsonObject? =
        if (s.length > MAX_OCTETS) null else try { Json.parseToJsonElement(s) as? JsonObject } catch (_: Exception) { null }

    private fun liste(e: JsonElement?): List<JsonElement> = (e as? JsonArray) ?: emptyList()

    private fun JsonObject.nombre(k: String): JsonPrimitive? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }
    private fun JsonObject.long(k: String): Long? = nombre(k)?.longOrNull ?: nombre(k)?.doubleOrNull?.takeIf { it.isFinite() }?.toLong()
    private fun JsonObject.entier(k: String): Int? = long(k)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
    private fun JsonObject.reel(k: String): Double? = nombre(k)?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.texte(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
}
