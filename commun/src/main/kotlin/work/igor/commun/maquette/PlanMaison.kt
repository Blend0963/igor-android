package work.igor.commun.maquette

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

/*
 * Le plan de la maison, tel que le site le donne (`GET /toile/plan`, croquis 193) : le même que la maquette du mur. Il décrit
 * un logement : il n'est JAMAIS dans ce dépôt ; les essais ont une maison inventée. Relu strictement (comme le site) :
 * une forme inattendue, un point hors du cadre, et il n'y a pas de plan : les pages montrent leurs tuiles.
 */

/** Une boîte : un rectangle au sol, posée de [b] à [h], sa [teinte] ; [genre] : sa matière (voir [Geometrie]). */
data class Boite(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val b: Float, val h: Float, val teinte: Float, val genre: Int = Geometrie.MEUBLE)

data class Rectangle(val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
    fun contient(o: Rectangle) = o.x0 >= x0 && o.y0 >= y0 && o.x1 <= x1 && o.y1 <= y1
    fun contient(x: Float, y: Float) = x in x0..x1 && y in y0..y1
}

/** La place d'un appareil sur le plan. */
data class Place3(val x: Float, val y: Float, val z: Float)

/** Un meuble du plan : ses boîtes sont [de] à [de] + [nombre] dans [PlanMaison.meubles]. [fixe] : la cuisine, la salle de bain ; il ne bouge pas. */
data class Meuble(val nom: String, val fixe: Boolean, val de: Int, val nombre: Int)

data class PlanMaison(
    val cadre: Rectangle, val hauteur: Float, val murs: List<Rectangle>, val ombres: List<Rectangle> = emptyList(), val fenetre: Rectangle? = null,
    val plante: Pair<Float, Float>? = null, val meubles: List<Boite> = emptyList(), val places: Map<String, Place3> = emptyMap(),
    val groupes: List<Meuble> = emptyList(), val pieces: List<Pair<String, Rectangle>> = emptyList(),
) {
    companion object {
        const val VOIX = "igor.voix"
        /** La plus grande réponse acceptée. */
        const val TAILLE_MAX = 256 * 1024
        private val ENTITE = Regex("^(?:(?:light|switch|fan|cover|media_player|climate|humidifier|vacuum)\\.[a-z0-9_]+|igor\\.voix)$")

        fun sePlace(id: String) = id.length <= 120 && ENTITE.matches(id)

        /** La réponse du site : [plan] null : il n'y en a pas. [Lecture] null : la réponse n'en est pas une. */
        data class Lecture(val plan: PlanMaison?, val rev: String, val modifiable: Boolean = false)

        fun lis(texte: String): Lecture? {
            if (texte.length > TAILLE_MAX) return null
            val o = runCatching { Json.parseToJsonElement(texte) as? JsonObject }.getOrNull() ?: return null
            val p = o["plan"] ?: return null
            if (p is JsonNull) return Lecture(null, "")
            return Lecture(runCatching { plan(p as JsonObject) }.getOrNull() ?: return null, (o["rev"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(64) ?: "",
                (o["modifiable"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true)
        }

        private fun nombre(e: JsonElement?, min: Float, max: Float): Float =
            ((e as? JsonPrimitive)?.takeIf { !it.isString }?.floatOrNull ?: error("nombre")).also { require(it.isFinite() && it in min..max) }
        private fun nom(e: JsonElement?): String = (e as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.take(40) ?: ""
        private fun rect(e: JsonElement): Rectangle {
            val a = e as JsonArray; require(a.size == 4)
            val (x0, y0, x1, y1) = a.map { nombre(it, -50f, 4000f) }
            require(x1 > x0 && y1 > y0)
            return Rectangle(x0, y0, x1, y1)
        }
        private fun liste(o: JsonObject, cle: String, max: Int): List<JsonElement> = (o[cle]?.let { it as JsonArray } ?: JsonArray(emptyList())).also { require(it.size <= max) }

        private fun plan(o: JsonObject): PlanMaison {
            require((o["v"] as? JsonPrimitive)?.intOrNull == 1)
            val cadre = rect(o.getValue("cadre"))
            require(cadre.x1 - cadre.x0 in 300f..1800f && cadre.y1 - cadre.y0 in 300f..1800f)
            val murs = liste(o, "murs", 80).map(::rect); val ombres = liste(o, "ombres", 20).map(::rect)
            val fenetre = o["fenetre"]?.let(::rect)
            require(fenetre == null || fenetre.x0 == cadre.x0 || fenetre.y0 == cadre.y0 || fenetre.x1 == cadre.x1 || fenetre.y1 == cadre.y1)
            val groupes = ArrayList<Meuble>()
            val meubles = liste(o, "meubles", 60).flatMap { m ->
                val b = (m as JsonObject).getValue("boites") as JsonArray; require(b.size in 1..20)
                groupes += Meuble(nom(m["nom"]), (m["fixe"] as? JsonPrimitive)?.booleanOrNull == true, groupes.sumOf { it.nombre }, b.size)
                b.map { x ->
                    val a = x as JsonArray; require(a.size == 7)
                    val r = rect(JsonArray(a.take(4)))
                    Boite(r.x0, r.y0, r.x1, r.y1, nombre(a[4], 0f, 400f), nombre(a[5], 0f, 400f), nombre(a[6], 0.1f, 3f)).also { require(it.h > it.b) }
                }
            }
            val plante = o["plante"]?.let { val a = it as JsonArray; require(a.size == 2); nombre(a[0], -50f, 4000f) to nombre(a[1], -50f, 4000f) }
            val places = (o["emplacements"]?.let { it as JsonObject } ?: JsonObject(emptyMap())).also { require(it.size <= 120) }.map { (id, v) ->
                require(ENTITE.matches(id) && id.length <= 120)
                val e = v as JsonObject
                id to Place3(nombre(e["x"], -50f, 4000f), nombre(e["y"], -50f, 4000f), nombre(e["z"], 0f, 400f))
            }.toMap()
            val pieces = liste(o, "pieces", 30).map { val p = it as JsonObject; nom(p["nom"]) to rect(p.getValue("boite")) }
            require((murs + ombres + listOfNotNull(fenetre) + meubles.map { Rectangle(it.x0, it.y0, it.x1, it.y1) }).all(cadre::contient))
            require(plante == null || cadre.contient(plante.first, plante.second))
            require(places.values.all { cadre.contient(it.x, it.y) })
            return PlanMaison(cadre, nombre(o["hauteur"], 40f, 300f), murs, ombres, fenetre, plante, meubles, places, groupes, pieces)
        }
    }
}
