package work.igor.telephone.page205

import work.igor.commun.ecran.RolePage

/** Les vues de la maison redessinées : Notifications, Bourse, Banque… (la suite du croquis). null : la page d'avant, telle quelle. */
internal fun vuesSuite(r: RolePage): VueRedessinee? = when (r) {
    RolePage.NOTIFICATIONS -> { v, env, _ -> VueNotifications(v, env) }
    else -> null
}
