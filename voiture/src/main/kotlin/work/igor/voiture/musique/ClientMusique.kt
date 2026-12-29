package work.igor.voiture.musique

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.Porte
import work.igor.commun.PorteOctets
import java.net.URLEncoder

enum class EtatLecture { Lecture, Pause, Arret, Indisponible }
enum class Repetition(val mot: String) {
    Non("off"), Tout("all"), Un("one");
    val suivante: Repetition get() = entries[(ordinal + 1) % entries.size]
}
enum class TypeMusique(val mot: String) { Titre("track"), Album("album"), Artiste("artist"), Playlist("playlist"), Radio("radio") }
/** Tout de suite, juste après, à la fin de la file, ou à la place de la file. */
enum class ModeJouer(val mot: String) { Maintenant("play"), Ensuite("next"), File("add"), Remplacer("replace") }

data class ElementMusique(
    val uri: String, val type: TypeMusique, val nom: String, val artiste: String? = null, val album: String? = null,
    val dureeS: Int? = null, val image: String? = null,
)

/** Ce que joue le lecteur « Autoradio » de Music Assistant ; [position] datée par l'écran qui l'a reçue. */
data class LectureVue(
    val lecteur: String, val etat: EtatLecture, val titre: String? = null, val artiste: String? = null, val album: String? = null,
    val dureeS: Int? = null, val positionS: Int? = null, val volume: Int? = null, val aleatoire: Boolean = false,
    val repetition: Repetition = Repetition.Non, val pochette: String? = null, val suivants: List<ElementMusique> = emptyList(),
)

data class ResultatsMusique(
    val titres: List<ElementMusique> = emptyList(), val albums: List<ElementMusique> = emptyList(), val artistes: List<ElementMusique> = emptyList(),
    val playlists: List<ElementMusique> = emptyList(), val radios: List<ElementMusique> = emptyList(),
) {
    val vide: Boolean get() = titres.isEmpty() && albums.isEmpty() && artistes.isEmpty() && playlists.isEmpty() && radios.isEmpty()
}

sealed interface ReponseMusique<out T> {
    data class Ok<T>(val valeur: T) : ReponseMusique<T>
    /** Pourquoi, à montrer tel quel. */
    data class Refus(val phrase: String, val code: Int = 0) : ReponseMusique<Nothing>
}

/**
 * La musique de la maison pour l'autoradio (`/site/app/musique/lecteur…`), par la porte signée : Igor ne lui ouvre que son
 * propre lecteur. Jamais d'exception : un échec est un [ReponseMusique.Refus]. Les images sont des numéros, jamais des adresses.
 */
class ClientMusique(private val porte: () -> Porte?) {
    suspend fun lecture(): ReponseMusique<LectureVue> = lis(BASE) { lecture(it) }
    suspend fun cherche(q: String): ReponseMusique<ResultatsMusique> = lis("$BASE/chercher?q=${enc(q)}") { o ->
        ResultatsMusique(elements(o["titres"]), elements(o["albums"]), elements(o["artistes"]), elements(o["playlists"]), elements(o["radios"]))
    }
    suspend fun bibliotheque(type: TypeMusique, favoris: Boolean = false): ReponseMusique<List<ElementMusique>> =
        lis("$BASE/bibliotheque?type=${type.mot}${if (favoris) "&favori=1" else ""}") { elements(it["elements"]) }

    suspend fun commande(mot: String, valeur: Double? = null): ReponseMusique<Unit> =
        envoie("commande", buildMap { put("commande", JsonPrimitive(mot)); valeur?.let { put("valeur", JsonPrimitive(it)) } })
    suspend fun joue(e: ElementMusique, mode: ModeJouer): ReponseMusique<Unit> =
        envoie("jouer", mapOf("uri" to JsonPrimitive(e.uri), "type" to JsonPrimitive(e.type.mot), "mode" to JsonPrimitive(mode.mot)))
    suspend fun favori(): ReponseMusique<Unit> = envoie("favori", emptyMap())

    /** La pochette de ce qui joue ; null : aucune, ou injoignable. */
    suspend fun pochette(l: LectureVue): ByteArray? = l.pochette?.let { octets("$BASE/pochette?lecteur=${enc(l.lecteur)}&v=${enc(it)}") }
    suspend fun image(id: String): ByteArray? = octets("$BASE/image/${enc(id)}")

    /** Ce que joue vraiment l'autoradio ; faux : pas parti (à redire). Un morceau remplacé (409) est bien « dit ». */
    suspend fun dit(id: String, quoi: QuoiEnceinte, ms: Long?): Boolean = try {
        val corps = JsonObject(buildMap { put("id", JsonPrimitive(id)); put("quoi", JsonPrimitive(quoi.mot)); ms?.let { put("ms", JsonPrimitive(it.coerceIn(0, 86_400_000))) } })
        porte()?.appel("POST", "/site/app/musique/enceinte/etat", corps.toString().toByteArray())?.status in setOf(200, 400, 409)
    } catch (e: CancellationException) { throw e } catch (_: Exception) { false }

    private suspend fun octets(chemin: String): ByteArray? = try {
        (porte() as? PorteOctets)?.octets(chemin)?.takeIf { it.status == 200 && it.type?.startsWith("image/") == true }?.bytes
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    private suspend fun envoie(geste: String, corps: Map<String, JsonPrimitive>): ReponseMusique<Unit> =
        demande("POST", "$BASE/$geste", JsonObject(corps).toString().toByteArray()) { }
    private suspend fun <T> lis(chemin: String, lit: (JsonObject) -> T?): ReponseMusique<T> = demande("GET", chemin, null, lit)

    private suspend fun <T> demande(methode: String, chemin: String, corps: ByteArray?, lit: (JsonObject) -> T?): ReponseMusique<T> {
        val p = porte() ?: return ReponseMusique.Refus("Cet autoradio n'est pas appairé à Igor.")
        val a = try { p.appel(methode, chemin, corps) } catch (e: CancellationException) { throw e } catch (_: Exception) { return ReponseMusique.Refus("Igor est hors ligne.") }
        val o = runCatching { Json.parseToJsonElement(a.body) as JsonObject }.getOrNull()
        if (a.status != 200) return ReponseMusique.Refus(phrase(a.status, (o?.get("error") as? JsonPrimitive)?.content), a.status)
        return o?.let(lit)?.let { ReponseMusique.Ok(it) } ?: ReponseMusique.Refus("La réponse d'Igor est illisible.", 200)
    }

    companion object {
        private const val BASE = "/site/app/musique/lecteur"
        private val IMAGE = Regex("^[A-Za-z0-9_-]{1,80}$")
        private fun enc(t: String) = URLEncoder.encode(t, "UTF-8").replace("+", "%20")

        fun phrase(code: Int, erreur: String?): String = when {
            code == 409 && erreur == "absente" -> "L'enceinte « Autoradio » n'est pas encore dans Music Assistant."
            code == 409 -> "Ce titre ne se met pas en favori d'ici."
            code == 403 -> "L'autoradio n'a pas le droit de jouer cette musique : son rôle est à compléter."
            code == 404 -> "Igor n'a pas encore la musique de l'autoradio : à mettre à jour."
            code == 429 -> "Trop de demandes : attendre une minute."
            code == 503 -> "Music Assistant n'est pas réglé dans Igor."
            code == 502 -> "Music Assistant ne répond pas."
            else -> "Igor a répondu $code."
        }

        private fun JsonObject.mot(k: String, n: Int = 160): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.take(n)?.takeIf { it.isNotEmpty() }
        private fun JsonObject.entier(k: String): Int? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() && it in 0.0..1e6 }?.toInt()

        fun element(o: JsonObject): ElementMusique? {
            val type = TypeMusique.entries.firstOrNull { it.mot == o.mot("type") } ?: return null
            return ElementMusique(o.mot("uri", 300) ?: return null, type, o.mot("nom") ?: return null, o.mot("artiste"), o.mot("album"), o.entier("duree"), o.mot("image", 80)?.takeIf(IMAGE::matches))
        }
        private fun elements(a: kotlinx.serialization.json.JsonElement?): List<ElementMusique> = (a as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::element) }.take(50)

        fun lecture(o: JsonObject): LectureVue? {
            val e = o["etat"] as? JsonObject ?: return null
            return LectureVue(
                o.mot("lecteur") ?: return null,
                when (e.mot("etat")) { "lecture" -> EtatLecture.Lecture; "pause" -> EtatLecture.Pause; "arret" -> EtatLecture.Arret; else -> EtatLecture.Indisponible },
                e.mot("titre"), e.mot("artiste"), e.mot("album"), e.entier("duree"), e.entier("position"), e.entier("volume")?.coerceIn(0, 100),
                (e["aleatoire"] as? JsonPrimitive)?.booleanOrNull == true,
                Repetition.entries.firstOrNull { it.mot == e.mot("repetition") } ?: Repetition.Non,
                e.mot("pochette", 80)?.takeIf(IMAGE::matches), elements((o["file"] as? JsonObject)?.get("suivants")),
            )
        }
    }
}
