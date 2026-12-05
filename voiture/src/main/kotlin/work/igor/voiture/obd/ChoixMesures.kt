package work.igor.voiture.obd

import work.igor.voiture.Memoire

/**
 * Les mesures que la voiture connaît (le cache du balayage) et celles qu'on lit vite ou lentement, gardées dans la
 * [Memoire] en hexadécimal séparé par des virgules, comme dans obd2mqtt. Tant que le choix n'a pas été touché,
 * tout ce qui n'est pas rapide est lu lentement (« toutes les données »).
 */
object ChoixMesures {
    const val CLE_CONNUES = "obd.mesures"
    const val CLE_RAPIDES = "obd.rapides"
    const val CLE_LENTES = "obd.lentes"

    /** Au plus tant de mesures rapides : au-delà, la cadence s'effondre sur une ligne K. */
    const val RAPIDES_MAX = 10

    val RAPIDES_PAR_DEFAUT: Set<Int> = setOf(0x0C, 0x0D, 0x04, 0x11, 0x05, 0x0B, 0x10, PidRegistry.ADAPTER_VOLTAGE)

    fun connues(m: Memoire): Set<Int> = lit(m.lit(CLE_CONNUES))
    fun gardeConnues(m: Memoire, pids: Set<Int>) = m.ecrit(CLE_CONNUES, ecrit(pids))
    fun oublieConnues(m: Memoire) = m.ecrit(CLE_CONNUES, null)

    fun rapides(m: Memoire): Set<Int> = m.lit(CLE_RAPIDES)?.let(::lit) ?: RAPIDES_PAR_DEFAUT
    fun lentes(m: Memoire): Set<Int> = m.lit(CLE_LENTES)?.let(::lit) ?: (connues(m) - rapides(m))
    fun garde(m: Memoire, rapides: Set<Int>, lentes: Set<Int>) {
        m.ecrit(CLE_RAPIDES, ecrit(rapides))
        m.ecrit(CLE_LENTES, ecrit(lentes - rapides))
    }

    /** Ce que le lecteur doit lire : le choix, réduit à ce que la voiture connaît (rapides, puis lentes). */
    fun aLire(m: Memoire): Pair<List<Int>, List<Int>> {
        val connues = connues(m)
        val rapides = rapides(m).filter { it in connues }.take(RAPIDES_MAX)
        return rapides to lentes(m).filter { it in connues && it !in rapides }
    }

    /** Les PID d'état gardés par d'anciennes versions tombent ici : ils disparaissent sans nouveau balayage. */
    private fun lit(brut: String?): Set<Int> =
        if (brut.isNullOrBlank()) emptySet()
        else brut.split(",").mapNotNull { it.trim().toIntOrNull(16) }.toSet() - PidRegistry.STATUS_PIDS

    private fun ecrit(pids: Set<Int>): String = pids.joinToString(",") { it.toString(16).uppercase() }
}
