package work.igor.voiture.obd

object ObdResponseParser {

    /**
     * Les octets de données de la réponse au PID [pid] du mode 01 (ce qui suit « 41 xx »), au plus 8 ; null si
     * l'adaptateur ou la voiture n'a rien donné. La réponse est d'abord découpée en octets, ligne par ligne : « 41 xx »
     * n'est cherché qu'entre deux octets entiers, jamais à cheval sur deux octets (« 04 11 » ne contient pas « 41 10 »).
     */
    fun extractDataBytes(response: String, pid: Int): ByteArray? {
        val upper = response.uppercase()
        val colle = upper.replace(Regex("\\s+"), "")
        if (colle.isBlank() ||
            colle.contains("NODATA") ||
            colle.contains("ERROR") ||
            colle.contains("UNABLE") ||
            colle.contains("?")) return null

        val octets = octets(upper)
        for (i in 0 until octets.size - 1) {
            if (octets[i] == 0x41 && octets[i + 1] == pid) {
                return octets.drop(i + 2).take(8).map { it.toByte() }.toByteArray().takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    private val HEX = Regex("^[0-9A-F]+$")
    private val INDEX_TRAME = Regex("^[0-9A-F]:\\s*")

    /**
     * Les octets d'une réponse, ligne par ligne. Avec des espaces (réglage d'origine de l'ELM327) : chaque mot de deux
     * chiffres est un octet, les autres (en-tête CAN « 7E8 », « SEARCHING... ») sont laissés. Sans espaces : la ligne
     * est coupée par deux depuis son début ; une longueur impaire est un en-tête CAN de trois chiffres, sauté. Le
     * numéro d'une trame (« 0: ») n'est pas un octet.
     */
    internal fun octets(reponse: String): List<Int> = reponse.split('\r', '\n').flatMap { brute ->
        val ligne = INDEX_TRAME.replace(brute.trim().trimStart('>').trim(), "")
        when {
            ligne.isEmpty() -> emptyList()
            ligne.contains(' ') -> ligne.split(Regex("\\s+")).filter { it.length == 2 && HEX.matches(it) }.map { it.toInt(16) }
            !HEX.matches(ligne) -> emptyList()
            else -> (if (ligne.length % 2 == 1) ligne.drop(3) else ligne).chunked(2).filter { it.length == 2 }.map { it.toInt(16) }
        }
    }
}
