package work.igor.voiture.musique

import kotlinx.coroutines.CancellationException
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

/** Où la musique peut jouer ; [mot] est celui du contrat. */
enum class GenreEnceinte(val mot: String) { Telephone("telephone"), Voiture("voiture"), Pc("pc"), Maison("maison") }

/** Que faire de la musique qui joue ailleurs quand on arrive : la proposer (d'office), la prendre, ou se taire. */
enum class SuiteMusique(val mot: String) { Proposer("proposer"), Auto("auto"), Jamais("jamais") }

/** Une des enceintes ; [present] faux : éteinte ou endormie, « Déplacer » essaie de la réveiller. */
data class EnceintePartout(
    val genre: GenreEnceinte, val nom: String, val lecteur: String?, val etat: EtatLecture, val ici: Boolean, val present: Boolean,
    val titre: String? = null, val artiste: String? = null, val album: String? = null, val dureeS: Int? = null, val positionS: Int? = null,
    val pochette: String? = null, val volume: Int? = null, val groupe: List<String> = emptyList(),
) {
    /** Ce qui la désigne dans un geste : son genre, seul de son espèce et toujours vrai ; une pièce de la maison, son lecteur. */
    val cle: String get() = lecteur?.takeIf { genre == GenreEnceinte.Maison } ?: genre.mot
}

/** L'arrêt programmé : à une heure (ms depuis 1970), ou à la fin du titre. */
sealed interface ArretMusique {
    data class A(val ms: Long) : ArretMusique
    data object FinDuTitre : ArretMusique
}

data class VuePartout(
    val enceintes: List<EnceintePartout>, val joue: EnceintePartout?, val proposer: EnceintePartout?,
    val suite: SuiteMusique = SuiteMusique.Proposer, val arret: ArretMusique? = null, val paroles: Boolean = false,
) {
    val ici: EnceintePartout? get() = enceintes.firstOrNull { it.ici }
}

data class FileVue(val courant: ElementMusique?, val elements: List<ElementMusique>, val total: Int, val modifiable: Boolean)
data class LigneParoles(val ms: Long?, val texte: String)
data class ParolesVue(val titre: String?, val lignes: List<LigneParoles>, val synchro: Boolean)
data class SelectionVue(val cle: String, val titre: String, val sous: String?, val n: Int)

/** Ce qu'il faut dire de ce refus ; null : rien, un geste plus récent l'emporte. */
val ReponseMusique.Refus.aDire: String? get() = phrase.takeIf { it != ClientPartout.REMPLACE }

/** La musique partout (`/site/app/musique/partout…`), par la porte signée. Jamais d'exception : un échec est un [ReponseMusique.Refus]. */
class ClientPartout(private val porte: () -> Porte?) {
    suspend fun vue(): ReponseMusique<VuePartout> = demande("GET", BASE, null, ::vue)
    /** [vers] et [de] : un [EnceintePartout.cle] ; [de] omis : là où joue la musique ; [lecture] vrai : elle repart, même en pause. Rend le lecteur d'arrivée. */
    suspend fun deplace(vers: String, de: String? = null, lecture: Boolean? = null): ReponseMusique<String?> =
        envoie("deplacer", buildMap { put("vers", JsonPrimitive(vers)); de?.let { put("de", JsonPrimitive(it)) }; lecture?.let { put("lecture", JsonPrimitive(it)) } }) { it.mot("lecteur") }
    suspend fun file(lecteur: String): ReponseMusique<FileVue> = demande("GET", "$BASE/file?lecteur=${enc(lecteur)}", null) { o ->
        FileVue((o["courant"] as? JsonObject)?.let(ClientMusique::element), elements(o["elements"]), o.nombre("total")?.toInt() ?: 0, o.vrai("modifiable"))
    }
    /** La suite de la file, dans cet ordre ; ce qui manque en est retiré. */
    suspend fun range(lecteur: String, courant: String, ordre: List<String>): ReponseMusique<Unit> =
        envoie("file", mapOf("lecteur" to JsonPrimitive(lecteur), "courant" to JsonPrimitive(courant), "ordre" to JsonArray(ordre.map(::JsonPrimitive)))) { }
    suspend fun paroles(lecteur: String): ReponseMusique<ParolesVue> = demande("GET", "$BASE/paroles?lecteur=${enc(lecteur)}", null) { o ->
        ParolesVue(o.mot("titre"), (o["lignes"] as? JsonArray).orEmpty().mapNotNull { x -> (x as? JsonObject)?.let { LigneParoles(it.nombre("ms")?.toLong(), (it["texte"] as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.take(300) ?: return@let null) } }.take(400), o.vrai("synchro"))
    }
    suspend fun arretDans(minutes: Int): ReponseMusique<Unit> = envoie("arret", mapOf("minutes" to JsonPrimitive(minutes))) { }
    suspend fun arretFinDuTitre(): ReponseMusique<Unit> = envoie("arret", mapOf("fin" to JsonPrimitive(true))) { }
    suspend fun arretAnnule(): ReponseMusique<Unit> = envoie("arret", mapOf("annuler" to JsonPrimitive(true))) { }
    suspend fun suite(s: SuiteMusique): ReponseMusique<Unit> = envoie("suite", mapOf("suite" to JsonPrimitive(s.mot))) { }
    suspend fun selections(): ReponseMusique<List<SelectionVue>> = demande("GET", "$BASE/selections", null) { o ->
        (o["selections"] as? JsonArray).orEmpty().mapNotNull { x -> (x as? JsonObject)?.let { SelectionVue(it.mot("cle", 60) ?: return@let null, it.mot("titre") ?: return@let null, it.mot("sous"), it.nombre("n")?.toInt() ?: 0) } }.take(12)
    }
    suspend fun joueSelection(cle: String, vers: String? = null): ReponseMusique<Unit> =
        envoie("selection", buildMap { put("cle", JsonPrimitive(cle)); vers?.let { put("vers", JsonPrimitive(it)) } }) { }
    /** La pochette de ce que joue une enceinte ; null : aucune, ou hors ligne. */
    suspend fun pochette(e: EnceintePartout): ByteArray? = e.pochette?.let { v ->
        try {
            (porte() as? PorteOctets)?.octets("$BASE/pochette?de=${enc(e.cle)}&v=${enc(v)}")?.takeIf { it.status == 200 && it.type?.startsWith("image/") == true }?.bytes
        } catch (x: CancellationException) { throw x } catch (_: Exception) { null }
    }

    private suspend fun <T> envoie(geste: String, corps: Map<String, JsonElement>, lit: (JsonObject) -> T): ReponseMusique<T> =
        demande("POST", "$BASE/$geste", JsonObject(corps).toString().toByteArray(), lit)

    private suspend fun <T> demande(methode: String, chemin: String, corps: ByteArray?, lit: (JsonObject) -> T?): ReponseMusique<T> {
        val p = porte() ?: return ReponseMusique.Refus("Cet appareil n'est pas appairé à Igor.")
        val a = try { p.appel(methode, chemin, corps) } catch (e: CancellationException) { throw e } catch (_: Exception) { return ReponseMusique.Refus("Igor est hors ligne.") }
        val o = runCatching { Json.parseToJsonElement(a.body) as JsonObject }.getOrNull()
        if (a.status != 200) return ReponseMusique.Refus(phrase(a.status, (o?.get("error") as? JsonPrimitive)?.content), a.status)
        // Un « null » lu (aucun lecteur rendu) reste une réussite ; seule une réponse illisible est un refus.
        return if (o == null) ReponseMusique.Refus("La réponse d'Igor est illisible.", 200) else lit(o).let { @Suppress("UNCHECKED_CAST") ReponseMusique.Ok(it as T) }
    }

    companion object {
        private const val BASE = "/site/app/musique/partout"
        private val VERSION = Regex("^[A-Za-z0-9_-]{1,80}$")
        private fun enc(t: String) = URLEncoder.encode(t, "UTF-8").replace("+", "%20")
        private fun JsonObject.mot(k: String, n: Int = 160): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.take(n)?.takeIf { it.isNotEmpty() }
        private fun JsonObject.nombre(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() && it in 0.0..1e14 }
        private fun JsonObject.vrai(k: String): Boolean = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true
        private fun elements(a: JsonElement?): List<ElementMusique> = (a as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(ClientMusique::element) }.take(200)

        /** Un geste plus récent a pris la place de celui-ci : à ne pas montrer comme un refus. */
        const val REMPLACE = "Un geste plus récent l'emporte."

        fun phrase(code: Int, erreur: String?): String = when {
            code == 409 && erreur == "absente" -> "L'appareil est éteint ou hors ligne."
            code == 409 && erreur == "vide" -> "Aucune musique à déplacer."
            code == 409 && erreur == "change" -> "La file a changé entre-temps."
            code == 409 && erreur == "remplace" -> REMPLACE
            code == 409 && erreur == "encours" -> "Music Assistant prépare encore la liste."
            code == 404 && erreur == "sans_paroles" -> "Paroles introuvables pour ce titre."
            code == 404 && erreur == null -> "La musique partout demande un Igor plus récent."
            else -> ClientMusique.phrase(code, erreur)
        }

        fun vue(o: JsonObject): VuePartout {
            val l = (o["enceintes"] as? JsonArray).orEmpty().map { (it as? JsonObject)?.let(::enceinte) }
            fun a(k: String) = o.nombre(k)?.toInt()?.let(l::getOrNull)
            val arret = o["arret"] as? JsonObject
            return VuePartout(
                l.filterNotNull().take(30), a("joue"), a("proposer"), SuiteMusique.entries.firstOrNull { it.mot == o.mot("suite") } ?: SuiteMusique.Proposer,
                arret?.nombre("a")?.let { ArretMusique.A(it.toLong()) } ?: ArretMusique.FinDuTitre.takeIf { arret?.vrai("fin") == true }, o.vrai("paroles"),
            )
        }

        private fun enceinte(o: JsonObject): EnceintePartout? = EnceintePartout(
            GenreEnceinte.entries.firstOrNull { it.mot == o.mot("genre") } ?: return null, o.mot("nom", 60) ?: return null, o.mot("lecteur"),
            when (o.mot("etat")) { "lecture" -> EtatLecture.Lecture; "pause" -> EtatLecture.Pause; "arret" -> EtatLecture.Arret; else -> EtatLecture.Indisponible },
            o.vrai("ici"), o.vrai("present"), o.mot("titre"), o.mot("artiste"), o.mot("album"), o.nombre("duree")?.toInt(), o.nombre("position")?.toInt(),
            o.mot("pochette", 80)?.takeIf(VERSION::matches), o.nombre("volume")?.toInt()?.coerceIn(0, 100),
            (o["groupe"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.take(30),
        )
    }
}
