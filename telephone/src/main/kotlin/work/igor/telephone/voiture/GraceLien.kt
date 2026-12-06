package work.igor.telephone.voiture

import work.igor.commun.LinkStatus
import work.igor.voiture.ecrans.EtatLien

/**
 * La seule règle de l'autoradio pour dire « hors ligne » : une coupure courte (un tunnel, un changement d'antenne,
 * le réseau mobile qui hésite) ne change rien à l'écran ; « hors ligne » n'est dit qu'après [GRACE_MS] de coupure
 * continue. Le retour « en direct » est immédiat, au premier signe de vie.
 *
 * - Signe de vie : le flux du site ouvert, ou le dernier envoi de la voiture arrivé.
 * - Coupure : ni l'un ni l'autre ; ou des envois qui échouent [ECHECS] fois d'affilée (un seul envoi raté ne
 *   l'emporte plus sur un flux ouvert).
 * - Tant que le lien n'a jamais été en direct depuis le démarrage, rien n'est tenu : « hors ligne » tout de suite
 *   (on ne fait pas croire à une connexion qu'on n'a pas eue). Refusé par le site : tout de suite aussi.
 *
 * Pourquoi 20 s : le flux se rouvre après 1, 2, 4 puis 8 s d'attente (`Backoff`) ; 20 s couvrent ces quatre essais,
 * et ce sont aussi les 20 s pendant lesquelles une trame de guidage reste fraîche (`Mots.FRAICHEUR_MS`). Une vraie
 * panne se voit donc au bout de 20 s, pas plus. Les reconnexions continuent en arrière-plan comme avant.
 *
 * Pur : l'heure est donnée à chaque appel ([lien]) ; essayé sur la JVM (GraceLienTest).
 */
class GraceLien(private val graceMs: Long = GRACE_MS) {
    private var dejaEnDirect = false
    private var coupeA: Long? = null

    /** Depuis quand le lien est coupé (heure donnée à [lien]) ; null : il ne l'est pas. */
    val coupeDepuis: Long? get() = coupeA

    /**
     * Le lien à montrer. [joint] : le dernier envoi de la voiture a-t-il atteint le site (null : aucun essai) ;
     * [echecs] : combien d'envois ont échoué d'affilée.
     */
    fun lien(maintenant: Long, appaire: Boolean, connexion: LinkStatus, joint: Boolean?, echecs: Int): EtatLien {
        if (!appaire) { dejaEnDirect = false; coupeA = null; return EtatLien.NonAppaire }
        val envoiEnPanne = joint == false && echecs >= ECHECS
        val vivant = joint == true || (connexion == LinkStatus.Connected && !envoiEnPanne)
        if (vivant) { dejaEnDirect = true; coupeA = null; return EtatLien.EnDirect }
        val depuis = coupeA ?: maintenant.also { coupeA = it }
        if (!dejaEnDirect || connexion == LinkStatus.Refused) return EtatLien.HorsLigne
        return if (maintenant - depuis < graceMs) EtatLien.EnDirect else EtatLien.HorsLigne
    }

    /** Le lien est coupé mais encore tenu (« en direct » montré pendant la grâce). */
    fun enGrace(maintenant: Long): Boolean = dejaEnDirect && coupeA?.let { maintenant - it < graceMs } == true

    companion object {
        /** La coupure continue tolérée avant de dire « hors ligne » (et d'oublier les messages du téléphone). */
        const val GRACE_MS = 20_000L
        /** Les envois ratés d'affilée qui comptent comme une coupure même quand le flux se croit ouvert. */
        const val ECHECS = 2

        /**
         * Le silence du téléphone vu de l'autoradio, pour [work.igor.commun.CarReport.present] : il ne court que flux
         * ouvert. Après une coupure, il repart de la réouverture du flux ([ouvertA]) : le téléphone n'a pas pu se
         * faire entendre pendant qu'il était fermé, il n'est pas dit absent pour autant.
         */
        fun silenceTelephone(maintenant: Long, recuA: Long, ouvertA: Long?): Long = maintenant - maxOf(recuA, ouvertA ?: recuA)
    }
}
