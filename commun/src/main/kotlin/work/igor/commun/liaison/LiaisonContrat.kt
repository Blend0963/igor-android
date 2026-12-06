package work.igor.commun.liaison

/*
 * Igor Liaison (module liaison) : une petite application à part, déclarée pour Android 11 (targetSdk 30), qui garde le
 * droit d'allumer le Bluetooth (BluetoothAdapter.enable) et d'appeler la connexion cachée d'Android (connect des profils
 * A2DP et HEADSET), comme Tasker. Le contrat entre elle et l'application Igor est ici, en Kotlin pur, essayé sur la JVM.
 *
 * L'application Igor envoie une diffusion ordonnée explicite (ACTION, au récepteur RECEPTEUR du paquet PAQUET), avec
 * EXTRA_ORDRE (ALLUME | CONNECTE) et, pour CONNECTE, EXTRA_ADRESSE ; le récepteur n'accepte que les expéditeurs qui
 * ont la permission de signature PERMISSION (déclarée à l'identique par les deux applications, signées de la même clé :
 * l'ordre d'installation ne compte pas) ; l'application Igor ne l'envoie qu'à un récepteur qui a cette permission
 * (receiverPermission : Liaison la demande aussi). Liaison répond
 * dans le résultat de la diffusion : le code REPONDU et le mot du résultat (ResultatLiaison.mot) ; Liaison absente, le
 * code initial (PAS_DE_REPONSE) revient sans mot.
 */
object LiaisonContrat {
    const val PAQUET = "work.igor.liaison"
    const val RECEPTEUR = "work.igor.liaison.Recepteur"
    const val PERMISSION = "work.igor.permission.LIAISON"
    const val ACTION = "work.igor.liaison.ORDRE"
    const val EXTRA_ORDRE = "ordre"
    const val EXTRA_ADRESSE = "adresse"
    const val REPONDU = 1
    const val PAS_DE_REPONSE = 0

    private val ADRESSE = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){5}$")

    /** Une adresse Bluetooth (six paires hexadécimales séparées par « : »), rendue en majuscules ; null sinon. */
    fun adresse(brute: String?): String? = brute?.uppercase()?.takeIf { ADRESSE.matches(it) }

    /** Pour le journal d'Android : jamais l'adresse entière. */
    fun masque(adresse: String): String = "…" + adresse.takeLast(6)

    /** L'ordre reçu, lu strictement : la liste fermée, et une adresse valide pour CONNECTE ; sinon le refus `inconnu`. */
    fun lis(ordre: String?, adresse: String?): DemandeLiaison = when (OrdreLiaison.de(ordre)) {
        OrdreLiaison.Allume -> DemandeLiaison.Allume
        OrdreLiaison.Connecte -> adresse(adresse)?.let { DemandeLiaison.Connecte(it) } ?: DemandeLiaison.Refus(ResultatLiaison.Inconnu)
        null -> DemandeLiaison.Refus(ResultatLiaison.Inconnu)
    }

    /** ALLUME : déjà allumé, ou `enable()` a dit oui → ok ; non, ou interdit (accepte null : SecurityException) → bluetooth_refuse. */
    fun bilanAllumage(dejaAllume: Boolean, accepte: Boolean?): ResultatLiaison =
        if (dejaAllume || accepte == true) ResultatLiaison.Ok else ResultatLiaison.BluetoothRefuse

    /** Le dernier ordre pour l'écran des capacités : « Se connecter à la voiture : accepté » ; null : pas de réponse. */
    fun resume(ordre: OrdreLiaison, r: ResultatLiaison?): String = "${ordre.titre} : ${r?.phrase ?: "pas de réponse de Liaison"}"

    /** CONNECTE essaie d'abord la musique (A2DP), puis les appels (HEADSET). */
    val profils: List<ProfilLiaison> = listOf(ProfilLiaison.A2dp, ProfilLiaison.Casque)

    /**
     * Le bilan de CONNECTE, d'après la réponse de chaque profil : un « oui » suffit ; sinon un « non » ou une méthode
     * bloquée par Android → connexion_refusee ; rien d'utilisable (profils absents, erreurs) → erreur.
     */
    fun bilanConnexion(reponses: Map<ProfilLiaison, ReponseProfil>): ResultatLiaison = when {
        reponses.values.any { it == ReponseProfil.Oui } -> ResultatLiaison.Ok
        reponses.values.any { it == ReponseProfil.Non || it == ReponseProfil.Bloque } -> ResultatLiaison.ConnexionRefusee
        else -> ResultatLiaison.Erreur
    }
}

enum class OrdreLiaison(val mot: String, val titre: String) {
    Allume("ALLUME", "Allumer le Bluetooth"), Connecte("CONNECTE", "Se connecter à la voiture");
    companion object { fun de(mot: String?): OrdreLiaison? = entries.firstOrNull { it.mot == mot } }
}

sealed interface DemandeLiaison {
    data object Allume : DemandeLiaison
    data class Connecte(val adresse: String) : DemandeLiaison
    data class Refus(val resultat: ResultatLiaison) : DemandeLiaison
}

/** Les résultats, liste fermée ; [phrase] pour l'écran des capacités. */
enum class ResultatLiaison(val mot: String, val phrase: String) {
    Ok("ok", "accepté"),
    BluetoothRefuse("bluetooth_refuse", "Bluetooth éteint ou refusé par Android"),
    Inconnu("inconnu", "ordre ou adresse inconnus"),
    NonAppaire("non_appaire", "la voiture n'est pas appairée à ce téléphone"),
    ConnexionRefusee("connexion_refusee", "connexion refusée par Android"),
    Erreur("erreur", "erreur");
    companion object { fun de(mot: String?): ResultatLiaison? = entries.firstOrNull { it.mot == mot } }
}

/** Les profils Bluetooth essayés, avec leur numéro d'Android (BluetoothProfile.A2DP, BluetoothProfile.HEADSET). */
enum class ProfilLiaison(val android: Int) { A2dp(2), Casque(1) }

/** Ce qu'a répondu un profil : oui, non, méthode cachée refusée par Android, profil absent, autre erreur. */
enum class ReponseProfil { Oui, Non, Bloque, Absent, Erreur }
