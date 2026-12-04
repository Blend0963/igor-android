package work.igor.voiture.envoi

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException

/** Ce qu'est devenu un envoi du direct. Aucun n'est gardé : le suivant le remplace. */
sealed interface Envoi {
    /** Reçu par le site et remis à la maison. */
    data object Fait : Envoi
    /** Reçu par le site, pas par la maison (non réglé, ou elle n'a pas répondu). */
    data object NonRelaye : Envoi
    /** Plus d'un envoi par seconde : on ralentit. */
    data object TropTot : Envoi
    /** Refusé pour de bon (forme, appareil non reconnu, rôle sans la voiture) : réessayer tel quel ne sert à rien. */
    data object Refuse : Envoi
    data class Echec(val raison: String) : Envoi
}

/** Les trois routes de la voiture sur la porte signée du site. L'application ne parle jamais à Home Assistant. */
class ClientVoiture(private val porte: Porte) {
    /** Le direct. Ne lève jamais (sauf annulation) : hors ligne, c'est un [Envoi.Echec]. */
    suspend fun direct(corps: ByteArray): Envoi {
        val r = try {
            porte.appel("POST", MESURES, corps)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return Envoi.Echec("hors ligne")
        }
        return when (r.status) {
            200 -> if (objet(r.body)?.let { (it["relaye"] as? JsonPrimitive)?.booleanOrNull } == true) Envoi.Fait else Envoi.NonRelaye
            429 -> Envoi.TropTot
            400, 401, 403, 413 -> Envoi.Refuse
            404 -> Envoi.Echec("site trop ancien")
            else -> Envoi.Echec("le site a répondu ${r.status}")
        }
    }

    /** Un élément de la file. La réponse est rendue telle quelle à [FileEnvoi.envoie], qui décide ; hors ligne, l'appel lève. */
    suspend fun element(corps: ByteArray): Answer = porte.appel("POST", FILE, corps)

    /** Le carnet. Lève une [SiteException] (statut et mot du site) s'il n'est pas lisible : on montre alors celui gardé. */
    suspend fun carnet(): Carnet {
        val r = porte.appel("GET", CARNET, null)
        if (r.status != 200) {
            val mot = mot(r.body)
            val phrase = when (r.status) {
                503 -> "Le carnet n'est pas réglé sur le site."
                502 -> "La maison ne répond pas."
                429 -> "Trop de demandes, réessayez dans un instant."
                404 -> "Le site est trop ancien pour le carnet."
                401, 403 -> "Cet appareil n'a pas le droit de lire le carnet."
                else -> "Le site a répondu ${r.status}."
            }
            throw SiteException(r.status, phrase, mot)
        }
        return CarnetWire.lit(r.body) ?: throw SiteException(200, "Le carnet reçu est illisible.")
    }

    companion object {
        const val MESURES = "/site/app/voiture/mesures"
        const val FILE = "/site/app/voiture/file"
        const val CARNET = "/site/app/voiture/carnet"

        internal fun objet(corps: String): JsonObject? =
            if (corps.length > 64 * 1024) null else try { Json.parseToJsonElement(corps) as? JsonObject } catch (_: Exception) { null }

        /** Le mot d'erreur du site (`{"ok":false,"error":"<mot>"}`), borné. */
        internal fun mot(corps: String): String? =
            (objet(corps)?.get("error") as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.length <= 40 }
    }
}

/**
 * Le rythme du direct : un envoi par seconde au plus (le quota du site). Les heures sont celles de
 * `Horloge.ecoule()` (monotones), jamais l'heure du mur.
 */
class Cadence(private val minMs: Long = 1_000) {
    private var prochain = Long.MIN_VALUE

    @Synchronized fun peutEnvoyer(a: Long): Boolean = a >= prochain
    @Synchronized fun envoye(a: Long) { prochain = a + minMs }
    /** Le site a dit « trop tôt » : on laisse passer trois tours, le temps que son quota se refasse. */
    @Synchronized fun tropTot(a: Long) { prochain = a + 3 * minMs }
}
