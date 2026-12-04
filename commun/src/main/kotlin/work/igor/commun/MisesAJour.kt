package work.igor.commun

/*
 * « Mises à jour » (plan 7, § 1.3, lot A6) : le client de l'écran, construit sur la porte signée (Porte.kt), hors de
 * SiteClient. Le socle (A0) pose ici les signatures et les formes du contrat ; les corps sont au lot A6, qui possède
 * ce fichier et y ajoute `MajWire` (décodage strict : listes fermées, bornes, lien de l'APK au préfixe fixe, https
 * seulement) et `MajRegles` (suivi, « tout installer », phrases).
 *
 * Droit : rôle d'appareil administrateur et appareil confirmé ; sinon le site répond 403 `not allowed`.
 * Refus : une SiteException, dont `status` est le statut du site et `error` son mot (liste fermée du § 1.3).
 */

/** Les mots fermés du § 1.3 : tout autre mot reçu est refusé au décodage. */
object MajMots {
    val PHASES = setOf("repos", "demandee", "telechargement", "redemarrage", "verification", "retour", "fait", "echec", "panne")
    val CODES = setOf("ok", "deja-a-jour", "plus-ancienne", "version-changee", "version-illisible", "image-absente", "trop-tot",
        "disque", "intervention", "sante", "retour-fait", "retour-echoue", "interrompue")
    val SERVICES = setOf("pret", "absent", "ancien")
    val RETOURS = setOf("aucun", "fait", "echoue")
    val GENRES = setOf("coeur", "systeme", "superviseur", "module", "integration", "appareil", "autre")
    val VERSION = Regex("^[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,4}$")
    /** Le seul début d'adresse accepté pour la page de téléchargement de l'APK. */
    const val LIEN_APK = "https://github.com/Blend0963/igor-android/releases/tag/v"
}

/** `GET /site/app/maj` : l'écran entier. [application] : null quand la publication est inconnue. */
data class MajTout(val a: Long, val igor: MajIgor, val application: MajApplication?, val maison: MajMaisonResume)

/** Le bloc `igor` (aussi rendu seul par `GET /site/app/maj/igor/etat`). [disponible], [etat] : null quand ils sont inconnus. */
data class MajIgor(
    val installee: String?, val disponible: String?, val verifieeA: Long?, val aJour: Boolean,
    /** [MajMots.SERVICES]. */
    val service: String,
    val etat: MajEtat?,
    /** 10 lignes au plus. */
    val journal: List<MajLigneJournal>,
)

/** La dernière mise à jour d'Igor, ou celle en cours : [phase] de [MajMots.PHASES], [code] de [MajMots.CODES], [retour] de [MajMots.RETOURS]. */
data class MajEtat(val id: String, val phase: String, val code: String, val de: String?, val vers: String?, val depuis: Long, val retour: String)

data class MajLigneJournal(val a: Long, val code: String, val de: String?, val vers: String?, val par: String?)

/** Le dernier APK publié ; [lien] : sous [MajMots.LIEN_APK] seulement, sinon null. */
data class MajApplication(val disponible: String, val publieeA: Long?, val lien: String?)

data class MajMaisonResume(val joignable: Boolean, val disponibles: Int, val enCours: Int)

/** `POST /site/app/maj/igor/preparer` : ce qui serait installé, et le jeton à usage unique (120 s, lié à l'appareil et à [vers]). */
data class PretIgor(val jeton: String, val de: String, val vers: String, val expireDansS: Int)

/** `POST /site/app/maj/igor/lancer` (202) : l'identifiant à suivre dans l'état. */
data class LanceIgor(val id: String, val vers: String)

/** Une mise à jour de Home Assistant (`GET /site/app/maj/maison`) ; [genre] de [MajMots.GENRES] ; [lien] : https seulement, sinon null. */
data class MajMaison(
    val id: String, val nom: String, val genre: String, val installee: String?, val nouvelle: String?,
    val enCours: Boolean, val progression: Int?, val resume: String?, val lien: String?,
    val installable: Boolean, val sauvegarde: Boolean, val redemarre: Boolean, val notes: Boolean, val ignoree: Boolean,
)

/** Une ligne de la confirmation, dans l'ordre où le site installera. */
data class LigneMaison(val id: String, val nom: String, val installee: String?, val nouvelle: String?, val sauvegarde: Boolean, val redemarre: Boolean)

data class RefusMaison(val id: String, val raison: String)

/** `POST /site/app/maj/maison/preparer` : la feuille de confirmation montre exactement [lignes]. */
data class PretMaison(val jeton: String, val expireDansS: Int, val lignes: List<LigneMaison>, val refusees: List<RefusMaison>)

/** `POST /site/app/maj/maison/installer` (202). */
data class LanceMaison(val lancees: List<String>, val refusees: List<RefusMaison>)

@Suppress("UNUSED_PARAMETER", "unused")
class ClientMaj(private val porte: Porte) {
    /** `GET /site/app/maj`. 404 : site trop ancien. */
    suspend fun tout(): MajTout = TODO("lot A6")

    /** `GET /site/app/maj/igor/etat` : relu toutes les 3 s pendant une mise à jour (10 min au plus). */
    suspend fun etatIgor(): MajIgor = TODO("lot A6")

    /** `POST /site/app/maj/igor/preparer` `{}`. Refus : 409 `à jour`, `en cours`, `intervention` ; 502 `version illisible` ; 503 `service absent` ; 429. */
    suspend fun prepareIgor(): PretIgor = TODO("lot A6")

    /** `POST /site/app/maj/igor/lancer` `{"jeton"}`. Refus : 403 `jeton refusé` ; 409 `en cours` ; 503 `service absent` ; 429. */
    suspend fun lanceIgor(jeton: String): LanceIgor = TODO("lot A6")

    /** `GET /site/app/maj/maison` : 200 lignes au plus, dans l'ordre du site. 502 : Home Assistant ne répond pas. */
    suspend fun maison(): List<MajMaison> = TODO("lot A6")

    /** `POST /site/app/maj/maison/notes` `{"id"}` : du texte (20 000 caractères au plus), jamais rendu autrement. 404 `inconnue`. */
    suspend fun notes(id: String): String = TODO("lot A6")

    /** `POST /site/app/maj/maison/preparer` `{"ids"}` (1 à 30). Refus : 400 ; 409 `rien à installer`. */
    suspend fun prepareMaison(ids: List<String>): PretMaison = TODO("lot A6")

    /** `POST /site/app/maj/maison/installer` `{"jeton","sauvegarde"}`. Refus : 403 `jeton refusé` ; 502 ; 429. */
    suspend fun installeMaison(jeton: String, sauvegarde: Boolean): LanceMaison = TODO("lot A6")

    companion object {
        const val TOUT = "/site/app/maj"
        const val ETAT_IGOR = "/site/app/maj/igor/etat"
        const val PREPARER_IGOR = "/site/app/maj/igor/preparer"
        const val LANCER_IGOR = "/site/app/maj/igor/lancer"
        const val MAISON = "/site/app/maj/maison"
        const val NOTES = "/site/app/maj/maison/notes"
        const val PREPARER_MAISON = "/site/app/maj/maison/preparer"
        const val INSTALLER_MAISON = "/site/app/maj/maison/installer"
    }
}
