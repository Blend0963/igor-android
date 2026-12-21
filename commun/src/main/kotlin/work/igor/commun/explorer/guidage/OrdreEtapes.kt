package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.PointGeo

/**
 * L'ordre des étapes (croquis 152) : celui qui fait le moins de chemin à vol d'oiseau, de la position à la destination
 * en passant par toutes les étapes. Trois étapes au plus (le service route) : six ordres essayés, rien de plus.
 * À égalité, l'ordre donné l'emporte. Pur.
 */
object OrdreEtapes {
    /** Au-delà, l'ordre donné reste (on n'essaie pas 5 040 ordres sur un téléphone pour un cas qui n'existe pas). */
    const val MAX_ESSAIS = 5

    fun <T> auMoinsDeChemin(depuis: PointGeo?, etapes: List<T>, destination: PointGeo, position: (T) -> PointGeo): List<T> {
        if (depuis == null || etapes.size < 2 || etapes.size > MAX_ESSAIS) return etapes
        fun longueur(ordre: List<T>): Double {
            var d = 0.0
            var de: PointGeo = depuis
            for (e in ordre) { val p = position(e); d += Geodesie.distance(de, p); de = p }
            return d + Geodesie.distance(de, destination)
        }
        var meilleur = etapes
        var plusCourt = longueur(etapes)
        for (o in permutations(etapes)) {
            val l = longueur(o)
            if (l < plusCourt - 1.0) { meilleur = o; plusCourt = l }
        }
        return meilleur
    }

    /** L'étape [i] monte ([sens] −1) ou descend (+1) d'un rang ; aux bords ou hors de la liste, rien ne bouge. */
    fun <T> deplace(etapes: List<T>, i: Int, sens: Int): List<T> {
        val j = i + sens
        if (i !in etapes.indices || j !in etapes.indices || i == j) return etapes
        return etapes.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
    }

    private fun <T> permutations(l: List<T>): List<List<T>> =
        if (l.size <= 1) listOf(l) else l.indices.flatMap { i -> permutations(l.filterIndexed { k, _ -> k != i }).map { listOf(l[i]) + it } }
}
