package work.igor.commun.explorer.guidage

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Les péages le long d'un parcours, avec leur prix (croquis 147, A) : les gares de HERE (`toll_gares`) quand igor-geo
 * les donne, placées sur la trace (300 m au plus) ; sinon l'entrée de chaque portion à péage (sans prix) et sa sortie
 * avec l'estimation du téléphone (≈ 0,10 € par km de la portion, arrondi au demi-euro, « ≈ »).
 */
object PrixPeages {
    /** Un péage placé : [a] mètres depuis le départ, son nom, son prix (null : inconnu) et si ce prix est estimé. */
    data class Peage(val a: Double, val nom: String, val prix: Double?, val estime: Boolean)

    const val PRES_M = 300.0
    const val EUROS_PAR_KM = 0.10

    fun peages(p: Parcours): List<Peage> {
        val r = p.itineraire
        if (r.garesPeage.isNotEmpty()) {
            return r.garesPeage.mapNotNull { g ->
                val a = p.aLongDe(g.position, PRES_M) ?: return@mapNotNull null
                Peage(a, g.nom.ifBlank { "péage" }, g.eur, false)
            }.sortedBy { it.a }
        }
        return r.peages.flatMap { s ->
            val de = p.aIndice(s.debut)
            val a = p.aIndice(s.fin)
            val km = (a - de) / 1000
            val prix = if (km > 0.5) max(0.5, (km * EUROS_PAR_KM * 2).roundToInt() / 2.0) else null
            listOf(Peage(de, "péage", null, false), Peage(a, "péage", prix, prix != null))
        }.sortedBy { it.a }
    }

    /** Le prix écrit sous le péage : « 8,40 € », « ≈ 8,50 € », ou vide. */
    fun etiquette(prix: Double?, estime: Boolean?): String =
        prix?.let { (if (estime == true) "≈ " else "") + Choix.euros(it) }.orEmpty()
}
