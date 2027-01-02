package work.igor.voiture.can

import work.igor.voiture.Memoire

/** Un des deux trajets que la voiture compte elle-même. */
data class TrajetBord(val moyenneL100: Double?, val vitesseKmh: Double?, val distanceKm: Double?)

/** Ce que la fenêtre du fabricant affiche, à l'heure [a] ; null : la voiture ne donne pas cette valeur. */
data class ValeursBord(
    val a: Long, val instantL100: Double? = null, val autonomieKm: Double? = null,
    val trajet2: TrajetBord? = null, val trajet3: TrajetBord? = null, /** Le compteur total, si une fenêtre le montre un jour. */ val compteurKm: Double? = null,
)

/** Les textes de la fenêtre, dans l'ordre de l'écran : un nom, puis sa valeur. Ce qui n'est pas reconnu est laissé. */
object LectureBord {
    private enum class Champ { Instant, Autonomie, Moyenne, Vitesse, Distance, Compteur, Autre }

    private val NOMS = listOf(
        Regex("""^(set|réglage)\b.*""") to Champ.Autre,
        Regex(""".*(odometer|total mileage|kilométrage total|compteur).*""") to Champ.Compteur,
        Regex(""".*(instant).*""") to Champ.Instant,
        Regex(""".*(average fuel|conso.* moyenne|moyenne.* conso).*""") to Champ.Moyenne,
        Regex(""".*(average speed|vitesse moyenne).*""") to Champ.Vitesse,
        Regex(""".*(total distance|distance).*""") to Champ.Distance,
        Regex(""".*(mileage|autonomie|range).*""") to Champ.Autonomie,
    )
    private val TRAJET = Regex("""^(?:trip|trajet) ?(\d)$""")
    private val VALEUR = Regex("""^(-?\d{1,7}(?:[.,]\d+)?)\s*(l/100 ?km|km/h|km|l/h)?$""")
    private val VIDE = Regex("""^[-—–]+\s*(l/100 ?km|km/h|km|l/h)?$""")
    /** 65535 dixièmes : « aucune valeur » chez Peugeot. */
    private const val AUCUNE = 6553.0

    /** Null : ces textes ne sont pas l'ordinateur de bord. */
    fun lit(textes: List<String>, a: Long): ValeursBord? {
        var trajet = 1; var champ: Champ? = null; var vus = 0
        var v = ValeursBord(a)
        val t = arrayOf(TrajetBord(null, null, null), TrajetBord(null, null, null)); val la = booleanArrayOf(false, false)
        for (brut in textes) {
            val s = brut.trim().lowercase()
            TRAJET.find(s)?.let { trajet = it.groupValues[1].toInt(); champ = null; vus++; null } ?: run {
                val nombre = VALEUR.find(s)
                if (nombre == null && !VIDE.matches(s)) { champ = NOMS.firstOrNull { it.first.matches(s) }?.second; return@run }
                val n = nombre?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it >= 0 && !(it >= AUCUNE && it < AUCUNE + 1) }
                val i = trajet - 2
                when (champ) {
                    Champ.Instant -> v = v.copy(instantL100 = n?.takeIf { it <= 100 })
                    Champ.Autonomie -> v = v.copy(autonomieKm = n?.takeIf { it <= 3_000 })
                    Champ.Compteur -> v = v.copy(compteurKm = n?.takeIf { it in 1.0..2_000_000.0 })
                    Champ.Moyenne -> if (i in 0..1) { t[i] = t[i].copy(moyenneL100 = n?.takeIf { it <= 100 }); la[i] = true }
                    Champ.Vitesse -> if (i in 0..1) { t[i] = t[i].copy(vitesseKmh = n?.takeIf { it <= 300 }); la[i] = true }
                    Champ.Distance -> if (i in 0..1) { t[i] = t[i].copy(distanceKm = n); la[i] = true }
                    Champ.Autre, null -> Unit
                }
                champ = null
            }
        }
        if (vus < 2 || !la[0] && !la[1]) return null
        return v.copy(trajet2 = t[0].takeIf { la[0] }, trajet3 = t[1].takeIf { la[1] })
    }
}

/**
 * Ce que la voiture vient de dire. Une consommation de l'instant ne vaut que [FRAIS_MS] ; l'autonomie et les trajets, qui
 * bougent lentement, restent montrés [GARDE_MS].
 */
class BordLu {
    @Volatile private var dernier: ValeursBord? = null
    fun recoit(v: ValeursBord) { dernier = v }
    fun direct(maintenant: Long): ValeursBord? = dernier?.takeIf { maintenant - it.a in 0..FRAIS_MS }
    fun recent(maintenant: Long): ValeursBord? = dernier?.takeIf { maintenant - it.a in 0..GARDE_MS }
    companion object { const val FRAIS_MS = 4_000L; const val GARDE_MS = 10 * 60_000L }
}

/**
 * L'étalonnage sur la voiture : tant que sa consommation se lit, ses litres et ceux du calcul d'Igor se comptent ensemble.
 * Leur rapport corrige ensuite le calcul quand elle ne se lit plus, et les litres vraiment lus remplacent les calculés.
 */
class EtalonBord(private val memoire: Memoire? = null) {
    private class Lu(val trajet: Long, var reel: Double, var brut: Double)
    private var reel = 0.0; private var brut = 0.0
    private val trajets = ArrayDeque<Lu>()
    private var avant: Long? = null
    private var ecrit = 0.0

    init {
        memoire?.lit(CLE)?.lines()?.forEachIndexed { i, l ->
            val c = l.split(','); fun n(k: Int) = c.getOrNull(k)?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
            if (i == 0) { reel = n(0) ?: 0.0; brut = n(1) ?: 0.0 }
            else { val id = c.getOrNull(0)?.toLongOrNull(); val r = n(1); val b = n(2); if (id != null && r != null && b != null) trajets += Lu(id, r, b) }
        }
    }

    /** Le rapport voiture / calcul ; null tant qu'il n'y a pas de quoi le croire. */
    val facteur: Double? get() = if (brut < LITRES_MIN) null else (reel / brut).takeIf { it in 0.3..3.0 }

    /** Un instant : la vraie consommation ([l100]) et le débit du calcul brut ([debitLh]), à la même vitesse. */
    fun suit(a: Long, trajet: Long, vitesseKmh: Double?, l100: Double?, debitLh: Double?) {
        val dt = avant?.let { a - it }; avant = a
        if (vitesseKmh == null || l100 == null || debitLh == null || vitesseKmh < VITESSE_MIN) { avant = null; return }
        if (dt == null || dt !in 1..PAS_MAX_MS) return
        val h = dt / 3_600_000.0
        val r = l100 * vitesseKmh / 100 * h; val b = debitLh * h
        reel += r; brut += b
        // Les derniers litres comptent plus que les anciens.
        if (brut > LITRES_MAX) { reel /= 2; brut /= 2; ecrit = brut }
        val t = trajets.firstOrNull { it.trajet == trajet } ?: Lu(trajet, 0.0, 0.0).also { trajets += it; while (trajets.size > TRAJETS) trajets.removeFirst() }
        t.reel += r; t.brut += b
        if (brut - ecrit >= ECRIT || brut < ecrit) garde()
    }

    /** Les litres d'un trajet parti à [debut] et vu à [fin] : ceux lus sur la voiture, et pour le reste les [litres] du calcul × [k]. */
    fun litres(debut: Long, fin: Long, litres: Double, k: Double): Double {
        val l = trajets.filter { it.trajet in debut..fin }
        return (litres - l.sumOf { it.brut }).coerceAtLeast(0.0) * k + l.sumOf { it.reel }
    }

    /** La part des litres de ce trajet lue sur la voiture (0 à 1). */
    fun part(debut: Long, fin: Long, litres: Double): Double =
        if (litres <= 0) 0.0 else (trajets.filter { it.trajet in debut..fin }.sumOf { it.brut } / litres).coerceIn(0.0, 1.0)

    private fun garde() {
        ecrit = brut
        memoire?.ecrit(CLE, (listOf("$reel,$brut") + trajets.map { "${it.trajet},${it.reel},${it.brut}" }).joinToString("\n"))
    }

    fun oublie() { reel = 0.0; brut = 0.0; trajets.clear(); avant = null; ecrit = 0.0; memoire?.ecrit(CLE, null) }

    companion object {
        const val CLE = "can.etalon"
        /** Environ deux kilomètres. */
        const val LITRES_MIN = 0.12
        const val LITRES_MAX = 5.0
        const val VITESSE_MIN = 10.0
        const val PAS_MAX_MS = 3_000L
        private const val ECRIT = 0.02
        private const val TRAJETS = 6
    }
}

/**
 * Le kilométrage rattrapé : les deux trajets que la voiture compte, même sans Igor. Ce qu'ils ont avancé de plus que
 * le compteur d'Igor manquait. Un trajet remis à zéro avance moins : l'autre prend le relais. Jamais de correction à la baisse.
 */
class RattrapageKm(private val memoire: Memoire? = null) {
    private class Repere(val trajet: Double, val compte: Double)
    private val reperes = arrayOfNulls<Repere>(2)

    init {
        memoire?.lit(CLE)?.split(';')?.forEachIndexed { i, s ->
            val c = s.split(',').map { it.toDoubleOrNull()?.takeIf(Double::isFinite) }
            if (i < 2 && c.size == 2 && c[0] != null && c[1] != null) reperes[i] = Repere(c[0]!!, c[1]!!)
        }
    }

    /** Les kilomètres manqués depuis la dernière lecture ; null : aucun. [compte] : ceux qu'Igor a comptés en tout. */
    fun recoit(v: ValeursBord, compte: Double): Double? {
        val d = listOf(v.trajet2?.distanceKm, v.trajet3?.distanceKm)
        var manque = 0.0; var change = false
        for (i in 0..1) {
            val n = d[i] ?: continue; val r = reperes[i]
            if (r == null || n < r.trajet || compte < r.compte) { reperes[i] = Repere(n, compte); change = true; continue }
            manque = maxOf(manque, (n - r.trajet) - (compte - r.compte))
        }
        val bon = manque.takeIf { it in SEUIL_KM..MAX_KM }
        if (manque >= SEUIL_KM) { for (i in 0..1) d[i]?.let { reperes[i] = Repere(it, compte) }; change = true }
        if (change) memoire?.ecrit(CLE, reperes.joinToString(";") { it?.let { r -> "${r.trajet},${r.compte}" } ?: "" })
        return bon
    }

    fun oublie() { reperes.fill(null); memoire?.ecrit(CLE, null) }

    companion object {
        const val CLE = "can.km"
        /** La voiture arrondit au kilomètre, et la distance d'Igor est intégrée. */
        const val SEUIL_KM = 3.0
        const val MAX_KM = 5_000.0

        /**
         * Le kilométrage à donner à la maison : sans le trajet en cours, qu'elle ajoutera elle-même. Null : plus tard, tant
         * qu'un trajet fini peut ne pas y être compté.
         */
        fun pourLaMaison(vivant: Double?, trajetEnCoursKm: Double, fileVide: Boolean, enDirect: Boolean, finDernier: Long?, maintenant: Long): Int? =
            if (vivant == null || !fileVide || !enDirect || finDernier != null && maintenant - finDernier < 10 * 60_000L) null
            else (vivant - trajetEnCoursKm).toInt().takeIf { it in 0..2_000_000 }
    }
}
