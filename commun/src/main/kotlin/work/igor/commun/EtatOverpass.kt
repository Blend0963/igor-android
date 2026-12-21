package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/*
 * « Overpass de la maison » (croquis 157, planche C) : l'état en lecture seule que le site rend par
 * GET /site/app/reglages/overpass (appareil administrateur). Relu champ par champ ; les mots sont
 * ceux de la page du site (public/site/reglages-overpass.js), essayés des deux côtés.
 */

data class Disque(val utiliseGo: Double?, val libreGo: Double?, val totalGo: Double?)
data class PartMaison(val maison: Int, val miroir: Int, val tomtom: Int)

data class EtatOverpass(
    /** null : l'Overpass de la maison n'est pas réglé. */
    val repond: Boolean?,
    val ms: Int?,
    val donneesDu: String?,
    val part: PartMaison?,
    val pays: List<String>,
    val disque: Disque?,
    /** « AAAA-MM-JJTHH:MM » : une base neuve se construit depuis. */
    val constructionDepuis: String?,
)

enum class TonOverpass { NORMAL, OK, KO, ATTENTE, SOURD }
data class LigneOverpass(val libelle: String, val valeur: String, val ton: TonOverpass = TonOverpass.NORMAL)
data class DisqueOverpass(val texte: String, val pct: Int, val reservePct: Int, val manque: Boolean)
data class PresentationOverpass(val lignes: List<LigneOverpass>, val disque: DisqueOverpass?, val note: String?)

object OverpassWire {
    private val json = Json { ignoreUnknownKeys = true }
    private val MOIS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")
    private val PAYS = mapOf(
        "france" to "France", "belgium" to "Belgique", "switzerland" to "Suisse", "germany" to "Allemagne", "spain" to "Espagne",
        "italy" to "Italie", "luxembourg" to "Luxembourg", "monaco" to "Monaco", "andorra" to "Andorre", "netherlands" to "Pays-Bas",
        "portugal" to "Portugal", "united-kingdom" to "Royaume-Uni", "austria" to "Autriche",
    )
    private val DATE = Regex("^[0-9A-Za-z:.\\-]{1,40}$")
    private val DEPUIS = Regex("^(\\d{4}-\\d{2}-\\d{2})T(\\d{2}:\\d{2})$")
    private val JOUR = Regex("^(\\d{4})-(\\d{2})-(\\d{2})")

    private fun nombre(o: JsonObject?, k: String, max: Double): Double? =
        (o?.get(k) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() && it >= 0 && it <= max }

    /** null : réponse illisible ou sans `ok`. */
    fun lire(corps: String): EtatOverpass? {
        val o = runCatching { json.parseToJsonElement(corps) as? JsonObject }.getOrNull() ?: return null
        if ((o["ok"] as? JsonPrimitive)?.booleanOrNull != true) return null
        val p = o["part_maison"] as? JsonObject
        val part = listOf("maison", "miroir", "tomtom").map { nombre(p, it, 1e7) }
            .takeIf { l -> l.all { it != null } }?.let { (m, r, t) -> PartMaison(m!!.roundToInt(), r!!.roundToInt(), t!!.roundToInt()) }
        val pays = (o["pays"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            .map { it.replace(Regex("[^\\p{L}\\p{N} '-]"), "").take(40) }.filter { it.isNotEmpty() }.take(50)
        val d = o["disque"] as? JsonObject
        val disque = Disque(nombre(d, "utilise_go", 1e6), nombre(d, "libre_go", 1e6), nombre(d, "total_go", 1e6))
            .takeIf { it.utiliseGo != null || it.libreGo != null || it.totalGo != null }
        val depuis = ((o["construction"] as? JsonObject)?.get("depuis") as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { DEPUIS.matches(it) }
        return EtatOverpass(
            repond = (o["repond"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull,
            ms = nombre(o, "ms", 600_000.0)?.roundToInt(),
            donneesDu = (o["donnees_du"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { DATE.matches(it) },
            part = part, pays = pays, disque = disque, constructionDepuis = depuis,
        )
    }

    fun nomPays(p: String): String = PAYS[p] ?: p.replace('-', ' ').replaceFirstChar { it.titlecase(Locale.FRENCH) }

    private fun dateCourte(iso: String?): String? {
        val m = JOUR.find(iso ?: return null) ?: return null
        val mois = MOIS.getOrNull(m.groupValues[2].toInt() - 1) ?: return null
        return "${m.groupValues[3].toInt()} $mois ${m.groupValues[1]}"
    }

    fun presente(e: EtatOverpass, aujourdhui: LocalDate): PresentationOverpass {
        val l = mutableListOf<LigneOverpass>()
        var note: String? = null
        when (e.repond) {
            null -> { l += LigneOverpass("État", "Pas réglé", TonOverpass.SOURD); note = "Les recherches passent par les serveurs publics." }
            true -> l += LigneOverpass("État", "Répond" + (e.ms?.let { " · " + String.format(Locale.FRENCH, "%.1f", it / 1000.0) + " s" } ?: ""), TonOverpass.OK)
            false -> { l += LigneOverpass("État", "Ne répond pas", TonOverpass.KO); note = "Les recherches passent par les serveurs publics en attendant." }
        }
        if (e.repond == true) dateCourte(e.donneesDu)?.let { l += LigneOverpass("Données d'OpenStreetMap", "du $it") }
        if (e.pays.isNotEmpty()) l += LigneOverpass("Pays", e.pays.joinToString(", ") { nomPays(it) })
        val k = e.disque
        val disque = if (k?.utiliseGo != null && k.totalGo != null && k.totalGo > 0) {
            val pct = (k.utiliseGo / k.totalGo * 100).coerceIn(0.0, 100.0)
            DisqueOverpass("${k.utiliseGo.roundToInt()} Go sur ${k.totalGo.roundToInt()} Go", pct.roundToInt(),
                minOf(100 - pct, pct).roundToInt(), manque = k.utiliseGo * 2 > k.totalGo)
        } else null
        DEPUIS.find(e.constructionDepuis ?: "")?.let { m ->
            val (jour, heure) = m.destructured
            l += LigneOverpass("Construction en cours",
                if (jour == aujourdhui.toString()) "commencée à $heure" else "commencée le ${dateCourte(jour)} à $heure", TonOverpass.ATTENTE)
        }
        val p = e.part
        if (p != null && e.repond != null) {
            val total = p.maison + p.miroir + p.tomtom
            l += LigneOverpass("Recherches servies par la maison",
                if (total > 0) "${(p.maison * 100.0 / total).roundToInt()} % (7 jours)" else "aucune recherche ces 7 jours")
        }
        return PresentationOverpass(l, disque, note)
    }
}
