package work.igor.commun.maquette

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/*
 * « Placer » (croquis 208) : les règles seules, les mêmes qu'au mur. Rien ici ne dessine ni n'enregistre : on part d'un plan, on
 * en obtient un autre ; annuler, c'est garder le premier.
 */

/** Ce qui se pose sur la maquette, tel que le site le nomme (`GET /site/app/toile/plan/appareils`). */
data class Placable(val id: String, val nom: String)

object Placer {
    /** D'où l'on regarde pour placer : presque d'en haut, sans tourner. */
    val ANGLE = Angle(0f, 1.32f)
    const val AU_PLAFOND = 165f; const val POSEE = 90f; const val AU_SOL = 20f
    val HAUTEURS = listOf("Au plafond" to AU_PLAFOND, "Posée" to POSEE, "Au sol" to AU_SOL)
    /** De combien la pastille tenue passe au-dessus du doigt, et le chemin qu'il lui faut pour y monter (points du croquis). */
    const val LEVEE = 84f; const val MONTEE = 60f
    private const val DEHORS = 130f
    const val APPAREILS = SuitePlan.CHEMIN + "/appareils"

    /** Où arrive ce qu'on tient ; [dehors] : lâché là, il retourne au bac. */
    data class Pose(val place: Place3, val dehors: Boolean)

    fun hauteurDeDepart(id: String): Float = when (id.substringBefore('.')) { "light" -> AU_PLAFOND; "vacuum" -> AU_SOL; else -> POSEE }

    /** La place tenue en ([x], [y]) : dans les murs ; trop loin d'eux, elle est dehors. */
    fun pose(p: PlanMaison, x: Float, y: Float, z: Float): Pose {
        val c = p.cadre; val px = x.coerceIn(c.x0 + 24, c.x1 - 23); val py = y.coerceIn(c.y0 + 18, c.y1 - 22)
        return Pose(Place3(px, py, z), hypot(px - x, py - y) > DEHORS)
    }

    /** L'endroit du plan, par son nom ; vide : le plan ne le nomme pas. */
    fun piece(p: PlanMaison, x: Float, y: Float): String = p.pieces.firstOrNull { (_, r) -> x > r.x0 && x < r.x1 && y > r.y0 && y < r.y1 }?.first ?: ""

    private fun boites(p: PlanMaison, m: Int) = p.groupes[m].let { p.meubles.subList(it.de, it.de + it.nombre) }
    /** Le tour d'un meuble, toutes ses boîtes comprises. */
    fun tour(p: PlanMaison, m: Int): Rectangle = boites(p, m).let { l -> Rectangle(l.minOf { it.x0 }, l.minOf { it.y0 }, l.maxOf { it.x1 }, l.maxOf { it.y1 }) }

    /** Le meuble sous le doigt, ou null ; [sol] : le point du plan que le doigt montre à une hauteur donnée. Un meuble fixe ne se prend pas. */
    fun meubleSous(p: PlanMaison, sol: (Float) -> Pair<Float, Float>?): Int? = p.groupes.indices.lastOrNull { i ->
        if (p.groupes[i].fixe) return@lastOrNull false
        val r = tour(p, i); val h = boites(p, i).maxOf { it.h }
        listOf(0f, h / 2, h).any { z -> sol(z)?.let { (x, y) -> x > r.x0 - 8 && x < r.x1 + 8 && y > r.y0 - 8 && y < r.y1 + 8 } == true }
    }

    private fun change(p: PlanMaison, m: Int, f: (Boite) -> Boite): PlanMaison = p.groupes[m].let { g -> p.copy(meubles = p.meubles.mapIndexed { i, b -> if (i in g.de until g.de + g.nombre) f(b) else b }) }

    /** Le meuble [m] glissé de ([dx], [dy]) : il s'arrête aux murs. */
    fun glisse(p: PlanMaison, m: Int, dx: Float, dy: Float): PlanMaison {
        val r = tour(p, m); val c = p.cadre
        val x = max(c.x0 + 48 - r.x0, min(c.x1 - 47 - r.x1, dx)); val y = max(c.y0 + 48 - r.y0, min(c.y1 - 48 - r.y1, dy))
        return change(p, m) { it.copy(x0 = it.x0 + x, x1 = it.x1 + x, y0 = it.y0 + y, y1 = it.y1 + y) }
    }

    /** Le meuble [m] tourné d'un quart de tour sur place, puis remis entre les murs. */
    fun tourne(p: PlanMaison, m: Int): PlanMaison {
        val r = tour(p, m); val cx = (r.x0 + r.x1) / 2; val cy = (r.y0 + r.y1) / 2
        return glisse(change(p, m) { it.copy(x0 = cx - (it.y1 - cy), x1 = cx - (it.y0 - cy), y0 = cy + (it.x0 - cx), y1 = cy + (it.x1 - cx)) }, m, 0f, 0f)
    }

    private fun rond(v: Float): Double = Math.round(v * 10.0) / 10.0
    /** Le plan tel que le site le gardera (au dixième) : relu ensuite, il est le même, et rien n'est refait. */
    fun arrondi(p: PlanMaison): PlanMaison {
        fun r(v: Float) = rond(v).toFloat()
        val fixes = p.groupes.filter { it.fixe }.flatMap { it.de until it.de + it.nombre }.toSet()
        return p.copy(meubles = p.meubles.mapIndexed { i, b -> if (i in fixes) b else b.copy(x0 = r(b.x0), y0 = r(b.y0), x1 = r(b.x1), y1 = r(b.y1)) }, places = p.places.mapValues { (_, v) -> Place3(r(v.x), r(v.y), r(v.z)) })
    }

    /** Ce que « Terminé » envoie (`PUT` [SuitePlan.CHEMIN]) : la révision lue, les places, et les meubles boîte par boîte. */
    fun corps(p: PlanMaison, rev: String): String {
        fun n(v: Float) = JsonPrimitive(rond(v))
        return JsonObject(mapOf(
            "rev" to JsonPrimitive(rev),
            "emplacements" to JsonObject(p.places.mapValues { (_, v) -> JsonObject(mapOf("x" to n(v.x), "y" to n(v.y), "z" to n(v.z))) }),
            "meubles" to JsonArray(p.groupes.indices.map { i -> JsonArray(boites(p, i).map { b -> JsonArray(listOf(n(b.x0), n(b.y0), n(b.x1), n(b.y1))) }) }),
        )).toString()
    }

    /** La nouvelle révision, quand le site a enregistré. */
    fun revision(statut: Int, corps: String): String? =
        if (statut != 200) null else runCatching { ((Json.parseToJsonElement(corps) as JsonObject)["rev"] as? JsonPrimitive)?.takeIf { it.isString && it !is JsonNull }?.content }.getOrNull()

    /** Ce qu'on dit quand le site a refusé (0 : il n'a pas répondu). */
    fun refus(statut: Int): String = when (statut) {
        403 -> "Réservé au propriétaire d'Igor."
        409 -> "Le plan a changé : annulez, puis recommencez."
        else -> "Pas enregistré. Réessayez."
    }

    /** La liste du site ; null : illisible. Ce qui n'a pas sa place sur un plan est passé. */
    fun lisAppareils(corps: String): List<Placable>? = runCatching {
        ((Json.parseToJsonElement(corps) as JsonObject)["appareils"] as JsonArray).mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            fun t(c: String) = (o[c] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
            Placable(t("entite"), t("nom").take(60)).takeIf { PlanMaison.sePlace(it.id) && it.nom.isNotEmpty() }
        }.distinctBy { it.id }.take(400)
    }.getOrNull()
}
