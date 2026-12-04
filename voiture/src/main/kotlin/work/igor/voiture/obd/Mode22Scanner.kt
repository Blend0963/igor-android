package work.igor.voiture.obd

import work.igor.voiture.Memoire

/**
 * Le balayage du mode 22 (diagnostic étendu, propre au constructeur). PID de deux octets : demande « 22 XX YY »,
 * réponse « 62 XX YY données… », refus « 7F 22 XX ». Porté du `Mode22Scanner` d'obd2mqtt.
 *
 * Sauté tant que [Mode22Registry] est vide (rien d'identifié sur la voiture) : il ne sert alors qu'à la recherche,
 * avec `force`.
 */
class Mode22Scanner(
    private val elm: Elm327,
    private val memoire: Memoire,
    private val progres: suspend (fait: Int, total: Int) -> Unit = { _, _ -> },
) {
    // 0xF400-0xF4FF : la plage étendue SAE J2190. Elle recopie le mode 01 sur les voitures essayées ; les données
    // propres au constructeur demandent de viser d'autres calculateurs (ATSH), ce qui n'est pas fait.
    private val plages = listOf(0xF400..0xF4FF)

    /** Ce qui a répondu (PID → octets bruts) : le cache, sinon rien tant que le registre est vide, sauf si [force]. */
    suspend fun mesures(force: Boolean = false): Map<Int, ByteArray> {
        if (!force) {
            val garde = lit(memoire.lit(CLE))
            if (garde.isNotEmpty() || Mode22Registry.definitions.isEmpty()) return garde
        }
        val trouve = mutableMapOf<Int, ByteArray>()
        val pids = plages.flatMap { it.toList() }
        pids.forEachIndexed { rang, pid ->
            progres(rang + 1, pids.size)
            extrait(elm.commande("22" + pid.toString(16).padStart(4, '0').uppercase()), pid)?.let { trouve[pid] = it }
        }
        memoire.ecrit(CLE, trouve.entries.joinToString(",") { (pid, octets) ->
            "${pid.toString(16).padStart(4, '0').uppercase()}:${octets.joinToString("") { "%02X".format(it) }}"
        }.ifEmpty { null })
        return trouve
    }

    companion object {
        const val CLE = "obd.mode22"

        // Forme : « XXYY:AABBCC,XXYY:AABB,… » — le PID en hexadécimal, puis ses octets
        private fun lit(brut: String?): Map<Int, ByteArray> =
            if (brut.isNullOrBlank()) emptyMap()
            else brut.split(",").mapNotNull { entree ->
                val parts = entree.split(":")
                if (parts.size != 2) return@mapNotNull null
                val pid = parts[0].toIntOrNull(16) ?: return@mapNotNull null
                pid to parts[1].chunked(2).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
            }.toMap()

        /** Les octets de données d'une réponse au mode 22, null si le calculateur n'a pas répondu ce PID. */
        fun extrait(reponse: String, pid: Int): ByteArray? {
            val net = reponse.uppercase().replace(Regex("[\\s\\r\\n]+"), "")
            if (net.isBlank() || net.contains("NODATA") || net.contains("ERROR") || net.contains("UNABLE")) return null
            val marque = "62${pid.toString(16).padStart(4, '0').uppercase()}"
            val rang = net.indexOf(marque)
            if (rang == -1) return null
            return net.substring(rang + marque.length).chunked(2).take(8)
                .mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray().takeIf { it.isNotEmpty() }
        }
    }
}
