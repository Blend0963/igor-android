// Igor Connect (AGPL-3.0, voir LICENSE) : ce que le Pilote attend du Bluetooth, sans Android (essayable sur la JVM).
package work.igor.connect

import kotlinx.coroutines.flow.StateFlow
import work.igor.connect.montre.Gatt

/** Une connexion prête à la montre (services découverts, MTU négociée, abonnement fait). */
class Connexion(
    val gatt: Gatt,
    /** La première connexion après l'appairage : la session annonce alors l'appairage terminé à la montre. */
    val premiere: Boolean,
    /** Ferme la liaison Bluetooth (appelé par le Pilote quand la session est finie). */
    val fermer: () -> Unit,
)

/** La montre côté Bluetooth : GattAndroid et Appairage sur Android, une fausse liaison dans les essais. */
interface Liaison {
    /** Une montre est-elle appairée à Connect ? */
    val appairee: StateFlow<Boolean>

    /**
     * Attend la prochaine connexion prête à la montre appairée (la montre peut être hors de portée longtemps : la
     * fonction attend, et s'annule proprement). Rend null si la connexion a échoué (le Pilote réessaie plus tard).
     */
    suspend fun connecter(): Connexion?

    /** Montre à l'utilisateur le choix de la montre (écran d'Android). */
    fun appairer()

    /** Désappaire la montre (association et lien Bluetooth). */
    suspend fun oublier()
}

/** Où le Pilote envoie ce qu'il a pour Igor (le client lié du service), ou l'écran « Essai ». */
interface Sortie {
    fun message(m: work.igor.connect.contrat.DeConnect)
    fun fichier(entete: work.igor.connect.contrat.Fichier, chemin: java.io.File)
}
