package work.igor.commun.meteo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import java.time.LocalDate

/*
 * La météo complète d'un lieu, telle que le site la rend (`GET /site/app/meteo`, conception « météo et widgets », § 4.2).
 * Lecture stricte sur l'essentiel (version 1, le lieu, l'instant, « maintenant »), défensive sur le reste : une valeur
 * hors bornes devient nulle, un élément de liste illisible est écarté, les listes sont plafonnées comme le contrat, les
 * clés inconnues sont ignorées. Aucune coordonnée n'y est jamais (le site n'en rend pas). Pur.
 */

/** Un lieu : `maison`, `ici` ou l'uuid d'un lieu enregistré, et son nom. */
data class LieuMeteo(val id: String, val nom: String) {
    companion object {
        const val MAISON = "maison"
        const val ICI = "ici"
        val UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
        fun idValide(id: String?) = id == MAISON || id == ICI || (id != null && UUID.matches(id))
    }
}

/** Un lieu trouvé par la recherche, avec ses coordonnées (deux décimales), pour l'épingler. */
data class LieuTrouve(val nom: String, val detail: String, val lat: Double, val lon: Double)

data class Maintenant(
    val temp: Double? = null, val ressentie: Double? = null, val code: Int? = null, val jour: Boolean = true,
    val humidite: Double? = null, val ventKmh: Double? = null, val rafalesKmh: Double? = null, val ventDir: Double? = null,
    val pression: Double? = null, val uv: Double? = null, val visibiliteM: Double? = null,
)

data class Pluie15(val t: Long, val mm: Double)

data class HeureMeteo(val t: Long, val temp: Double?, val code: Int?, val jour: Boolean, val pluieProba: Int?, val pluieMm: Double?)

data class JourMeteo(
    val date: LocalDate, val min: Double?, val max: Double?, val code: Int?, val pluieProba: Int?, val pluieMm: Double?,
    val uvMax: Double?, val rafalesMax: Double?, val lever: Long?, val coucher: Long?,
)

data class AirMeteo(val indice: Int, val aqi: Double?, val pm25: Double?, val pm10: Double?, val o3: Double?, val no2: Double?, val dominant: String?)

data class Pollen(val nom: String, val niveau: Int, val grains: Double?)

enum class CouleurVigilance(val cle: String, val rang: Int) {
    VERTE("verte", 1), JAUNE("jaune", 2), ORANGE("orange", 3), ROUGE("rouge", 4);
    companion object { fun de(s: String?) = entries.firstOrNull { it.cle == s } }
}

data class RisqueVigilance(val nom: String, val couleur: CouleurVigilance)

data class Vigilance(val couleur: CouleurVigilance, val risques: List<RisqueVigilance>, val fin: Long?, val source: String)

data class MeteoComplete(
    val lieu: LieuMeteo,
    val t: Long,
    val departement: String?,
    val maintenant: Maintenant,
    val pluie15: List<Pluie15> = emptyList(),
    val heures: List<HeureMeteo> = emptyList(),
    val jours: List<JourMeteo> = emptyList(),
    val air: AirMeteo? = null,
    val pollens: List<Pollen>? = null,
    val vigilance: Vigilance? = null,
    val sources: List<String> = emptyList(),
    /** Pour `ici` seulement : le téléphone est à moins de 300 m de la maison (calculé par le site). Absent : faux. */
    val procheMaison: Boolean = false,
)

object LectureMeteo {
    const val MAX_OCTETS = 256 * 1024
    const val NOM_MAX = 60
    const val SOURCES_MAX = 8
    val POLLENS = setOf("graminees", "bouleau", "aulne", "armoise", "olivier", "ambroisie")
    val POLLUANTS = setOf("pm25", "pm10", "o3", "no2")
    private val DEPARTEMENT = Regex("^([0-9]{2,3}|2A|2B)$")

    fun lis(s: String): MeteoComplete? {
        val o = objet(s) ?: return null
        if (o.entier("v") != 1L) return null
        val lieu = (o["lieu"] as? JsonObject)?.let(::lieu) ?: return null
        val t = o.instant("t") ?: return null
        val m = (o["maintenant"] as? JsonObject)?.let(::maintenant) ?: return null
        return MeteoComplete(
            lieu = lieu, t = t,
            departement = o.texte("departement", 3)?.takeIf { DEPARTEMENT.matches(it) },
            maintenant = m,
            pluie15 = o.liste("pluie15", 8, ::pluie15),
            heures = o.liste("heures", 24, ::heure),
            jours = o.liste("jours", 10, ::jour),
            air = (o["air"] as? JsonObject)?.let(::air),
            pollens = (o["pollens"] as? JsonArray)?.let { a -> a.mapNotNull { (it as? JsonObject)?.let(::pollen) }.take(POLLENS.size) },
            vigilance = (o["vigilance"] as? JsonObject)?.let(::vigilance),
            sources = (o["sources"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.let { c -> propre(c, 120) } }
                .filter { it.isNotEmpty() }.take(SOURCES_MAX),
            procheMaison = (o["procheMaison"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: false,
        )
    }

    /** `{lieux: [{id, nom}]}` : les lieux enregistrés (des uuid seulement), 12 au plus. */
    fun lieux(s: String): List<LieuMeteo>? {
        val a = objet(s)?.get("lieux") as? JsonArray ?: return null
        return a.mapNotNull { (it as? JsonObject)?.let(::lieu)?.takeIf { l -> LieuMeteo.UUID.matches(l.id) } }.take(12)
    }

    /** `{ok, lieux: [{nom, detail, lat, lon}]}` : la recherche, 8 au plus. */
    fun trouves(s: String): List<LieuTrouve>? {
        val a = objet(s)?.get("lieux") as? JsonArray ?: return null
        return a.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val nom = o.texte("nom", NOM_MAX)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val lat = o.nombre("lat", -90.0, 90.0) ?: return@mapNotNull null
            val lon = o.nombre("lon", -180.0, 180.0) ?: return@mapNotNull null
            LieuTrouve(nom, o.texte("detail", 120) ?: "", lat, lon)
        }.take(8)
    }

    private fun lieu(o: JsonObject): LieuMeteo? {
        val id = o.texte("id", 36)?.takeIf { LieuMeteo.idValide(it) } ?: return null
        val nom = o.texte("nom", NOM_MAX)?.takeIf { it.isNotEmpty() } ?: return null
        return LieuMeteo(id, nom)
    }

    private fun maintenant(o: JsonObject) = Maintenant(
        temp = o.temp("temp"), ressentie = o.temp("ressentie"), code = o.code("code"), jour = o.drapeau("jour") ?: true,
        humidite = o.nombre("humidite", 0.0, 100.0), ventKmh = o.nombre("ventKmh", 0.0, 500.0), rafalesKmh = o.nombre("rafalesKmh", 0.0, 500.0),
        ventDir = o.nombre("ventDir", 0.0, 360.0), pression = o.nombre("pression", 800.0, 1100.0), uv = o.nombre("uv", 0.0, 20.0),
        visibiliteM = o.nombre("visibiliteM", 0.0, 1_000_000.0),
    )

    private fun pluie15(o: JsonObject): Pluie15? {
        val t = o.instant("t") ?: return null
        val mm = o.nombre("mm", 0.0, 500.0) ?: return null
        return Pluie15(t, mm)
    }

    private fun heure(o: JsonObject): HeureMeteo? {
        val t = o.instant("t") ?: return null
        return HeureMeteo(t, o.temp("temp"), o.code("code"), o.drapeau("jour") ?: true, o.proba("pluieProba"), o.nombre("pluieMm", 0.0, 500.0))
    }

    private fun jour(o: JsonObject): JourMeteo? {
        val d = o.texte("date", 10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return JourMeteo(d, o.temp("min"), o.temp("max"), o.code("code"), o.proba("pluieProba"), o.nombre("pluieMm", 0.0, 1000.0),
            o.nombre("uvMax", 0.0, 20.0), o.nombre("rafalesMax", 0.0, 500.0), o.instant("lever"), o.instant("coucher"))
    }

    private fun air(o: JsonObject): AirMeteo? {
        val i = o.entier("indice")?.takeIf { it in 1..6 }?.toInt() ?: return null
        return AirMeteo(i, o.nombre("aqi", 0.0, 1000.0), o.nombre("pm25", 0.0, 2000.0), o.nombre("pm10", 0.0, 2000.0),
            o.nombre("o3", 0.0, 2000.0), o.nombre("no2", 0.0, 2000.0), o.texte("dominant", 4)?.takeIf { it in POLLUANTS })
    }

    private fun pollen(o: JsonObject): Pollen? {
        val nom = o.texte("nom", 12)?.takeIf { it in POLLENS } ?: return null
        val n = o.entier("niveau")?.takeIf { it in 0..4 }?.toInt() ?: return null
        return Pollen(nom, n, o.nombre("grains", 0.0, 1_000_000.0))
    }

    private fun vigilance(o: JsonObject): Vigilance? {
        val c = CouleurVigilance.de(o.texte("couleur", 6)) ?: return null
        val risques = (o["risques"] as? JsonArray).orEmpty().mapNotNull { e ->
            val r = e as? JsonObject ?: return@mapNotNull null
            val nom = r.texte("nom", 40)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            RisqueVigilance(nom, CouleurVigilance.de(r.texte("couleur", 6)) ?: return@mapNotNull null)
        }.take(9)
        return Vigilance(c, risques, o.instant("fin"), o.texte("source", 20) ?: "")
    }

    // — Petits lecteurs, tous sans exception —

    internal fun objet(s: String): JsonObject? {
        if (s.length > MAX_OCTETS) return null
        return try { Json.parseToJsonElement(s) as? JsonObject } catch (_: Exception) { null }
    }

    private val CONTROLE = Regex("\\p{Cc}")
    private val FORMAT = Regex("\\p{Cf}")
    private val ESPACES = Regex("\\s+")

    /**
     * Un texte d'une ligne : les caractères de contrôle (C0 et C1) deviennent des espaces, les caractères de format
     * (bidi, sans-largeur) sont retirés, les espaces resserrés, coupé à [max].
     */
    fun propre(s: String, max: Int): String =
        s.replace(CONTROLE, " ").replace(FORMAT, "").replace(ESPACES, " ").trim().take(max).trim()

    private fun JsonObject.prim(k: String): JsonPrimitive? = (get(k) as? JsonPrimitive)
    private fun JsonObject.num(k: String): Double? = prim(k)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    internal fun JsonObject.nombre(k: String, de: Double, a: Double): Double? = num(k)?.takeIf { it in de..a }
    internal fun JsonObject.entier(k: String): Long? = prim(k)?.takeIf { !it.isString }?.content?.toLongOrNull()
    internal fun JsonObject.instant(k: String): Long? = entier(k)?.takeIf { it >= 0 }
    internal fun JsonObject.texte(k: String, max: Int): String? = prim(k)?.takeIf { it.isString }?.content?.let { propre(it, max) }
    private fun JsonObject.drapeau(k: String): Boolean? = prim(k)?.takeIf { !it.isString }?.booleanOrNull
    private fun JsonObject.temp(k: String) = nombre(k, -90.0, 60.0)
    private fun JsonObject.code(k: String) = entier(k)?.takeIf { it in 0..99 }?.toInt()
    private fun JsonObject.proba(k: String) = entier(k)?.takeIf { it in 0..100 }?.toInt()
    private fun <T> JsonObject.liste(k: String, max: Int, f: (JsonObject) -> T?): List<T> =
        (get(k) as? JsonArray).orEmpty().asSequence().mapNotNull { e: JsonElement -> (e as? JsonObject)?.let(f) }.take(max).toList()
}
