package work.igor.voiture.obd

typealias PidFormula = (ByteArray) -> Double

/** Une mesure connue : son nom en français, son unité, sa classe (température, pression… ou rien), sa formule. */
data class PidDefinition(
    val pid: Int,
    val name: String,
    val unit: String,
    val classe: String?,
    val formula: PidFormula
)

fun ByteArray.u(i: Int): Int = this[i].toInt() and 0xFF
