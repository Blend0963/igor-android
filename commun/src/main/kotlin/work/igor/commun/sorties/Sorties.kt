package work.igor.commun.sorties

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import work.igor.commun.Porte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.SeanceResume
import java.util.Locale

/*
 * Les Sorties (croquis 145 D), côté téléphone : chercher un parcours par lieu et par sport, comme une application de
 * sentiers, avec les sources sans clé réunies par igor-geo (`geo/igor_geo/areas/sorties.py`), par la porte de la carte
 * (`/site/app/geo/…`) :
 *
 *   GET sorties/lieux?q=                        → {ok, lieux: [{nom, detail, lat, lon}] ≤ 5}
 *   GET sorties?lat&lon&rayon_km&sport&allure&max=  → {ok, sorties: [{id, nom, reseau, distance_km, boucle, complet, depart: [lat, lon],
 *                                                  eloignement_km, temps_min, montee_m?, source, balise?}] ≤ 400, credits}
 *   GET sortie/<id>                             → la fiche : points, profil (altitudes IGN), montee_m, descente_m, point_haut_m,
 *                                                  abris [{nom, sorte, lat, lon, distance_m, lien}], gpx, etat, credits
 *   GET sortie/<id>/etapes?jours=&allure=       → {ok, etapes: [{jour, debut_km, fin_km, km, minutes, fin: [lat, lon]}]}
 *
 * Rien ne sort du téléphone sauf le lieu cherché (ou sa position arrondie par igor-geo) et l'allure.
 */

/** Les sports des Sorties (clés d'igor-geo, `sorties.SPORTS`) et leur nom. */
enum class SportSortie(val cle: String, val nom: String, val categorie: Categorie?) {
    RANDONNEE("randonnee", "Randonnée", Categorie.Randonnee), TRAIL("trail", "Trail", Categorie.Course),
    COURSE("course", "Course", Categorie.Course), TREKKING("trekking", "Trekking", Categorie.Randonnee),
    VTT("vtt", "VTT", Categorie.Velo), VELO("velo", "Vélo", Categorie.Velo), KAYAK("kayak", "Kayak", null),
    /** Les stations de ski (croquis 188) : lues sur le téléphone, pas dans les Sorties d'igor-geo. */
    SKI_STATION("ski_station", "Ski en station", null),
    SKI_RANDO("ski_rando", "Ski de rando", null), SKI_FOND("ski_fond", "Ski de fond", null);

    companion object { fun de(c: String?) = entries.firstOrNull { it.cle == c } }
}

data class LieuSortie(val nom: String, val detail: String, val lat: Double, val lon: Double)

data class Sortie(
    val id: String, val nom: String, val reseau: String, val distanceKm: Double, val boucle: Boolean, val complet: Boolean,
    val depart: PointGeo, val eloignementKm: Double?, val tempsMin: Int?, val monteeM: Int?, val source: String,
    /** Son balisage, dit par igor-geo (gr, grp, pr, bleu, vtt…) ; null : pas dit. */
    val balise: String? = null,
)
data class ListeSorties(val sorties: List<Sortie>, val credits: List<String>)

data class AbriSortie(val nom: String, val sorte: String, val point: PointGeo, val distanceM: Int, val lien: String?)
data class FicheSortie(
    val sortie: Sortie, val points: List<PointGeo>, val profil: List<Double?>, val monteeM: Int?, val descenteM: Int?,
    val pointHautM: Int?, val abris: List<AbriSortie>, val gpx: Boolean, val credits: List<String>,
)
data class EtapeSortie(val jour: Int, val debutKm: Double, val finKm: Double, val km: Double, val minutes: Int, val fin: PointGeo?)

/** L'allure personnelle (min/km) : la médiane des 10 dernières séances du même genre, d'un km au moins. */
object Allure {
    fun mediane(seances: List<SeanceResume>, sport: String): Double? {
        val cat = SportSortie.de(sport)?.categorie ?: return null
        val a = seances.filter { Categorie.deSport(it.sport) == cat && (it.distanceM ?: 0.0) >= 1000 && it.dureeS > 0 }
            .sortedByDescending { it.debut }.take(10).map { it.dureeS / 60.0 / (it.distanceM!! / 1000) }.sorted()
        if (a.isEmpty()) return null
        return if (a.size % 2 == 1) a[a.size / 2] else (a[a.size / 2 - 1] + a[a.size / 2]) / 2
    }
}

/** Les lieux récents (5 au plus, le dernier d'abord), gardés sur le téléphone en JSON. */
object LieuxRecents {
    const val MAX = 5
    fun ajoute(l: List<LieuSortie>, n: LieuSortie): List<LieuSortie> = (listOf(n) + l.filter { it.nom != n.nom || it.detail != n.detail }).take(MAX)
    fun ecris(l: List<LieuSortie>): String = buildJsonArray {
        for (x in l) add(buildJsonObject { put("nom", x.nom); put("detail", x.detail); put("lat", x.lat); put("lon", x.lon) })
    }.toString()
    fun lis(s: String?): List<LieuSortie> = runCatching { Json.parseToJsonElement(s ?: "") as? JsonArray }.getOrNull().orEmpty()
        .mapNotNull { (it as? JsonObject)?.let(LecturesSorties::lieu) }.take(MAX)
}

object LecturesSorties {
    /** Toutes celles d'autour, pour trier parmi elles (croquis 189), plus seulement les 40 plus proches. */
    const val MAX = 400
    val ID = Regex("^(osm-r[0-9]{1,12}|gt-[0-9]{1,2}-[0-9]{1,12})$")

    fun lieu(o: JsonObject): LieuSortie? {
        val lat = o.reel("lat")?.takeIf { it in -90.0..90.0 } ?: return null
        val lon = o.reel("lon")?.takeIf { it in -180.0..180.0 } ?: return null
        return LieuSortie(o.texte("nom")?.take(80)?.takeIf { it.isNotBlank() } ?: return null, o.texte("detail")?.take(80).orEmpty(), lat, lon)
    }

    fun lieux(s: String): List<LieuSortie>? = ok(s)?.let { o -> liste(o["lieux"]).mapNotNull { (it as? JsonObject)?.let(::lieu) }.take(5) }

    fun liste(s: String): ListeSorties? = ok(s)?.let { o ->
        ListeSorties(liste(o["sorties"]).mapNotNull { (it as? JsonObject)?.let(::sortie) }.take(MAX), textes(o["credits"]))
    }

    fun fiche(s: String): FicheSortie? {
        val o = ok(s) ?: return null
        val sortie = sortie(o) ?: return null
        return FicheSortie(sortie, liste(o["points"]).mapNotNull(::point).take(2000),
            liste(o["profil"]).take(150).map { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.doubleOrNull?.takeIf { v -> v.isFinite() && v in -500.0..9000.0 } },
            o.reel("montee_m")?.toInt()?.takeIf { it >= 0 }, o.reel("descente_m")?.toInt()?.takeIf { it >= 0 }, o.reel("point_haut_m")?.toInt(),
            liste(o["abris"]).mapNotNull { e ->
                val a = e as? JsonObject ?: return@mapNotNull null
                val lat = a.reel("lat") ?: return@mapNotNull null
                val lon = a.reel("lon") ?: return@mapNotNull null
                AbriSortie(a.texte("nom")?.take(80) ?: "Sans nom", a.texte("sorte")?.take(20).orEmpty(), PointGeo(lat, lon),
                    a.reel("distance_m")?.toInt()?.coerceAtLeast(0) ?: 0, a.texte("lien")?.takeIf { REFUGES.matches(it) })
            }.take(30),
            (o["gpx"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true && sortie.complet, textes(o["credits"]))
    }

    fun etapes(s: String): List<EtapeSortie>? = ok(s)?.let { o ->
        liste(o["etapes"]).mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            EtapeSortie(x.reel("jour")?.toInt() ?: return@mapNotNull null, x.reel("debut_km") ?: 0.0, x.reel("fin_km") ?: 0.0,
                x.reel("km") ?: 0.0, x.reel("minutes")?.toInt()?.coerceAtLeast(0) ?: 0, point(x["fin"]))
        }.take(30)
    }

    private val REFUGES = Regex("^https://www\\.refuges\\.info/[A-Za-z0-9/_.?=&%-]{0,200}$")

    private fun sortie(o: JsonObject): Sortie? {
        val id = o.texte("id")?.takeIf { ID.matches(it) } ?: return null
        return Sortie(id, o.texte("nom")?.take(80)?.takeIf { it.isNotBlank() } ?: "Sans nom", o.texte("reseau")?.take(10).orEmpty(),
            o.reel("distance_km")?.coerceAtLeast(0.0) ?: 0.0, o.bool("boucle") == true, o.bool("complet") == true,
            point(o["depart"]) ?: return null, o.reel("eloignement_km"), o.reel("temps_min")?.toInt()?.takeIf { it >= 0 },
            o.reel("montee_m")?.toInt()?.takeIf { it >= 0 }, o.texte("source")?.take(60).orEmpty(), o.texte("balise")?.take(20)?.ifBlank { null })
    }

    private fun point(e: JsonElement?): PointGeo? {
        val a = e as? JsonArray ?: return null
        if (a.size < 2) return null
        val lat = (a[0] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it in -90.0..90.0 } ?: return null
        val lon = (a[1] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it in -180.0..180.0 } ?: return null
        return PointGeo(lat, lon)
    }

    private fun ok(s: String): JsonObject? = runCatching { Json.parseToJsonElement(s) as? JsonObject }.getOrNull()
        ?.takeIf { (it["ok"] as? JsonPrimitive)?.booleanOrNull != false }
    private fun liste(e: JsonElement?): List<JsonElement> = (e as? JsonArray) ?: emptyList()
    private fun textes(e: JsonElement?) = liste(e).mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.take(80) }.take(8)
    private fun JsonObject.texte(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString && it !is JsonNull }?.content
    private fun JsonObject.reel(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
}

/** Le client des Sorties, par la porte de la carte ; hors ligne ou refusé : lève (la page le dit). */
class ClientSorties(private val porte: Porte) {
    private val base = "/site/app/geo"

    suspend fun lieux(q: String): List<LieuSortie> {
        val t = q.trim().take(80).takeIf { it.length >= 2 } ?: return emptyList()
        return lis("$base/sorties/lieux?q=" + java.net.URLEncoder.encode(t, "UTF-8"), LecturesSorties::lieux)
    }

    suspend fun sorties(lat: Double, lon: Double, sport: String, allure: Double?, rayonKm: Int = 15): ListeSorties {
        if (SportSortie.de(sport).let { it == null || it == SportSortie.SKI_STATION } || lat !in -90.0..90.0 || lon !in -180.0..180.0) return ListeSorties(emptyList(), emptyList())
        val a = allure?.takeIf { it in 1.0..60.0 }?.let { "&allure=" + String.format(Locale.ROOT, "%.1f", it) }.orEmpty()
        return lis("$base/sorties?lat=${arrondi(lat)}&lon=${arrondi(lon)}&rayon_km=${rayonKm.coerceIn(1, 50)}&sport=$sport$a&max=${LecturesSorties.MAX}", LecturesSorties::liste)
    }

    /** La fiche ; null : identifiant refusé ou sortie introuvable. */
    suspend fun fiche(id: String): FicheSortie? {
        if (!LecturesSorties.ID.matches(id)) return null
        val r = porte.appel("GET", "$base/sortie/$id", null)
        if (r.status == 404) return null
        if (r.status != 200) throw work.igor.commun.montre.ClientMontre.refus(r)
        return LecturesSorties.fiche(r.body)
    }

    suspend fun etapes(id: String, jours: Int, allure: Double? = null): List<EtapeSortie> {
        if (!LecturesSorties.ID.matches(id)) return emptyList()
        val a = allure?.takeIf { it in 1.0..60.0 }?.let { "&allure=" + String.format(Locale.ROOT, "%.1f", it) }.orEmpty()
        val r = porte.appel("GET", "$base/sortie/$id/etapes?jours=${jours.coerceIn(1, 30)}$a", null)
        if (r.status != 200) return emptyList()
        return LecturesSorties.etapes(r.body).orEmpty()
    }

    /** Des boucles qui partent d'[ici] (croquis 212) ; vide : aucun chemin ne convient. [tour] : d'autres directions. */
    suspend fun boucles(ici: PointGeo, r: ReglagesParcours, allure: Double?, tour: Int): List<Boucle> {
        val plus = listOfNotNull(r.monteeM?.let { "&montee=$it" }, allure?.takeIf { it in 1.0..60.0 }?.let { "&allure=" + String.format(Locale.ROOT, "%.1f", it) }, tour.takeIf { it > 0 }?.let { "&tour=$it" })
        val a = porte.appel("GET", "$base/boucles?lat=${arrondi(ici.lat)}&lon=${arrondi(ici.lon)}&km=${r.km}&terrain=${r.terrain.cle}&sport=${r.sport.cle}${plus.joinToString("")}", null)
        if (a.status != 200) throw refusBoucles(a)
        return LecturesParcours.boucles(a.body, r) ?: throw work.igor.commun.SiteException(200, "La réponse du site est illisible.")
    }

    private fun arrondi(v: Double) = String.format(Locale.ROOT, "%.4f", v).trimEnd('0').let { if (it.endsWith(".")) it + "0" else it }

    private suspend fun <T> lis(chemin: String, f: (String) -> T?): T {
        val r = porte.appel("GET", chemin, null)
        if (r.status != 200) throw refus(r)
        return f(r.body) ?: throw work.igor.commun.SiteException(200, "La réponse du site est illisible.")
    }

    companion object {
        /** Les refus de `boucles` : ceux d'igor-geo se disent tels quels, les autres comme partout sur la carte. */
        private fun refusBoucles(r: work.igor.commun.Answer): work.igor.commun.SiteException {
            val mot = runCatching { ((Json.parseToJsonElement(r.body) as? JsonObject)?.get("error") as? JsonPrimitive)?.content }.getOrNull()
            val phrase = when (mot) {
                "parcours pas encore installés" -> "Le calcul des parcours (BRouter) n'est pas encore installé à la maison."
                "calcul des parcours injoignable" -> "Le calcul des parcours ne répond pas : réessayez dans un instant."
                "d'autres parcours se dessinent, réessayez dans un instant" -> "D'autres parcours se dessinent : réessayez dans un instant."
                else -> work.igor.commun.explorer.RaisonGeo.refus(r.status, r.body)
            }
            return work.igor.commun.SiteException(r.status, phrase, mot)
        }

        const val OVERPASS_MUET = "les serveurs d'OpenStreetMap (Overpass) sont saturés ou injoignables, réessayez plus tard."

        /** Le refus en une phrase de la carte : « sentiers indisponibles » d'igor-geo, c'est Overpass qui ne répond pas. */
        fun refus(r: work.igor.commun.Answer): work.igor.commun.SiteException {
            val mot = work.igor.commun.montre.ClientMontre.refus(r).error
            val phrase = if (mot == "sentiers indisponibles") OVERPASS_MUET else work.igor.commun.explorer.RaisonGeo.refus(r.status, r.body)
            return work.igor.commun.SiteException(r.status, phrase, mot)
        }
    }
}
