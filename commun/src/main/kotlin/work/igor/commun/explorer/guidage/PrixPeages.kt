package work.igor.commun.explorer.guidage

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Les péages le long d'un parcours, avec leur prix (croquis 147, A) : les gares de HERE (`toll_gares`) quand igor-geo
 * les donne, placées sur la trace (300 m au plus) ; et, pour chaque portion à péage qu'aucune gare ne couvre, son
 * entrée (sans prix) et sa sortie avec l'estimation du téléphone (≈ 0,10 € par km, arrondi au demi-euro, « ≈ »).
 */
object PrixPeages {
    /** Un péage placé : [a] mètres depuis le départ, son nom, son prix (null : inconnu) et si ce prix est estimé. */
    data class Peage(val a: Double, val nom: String, val prix: Double?, val estime: Boolean)

    const val PRES_M = 300.0
    const val EUROS_PAR_KM = 0.10
    /** Une gare à moins d'1 km d'une portion à péage la couvre. */
    const val AUTOUR_M = 1_000.0

    fun peages(p: Parcours): List<Peage> {
        val r = p.itineraire
        val gares = r.garesPeage.mapNotNull { g ->
            val a = p.aLongDe(g.position, PRES_M) ?: return@mapNotNull null
            Peage(a, g.nom.ifBlank { "péage" }, g.eur, false)
        }
        // Une portion à péage sans aucune gare de HERE près d'elle (HERE l'a laissée faute de prix, ou ses gares sont
        // tombées loin de la trace) : son entrée et sa sortie estimée, comme sans HERE. Avant, une seule gare placée
        // faisait oublier toutes les autres portions (« certains péages n'apparaissent pas », 20 décembre 2026).
        val portions = r.peages.flatMap { s ->
            val de = p.aIndice(s.debut)
            val a = p.aIndice(s.fin)
            if (gares.any { it.a >= de - AUTOUR_M && it.a <= a + AUTOUR_M }) return@flatMap emptyList()
            val km = (a - de) / 1000
            val prix = if (km > 0.5) max(0.5, (km * EUROS_PAR_KM * 2).roundToInt() / 2.0) else null
            listOf(Peage(de, "péage", null, false), Peage(a, "péage", prix, prix != null))
        }
        // L'entrée d'un péage fermé (le ticket, sans prix : on paie à la sortie), sauf si une gare est déjà là.
        val entrees = r.entreesPeage.mapNotNull { e ->
            val a = p.aLongDe(e.position, PRES_M) ?: return@mapNotNull null
            if (gares.any { kotlin.math.abs(it.a - a) < PRES_M }) null else Peage(a, e.nom.ifBlank { "entrée de péage" }, null, false)
        }
        return (gares + entrees + portions).sortedBy { it.a }
    }

    /** Le prix du litre d'une aire : « 1,789 € », ou vide. */
    fun litre(prix: Double?): String = prix?.let { work.igor.commun.guidage.frise.Mots.virgule(it, 3) + " €" }.orEmpty()

    /** Le prix écrit sous le péage : « 8,40 € », « ≈ 8,50 € », ou vide. */
    fun etiquette(prix: Double?, estime: Boolean?): String =
        prix?.let { (if (estime == true) "≈ " else "") + Choix.euros(it) }.orEmpty()
}
