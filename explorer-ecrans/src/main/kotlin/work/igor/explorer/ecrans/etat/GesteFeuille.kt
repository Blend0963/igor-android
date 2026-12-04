package work.igor.explorer.ecrans.etat

/**
 * Le geste qui fait descendre un panneau (feuille) : le panneau suit le doigt, et quand le doigt lâche il se ferme
 * ou revient à sa place. Tout est en pixels ; [densite] (pixels par dp) ramène les seuils à la taille de l'écran.
 * Sans Compose : essayé tel quel (GesteFeuilleTest).
 */
object GesteFeuille {
    /** Lâché plus bas que cette part de la hauteur du panneau : il se ferme. */
    const val PART_DISTANCE = 0.3f
    /** … sans jamais demander plus que cette distance (un grand panneau se ferme aussi d'un geste court). */
    const val DISTANCE_MAX_DP = 160f
    /** Un coup de doigt vers le bas plus vif que cela ferme, même de peu ; vers le haut, il remet le panneau en place. */
    const val VITESSE_DP_S = 700f
    /** En dessous de ce déplacement, un coup de doigt ne compte pas (un toucher qui tremble ne ferme rien). */
    const val DISTANCE_MIN_DP = 12f

    /**
     * Le décalage du panneau après un déplacement du doigt de [delta] : jamais au-dessus de sa place (0), jamais plus
     * bas que sa hauteur.
     */
    fun tire(decalage: Float, delta: Float, hauteur: Float): Float = (decalage + delta).coerceIn(0f, hauteur.coerceAtLeast(0f))

    /**
     * Ce que le contenu laisse au panneau avant de défiler : rien tant que le panneau est à sa place ; s'il est
     * descendu et que le doigt remonte ([delta] négatif), le panneau remonte d'abord. Rend la part prise (≤ 0).
     */
    fun avantLeContenu(decalage: Float, delta: Float): Float = if (delta < 0f && decalage > 0f) delta.coerceAtLeast(-decalage) else 0f

    /**
     * Ce que le panneau prend de ce que le contenu n'a pas pu défiler : le reste vers le bas ([reste] positif, le
     * contenu est en haut), et seulement sous le doigt ([doigt]) : l'élan d'un défilement ne ferme pas le panneau.
     */
    fun apresLeContenu(reste: Float, doigt: Boolean): Float = if (doigt && reste > 0f) reste else 0f

    /** Le doigt lâche à [decalage] px sous sa place, à [vitesse] px/s (positive vers le bas) : faut-il fermer ? */
    fun ferme(decalage: Float, hauteur: Float, vitesse: Float, densite: Float): Boolean {
        if (decalage <= 0f || hauteur <= 0f) return false
        val d = densite.coerceAtLeast(0.1f)
        val vif = VITESSE_DP_S * d
        if (vitesse <= -vif) return false
        if (vitesse >= vif && decalage >= DISTANCE_MIN_DP * d) return true
        return decalage >= minOf(hauteur * PART_DISTANCE, DISTANCE_MAX_DP * d)
    }
}
