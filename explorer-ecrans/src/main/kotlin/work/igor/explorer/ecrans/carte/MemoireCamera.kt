package work.igor.explorer.ecrans.carte

import work.igor.commun.explorer.MouvementCarte

/**
 * La vue d'avant un vol (croquis 164, planche D : « Retour : le même mouvement à l'envers, jusqu'à la vue d'avant ») :
 * gardée au premier vol (un deuxième vol enchaîné ne la remplace pas), rendue une seule fois avec le mouvement de l'aller.
 */
class MemoireCamera {
    private var gardee: Pair<CameraCarte, MouvementCarte>? = null

    /** Garde [c] (null : la carte ne la connaît pas, rien) si aucune vue n'est déjà gardée. */
    fun garde(c: CameraCarte?, m: MouvementCarte) { if (gardee == null && c != null) gardee = c to m }

    /** La vue gardée et son mouvement, oubliés aussitôt ; null s'il n'y en a pas. */
    fun rends(): Pair<CameraCarte, MouvementCarte>? = gardee.also { gardee = null }

    fun oublie() { gardee = null }
}
