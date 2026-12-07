package work.igor.commun.montre

import work.igor.connect.contrat.Flux

/**
 * Le flux d'une séance réduit à [maxPoints] points au plus, pour l'envoi au site et l'affichage : un point par pas de
 * temps régulier, plus toujours le premier, le dernier et celui du pouls maximum. Les colonnes restent alignées ; une
 * colonne vide reste vide. Un flux déjà assez court est rendu tel quel.
 */
fun reduire(flux: Flux, maxPoints: Int = 5_000): Flux {
    val n = flux.t.size
    if (n <= maxPoints || maxPoints < 3) return flux
    val garde = java.util.TreeSet<Int>()
    garde += 0; garde += n - 1
    if (flux.bpm.size == n) {
        var iMax = -1; var max = Int.MIN_VALUE
        flux.bpm.forEachIndexed { i, b -> if (b != null && b > max) { max = b; iMax = i } }
        if (iMax >= 0) garde += iMax
    }
    val reste = maxPoints - garde.size
    val t0 = flux.t.first().toDouble(); val t1 = flux.t.last().toDouble()
    var i = 0
    for (k in 1..reste) {
        val cible = t0 + (t1 - t0) * k / (reste + 1)
        while (i < n - 1 && flux.t[i] < cible) i++
        garde += i
    }
    val idx = garde.toList()
    fun <T> c(col: List<T>): List<T> = if (col.isEmpty()) col else idx.map { col[it] }
    return Flux(
        t = c(flux.t), lat = c(flux.lat), lon = c(flux.lon), alt = c(flux.alt), bpm = c(flux.bpm),
        cadence = c(flux.cadence), vitesse = c(flux.vitesse), temp = c(flux.temp),
    )
}
