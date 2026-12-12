# Igor sur Android

Deux applications, un seul dépôt :

| Dossier (à venir) | Application | Rôle |
|---|---|---|
| `telephone/` | Igor (téléphone) | l'assistant vocal en superposition des autres applications, le tableau de bord, des widgets jusqu'à la page entière, puis les fils de discussion et les actions sur le téléphone (ce que fait Tasker aujourd'hui) |
| `autoradio/` | Igor (autoradio) | l'écran d'accueil de l'autoradio (à la place de Fully Kiosk), et la collecte des données du véhicule (OBD, GPS USB) reprise de `obd2mqtt` |
| `commun/` | code partagé | l'appairage de l'appareil avec le site d'Igor, la connexion, l'identité visuelle (l'œil, les couleurs, les polices) |

Les deux parlent au **site d'Igor**, jamais directement à Home Assistant, qui n'est plus joignable d'Internet.

## État

- `commun/` : tout ce qui décide, en Kotlin pur, essayé sur la JVM : le protocole du site (appairage, signature, client, flux des changements), le magasin d'états (commandes optimistes, retour à l'état réel), le modèle des tableaux (lu sur l'export réel du tableau du téléphone, anonymisé), la couleur des tuiles et les options de chaque sorte d'appareil, la conversation, le verrou. Essayé aussi contre le **vrai code du site** (`SiteCrossTest`, lancé quand `IGOR_SERVER_DIR` désigne le dossier du serveur d'Igor avec ses `node_modules`), téléphone et tablette.
- `telephone/` : le tableau du site dessiné en natif (une carte par fichier dans `cards/`), plié et ouvert (Pixel Fold), la conversation, le volet de l'assistant d'Android, le verrou de l'application, les widgets ; appairée avec le rôle `tablette`, l'écran des interrupteurs. La carte son passe par le site (`/site/app/son` : volume général et télé, muet, Bluetooth) quand il le propose, sinon par les entités ; la tablette suit le rôle donné à l'appairage et montre « Maison verrouillée · remettez la clé » quand la clé est retirée. Captures Paparazzi dans `telephone/src/test/snapshots/`.
- `explorer-ecrans/` : Explorer (la carte) sans Mapbox : l'interface `Carte`, l'état (`ExplorerEtat`, découpé par sujet), l'écran du croquis 59 (recherche, boutons, barre du bas, panneaux, panneau Calques), la place du mode trajet. Captures Paparazzi dans `explorer-ecrans/src/test/snapshots/`.
- `explorer/` : l'activité d'Explorer et `CarteMapbox` (moteur de Mapbox), construits seulement avec le jeton de téléchargement de Mapbox (GitHub Actions).
- `autoradio/` : pas encore commencé.

## Construire

```bash
./gradlew :commun:test                 # essais du protocole
IGOR_SERVER_DIR=…/server/src/home-mind-server ./gradlew :commun:test   # avec l'essai croisé
./gradlew :telephone:testDebugUnitTest # captures comparées (recordPaparazziDebug pour les refaire)
./gradlew :explorer-ecrans:testDebugUnitTest # état d'Explorer et captures de ses écrans
./gradlew :telephone:assembleDebug     # APK de débogage
```

GitHub Actions construit l'APK de débogage à chaque envoi ; l'APK signé seulement si les secrets `SIGNING_*` existent dans le dépôt.
