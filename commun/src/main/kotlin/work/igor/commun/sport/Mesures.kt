package work.igor.commun.sport

import work.igor.commun.montre.Arret
import work.igor.commun.montre.Formats
import work.igor.commun.montre.ModeCouleur
import work.igor.commun.montre.Zones
import work.igor.commun.montre.arretsDe
import work.igor.commun.montre.normalise
import work.igor.commun.montre.trace
import work.igor.commun.montre.valeurs
import work.igor.commun.montre.vitesses
import work.igor.connect.contrat.Flux
import kotlin.math.roundToInt

/**
 * La mesure qui colore le tracé de la carte Sport (croquis 95) : allure, pouls, altitude, vitesse, puissance, pente.
 * Les couleurs sont celles de [work.igor.commun.montre.Coloration] (palette d'Igor, du froid au chaud).
 */
enum class Mesure(val titre: String) {
    Allure("Allure"), Pouls("Pouls"), Altitude("Altitude"), Vitesse("Vitesse"), Puissance("Puissance"), Pente("Pente");

    companion object {
        /**
         * La mesure par défaut d'un sport (choix du 11 décembre 2026) : l'allure pour la course et la marche, le pouls
         * pour le vélo, l'altitude pour la randonnée, la vitesse pour le reste.
         */
        fun defaut(sport: String): Mesure = when (sport) {
            "course", "trail", "marche" -> Allure
            "velo", "vtt" -> Pouls
            "randonnee" -> Altitude
            else -> Vitesse
        }
    }
}

object MesuresSport {
    /** L'ordre de repli quand la mesure voulue manque à la séance. */
    private val REPLI = listOf(Mesure.Allure, Mesure.Vitesse, Mesure.Pouls, Mesure.Altitude, Mesure.Pente, Mesure.Puissance)

    /** Les valeurs de 0 (froid) à 1 (chaud) de chaque point du flux ; null là où la mesure manque. */
    fun valeurs(flux: Flux, m: Mesure, zones: Zones): List<Double?> = when (m) {
        Mesure.Allure, Mesure.Vitesse -> valeurs(flux, ModeCouleur.Allure, zones)
        Mesure.Pouls -> valeurs(flux, ModeCouleur.Effort, zones)
        Mesure.Altitude -> valeurs(flux, ModeCouleur.Altitude, zones)
        Mesure.Pente -> valeurs(flux, ModeCouleur.Pente, zones)
        Mesure.Puissance -> normalise(colonne(flux, flux.puissance).map { it?.toDouble() }, 0.05, 0.95)
    }

    /** Les arrêts du dégradé (« line-gradient ») ; vide sans tracé ou sans la mesure. */
    fun arrets(flux: Flux, m: Mesure, zones: Zones): List<Arret> = arretsDe(flux, valeurs(flux, m, zones))

    /** Les mesures que la séance permet de dessiner (un tracé, et la mesure en au moins un point du tracé). */
    fun disponibles(flux: Flux, zones: Zones = Zones(Zones.MAX_DEFAUT)): List<Mesure> {
        val tr = trace(flux)
        if (tr.size < 2) return emptyList()
        return Mesure.entries.filter { m -> valeurs(flux, m, zones).let { v -> tr.any { v.getOrNull(it.index) != null } } }
    }

    /** La mesure voulue si la séance l'a, sinon la première qu'elle a ; la voulue s'il n'y en a aucune. */
    fun retenue(flux: Flux, voulue: Mesure): Mesure {
        val d = disponibles(flux)
        return if (voulue in d) voulue else REPLI.firstOrNull { it in d } ?: voulue
    }

    /** Les deux bouts de la légende (froid, chaud), écrits pour la personne. */
    fun legende(flux: Flux, m: Mesure, zones: Zones): Pair<String, String> {
        fun q(c: List<Double?>, bas: Double, haut: Double): Pair<Double, Double>? {
            val t = c.filterNotNull().sorted()
            if (t.isEmpty()) return null
            return t[((t.size - 1) * bas).toInt()] to t[((t.size - 1) * haut).toInt()]
        }
        val vide = "" to ""
        return when (m) {
            Mesure.Allure -> q(vitesses(flux), 0.05, 0.95)?.let { (a, b) -> (allure(a) ?: "") to (allure(b) ?: "") } ?: vide
            Mesure.Vitesse -> q(vitesses(flux), 0.05, 0.95)?.let { (a, b) -> "${(a * 3.6).roundToInt()} km/h" to "${(b * 3.6).roundToInt()} km/h" } ?: vide
            Mesure.Pouls -> Zones.NOMS.first() to Zones.NOMS.last()
            Mesure.Altitude -> q(colonne(flux, flux.alt), 0.0, 1.0)?.let { (a, b) -> "${Formats.entier(a.roundToInt())} m" to "${Formats.entier(b.roundToInt())} m" } ?: vide
            Mesure.Puissance -> q(colonne(flux, flux.puissance).map { it?.toDouble() }, 0.05, 0.95)?.let { (a, b) -> "${a.roundToInt()} W" to "${b.roundToInt()} W" } ?: vide
            Mesure.Pente -> "−10 %" to "+10 %"
        }
    }

    /** La couleur de ce qui reste à parcourir pendant le survol : un gris pâle de la palette d'Igor. */
    const val RESTE = 0xFF6B665E

    /**
     * Les arrêts du survol (croquis 95, planche 1, écran 3) : la partie parcourue garde ses couleurs, celle qui reste
     * jusqu'à l'arrivée est pâle ([RESTE]). Les fractions restent strictement croissantes.
     */
    fun parcourus(arrets: List<Arret>, f: Double): List<Arret> {
        if (arrets.isEmpty()) return listOf(Arret(0.0, RESTE), Arret(1.0, RESTE))
        val x = f.coerceIn(0.0, 1.0)
        val avant = arrets.filter { it.fraction < x }
        val ici = work.igor.commun.montre.Coloration.a(arrets, x)
        val coupe = if (x <= 0.0) listOf(Arret(0.0, RESTE)) else avant + Arret(x, ici)
        val apres = (x + 1e-6).takeIf { it < 1.0 }?.let { listOf(Arret(it, RESTE), Arret(1.0, RESTE)) } ?: emptyList()
        return coupe + apres.filter { it.fraction > coupe.last().fraction }
    }

    /** L'allure d'une vitesse (m/s) à la façon des montres de sport : « 5'04" » ; null à l'arrêt. */
    fun allure(vitesse: Double?): String? {
        if (vitesse == null || vitesse < 0.3) return null
        val s = (1000 / vitesse).roundToInt()
        return "%d'%02d\"".format(s / 60, s % 60)
    }

    private fun <T> colonne(flux: Flux, c: List<T?>): List<T?> = if (c.size == flux.t.size) c else List(flux.t.size) { null }
}
