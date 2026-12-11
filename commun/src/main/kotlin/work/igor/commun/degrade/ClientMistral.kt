package work.igor.commun.degrade

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import work.igor.commun.Answer
import work.igor.commun.Transport
import java.net.URI

/**
 * Une panne de Mistral, dite en français. Le message ne porte jamais la clé, ni la réponse de Mistral, ni une cause
 * (une exception d'origine pourrait porter un en-tête).
 */
class MistralException(message: String, val status: Int = 0) : Exception(message)

/** Un outil demandé par Mistral ; [arguments] null : illisibles (ce n'était pas un objet JSON). */
data class AppelOutil(val id: String, val nom: String, val arguments: JsonObject?)

/** Le texte de la réponse, les outils demandés, et le message de l'assistant tel qu'il se renvoie dans la suite. */
data class ReponseMistral(val texte: String, val appels: List<AppelOutil>, val message: JsonObject)

/**
 * Le client minimal de Mistral pour le mode dégradé (conception du 11 décembre 2026) : `POST` vers une adresse fixe
 * d'`api.mistral.ai` (vérifiée avant chaque envoi), la clé en `Authorization: Bearer`, une réponse entière (pas de
 * flux), `max_tokens` borné, 20 s au plus, aucune redirection suivie (une réponse 3xx est une panne). La clé est lue
 * au dernier moment ([cle]) et n'est jamais gardée ici. Pur : le transport est donné (HTTPS d'Android, faux dans les
 * essais).
 */
class ClientMistral(
    private val transport: Transport,
    private val cle: () -> String?,
    private val modele: String = MODELE,
    private val maxTokens: Int = MAX_TOKENS,
    private val delaiMs: Long = DELAI_MS,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Une réponse de Mistral à [messages]. [outils] : les définitions (fonctions) proposées ; [sansOutil] : Mistral doit
     * répondre en texte (`tool_choice: "none"`, le dernier tour de la boucle).
     */
    suspend fun complete(messages: List<JsonObject>, outils: JsonArray? = null, sansOutil: Boolean = false): ReponseMistral {
        val corps = JsonObject(buildMap {
            put("model", JsonPrimitive(modele))
            put("messages", JsonArray(messages))
            put("max_tokens", JsonPrimitive(maxTokens.coerceIn(1, MAX_TOKENS_PLAFOND)))
            put("temperature", JsonPrimitive(0.4))
            put("stream", JsonPrimitive(false))
            if (outils != null && outils.isNotEmpty()) {
                put("tools", outils)
                put("tool_choice", JsonPrimitive(if (sansOutil) "none" else "auto"))
            }
        }).toString().toByteArray(Charsets.UTF_8)
        val a = envoie(URL_CHAT, "application/json", corps)
        return lisReponse(a.body)
    }

    /** Ce qui a été dit, transcrit par Mistral (Voxtral) : l'enregistrement part tel quel, en `multipart/form-data`. */
    suspend fun transcrit(audio: ByteArray, mime: String): String {
        if (audio.isEmpty() || audio.size > AUDIO_MAX || !AUDIO.matches(mime)) throw MistralException("Enregistrement illisible.")
        val frontiere = "igor" + java.lang.Long.toHexString(System.nanoTime()) + java.lang.Long.toHexString(audio.size.toLong())
        val ext = when {
            mime.contains("wav") -> "wav"
            mime.contains("ogg") || mime.contains("opus") -> "ogg"
            mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
            mime.contains("flac") -> "flac"
            else -> "m4a"
        }
        val out = java.io.ByteArrayOutputStream()
        fun champ(nom: String, valeur: String) {
            out.write("--$frontiere\r\nContent-Disposition: form-data; name=\"$nom\"\r\n\r\n$valeur\r\n".toByteArray(Charsets.UTF_8))
        }
        champ("model", MODELE_STT)
        champ("language", "fr")
        out.write("--$frontiere\r\nContent-Disposition: form-data; name=\"file\"; filename=\"audio.$ext\"\r\nContent-Type: $mime\r\n\r\n".toByteArray(Charsets.UTF_8))
        out.write(audio)
        out.write("\r\n--$frontiere--\r\n".toByteArray(Charsets.UTF_8))
        val a = envoie(URL_STT, "multipart/form-data; boundary=$frontiere", out.toByteArray())
        val o = runCatching { json.parseToJsonElement(a.body) as? JsonObject }.getOrNull() ?: throw MistralException(ILLISIBLE)
        val t = (o["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: throw MistralException(ILLISIBLE)
        return t.trim().take(2_000)
    }

    private suspend fun envoie(url: String, type: String, corps: ByteArray): Answer {
        if (!hoteSur(url)) throw MistralException("Adresse de Mistral refusée.")
        val k = cle()?.takeIf { CLE.matches(it) } ?: throw MistralException(SANS_CLE)
        val entetes = mapOf("Authorization" to "Bearer $k", "Content-Type" to type, "Accept" to "application/json")
        val a = try {
            withTimeoutOrNull(delaiMs) { transport.send("POST", url, entetes, corps) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: java.io.IOException) {
            throw MistralException(MUET)
        } catch (_: Exception) {
            throw MistralException(MUET)
        } ?: throw MistralException(LENT)
        if (a.status == 200) return a
        throw MistralException(refus(a.status), a.status)
    }

    private fun lisReponse(texte: String): ReponseMistral {
        val o = runCatching { json.parseToJsonElement(texte) as? JsonObject }.getOrNull() ?: throw MistralException(ILLISIBLE)
        val choix = (o["choices"] as? JsonArray)?.firstOrNull() as? JsonObject ?: throw MistralException(ILLISIBLE)
        val m = choix["message"] as? JsonObject ?: throw MistralException(ILLISIBLE)
        val contenu = contenu(m["content"]).take(TEXTE_MAX)
        val appels = (m["tool_calls"] as? JsonArray)?.mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            val id = (x["id"] as? JsonPrimitive)?.contentOrNull?.takeIf(ID::matches) ?: return@mapNotNull null
            val f = x["function"] as? JsonObject ?: return@mapNotNull null
            val nom = (f["name"] as? JsonPrimitive)?.contentOrNull?.takeIf(NOM::matches) ?: return@mapNotNull null
            val args = when (val a = f["arguments"]) {
                is JsonObject -> a
                is JsonPrimitive -> a.contentOrNull?.takeIf { it.length <= 4_000 }?.let { s -> runCatching { json.parseToJsonElement(s) as? JsonObject }.getOrNull() }
                else -> null
            }
            AppelOutil(id, nom, args)
        }?.take(APPELS_MAX) ?: emptyList()
        val message = JsonObject(buildMap {
            put("role", JsonPrimitive("assistant"))
            put("content", JsonPrimitive(contenu))
            if (appels.isNotEmpty()) put("tool_calls", JsonArray(appels.map { c ->
                JsonObject(mapOf(
                    "id" to JsonPrimitive(c.id), "type" to JsonPrimitive("function"),
                    "function" to JsonObject(mapOf("name" to JsonPrimitive(c.nom), "arguments" to JsonPrimitive((c.arguments ?: JsonObject(emptyMap())).toString()))),
                ))
            }))
        })
        return ReponseMistral(contenu.trim(), appels, message)
    }

    /** Le texte d'un message : une chaîne, ou des morceaux `{type: "text", text}`. */
    private fun contenu(e: JsonElement?): String = when (e) {
        is JsonPrimitive -> if (e.isString) e.content else ""
        is JsonArray -> e.mapNotNull { p -> ((p as? JsonObject)?.get("text") as? JsonPrimitive)?.takeIf { it.isString }?.content }.joinToString("")
        else -> ""
    }

    companion object {
        const val HOTE = "api.mistral.ai"
        const val URL_CHAT = "https://api.mistral.ai/v1/chat/completions"
        const val URL_STT = "https://api.mistral.ai/v1/audio/transcriptions"
        const val MODELE = "mistral-small-latest"
        const val MODELE_STT = "voxtral-mini-latest"
        const val MAX_TOKENS = 400
        private const val MAX_TOKENS_PLAFOND = 800
        const val DELAI_MS = 20_000L
        private const val TEXTE_MAX = 4_000
        private const val APPELS_MAX = 4
        private const val AUDIO_MAX = 8 * 1024 * 1024
        const val SANS_CLE = "Aucune clé Mistral sur cet appareil."
        const val MUET = "Mistral ne répond pas (réseau)."
        const val LENT = "Mistral n'a pas répondu à temps."
        const val ILLISIBLE = "Réponse de Mistral illisible."
        /** La forme d'une clé (celle du site) : 16 à 128 caractères imprimables, sans espace. */
        val CLE = Regex("^[\\x21-\\x7e]{16,128}$")
        private val ID = Regex("^[A-Za-z0-9_-]{1,64}$")
        private val NOM = Regex("^[a-z_]{1,40}$")
        private val AUDIO = Regex("^audio/[a-z0-9.+-]{1,40}$")

        /** HTTPS, l'hôte de Mistral exactement, le port par défaut, sans identifiant dans l'adresse. */
        fun hoteSur(url: String): Boolean = runCatching {
            val u = URI(url)
            u.scheme == "https" && u.host == HOTE && u.port == -1 && u.userInfo == null && u.rawQuery == null
        }.getOrDefault(false)

        fun refus(status: Int): String = when (status) {
            in 300..399 -> "Mistral a répondu ailleurs : refusé."
            401 -> "La clé Mistral est refusée (changée ou révoquée ?)."
            403 -> "La clé Mistral n'a pas le droit de le faire."
            429 -> "Mistral limite les demandes : réessayez dans un moment."
            400, 422 -> "Mistral a refusé la demande."
            in 500..599 -> "Mistral ne répond pas."
            else -> "Mistral a répondu $status."
        }
    }
}
