package work.igor.telephone.coeur

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import work.igor.telephone.OuvertureDemandee

/**
 * Ce qu'une notification, un widget ou un lien demande d'ouvrir dans l'écran d'Igor (une note, l'agenda).
 * Une demande se sert UNE fois : servie, elle est oubliée, sinon elle se rejouerait à la prochaine ouverture
 * de l'écran (bug du 21 déc. : « Discussions » ramenait sur l'Agenda).
 */
class DemandesCoeur {
    var enAttente by mutableStateOf<OuvertureDemandee?>(null)
        private set

    fun demander(o: OuvertureDemandee) { enAttente = o }

    /** La page l'a appliquée ; une demande plus récente reste en attente. */
    fun servie(o: OuvertureDemandee) { if (enAttente?.n == o.n) enAttente = null }

    /** Le bouton « Discussions » : les fils, rien d'autre. */
    fun ouvrirFils() { enAttente = null }
}
