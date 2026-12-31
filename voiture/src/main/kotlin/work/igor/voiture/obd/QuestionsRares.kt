package work.igor.voiture.obd

import java.io.IOException
import work.igor.commun.voiture.CodeVu
import work.igor.commun.voiture.ReleveVoiture
import work.igor.voiture.Defauts
import work.igor.voiture.Memoire

/** Les codes d'un relevé des défauts qui n'étaient pas dans le précédent. */
object CodesApparus {
    /** La forme gardée d'un relevé : « voyant|codes|en attente ». */
    fun empreinte(d: Defauts): String = "${d.voyant}|${d.codes.joinToString(",") { it.code }}|${d.enAttente.joinToString(",") { it.code }}"

    /** [avant] : l'[empreinte] du relevé précédent ; null (première lecture de l'application) : rien n'est apparu, ces codes sont peut-être anciens. */
    fun depuis(avant: String?, d: Defauts): List<CodeVu> {
        val connus = avant?.split('|')?.drop(1)?.flatMap { it.split(',') }?.toSet() ?: return emptyList()
        return (d.codes.map { it to false } + d.enAttente.map { it to true }).distinctBy { it.first.code }
            .filter { it.first.code !in connus }.map { (c, attente) -> CodeVu(d.a, c.code, c.description, attente) }
    }
}

/**
 * Ce qu'une voiture ne sait pas toujours dire, demandé le moins possible : la trame figée d'un code (mode 02) et le numéro
 * de série (mode 09). Vit avec le processus ; trois refus à la suite, et la trame n'est plus demandée. Chaque question passe entre deux lectures de la
 * boucle ([Elm327] les met en file) et ne retient jamais la ligne plus de [DELAI_MS].
 */
class QuestionsRares(private val memoire: Memoire) {
    /** Refus à la suite ; un seul peut être passager (liaison coupée, code encore sans trame). */
    @Volatile private var refusFigee = 0
    @Volatile private var serieDemandee = false

    /** Les mesures gardées par le calculateur à l'instant du [code] ; vide : il n'en a pas, ou elles sont d'un autre code. */
    suspend fun figee(elm: Elm327, code: String): Map<String, Double> {
        if (refusFigee >= ESSAIS_MAX) return emptyMap()
        return try {
            // Le calculateur ne garde souvent qu'une trame : 02 02 dit de quel code elle est.
            val de = octets(elm, 0x02)
            if (de == null || de.size < 2) { refusFigee++; return emptyMap() }
            refusFigee = 0
            if (DtcParser.decode(de[0], de[1]) != code) return emptyMap()
            buildMap {
                for (pid in FIGEES) {
                    val b = octets(elm, pid) ?: continue
                    val v = runCatching { PidRegistry.getOrUnknown(pid).formula(b.map { it.toByte() }.toByteArray()) }.getOrNull()?.takeIf { it.isFinite() } ?: continue
                    put("%02X".format(pid), Math.round(v * 10) / 10.0)
                }
            }
        } catch (_: IOException) { refusFigee++; emptyMap() }
    }

    /** Les octets de « 42 pid 00 … » ; null : pas de réponse, ou négative. */
    private suspend fun octets(elm: Elm327, pid: Int): List<Int>? {
        val o = ObdResponseParser.octets(elm.commande("02%02X00".format(pid), DELAI_MS).uppercase())
        val i = (0..o.size - 4).firstOrNull { o[it] == 0x42 && o[it + 1] == pid && o[it + 2] == 0 } ?: return null
        return o.drop(i + 3).take(4)
    }

    /** Le numéro de série déjà lu ; null : pas encore, ou la voiture ne le donne pas. */
    val serie: String? get() = memoire.lit(CLE_SERIE)?.takeIf(ReleveVoiture.SERIE::matches)

    /** Le demande une fois par démarrage, trois démarrages au plus. */
    suspend fun litSerie(elm: Elm327) {
        if (serieDemandee || serie != null) return
        serieDemandee = true
        val essais = memoire.lit(CLE_ESSAIS)?.toIntOrNull() ?: 0
        if (essais >= ESSAIS_MAX) return
        memoire.ecrit(CLE_ESSAIS, "${essais + 1}")
        try { decodeSerie(elm.commande("0902", DELAI_MS, discrete = true))?.let { memoire.ecrit(CLE_SERIE, it) } } catch (_: IOException) { }
    }

    /** Une autre voiture (« Rescanner »), ou l'appareil oublié. */
    fun oublie() { memoire.ecrit(CLE_SERIE, null); memoire.ecrit(CLE_ESSAIS, null); serieDemandee = false; refusFigee = 0 }

    companion object {
        /** Régime, vitesse, charge, collecteur, débit d'air, eau. */
        val FIGEES = listOf(0x0C, 0x0D, 0x04, 0x0B, 0x10, 0x05)
        const val DELAI_MS = 1_000L
        const val ESSAIS_MAX = 3
        const val CLE_SERIE = "obd.serie"
        const val CLE_ESSAIS = "obd.serie.essais"

        /** KWP : plusieurs lignes « 49 02 rang … » ; CAN : un message en plusieurs trames, « 49 02 01 … ». */
        fun decodeSerie(reponse: String): String? =
            DtcParser.messages(reponse).filter { it.size > 3 && it[0] == 0x49 && it[1] == 0x02 }.sortedBy { it[2] }
                .flatMap { it.drop(3) }.filter { it in 0x21..0x7E }.map { it.toChar() }.joinToString("").takeIf(ReleveVoiture.SERIE::matches)
    }
}
