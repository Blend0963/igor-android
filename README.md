# Igor sur Android

Deux applications, un seul dépôt :

| Dossier (à venir) | Application | Rôle |
|---|---|---|
| `telephone/` | Igor (téléphone) | l'assistant vocal en superposition des autres applications, le tableau de bord, des widgets jusqu'à la page entière, puis les fils de discussion et les actions sur le téléphone (ce que fait Tasker aujourd'hui) |
| `autoradio/` | Igor (autoradio) | l'écran d'accueil de l'autoradio (à la place de Fully Kiosk), et la collecte des données du véhicule (OBD, GPS USB) reprise de `obd2mqtt` |
| `commun/` | code partagé | l'appairage de l'appareil avec le site d'Igor, la connexion, l'identité visuelle (l'œil, les couleurs, les polices) |

Les deux parlent au **site d'Igor**, jamais directement à Home Assistant, qui n'est plus joignable d'Internet.

## État

Dépôt ouvert le 2 décembre 2026. Rien n'est encore codé : la conception (l'appairage d'un appareil d'abord, parce que c'est de la sécurité) est écrite et validée avant le code. Elle vit dans le dépôt privé de travail, avec le journal de bord.
