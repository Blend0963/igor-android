package work.igor.voiture.conduite

import work.igor.voiture.Memoire
import java.util.Locale
import kotlin.math.abs

/*
 * Le rapport engagé (croquis 68, question 6) : appris en roulant. À chaque relevé, k = vitesse ÷ régime × 1 000
 * (km/h pour 1 000 tr/min). Quand k reste le même deux secondes (embrayage engagé, ni patinage ni passage), il est
 * retenu ; les k retenus se regroupent en paquets, et les six paquets les plus nourris sont les rapports. Des rapports
 * saisis à la main (réglages) passent avant, s'ils sont valables.
 *
 * Branchement : `mesure(vitesse, régime, heure)` à chaque relevé OBD (vitesse 0x0D, régime 0x0C) ; il rend le
 * rapport engagé. Pas fait pour plusieurs fils.
 */

/** Ce que la boîte fait à l'instant. */
sealed interface Engage {
    /** Le rapport de rang [n] (1 pour la première), dont le palier vaut [k] km/h pour 1 000 tr/min. */
    data class Rapport(val n: Int, val k: Double) : Engage {
        /** « 1re », « 4e ». */
        val ordinal: String get() = Boite.ordinal(n)
    }
    /** Débrayé, au point mort, ou presque arrêté (moins de 5 km/h). */
    data object PointMort : Engage
    /** Rien d'appris encore, ou il manque la vitesse ou le régime. */
    data object Inconnu : Engage
}

/** Les rapports saisis à la main : leur lecture, leur contrôle, leur écriture. */
object Boite {
    const val RAPPORTS_MAX = 6
    /** Deux rapports voisins diffèrent d'au moins 8 % (dans une vraie boîte, bien plus). */
    const val ECART_MIN = 1.08

    /** « 1re », « 2e ». */
    fun ordinal(n: Int): String = if (n == 1) "1re" else "${n}e"

    /** La liste si elle tient : 1 à 6 valeurs, toutes positives, croissantes et bien séparées ; sinon null. */
    fun valide(k: List<Double>?): List<Double>? {
        if (k == null || k.isEmpty() || k.size > RAPPORTS_MAX) return null
        if (k.any { !it.isFinite() || it <= 0.5 || it > 200 }) return null
        if (k.zipWithNext().any { (a, b) -> b < a * ECART_MIN }) return null
        return k
    }

    /** « 8 ; 15,5 ; 23 » (virgules ou points, séparés par des points-virgules ou des espaces) ; null si illisible ou invalide. */
    fun lit(texte: String): List<Double>? {
        val morceaux = texte.split(';', ' ', '\t', '/').map { it.trim() }.filter { it.isNotEmpty() }
        val k = morceaux.map { it.replace(',', '.').toDoubleOrNull() ?: return null }
        return valide(k)
    }

    /** Au-dessous, un palier est la 1re (une 1re de voiture fait de 6 à 10 km/h pour 1 000 tr/min, une 2e 12 et plus). */
    const val K_PREMIERE_MAX = 11.0
    /** Au-dessous (et au-dessus de [K_PREMIERE_MAX]), le plus court palier appris est la 2e. */
    const val K_DEUXIEME_MAX = 19.0
    /** D'une 1re à une 2e, l'écart ne dépasse pas ce rapport (une vraie boîte : 1,6 à 2). */
    const val ECART_PREMIERE_MAX = 2.4
    /** D'une 2e à une 3e, au plus (une vraie boîte : 1,4 à 1,6). */
    const val ECART_DEUXIEME_MAX = 1.75
    /** Une boîte s'étage : l'écart entre voisins diminue en montant ; on tolère qu'il grandisse de 10 %. */
    const val ETAGEMENT_TOLERE = 1.10

    /**
     * Le rang de chaque palier (1 pour la 1re), ou null quand il n'est pas sûr. On ne devine jamais : la numérotation
     * part d'une 1re (moins de [K_PREMIERE_MAX]) ou d'une 2e (moins de [K_DEUXIEME_MAX]) et monte tant que la boîte
     * s'étage (chaque écart au plus celui d'en dessous, à [ETAGEMENT_TOLERE] près) ; au premier écart trop grand, un
     * rapport manque peut-être, et la suite reste sans numéro. Ainsi, juste après une réinstallation, une 6e apprise
     * seule sur l'autoroute n'est plus prise pour une 3e.
     */
    fun rangs(paliers: List<Double>, nombre: Int): List<Int?> {
        val out = MutableList<Int?>(paliers.size) { null }
        if (paliers.isEmpty()) return out
        var rang = when {
            paliers[0] < K_PREMIERE_MAX -> 1
            paliers[0] < K_DEUXIEME_MAX -> 2
            else -> return out
        }
        out[0] = rang
        var ecartMax = if (rang == 1) ECART_PREMIERE_MAX else ECART_DEUXIEME_MAX
        for (j in 1 until paliers.size) {
            val ecart = paliers[j] / paliers[j - 1]
            if (ecart > ecartMax || rang + 1 > nombre) break
            rang++
            out[j] = rang
            ecartMax = if (rang == 2) ECART_DEUXIEME_MAX else ecart * ETAGEMENT_TOLERE
        }
        return out
    }

    /** L'inverse de [lit] : « 8 ; 15,5 ; 23 ». */
    fun texte(k: List<Double>): String = k.joinToString(" ; ") { v ->
        val s = String.format(Locale.ROOT, "%.2f", v).trimEnd('0').trimEnd('.')
        s.replace('.', ',')
    }
}

/**
 * L'apprentissage des rapports. [memoire] garde ce qui est appris d'un lancement à l'autre (clé [CLE]) ; [manuels] :
 * les rapports saisis dans les réglages (ignorés s'ils ne sont pas valables, voir [Boite.valide]).
 */
class RapportAppris(private val memoire: Memoire? = null, val nombreRapports: Int = Boite.RAPPORTS_MAX, manuels: List<Double>? = null) {
    private class Paquet(var centre: Double, var poids: Int)
    private class Releve(val t: Long, val k: Double)

    private val paquets = mutableListOf<Paquet>()
    /** Le dernier rapport vu engagé, et quand : gardé pendant un débrayage ([MAINTIEN_MS]). */
    private var dernier: Engage.Rapport? = null
    private var dernierA = 0L
    private val fenetre = ArrayDeque<Releve>()
    private var retenuA = Long.MIN_VALUE / 2
    private var depuisEcriture = 0

    /** Les rapports saisis à la main ; une liste invalide est refusée (null). */
    var manuels: List<Double>? = Boite.valide(manuels)
        set(v) { field = Boite.valide(v) }

    init { memoire?.lit(CLE)?.let(::relit) }

    /** Les paliers appris assez souvent pour compter, du plus court au plus long (six au plus). */
    val appris: List<Double>
        get() = paquets.filter { it.poids >= POIDS_MIN }.sortedByDescending { it.poids }.take(nombreRapports).map { it.centre }.sorted()

    /** Les paliers qui servent : ceux saisis à la main, sinon ceux appris. */
    val paliers: List<Double> get() = manuels ?: appris

    /** Tous les rapports sont connus (saisis, ou les [nombreRapports] appris) : la numérotation est sûre. */
    val complet: Boolean get() = manuels != null || appris.size >= nombreRapports

    /** Un relevé : il nourrit l'apprentissage et rend le rapport engagé. */
    fun mesure(vitesseKmh: Double?, regime: Double?, a: Long): Engage {
        apprend(vitesseKmh, regime, a)
        val e = engage(vitesseKmh, regime)
        when {
            e is Engage.Rapport -> { dernier = e; dernierA = a }
            // Débrayé en roulant (un passage, un ralentissement) : le rapport reste affiché un moment, pas « N » d'un coup.
            e == Engage.PointMort && vitesseKmh != null && vitesseKmh >= VITESSE_POINT_MORT && a - dernierA in 0..MAINTIEN_MS ->
                dernier?.let { return it }
            else -> dernier = null
        }
        return e
    }

    /** Le rapport engagé pour ce relevé, sans rien apprendre. */
    fun engage(vitesseKmh: Double?, regime: Double?): Engage {
        if (vitesseKmh == null || regime == null || !vitesseKmh.isFinite() || !regime.isFinite()) return Engage.Inconnu
        val p = paliers
        if (p.isEmpty()) return Engage.Inconnu
        if (vitesseKmh < VITESSE_POINT_MORT || regime < REGIME_MIN_ENGAGE) return Engage.PointMort
        val k = vitesseKmh / regime * 1000
        val i = p.indices.minByOrNull { abs(k - p[it]) / p[it] } ?: return Engage.PointMort
        if (abs(k - p[i]) / p[i] > TOLERANCE_PALIER) return Engage.PointMort
        // Saisis à la main : 1, 2, 3… ; appris : le rang seulement s'il est sûr.
        val n = if (manuels != null) i + 1 else Boite.rangs(p, nombreRapports)[i] ?: return Engage.Inconnu
        return Engage.Rapport(n, p[i])
    }

    /** Tout oublier (autre voiture, boîte changée). */
    fun oublie() {
        dernier = null
        paquets.clear(); fenetre.clear(); depuisEcriture = 0
        memoire?.ecrit(CLE, null)
    }

    private fun apprend(v: Double?, regime: Double?, a: Long) {
        if (v == null || regime == null || !v.isFinite() || !regime.isFinite() || v < VITESSE_APPRENTISSAGE || regime < REGIME_APPRENTISSAGE) {
            fenetre.clear(); return
        }
        val k = v / regime * 1000
        fenetre.addLast(Releve(a, k))
        while (fenetre.isNotEmpty() && a - fenetre.first().t > STABLE_MS + 500) fenetre.removeFirst()
        // Un k qui bouge (passage, patinage) : on repart de ce relevé.
        val min = fenetre.minOf { it.k }; val max = fenetre.maxOf { it.k }
        if (max / min > 1 + TOLERANCE_STABLE) { fenetre.clear(); fenetre.addLast(Releve(a, k)); return }
        if (a - fenetre.first().t < STABLE_MS || fenetre.size < 4 || a - retenuA < RETENUE_MS) return
        retenuA = a
        retient(fenetre.sumOf { it.k } / fenetre.size)
    }

    private fun retient(k: Double) {
        val avant = appris
        val proche = paquets.minByOrNull { abs(k - it.centre) / it.centre }?.takeIf { abs(k - it.centre) / it.centre <= TOLERANCE_PAQUET }
        if (proche != null) {
            proche.centre += (k - proche.centre) / minOf(proche.poids + 1, POIDS_MAX)
            proche.poids = minOf(proche.poids + 1, POIDS_MAX * 10)
        } else paquets += Paquet(k, 1)
        fusionne()
        // Les égarés les plus maigres sortent : la liste reste courte.
        while (paquets.size > PAQUETS_MAX) paquets.remove(paquets.minByOrNull { it.poids })
        depuisEcriture++
        if (memoire != null && (depuisEcriture >= ECRITURE_TOUS || appris.size != avant.size)) { memoire.ecrit(CLE, souvenir()); depuisEcriture = 0 }
    }

    /** Deux paquets qui se rejoignent n'en font qu'un. */
    private fun fusionne() {
        paquets.sortBy { it.centre }
        var i = 0
        while (i < paquets.size - 1) {
            val a = paquets[i]; val b = paquets[i + 1]
            if (b.centre / a.centre <= 1 + TOLERANCE_PAQUET) {
                a.centre = (a.centre * a.poids + b.centre * b.poids) / (a.poids + b.poids)
                a.poids += b.poids
                paquets.removeAt(i + 1)
            } else i++
        }
    }

    /** « 8.000:40|15.000:22 » : centre et poids de chaque paquet. */
    fun souvenir(): String = paquets.joinToString("|") { String.format(Locale.ROOT, "%.4f:%d", it.centre, it.poids) }

    private fun relit(s: String) {
        for (morceau in s.split('|').take(PAQUETS_MAX)) {
            val (c, p) = morceau.split(':').takeIf { it.size == 2 } ?: continue
            val centre = c.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.5 && it <= 200 } ?: continue
            val poids = p.toIntOrNull()?.takeIf { it in 1..POIDS_MAX * 10 } ?: continue
            paquets += Paquet(centre, poids)
        }
        fusionne()
    }

    companion object {
        const val CLE = "conduite.rapports"
        /** Sous 5 km/h, la voiture est dite au point mort (croquis 68). */
        const val VITESSE_POINT_MORT = 5.0
        const val REGIME_MIN_ENGAGE = 500.0
        /** Débrayé en roulant, le dernier rapport reste affiché 3 s (au-delà : point mort, roue libre). */
        const val MAINTIEN_MS = 3_000L
        /** Un relevé colle à un palier à 7 % près (deux rapports voisins diffèrent de 15 % et plus). */
        const val TOLERANCE_PALIER = 0.07
        /** k est stable s'il ne bouge pas de plus de 3 % pendant [STABLE_MS]. */
        const val TOLERANCE_STABLE = 0.03
        const val STABLE_MS = 2_000L
        /** Un k retenu par seconde au plus. */
        const val RETENUE_MS = 1_000L
        const val VITESSE_APPRENTISSAGE = 8.0
        const val REGIME_APPRENTISSAGE = 1_000.0
        /** Un même paquet : à 5 % près. */
        const val TOLERANCE_PAQUET = 0.05
        /** Un paquet compte comme rapport au bout de 8 secondes stables retenues. */
        const val POIDS_MIN = 8
        /** Au-delà, un paquet suit encore lentement (pneus usés). */
        const val POIDS_MAX = 100
        const val PAQUETS_MAX = 20
        const val ECRITURE_TOUS = 10
    }
}
