package work.igor.voiture.derive

import work.igor.voiture.Defauts
import work.igor.voiture.EtatLiaison
import work.igor.voiture.Mesure
import kotlin.math.PI
import kotlin.math.max

/** L'état d'une ligne du bilan. */
enum class EtatSysteme { Bon, ASurveiller, Defaut, HorsLigne, Inconnu }

/** Une ligne du bilan : « Voyant moteur · éteint · OK ». */
data class Systeme(val nom: String, val detail: String, val etat: EtatSysteme)

/** Le bilan de l'onglet Diagnostic : « 3/4 · Moteur sain · 1 point à surveiller », et ses quatre lignes. */
data class Bilan(val systemes: List<Systeme>, val titre: String) {
    val bons: Int get() = systemes.count { it.etat == EtatSysteme.Bon }
    val total: Int get() = systemes.size
}

/** Ce qui se calcule sur place, sans réseau : le bilan, la minute de courbes, les valeurs tirées des mesures. */
object Derive {

    /**
     * Le bilan, d'après les défauts lus et l'état de la liaison. [ignores] : les codes connus que le carnet a mis
     * de côté (ils ne comptent plus comme défaut, mais restent dits).
     */
    fun bilan(d: Defauts?, liaison: EtatLiaison, ignores: Set<String> = emptySet()): Bilan {
        val systemes = listOf(voyant(d), codes(d, ignores), antipollution(d), liaison(liaison))
        val defauts = systemes.count { it.etat == EtatSysteme.Defaut }
        val points = systemes.count { it.etat != EtatSysteme.Bon }
        val titre = when {
            d == null -> "Pas encore lu"
            defauts > 0 -> "$defauts ${pluriel(defauts, "défaut")} à voir"
            points == 0 -> "Moteur sain"
            else -> "Moteur sain · $points ${pluriel(points, "point")} à surveiller"
        }
        return Bilan(systemes, titre)
    }

    private fun voyant(d: Defauts?) = when (d?.voyant) {
        null -> Systeme("Voyant moteur", "non lu", EtatSysteme.Inconnu)
        true -> Systeme("Voyant moteur", "allumé", EtatSysteme.Defaut)
        false -> Systeme("Voyant moteur", "éteint", EtatSysteme.Bon)
    }

    private fun codes(d: Defauts?, ignores: Set<String>): Systeme {
        if (d == null) return Systeme("Codes défaut", "non lu", EtatSysteme.Inconnu)
        val enregistres = d.codes.map { it.code }.filter { it !in ignores }.distinct()
        val enAttente = d.enAttente.map { it.code }.filter { it !in ignores && it !in enregistres }.distinct()
        val mis = (d.codes + d.enAttente).map { it.code }.filter { it in ignores }.distinct().size
        val parties = mutableListOf<String>()
        if (enregistres.isNotEmpty()) parties += "${enregistres.size} ${pluriel(enregistres.size, "enregistré")}"
        if (enAttente.isNotEmpty()) parties += "${enAttente.size} en attente"
        if (parties.isEmpty()) parties += if (mis > 0) "aucun nouveau" else "aucun"
        if (mis > 0) parties += "$mis ${pluriel(mis, "ignoré")}"
        val etat = when {
            enregistres.isNotEmpty() -> EtatSysteme.Defaut
            enAttente.isNotEmpty() -> EtatSysteme.ASurveiller
            else -> EtatSysteme.Bon
        }
        return Systeme("Codes défaut", parties.joinToString(" · "), etat)
    }

    private fun antipollution(d: Defauts?): Systeme {
        val moniteurs = d?.moniteurs.orEmpty()
        if (moniteurs.isEmpty()) return Systeme("Antipollution", "non lu", EtatSysteme.Inconnu)
        val prets = moniteurs.count { it.complet }
        return Systeme(
            "Antipollution", "$prets/${moniteurs.size} ${pluriel(prets, "prêt")}",
            if (prets == moniteurs.size) EtatSysteme.Bon else EtatSysteme.ASurveiller,
        )
    }

    private fun liaison(l: EtatLiaison) = when (l) {
        EtatLiaison.Lecture -> Systeme("Liaison OBD", "en lecture", EtatSysteme.Bon)
        EtatLiaison.Coupee -> Systeme("Liaison OBD", "hors ligne", EtatSysteme.HorsLigne)
        EtatLiaison.Arret -> Systeme("Liaison OBD", "à l'arrêt", EtatSysteme.HorsLigne)
        EtatLiaison.AttenteMoteur -> Systeme("Liaison OBD", "moteur arrêté", EtatSysteme.Inconnu)
        EtatLiaison.Recherche -> Systeme("Liaison OBD", "recherche", EtatSysteme.Inconnu)
        EtatLiaison.Connexion -> Systeme("Liaison OBD", "connexion", EtatSysteme.Inconnu)
        EtatLiaison.Scan -> Systeme("Liaison OBD", "balayage", EtatSysteme.Inconnu)
    }

    private fun pluriel(n: Int, mot: String) = if (n > 1) "${mot}s" else mot

    /** Les [secondes] dernières secondes de chaque mesure, pour les courbes de la Télémétrie. Un seul fil. */
    class Historique(secondes: Int = 60) {
        private val fenetreMs = secondes * 1000L
        private val series = mutableMapOf<Int, ArrayDeque<Pair<Long, Double>>>()
        private var dernier = Long.MIN_VALUE

        fun ajoute(m: Mesure) {
            // L'heure a reculé (autoradio remis à l'heure) : les courbes repartent de là
            if (dernier != Long.MIN_VALUE && m.a < dernier - fenetreMs) { series.clear(); dernier = m.a }
            dernier = max(dernier, m.a)
            val serie = series.getOrPut(m.pid) { ArrayDeque() }
            while (serie.isNotEmpty() && serie.last().first > m.a) serie.removeLast()
            serie.addLast(m.a to m.valeur)
            while (serie.isNotEmpty() && serie.first().first < dernier - fenetreMs) serie.removeFirst()
        }

        /** Les points (heure, valeur) de [pid] dans la fenêtre, du plus ancien au plus récent. */
        fun serie(pid: Int): List<Pair<Long, Double>> =
            series[pid]?.filter { it.first >= dernier - fenetreMs }.orEmpty()
    }

    /** Les valeurs seules d'un état, pour les fonctions d'en dessous. */
    fun valeurs(mesures: Map<Int, Mesure>): Map<Int, Double> = mesures.mapValues { it.value.valeur }

    /** Le turbo en bar : la pression du collecteur (kPa, absolue) moins l'air du dehors (le baromètre, sinon 101,3 kPa). */
    fun turboBar(v: Map<Int, Double>): Double? {
        val collecteur = v[COLLECTEUR]?.takeIf { it > 20 } ?: return null
        return (collecteur - (v[BAROMETRE] ?: 101.3)) / 100
    }

    /** La rampe d'injection en bar. */
    fun rampeBar(v: Map<Int, Double>): Double? = (v[0x23] ?: v[0x59] ?: v[0x22])?.let { it / 100 }

    /**
     * La puissance estimée, en chevaux, d'après le débit d'air : carburant = air / rapport (la sonde lambda, sinon
     * environ 17,5 à pleine charge pour un diesel, plus pauvre en dessous), environ 17 kW par g/s de gazole.
     * Une estimation, comme sur la carte de télémétrie du mur.
     */
    fun puissanceCh(v: Map<Int, Double>): Double? {
        val air = v[DEBIT_AIR] ?: return null
        val lambda = v[LAMBDA]
        val charge = v[CHARGE]
        val rapport = if (lambda != null && lambda > 0.7 && lambda < 1.95) 14.5 * lambda else if (charge != null && charge >= 70) 17.5 else 30.0
        return max(0.0, air / rapport * 17.1 * 1.36)
    }

    /** Le couple estimé, en N·m, d'après la puissance et le régime ; rien sous 600 tr/min. */
    fun coupleNm(v: Map<Int, Double>): Double? {
        val puissance = puissanceCh(v) ?: return null
        val regime = v[REGIME]?.takeIf { it > 600 } ?: return null
        return puissance / 1.36 * 1000 * 60 / (2 * PI * regime)
    }

    private const val REGIME = 0x0C
    private const val CHARGE = 0x04
    private const val COLLECTEUR = 0x0B
    private const val DEBIT_AIR = 0x10
    private const val LAMBDA = 0x24
    private const val BAROMETRE = 0x33
}
