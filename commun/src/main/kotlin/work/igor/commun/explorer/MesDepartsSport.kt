package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/*
 * La carte Igor Sport « façon jeu » (croquis 156) : ce que le téléphone lit, et le GeoJSON de mes séances.
 *
 * GET geo  sport/tuiles/etat     → {ok, fabrique: ms | null, parcours, erreur | null, tuiles}
 * GET site montre/seances-carte  → {seances: [{id, famille, debut, depart: [lat, lon], trace: [[lat, lon]] ≤ 300}] ≤ 500}
 * GET site montre/courses-faites → {faites: [{id, fois, premiere: ms, seances: [id] ≤ 50}], enCours}
 *
 * Lectures tolérantes : un élément faux est oublié ; une réponse illisible donne null. Règle de la santé : les séances
 * ne vont qu'à la carte de la personne.
 */

/** L'état des tuiles de la maison : `tuiles` faux tant que la première fabrication n'a pas eu lieu. */
data class EtatTuilesSport(val tuiles: Boolean, val fabrique: Long?, val parcours: Int, val erreur: String?)

/** Une course des tuiles déjà faite ; [seances] : celles qui l'ont faite (vide pour un site d'avant ce champ). */
data class CourseFaite(val id: String, val fois: Int, val premiere: Long, val seances: List<String> = emptyList())

data class CoursesFaites(val faites: List<CourseFaite>, val enCours: Boolean) {
    val ids: Set<String> get() = faites.mapTo(mutableSetOf()) { it.id }
}

data class SeanceCarte(val id: String, val famille: FamilleSport, val debut: Long, val depart: PointGeo, val trace: List<PointGeo>)

object LecturesCarteSport {
    private val ID_COURSE = Regex("^osm-r\\d{1,15}$")
    private val ID_SEANCE = Regex("^[A-Za-z0-9_-]{1,80}$")

    fun etatTuiles(e: JsonElement): EtatTuilesSport? {
        val o = e as? JsonObject ?: return null
        if (o.bool("ok") != true) return null
        return EtatTuilesSport(
            tuiles = o.bool("tuiles") ?: false, fabrique = o.reel("fabrique")?.toLong(),
            parcours = o.reel("parcours")?.toInt()?.coerceAtLeast(0) ?: 0, erreur = o.texte("erreur")?.take(120),
        )
    }

    fun seancesCarte(s: String): List<SeanceCarte>? {
        val l = objet(s)?.get("seances") as? JsonArray ?: return null
        return l.take(500).mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            SeanceCarte(
                id = x.texte("id")?.takeIf { ID_SEANCE.matches(it) } ?: return@mapNotNull null,
                famille = FamilleSport.deCle(x.texte("famille")) ?: return@mapNotNull null,
                debut = x.reel("debut")?.toLong() ?: return@mapNotNull null,
                depart = point(x["depart"]) ?: return@mapNotNull null,
                trace = (x["trace"] as? JsonArray).orEmpty().take(300).mapNotNull { point(it) },
            )
        }
    }

    fun coursesFaites(s: String): CoursesFaites? {
        val o = objet(s) ?: return null
        val l = o["faites"] as? JsonArray ?: return null
        val faites = l.take(5000).mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            CourseFaite(
                id = x.texte("id")?.takeIf { ID_COURSE.matches(it) } ?: return@mapNotNull null,
                fois = x.reel("fois")?.toInt()?.coerceAtLeast(1) ?: 1,
                premiere = x.reel("premiere")?.toLong() ?: 0,
                seances = (x["seances"] as? JsonArray).orEmpty().take(50)
                    .mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.takeIf { t -> ID_SEANCE.matches(t) } },
            )
        }
        return CoursesFaites(faites, o.bool("enCours") ?: false)
    }

    private fun point(e: JsonElement?): PointGeo? {
        val a = e as? JsonArray ?: return null
        if (a.size != 2) return null
        val lat = (a[0] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull ?: return null
        val lon = (a[1] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull ?: return null
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) PointGeo(lat, lon) else null
    }

    private fun objet(s: String): JsonObject? = runCatching { Json.parseToJsonElement(s) as? JsonObject }.getOrNull()
    private fun JsonObject.texte(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.reel(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
}

/**
 * Mes séances sur la carte : un départ par séance qui n'a fait aucune course des tuiles (celle-là est déjà dite par
 * l'anneau or de la course : pas de doublon), et son tracé. Les propriétés suivent celles des tuiles (`d`, `n_*`
 * pour les sommes des groupes), l'identifiant est préfixé « seance- » pour ne jamais croiser un `osm-r…`.
 */
object MesDepartsSport {
    fun geojson(seances: List<SeanceCarte>, faites: List<CourseFaite>): String = collection {
        posees(seances, faites).forEach { s ->
            addJsonObject {
                put("type", "Feature")
                putJsonObject("geometry") {
                    put("type", "Point")
                    putJsonArray("coordinates") { add(s.depart.lon); add(s.depart.lat) }
                }
                putJsonObject("properties") {
                    put("id", "seance-${s.id}"); put("d", s.famille.cle); put("debut", s.debut)
                    FamilleSport.entries.forEach { f -> put("n_${f.cle}", if (f == s.famille) 1 else 0) }
                }
            }
        }
    }

    fun traces(seances: List<SeanceCarte>, faites: List<CourseFaite>): String = collection {
        posees(seances, faites).filter { it.trace.size >= 2 }.forEach { s ->
            addJsonObject {
                put("type", "Feature")
                putJsonObject("geometry") {
                    put("type", "LineString")
                    putJsonArray("coordinates") { s.trace.forEach { p -> addJsonArray { add(p.lon); add(p.lat) } } }
                }
                putJsonObject("properties") { put("id", "seance-${s.id}"); put("d", s.famille.cle); put("fait", 1) }
            }
        }
    }

    /** Les séances qui ont leur départ : ni nommées par une course faite, ni (site d'avant `seances`) sa première. */
    private fun posees(seances: List<SeanceCarte>, faites: List<CourseFaite>): List<SeanceCarte> {
        val nommees = faites.flatMapTo(mutableSetOf()) { it.seances }
        val premieres = faites.filter { it.seances.isEmpty() }.mapTo(mutableSetOf()) { it.premiere }
        return seances.filter { it.id !in nommees && it.debut !in premieres }
    }

    private fun collection(f: kotlinx.serialization.json.JsonArrayBuilder.() -> Unit): String = buildJsonObject {
        put("type", "FeatureCollection")
        putJsonArray("features", f)
    }.toString()
}
