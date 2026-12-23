package work.igor.telephone

import android.view.View
import work.igor.theme.Retour

/**
 * Les vibrations de l'application : les noms d'origine, gardés pour leurs appels, qui passent tous par le point d'entrée
 * unique du socle ([Retour], croquis 176). Un bouton n'a rien à demander : l'appui d'Igor joue son coup tout seul
 * ([work.igor.theme.AppuiIgor]). [touch] est ce même coup, pour ce qui n'est
 * pas un `clickable` (une pièce du plan). Les barres ont leurs crans ([work.igor.theme.CransBarre]).
 */
object Haptics {
    fun touch(v: View) = Retour(v).appui()
    fun long(v: View) = Retour(v).appuiLong()
    fun refused(v: View) = Retour(v).refus()
}
