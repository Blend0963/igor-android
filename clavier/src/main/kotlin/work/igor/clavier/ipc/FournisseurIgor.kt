package work.igor.clavier.ipc

/*
 * Croquis 73 — ce que l'application Igor fournit au clavier, par IPC SIGNÉ (même signature de l'application, un
 * fournisseur de contenu protégé). Le clavier n'a ni Internet ni micro : il demande ici, et l'application Igor fait
 * le reste (lecture de la mémoire locale déjà synchronisée pour l'écran Route ; micro et route de dictée signée du
 * site `POST /site/app/igor/stt`). TOUT ce qui touche le réseau est de l'autre côté de cette frontière.
 *
 * Le branchement réel (AIDL / fournisseur de contenu signé vers `work.igor.telephone`) est un morceau à part :
 * ici on définit le contrat et un fournisseur « absent » (hors ligne) pour que le clavier marche seul — frappe,
 * émojis, repli — avec le micro grisé et sans suggestions d'Igor, exactement comme l'état « hors ligne » du croquis.
 */

/** Une suggestion d'Igor avant la frappe : un lieu, un contact, une recherche récente (selon le champ). */
data class SuggestionIgor(val texte: String, val detail: String = "")

/** Ce que le panneau « Demander à Igor » annonce avant d'envoyer (« votre texte et le dernier message de Julie »). */
data class ActionIgor(val nom: String, val ceQuiPart: String)

interface FournisseurIgor {
    /** Igor est-il joignable (application présente, appareil appairé) ? Sinon : micro grisé, pas de suggestions. */
    val disponible: Boolean

    /** Les suggestions à montrer quand le champ est vide (lues dans la mémoire locale de l'application Igor). */
    suspend fun suggestions(indice: String): List<SuggestionIgor>

    /** Lance une dictée : l'application Igor écoute le micro, envoie au site, renvoie le texte. */
    suspend fun dicte(): Result<String>

    /** « Demander à Igor / Traduire / Montrer l'écran » : passe le texte à l'application, qui répond. */
    suspend fun demande(action: String, texte: String): Result<String>
}

/** Igor absent : le clavier marche seul (hors ligne). Rien ne part, le micro est grisé, aucune suggestion. */
object FournisseurAbsent : FournisseurIgor {
    override val disponible = false
    override suspend fun suggestions(indice: String): List<SuggestionIgor> = emptyList()
    override suspend fun dicte(): Result<String> = Result.failure(IllegalStateException("Igor hors ligne"))
    override suspend fun demande(action: String, texte: String): Result<String> = Result.failure(IllegalStateException("Igor hors ligne"))
}
