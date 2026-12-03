package work.igor.commun.explorer.guidage

/**
 * Ce qu'Explorer lit du site hors d'igor-geo, branché par l'application (module téléphone) comme SourceGeo :
 * le prochain départ (sensor.igor_prochain_depart, par /site/app/states). Le site ne le donne que si le rôle de
 * l'appareil lit cette entité (le téléphone administrateur : oui ; un rôle à vues : seulement si une vue la montre).
 */
object SourceGuidage {
    @Volatile var prochainDepart: (suspend () -> ProchainDepart?)? = null
}
