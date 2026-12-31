package work.igor.voiture.musique

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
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
enum class TypeMusique(val mot: String) { Titre("track"), Album("album"), Artiste("artist"), Playlist("playlist"), Radio("radio"), Podcast("podcast"), Episode("podcast_episode") }
/** Tout de suite, juste après, à la fin de la file, ou à la place de la file. */
enum class ModeJouer(val mot: String) { Maintenant("play"), Ensuite("next"), File("add"), Remplacer("replace") }

data class ElementMusique(
    val uri: String, val type: TypeMusique, val nom: String, val artiste: String? = null, val album: String? = null,
    val dureeS: Int? = null, val image: String? = null,
    /** Le jour d'un épisode, « 2026-12-28 ». */
    val date: String? = null,
    /** L'année d'un album, « 2023 ». */
    val annee: String? = null,
    /** Aimé, ou suivi pour un podcast. */
    val favori: Boolean = false,
    /** Un podcast qu'Igor propose, sans qu'il soit suivi. */
    val propose: Boolean = false,
) {
    /** Une playlist gardée par Igor : lui seul peut y ajouter un titre. */
    val dIgor: Boolean get() = type == TypeMusique.Playlist && uri.startsWith("igor://")
}

/** Ce que joue le lecteur « Autoradio » de Music Assistant ; [position] datée par l'écran qui l'a reçue. */
data class LectureVue(
    val lecteur: String, val etat: EtatLecture, val titre: String? = null, val artiste: String? = null, val album: String? = null,
    val dureeS: Int? = null, val positionS: Int? = null, val volume: Int? = null, val aleatoire: Boolean = false,
    val repetition: Repetition = Repetition.Non, val pochette: String? = null, val suivants: List<ElementMusique> = emptyList(),
    /** Toutes les enceintes que l'appareil peut commander (l'autoradio : la sienne seule). */
    val lecteurs: List<EnceinteVue> = emptyList(),
    /** Ce qui joue tel que Music Assistant le connaît : une radio se garde ainsi dans les stations. */
    val courant: ElementMusique? = null,
    val muet: Boolean = false,
) {
    val enceinte: EnceinteVue? get() = lecteurs.firstOrNull { it.lecteur == lecteur }
}

/** Une enceinte de la maison ; [groupe] : celles qui jouent avec elle, elle comprise (vide : seule). */
data class EnceinteVue(val lecteur: String, val nom: String, val etat: EtatLecture, val groupe: List<String> = emptyList())

/**
 * Une playlist, un album, un artiste ou un podcast ouvert : ses titres, ses albums ou ses épisodes, deux cents à la fois. [recus] :
 * combien Igor en a envoyé (la suite se demande après eux) ; [encours] : Music Assistant lit encore la liste, à redemander.
 */
data class ContenuMusique(val titre: String?, val elements: List<ElementMusique>, val recus: Int = elements.size, val total: Int = recus, val encours: Boolean = false)

data class ResultatsMusique(
    val titres: List<ElementMusique> = emptyList(), val albums: List<ElementMusique> = emptyList(), val artistes: List<ElementMusique> = emptyList(),
    val playlists: List<ElementMusique> = emptyList(), val radios: List<ElementMusique> = emptyList(), val podcasts: List<ElementMusique> = emptyList(),
    /** Le meilleur résultat, de n'importe quel genre ; [meilleurs] : les titres de l'artiste, quand c'en est un. */
    val premier: ElementMusique? = null, val meilleurs: List<ElementMusique> = emptyList(),
) {
    val vide: Boolean get() = titres.isEmpty() && albums.isEmpty() && artistes.isEmpty() && playlists.isEmpty() && radios.isEmpty() && podcasts.isEmpty()
    fun de(t: TypeMusique): List<ElementMusique> = when (t) { TypeMusique.Titre -> titres; TypeMusique.Album -> albums; TypeMusique.Artiste -> artistes; TypeMusique.Playlist -> playlists; TypeMusique.Radio -> radios; TypeMusique.Podcast -> podcasts; TypeMusique.Episode -> emptyList() }
}

/** La page d'un artiste (croquis 240) ; une liste vide : sa partie n'apparaît pas. */
data class ArtisteVue(
    val nom: String, val image: String? = null, val meilleurs: List<ElementMusique> = emptyList(), val albums: List<ElementMusique> = emptyList(),
    val singles: List<ElementMusique> = emptyList(), val apparitions: List<ElementMusique> = emptyList(), val proches: List<ElementMusique> = emptyList(),
    /** Tout n'est pas encore là : à redemander. */
    val encours: Boolean = false,
) { val vide: Boolean get() = meilleurs.isEmpty() && albums.isEmpty() && singles.isEmpty() && apparitions.isEmpty() && proches.isEmpty() }

/** Sa présentation, en texte brut ; null : aucune. */
data class Apropos(val texte: String?)

sealed interface ReponseMusique<out T> {
    data class Ok<T>(val valeur: T) : ReponseMusique<T>
    /** Pourquoi, à montrer tel quel. */
    data class Refus(val phrase: String, val code: Int = 0) : ReponseMusique<Nothing>
}

/**
 * La musique de la maison (`/site/app/musique/lecteur…`), par la porte signée. À l'autoradio, Igor n'ouvre que son propre
 * lecteur ; au téléphone, [lecteur] dit quelle enceinte on commande (null : celle par défaut). Jamais d'exception : un échec
 * est un [ReponseMusique.Refus]. Les images sont des numéros, jamais des adresses ; [images] : celles déjà reçues.
 */
class ClientMusique(private val images: ImagesGardees? = null, private val lecteur: () -> String? = { null }, private val porte: () -> Porte?) {
    suspend fun lecture(de: String? = lecteur()): ReponseMusique<LectureVue> = lis(BASE + (de?.let { "?lecteur=${enc(it)}" } ?: "")) { lecture(it) }
    /** [type] : un seul genre, avec plus de résultats ; null : un peu de tout. */
    suspend fun cherche(q: String, type: TypeMusique? = null): ReponseMusique<ResultatsMusique> = lis("$BASE/chercher?q=${enc(q)}${type?.let { "&type=${it.mot}" } ?: ""}") { o ->
        ResultatsMusique(elements(o["titres"]), elements(o["albums"]), elements(o["artistes"]), elements(o["playlists"]), elements(o["radios"]), elements(o["podcasts"]),
            (o["premier"] as? JsonObject)?.let(::element), elements(o["meilleurs"], 5))
    }
    /** La page d'un artiste ; son nom sert à ceux de la bibliothèque. Elle peut prendre plusieurs secondes. */
    suspend fun artiste(e: ElementMusique): ReponseMusique<ArtisteVue> =
        lis("$BASE/artiste?uri=${enc(e.uri)}&nom=${enc(e.nom)}${lecteur()?.let { "&lecteur=${enc(it)}" } ?: ""}", SANS_ARTISTE) { o ->
            ArtisteVue(o.mot("nom") ?: e.nom, o.mot("image", 80)?.takeIf(IMAGE::matches), elements(o["meilleurs"]), elements(o["albums"], 200), elements(o["singles"], 200), elements(o["apparitions"], 200), elements(o["proches"]), o.vrai("encours"))
        }
    suspend fun apropos(e: ElementMusique): ReponseMusique<Apropos> = lis("$BASE/apropos?uri=${enc(e.uri)}&nom=${enc(e.nom)}") { Apropos(it.mot("texte", 4_000)) }

    suspend fun bibliotheque(type: TypeMusique, favoris: Boolean = false): ReponseMusique<List<ElementMusique>> =
        lis("$BASE/bibliotheque?type=${type.mot}${if (favoris) "&favori=1" else ""}") { elements(it["elements"]) }

    /** Les derniers écoutés de ce genre, le plus récent d'abord ; rien d'un Igor d'avant, qui ne sait pas les trier. */
    suspend fun recents(type: TypeMusique): ReponseMusique<List<ElementMusique>> = lis("$BASE/bibliotheque?type=${type.mot}&recents=1") { if ((it["recents"] as? JsonPrimitive)?.booleanOrNull == true) elements(it["elements"]) else emptyList() }

    /** Ce que contient une playlist, un album, un artiste ou un podcast, à partir du rang [depuis]. */
    suspend fun contenu(e: ElementMusique, depuis: Int = 0): ReponseMusique<ContenuMusique> =
        lis("$BASE/contenu?uri=${enc(e.uri)}&type=${e.type.mot}${if (depuis > 0) "&depuis=$depuis" else ""}${lecteur()?.let { "&lecteur=${enc(it)}" } ?: ""}", SANS_CONTENU) { o ->
            val recus = (o["elements"] as? JsonArray)?.size ?: 0
            ContenuMusique(o.mot("titre"), elements(o["elements"], 200), recus, o.entier("total") ?: (depuis + recus), o.vrai("encours"))
        }

    suspend fun commande(mot: String, valeur: Double? = null, a: String? = lecteur()): ReponseMusique<Unit> =
        envoie("commande", buildMap { a?.let { put("lecteur", JsonPrimitive(it)) }; put("commande", JsonPrimitive(mot)); valeur?.let { put("valeur", JsonPrimitive(it)) } })
    /** Vrai : la liste se prépare, la musique partira seule. */
    suspend fun joue(e: ElementMusique, mode: ModeJouer): ReponseMusique<Boolean> =
        envoie("jouer", ici() + mapOf("uri" to JsonPrimitive(e.uri), "type" to JsonPrimitive(e.type.mot), "mode" to JsonPrimitive(mode.mot))) { it.vrai("encours") }
    /** Un titre, puis des titres proches, sans fin ; même réponse que [joue]. Un Igor d'avant exige un mode. */
    suspend fun mix(e: ElementMusique): ReponseMusique<Boolean> =
        envoie("jouer", ici() + mapOf("uri" to JsonPrimitive(e.uri), "type" to JsonPrimitive(e.type.mot), "mix" to JsonPrimitive(true))) { it.vrai("encours") }
            .let { if (it is ReponseMusique.Refus && it.code == 400) it.copy(phrase = "Le mix demande un Igor plus récent.") else it }
    suspend fun favori(): ReponseMusique<Unit> = envoie("favori", ici())
    /** [avec] joue la même chose que [chef], ou la quitte. */
    suspend fun groupe(chef: String, avec: String, joindre: Boolean): ReponseMusique<Unit> =
        envoie("groupe", mapOf("lecteur" to JsonPrimitive(chef), "avec" to JsonArray(listOf(JsonPrimitive(avec))), "action" to JsonPrimitive(if (joindre) "joindre" else "quitter")))
    /** Les stations que la maison a gardées, la dernière ajoutée d'abord. */
    suspend fun stations(): ReponseMusique<List<ElementMusique>> = lis("$BASE/stations", SANS_STATIONS) { elements(it["stations"], 100) }
    suspend fun ajouteStation(x: ElementMusique): ReponseMusique<Unit> =
        envoie("stations", buildMap { put("uri", JsonPrimitive(x.uri)); put("nom", JsonPrimitive(x.nom)); x.image?.let { put("image", JsonPrimitive(it)) } }, SANS_STATIONS)
    suspend fun retireStation(x: ElementMusique): ReponseMusique<Unit> = envoie("stations", mapOf("uri" to JsonPrimitive(x.uri), "retirer" to JsonPrimitive(true)), SANS_STATIONS)
    /** Suivre un podcast, ou ne plus le suivre. */
    suspend fun suis(x: ElementMusique, oui: Boolean): ReponseMusique<Unit> =
        envoie("podcasts", if (oui) buildMap { put("uri", JsonPrimitive(x.uri)); put("nom", JsonPrimitive(x.nom)); x.image?.let { put("image", JsonPrimitive(it)) } } else mapOf("uri" to JsonPrimitive(x.uri), "retirer" to JsonPrimitive(true)), SANS_PLAYLISTS)
    suspend fun creePlaylist(nom: String, titre: ElementMusique?): ReponseMusique<Unit> = envoie("playlists", buildMap { put("nom", JsonPrimitive(nom)); titre?.let { put("titre", enTitre(it)) } }, SANS_PLAYLISTS)
    suspend fun ajoute(playlist: ElementMusique, titre: ElementMusique): ReponseMusique<Unit> = envoie("playlists", mapOf("uri" to JsonPrimitive(playlist.uri), "titre" to enTitre(titre)), SANS_PLAYLISTS)
    suspend fun retire(playlist: ElementMusique, titre: ElementMusique): ReponseMusique<Unit> = envoie("playlists", mapOf("uri" to JsonPrimitive(playlist.uri), "retirer" to JsonPrimitive(titre.uri)), SANS_PLAYLISTS)
    suspend fun supprimePlaylist(x: ElementMusique): ReponseMusique<Unit> = envoie("playlists", mapOf("uri" to JsonPrimitive(x.uri), "supprimer" to JsonPrimitive(true)), SANS_PLAYLISTS)
    private fun enTitre(x: ElementMusique) = JsonObject(buildMap {
        put("uri", JsonPrimitive(x.uri)); put("nom", JsonPrimitive(x.nom)); x.artiste?.let { put("artiste", JsonPrimitive(it)) }
        x.dureeS?.takeIf { it > 0 }?.let { put("duree", JsonPrimitive(it)) }; x.image?.let { put("image", JsonPrimitive(it)) }
    })
    private fun ici(): Map<String, JsonPrimitive> = lecteur()?.let { mapOf("lecteur" to JsonPrimitive(it)) }.orEmpty()

    /** La pochette de ce qui joue ; null : aucune, ou injoignable. */
    suspend fun pochette(l: LectureVue): ByteArray? = l.pochette?.let { octets("p-$it", "$BASE/pochette?lecteur=${enc(l.lecteur)}&v=${enc(it)}") }
    suspend fun image(id: String): ByteArray? = octets("i-$id", "$BASE/image/${enc(id)}")
    /** Reçue mais illisible : elle sera redemandée au lieu de rester ainsi sur l'appareil. */
    suspend fun oublieImage(id: String) = withContext(Dispatchers.IO) { images?.efface("i-$id") }

    /** Ce que joue vraiment l'autoradio ; faux : pas parti (à redire). Un morceau remplacé (409) est bien « dit ». */
    suspend fun dit(id: String, quoi: QuoiEnceinte, ms: Long?): Boolean = try {
        val corps = JsonObject(buildMap { put("id", JsonPrimitive(id)); put("quoi", JsonPrimitive(quoi.mot)); ms?.let { put("ms", JsonPrimitive(it.coerceIn(0, 86_400_000))) } })
        porte()?.appel("POST", "/site/app/musique/enceinte/etat", corps.toString().toByteArray())?.status in setOf(200, 400, 409)
    } catch (e: CancellationException) { throw e } catch (_: Exception) { false }

    private suspend fun octets(cle: String, chemin: String): ByteArray? = try {
        withContext(Dispatchers.IO) { images?.lit(cle) }
            ?: (porte() as? PorteOctets)?.octets(chemin)?.takeIf { it.status == 200 && it.type?.startsWith("image/") == true }?.bytes
                ?.also { withContext(Dispatchers.IO) { images?.ecrit(cle, it) } }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    private suspend fun envoie(geste: String, corps: Map<String, JsonElement>, absent: String = A_JOUR): ReponseMusique<Unit> = envoie(geste, corps, absent) { }
    private suspend fun <T> envoie(geste: String, corps: Map<String, JsonElement>, absent: String = A_JOUR, lit: (JsonObject) -> T?): ReponseMusique<T> =
        demande("POST", "$BASE/$geste", JsonObject(corps).toString().toByteArray(), absent, lit)
    private suspend fun <T> lis(chemin: String, absent: String = A_JOUR, lit: (JsonObject) -> T?): ReponseMusique<T> = demande("GET", chemin, null, absent, lit)

    private suspend fun <T> demande(methode: String, chemin: String, corps: ByteArray?, absent: String = A_JOUR, lit: (JsonObject) -> T?): ReponseMusique<T> {
        val p = porte() ?: return ReponseMusique.Refus("Cet appareil n'est pas appairé à Igor.")
        val a = try { p.appel(methode, chemin, corps) } catch (e: CancellationException) { throw e } catch (_: Exception) { return ReponseMusique.Refus("Igor est hors ligne.") }
        val o = runCatching { Json.parseToJsonElement(a.body) as JsonObject }.getOrNull()
        if (a.status != 200) return ReponseMusique.Refus(phrase(a.status, (o?.get("error") as? JsonPrimitive)?.content, absent), a.status)
        return o?.let(lit)?.let { ReponseMusique.Ok(it) } ?: ReponseMusique.Refus("La réponse d'Igor est illisible.", 200)
    }

    companion object {
        private const val BASE = "/site/app/musique/lecteur"
        private val JOUR = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val ANNEE = Regex("^\\d{4}$")
        private val IMAGE = Regex("^[A-Za-z0-9_-]{1,80}$")
        private fun enc(t: String) = URLEncoder.encode(t, "UTF-8").replace("+", "%20")

        /** Un Igor d'avant ne sait pas ouvrir une playlist. */
        private const val A_JOUR = "La musique demande un Igor plus récent."
        private const val SANS_CONTENU = "Le détail demande un Igor plus récent."

        private const val SANS_ARTISTE = "La page d'artiste demande un Igor plus récent."
        private const val SANS_STATIONS = "Les stations demandent un Igor plus récent."
        private const val SANS_PLAYLISTS = "Les playlists demandent un Igor plus récent."

        fun phrase(code: Int, erreur: String?, absent: String = A_JOUR): String = when {
            code == 409 && erreur == "absente" -> "L'enceinte « Autoradio » n'est pas encore dans Music Assistant."
            code == 409 && erreur == "deja" -> "Déjà dans cette playlist."
            code == 409 && erreur == "pleine" -> if (absent == SANS_PLAYLISTS) "Liste complète." else "Cent stations au plus."
            code == 409 && erreur == "encours" -> "Music Assistant prépare déjà une liste."
            code == 409 -> "Favori impossible pour ce titre."
            code == 403 -> "Musique non autorisée pour cet appareil : rôle à compléter dans Igor."
            code == 404 && erreur == "sans_episodes" -> "Liste des épisodes indisponible pour ce podcast."
            code == 404 && erreur == "introuvable" && absent == SANS_ARTISTE -> "Artiste introuvable."
            code == 404 && erreur == "introuvable" && absent == SANS_PLAYLISTS -> "Playlist introuvable."
            code == 404 -> absent
            code == 429 -> "Trop de demandes : attendre une minute."
            code == 503 -> "Music Assistant est à régler dans Igor."
            code == 502 -> "Music Assistant est hors ligne."
            else -> "Igor a répondu $code."
        }

        private fun JsonObject.mot(k: String, n: Int = 160): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.take(n)?.takeIf { it.isNotEmpty() }
        private fun JsonObject.vrai(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull == true
        private fun JsonObject.entier(k: String): Int? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() && it in 0.0..1e6 }?.toInt()

        fun element(o: JsonObject): ElementMusique? {
            val type = TypeMusique.entries.firstOrNull { it.mot == o.mot("type") } ?: return null
            return ElementMusique(o.mot("uri", 300) ?: return null, type, o.mot("nom") ?: return null, o.mot("artiste"), o.mot("album"), o.entier("duree"), o.mot("image", 80)?.takeIf(IMAGE::matches), o.mot("date", 10)?.takeIf(JOUR::matches), o.mot("annee", 5)?.takeIf(ANNEE::matches), favori = o.vrai("favori"), propose = o.vrai("propose"))
        }
        private fun elements(a: JsonElement?, max: Int = 50): List<ElementMusique> = (a as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::element) }.take(max)

        private fun etat(m: String?) = when (m) { "lecture" -> EtatLecture.Lecture; "pause" -> EtatLecture.Pause; "arret" -> EtatLecture.Arret; else -> EtatLecture.Indisponible }
        private fun enceinte(o: JsonObject): EnceinteVue? {
            val id = o.mot("lecteur") ?: return null
            return EnceinteVue(id, o.mot("nom", 60) ?: return null, etat(o.mot("etat")), (o["groupe"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.take(30))
        }

        fun lecture(o: JsonObject): LectureVue? {
            val e = o["etat"] as? JsonObject ?: return null
            return LectureVue(
                o.mot("lecteur") ?: return null,
                etat(e.mot("etat")),
                e.mot("titre"), e.mot("artiste"), e.mot("album"), e.entier("duree"), e.entier("position"), e.entier("volume")?.coerceIn(0, 100),
                (e["aleatoire"] as? JsonPrimitive)?.booleanOrNull == true,
                Repetition.entries.firstOrNull { it.mot == e.mot("repetition") } ?: Repetition.Non,
                e.mot("pochette", 80)?.takeIf(IMAGE::matches), elements((o["file"] as? JsonObject)?.get("suivants")),
                (o["lecteurs"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::enceinte) }.take(30),
                ((o["file"] as? JsonObject)?.get("courant") as? JsonObject)?.let(::element),
                (e["muet"] as? JsonPrimitive)?.booleanOrNull == true,
            )
        }
    }
}
