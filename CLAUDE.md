# Igor sur Android — règles de travail

Les règles générales sont celles du `CLAUDE.md` du dépôt `Blend0963/Igor` : **en français, toujours ; vouvoyer l'utilisateur ; des choses simples et sûres ; dire ce qui est testé et ce qui ne l'est pas ; jamais de force-push ; ne jamais fusionner dans la branche principale à la place de l'utilisateur.**

En plus, ici :

- **Aucun secret dans le dépôt** : ni clé, ni jeton, ni mot de passe, ni identifiant de webhook, ni fichier de signature (`*.jks`, `keystore.properties`). La signature se fait par les secrets de GitHub Actions.
- **Aucune adresse de la maison en dur** : l'adresse du site d'Igor se saisit à l'appairage.
- **Les applications parlent au site d'Igor, pas à Home Assistant.**
- **La direction artistique est celle d'Igor** (polices Barlow et Rubik, palette d'Igor, l'œil). Ne jamais copier l'apparence d'une marque ou d'un jeu.
- **L'autoradio** : respecter ses résolutions, 1024×600 et 1280×720, et ses contraintes (faux « Android 13 » sur Android 10 ou 11 : voir le `CLAUDE.md` de `Blend0963/obd2mqtt`).
- **Concevoir avant de coder** : toute nouveauté passe par un croquis ou une conception validée, puis un plan, puis des essais écrits d'abord.
- **Aucun commit Kotlin poussé sans construction verte** : `./essais.sh rapide` (compilation) avant chaque commit, `./essais.sh complet` (tous les essais, identiques à la CI) avant de pousser ou de demander la fusion d'une PR. Aucun secret n'est requis (`:explorer` est exclu sans jeton Mapbox). Si l'environnement ne permet pas de les lancer, l'écrire explicitement dans la PR (« essais non lancés, parce que… ») : la CI n'est qu'un filet de sécurité, jamais le premier essai. Ne jamais pousser du code qui n'a pas été compilé.
- **Igor Code ne pousse jamais sur `main`** : uniquement des branches `igor-code/…` et des pull requests ; `main` ne reçoit que des fusions validées par l'utilisateur. Et pendant qu'il travaille sur du code, chaque commande lancée et son résultat (succès ou échec) sont inscrits dans le fil de discussion, comme le fait Vibe Code.
- Le journal de bord et les conceptions vivent dans le dépôt privé de travail (`Blend0963/Igor-atelier`), qui documente aussi l'environnement de code (`machines/vm-sandbox/`).
