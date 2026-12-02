# Igor sur Android

Deux applications, un seul dépôt :

| Dossier (à venir) | Application | Rôle |
|---|---|---|
| `telephone/` | Igor (téléphone) | l'assistant vocal en superposition des autres applications, le tableau de bord, des widgets jusqu'à la page entière, puis les fils de discussion et les actions sur le téléphone (ce que fait Tasker aujourd'hui) |
| `autoradio/` | Igor (autoradio) | l'écran d'accueil de l'autoradio (à la place de Fully Kiosk), et la collecte des données du véhicule (OBD, GPS USB) reprise de `obd2mqtt` |
| `commun/` | code partagé | l'appairage de l'appareil avec le site d'Igor, la connexion, l'identité visuelle (l'œil, les couleurs, les polices) |

Les deux parlent au **site d'Igor**, jamais directement à Home Assistant, qui n'est plus joignable d'Internet.

## État

- `commun/` : le protocole du site (appairage, signature de chaque demande, client), en Kotlin pur. Essayé sur la JVM, et contre le **vrai code du site** par un essai croisé (`SiteCrossTest`, lancé quand `IGOR_SERVER_DIR` désigne le dossier du serveur d'Igor avec ses `node_modules`).
- `telephone/` : le squelette de l'application (un écran). L'appairage, le tableau de bord, le panneau vocal du bas et les widgets suivent le plan de la première version, rangé dans le dépôt privé de travail.
- `autoradio/` : pas encore commencé.

## Construire

```bash
./gradlew :commun:test                 # essais du protocole
IGOR_SERVER_DIR=…/server/src/home-mind-server ./gradlew :commun:test   # avec l'essai croisé
./gradlew :telephone:assembleDebug     # APK de débogage
```

GitHub Actions construit l'APK de débogage à chaque envoi ; l'APK signé seulement si les secrets `SIGNING_*` existent dans le dépôt.
