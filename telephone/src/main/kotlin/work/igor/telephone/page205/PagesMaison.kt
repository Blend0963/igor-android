package work.igor.telephone.page205

import work.igor.commun.ecran.RolePage

/** Les vues de la maison redessinées. null : la page d'avant, telle quelle. */
internal fun vuesDeLaMaison(r: RolePage): VueRedessinee? = when (r) {
    RolePage.ACCUEIL -> { v, e, l -> PageAccueil(v, e, l) }
    RolePage.MAISON -> { v, e, l -> PageMaison(v, e, l) }
    RolePage.MUSIQUE -> { v, e, l -> PageMusique(v, e, l) }
    RolePage.SECURITE -> { v, e, l -> PageSecurite(v, e, l) }
    // Au téléphone du propriétaire, le homelab ; partout ailleurs, la page des machines d'avant.
    RolePage.MACHINES -> { v, e, l -> work.igor.telephone.page205.homelab.PageHomelab(v, e, l) }
    else -> null
}
