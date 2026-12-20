package work.igor.commun.montre

/**
 * Où en est la synchronisation de la montre (croquis 145, Diagnostic par étape) : la première étape qui retient les
 * données, de la montre au site. À jour : synchronisée depuis moins de 2 h et rien n'attend nulle part.
 */
enum class EtapeSynchro(val titre: String, val conseil: String) {
    MONTRE_ABSENTE("Pas de montre", "Installez Igor Connect et appairez la montre."),
    IGOR_NON_LIE("Igor n'est pas relié à Connect", "Ouvrez Igor Connect une fois, puis revenez ici. Vérifiez que les deux applications ne sont pas en économie de batterie."),
    CONNECT_SANS_SYNCHRO("La montre ne s'est pas synchronisée depuis plus de 2 h", "Approchez la montre du téléphone, Bluetooth allumé. Connect relance une synchronisation toutes les 15 min au plus."),
    FICHIERS_EN_ATTENTE_DANS_CONNECT("Des fichiers attendent dans Connect", "Igor les lit dès qu'il est relié à Connect ; ouvrez Igor si cela dure."),
    ENVOI_AU_SITE_EN_ECHEC("L'envoi au site d'Igor échoue", "Le téléphone garde tout et réessaie ; vérifiez la connexion au site."),
    ENVOI_EN_COURS("Des données partent vers le site", "Rien à faire : la file se vide."),
    A_JOUR("À jour", "La montre, Connect, le téléphone et le site sont synchronisés."),
}

/** Ce que l'application sait, à un instant : Connect, la montre, la file du téléphone vers le site. */
data class EtatSynchro(
    val connectInstallee: Boolean,
    val lie: Boolean,
    /** Une montre est connue (appairée, ou déjà vue). */
    val montre: Boolean,
    val derniereSynchroMontre: Long?,
    /** Fichiers gardés par Connect pour Igor ; null : Connect ne le dit pas (version d'avant). */
    val fichiersConnect: Int?,
    /** Éléments de la file du téléphone vers le site. */
    val enAttenteSite: Int,
    val dernierEnvoiOk: Long?,
    val dernierEchecEnvoi: Long?,
)

const val SYNCHRO_A_JOUR_MS = 2 * 3_600_000L

fun etapeSynchro(maintenant: Long, e: EtatSynchro): EtapeSynchro = when {
    !e.connectInstallee || (!e.montre && e.derniereSynchroMontre == null) -> EtapeSynchro.MONTRE_ABSENTE
    !e.lie -> EtapeSynchro.IGOR_NON_LIE
    e.derniereSynchroMontre == null || maintenant - e.derniereSynchroMontre > SYNCHRO_A_JOUR_MS -> EtapeSynchro.CONNECT_SANS_SYNCHRO
    (e.fichiersConnect ?: 0) > 0 -> EtapeSynchro.FICHIERS_EN_ATTENTE_DANS_CONNECT
    e.enAttenteSite > 0 && e.dernierEchecEnvoi != null && (e.dernierEnvoiOk == null || e.dernierEchecEnvoi > e.dernierEnvoiOk) -> EtapeSynchro.ENVOI_AU_SITE_EN_ECHEC
    e.enAttenteSite > 0 -> EtapeSynchro.ENVOI_EN_COURS
    else -> EtapeSynchro.A_JOUR
}
