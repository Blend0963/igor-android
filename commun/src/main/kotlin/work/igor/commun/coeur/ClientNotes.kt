package work.igor.commun.coeur

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Porte
import work.igor.commun.SiteException

/*
 * Les notes (conception « notes » du 10 décembre 2026, croquis 92 ; `/site/app/notes`). Une note est un texte Markdown
 * gardé par le cœur ; une liste (de courses) est une note de sorte « liste » qu'on modifie par opérations (ajoute,
 * coche…), rejouables sans doublon. Igor ne lit une note que si on le permet : fermée par défaut.
 */

enum class SorteNote(val cle: String) { NOTE("note"), LISTE("liste") }

/** Ce qu'Igor peut faire d'une note : rien (par défaut), la lire, ou la lire et y ajouter. */
enum class NiveauIgor(val cle: String, val nom: String) {
    FERMEE("fermee", "Fermée"), LECTURE("lecture", "Lecture"), AJOUT("ajout", "Lecture et ajout"),
}

data class Note(
    val id: String, val proprietaire: String, val commune: Boolean, val sorte: SorteNote, val titre: String, val corps: String,
    val etiquettes: List<String>, val epinglee: Boolean, val igor: NiveauIgor, val local: Boolean, val version: Int,
    val cree: Long, val modifiee: Long, val par: String, val conflit: Boolean, val supprimee: Long? = null,
)

data class ListeNotes(val notes: List<Note>, val maintenant: Long)

data class NouvelleNote(
    val id: String, val corps: String, val sorte: SorteNote = SorteNote.NOTE, val commune: Boolean = false,
    val igor: NiveauIgor = NiveauIgor.FERMEE, val local: Boolean = false,
)

enum class Fusion(val cle: String) { AUCUNE("aucune"), FUSIONNEE("fusionnee"), COPIE("copie") }

data class EnvoiNote(val note: Note, val fusion: Fusion, val copie: Note?)

data class ResultatListe(val note: Note, val ajoutes: List<String>, val deja: List<String>, val inconnus: List<String>, val refuses: List<String>)

sealed interface OpListe {
    data class Ajoute(val texte: String, val quantite: String? = null) : OpListe
    data class Coche(val texte: String) : OpListe
    data class Decoche(val texte: String) : OpListe
    data class Retire(val texte: String) : OpListe
    data object VidePanier : OpListe
}

class ClientNotes(private val porte: Porte) {
    suspend fun liste(depuis: Long? = null): ListeNotes {
        val o = CoeurWire.objet(porte.demande("GET", if (depuis != null) "$BASE?depuis=$depuis" else BASE))
        val l = o["notes"] as? JsonArray ?: CoeurWire.illisible()
        return ListeNotes(l.mapNotNull { (it as? JsonObject)?.let(::note) }, o.long("maintenant") ?: 0L)
    }

    suspend fun lis(id: String): Note = noteDe(porte.demande("GET", chemin(id), introuvable = PARTIE))

    /** `POST /notes` : idempotent par [NouvelleNote.id] (une création rejouée rend la note et `deja`). */
    suspend fun cree(n: NouvelleNote): Pair<Note, Boolean> {
        if (!ID_NOTE.matches(n.id)) throw SiteException(0, "Identifiant illisible.")
        val corps = CoeurWire.corps(
            "id" to JsonPrimitive(n.id), "corps" to JsonPrimitive(borne(n.corps)), "sorte" to JsonPrimitive(n.sorte.cle),
            "commune" to JsonPrimitive(n.commune), "igor" to JsonPrimitive(n.igor.cle), "local" to JsonPrimitive(n.local),
        )
        val o = CoeurWire.objet(porte.demande("POST", BASE, corps))
        return ((o["note"] as? JsonObject)?.let(::note) ?: CoeurWire.illisible()) to o.oui("deja")
    }

    /** `PUT /notes/:id` : le texte entier, avec la version d'où il part ([base]) ; le cœur fusionne ou fait une copie. */
    suspend fun envoie(id: String, corps: String, base: Int): EnvoiNote {
        val o = CoeurWire.objet(porte.demande("PUT", chemin(id), CoeurWire.corps("corps" to JsonPrimitive(borne(corps)), "base" to JsonPrimitive(base)), PARTIE))
        val n = (o["note"] as? JsonObject)?.let(::note) ?: CoeurWire.illisible()
        val f = Fusion.entries.firstOrNull { it.cle == o.texte("fusion") } ?: Fusion.AUCUNE
        return EnvoiNote(n, f, (o["copie"] as? JsonObject)?.let(::note))
    }

    suspend fun ops(id: String, ops: List<OpListe>): ResultatListe {
        if (ops.isEmpty()) throw SiteException(0, "Rien à envoyer.")
        val l = JsonArray(ops.take(OPERATIONS_MAX).map(::op))
        return resultat(porte.demande("POST", "${chemin(id)}/ops", JsonObject(mapOf("ops" to l)).toString().toByteArray(), PARTIE))
    }

    /** `POST /notes/:id/dicter` : une phrase dite (« deux litres de lait et du pain »), coupée en éléments par le cœur. */
    suspend fun dicte(id: String, phrase: String): ResultatListe {
        val p = phrase.trim()
        if (p.isEmpty()) throw SiteException(0, "Rien à ajouter.")
        return resultat(porte.demande("POST", "${chemin(id)}/dicter", CoeurWire.corps("phrase" to JsonPrimitive(p.take(2000))), PARTIE))
    }

    /** `PATCH /notes/:id` : seul ce qui est donné part. `igor`, `local` et `commune` sont à l'auteur seul. */
    suspend fun regle(id: String, igor: NiveauIgor? = null, local: Boolean? = null, epinglee: Boolean? = null, etiquettes: List<String>? = null, commune: Boolean? = null): Note {
        val corps = CoeurWire.corps(
            "igor" to igor?.let { JsonPrimitive(it.cle) }, "local" to local?.let(::JsonPrimitive), "epinglee" to epinglee?.let(::JsonPrimitive),
            "etiquettes" to etiquettes?.let { e -> JsonArray(e.take(5).map { JsonPrimitive(it.take(30)) }) }, "commune" to commune?.let(::JsonPrimitive),
        )
        return noteDe(porte.demande("PATCH", chemin(id), corps, PARTIE))
    }

    /** Vers la corbeille (30 jours). */
    suspend fun supprime(id: String) { porte.demande("DELETE", chemin(id), introuvable = PARTIE) }

    suspend fun restaure(id: String): Note = noteDe(porte.demande("POST", "${chemin(id)}/restaurer", "{}".toByteArray(), PARTIE))

    private suspend fun Porte.demande(methode: String, chemin: String, corps: ByteArray? = null, introuvable: String? = null): String {
        val a = appel(methode, chemin, corps)
        if (a.status in 200..299) return a.body
        val mot = CoeurWire.mot(a.body)
        val dit = when {
            a.status == 403 && mot == "réservé à l'auteur de la note" -> "Seul l'auteur de la note peut changer cela."
            a.status == 409 && mot?.startsWith("2 000") == true -> "2 000 notes au plus : supprimez-en d'abord."
            a.status == 413 -> "Note trop longue (100 Ko au plus)."
            a.status == 400 && mot == "cette note n'est pas une liste" -> "Cette note n'est pas une liste."
            else -> CoeurWire.refus(a.status, introuvable)
        }
        throw SiteException(a.status, dit, mot)
    }

    private fun chemin(id: String): String {
        if (!ID_NOTE.matches(id)) throw SiteException(0, "Identifiant illisible.")
        return "$BASE/$id"
    }

    private fun noteDe(body: String): Note = (CoeurWire.objet(body)["note"] as? JsonObject)?.let(::note) ?: CoeurWire.illisible()

    private fun resultat(body: String): ResultatListe {
        val o = CoeurWire.objet(body)
        val n = (o["note"] as? JsonObject)?.let(::note) ?: CoeurWire.illisible()
        return ResultatListe(n, o.textes("ajoutes", 500), o.textes("deja", 500), o.textes("inconnus", 500), o.textes("refuses", 500))
    }

    private fun op(o: OpListe): JsonElement = when (o) {
        is OpListe.Ajoute -> JsonObject(buildMap {
            put("op", JsonPrimitive("ajoute")); put("texte", JsonPrimitive(o.texte.take(500)))
            o.quantite?.takeIf { it.isNotBlank() }?.let { put("quantite", JsonPrimitive(it.take(100))) }
        })
        is OpListe.Coche -> simple("coche", o.texte)
        is OpListe.Decoche -> simple("decoche", o.texte)
        is OpListe.Retire -> simple("retire", o.texte)
        OpListe.VidePanier -> JsonObject(mapOf("op" to JsonPrimitive("vide_panier")))
    }

    private fun simple(op: String, texte: String) = JsonObject(mapOf("op" to JsonPrimitive(op), "texte" to JsonPrimitive(texte.take(500))))

    private fun borne(corps: String): String {
        if (corps.length > CORPS_MAX) throw SiteException(0, "Note trop longue (100 Ko au plus).")
        return corps
    }

    companion object {
        const val BASE = "/site/app/notes"
        const val CORPS_MAX = 100_000
        const val OPERATIONS_MAX = 200
        val ID_NOTE = Regex("^[A-Za-z0-9_-]{8,80}$")
        private const val PARTIE = "Cette note n'existe plus."

        /** Un identifiant choisi par le téléphone (la création hors ligne rejouée ne fait jamais deux notes). */
        /** Un uuid nu, comme ceux du site : la note peut alors s'ouvrir d'une notification (`note/<uuid>`). */
        fun nouvelId(): String = java.util.UUID.randomUUID().toString()

        fun note(o: JsonObject): Note? {
            val id = o.texte("id")?.takeIf { ID_NOTE.matches(it) } ?: return null
            val corps = o.texte("corps", CORPS_MAX) ?: return null
            val version = o.long("version")?.toInt()?.takeIf { it >= 1 } ?: return null
            val titre = o.texte("titre", 200)?.takeIf { it.isNotBlank() }
                ?: corps.lineSequence().map { it.trim().trimStart('#', ' ') }.firstOrNull { it.isNotEmpty() }?.take(200) ?: "Sans titre"
            return Note(
                id = id, proprietaire = o.texte("proprietaire", 100) ?: "", commune = o.oui("commune"),
                sorte = SorteNote.entries.firstOrNull { it.cle == o.texte("sorte") } ?: SorteNote.NOTE,
                titre = titre, corps = corps, etiquettes = o.textes("etiquettes", 30).take(5), epinglee = o.oui("epinglee"),
                // Un niveau inconnu vaut « fermée » : jamais plus ouvert que ce qu'on sait.
                igor = NiveauIgor.entries.firstOrNull { it.cle == o.texte("igor") } ?: NiveauIgor.FERMEE,
                local = o.oui("local"), version = version, cree = o.long("cree") ?: 0L, modifiee = o.long("modifiee") ?: 0L,
                par = o.texte("par", 20) ?: "", conflit = o.oui("conflit"), supprimee = o.long("supprimee"),
            )
        }

        fun versJson(n: Note): JsonObject = JsonObject(buildMap {
            put("id", JsonPrimitive(n.id)); put("proprietaire", JsonPrimitive(n.proprietaire)); put("commune", JsonPrimitive(n.commune))
            put("sorte", JsonPrimitive(n.sorte.cle)); put("titre", JsonPrimitive(n.titre)); put("corps", JsonPrimitive(n.corps))
            put("etiquettes", JsonArray(n.etiquettes.map(::JsonPrimitive))); put("epinglee", JsonPrimitive(n.epinglee))
            put("igor", JsonPrimitive(n.igor.cle)); put("local", JsonPrimitive(n.local)); put("version", JsonPrimitive(n.version))
            put("cree", JsonPrimitive(n.cree)); put("modifiee", JsonPrimitive(n.modifiee)); put("par", JsonPrimitive(n.par))
            put("conflit", JsonPrimitive(n.conflit)); n.supprimee?.let { put("supprimee", JsonPrimitive(it)) }
        })

        /** La copie du téléphone (lue hors ligne) : la même forme que le site, relue avec la même prudence. */
        fun versCopie(notes: List<Note>): String = JsonArray(notes.map(::versJson)).toString()

        fun depuisCopie(texte: String): List<Note> =
            runCatching { CoeurWire.json.parseToJsonElement(texte) as? JsonArray }.getOrNull()?.mapNotNull { (it as? JsonObject)?.let(::note) } ?: emptyList()
    }
}
