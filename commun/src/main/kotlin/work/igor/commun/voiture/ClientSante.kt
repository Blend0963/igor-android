package work.igor.commun.voiture

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException

/*
 * La voiture dans chaque trajet et sa santé (croquis 245 ; contrat : `2026-12-31-voiture-et-garage.md` dans l'atelier) :
 *   GET    /site/app/voiture/releves/<id du trajet>[?courbes=0]
 *   GET    /site/app/voiture/sante
 *   DELETE /site/app/voiture/moments/<id>
 *   POST   /site/app/voiture/etalonnage   {v:1, trajet, l100}
 * Un site plus ancien répond 404 : la carte ou l'entrée n'apparaît pas.
 */

/** Ce que la voiture a dit d'un trajet : min, °C, V, bar, tr/min, g/s ; null : la voiture ne le donne pas. */
data class ResumeVoiture(
    val montee: Double? = null, val eauMax: Double? = null, val charge: Double? = null, val turboMax: Double? = null,
    val turboRegime: Double? = null, val airMax: Double? = null, val fap: Double? = null,
)

/** Une consommation moyenne, en L/100 : [brute] calculée, [corrigee] par les pleins ou l'étalonnage. */
data class ConsoTrajet(val km: Double?, val brute: Double?, val corrigee: Double)

/** Un moment signalé par le conducteur, tel qu'il l'a dit. */
data class MomentVoiture(val id: String, val a: Long, val texte: String, val trajet: String? = null)

data class ReleveTrajet(
    val debut: Long, val fin: Long, val eco: Double?, val freinages: Int?, val ralentiMin: Double?, val creux: Double?,
    val resume: ResumeVoiture?, val conso: ConsoTrajet?, val codes: List<CodeVu>, val moments: List<MomentVoiture>,
    /** Un trajet repris en a plusieurs, dans l'ordre. */
    val parts: List<ReleveVoiture>,
)

enum class EtatTendance(val mot: String) { STABLE("stable"), SURVEILLER("surveiller"), PEU("peu") }
data class PointTendance(val a: Long, val v: Double)
/** [reference] : le mois comparé, en ms ; [ecart] : dans l'unité de la mesure, négatif quand elle a baissé. */
data class Tendance(val cle: String, val etat: EtatTendance, val ecart: Double?, val reference: Long?, val valeurs: List<PointTendance>)
data class CodePresent(val code: String, val description: String, val attente: Boolean)
data class ControleAntipollution(val nom: String, val pret: Boolean)
data class DiagVoiture(val a: Long, val voyant: Boolean?, val codes: List<CodePresent>, val controles: List<ControleAntipollution>)
/** Un code vu un jour ; [trajet] : l'identifiant du trajet où il est apparu. */
data class CodeSante(val vu: CodeVu, val trajet: String?)
data class EcheanceVoiture(val nom: String, val resteKm: Double?, val resteJours: Double?, val etat: String)
data class SanteVoiture(
    val a: Long, val trajets: Int, val depuis: Long?, val km: Double?, val vehicule: String?, val serie: String?,
    val tendances: List<Tendance>, val diag: DiagVoiture?, val efface: Long?, val codes: List<CodeSante>,
    val moments: List<MomentVoiture>, val echeances: List<EcheanceVoiture>, val correction: Double?,
)

/** Le décodage, strict et borné : un champ illisible est absent, une liste trop longue est coupée. */
object LecturesSante {
    val ID = Regex("^[a-z0-9-]{1,80}$")
    val CLES = listOf("demarrage", "charge", "montee", "turbo", "air")
    private const val PARTS_MAX = 12
    private val CODE = Regex("^[PCBU][0-9A-F]{4}$")

    fun releve(s: String): ReleveTrajet? {
        val o = objet(s) ?: return null
        val debut = o.heure("debut") ?: return null
        val r = o["resume"] as? JsonObject
        return ReleveTrajet(
            debut, o.heure("fin")?.takeIf { it >= debut } ?: debut, o.reel("eco", 0.0, 100.0), o.reel("freinages", 0.0, 9_999.0)?.toInt(),
            o.reel("ralentiMin", 0.0, 2_880.0), o.reel("creux", 0.0, 40.0),
            r?.let {
                ResumeVoiture(it.reel("montee", 0.0, 1_440.0), it.reel("eauMax", -40.0, 215.0), it.reel("charge", 0.0, 40.0), it.reel("turboMax", -1.0, 5.0),
                    it.reel("turboRegime", 0.0, 17_000.0), it.reel("airMax", 0.0, 700.0), it.reel("fap", 0.0, 2_880.0))
            },
            (o["conso"] as? JsonObject)?.let { c -> c.reel("corrigee", 0.1, 100.0)?.let { ConsoTrajet(c.reel("km", 0.0, 10_000.0), c.reel("brute", 0.0, 100.0), it) } },
            o.liste("codes", ReleveVoiture.CODES_MAX).mapNotNull(ReleveVoiture::code), moments(o),
            o.liste("parts", PARTS_MAX).mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.let(ReleveVoiture::lit) }.sortedBy { it.debut },
        )
    }

    fun sante(s: String): SanteVoiture? {
        val o = objet(s) ?: return null
        return SanteVoiture(
            a = o.heure("a") ?: return null, trajets = o.reel("trajets", 0.0, 1e6)?.toInt() ?: 0, depuis = o.heure("depuis"), km = o.reel("km", 0.0, 2e6),
            // Un texte, ou l'objet du carnet ({nom, …}).
            vehicule = (o["vehicule"] as? JsonObject)?.texte("nom", 60) ?: o.texte("vehicule", 60),
            serie = o.texte("serie", 40)?.takeIf(ReleveVoiture.SERIE::matches),
            tendances = o.liste("tendances", 20).mapNotNull { (it as? JsonObject)?.let(::tendance) }.distinctBy { it.cle }.sortedBy { CLES.indexOf(it.cle) },
            diag = (o["diag"] as? JsonObject)?.let(::diag), efface = o.heure("efface"),
            codes = o.liste("codes", 200).mapNotNull { e -> ReleveVoiture.code(e)?.let { CodeSante(it, (e as JsonObject).texte("trajet", 80)?.takeIf(ID::matches)) } }.sortedByDescending { it.vu.a },
            moments = moments(o),
            echeances = o.liste("echeances", 12).mapNotNull { e ->
                (e as? JsonObject)?.let { x -> x.texte("nom", 60)?.let { EcheanceVoiture(it, x.reel("reste_km", -1e6, 1e6), x.reel("reste_jours", -1e5, 1e5), x.texte("etat", 20).orEmpty()) } }
            },
            correction = (o["correction"] as? JsonObject)?.reel("valeur", 0.1, 10.0),
        )
    }

    private fun tendance(o: JsonObject): Tendance? {
        val cle = o.texte("cle", 20)?.takeIf { it in CLES } ?: return null
        val etat = o.texte("etat", 20).let { m -> EtatTendance.entries.firstOrNull { it.mot == m } } ?: return null
        val v = o.liste("valeurs", 1_000).mapNotNull { e -> (e as? JsonObject)?.let { x -> PointTendance(x.heure("a") ?: return@let null, x.reel("v", -1e4, 1e4) ?: return@let null) } }.sortedBy { it.a }
        return Tendance(cle, etat, o.reel("ecart", -1e4, 1e4), o.heure("reference"), v).takeIf { v.isNotEmpty() }
    }

    private fun diag(o: JsonObject): DiagVoiture? = DiagVoiture(
        o.heure("a") ?: return null, o.bool("voyant"),
        o.liste("codes", ReleveVoiture.CODES_MAX).mapNotNull { e -> (e as? JsonObject)?.let { c -> c.texte("code", 5)?.takeIf(CODE::matches)?.let { CodePresent(it, c.texte("description", 200).orEmpty(), c.bool("attente") == true) } } },
        o.liste("controles", 20).mapNotNull { e -> (e as? JsonObject)?.let { c -> c.texte("nom", 60)?.let { n -> c.bool("pret")?.let { ControleAntipollution(n, it) } } } },
    )

    private fun moments(o: JsonObject): List<MomentVoiture> = o.liste("moments", 200).mapNotNull { e ->
        val m = e as? JsonObject ?: return@mapNotNull null
        val id = (m["id"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf(ID::matches) ?: return@mapNotNull null
        MomentVoiture(id, m.heure("a") ?: return@mapNotNull null, m.texte("texte", 300) ?: return@mapNotNull null, m.texte("trajet", 80)?.takeIf(ID::matches))
    }.sortedByDescending { it.a }

    /** `{ok, correction}` ; un nombre, ou `{valeur, source}`. */
    fun correction(s: String): Double? = objet(s)?.let { o -> o.reel("correction", 0.1, 10.0) ?: (o["correction"] as? JsonObject)?.reel("valeur", 0.1, 10.0) }

    private fun objet(s: String): JsonObject? = runCatching { Json.parseToJsonElement(s) as? JsonObject }.getOrNull()?.takeIf { it.bool("ok") != false }
    private fun JsonObject.liste(k: String, max: Int): List<JsonElement> = (this[k] as? JsonArray).orEmpty().take(max)
    private fun JsonObject.texte(k: String, max: Int): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.filter { !it.isISOControl() }?.trim()?.take(max)?.takeIf { it.isNotEmpty() }
    private fun JsonObject.reel(k: String, min: Double, max: Double): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() && it in min..max }
    private fun JsonObject.heure(k: String): Long? = reel(k, 1.0, 1e13)?.toLong()
    private fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
}

class ClientSante(private val porte: Porte) {
    /** null : aucun relevé pour ce trajet, ou site plus ancien. [courbes] : faux, les chiffres seuls. */
    suspend fun releve(idTrajet: String, courbes: Boolean = true): ReleveTrajet? {
        if (!LecturesSante.ID.matches(idTrajet)) return null
        return lis("$RELEVES/$idTrajet" + if (courbes) "" else "?courbes=0", LecturesSante::releve)
    }

    /** null : site plus ancien. */
    suspend fun sante(): SanteVoiture? = lis(SANTE, LecturesSante::sante)

    /** true : effacé ; false : déjà parti. */
    suspend fun effaceMoment(id: String): Boolean {
        if (!LecturesSante.ID.matches(id)) return false
        val r = porte.appel("DELETE", "$MOMENTS/$id", null)
        if (r.status != 200 && r.status != 404) throw refus(r)
        return r.status == 200
    }

    /** La moyenne lue sur la voiture à la fin du trajet ; rend la correction apprise (null : le site ne la dit pas). */
    suspend fun etalonne(trajet: String, l100: Double): Double? {
        if (!LecturesSante.ID.matches(trajet) || !l100.isFinite() || l100 !in L100_MIN..L100_MAX) throw SiteException(400, HORS_BORNES)
        val r = porte.appel("POST", ETALONNAGE, "{\"v\":1,\"trajet\":\"$trajet\",\"l100\":${"%.2f".format(Locale.ROOT, l100)}}".encodeToByteArray())
        if (r.status == 400) throw SiteException(400, if (r.body.contains("trajet trop court")) "Trajet trop court : 10 km au moins" else HORS_BORNES)
        if (r.status != 200) throw refus(r)
        return LecturesSante.correction(r.body)
    }

    private suspend fun <T> lis(chemin: String, lit: (String) -> T?): T? {
        val r = porte.appel("GET", chemin, null)
        if (r.status == 404) return null
        if (r.status != 200) throw refus(r)
        return lit(r.body) ?: throw SiteException(200, "La réponse du site est illisible")
    }

    private fun refus(a: Answer) = SiteException(a.status, when (a.status) {
        401, 403 -> "Accès refusé à ce téléphone"
        404 -> "Introuvable sur le site"
        429 -> "Trop de demandes, à réessayer plus tard"
        else -> "Site indisponible"
    })

    companion object {
        const val RELEVES = "/site/app/voiture/releves"
        const val SANTE = "/site/app/voiture/sante"
        const val MOMENTS = "/site/app/voiture/moments"
        const val ETALONNAGE = "/site/app/voiture/etalonnage"
        const val L100_MIN = 2.0
        const val L100_MAX = 30.0
        const val HORS_BORNES = "Moyenne attendue entre 2 et 30 L/100"
    }
}
