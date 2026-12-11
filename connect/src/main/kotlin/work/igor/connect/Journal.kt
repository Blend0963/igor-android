// Igor Connect (AGPL-3.0, voir LICENSE) : le petit journal de l'écran « Essai ».
package work.igor.connect

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Ce qui peut être écrit au journal : une liste fermée d'événements, sans aucune valeur (ni mesure de santé, ni
 * position, ni texte de notification, ni adresse). C'est la liste elle-même qui l'assure : le journal n'écrit rien
 * d'autre que l'heure et le nom de l'événement.
 */
enum class Evenement(val texte: String) {
    MontreConnectee("montre connectée"),
    MontrePerdue("montre perdue (hors de portée ou éteinte)"),
    OuvertureEchouee("la montre n'a pas ouvert la session"),
    ConnexionEchouee("connexion impossible, nouvel essai plus tard"),
    MontreNonLiee("montre appairée mais pas liée (Bluetooth) : session non ouverte"),
    SynchroDebut("synchronisation"),
    SynchroFinie("synchronisation terminée"),
    SeanceRecue("séance reçue"),
    JourRecu("jour reçu"),
    NuitRecue("nuit reçue"),
    FichierIgnore("fichier sans usage pour Igor, laissé de côté"),
    FichierAbime("fichier abîmé, mis de côté"),
    FichierBrut("fichier gardé tel quel pour Igor"),
    FichierTropGros("fichier trop gros pour Igor, mis de côté"),
    RangementImpossible("fichier reçu mais pas rangé (stockage)"),
    DirectOuvert("pouls en direct ouvert"),
    DirectFerme("pouls en direct fermé"),
    DirectRefuse("pouls en direct refusé par la montre"),
    NotificationNonTransmise("notification non transmise (montre absente)"),
    NotificationEnFile("notification gardée jusqu'au retour de la montre"),
    DiagnosticEnvoye("diagnostic de la montre remis à Igor"),
    DonneeLue("donnée remise à Igor"),
    DonneeAccusee("donnée reçue par Igor, effacée"),
    IgorLie("Igor s'est lié"),
    IgorParti("Igor est parti"),
    ClientRefuse("une application autre qu'Igor a été refusée"),
    Appairage("appairage demandé"),
    AppairageFait("montre appairée"),
    AppairageEchoue("appairage échoué ou annulé"),
    Oubli("montre oubliée, tout est effacé"),
    PremierPlanImpossible("Android a refusé le premier plan"),
    BluetoothRefuse("autorisation Bluetooth manquante"),
    MeteoServie("météo servie"),
    TrouverTelephone("trouver le téléphone"),
    ParcoursEnvoye("parcours envoyé à la montre"),
    ParcoursRefuse("parcours refusé (voir l'application)"),
    ImportRefuse("fichier de l'historique importé refusé"),
    AgpsServi("données satellites servies à la montre"),
    AgpsRefuse("données satellites refusées (voir l'application)"),
    PointsEnvoyes("points envoyés à la montre"),
    AlarmesEnvoyees("alarmes envoyées à la montre"),
    EnvoiMontreRefuse("envoi à la montre refusé (voir l'application)"),
    MontreCherchee("trouver la montre"),
}

class Journal(private val fichier: File, private val horloge: () -> Long, private val max: Int = 200) {
    data class Ligne(val t: Long, val evenement: Evenement)

    private val lignes = ArrayDeque<Ligne>()
    private val _dernier = MutableStateFlow<Ligne?>(null)
    /** Le dernier événement (pour l'écran « Essai »). */
    val dernier: StateFlow<Ligne?> = _dernier.asStateFlow()

    init {
        runCatching { if (fichier.exists()) fichier.readLines() else emptyList() }.getOrDefault(emptyList())
            .mapNotNull(::lire)
            .takeLast(max)
            .forEach { lignes.addLast(it) }
        _dernier.value = lignes.lastOrNull()
    }

    @Synchronized
    fun note(e: Evenement) {
        val l = Ligne(horloge(), e)
        lignes.addLast(l)
        while (lignes.size > max) lignes.removeFirst()
        _dernier.value = l
        runCatching {
            fichier.parentFile?.mkdirs()
            val tmp = File(fichier.path + ".tmp")
            tmp.writeText(lignes.joinToString("") { "${it.t} ${it.evenement.name}\n" })
            if (!tmp.renameTo(fichier)) { fichier.delete(); tmp.renameTo(fichier) }
        }
    }

    /** Les [n] derniers événements, du plus récent au plus ancien. */
    @Synchronized
    fun derniers(n: Int = 20): List<Ligne> = lignes.reversed().take(n)

    @Synchronized
    fun effacer() {
        lignes.clear()
        _dernier.value = null
        fichier.delete()
    }

    private fun lire(s: String): Ligne? {
        val morceaux = s.split(' ')
        if (morceaux.size != 2) return null
        val t = morceaux[0].toLongOrNull() ?: return null
        val e = Evenement.entries.firstOrNull { it.name == morceaux[1] } ?: return null
        return Ligne(t, e)
    }
}
