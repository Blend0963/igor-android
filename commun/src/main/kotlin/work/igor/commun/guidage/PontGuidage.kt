package work.igor.commun.guidage

/** Ce qu'un geste de l'autoradio sur le trajet a donné sur le téléphone. */
sealed interface SuiteGeste {
    data object Fait : SuiteGeste
    /** Refusé, et pourquoi (une phrase que l'autoradio peut montrer). */
    data class Refuse(val raison: String) : SuiteGeste
}

/**
 * Le pont du guidage entre l'application (module telephone : le site, le Bluetooth de la voiture, la télécommande)
 * et Explorer (explorer-ecrans : le moteur du guidage), dans la même application et sans dépendance de l'un à
 * l'autre — comme SocleTrajets et SourceGuidage. Rien d'Android.
 */
object PontGuidage {
    /**
     * Branché par l'application : l'envoi signé de la trame (`SiteClient.sendGuidage`). Une panne du réseau se lève ;
     * qui appelle la compte comme zéro autoradio. Null : l'appareil n'est pas appairé, rien n'est publié.
     */
    @Volatile var envoie: (suspend (TrameGuidage) -> Recu)? = null

    /**
     * Branché par l'application (croquis 157) : la route du guidage pour le cœur (`SiteClient.sendTrace`), ou, avec
     * null, son retrait (`clearTrace`). Rend vrai si le site l'a prise.
     */
    @Volatile var envoieTrace: (suspend (TraceGuidage?) -> Boolean)? = null

    /** Branché par l'application : le téléphone est dans la voiture (déclencheur « voiture ») et peut être piloté par l'autoradio. */
    @Volatile var enVoiture: () -> Boolean = { false }

    /** Branché par Explorer tant que son moteur tourne : ce que l'autoradio demande pour le trajet. Null : Explorer n'est pas ouvert. */
    @Volatile var gestes: (suspend (GesteTrajet) -> SuiteGeste)? = null

    /** Branché par l'application : rouvrir la carte d'Explorer au premier plan (reprise du guidage, croquis 144). */
    @Volatile var ouvreCarte: () -> Unit = {}
    /**
     * La carte de l'écran déporté en « Igor noir » (réglage de l'autoradio, geste `trajet_carte`) : posée par
     * l'application (gardée dans ses préférences), lue par Explorer, qui ne l'applique que sur l'écran déporté.
     */
    val carteNoire = kotlinx.coroutines.flow.MutableStateFlow(false)
}
