package work.igor.clavier.noyau

/*
 * Croquis 73, faisabilité : le clavier d'origine est gardé en secours. Ne JAMAIS empêcher de revenir au clavier
 * système — sans aucun clavier, plus moyen de taper un mot de passe Wi-Fi. Le clavier d'Igor offre donc toujours,
 * dans tous ses états, un moyen de rendre la main : le sélecteur de clavier d'Android.
 *
 * Côté Android, l'action est `InputMethodManager.showInputMethodPicker()` (ou `switchToPreviousInputMethod()`). Ici,
 * on garde seulement la règle : l'action de repli est toujours présente, quel que soit l'état. Une fonction pure et
 * un essai qui le vérifie pour chaque état empêchent qu'une refonte la retire par mégarde.
 */

/** Les états du clavier qui pourraient, par erreur, cacher le repli. */
enum class EtatClavierVisible { Lettres, Majuscule, Accents, Chiffres, Dictee, EnRoulant, MotDePasse, MotDePasseEnRoulant, PaveNumerique, Nuit, HorsLigne }

object Repli {
    /** Le repli vers le clavier système est toujours offert : aucun état ne le retire. */
    fun offreReplisClavierSysteme(@Suppress("UNUSED_PARAMETER") etat: EtatClavierVisible): Boolean = true
}
