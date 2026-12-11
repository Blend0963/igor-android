package work.igor.commun

/**
 * La porte signée du site (`/site/app/…`), pour les clients écrits hors de [SiteClient] (la voiture, les mises à jour,
 * le lieu touché) : [SiteClient.porte] la donne. Chaque appel est signé comme les autres (appareil, heure du site,
 * nonce, signature), et l'horloge du site est apprise au besoin. La réponse est rendue telle quelle, refus compris :
 * à celui qui appelle de lire le statut et le mot d'erreur. Sans appairage, l'appel lève une [SiteException] et rien
 * ne part.
 *
 * [path] : le chemin entier (`/site/app/maj`), en minuscules, `/` et `-` seulement ; aucun identifiant dans l'adresse
 * (ils vont dans le corps). [body] : du JSON, ou null.
 */
fun interface Porte {
    suspend fun appel(method: String, path: String, body: ByteArray?): Answer
}

/**
 * Une porte qui lit aussi une réponse en octets (une photo de séance) : `GET` signé comme les autres, la réponse
 * rendue telle quelle (4 Mo au plus, lus par le transport). [SiteClient.porte] la donne.
 */
interface PorteOctets {
    suspend fun octets(path: String): BinaryAnswer
}
