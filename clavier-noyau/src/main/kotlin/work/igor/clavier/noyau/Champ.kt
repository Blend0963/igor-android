package work.igor.clavier.noyau

/*
 * Croquis 73 — ce que le clavier sait du champ où il écrit, et ce qu'il s'autorise. Un clavier voit tout ce qu'on
 * tape : la règle d'or est que rien de la frappe ne part jamais sur le réseau (garantie par l'absence de permission
 * Internet dans l'application, pas par ce code). Ici, en plus, le champ décide ce qui est MONTRÉ et APPRIS.
 *
 * Le clavier lit le champ par `EditorInfo` côté Android ; on le résume ici en booléens purs, pour décider sans Android.
 * - Mot de passe (InputType password, visible ou non) : l'œil se ferme, pas de suggestions, rien d'appris, pas
 *   d'émojis proposés, pas de dictée, pas de presse-papier.
 * - « Ne pas apprendre » (IME_FLAG_NO_PERSONALIZED_LEARNING) : rien d'appris, pas de suggestions apprises.
 * - Numérique : le pavé de douze touches.
 */

/** Le champ, résumé. [action] : le nom que l'application demande au Valider. */
data class Champ(
    val motDePasse: Boolean = false,
    val numerique: Boolean = false,
    val pasDApprentissage: Boolean = false,
    val action: ActionValider = ActionValider.Retour,
)

/** Ce que le clavier s'autorise dans ce champ. Tout est faux dans un mot de passe (sauf « œil fermé »). */
data class ReglesChamp(
    val suggestions: Boolean,
    val apprentissage: Boolean,
    val emojisProposes: Boolean,
    val dictee: Boolean,
    val pressePapier: Boolean,
    val oeilOuvert: Boolean,
    val paveNumerique: Boolean,
) {
    /** L'œil se ferme dans un mot de passe (« Igor ne regarde pas »). */
    val oeilFerme: Boolean get() = !oeilOuvert
}

object Securite {
    /**
     * Ce qui est permis dans ce champ. Dans un mot de passe, tout est coupé : ni suggestions, ni apprentissage, ni
     * émojis proposés, ni dictée, ni presse-papier, et l'œil se ferme. Un champ « ne pas apprendre » garde la frappe
     * mais n'apprend rien et ne propose pas de suggestions apprises.
     */
    fun regles(champ: Champ): ReglesChamp {
        if (champ.motDePasse) return ReglesChamp(
            suggestions = false, apprentissage = false, emojisProposes = false,
            dictee = false, pressePapier = false, oeilOuvert = false, paveNumerique = champ.numerique,
        )
        return ReglesChamp(
            suggestions = !champ.pasDApprentissage,
            apprentissage = !champ.pasDApprentissage,
            emojisProposes = true,
            dictee = true,
            pressePapier = true,
            oeilOuvert = true,
            paveNumerique = champ.numerique,
        )
    }
}
