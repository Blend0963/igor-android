package work.igor.voiture.guidage

import work.igor.commun.guidage.GesteTrajet

/**
 * Quand dire au téléphone la carte de l'écran déporté choisie dans les réglages de l'autoradio (« Selon l'heure » ou
 * « Igor noir », geste `trajet_carte`) : dès que son guidage arrive (trame fraîche), puis à chaque changement du
 * réglage. Le téléphone le garde ; le redire à chaque retour couvre un téléphone changé ou réinstallé. Un envoi refusé
 * ou perdu ([echec]) est retenté une minute plus tard. Appelé chaque seconde, sur un seul fil.
 */
class EnvoiCarte(private val reessaiMs: Long = 60_000) {
    private var dit: Boolean? = null
    private var attendreJusque = 0L

    /** Le geste à envoyer maintenant, ou null. [telephone] : le guidage du téléphone arrive (trame fraîche). */
    fun pas(noire: Boolean, telephone: Boolean, maintenant: Long): GesteTrajet.Carte? {
        if (!telephone) { dit = null; return null }
        if (dit == noire || maintenant < attendreJusque) return null
        dit = noire
        return GesteTrajet.Carte(noire)
    }

    /** L'envoi n'a pas abouti : à redire après [reessaiMs]. */
    fun echec(maintenant: Long) {
        dit = null
        attendreJusque = maintenant + reessaiMs
    }
}
