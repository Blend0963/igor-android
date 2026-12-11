package work.igor.connect.contrat

/**
 * Le transport entre les deux applications : un service lié d'Igor Connect (action [ACTION], paquet [PAQUET_CONNECT]),
 * exporté seulement aux applications qui ont la permission de signature [PERMISSION] (déclarée à l'identique par les
 * deux applications, signées de la même clé). Les échanges passent par un `android.os.Messenger` :
 *
 * - `what` = [QUOI_JSON] : `data.getString(CLE_JSON)` porte un message du contrat (Wire) ; le client met son propre
 *   Messenger dans `replyTo` : c'est là que Connect envoie Etat, Pouls, Disponible, Demande.
 * - `what` = [QUOI_FICHIER] : la réponse à Lire. `CLE_JSON` porte l'en-tête (Fichier) et `CLE_FICHIER` un
 *   `ParcelFileDescriptor` ouvert en lecture seule sur la donnée. Dans l'autre sens, Igor envoie aussi un
 *   `QUOI_FICHIER` : l'en-tête est un [EnvoyerParcours], le descripteur porte ses points ([PointsFichier]) ; Connect ne
 *   lit pas plus de `POINTS_MAX × 12` octets. L'en-tête peut aussi être un [ImporterFit] : le descripteur porte alors
 *   un fichier FIT de l'historique de Gadgetbridge ([ImporterFit.TAILLE_MAX] octets au plus), ou un [DonneesAgps] :
 *   le fichier de données satellites choisi par l'utilisateur ([DonneesAgps.TAILLE_MAX] octets au plus).
 *
 * Connect vérifie aussi, à la liaison, que l'appelant est le paquet [PAQUET_IGOR] ; Igor vérifie que le service vient
 * du paquet [PAQUET_CONNECT] signé de la même clé.
 */
object Canal {
    const val QUOI_JSON = 1
    const val QUOI_FICHIER = 2
    const val CLE_JSON = "json"
    const val CLE_FICHIER = "fichier"
    const val ACTION = "work.igor.connect.LIER"
    const val PAQUET_CONNECT = "work.igor.connect"
    const val SERVICE = "work.igor.connect.ConnectService"
    const val PAQUET_IGOR = "work.igor.telephone"
    const val PERMISSION = "work.igor.permission.CONNECT"

    /**
     * L'appairage se montre à l'écran : Igor ouvre lui-même l'écran de Connect (intention explicite), parce qu'Android
     * peut refuser à un service en arrière-plan d'ouvrir une activité.
     */
    const val ACTIVITE_ESSAI = "work.igor.connect.EssaiActivity"
    const val ACTION_APPAIRER = "work.igor.connect.APPAIRER"
}
