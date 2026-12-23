# Igor Connect

Igor Connect est une petite application Android à part qui tient la montre **Garmin Instinct 2** (et ses variantes : Solar, 2S, 2X, SolTac…) pour l'application Igor, sans Gadgetbridge ni Garmin Connect.

- Elle appaire la montre (choix d'Android, appareil compagnon), s'y connecte en Bluetooth basse consommation, met la montre à l'heure, récupère ses fichiers (séances, suivi du jour, sommeil) à chaque retour de la montre puis toutes les 15 minutes (réglable : 5, 15, 30, 60), relaie le pouls en direct quand Igor le demande, et montre sur la montre les notifications du téléphone que lui passe Igor (avec leurs réponses rapides).
- Elle **n'a pas la permission Internet** : Android garantit qu'elle ne joint personne (ni Garmin, ni un autre service). Les requêtes web de la montre sont refusées.
- Elle n'obéit qu'à l'application Igor signée de la même clé : son service est protégé par la permission de signature `work.igor.permission.CONNECT`, et chaque message doit venir du paquet `work.igor.telephone`.
- Elle ne garde les données que jusqu'à ce qu'Igor accuse réception ; ensuite elles sont effacées. Son journal ne contient que des événements (« séance reçue »), jamais une mesure, une position ou le texte d'une notification.
- Son seul écran, « Essai », montre l'état de la montre et permet d'appairer, de synchroniser et d'essayer le pouls en direct (rien n'est gardé).

Le contrat entre Igor Connect et Igor (messages, données, transport) est dans le module `connect-contrat`, sous licence MIT.

## D'où vient le code

Le protocole Garmin et la lecture des fichiers FIT sont repris de [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge) (commit `87c7c32`, 4 décembre 2026), réduits à l'Instinct 2 :

- `connect-fit` : le décodeur FIT et le Lecteur (voir `connect-fit/GADGETBRIDGE.md`) ;
- `connect-garmin` : la session avec la montre, les notifications (voir `connect-garmin/GADGETBRIDGE.md`) ;
- ce module : l'application Android (Bluetooth, appairage, service, dépôt, pilote, écran), écrite pour Igor Connect en suivant la façon de faire de Gadgetbridge (voir `GADGETBRIDGE.md`).

## Licence

GNU Affero General Public License, version 3 ou ultérieure (`LICENSE`), comme Gadgetbridge. Les sources d'Igor Connect sont publiques, dans ce dépôt. Le reste du dépôt ne change pas de licence ; `connect-contrat` et `compagnon-vues` (l'habillage de l'écran, partagé avec Igor Liaison) sont sous licence MIT.

## Construire

```bash
./gradlew :connect:testDebugUnitTest      # essais sur la JVM (pilote, dépôt, journal, manifeste fusionné)
./gradlew :connect:assembleDebug           # APK de mise au point
./gradlew :connect:assembleRelease         # APK réduit par R8 (signé si les variables SIGNING_* sont là)
```

La signature de publication utilise les mêmes variables d'environnement que l'application Igor et Igor Liaison (`SIGNING_KEYSTORE_FILE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`) : la permission de signature exige la même clé pour les deux applications.
