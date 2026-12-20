package work.igor.commun.bourse

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/*
 * Le portefeuille de la Bourse (croquis 145 E, site 0.98.0) : pour chaque valeur détenue, des parts et un prix unitaire.
 * `GET /site/app/bourse/portefeuille` et `PUT … {lignes}` rendent `{portefeuille}`, calculé par le site (investi, valeur,
 * plus-value) ; réservé au propriétaire d'Igor (403 sinon). Données privées : jamais au mur, ni dans un journal.
 */

data class LignePortefeuille(val valeur: String, val parts: Double, val prixUnitaire: Double)

data class LigneCalculee(
    val valeur: String, val parts: Double, val prixUnitaire: Double, val investi: Double,
    val valeurActuelle: Double?, val plusValue: Double?, val plusValuePct: Double?, val jourPct: Double?, val devise: String?,
)

data class TotalPortefeuille(val investi: Double, val valeur: Double, val plusValue: Double, val plusValuePct: Double, val jourPct: Double?)

/** [manquantes] : les lignes hors du total (sans cours, ou dans une autre devise) : « sans 1 valeur ». */
data class Portefeuille(val lignes: List<LigneCalculee>, val total: TotalPortefeuille?, val manquantes: Int, val devise: String) {
    fun ligne(valeur: String): LigneCalculee? = lignes.firstOrNull { it.valeur == valeur }
}

object LecturePortefeuille {
    const val PARTS_MAX = 1e9
    const val PRIX_MAX = 1e7

    private fun nombre(e: JsonElement?): Double? = (e as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    private fun texte(e: JsonElement?, max: Int): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?.replace(Regex("[\\u0000-\\u001f\\u007f]"), "")?.trim()?.take(max)

    fun portefeuille(corps: String): Portefeuille? {
        val racine = try { Json.parseToJsonElement(corps) as? JsonObject } catch (_: Exception) { null } ?: return null
        val o = racine["portefeuille"] as? JsonObject ?: return null
        val lignes = ((o["lignes"] as? JsonArray) ?: JsonArray(emptyList())).mapNotNull { e ->
            val l = e as? JsonObject ?: return@mapNotNull null
            LigneCalculee(
                texte(l["valeur"], 40)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null,
                nombre(l["parts"])?.takeIf { it > 0 } ?: return@mapNotNull null,
                nombre(l["prixUnitaire"])?.takeIf { it > 0 } ?: return@mapNotNull null,
                nombre(l["investi"]) ?: return@mapNotNull null,
                nombre(l["valeurActuelle"]), nombre(l["plusValue"]), nombre(l["plusValuePct"]), nombre(l["jourPct"]), texte(l["devise"], 8),
            )
        }.take(LectureBourse.FAVORIS_MAX)
        val total = (o["total"] as? JsonObject)?.let { t ->
            val v = listOf("investi", "valeur", "plusValue", "plusValuePct").map { nombre(t[it]) ?: return@let null }
            TotalPortefeuille(v[0], v[1], v[2], v[3], nombre(t["jourPct"]))
        }
        val manquantes = (o["manquantes"] as? JsonPrimitive)?.intOrNull?.coerceIn(0, LectureBourse.FAVORIS_MAX) ?: 0
        return Portefeuille(lignes, total, manquantes, texte(o["devise"], 8)?.ifEmpty { null } ?: "EUR")
    }

    /** Vrai si la ligne peut partir (les mêmes bornes que le site). */
    fun valide(l: LignePortefeuille): Boolean =
        l.valeur.isNotBlank() && l.valeur.length <= 40 && l.parts.isFinite() && l.parts > 0 && l.parts <= PARTS_MAX &&
            l.prixUnitaire.isFinite() && l.prixUnitaire > 0 && l.prixUnitaire <= PRIX_MAX

    fun corps(lignes: List<LignePortefeuille>): String = JsonObject(mapOf("lignes" to JsonArray(lignes.map {
        JsonObject(mapOf("valeur" to JsonPrimitive(it.valeur), "parts" to JsonPrimitive(it.parts), "prixUnitaire" to JsonPrimitive(it.prixUnitaire)))
    }))).toString()
}
