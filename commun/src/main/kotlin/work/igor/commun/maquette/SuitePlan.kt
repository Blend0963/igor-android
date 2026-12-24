package work.igor.commun.maquette

/** Que faire de la réponse du site à `GET /site/app/toile/plan` ; la copie gardée ne sert que quand le site ne répond pas. */
sealed interface SuitePlan {
    /** Un plan : à montrer, et [texte] à garder pour la prochaine fois. */
    data class Voici(val plan: PlanMaison, val texte: String, val rev: String = "", val modifiable: Boolean = false) : SuitePlan
    /** Pas de plan, ou plus le droit de le lire, ou un site qui ne le propose pas : rien à montrer, et la copie est effacée. */
    data object Aucun : SuitePlan
    /** Le site ne répond pas, ou répond autre chose : on garde ce qu'on a. */
    data object Garde : SuitePlan

    companion object {
        const val CHEMIN = "/site/app/toile/plan"
        /** Le plan est redemandé au plus toutes les 10 minutes : il change quand on place une lampe sur le mur. */
        const val RELIRE_MS = 10 * 60_000L

        fun de(statut: Int, corps: String): SuitePlan = when (statut) {
            200 -> PlanMaison.lis(corps).let { l -> if (l == null) Garde else l.plan?.let { Voici(it, corps, l.rev, l.modifiable) } ?: Aucun }
            403, 404 -> Aucun
            else -> Garde
        }
    }
}
