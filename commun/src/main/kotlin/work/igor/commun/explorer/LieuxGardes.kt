package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Un lieu gardé (« Garder » dans la fiche) ; Maison et Travail ont leur place à part. */
data class LieuGarde(val id: String, val nom: String, val position: PointGeo, val adresse: String = "", val genre: String = "", val quand: Long = 0)

/** Ce que l'on a gardé : Maison, Travail, puis les autres, le plus récent d'abord. [partage] : le magasin d'igor-geo, pas le repli. */
data class MesLieux(val maison: LieuGarde?, val travail: LieuGarde?, val lieux: List<LieuGarde>, val partage: Boolean) {
    /** Ce lieu est-il gardé (même nom, à 30 m) ? */
    fun garde(nom: String, p: PointGeo): LieuGarde? =
        lieux.firstOrNull { it.nom.equals(nom, ignoreCase = true) && Distance.metres(it.position, p) < 30 }

    companion object { val VIDE = MesLieux(null, null, emptyList(), false) }
}

/** Maison et Travail (igor-geo : « slot » home, work). */
enum class PlaceNommee(val cle: String) { MAISON("home"), TRAVAIL("work") }

/**
 * Les lieux gardés, partagés entre le site et le téléphone (igor-geo : GET/POST /geo/saved, DELETE /geo/saved/<id>).
 * Le reste d'Explorer ne voit que cette interface : la forme des échanges reste dans [LieuxGardesGeo].
 */
interface LieuxGardes {
    suspend fun liste(): MesLieux
    suspend fun garde(l: LieuGarde, place: PlaceNommee? = null): MesLieux
    suspend fun retire(id: String): MesLieux
}

/** Où le repli local écrit (les préférences de l'appareil côté Android ; la mémoire dans les essais). */
interface MagasinTexte {
    fun lis(): String?
    fun ecris(texte: String)
}

class MagasinEnMemoire(private var texte: String? = null) : MagasinTexte {
    override fun lis() = texte
    override fun ecris(texte: String) { this.texte = texte }
}

/**
 * Les lieux gardés de l'appareil seul, tant qu'igor-geo n'a pas /geo/saved (404) : mêmes règles (même lieu à 30 m
 * remplacé, 200 au plus, le plus récent d'abord), sans partage.
 */
class LieuxGardesLocaux(private val magasin: MagasinTexte, private val horloge: () -> Long = System::currentTimeMillis) : LieuxGardes {
    private var compteur = 0

    override suspend fun liste(): MesLieux = LectureGardes.mesLieux(lisJson(), partage = false)

    override suspend fun garde(l: LieuGarde, place: PlaceNommee?): MesLieux {
        val m = liste()
        val maintenant = horloge()
        val nouveau = when (place) {
            PlaceNommee.MAISON -> m.copy(maison = l.copy(id = "home", quand = maintenant))
            PlaceNommee.TRAVAIL -> m.copy(travail = l.copy(id = "work", quand = maintenant))
            null -> {
                val meme = m.garde(l.nom, l.position)
                if (meme == null && m.lieux.size >= MAX) throw GeoException(409, PLEIN)
                val id = meme?.id ?: "%012x".format((maintenant * 16 + (compteur++ % 16)) and 0xFFFFFFFFFFFFL)
                m.copy(lieux = (listOf(l.copy(id = id, quand = maintenant)) + m.lieux.filter { it.id != id }).take(MAX))
            }
        }
        magasin.ecris(LectureGardes.enJson(nouveau).toString())
        return nouveau
    }

    override suspend fun retire(id: String): MesLieux {
        val m = liste()
        val nouveau = when (id) {
            "home" -> m.copy(maison = null)
            "work" -> m.copy(travail = null)
            else -> m.copy(lieux = m.lieux.filter { it.id != id })
        }
        magasin.ecris(LectureGardes.enJson(nouveau).toString())
        return nouveau
    }

    private fun lisJson(): JsonElement = magasin.lis()?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() } ?: JsonObject(emptyMap())

    companion object {
        const val MAX = 200
        const val PLEIN = "200 lieux gardés au plus : retirez-en un d'abord"
    }
}

/**
 * Le magasin d'igor-geo, et le repli local tant que la route répond 404 (igor-geo pas encore à jour). Une autre erreur
 * (réseau, 429…) remonte : on ne garde pas en local ce qui devait être partagé.
 */
class LieuxGardesGeo(private val geo: Geo, private val repli: LieuxGardes) : LieuxGardes {
    /** igor-geo a-t-il répondu 404 ? On ne redemande qu'à la prochaine ouverture. */
    var sansRoute = false; private set

    override suspend fun liste(): MesLieux = ou({ LectureGardes.mesLieux(geo.get(CHEMIN), partage = true) }) { repli.liste() }

    override suspend fun garde(l: LieuGarde, place: PlaceNommee?): MesLieux =
        ou({ LectureGardes.mesLieux(geo.post(CHEMIN, LectureGardes.corps(l, place)), partage = true) }) { repli.garde(l, place) }

    override suspend fun retire(id: String): MesLieux {
        if (!ID.matches(id)) return liste()
        return ou({ LectureGardes.mesLieux(geo.supprime("$CHEMIN/$id"), partage = true) }) { repli.retire(id) }
    }

    private suspend fun ou(f: suspend () -> MesLieux, local: suspend () -> MesLieux): MesLieux {
        if (sansRoute) return local()
        return try { f() } catch (e: GeoException) {
            when (e.status) {
                404 -> { sansRoute = true; local() }
                403 -> throw GeoException(403, "Ce téléphone n'a que le niveau « carte » : garder des lieux demande le niveau « tout ».")
                else -> throw e
            }
        }
    }

    companion object {
        const val CHEMIN = "saved"
        private val ID = Regex("^(home|work|[0-9a-f]{12})$")
    }
}

/** La forme des échanges de /geo/saved : {ok, home, work, places:[{id, name, lat, lon, address?, kind?, at}]}. */
object LectureGardes {
    fun mesLieux(e: JsonElement, partage: Boolean): MesLieux {
        val o = e as? JsonObject ?: return MesLieux.VIDE.copy(partage = partage)
        // {ok:false, error} : une erreur, même reçue en 200.
        if ((o["ok"] as? JsonPrimitive)?.contentOrNull == "false")
            throw GeoException(200, (o["error"] as? JsonPrimitive)?.contentOrNull?.take(200) ?: "La carte a refusé.")
        return MesLieux(lieu(o["home"]), lieu(o["work"]), (o["places"] as? JsonArray).orEmpty().mapNotNull(::lieu), partage)
    }

    private fun lieu(e: JsonElement?): LieuGarde? {
        val o = e as? JsonObject ?: return null
        fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
        val lat = (o["lat"] as? JsonPrimitive)?.doubleOrNull ?: return null
        val lon = (o["lon"] as? JsonPrimitive)?.doubleOrNull ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        val nom = s("name")?.takeIf { it.isNotBlank() } ?: return null
        return LieuGarde(s("id").orEmpty(), nom.take(80), PointGeo(lat, lon), s("address").orEmpty().take(160), s("kind").orEmpty().take(40),
            (o["at"] as? JsonPrimitive)?.longOrNull ?: 0)
    }

    /** Sans caractère de contrôle (igor-geo les refuse), les blancs ramenés à un espace. */
    private fun propre(t: String, n: Int) = t.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(n)

    /** Le corps d'un POST : nom (80), position, adresse (160), genre (40), et la place nommée s'il y en a une. */
    fun corps(l: LieuGarde, place: PlaceNommee?): JsonObject = JsonObject(buildMap {
        put("name", JsonPrimitive(propre(l.nom, 80)))
        put("lat", JsonPrimitive(Math.round(l.position.lat * 1e6) / 1e6))
        put("lon", JsonPrimitive(Math.round(l.position.lon * 1e6) / 1e6))
        if (l.adresse.isNotBlank()) put("address", JsonPrimitive(propre(l.adresse, 160)))
        if (l.genre.isNotBlank()) put("kind", JsonPrimitive(propre(l.genre, 40)))
        if (place != null) put("slot", JsonPrimitive(place.cle))
    })

    fun enJson(m: MesLieux): JsonObject {
        fun un(l: LieuGarde) = JsonObject(corps(l, null) + mapOf("id" to JsonPrimitive(l.id), "at" to JsonPrimitive(l.quand)))
        return JsonObject(mapOf(
            "home" to (m.maison?.let(::un) ?: JsonNull), "work" to (m.travail?.let(::un) ?: JsonNull),
            "places" to JsonArray(m.lieux.map(::un)),
        ))
    }
}
