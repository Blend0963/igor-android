package work.igor.telephone

import android.view.View
import work.igor.theme.Retour

/**
 * Les vibrations de l'application : les noms d'origine, gardés pour leurs appels, qui passent tous par le point d'entrée
 * unique du socle ([Retour], croquis 176). Les motifs n'ont pas changé : un toucher confirme, un appui long, un refus.
 */
object Haptics {
    fun touch(v: View) = Retour(v).confirme()
    fun long(v: View) = Retour(v).appuiLong()
    fun refused(v: View) = Retour(v).refus()
    /** Un curseur sous le doigt, de [avant] à [apres] (de 0 à 1) : un cran s'il en franchit un, la butée s'il y arrive. */
    fun slider(v: View, avant: Float, apres: Float) = Retour(v).curseur(avant, apres)
}
