package work.igor.voiture.conduite

import work.igor.voiture.Memoire
import work.igor.voiture.Trajet
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/*
 * La consommation de la carte de vitesse et du Carnet (croquis 68, question 7) : L/100 de l'instant (L/h à l'arrêt),
 * moyenne du trajet, moyenne depuis le dernier plein. Le débit de gazole vient du trajet en cours
 * ([work.igor.voiture.trajet.SuiviTrajet] : débit d'air et rapport air-carburant, `Trajet.fuelRateLh`) ; ici on le
 * met en mots. [correction] : le facteur appris des pleins (1 sans lui), appliqué partout.
 *
 * Branchement : `trajetFini(t)` pour chaque trajet fermé (celui que rend SuiviTrajet), `plein(…)` quand le carnet
 * dit « plein fait » (heure, et compteur s'il est connu). Pas fait pour plusieurs fils.
 */

enum class UniteConso(val mot: String) { L100("L/100"), Lh("L/h") }

/** La consommation de l'instant : en L/100 en roulant, en L/h sous [Consommation.VITESSE_MIN] km/h. */
data class ConsoInstant(val valeur: Double, val unite: UniteConso, /** Lue sur la voiture, pas calculée. */ val reelle: Boolean = false) {
    /** « 5,4 ». */
    val texte: String get() = Consommation.texte(valeur)
    /** « 5,4 » lue sur la voiture, « ≈ 5,4 » calculée. */
    val mot: String get() = Consommation.mot(valeur, reelle)
}

/** Un plein fait à l'heure [a], au compteur [compteurKm] s'il est connu. */
data class PleinFait(val a: Long, val compteurKm: Double? = null)

class Consommation(private val memoire: Memoire? = null, var correction: Double = 1.0) {
    /** Le résumé d'un trajet fini : ce qu'il faut pour la moyenne depuis le plein. */
    private data class Fini(val id: Long, val debut: Long, val fin: Long, val km: Double, val litres: Double)

    private val finis = ArrayDeque<Fini>()

    var dernierPlein: PleinFait? = null
        private set

    /** Le calcul étalonné sur la consommation lue dans l'ordinateur de bord de la voiture. */
    val etalon = work.igor.voiture.can.EtalonBord(memoire)
    /** La consommation de l'instant lue sur la voiture ; null : elle ne se lit pas maintenant. */
    private var bordL100: Double? = null

    init { memoire?.lit(CLE)?.let(::relit) }

    /** La voiture passe avant les pleins : c'est elle que l'on compare. */
    private val k: Double get() = etalon.facteur ?: correction.takeIf { it.isFinite() && it in CORRECTION } ?: 1.0

    /** Ce que la voiture dit maintenant ([l100], null : rien), pour l'affichage et l'étalonnage. */
    fun bord(a: Long, l100: Double?, enCours: Trajet?, vitesseKmh: Double?) {
        bordL100 = l100
        if (enCours != null) etalon.suit(a, enCours.id, vitesseKmh, l100, enCours.fuelRateLh)
    }

    /** L/100 en roulant (5 km/h et plus), L/h à l'arrêt ; null sans débit connu. */
    fun instant(enCours: Trajet?, vitesseKmh: Double?): ConsoInstant? {
        val v = vitesseKmh?.takeIf { it.isFinite() } ?: 0.0
        bordL100?.takeIf { v >= VITESSE_MIN }?.let { return ConsoInstant(it, UniteConso.L100, reelle = true) }
        val debit = enCours?.fuelRateLh?.takeIf { it.isFinite() && it >= 0 } ?: return null
        return if (v >= VITESSE_MIN) ConsoInstant((debit * k / v * 100).coerceAtMost(L100_MAX), UniteConso.L100)
        else ConsoInstant(debit * k, UniteConso.Lh)
    }

    /** La moyenne du trajet, en L/100, après un kilomètre ; null avant. */
    fun moyenneTrajet(t: Trajet?): Double? = corrige(t)?.litresPer100Km

    /** Le trajet [t] tel qu'il se montre : ses litres corrigés. Le trajet envoyé à la maison reste brut, elle en apprend la correction. */
    fun corrige(t: Trajet?): Trajet? = t?.copy(fuelLitres = etalon.litres(t.startMs, t.endMs, t.fuelLitres, k), fuelRateLh = t.fuelRateLh?.times(k), fuelL100 = t.fuelL100?.times(k))

    /** Les litres de ce trajet ont été lus sur la voiture, presque tous. */
    fun reelle(t: Trajet?): Boolean = t != null && etalon.part(t.startMs, t.endMs, t.fuelLitres) >= PART_REELLE

    /** Le facteur appliqué à cet instant. */
    val facteur: Double get() = k

    /**
     * Le carnet donne ses pleins, au jour près ([dates] : « 2026-12-28 ») : un jour plus récent que le dernier plein connu en
     * est un nouveau. Compté à midi, ou maintenant si midi n'est pas passé.
     */
    fun pleinsDuCarnet(dates: List<String?>, maintenant: Long, zone: ZoneId) {
        fun jour(a: Long) = Instant.ofEpochMilli(a).atZone(zone).toLocalDate()
        val aujourdhui = jour(maintenant)
        val j = dates.mapNotNull { d -> d?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }.filter { it <= aujourdhui }.maxOrNull() ?: return
        if (dernierPlein.let { it != null && jour(it.a) >= j }) return
        plein(PleinFait(minOf(maintenant, j.atTime(12, 0).atZone(zone).toInstant().toEpochMilli())))
    }

    /** Un plein vient d'être fait (ou le carnet l'apprend en retard) : les trajets d'avant ne comptent plus. */
    fun plein(p: PleinFait) {
        if (dernierPlein.let { it != null && it.a > p.a }) return
        dernierPlein = p
        finis.removeAll { it.fin <= p.a }
        garde()
    }

    /** Un trajet fermé ; le même trajet reçu deux fois remplace le premier. */
    fun trajetFini(t: Trajet) {
        if (dernierPlein.let { it != null && t.endMs <= it.a }) return
        finis.removeAll { it.id == t.id }
        finis.addLast(Fini(t.id, t.startMs, t.endMs, t.distanceKm.coerceAtLeast(0.0), t.fuelLitres.coerceAtLeast(0.0)))
        while (finis.size > TRAJETS_MAX) finis.removeFirst()
        garde()
    }

    /**
     * La moyenne depuis le dernier plein, en L/100, trajet en cours compris ; null sans plein ou avant [DISTANCE_MIN_KM].
     * [compteurKm] : le compteur d'aujourd'hui (le carnet) ; avec celui du plein, il donne la distance plutôt que l'intégration.
     */
    fun moyenneDepuisPlein(enCours: Trajet?, compteurKm: Double? = null): Double? {
        val p = dernierPlein ?: return null
        val tous = finis.toMutableList()
        if (enCours != null && tous.none { it.id == enCours.id }) tous += Fini(enCours.id, enCours.startMs, enCours.endMs, enCours.distanceKm, enCours.fuelLitres)
        var km = 0.0; var litres = 0.0
        for (f in tous) {
            val part = when {
                f.debut >= p.a -> 1.0
                f.fin <= p.a -> 0.0
                else -> (f.fin - p.a).toDouble() / (f.fin - f.debut)
            }
            km += f.km * part; litres += f.litres * part
        }
        val parCompteur = if (p.compteurKm != null && compteurKm != null) compteurKm - p.compteurKm else null
        val distance = parCompteur?.takeIf { it >= DISTANCE_MIN_KM && it >= km * 0.5 } ?: km
        if (distance < DISTANCE_MIN_KM) return null
        return litres * k / distance * 100
    }

    private fun garde() { memoire?.ecrit(CLE, souvenir()) }

    /** Une ligne pour le plein, une par trajet ; les nombres à la façon de Kotlin (point décimal). */
    private fun souvenir(): String = buildString {
        dernierPlein?.let { append("plein=").append(it.a).append(',').append(it.compteurKm?.toString().orEmpty()).append('\n') }
        for (f in finis) append("trajet=${f.id},${f.debut},${f.fin},${f.km},${f.litres}\n")
    }

    private fun relit(s: String) {
        for (ligne in s.lines()) {
            val (cle, valeur) = ligne.split('=', limit = 2).takeIf { it.size == 2 } ?: continue
            val v = valeur.split(',')
            when (cle) {
                "plein" -> {
                    val a = v.getOrNull(0)?.toLongOrNull() ?: continue
                    dernierPlein = PleinFait(a, v.getOrNull(1)?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 })
                }
                "trajet" -> {
                    if (v.size != 5) continue
                    val id = v[0].toLongOrNull(); val debut = v[1].toLongOrNull(); val fin = v[2].toLongOrNull()
                    val km = v[3].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }; val l = v[4].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
                    if (id == null || debut == null || fin == null || km == null || l == null || fin < debut) continue
                    if (finis.size < TRAJETS_MAX) finis.addLast(Fini(id, debut, fin, km, l))
                }
            }
        }
    }

    companion object {
        const val CLE = "conduite.conso"
        /** Les bornes du site ; au-delà, la correction ne vaut rien. */
        val CORRECTION = 0.3..3.0
        const val VITESSE_MIN = 5.0
        private const val PART_REELLE = 0.95
        /** Au lever de pied à basse vitesse, les L/100 s'envolent : bornés pour l'affichage. */
        const val L100_MAX = 99.9
        const val DISTANCE_MIN_KM = 10.0
        const val TRAJETS_MAX = 500

        /** « 5,9 » lu sur la voiture, « ≈ 5,9 » calculé, « — » sans valeur. */
        fun mot(v: Double?, reelle: Boolean): String = texte(v).let { if (reelle || v == null || !v.isFinite()) it else "≈ $it" }

        /** « 5,9 » ; « — » sans valeur. */
        fun texte(v: Double?): String = if (v == null || !v.isFinite()) "—" else String.format(Locale.ROOT, "%.1f", v).replace('.', ',')
    }
}
