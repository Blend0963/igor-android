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

    /**
     * Le suivi des trajets du téléphone (FinTrajet, croquis 147, B), quand il tourne : le guidage lui donne sa
     * destination, ses péages, l'arrivée. S'il tient le trajet (le téléphone est dans la voiture), le guidage ne fait
     * pas sa propre part. null : pas de suivi (pas de voiture choisie) ; le guidage fait sa part comme avant.
     */
    @Volatile var suivi: SuiviGuidage? = null

    /**
     * « Fin de trajet » ou « Terminer » (croquis 154) : le guidage d'Explorer, s'il tourne, s'arrête et oublie
     * l'itinéraire gardé. Posé par le moteur du guidage tant qu'il tourne ; null sinon.
     */
    @Volatile var arreteGuidage: (() -> Unit)? = null
}

/** Ce que le guidage dit au suivi des trajets du téléphone. Appelé du fil du guidage ; l'hôte repasse sur le sien. */
interface SuiviGuidage {
    /** true : le suivi tient ce trajet. */
    fun guidage(destination: String?, peagesEur: Double?, gares: List<work.igor.commun.explorer.GarePeage>): Boolean
    fun arrivee()
    fun fini(arrive: Boolean)
}
