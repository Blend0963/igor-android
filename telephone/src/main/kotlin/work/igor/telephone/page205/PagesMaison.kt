package work.igor.telephone.page205

import work.igor.commun.ecran.RolePage

/** Les vues de la maison redessinées. null : la page d'avant, telle quelle. */
internal fun vuesDeLaMaison(r: RolePage): VueRedessinee? = when (r) {
    RolePage.ACCUEIL -> { v, e, l -> PageAccueil(v, e, l) }
    RolePage.MAISON -> { v, e, l -> PageMaison(v, e, l) }
    else -> null
}
