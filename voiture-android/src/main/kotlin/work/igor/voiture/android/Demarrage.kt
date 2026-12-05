package work.igor.voiture.android

/** Qui demande que la lecture démarre. */
enum class Cause(val mot: String) {
    Demarrage("démarrage de l'appareil"),
    DemarrageVerrouille("démarrage de l'appareil (verrouillé)"),
    DemarrageRapide("démarrage rapide de l'appareil"),
    MiseAJour("mise à jour de l'application"),
    Filet("tâche de secours"),
    /** `work.igor.action.DEMARRER`, envoyé par une autre application de l'autoradio. */
    Ordre("commande externe"),
    GpsUsb("récepteur GPS USB branché"),
    /** Le bouton « Démarrer » de l'écran. */
    Ecran("demande de l'utilisateur"),
}

sealed interface Decision {
    /** On démarre ; [leveArret] : la demande efface un « Arrêter » précédent. */
    data class Demarre(val leveArret: Boolean) : Decision
    data class Rien(val raison: String) : Decision
}

/** Les décisions de démarrage et d'arrêt, sans rien d'Android. */
object Demarrage {
    /**
     * - Jamais hors du rôle « autoradio ».
     * - L'écran et la commande externe démarrent toujours, et lèvent un « Arrêter » précédent.
     * - Le GPS branché démarre, sauf après un « Arrêter ».
     * - Les démarrages de l'appareil et le filet suivent le réglage « démarrage automatique » et respectent « Arrêter ».
     */
    fun decide(cause: Cause, autoradio: Boolean, automatique: Boolean, arreteParLUtilisateur: Boolean, enMarche: Boolean): Decision = when {
        !autoradio -> Decision.Rien("cet appareil n'est pas l'autoradio")
        enMarche -> Decision.Rien("la lecture tourne déjà")
        cause == Cause.Ecran || cause == Cause.Ordre -> Decision.Demarre(leveArret = true)
        arreteParLUtilisateur -> Decision.Rien("arrêtée par l'utilisateur")
        cause == Cause.GpsUsb -> Decision.Demarre(leveArret = false)
        !automatique -> Decision.Rien("démarrage automatique coupé")
        else -> Decision.Demarre(leveArret = false)
    }

    /** Le filet de démarrage n'est posé que sur l'autoradio, et seulement si son réglage est allumé. */
    fun filet(autoradio: Boolean, voulu: Boolean = true): Boolean = autoradio && voulu

    const val ACTION_DEMARRER = "work.igor.action.DEMARRER"
    const val ACTION_ARRETER = "work.igor.action.ARRETER"
    const val ACTION_USB = "android.hardware.usb.action.USB_DEVICE_ATTACHED"

    /** Ce qu'une intention venue d'ailleurs demande : démarrer (avec sa cause), arrêter (null), ou rien (action inconnue). */
    sealed interface Demande { data class Demarrer(val cause: Cause) : Demande; data object Arreter : Demande; data object Inconnue : Demande }

    fun demande(action: String?): Demande = when (action) {
        ACTION_DEMARRER -> Demande.Demarrer(Cause.Ordre)
        ACTION_USB -> Demande.Demarrer(Cause.GpsUsb)
        ACTION_ARRETER -> Demande.Arreter
        else -> Demande.Inconnue
    }

    /** Les annonces de démarrage d'Android et des autoradios. */
    fun annonce(action: String?): Cause? = when (action) {
        "android.intent.action.LOCKED_BOOT_COMPLETED" -> Cause.DemarrageVerrouille
        "android.intent.action.BOOT_COMPLETED" -> Cause.Demarrage
        "android.intent.action.QUICKBOOT_POWERON", "com.htc.intent.action.QUICKBOOT_POWERON" -> Cause.DemarrageRapide
        "android.intent.action.MY_PACKAGE_REPLACED" -> Cause.MiseAJour
        else -> null
    }
}
