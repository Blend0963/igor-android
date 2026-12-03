package work.igor.commun

/**
 * La rangée d'onglets qui défile : où la mettre pour que l'onglet choisi soit
 * entièrement visible, avec un peu de marge pour deviner ses voisins. Les
 * positions sont celles du contenu de la rangée (pixels), [scroll] le
 * défilement actuel, [viewport] la largeur visible, [max] le défilement le plus
 * grand. Rien ne bouge quand l'onglet est déjà en vue.
 */
object TabScroll {
    fun target(scroll: Int, viewport: Int, max: Int, start: Int, end: Int, margin: Int): Int {
        val want = when {
            // Plus large que la rangée : son début.
            end - start + 2 * margin > viewport -> start - margin
            start - margin < scroll -> start - margin
            end + margin > scroll + viewport -> end + margin - viewport
            else -> scroll
        }
        return want.coerceIn(0, max.coerceAtLeast(0))
    }
}
