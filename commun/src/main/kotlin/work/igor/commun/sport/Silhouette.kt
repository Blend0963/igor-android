package work.igor.commun.sport

import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.PlaceCasier

/**
 * La silhouette du casier (croquis 148, planche E) : ce que le personnage porte, place par place du corps.
 * Pour chaque place, l'objet non retiré le plus utilisé ; un objet usé (usure ≥ 100 %) est nommé dans la phrase.
 */
class Silhouette private constructor(val porte: Map<PlaceCasier, ObjetCasier?>) {
    val portes: Int get() = porte.values.count { it != null }

    private val uses: List<PlaceCasier> get() = PLACES.filter { (porte[it]?.usurePct ?: 0.0) >= 100.0 }

    val phrase: String get() {
        val u = uses
        return when {
            portes == 0 -> "Casier vide : rien à porter"
            u.isEmpty() -> "$portes objet${if (portes > 1) "s" else ""} porté${if (portes > 1) "s" else ""}, aucun usé"
            else -> "${u.size} objet${if (u.size > 1) "s" else ""} usé${if (u.size > 1) "s" else ""} : " + u.joinToString(", ") { it.nom.lowercase() }
        }
    }

    /** « TÊTE » puis, s'il est porté, la marque de l'objet (sinon son nom), en capitales. */
    fun etiquette(p: PlaceCasier): String {
        val o = porte[p] ?: return p.nom.uppercase()
        return p.nom.uppercase() + "\n" + (o.marque?.takeIf { it.isNotBlank() } ?: o.nom).uppercase()
    }

    companion object {
        /** Les places du corps, dans l'ordre de la planche (de la tête aux pieds). */
        val PLACES = listOf(PlaceCasier.TETE, PlaceCasier.HAUT, PlaceCasier.SAC, PlaceCasier.MAINS, PlaceCasier.MONTRE,
            PlaceCasier.BATONS, PlaceCasier.BAS, PlaceCasier.PIEDS)

        fun de(casier: List<ObjetCasier>): Silhouette =
            Silhouette(PLACES.associateWith { p -> casier.filter { !it.retire && it.place == p }.maxByOrNull { it.km + it.heures } })
    }
}
