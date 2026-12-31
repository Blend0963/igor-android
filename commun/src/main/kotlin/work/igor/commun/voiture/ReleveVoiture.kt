package work.igor.commun.voiture

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Un code apparu pendant le trajet ; [figee] : les mesures que le calculateur a gardées à cet instant (mode 02), si la voiture les donne. */
data class CodeVu(val a: Long, val code: String, val description: String, val attente: Boolean, val figee: Map<String, Double> = emptyMap())

/**
 * Le relevé d'un trajet (croquis 245 ; conception `2026-12-31-voiture-et-garage.md` dans l'atelier) : une ligne par
 * seconde, une colonne par mesure (son numéro OBD en hexadécimal, « 100 » pour la tension), null où rien n'a été lu.
 * L'autoradio l'écrit, le site le garde, le téléphone le lit. Ni position, ni lieu.
 */
data class ReleveVoiture(
    /** L'identifiant du trajet : son départ, en ms. */
    val id: Long, val debut: Long, val n: Int, val colonnes: Map<String, List<Double?>>,
    val codes: List<CodeVu> = emptyList(), val serie: String? = null,
) {
    fun json(): String = buildString {
        append("{\"v\":1,\"id\":$id,\"debut\":$debut,\"pas\":$PAS_MS,\"n\":$n,\"col\":{")
        colonnes.entries.forEachIndexed { i, (pid, valeurs) ->
            val k = facteur(pid)
            if (i > 0) append(',')
            append("\"$pid\":{\"k\":$k,\"d\":[")
            var avant = 0L
            valeurs.forEachIndexed { j, v ->
                if (j > 0) append(',')
                if (v == null || !v.isFinite()) append("null") else { val x = Math.round(v * k); append(x - avant); avant = x }
            }
            append("]}")
        }
        append("},\"codes\":[")
        codes.take(CODES_MAX).forEachIndexed { i, c ->
            if (i > 0) append(',')
            append("{\"a\":${c.a},\"code\":\"${c.code}\",\"description\":${JsonPrimitive(c.description.take(200))},\"attente\":${c.attente}")
            if (c.figee.isNotEmpty()) append(c.figee.entries.joinToString(",", ",\"figee\":{", "}") { "\"${it.key}\":${it.value}" })
            append('}')
        }
        append(']')
        serie?.let { append(",\"serie\":\"$it\"") }
        append('}')
    }

    /** Compressé, en base64 : ce qui voyage. */
    fun gz(): String {
        val o = ByteArrayOutputStream()
        GZIPOutputStream(o).use { it.write(json().encodeToByteArray()) }
        return Base64.getEncoder().encodeToString(o.toByteArray())
    }

    /** Les lignes à [autourMs] près de l'instant [a]. */
    fun tranche(a: Long, autourMs: Long): ReleveVoiture {
        val i0 = Math.floorDiv(a - autourMs - debut, PAS_MS).coerceIn(0, n.toLong()).toInt()
        val i1 = (Math.floorDiv(a + autourMs - debut, PAS_MS) + 1).coerceIn(i0.toLong(), n.toLong()).toInt()
        return copy(debut = debut + i0 * PAS_MS, n = i1 - i0, colonnes = colonnes.mapValues { it.value.subList(i0, i1) })
    }

    companion object {
        const val PAS_MS = 1_000L
        const val LIGNES_MAX = 43_200
        const val COLONNES_MAX = 16
        const val CODES_MAX = 40
        const val OUVERT_MAX = 6 * 1024 * 1024
        private val PID = Regex("^[0-9A-F]{2,4}$")
        private val CODE = Regex("^[PCBU][0-9A-F]{4}$")
        val SERIE = Regex("^[A-HJ-NPR-Z0-9]{17}$")

        /** Les dixièmes comptent pour la tension et le débit d'air. */
        fun facteur(pid: String): Int = if (pid == "100" || pid == "10") 10 else 1

        fun lit(gz: String): ReleveVoiture? = runCatching {
            val o = ByteArrayOutputStream()
            GZIPInputStream(ByteArrayInputStream(Base64.getDecoder().decode(gz))).use { e ->
                val b = ByteArray(16 * 1024)
                while (true) { val l = e.read(b); if (l < 0) break; o.write(b, 0, l); if (o.size() > OUVERT_MAX) return null }
            }
            litJson(o.toByteArray().decodeToString())
        }.getOrNull()

        fun litJson(s: String): ReleveVoiture? = runCatching {
            val o = Json.parseToJsonElement(s) as? JsonObject ?: return null
            if (o.long("v") != 1L || o.long("pas") != PAS_MS) return null
            val id = o.long("id")?.takeIf { it > 0 } ?: return null
            val debut = o.long("debut")?.takeIf { it > 0 } ?: return null
            val n = o.long("n")?.takeIf { it in 1..LIGNES_MAX }?.toInt() ?: return null
            val col = (o["col"] as? JsonObject)?.takeIf { it.size <= COLONNES_MAX } ?: return null
            val colonnes = col.entries.associate { (pid, c) ->
                if (!PID.matches(pid)) return null
                val k = (c as? JsonObject)?.long("k")?.takeIf { it in 1..1000 } ?: return null
                val d = (c["d"] as? JsonArray)?.takeIf { it.size == n } ?: return null
                var x = 0L
                pid to d.map { e -> if (e is JsonNull) null else { x += nombre(e)?.toLong() ?: return null; x.toDouble() / k } }
            }
            val codes = (o["codes"] as? JsonArray).orEmpty().take(CODES_MAX).map { e -> code(e) ?: return null }
            ReleveVoiture(id, debut, n, colonnes, codes, (o["serie"] as? JsonPrimitive)?.content?.takeIf(SERIE::matches))
        }.getOrNull()

        /** Un code tel que le site le rend aussi (`/voiture/sante`) ; null : illisible. */
        fun code(e: JsonElement): CodeVu? {
            val o = e as? JsonObject ?: return null
            val code = (o["code"] as? JsonPrimitive)?.content?.takeIf(CODE::matches) ?: return null
            return CodeVu(
                o.long("a") ?: return null, code, (o["description"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty().take(200),
                (o["attente"] as? JsonPrimitive)?.booleanOrNull == true,
                (o["figee"] as? JsonObject)?.entries?.mapNotNull { (p, v) -> nombre(v)?.takeIf { PID.matches(p) }?.let { p to it } }?.toMap().orEmpty(),
            )
        }

        private fun nombre(e: JsonElement?): Double? = (e as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
        private fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
    }
}
