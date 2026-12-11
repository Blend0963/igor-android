# Code repris de Gadgetbridge

Le module `:connect-garmin` reprend le code Garmin de [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge), commit `87c7c32a6a4aa63b61d88aa817d1063eef656ea7` (4 décembre 2026), sous licence GNU AGPL-3.0 (texte complet dans `LICENSE`). Chaque fichier repris garde son en-tête de licence et porte la ligne « Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect. ». Les paquets d'origine sont gardés, pour comparer facilement avec Codeberg.

Origine des fichiers Java : `app/src/main/java/` + le même chemin. Origine des `.proto` : `GBProtobufGenerator/src/main/proto/garmin/`.

Les classes communes déjà reprises par le lot C (`GarminByteBufferReader`, `ChecksumCalculator`, `GarminTimeUtils`, `FileType`, `messages/MessageWriter`) viennent de `:connect-fit` (dépendance `api`), pour n'en avoir qu'une copie dans l'application.

## Fichiers repris

Chemins relatifs à `src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/garmin/`.

| Fichier | Ce qui a changé |
|---|---|
| `communicator/ICommunicator.java` | Sans les types Android : `initializeDevice(Set<UUID>)`, `onCharacteristicChanged(UUID, byte[])` ; `calcMaxWriteChunk(mtu)` gardé. |
| `communicator/CobsCoDec.java` | En-tête seulement. |
| `communicator/v1/CommunicatorV1.java` | Choisit la paire V1 ou V0 parmi les caractéristiques de la montre ; écrit par `GarminSupport.write`. |
| `communicator/v2/CommunicatorV2.java` | Multilink simple seulement (pas de MLR) ; seuls les canaux GFDI et REALTIME_HR ; pas de transfert de fichiers par canal ; pas de caractéristique unique à double sens ; écrit par `GarminSupport.write` ; le pouls va à `onRealtimeHeartRate` sans être écrit au journal ; `closeAllServices`, `registerService`, `closeService` publics ; journaux sans contenu. |
| `FileTransferHandler.java` | Réception : le fichier entier est remis à `onFileDownloaded` au lieu d'être écrit sur le stockage ; `onDirectoryParsed` à la fin du répertoire ; un morceau faux (décalage, CRC) répond ABORT et met le fichier en échec sans exception ; taille limitée à 64 Mo ; chaque entrée du répertoire est signalée à `onDirectoryEntry` (diagnostic). Envoi (parcours vers la montre) réécrit à partir de `Upload` et `FileFragment.take` : **seuls trois types peuvent partir : `COURSES`, `LOCATION` (points) et `SETTINGS` (alarmes)** (tout autre lève une exception ; la montre doit créer le type demandé), un envoi à la fois, sans file d'attente ni notification Android, 16 Mo au plus ; pendant un envoi, le filtre d'une synchronisation lancée par la montre attend la fin (comme Gadgetbridge). |
| `messages/CreateFileMessage.java`, `messages/UploadRequestMessage.java` | Tels quels (envoi d'un parcours). |
| `messages/status/CreateFileStatusMessage.java`, `messages/status/UploadRequestStatusMessage.java` | Un refus (NACK) rend un message qui ne peut pas continuer, au lieu de null ; `canProceed` sans risque de null. |
| `ProtocolBufferHandler.java` | Réduit : batterie (DeviceStatus, avec l'état « en charge » et la notification de changement), requêtes web (refusées par `HttpHandler`), liste de réponses SMS (vide), service « core » (montre-fin : la position demandée par la montre vient de la Session, le suivi en direct reçoit NOT_AVAILABLE ; le reste, rien), calendrier (réponse donnée par la Session), « trouver la montre » (demande et réponse) ; tout le reste reçoit DISCARDED / UNKNOWN_REQUEST_ID ; découpage en morceaux gardé ; journaux sans contenu. |
| `http/HttpHandler.java` | Sans réseau : toute requête (web ou ressource brute) reçoit NETWORK_REQUEST_TIMED_OUT, sauf celles des trois intercepteurs repris (météo, faux OAuth, AGPS) ; une page à ouvrir est ignorée ; l'adresse n'est pas écrite au journal. |
| `http/interceptors/AgpsInterceptor.java` | Données satellites, repris plus tard du commit `00d8747ac7b42f15ca5a859107ca5071ec0e5c9b` (comme les trois lignes suivantes). Seulement `api.gcs.garmin.com`, chemins `/ephemeris/…` et `/rxnetworks/…` (`DonneesAgps.cheminValide`) ; le fichier vient d'`AgpsSource` (dépôt privé de Connect, rempli par l'application Igor), rangé par chemin **sans la requête**, au lieu d'un `DocumentFile` rangé par adresse ; chaque demande est rapportée (`onAgpsRequest`, chemin et résultat) au lieu des préférences ; 1 Mo au plus ; un RxNetworks trop vieux ou daté dans le futur est distingué d'un mauvais format ; MD5 par `MessageDigest` au lieu de `CheckSums`. Gardés : etag MD5, 304, `cache-control: max-age=14400`, contrôle du format selon la demande, `Content-Type` repris d'`Accept`. Aucun accès à Internet. |
| `agps/GarminAgpsFile.java` | Horloge donnée (`nowMillis`) ; `getRxNetworksTimestamp` (l'heure écrite dans un RxNetworks) ; `isKnownFormat` (contrôle dès la réception) ; lecture complète de l'en-tête gzip (`readNBytes`) ; journaux sans contenu. |
| `agps/GarminAgpsDataType.java` | Une ligne d'en-tête. |
| `../../../util/GBTarFile.java` | `java.util.Arrays` au lieu de bouncycastle ; la lecture s'arrête sur une taille illisible, négative ou hors du fichier (pas d'exception, pas de boucle sans fin) ; sans journal. |
| `NotificationsHandler.java` | Sans Android : « Inconnu » au lieu d'une ressource, nom d'application fourni par `setApplicationLabel`, `HashMap` au lieu de `SparseArray`, `isEnabled()`. |
| `GarminUtils.java` | Sans `toLocationData` (Android). |
| `MessageHandler.java` | En-tête seulement. |
| `deviceevents/CapabilitiesDeviceEvent.java`, `FileDownloadedDeviceEvent.java`, `MaxPacketSizeDeviceEvent.java`, `NotificationSubscriptionDeviceEvent.java`, `SupportedFileTypesDeviceEvent.java` | Sans `evaluate(Context, GBDevice)` : la Session les lit. |
| `messages/GFDIMessage.java` | Les messages non repris (FIT, météo, musique, appareil photo…) deviennent `UnhandledMessage` ; journaux sans contenu. |
| `messages/DeviceInformationMessage.java` | Nom de l'hôte fixe (« Igor Connect », « Igor », « Igor ») au lieu de celui du téléphone ; accesseurs du nom, du numéro de série et du protocole ; numéro de série absent du journal. |
| `messages/CurrentTimeRequestMessage.java` | `setNowMillis` : l'heure vient de l'horloge de la Session. |
| `messages/FileTransferDataMessage.java` | `setStatusMessage` (réponse ABORT à un morceau faux). |
| `messages/AuthNegotiationMessage.java`, `BatteryStatusMessage.java`, `ConfigurationMessage.java`, `DownloadRequestMessage.java`, `FileAvailableMessage.java`, `FilterMessage.java`, `NotificationControlMessage.java`, `NotificationDataMessage.java`, `NotificationSubscriptionMessage.java`, `NotificationUpdateMessage.java`, `ProtobufMessage.java`, `SetDeviceSettingsMessage.java`, `SetFileFlagsMessage.java`, `SupportedFileTypesMessage.java`, `SynchronizationMessage.java`, `SystemEventMessage.java`, `UnhandledMessage.java` | En-tête seulement. |
| `messages/status/GFDIStatusMessage.java` | Sans les réponses des envois de fichiers (upload, création) ni des messages FIT. |
| `messages/status/AuthNegotiationStatusMessage.java`, `DownloadRequestStatusMessage.java`, `FileTransferDataStatusMessage.java`, `FilterStatusMessage.java`, `GenericStatusMessage.java`, `NotificationControlStatusMessage.java`, `NotificationDataStatusMessage.java`, `NotificationSubscriptionStatusMessage.java`, `ProtobufStatusMessage.java`, `SetFileFlagsStatusMessage.java`, `SupportedFileTypesStatusMessage.java` | En-tête seulement. |
| `../../../devices/garmin/GarminCapability.java` | `getGBDeviceEvent` ne rend que l'événement des capacités (pas de préférences). |

Les fichiers sans en-tête d'origine ont reçu un en-tête d'une ligne rappelant la licence AGPL-3.0 de Gadgetbridge.

## Fichiers `.proto` (`src/main/proto/garmin/`)

| Fichier | Ce qui a changé |
|---|---|
| `gdi_connect_iq_http.proto`, `gdi_data_types.proto`, `gdi_device_status.proto`, `gdi_sms_notification.proto` | Sans changement (une ligne d'en-tête). |
| `gdi_smart.proto` | Réduit, puis complété par Igor Connect (calendrier 1, « trouver la montre » 12, « core » typé 13) : seuls les services utilisés gardent leur type (requêtes web, état de l'appareil, SMS) ; les autres services lus (transfert de données, core, identifiants, accès aux fichiers) sont déclarés `bytes`, ce qui est le même encodage sur le fil. Même paquet Java (`GdiSmartProto`). |

| `gdi_core.proto`, `gdi_calendar.proto`, `gdi_find_my_watch.proto` | **Écrits pour Igor Connect** (montre-fin, § 4), pas copiés : seulement les messages employés, avec les numéros de champs et les valeurs relevés dans les fichiers du même nom de Gadgetbridge (commit `00d8747`). |

## Remplaçants minimaux au même nom

Ces classes du cœur de Gadgetbridge (Android, base, préférences) sont remplacées par des versions minimales, au même nom de paquet, qui ne gardent que ce dont le code repris a besoin. Ce sont des fichiers d'Igor Connect (AGPL-3.0), pas des copies.

| Classe | Ce qu'elle garde |
|---|---|
| `service/devices/garmin/GarminSupport.java` | Une interface : `onMessage`, `write`, `sendOutgoingMessage`, `evaluateGBDeviceEvent`, la file des téléchargements, `onFileDownloaded`, `onDirectoryParsed`, `onRealtimeHeartRate`, `getAgpsSource` ; pour le diagnostic, `onDirectoryEntry` (méthode par défaut, vide) ; montre-fin : `onCalendarEventsRequest`, `onLocationRequest`, `onFindMyWatchResponse` (méthodes par défaut). La Session (`work.igor.connect.montre.Session`) l'implémente. |
| `deviceevents/GBDeviceEvent.java` | Classe abstraite vide. |
| `service/devices/garmin/agps/AgpsSource.java` | Remplace `getAgpsFile` de `GarminSupport` et les préférences AGPS (adresses connues, état) : le fichier d'un chemin, le rapport de chaque demande, l'heure. Implémentée par `DepotAgps` (`:connect`). `GarminAgpsSettings.kt` (l'écran de Gadgetbridge) et `GarminAgpsStatus.java` ne sont pas repris : l'écran est dans l'application Igor. |
| `deviceevents/GBDeviceEventVersionInfo.java`, `GBDeviceEventBatteryInfo.java`, `GBDeviceEventCallControl.java`, `GBDeviceEventNotificationControl.java` | Les champs lus par le code repris ; `GBDeviceEventBatteryInfo.charging` (en charge ou non, null si inconnu). |
| `model/NotificationSpec.java`, `model/CallSpec.java`, `model/NotificationType.java` | Les champs, constantes et types de notification employés. |
| `util/GB.java` | `hexdump`, `lazyHexdump`, `hexStringToByteArray`. |
| `util/LimitedQueue.java` | La file bornée des actions de réponse. |

## Code propre à Igor Connect

`src/main/kotlin/work/igor/connect/montre/` : `Session.kt` (le rôle de `GarminSupport`, sans Android), `Notifications.kt` et `MontreFinGarmin.kt` (réponses à l'agenda et à la position, écrites à partir des faits de Gadgetbridge). Les essais (`src/test/kotlin/work/igor/connect/montre/`) jouent la montre (`FausseMontre.kt`) ; `CobsTest.kt` reprend les cas de `CobsCoDecTest` de Gadgetbridge, sans ses trames « météo » réelles (elles contiennent un jeton et un numéro d'appareil).
