package work.igor.clavier.ui

import work.igor.clavier.ipc.SuggestionIgor
import work.igor.clavier.noyau.ActionValider
import work.igor.clavier.noyau.Disposition
import work.igor.clavier.noyau.EtatDictee
import work.igor.clavier.noyau.EtatFrappe
import work.igor.clavier.noyau.ReglesChamp
import work.igor.clavier.noyau.Saisie

/*
 * Tout ce que la vue du clavier doit dessiner, posé à plat et immuable. Le service le calcule à partir du champ
 * (EditorInfo), de la vitesse (en roulant), des réglages et de ce que l'application Igor a renvoyé. Les captures le
 * fabriquent directement, sans service ni réseau.
 */
data class VueClavier(
    val disposition: Disposition,
    val regles: ReglesChamp,
    val frappe: EtatFrappe = EtatFrappe(),
    val saisie: Saisie = Saisie.Clavier,
    val nuit: Boolean = false,
    val igorDisponible: Boolean = false,
    /** Les trois mots pendant la frappe (le plus probable au milieu), ou vide. */
    val mots: List<String> = emptyList(),
    /** Les émojis proposés pendant la frappe (barre de suggestions), ou vide. */
    val emojis: List<String> = emptyList(),
    /** Les suggestions d'Igor quand le champ est vide (lieux, contacts, récents), ou vide. */
    val suggestionsIgor: List<SuggestionIgor> = emptyList(),
    /** Les trois propositions d'Igor en roulant, et dans la colonne de B. */
    val propositions: List<String> = emptyList(),
    val dictee: EtatDictee = EtatDictee.Repos,
    /** Un champ de numéro : le pavé de douze touches. */
    val paveNumerique: Boolean = false,
    /** Le nom que l'application demande au Valider (Aller, Chercher, Envoyer, Suivant, OK). */
    val action: ActionValider = ActionValider.Chercher,
) {
    val palette: Palette get() = Da.palette(nuit)
    val motDePasse: Boolean get() = !regles.oeilOuvert
    val enRoulant: Boolean get() = saisie == Saisie.Voix
}
