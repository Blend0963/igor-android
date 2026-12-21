package work.igor.telephone.coeur

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import work.igor.commun.Ouvre
import work.igor.telephone.ONGLET_AGENDA
import work.igor.telephone.ONGLET_NOTES
import work.igor.telephone.Ouverture
import work.igor.telephone.OuvertureDemandee

/**
 * Ce qu'une notification, un widget ou un lien demande d'ouvrir (une note, l'agenda), dans les onglets Notes et
 * Agenda du tableau (21 déc. : ils ne sont plus dans l'écran d'Igor). Deux temps, chacun consommé une fois :
 * [aMontrer] pour aller à l'onglet (l'écran principal), [enAttente] pour la page qui ouvre la note ou l'événement.
 * Une demande se sert UNE fois : servie, elle est oubliée, sinon elle se rejouerait à la prochaine ouverture
 * de l'écran (bug du 21 déc. : « Discussions » ramenait sur l'Agenda).
 */
class DemandesCoeur {
    var enAttente by mutableStateOf<OuvertureDemandee?>(null)
        private set

    var aMontrer by mutableStateOf<OuvertureDemandee?>(null)
        private set

    fun demander(o: OuvertureDemandee) { enAttente = o; aMontrer = o }

    /** L'onglet est montré ; une demande plus récente reste à montrer. */
    fun montree(o: OuvertureDemandee) { if (aMontrer?.n == o.n) aMontrer = null }

    /** La page l'a appliquée ; une demande plus récente reste en attente. */
    fun servie(o: OuvertureDemandee) { if (enAttente?.n == o.n) enAttente = null }

    /** Le bouton « Discussions » : les fils, rien d'autre. */
    fun ouvrirFils() { enAttente = null; aMontrer = null }

    companion object {
        /** L'onglet du tableau qui ouvre [o] : Notes pour chacun, Agenda pour l'administrateur seulement, sinon rien. */
        fun page(o: Ouverture, admin: Boolean): String? = when {
            o.ouvre is Ouvre.Note -> ONGLET_NOTES
            o.agenda -> ONGLET_AGENDA.takeIf { admin }
            else -> null
        }
    }
}
