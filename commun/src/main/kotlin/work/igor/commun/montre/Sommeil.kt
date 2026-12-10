package work.igor.commun.montre

import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.PointJour
import work.igor.connect.contrat.TypePhase
import kotlin.math.roundToInt

/**
 * Le détail d'une nuit (demande 8 du 10 décembre 2026 ; croquis 84, écran 3) : ce que la page Sommeil montre quand on
 * touche la nuit. Tout vient de la montre (phases) et du site (points par 5 min) ; rien n'est inventé, rien n'est un
 * diagnostic : une mesure absente reste absente.
 */
data class DetailNuit(
    /** Couché (début de la nuit) et levé (fin), en ms. */
    val couche: Long,
    val leve: Long,
    /** L'endormissement : le début de la première phase de sommeil ; null sans phases. */
    val endormi: Long?,
    /** Le sommeil (sans l'éveil) et le temps au lit, en secondes. */
    val dortS: Int,
    val auLitS: Int,
    /** La durée de chaque phase (secondes) et sa part du temps compté, en pour cent (la somme fait 100 à un près). */
    val durees: Map<TypePhase, Int>,
    val parts: Map<TypePhase, Int>,
    /** Les réveils : les moments d'éveil entre deux sommeils (pas celui du coucher ni du lever). */
    val reveils: Int,
    val poulsMin: Int?, val poulsMoy: Int?, val poulsMax: Int?,
    val spo2Min: Int?, val spo2Moy: Int?,
    val respiration: Double?,
    /** Les points du jour qui tombent dans la nuit, dans l'ordre. */
    val points: List<PointJour>,
)

object Sommeil {
    /** Les nuits, la plus récente d'abord, une seule par identifiant. */
    fun triees(nuits: List<NuitResume>): List<NuitResume> = nuits.distinctBy { it.nuit.id }.sortedByDescending { it.nuit.fin }

    /** La nuit choisie ([id]) si elle existe encore, sinon la plus récente ; null sans nuit. */
    fun choisie(nuits: List<NuitResume>, id: String?): NuitResume? = triees(nuits).let { l -> l.firstOrNull { it.nuit.id == id } ?: l.firstOrNull() }

    /**
     * La nuit voisine de [id] : [plusAncienne] vrai pour la précédente (plus ancienne), faux pour la suivante ; null au bout.
     */
    fun voisine(nuits: List<NuitResume>, id: String, plusAncienne: Boolean): NuitResume? {
        val l = triees(nuits)
        val i = l.indexOfFirst { it.nuit.id == id }.takeIf { it >= 0 } ?: return null
        return l.getOrNull(if (plusAncienne) i + 1 else i - 1)
    }

    /** La phase en cours à l'instant [t] (ms) ; null hors des phases. */
    fun phaseA(n: Nuit, t: Long): Phase? = n.phases.lastOrNull { t >= it.debut && t < it.fin } ?: n.phases.lastOrNull { t == it.fin && it.fin == n.fin }

    /** La durée de chaque phase (s) : celle comptée par le site, sinon celle des phases. */
    fun durees(r: NuitResume): Map<TypePhase, Int> = TypePhase.entries.associateWith { t ->
        r.minutes[t]?.let { it * 60 } ?: r.nuit.phases.filter { it.type == t }.sumOf { ((it.fin - it.debut) / 1000).toInt() }
    }

    /** Le sommeil sans l'éveil (s) : celui du site, sinon celui des phases, sinon toute la nuit. */
    fun dort(r: NuitResume): Int {
        r.dureeMin?.let { return it * 60 }
        val n = r.nuit
        return if (n.phases.isEmpty()) ((n.fin - n.debut) / 1000).toInt() else durees(r).filterKeys { it != TypePhase.Eveil }.values.sum()
    }

    fun detail(r: NuitResume, points: List<PointJour>): DetailNuit {
        val n = r.nuit
        val d = durees(r)
        val total = d.values.sum()
        val parts = if (total <= 0) TypePhase.entries.associateWith { 0 } else pourCent(d, total)
        val sommeil = n.phases.filter { it.type != TypePhase.Eveil }
        val premier = sommeil.minByOrNull { it.debut }
        val dernier = sommeil.maxByOrNull { it.fin }
        val reveils = if (premier == null || dernier == null) 0
        else n.phases.count { it.type == TypePhase.Eveil && it.debut > premier.debut && it.fin < dernier.fin }
        val dedans = points.filter { it.t in n.debut..n.fin }.sortedBy { it.t }
        val pouls = dedans.mapNotNull { it.bpm?.takeIf { b -> b in 25..240 } }
        val spo2 = dedans.mapNotNull { it.spo2?.takeIf { s -> s in 50..100 } }
        val resp = dedans.mapNotNull { it.respiration?.takeIf { x -> x.isFinite() && x > 0 } }
        return DetailNuit(
            couche = n.debut, leve = n.fin, endormi = premier?.debut,
            dortS = dort(r), auLitS = ((n.fin - n.debut) / 1000).toInt(),
            durees = d, parts = parts, reveils = reveils,
            poulsMin = pouls.minOrNull(), poulsMoy = pouls.takeIf { it.isNotEmpty() }?.average()?.roundToInt(), poulsMax = pouls.maxOrNull(),
            spo2Min = spo2.minOrNull(), spo2Moy = spo2.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            respiration = resp.takeIf { it.isNotEmpty() }?.average()?.let { Math.round(it * 10) / 10.0 },
            points = dedans,
        )
    }

    /** Des parts entières qui font 100 (la plus grande méthode du reste). */
    private fun pourCent(d: Map<TypePhase, Int>, total: Int): Map<TypePhase, Int> {
        val brut = d.mapValues { it.value * 100.0 / total }
        val bas = brut.mapValues { it.value.toInt() }.toMutableMap()
        var reste = 100 - bas.values.sum()
        for ((t, _) in brut.entries.sortedByDescending { it.value - it.value.toInt() }) {
            if (reste <= 0) break
            bas[t] = bas[t]!! + 1; reste--
        }
        return bas
    }
}
