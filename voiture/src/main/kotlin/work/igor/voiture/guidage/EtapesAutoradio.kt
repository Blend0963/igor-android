package work.igor.voiture.guidage

import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.GesteTrajetWire

/**
 * La fenêtre « Étapes » de l'autoradio (croquis 152) : chaque bouton devient l'ordre des étapes envoyé au téléphone
 * ([GesteTrajet.Etapes]), vu sur la liste de [n] étapes que la trame montrait. Le téléphone refuse si sa liste a changé
 * entre-temps. Null : rien à envoyer (bord de la liste). Pur.
 */
object EtapesAutoradio {
    fun monte(n: Int, i: Int): GesteTrajet.Etapes? = echange(n, i, i - 1)
    fun descend(n: Int, i: Int): GesteTrajet.Etapes? = echange(n, i, i + 1)
    fun retire(n: Int, i: Int): GesteTrajet.Etapes? = if (i in 0 until n) GesteTrajet.Etapes(n, (0 until n).filter { it != i }) else null
    fun auto(n: Int): GesteTrajet.Etapes = GesteTrajet.Etapes(n, null)
    fun peutAjouter(n: Int): Boolean = n < GesteTrajetWire.MAX_ETAPES

    private fun echange(n: Int, i: Int, j: Int): GesteTrajet.Etapes? {
        if (i !in 0 until n || j !in 0 until n) return null
        val ordre = (0 until n).toMutableList()
        ordre[i] = j; ordre[j] = i
        return GesteTrajet.Etapes(n, ordre)
    }
}
