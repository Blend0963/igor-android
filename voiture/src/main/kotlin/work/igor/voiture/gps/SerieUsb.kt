package work.igor.voiture.gps

/** Les puces USB-série qu'on trouve dans les récepteurs GPS. */
enum class PuceUsb { CDC, CP210X, CH34X }

/** Ce qui se décide sans toucher à l'USB : quelle puce, quel appareil ressemble à un récepteur, le diviseur de la CH34x. */
object SerieUsb {
    const val VID_CP210X = 0x10C4
    const val VID_CH34X = 0x1A86
    const val VID_UBLOX = 0x1546
    const val VID_PROLIFIC = 0x067B
    /** Les classes USB « communication » et « données CDC ». */
    const val CLASSE_COMM = 2
    const val CLASSE_CDC_DONNEES = 10

    /** Les marques de puces des récepteurs GPS courants : les seules cherchées sans que la personne l'ait demandé. */
    val VENDEURS = setOf(VID_CP210X, VID_CH34X, VID_UBLOX, VID_PROLIFIC)

    /** Les puces récentes de WCH (CH343, CH9102) parlent le CDC standard : leurs interfaces le disent. */
    fun puce(vendeur: Int, classesInterfaces: List<Int> = emptyList()): PuceUsb = when (vendeur) {
        VID_CP210X -> PuceUsb.CP210X
        VID_CH34X -> if (CLASSE_COMM in classesInterfaces) PuceUsb.CDC else PuceUsb.CH34X
        else -> PuceUsb.CDC
    }

    /** Un appareil qui peut être un récepteur GPS : une puce connue, ou une interface série CDC. */
    fun ressembleASerie(vendeur: Int, classeAppareil: Int, classesInterfaces: List<Int>): Boolean =
        vendeur in VENDEURS ||
            classeAppareil == CLASSE_COMM ||
            classesInterfaces.any { it == CLASSE_COMM || it == CLASSE_CDC_DONNEES }

    /** L'appareil à lire : le premier qui n'est pas resté muet à tous les débits (le modem interne d'un autoradio…) ; tous muets, le premier. */
    fun <T> choix(candidats: List<T>, nom: (T) -> String, muets: Set<String>): T? =
        candidats.firstOrNull { nom(it) !in muets } ?: candidats.firstOrNull()

    /**
     * Le mot « diviseur » de la CH341 pour un débit (comme `ch341_get_divisor` de Linux) : le prédiviseur dans les bits
     * bas, 256 − diviseur dans l'octet haut. Null hors de portée.
     */
    fun ch34xDivisor(baud: Int): Int? {
        val clk = 48_000_000L
        fun clkDiv(ps: Int, fact: Int) = 1L shl (12 - 3 * ps - fact)
        fun minRate(ps: Int) = clk / (clkDiv(ps, 1) * 512)
        var fact = 1
        var ps = 3
        while (ps > 0 && baud <= minRate(ps)) ps--
        if (ps == 0 && baud <= minRate(0)) return null
        var cd = clkDiv(ps, fact)
        var div = clk / (cd * baud)
        if (div < 9 || div > 255) { div /= 2; cd *= 2; fact = 0 }
        if (div < 2) return null
        if (16 * clk / (cd * div) - 16L * baud >= 16L * baud - 16 * clk / (cd * (div + 1))) div++
        if (fact == 1 && div % 2 == 0L) { div /= 2; fact = 0 }
        return ((0x100 - div.toInt()) shl 8) or (fact shl 2) or ps
    }
}

/**
 * Les débits essayés, chacun quelques secondes, jusqu'à ce que des phrases arrivent : le dernier qui a marché d'abord,
 * puis 4800 (celui de NMEA), 9600, 38400, 115200, 19200, 57600, en boucle.
 */
class DebitsGps(dernier: Int?) {
    private val ordre = (listOfNotNull(dernier?.takeIf { it in DEBITS }) + DEBITS).distinct()
    private var rang = 0
    val courant: Int get() = ordre[rang]
    fun suivant(): Int { rang = (rang + 1) % ordre.size; return courant }

    companion object {
        val DEBITS = listOf(4800, 9600, 38400, 115200, 19200, 57600)
        /** La clé du dernier débit qui a marché, dans la mémoire des réglages. */
        const val CLE = "gps.usb.debit"
        /** Depuis la mémoire : une valeur qui n'est pas un de nos débits est oubliée. */
        fun lit(garde: String?): DebitsGps = DebitsGps(garde?.trim()?.toIntOrNull())
    }
}
