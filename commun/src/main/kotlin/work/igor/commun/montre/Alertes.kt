package work.igor.commun.montre

import work.igor.connect.contrat.PointJour

/**
 * Les seuils d'alerte de la personne (réglés sur le site, `montre/reglages`) : pouls au repos au-dessus de [haut] ou
 * en dessous de [bas] pendant [minutes] minutes. Igor signale un chiffre hors de vos seuils, jamais un diagnostic.
 */
data class Seuils(val haut: Int = 110, val bas: Int = 40, val minutes: Int = 10)

enum class SorteAlerte { PoulsHaut, PoulsBas }

/** Une alerte : la période ([debut], [fin], en ms) et le pouls le plus éloigné du seuil pendant celle-ci. */
data class Alerte(val sorte: SorteAlerte, val debut: Long, val fin: Long, val bpm: Int)

/** Deux mesures plus éloignées que cela ne font pas une même période. */
const val TROU_MAX_MS = 5 * 60_000L

/**
 * Les alertes d'un jour de suivi. Le seuil haut ne compte ni pendant une séance ([enSeance]) ni pendant le sommeil
 * ([endormi]) ; le seuil bas, seulement éveillé et hors séance. Une période est continue (mesures à moins de
 * [TROU_MAX_MS] l'une de l'autre) et dure au moins [Seuils.minutes].
 */
fun alertes(points: List<PointJour>, seuils: Seuils, enSeance: (Long) -> Boolean, endormi: (Long) -> Boolean = { false }): List<Alerte> {
    val tri = points.filter { it.bpm != null }.sortedBy { it.t }
    val out = mutableListOf<Alerte>()
    fun cherche(sorte: SorteAlerte, hors: (Int) -> Boolean) {
        var debut = -1
        fun ferme(fin: Int) {
            if (debut < 0) return
            val a = tri[debut].t; val b = tri[fin].t
            if (b - a >= seuils.minutes * 60_000L) {
                val bpms = tri.subList(debut, fin + 1).map { it.bpm!! }
                out += Alerte(sorte, a, b, if (sorte == SorteAlerte.PoulsHaut) bpms.max() else bpms.min())
            }
            debut = -1
        }
        for (i in tri.indices) {
            val p = tri[i]
            val dedans = hors(p.bpm!!) && !enSeance(p.t) && !endormi(p.t)
            if (debut >= 0 && (!dedans || p.t - tri[i - 1].t > TROU_MAX_MS)) ferme(i - 1)
            if (dedans && debut < 0) debut = i
        }
        if (debut >= 0) ferme(tri.size - 1)
    }
    cherche(SorteAlerte.PoulsHaut) { it > seuils.haut }
    cherche(SorteAlerte.PoulsBas) { it < seuils.bas }
    return out.sortedBy { it.debut }
}

/** Une nuit de moins de [minutes] minutes de sommeil (6 h par défaut). */
fun nuitCourte(debut: Long, fin: Long, minutes: Int = 6 * 60): Boolean = fin - debut < minutes * 60_000L

/** La montre n'a pas été synchronisée depuis [heures] heures. Jamais synchronisée : rien à dire. */
fun injoignable(derniereSynchro: Long?, maintenant: Long, heures: Int = 2): Boolean =
    derniereSynchro != null && maintenant - derniereSynchro > heures * 3_600_000L
