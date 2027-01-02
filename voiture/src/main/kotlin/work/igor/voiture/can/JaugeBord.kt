package work.igor.voiture.can

import kotlin.math.abs
import work.igor.voiture.Memoire

/** Du carburant ajouté : l'autonomie gagnée, et les litres qu'elle représente. */
data class PleinMesure(val a: Long, val km: Double, val litres: Double)

/**
 * Le réservoir, d'après l'autonomie que la voiture affiche : elle ne donne pas de litres. Entre deux lectures, l'autonomie
 * baisse des kilomètres roulés. Elle remonte d'un coup : un plein ; les litres viennent de ce gain et de la consommation de la
 * voiture, puis d'un rapport appris à chaque plein noté.
 */
class JaugeBord(private val memoire: Memoire? = null) {
    private class Lu(val autonomie: Double, val compte: Double, val a: Long)
    /** La dernière lecture, pour l'affichage. */
    private var dernier: Lu? = null
    /** D'où un gain se mesure : suit les baisses tout de suite, les petites hausses (la jauge bouge) après [REPOS_MS]. */
    private var repere: Lu? = null
    private var essai: Lu? = null
    private var appris: Double? = null
    private var moyenne: Double? = null

    /** Le dernier plein vu, tant qu'il n'est pas noté ou écarté. */
    var plein: PleinMesure? = null
        private set

    init {
        memoire?.lit(CLE)?.split(';')?.let { c ->
            fun lu(s: String?) = s?.split(',')?.map { it.toDoubleOrNull()?.takeIf(Double::isFinite) }?.takeIf { it.size == 3 && it.all { x -> x != null } }?.let { Lu(it[0]!!, it[1]!!, it[2]!!.toLong()) }
            dernier = lu(c.getOrNull(0)); repere = lu(c.getOrNull(1))
            appris = c.getOrNull(2)?.toDoubleOrNull()?.takeIf { it in CONSO }; moyenne = c.getOrNull(3)?.toDoubleOrNull()?.takeIf { it in CONSO }
            plein = lu(c.getOrNull(4))?.let { PleinMesure(it.a, it.autonomie, it.compte) }
        }
    }

    /** La consommation qui change l'autonomie en litres (L/100) ; null : ni apprise, ni donnée par la voiture. */
    val conso: Double? get() = appris ?: moyenne

    /** Une lecture de la voiture ; [compte] : les kilomètres comptés par Igor. Rend un plein, une seule fois. */
    fun recoit(v: ValeursBord, compte: Double): PleinMesure? {
        (v.trajet2?.moyenneL100?.takeIf { it in CONSO } ?: v.trajet3?.moyenneL100?.takeIf { it in CONSO })?.let { moyenne = it }
        val n = v.autonomieKm ?: return null
        val lu = Lu(n, compte, v.a)
        val ecrire = dernier.let { it == null || it.autonomie != n || v.a - it.a > 60_000L }
        dernier = lu
        var vu: PleinMesure? = null
        val r = repere?.takeIf { compte >= it.compte }
        val gain = r?.let { n - attendue(it, compte) }
        when {
            r == null || gain == null || gain <= 0 || gain < GAIN_KM && v.a - r.a > REPOS_MS -> { repere = lu; essai = null }
            gain < GAIN_KM -> essai = null
            // La jauge monte lentement après un plein : le gain n'est cru qu'une fois posé.
            essai.let { it != null && abs(it.autonomie - n) <= POSE_KM && v.a - it.a >= POSE_MS } -> {
                repere = lu; essai = null
                vu = PleinMesure(v.a, gain, (gain * (conso ?: CONSO_DEFAUT) / 100).coerceIn(1.0, RESERVOIR_L))
                plein = vu
            }
            essai.let { it == null || abs(it.autonomie - n) > POSE_KM } -> essai = lu
        }
        if (ecrire || vu != null) garde()
        return vu
    }

    /** L'autonomie maintenant ; null : jamais lue. */
    fun autonomie(compte: Double): Double? = dernier?.let { attendue(it, compte) }

    /** Le plein vu est noté ([litres], ceux validés : le rapport s'apprend) ou écarté (null). */
    fun repond(litres: Double?) {
        val p = plein ?: return
        if (litres != null) (litres / p.km * 100).takeIf { it in CONSO }?.let { x -> appris = appris?.let { (it + x) / 2 } ?: x }
        plein = null
        garde()
    }

    fun oublie() { dernier = null; repere = null; essai = null; appris = null; moyenne = null; plein = null; memoire?.ecrit(CLE, null) }

    private fun attendue(l: Lu, compte: Double) = (l.autonomie - (compte - l.compte).coerceAtLeast(0.0)).coerceAtLeast(0.0)

    private fun garde() {
        fun t(l: Lu?) = l?.let { "${it.autonomie},${it.compte},${it.a}" }.orEmpty()
        memoire?.ecrit(CLE, listOf(t(dernier), t(repere), appris?.toString().orEmpty(), moyenne?.toString().orEmpty(), plein?.let { "${it.km},${it.litres},${it.a}" }.orEmpty()).joinToString(";"))
    }

    companion object {
        const val CLE = "can.jauge"
        /** Environ cinq litres : en deçà, l'autonomie a seulement suivi la conduite. */
        const val GAIN_KM = 80.0
        const val RESERVE_KM = 100.0
        const val RESERVOIR_L = 66.0
        private const val CONSO_DEFAUT = 6.5
        private val CONSO = 3.0..15.0
        private const val POSE_KM = 5.0
        private const val POSE_MS = 2_000L
        private const val REPOS_MS = 30 * 60_000L
    }
}
