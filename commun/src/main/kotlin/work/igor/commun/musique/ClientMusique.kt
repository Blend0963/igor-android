package work.igor.commun.musique

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.coeur.CoeurWire
import java.util.Base64

/**
 * Ce que le site a répondu : [ok] : un morceau reconnu ; [phrase] : à dire, toujours (succès ou non) ; [deezer] : le
 * numéro du morceau chez Deezer, pour « Ouvrir dans Deezer » (seulement reconnu, revalidé : [MusiqueParIgor.numeroDeezer]) ;
 * [reconnue] : l'identifiant de la ligne rangée dans « Reconnues » (`reconnue: {id}`, conception du 11 décembre 2026),
 * seulement reconnu et bien formé : l'autoradio montre alors « Enregistrée dans Reconnues », le téléphone met la ligne en avant.
 */
data class ReponseMusique(val ok: Boolean, val phrase: String, val deezer: String? = null, val reconnue: String? = null)

/**
 * La reconnaissance musicale par le site (`POST /site/app/igor/musique`, conception du 6 décembre 2026, § 2) : l'extrait
 * part en base64 dans `{v:1, format, audio}`, par la porte signée ; seul le cœur tient les clés d'ACRCloud et l'appelle.
 * Toutes les issues rendent une phrase à dire : celle du site s'il en donne une, sinon celle de l'application d'après le
 * statut (200, 400, 403, 413, 429, 502, 503, et les erreurs réseau). L'extrait n'est jamais gardé ; le site range le morceau trouvé
 * dans « Reconnues » (conception du 11 décembre 2026), l'application n'en garde que la dernière liste lue.
 */
class ClientMusique(private val porte: Porte) {
    suspend fun identifie(audio: ByteArray, format: String): ReponseMusique {
        // Hors du contrat : rien ne part (le site le refuserait).
        if (format !in FORMATS || audio.size !in AUDIO_MIN..AUDIO_MAX) return ReponseMusique(false, ILLISIBLE_AUDIO)
        val corps = CoeurWire.corps(
            "v" to JsonPrimitive(1), "format" to JsonPrimitive(format),
            "audio" to JsonPrimitive(Base64.getEncoder().encodeToString(audio)),
        )
        val a = try {
            porte.appel("POST", CHEMIN, corps)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SiteException) {
            return ReponseMusique(false, e.message ?: "Le site a refusé.")
        } catch (_: Exception) {
            return ReponseMusique(false, INJOIGNABLE)
        }
        val o = runCatching { CoeurWire.json.parseToJsonElement(a.body) as? JsonObject }.getOrNull()
        val phrase = (o?.get("phrase") as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?.let { CoeurWire.propre(it, PHRASE_MAX).replace('\n', ' ').trim() }?.takeIf { it.isNotEmpty() }
        if (a.status == 200) {
            if (phrase == null) return ReponseMusique(false, CoeurWire.ILLISIBLE)
            val ok = (o["ok"] as? JsonPrimitive)?.booleanOrNull == true
            val deezer = if (ok) (o["deezer"] as? JsonPrimitive)?.takeIf { it.isString }?.content.let(MusiqueParIgor::numeroDeezer) else null
            val reconnue = if (ok) ((o["reconnue"] as? JsonObject)?.get("id") as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?.takeIf { LectureReconnues.ID.matches(it) } else null
            return ReponseMusique(ok, phrase, deezer, reconnue)
        }
        // Un refus n'est jamais un succès, quoi que dise le corps.
        return ReponseMusique(false, phrase ?: refus(a.status))
    }

    companion object {
        const val CHEMIN = "/site/app/igor/musique"
        val FORMATS = setOf("m4a", "wav")
        /** Les bornes de l'audio, comme le site les vérifie. */
        const val AUDIO_MIN = 8_000
        const val AUDIO_MAX = 600_000
        const val PHRASE_MAX = 300
        const val ILLISIBLE_AUDIO = "Je n'ai pas pu lire l'enregistrement."
        const val INJOIGNABLE = "Le site ne répond pas."

        /** La phrase d'un statut, quand le site n'en a pas donné (l'attrape-tout du routeur, un site plus ancien). */
        fun refus(statut: Int): String = when (statut) {
            400 -> ILLISIBLE_AUDIO
            401 -> "Cet appareil n'est pas (ou plus) reconnu par le site."
            403 -> "Cet appareil ne peut pas le demander."
            404 -> "Le site n'a pas encore la reconnaissance musicale : mettez Igor à jour."
            413 -> "L'enregistrement est trop lourd."
            429 -> "J'ai assez écouté pour aujourd'hui."
            502 -> "Le service de reconnaissance ne répond pas."
            503 -> "La reconnaissance musicale n'est pas réglée."
            else -> "Le site a répondu $statut."
        }
    }
}
