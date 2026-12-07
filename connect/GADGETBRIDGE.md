# Ce que le module `:connect` doit à Gadgetbridge

Base : [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge), commit `87c7c32a6a4aa63b61d88aa817d1063eef656ea7` (4 décembre 2026), AGPL-3.0. Le code Garmin repris lui-même est dans `connect-garmin` et `connect-fit` (voir leurs `GADGETBRIDGE.md`).

## Réécrit en suivant Gadgetbridge (pas de copie de fichier)

La file BLE générique de Gadgetbridge n'est pas reprise (conception, § 4.1) ; ces fichiers en suivent la façon de faire, en Kotlin, sous AGPL-3.0 :

| Fichier d'Igor Connect | Ce qui vient de Gadgetbridge |
|---|---|
| `src/main/kotlin/work/igor/connect/GattAndroid.kt` | `service/btle/BtLEQueue.java` (connexion LE avec `autoConnect` à faux d'abord, petit délai avant la découverte des services, services déjà connus réutilisés, `disconnect` puis `close` à la coupure, puis une nouvelle connexion), `service/devices/garmin/GarminSupport.java` (`initializeDevice` : MTU 515, choix V2 puis V1/V0, abonnement à la caractéristique de réception), `communicator/v2/CommunicatorV2.java` et `v1/CommunicatorV1.java` (paires de caractéristiques). Ajouts : une opération GATT à la fois avec délai, puis une connexion « en attente » d'Android quand la montre est loin. |
| `src/main/kotlin/work/igor/connect/Appairage.kt` | `util/BondingUtil.java` et `util/CompanionDeviceUtil.java` : association par `CompanionDeviceManager`, `createBond` après l'association, observation de la présence, désappairage (`removeBond` d'Android 16, sinon par réflexion, puis `disassociate`). Filtre de nom `^Instinct 2.*` (les coordinateurs `GarminInstinct2*Coordinator`). |
| `src/main/kotlin/work/igor/connect/PresenceService.kt` | `service/GBCompanionDeviceService.java` : les trois générations de rappels de présence d'Android. |

## Copies dans les essais

| Fichier | Origine |
|---|---|
| `src/test/kotlin/work/igor/connect/montre/FausseMontre.kt` | copie de `connect-garmin/src/test/…/FausseMontre.kt` (même fichier) |
| `src/test/kotlin/work/igor/connect/fit/FabriqueFit.kt` | copie de `connect-fit/src/test/…/FabriqueFit.kt` (dont des aides reprises de `GarminRawSleepFitImportTest.kt` de Gadgetbridge) |

Elles pourraient devenir des `testFixtures` des deux modules ; copiées ici pour ne pas toucher à leurs fichiers de construction.
