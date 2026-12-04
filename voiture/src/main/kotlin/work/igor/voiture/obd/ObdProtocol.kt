package work.igor.voiture.obd

/** Les numéros de protocole de l'ELM327 (AT SP n). La Peugeot 407 existe en CAN et en KWP : AUTO couvre les deux. */
enum class ObdProtocol(val code: String, val label: String) {
    AUTO("0", "Automatique (recommandé)"),
    ISO_15765_CAN_11_500("6", "ISO 15765-4 CAN 11 bits 500 kbit/s"),
    ISO_15765_CAN_29_500("7", "ISO 15765-4 CAN 29 bits 500 kbit/s"),
    ISO_15765_CAN_11_250("8", "ISO 15765-4 CAN 11 bits 250 kbit/s"),
    ISO_14230_KWP_FAST("5", "ISO 14230-4 KWP2000 (init rapide)"),
    ISO_14230_KWP_5BAUD("4", "ISO 14230-4 KWP2000 (init 5 bauds)"),
    ISO_9141_2("3", "ISO 9141-2");

    /** CAN (ISO 15765) : les défauts y portent un octet de compte, pas en KWP2000 ni en ISO 9141. */
    val estCan: Boolean get() = code in setOf("6", "7", "8", "9")

    companion object {
        /** Lit une réponse à `AT DPN` comme « A6 » (CAN trouvé tout seul) ou « 5 ». */
        fun fromDpn(response: String): ObdProtocol? {
            val code = response.trim().uppercase().removePrefix("A").take(1)
            return entries.firstOrNull { it != AUTO && it.code == code }
        }
    }
}
