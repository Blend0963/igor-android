package work.igor.commun.horsligne

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.EntityState
import work.igor.commun.Me
import work.igor.commun.RawBoard

/**
 * La copie de la maison gardée par le téléphone (dossier privé de l'application) : qui est cet appareil, son tableau
 * d'accueil tel que le site l'a donné, les derniers états et l'heure de leur relevé. L'application s'ouvre dessus
 * quand le site ne répond pas. Relue avec méfiance : une copie abîmée est ignorée, un état mal formé laissé de côté.
 */
data class CopieMaison(val me: Me, val tableau: RawBoard?, val etats: List<EntityState>, val lu: Long) {
    fun texte(): String = JsonObject(buildMap {
        put("v", JsonPrimitive(VERSION))
        put("lu", JsonPrimitive(lu))
        put("me", JsonObject(mapOf(
            "id" to JsonPrimitive(me.id), "name" to JsonPrimitive(me.name), "role" to JsonPrimitive(me.role),
            "disarm" to JsonPrimitive(me.disarm), "talk" to JsonPrimitive(me.talk), "locked" to JsonPrimitive(me.locked),
            "admin" to JsonPrimitive(me.admin),
            "views" to (me.views?.let { v -> JsonArray(v.map(::JsonPrimitive)) } ?: JsonNull),
            "dashboards" to JsonArray(me.dashboards.map(::JsonPrimitive)),
            "home" to (me.home?.let(::JsonPrimitive) ?: JsonNull),
            "edit" to JsonArray(me.edit.map(::JsonPrimitive)),
            "vehicle" to JsonPrimitive(me.vehicle), "updates" to JsonPrimitive(me.updates),
            "verrouillee" to JsonPrimitive(me.verrouillee), "roleAppaire" to (me.roleAppaire?.let(::JsonPrimitive) ?: JsonNull),
        )))
        tableau?.let { t ->
            put("tableau", JsonObject(mapOf(
                "title" to JsonPrimitive(t.title), "views" to JsonArray(t.views),
                "icons" to JsonObject(t.icons.mapValues { JsonPrimitive(it.value) }),
            )))
        }
        put("etats", JsonArray(etats.map {
            JsonObject(mapOf("entity_id" to JsonPrimitive(it.entityId), "state" to JsonPrimitive(it.state), "attributes" to sansJeton(it.attributes)))
        }))
    }).toString()

    companion object {
        const val VERSION = 1
        /** Le plafond de la copie : 2 000 états et 2 Mo de texte au plus. */
        const val MAX_ENTITES = 2_000
        const val MAX_OCTETS = 2 * 1024 * 1024

        /**
         * La copie à garder : seulement les états des entités que le tableau nomme ([nommees], `Board.entities()` ;
         * null : tableau inconnu, tous), [MAX_ENTITES] au plus et [MAX_OCTETS] de texte au plus (les derniers états
         * partent jusqu'à ce que la copie tienne).
         */
        fun pour(me: Me, tableau: RawBoard?, etats: List<EntityState>, nommees: Set<String>?, lu: Long): CopieMaison {
            var gardes = (if (nommees == null) etats else etats.filter { it.entityId in nommees }).take(MAX_ENTITES)
            var c = CopieMaison(me, tableau, gardes, lu)
            while (gardes.isNotEmpty() && c.texte().toByteArray(Charsets.UTF_8).size > MAX_OCTETS) {
                gardes = gardes.take(gardes.size * 3 / 4)
                c = CopieMaison(me, tableau, gardes, lu)
            }
            return c
        }
        private val json = Json { ignoreUnknownKeys = true }

        /** Jamais de jeton sur le disque : `access_token` (caméras), une image dont l'adresse porte `token=`. */
        private fun sansJeton(a: JsonObject): JsonObject {
            fun jeton(k: String, v: kotlinx.serialization.json.JsonElement) = k == "access_token" ||
                (k == "entity_picture" && (v as? JsonPrimitive)?.contentOrNull?.contains("token=") == true)
            return if (a.none { (k, v) -> jeton(k, v) }) a else JsonObject(a.filterNot { (k, v) -> jeton(k, v) })
        }
        private val ENTITE = Regex("^[a-z_]+\\.[a-z0-9_]+$")

        fun lis(texte: String): CopieMaison? = runCatching {
            val o = json.parseToJsonElement(texte) as? JsonObject ?: return null
            if (o.int("v") != VERSION) return null
            val m = o["me"] as? JsonObject ?: return null
            val me = Me(
                id = m.str("id") ?: return null, name = m.str("name") ?: "", role = m.str("role") ?: return null,
                disarm = m.bool("disarm"), talk = m.bool("talk"), locked = m.bool("locked"), admin = m.bool("admin"),
                views = (m["views"] as? JsonArray)?.let(::textes), dashboards = (m["dashboards"] as? JsonArray)?.let(::textes) ?: emptyList(),
                home = m.str("home"), edit = (m["edit"] as? JsonArray)?.let(::textes) ?: emptyList(),
                vehicle = m.bool("vehicle"), updates = m.bool("updates"),
                verrouillee = m.bool("verrouillee"), roleAppaire = m.str("roleAppaire")?.takeIf(work.igor.commun.AppareilsWire.ROLE::matches),
            )
            val tableau = (o["tableau"] as? JsonObject)?.let { t ->
                val vues = (t["views"] as? JsonArray)?.toList() ?: return@let null
                val icones = (t["icons"] as? JsonObject)?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }?.toMap() ?: emptyMap()
                RawBoard(t.str("title") ?: "", vues, icones)
            }
            val etats = (o["etats"] as? JsonArray)?.mapNotNull { e ->
                val x = e as? JsonObject ?: return@mapNotNull null
                val id = x.str("entity_id")?.takeIf(ENTITE::matches) ?: return@mapNotNull null
                EntityState(id, x.str("state") ?: return@mapNotNull null, x["attributes"] as? JsonObject ?: JsonObject(emptyMap()))
            }?.take(MAX_ENTITES) ?: emptyList()
            CopieMaison(me, tableau, etats, (o["lu"] as? JsonPrimitive)?.longOrNull ?: return null)
        }.getOrNull()

        private fun textes(a: JsonArray) = a.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
        private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: false
        private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.intOrNull
    }
}
