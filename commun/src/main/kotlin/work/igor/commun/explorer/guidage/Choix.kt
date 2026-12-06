package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Itineraire
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Ce qu'on peut éviter (avoid_types de TomTom), dans l'ordre des puces du site. */
enum class Evitement(val cle: String, val puce: String) {
    AUTOROUTES("motorways", "Éviter autoroutes"),
    PEAGES("tollRoads", "Éviter péages"),
    FERRIES("ferries", "Éviter ferries"),
    ZFE("lowEmissionZones", "Éviter ZFE"),
}

/** Comment on voyage (mode du service route). */
enum class ModeTrajet(val cle: String, val nom: String, val picto: String) {
    VOITURE("car", "Voiture", "car"),
    A_PIED("pedestrian", "À pied", "walk"),
    VELO("bicycle", "À vélo", "bike"),
    TRANSPORTS("transit", "Transports", "bus"),
}

/** Une demande d'itinéraire du tableau des choix : son libellé, ce qu'elle évite, le plus court ou le plus rapide. */
data class Demande(val libelle: String, val evite: List<String>, val plusCourt: Boolean = false)

/** Un choix proposé : la demande et sa route. */
data class Option(val libelle: String, val evite: List<String>, val plusCourt: Boolean, val route: Itineraire)

/** Le coût d'un trajet en voiture (routeCost) : un inconnu reste inconnu (null), jamais inventé ; « ≈ » si estimé. */
data class Cout(val litres: Double, val prixLitre: Double?, val carburant: Double?, val peage: Double?, val estime: Boolean) {
    val total: Double? get() = if (carburant != null && peage != null) carburant + peage else null
}

/** Le tableau des itinéraires (chooseRoute, routeCost, gpsLegsLabel). */
object Choix {
    /** La consommation par défaut du site (consumption), en L/100 km. */
    const val CONSOMMATION = 6.5
    /**
     * Le départ automatique du téléphone : le choisi (le premier sans geste, sinon le dernier touché) part au bout de
     * 10 s, compté à l'écran (le site : 12 s, sans compte ; 25 s quand l'autoradio peut aussi choisir).
     */
    const val DELAI_CHOIX_MS = 10_000L

    /** En voiture : le plus rapide, le plus court, sans autoroute, sans péage, sans ZFE (sauf ce qu'on évite déjà). */
    fun demandes(evites: List<String>): List<Demande> {
        val d = mutableListOf(Demande("Le plus rapide", evites), Demande("Le plus court", evites, plusCourt = true))
        if (Evitement.AUTOROUTES.cle !in evites) d += Demande("Sans autoroute", evites + Evitement.AUTOROUTES.cle)
        if (Evitement.PEAGES.cle !in evites) d += Demande("Sans péage", evites + Evitement.PEAGES.cle)
        if (Evitement.ZFE.cle !in evites) d += Demande("Sans ZFE", evites + Evitement.ZFE.cle)
        return d
    }

    /** Les réponses, sans les doublons (même chemin : 200 m ou 1 % de longueur, et moins d'une minute d'écart). */
    fun options(demandes: List<Demande>, routes: List<Itineraire?>): List<Option> {
        val out = mutableListOf<Option>()
        demandes.forEachIndexed { i, d ->
            val r = routes.getOrNull(i) ?: return@forEachIndexed
            val pareil = out.any { abs(it.route.distanceM - r.distanceM) < max(200.0, r.distanceM * 0.01) && abs(it.route.dureeS - r.dureeS) < 60 }
            if (!pareil) out += Option(d.libelle, d.evite, d.plusCourt, r)
        }
        return out
    }

    /** Hors voiture : les variantes d'une seule demande, nommées par leurs lignes (« bus 73 · RER A »). */
    fun optionsSansVoiture(mode: ModeTrajet, routes: List<Itineraire>): List<Option> = routes.map {
        Option(libelleTransports(it).ifEmpty { mode.nom }, emptyList(), false, it)
    }

    fun libelleTransports(r: Itineraire): String =
        r.correspondances.filter { it.mode != "pedestrian" }.joinToString(" · ") { "${it.sorte} ${it.nom}".trim() }.take(40)

    /**
     * Le coût : carburant = longueur × consommation × prix du litre (celui donné, sinon la moyenne des stations autour) ;
     * péage = le prix de HERE, sinon ≈ 0,10 €/km de portion à péage (arrondi au demi-euro), sinon inconnu.
     */
    fun cout(r: Itineraire, prixLitre: Double?, consommation: Double = CONSOMMATION): Cout? {
        if (r.mode != "car") return null
        val litres = r.distanceM / 1000 * consommation / 100
        val carburant = prixLitre?.let { litres * it }
        var peage: Double? = r.peageEur ?: if (r.peages.isEmpty()) 0.0 else null
        var estime = false
        if (peage == null && r.trace.size > 1) {
            var km = 0.0
            val n = r.trace.size - 1
            for (p in r.peages) for (i in max(1, p.debut + 1)..minOf(n, p.fin)) km += Geodesie.distance(r.trace[i - 1], r.trace[i]) / 1000
            if (km > 0.5) { peage = max(0.5, (km * 0.10 * 2).roundToInt() / 2.0); estime = true }
        }
        return Cout(litres, prixLitre, carburant, peage, estime)
    }

    /** La moyenne du gazole des stations autour (au-dessus de 0,50 €), ou null. */
    fun prixMoyen(prix: List<Double>): Double? = prix.filter { it.isFinite() && it > 0.5 }.takeIf { it.isNotEmpty() }?.average()

    fun euros(v: Double): String = "%.2f".format(Locale.ROOT, v).replace('.', ',') + " €"

    /** « péage ≈ 4,50 € + gazole 12,30 € = ≈ 16,80 € (+2,10 €) » : la ligne de coût d'un choix. */
    fun texteCout(c: Cout, premier: Cout?): String? {
        if (c.peage == null && c.carburant == null) return null
        val a = if (c.estime) "≈ " else ""
        val parts = mutableListOf(when { c.peage == null -> "avec péage"; c.peage > 0 -> "péage $a${euros(c.peage)}"; else -> "sans péage" })
        c.carburant?.let { parts += "gazole ${euros(it)}" }
        var t = parts.joinToString(" + ")
        c.total?.let { tot ->
            t += " = $a${euros(tot)}"
            val p = premier?.total
            if (premier != null && premier !== c && p != null && abs(tot - p) >= 0.5) t += " (${if (tot < p) "−" else "+"}${euros(abs(tot - p))})"
        }
        return t
    }
}
