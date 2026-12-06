package work.igor.voiture.conduite

/*
 * Le conseil de passage (croquis 68) : « ▲ passez la 5e », « ▼ rétrogradez en 2e ». Les règles du carnet de l'original
 * (`sensor.voiture_conseil_rapport`) : monter au-dessus de 2 300 tr/min (3 300 en charge, 70 % et plus) si le rapport
 * supérieur laisse au moins 1 300 tr/min ; descendre sous 1 150 tr/min si le rapport inférieur reste sous 3 000.
 * En plus, pour ne pas bavarder : le conseil doit tenir 2 s avant d'être montré, il reste 1,5 s après (et tant que le
 * régime n'est pas sorti de sa marge), il s'en va tout de suite quand le rapport change, et rien pied au plancher ni
 * en forte accélération.
 *
 * Branchement : `evalue(…)` à chaque relevé, avec le rapport de [RapportAppris.mesure] et ses [RapportAppris.paliers].
 */

enum class Sens { Monter, Descendre }

data class Conseil(val sens: Sens, val vers: Int) {
    /** « passez la 5e », « rétrogradez en 2e ». */
    val texte: String get() = if (sens == Sens.Monter) "passez la ${Boite.ordinal(vers)}" else "rétrogradez en ${Boite.ordinal(vers)}"
    /** « ▲ 5 », « ▼ 2 ». */
    val court: String get() = (if (sens == Sens.Monter) "▲ " else "▼ ") + vers
}

data class ReglagesConseil(
    val monterDes: Double = 2300.0,
    val monterDesEnCharge: Double = 3300.0,
    val chargeForte: Double = 70.0,
    val resteAuDessus: Double = 1300.0,
    val descendreSous: Double = 1150.0,
    val resteSous: Double = 3000.0,
    /** Pied au plancher : pas de conseil. */
    val chargePlancher: Double = 85.0,
    /** En m/s² : au-delà, la voiture accélère fort, pas de conseil. */
    val accelForte: Double = 1.8,
    val tenueMs: Long = 2_000,
    val lacheMs: Long = 1_500,
    /** Une fois montré, le conseil reste tant que le régime ne s'éloigne pas du seuil de plus que cette marge. */
    val marge: Double = 150.0,
)

class ConseilRapport(private val r: ReglagesConseil = ReglagesConseil()) {
    private val vitesses = ArrayDeque<Pair<Long, Double>>()
    private var rapport: Int? = null
    private var candidat: Conseil? = null
    private var candidatDepuis = 0L
    private var montre: Conseil? = null
    private var absentDepuis: Long? = null

    /** Le conseil à montrer pour ce relevé, ou null. */
    fun evalue(engage: Engage, paliers: List<Double>, regime: Double?, charge: Double?, vitesseKmh: Double?, a: Long): Conseil? {
        val accel = acceleration(vitesseKmh, a)
        if (engage !is Engage.Rapport || regime == null || paliers.size < 2) return oublie()
        // Le conseil lit les paliers par leur rang : seulement quand le rang est aussi la place dans la liste (la 1re
        // apprise ; sinon « passez la 3e » viserait un autre palier).
        if (paliers.getOrNull(engage.n - 1) != engage.k) return oublie()
        if (engage.n != rapport) { oublie(); rapport = engage.n }
        // Pied au plancher ou forte accélération : le conducteur veut de la puissance, on se tait.
        if ((charge ?: 0.0) >= r.chargePlancher || accel >= r.accelForte) { montre = null; candidat = null; absentDepuis = null; return null }
        val brut = brut(engage.n, paliers, regime, charge)
        if (brut != candidat) { candidat = brut; candidatDepuis = a }
        val m = montre
        if (m != null) {
            if (brut == m || garde(m, engage.n, paliers, regime, charge)) absentDepuis = null
            else {
                val d = absentDepuis ?: a.also { absentDepuis = it }
                if (a - d >= r.lacheMs) { montre = null; absentDepuis = null }
            }
        }
        if (montre == null && brut != null && a - candidatDepuis >= r.tenueMs) { montre = brut; absentDepuis = null }
        return montre
    }

    private fun oublie(): Conseil? {
        rapport = null; candidat = null; montre = null; absentDepuis = null
        return null
    }

    /** Le conseil des règles, à l'instant, sans tenue. */
    private fun brut(n: Int, p: List<Double>, regime: Double, charge: Double?): Conseil? {
        if (n < 1 || n > p.size) return null
        val k = p[n - 1]
        val seuil = if ((charge ?: 0.0) >= r.chargeForte) r.monterDesEnCharge else r.monterDes
        if (n < p.size && regime >= seuil && regime * k / p[n] >= r.resteAuDessus) return Conseil(Sens.Monter, n + 1)
        if (n > 1 && regime < r.descendreSous && regime * k / p[n - 2] <= r.resteSous) return Conseil(Sens.Descendre, n - 1)
        return null
    }

    /** Le conseil montré tient encore, à la marge près (pas de clignotement autour du seuil). */
    private fun garde(m: Conseil, n: Int, p: List<Double>, regime: Double, charge: Double?): Boolean {
        val k = p[n - 1]
        return when (m.sens) {
            Sens.Monter -> {
                val seuil = if ((charge ?: 0.0) >= r.chargeForte) r.monterDesEnCharge else r.monterDes
                n < p.size && regime >= seuil - r.marge && regime * k / p[n] >= r.resteAuDessus - r.marge
            }
            Sens.Descendre -> n > 1 && regime < r.descendreSous + r.marge && regime * k / p[n - 2] <= r.resteSous + r.marge
        }
    }

    /** L'accélération des 2,5 dernières secondes, en m/s² (0 sans assez de relevés). */
    private fun acceleration(v: Double?, a: Long): Double {
        if (v == null || !v.isFinite()) { vitesses.clear(); return 0.0 }
        vitesses.addLast(a to v)
        while (vitesses.isNotEmpty() && a - vitesses.first().first > 2_500) vitesses.removeFirst()
        val (t0, v0) = vitesses.first()
        if (a - t0 < 1_000) return 0.0
        return (v - v0) / 3.6 / ((a - t0) / 1000.0)
    }
}
