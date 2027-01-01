package work.igor.voiture.tunnel

/** Le tunnel, vu des écrans. */
enum class EtatTunnel {
    /** Aucun fichier importé : l'autoradio se relie comme avant. */
    Absent,
    /** Android attend l'accord donné une fois au tunnel (ou une autre application VPN l'a pris). */
    Autorisation,
    Connexion, Connecte,
    /** Ni 4G ni Wi-Fi. */
    SansReseau,
    /** L'horloge de l'autoradio est en retard : le serveur refuserait la liaison. */
    HeureFausse,
    /** Quitté pour une application qui demande Internet : Igor est hors ligne. */
    Direct,
}

/**
 * Ce que le tunnel doit devenir, relu toutes les quelques secondes : pur, sans Android ni horloge (essayé sur la JVM).
 *
 * WireGuard ne dit jamais « coupé » : la seule preuve est l'âge de la dernière poignée de main (une toutes les 2 min
 * environ quand tout va bien). Au-delà de [MUET_MS], le tunnel est relancé, ce qui relit aussi l'adresse du serveur ;
 * puis de moins en moins souvent ([DELAIS_MS]). Le temps est celui de la machine depuis son démarrage.
 */
class SuiviTunnel {
    enum class Ordre { Rien, Monter, Relancer, Couper }

    data class Vu(
        val maintenant: Long, val reseau: Boolean, val autorise: Boolean, val monte: Boolean,
        /** L'âge de la dernière poignée de main ; null : aucune depuis que le tunnel est monté. */
        val poignee: Long?,
        /** L'horloge est en arrière de la dernière heure connue (pile de l'autoradio vide, pas encore remise à l'heure). */
        val heureReculee: Boolean = false,
    )

    var regle = false
        private set
    var direct = false
        private set
    var etat = EtatTunnel.Absent
        private set

    private var essais = 0
    private var dernierEssai: Long? = null
    private var reseauAvant = false
    private var heureDepuis: Long? = null
    private var eteintDepuis: Long? = null
    /** L'appareil a dormi : le tunnel est à refaire, quoi que dise la dernière poignée de main. */
    private var aRefaire = false

    fun regle(oui: Boolean) { regle = oui; if (!oui) direct = false; remet() }

    /** « Quitter Igor pour Waze » : tout repart en direct jusqu'à [reprend]. */
    fun quitte() { if (regle) { direct = true; etat = EtatTunnel.Direct } }

    /** Revenir, ou « Relancer » : l'essai suivant est immédiat. */
    fun reprend() { direct = false; remet() }

    /** L'écran s'éteint ou se rallume. Resté éteint [ECRAN_MS] (la voiture arrêtée) : le tunnel revient seul. */
    fun ecran(allume: Boolean, maintenant: Long) {
        if (!allume) { if (eteintDepuis == null) eteintDepuis = maintenant; return }
        revientSiEteint(maintenant)
        eteintDepuis = null
    }

    /**
     * L'autoradio sort de veille : ses liaisons d'avant sont mortes, même si la dernière poignée de main paraît fraîche.
     * Le tunnel est refait dès que le réseau est là, sans reprendre les longs délais d'avant la veille.
     */
    fun reveil() { remet(); aRefaire = true }

    /** Android vient de donner un réseau, même si la coupure est passée entre deux tours. */
    fun reseauNeuf() = remet()

    private fun revientSiEteint(maintenant: Long) {
        val d = eteintDepuis ?: return
        if (direct && maintenant - d >= ECRAN_MS) reprend()
    }

    fun suit(v: Vu): Ordre {
        revientSiEteint(v.maintenant)
        if (!regle || direct) {
            etat = if (regle) EtatTunnel.Direct else EtatTunnel.Absent
            reseauAvant = v.reseau
            return if (v.monte) Ordre.Couper else Ordre.Rien
        }
        // Le réseau vient de revenir (sortie d'un parking) : ne pas attendre la fin d'un long délai.
        if (v.reseau && !reseauAvant) remet()
        reseauAvant = v.reseau
        if (!v.monte) aRefaire = false
        val vivant = !aRefaire && v.monte && v.poignee != null && v.poignee < MUET_MS
        etat = when {
            vivant && v.reseau -> EtatTunnel.Connecte
            !v.autorise -> EtatTunnel.Autorisation
            !v.reseau -> EtatTunnel.SansReseau
            else -> EtatTunnel.Connexion
        }
        if (vivant) { essais = 0; heureDepuis = null; return Ordre.Rien }
        // Sans réseau rien ne sort ; un tunnel déjà monté reste en place, prêt.
        if (!v.reseau || !v.autorise) return Ordre.Rien
        if (!v.monte && v.heureReculee) {
            // Le serveur refuse une heure passée : laisser à Android le temps de se remettre à l'heure, puis essayer quand même.
            val depuis = heureDepuis ?: v.maintenant.also { heureDepuis = it }
            if (v.maintenant - depuis < HEURE_MS) { etat = EtatTunnel.HeureFausse; return Ordre.Rien }
        }
        val dernier = dernierEssai
        if (!v.monte) {
            // Un montage refusé (adresse introuvable) se retente vite.
            if (dernier != null && v.maintenant - dernier < MONTER_MS) return Ordre.Rien
            dernierEssai = v.maintenant
            return Ordre.Monter
        }
        if (dernier != null && v.maintenant - dernier < DELAIS_MS[minOf(essais, DELAIS_MS.lastIndex)]) return Ordre.Rien
        dernierEssai = v.maintenant
        if (aRefaire) aRefaire = false else essais++
        return Ordre.Relancer
    }

    private fun remet() { essais = 0; dernierEssai = null; heureDepuis = null }

    companion object {
        /** Ce qui est gardé en « Direct » : le démarrage de l'appareil, et la dernière fois que l'écran était allumé. */
        fun gardeDirect(demarrage: String, maintenant: Long) = "$demarrage;$maintenant"

        /**
         * Igor relancé : « Direct » tient encore si c'est le même démarrage et que l'écran s'est éteint depuis moins de
         * [ECRAN_MS]. Un autoradio qui dort sans redémarrer revient donc au tunnel le lendemain.
         */
        fun directTient(garde: String?, demarrage: String, maintenant: Long): Boolean {
            val (d, t) = garde?.split(';')?.takeIf { it.size == 2 } ?: return false
            return d == demarrage && maintenant - (t.toLongOrNull() ?: return false) in 0 until ECRAN_MS
        }

        const val MUET_MS = 180_000L
        const val ECRAN_MS = 300_000L
        const val HEURE_MS = 60_000L
        const val MONTER_MS = 10_000L
        val DELAIS_MS = listOf(20_000L, 40_000L, 60_000L, 120_000L)
    }
}
