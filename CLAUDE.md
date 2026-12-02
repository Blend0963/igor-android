# Igor sur Android — règles de travail

Les règles générales sont celles du `CLAUDE.md` du dépôt `Blend0963/Igor` : **en français, toujours ; vouvoyer l'utilisateur ; des choses simples et sûres ; dire ce qui est testé et ce qui ne l'est pas ; jamais de force-push ; ne jamais fusionner dans la branche principale à la place de l'utilisateur.**

En plus, ici :

- **Aucun secret dans le dépôt** : ni clé, ni jeton, ni mot de passe, ni identifiant de webhook, ni fichier de signature (`*.jks`, `keystore.properties`). La signature se fait par les secrets de GitHub Actions.
- **Aucune adresse de la maison en dur** : l'adresse du site d'Igor se saisit à l'appairage.
- **Les applications parlent au site d'Igor, pas à Home Assistant.**
- **La direction artistique est celle d'Igor** (polices Barlow et Rubik, palette d'Igor, l'œil). Ne jamais copier l'apparence d'une marque ou d'un jeu.
- **L'autoradio** : respecter ses résolutions, 1024×600 et 1280×720, et ses contraintes (faux « Android 13 » sur Android 10 ou 11 : voir le `CLAUDE.md` de `Blend0963/obd2mqtt`).
- **Concevoir avant de coder** : toute nouveauté passe par un croquis ou une conception validée, puis un plan, puis des essais écrits d'abord.
- Le journal de bord et les conceptions vivent dans le dépôt privé de travail (`Blend0963/Igor-atelier`).
