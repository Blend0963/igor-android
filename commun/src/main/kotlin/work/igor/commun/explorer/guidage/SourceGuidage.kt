package work.igor.commun.explorer.guidage

/**
 * Ce qu'Explorer lit du site hors d'igor-geo, branché par l'application (module téléphone) comme SourceGeo :
 * le prochain départ (sensor.igor_prochain_depart, par /site/app/states). Le site ne le donne que si le rôle de
 * l'appareil lit cette entité (le téléphone administrateur : oui ; un rôle à vues : seulement si une vue la montre).
 */
object SourceGuidage {
    @Volatile var prochainDepart: (suspend () -> ProchainDepart?)? = null
    /**
     * La vitesse réelle de la voiture (m/s), lue sur la prise OBD quand l'application lit elle-même la voiture (rôle
     * autoradio : Explorer y tourne dans le même processus) et la mesure fraîche ; null sinon (un téléphone). Sert à l'estime dans un tunnel (sans GPS, le repère avance à cette vitesse sur l'itinéraire).
     */
    @Volatile var vitesseReelle: (() -> Double?)? = null
    /**
     * La part du téléphone d'un trajet guidé en voiture, à la fin du guidage (croquis 147, B) : l'application la range
     * dans sa file vers le carnet des trajets et le dit par une notification. null : personne ne la prend.
     */
    @Volatile var finDeTrajet: ((work.igor.commun.voiture.PartTelephone) -> Unit)? = null
}
