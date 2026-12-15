package work.igor.commun.coeur

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Porte
import work.igor.commun.SiteException
import java.util.Base64

/*
 * Les fils (contrat K3, `/site/app/fils`, appareil administrateur du propriétaire). Une personne ne voit que ses fils :
 * un autre identifiant répond 404, dit « Ce fil n'existe plus. ». La réponse d'Igor arrive en flux
 * (`text/event-stream` : `etape`, `texte`, `fin`, `erreur`) ; sans flux (site ou appareil plus ancien), le corps entier
 * est lu à la fin, avec les mêmes évènements.
 */

enum class ModeFil(val cle: String) { FIL("fil"), CODE("code") }

/** La mémoire d'un fil, choisie à la création : « fil seul » par défaut (choix du 5 décembre). */
enum class MemoireFil(val cle: String) { SEULE("seule"), PARTAGEE("partagee") }

data class ProjetRef(val id: String, val nom: String)

data class FilResume(
    val id: String, val titre: String, val maj: Long, val mode: ModeFil, val memoire: MemoireFil,
    val projet: ProjetRef?, val enCours: Boolean, val extrait: String,
    /** Épinglé en haut de la liste (ajout du serveur, absent : non). */
    val epingle: Boolean = false,
)

/** Ce qu'Igor a fait pendant qu'il travaillait, en mots simples (« Historique : porte du garage »). */
data class Etape(val outil: String, val resume: String)

data class Piece(val nom: String, val type: String)

data class MessageFil(
    val deMoi: Boolean, val texte: String, val a: Long, val etapes: List<Etape> = emptyList(), val pieces: List<Piece> = emptyList(), val dictee: Boolean = false,
    /** Les pièces d'Igor de la réponse (`composition`, PiecesIgor.kt) ; null : texte seul. */
    val composition: Composition? = null,
)

data class Fil(
    val id: String, val titre: String, val mode: ModeFil, val memoire: MemoireFil, val projet: ProjetRef?, val messages: List<MessageFil>,
    val epingle: Boolean = false,
    /** Le modèle et la réflexion choisis pour ce fil (propriétaire) ; null : ceux d'Igor par défaut. */
    val modele: String? = null,
    val effort: EffortFil? = null,
    /** Igor répond encore (la réponse a été lancée ailleurs, ou avant) ; [partiel] : ce qu'il a déjà écrit. */
    val enCours: Boolean = false,
    val partiel: String = "",
)

/** La réflexion d'un fil (les mots du cœur : none, low, medium, high). */
enum class EffortFil(val cle: String, val libelle: String) {
    AUCUN("none", "Aucune"), BAS("low", "Légère"), MOYEN("medium", "Moyenne"), HAUT("high", "Poussée");
    companion object { fun de(cle: String?) = entries.firstOrNull { it.cle == cle } }
}

/** Les modèles que le cœur propose pour un fil, et celui qu'il prend par défaut. */
data class ModelesFil(val modeles: List<String>, val principal: String?)

/** Le nom d'un modèle à l'écran : le modèle local d'Igor s'appelle « Igor local ». */
object LibelleModele {
    fun local(id: String) = id == "modele-local" || id == "igor-local" || id.startsWith("igor-local-")
    fun de(id: String) = if (local(id)) "Igor local" else id
}

class OptionModele(val id: String?, val libelle: String)

/** La liste à choisir : « Par défaut » d'abord, puis chaque modèle ; [avec] garde visible un modèle choisi qui n'est plus proposé. */
class ChoixModele(val modeles: List<String>, val principal: String?) {
    val options: List<OptionModele> = listOf(OptionModele(null, principal?.let { "Par défaut (${LibelleModele.de(it)})" } ?: "Par défaut")) +
        modeles.map { OptionModele(it, LibelleModele.de(it)) }
    fun avec(choisi: String?) = if (choisi == null || choisi in modeles) this else ChoixModele(modeles + choisi, principal)
}

/** Un fichier joint de tout type (PDF, texte, audio…) : son nom, son type et ses octets. */
class FichierJoint(val nom: String, val type: String, val octets: ByteArray) {
    override fun toString() = "FichierJoint($nom, $type, ${octets.size} octets)"
}

/** Les règles des pièces jointes (K3) : 4 au plus, 20 Mo en tout, types du contrat. */
object Fichiers {
    const val MAX = 4
    const val MAX_OCTETS = 20 * 1024 * 1024
    val TYPES = setOf("application/pdf", "text/plain", "text/csv", "text/markdown", "application/json", "audio/mp4", "audio/mpeg", "audio/wav", "audio/webm", "video/mp4")

    fun probleme(fichiers: List<FichierJoint>): String? = when {
        fichiers.size > MAX -> "$MAX pièces jointes au plus."
        fichiers.any { it.type !in TYPES } -> "Type de fichier non accepté."
        fichiers.sumOf { it.octets.size.toLong() } > MAX_OCTETS -> "Les pièces jointes sont trop lourdes (20 Mo en tout au plus)."
        fichiers.any { it.octets.isEmpty() } -> "Un fichier est vide."
        fichiers.any { it.nom.isBlank() } -> "Un fichier n'a pas de nom."
        else -> null
    }

    fun json(fichiers: List<FichierJoint>): JsonArray = JsonArray(fichiers.map {
        JsonObject(mapOf("type" to JsonPrimitive(it.type), "nom" to JsonPrimitive(it.nom), "donnees" to JsonPrimitive(Base64.getEncoder().encodeToString(it.octets))))
    })
}

/** Une image à joindre (photo, capture) : son type et ses octets, jamais montrés dans un toString. */
class ImageJointe(val type: String, val octets: ByteArray) {
    override fun toString() = "ImageJointe($type, ${octets.size} octets)"
}

/** Les règles des images (K3) : 4 au plus, 8 Mo en tout, JPEG, PNG ou WebP. Vérifiées avant tout envoi. */
object Images {
    const val MAX = 4
    const val MAX_OCTETS = 8 * 1024 * 1024
    val TYPES = setOf("image/jpeg", "image/png", "image/webp")

    fun probleme(images: List<ImageJointe>): String? = when {
        images.size > MAX -> "$MAX images au plus."
        images.any { it.type !in TYPES } -> "Seules les photos JPEG, PNG ou WebP passent."
        images.sumOf { it.octets.size.toLong() } > MAX_OCTETS -> "Les images sont trop lourdes (8 Mo en tout au plus)."
        images.any { it.octets.isEmpty() } -> "Une image est vide."
        else -> null
    }

    /** Une image de plus passe-t-elle encore ? */
    fun accepte(deja: List<ImageJointe>, nouvelle: ImageJointe): Boolean = probleme(deja + nouvelle) == null

    /** Le texte envoyé : la question, ou « Qu'est-ce que c'est ? » pour une image seule (comme le panneau d'origine). */
    fun question(texte: String, images: List<ImageJointe>, fichiers: List<FichierJoint> = emptyList()): String? {
        val t = texte.trim().take(TEXTE_MAX)
        return if (t.isEmpty()) (if (images.isEmpty() && fichiers.isEmpty()) null else "Qu'est-ce que c'est ?") else t
    }

    fun json(images: List<ImageJointe>): JsonArray = JsonArray(images.map {
        JsonObject(mapOf("type" to JsonPrimitive(it.type), "donnees" to JsonPrimitive(Base64.getEncoder().encodeToString(it.octets))))
    })

    const val TEXTE_MAX = 20_000
}

sealed interface EvenementFil {
    data class Etape(val outil: String, val resume: String) : EvenementFil
    data class Texte(val morceau: String) : EvenementFil
    data class Fin(val texte: String, val composition: Composition? = null) : EvenementFil
    data class Erreur(val message: String) : EvenementFil
    /** Le fil a reçu son titre (le premier message). */
    data class Titre(val titre: String) : EvenementFil
    /** Ce qu'Igor fait en ce moment, en quelques mots (« Je cherche… »). */
    data class Etat(val texte: String) : EvenementFil
}

/** Lit le flux d'une réponse ligne à ligne : un évènement par bloc `data:` complet ; le reste est ignoré. */
class LecteurFlux {
    private val data = StringBuilder()

    fun lis(ligne: String): EvenementFil? {
        when {
            ligne.isEmpty() -> return fin()
            ligne.startsWith(":") -> {}
            ligne.startsWith("data:") -> {
                if (data.isNotEmpty()) data.append('\n')
                data.append(ligne.removePrefix("data:").removePrefix(" "))
                // Un flux fou ne remplit pas la mémoire du téléphone.
                if (data.length > MAX) data.setLength(0)
            }
        }
        return null
    }

    private fun fin(): EvenementFil? {
        val d = data.toString()
        data.setLength(0)
        if (d.isEmpty()) return null
        val o = runCatching { CoeurWire.json.parseToJsonElement(d) as? JsonObject }.getOrNull() ?: return null
        return when (o.texte("type")) {
            "etape" -> EvenementFil.Etape(o.texte("outil", 80) ?: "", o.texte("resume", 300) ?: "")
            "texte" -> o.texte("morceau")?.let(EvenementFil::Texte)
            "fin" -> EvenementFil.Fin(o.texte("texte", 200_000) ?: "", PiecesIgor.lis(o["composition"]))
            "titre" -> o.texte("titre", ClientFils.TITRE_MAX)?.trim()?.ifEmpty { null }?.let(EvenementFil::Titre)
            "etat" -> o.texte("texte", 120)?.trim()?.ifEmpty { null }?.let(EvenementFil::Etat)
            "erreur" -> EvenementFil.Erreur(o.texte("message", 300)?.ifBlank { null } ?: "Igor n'a pas pu répondre.")
            else -> null
        }
    }

    private companion object { const val MAX = 512 * 1024 }
}

/** La porte qui sait poser un corps brut avec son type (STT audio). Implémentée par le client du site. */
interface PorteStt {
    suspend fun appelBrut(method: String, path: String, body: ByteArray, contentType: String): work.igor.commun.Answer
}

class ClientFils(private val porte: Porte, private val flux: PorteFlux? = null) {
    /** `GET /fils?q=&n=` : les fils de la personne, les plus récents d'abord. */
    suspend fun liste(q: String? = null, n: Int = 50): List<FilResume> {
        val params = listOfNotNull(q?.trim()?.takeIf { it.isNotEmpty() }?.let { "q=${CoeurWire.q(it.take(200))}" }, "n=${n.coerceIn(1, 200)}")
        val o = CoeurWire.objet(porte.demande("GET", "$BASE?${params.joinToString("&")}"))
        val fils = o["fils"] as? JsonArray ?: CoeurWire.illisible()
        return fils.mapNotNull { (it as? JsonObject)?.let(::resume) }
    }

    /** `POST /fils` : un fil neuf ; seul ce qui est choisi part (le site met ses défauts : fil, mémoire du fil seul). */
    suspend fun cree(titre: String? = null, mode: ModeFil? = null, memoire: MemoireFil? = null): String {
        val corps = CoeurWire.corps(
            "titre" to titre?.trim()?.takeIf { it.isNotEmpty() }?.take(TITRE_MAX)?.let(::JsonPrimitive),
            "mode" to mode?.cle?.let(::JsonPrimitive),
            "memoire" to memoire?.cle?.let(::JsonPrimitive),
        )
        val o = CoeurWire.objet(porte.demande("POST", BASE, corps))
        return o.texte("id")?.takeIf { CoeurWire.ID.matches(it) } ?: CoeurWire.illisible()
    }

    /** `GET /fils/:id`. */
    suspend fun lit(id: String): Fil {
        val o = CoeurWire.objet(porte.demande("GET", "$BASE/${CoeurWire.id(id)}", introuvable = PARTI))
        val messages = o["messages"] as? JsonArray ?: CoeurWire.illisible()
        return Fil(
            id = o.texte("id")?.takeIf { CoeurWire.ID.matches(it) } ?: id,
            titre = o.texte("titre", TITRE_MAX) ?: "",
            mode = mode(o.texte("mode")), memoire = memoire(o.texte("memoire")), projet = projet(o["projet"]),
            messages = messages.mapNotNull { (it as? JsonObject)?.let(::message) },
            epingle = o.oui("epingle"), modele = o.texte("modele", 100)?.takeIf { it.isNotBlank() }, effort = EffortFil.de(o.texte("effort", 20)),
            enCours = o.oui("enCours"), partiel = o.texte("partiel", 200_000) ?: "",
        )
    }

    /**
     * `PATCH /fils/:id` : renommer (120 caractères, jamais vide), ranger dans un projet ([projet] vide : le sortir),
     * le modèle et la réflexion (propriétaire seulement : 403 sinon).
     */
    suspend fun modifie(id: String, titre: String? = null, projet: String? = null, modele: String? = null, effort: String? = null, epingle: Boolean? = null) {
        val t = titre?.trim()
        if (t != null && t.isEmpty()) throw SiteException(0, "Donnez un nom au fil.")
        if (projet != null && projet.isNotEmpty()) CoeurWire.id(projet)
        val corps = CoeurWire.corps(
            "titre" to t?.take(TITRE_MAX)?.let(::JsonPrimitive),
            "projet" to projet?.let { if (it.isEmpty()) JsonNull else JsonPrimitive(it) },
            "modele" to modele?.trim()?.take(100)?.let(::JsonPrimitive),
            "effort" to effort?.trim()?.take(40)?.let(::JsonPrimitive),
            "epingle" to epingle?.let(::JsonPrimitive),
        )
        porte.demande("PATCH", "$BASE/${CoeurWire.id(id)}", corps, PARTI)
    }

    /** `GET /fils/modeles` : les modèles proposables (propriétaire seulement : 403 sinon). Un nom douteux est écarté. */
    suspend fun modeles(): ModelesFil {
        val o = CoeurWire.objet(porte.demande("GET", "$BASE/modeles"))
        // Contrat du lot 2 : `choix` (`[{ id, nom }]`, dont « Igor local ») quand il est là, sinon `modeles` (des noms).
        val liste = o["choix"] as? JsonArray ?: o["modeles"] as? JsonArray ?: CoeurWire.illisible()
        // Un nom seul, ou un objet `{ id, nom }` ; le libellé reste celui de l'application (« Igor local »).
        val ids = liste.mapNotNull { e ->
            val id = (e as? JsonObject)?.texte("id", 100) ?: (e as? JsonPrimitive)?.takeIf { p -> p.isString }?.content
            id?.takeIf { s -> MODELE.matches(s) }
        }.distinct()
        return ModelesFil(ids, o.texte("principal", 100)?.takeIf { MODELE.matches(it) })
    }

    /** Le modèle et la réflexion du fil ; null : revenir au choix d'Igor (mot vide envoyé, que le cœur lit comme « effacer »). */
    suspend fun choisit(id: String, modele: String?, effort: EffortFil?) {
        modifie(id, modele = modele ?: "", effort = effort?.cle ?: "")
    }

    /**
     * Rend le nom du fil à Igor (`titre: null`) : il le choisit tout de suite sur ce qui a été dit, sinon au premier
     * message ; rend ce nom, ou null s'il n'en a pas encore.
     */
    suspend fun rendNom(id: String): String? {
        val corps = CoeurWire.corps("titre" to JsonNull)
        val r = porte.demande("PATCH", "$BASE/${CoeurWire.id(id)}", corps, PARTI)
        return runCatching { CoeurWire.objet(r).texte("titre", TITRE_MAX) }.getOrNull()?.trim()?.ifEmpty { null }
    }

    suspend fun supprime(id: String) { porte.demande("DELETE", "$BASE/${CoeurWire.id(id)}", introuvable = PARTI) }

    /** `POST /fils/:id/arreter` : Igor s'arrête ; ce qu'il a écrit reste. */
    suspend fun arrete(id: String) { porte.demande("POST", "$BASE/${CoeurWire.id(id)}/arreter", "{}".toByteArray(), PARTI) }

    /**
     * `POST /fils/:id/message` : la réponse, évènement par évènement. Jamais d'exception pour un refus du site ou des
     * images refusées : un [EvenementFil.Erreur] en mots, et rien n'est envoyé quand le problème se voit avant.
     * Une panne du réseau, elle, se lève (à qui écoute de garder le message dans la saisie).
     */
    fun envoie(id: String, texte: String, images: List<ImageJointe> = emptyList(), fichiers: List<FichierJoint> = emptyList(), voix: Boolean = false): Flow<EvenementFil> = flow {
        Images.probleme(images)?.let { emit(EvenementFil.Erreur(it)); return@flow }
        Fichiers.probleme(fichiers)?.let { emit(EvenementFil.Erreur(it)); return@flow }
        val q = Images.question(texte, images, fichiers) ?: run { emit(EvenementFil.Erreur("Écrivez quelque chose ou joignez un fichier.")); return@flow }
        val chemin = "$BASE/${CoeurWire.id(id)}/message"
        val corps = JsonObject(buildMap {
            put("texte", JsonPrimitive(q))
            if (images.isNotEmpty()) put("images", Images.json(images))
            if (fichiers.isNotEmpty()) put("fichiers", Fichiers.json(fichiers))
            if (voix) put("voix", JsonPrimitive(true))
        }).toString().toByteArray()
        val lecteur = LecteurFlux()
        val f = flux
        if (f == null) {
            val a = porte.appel("POST", chemin, corps)
            if (a.status != 200) { emit(EvenementFil.Erreur(CoeurWire.refus(a.status, PARTI))); return@flow }
            (a.body.lines() + "").forEach { l -> lecteur.lis(l)?.let { emit(it) } }
            return@flow
        }
        val a = f.flux("POST", chemin, corps)
        try {
            if (a.status != 200) { emit(EvenementFil.Erreur(CoeurWire.refus(a.status, PARTI))); return@flow }
            a.lines.collect { l -> lecteur.lis(l)?.let { emit(it) } }
            lecteur.lis("")?.let { emit(it) }
        } finally {
            a.close()
        }
    }

    /** `GET /fils/:id/media/:mid` : télécharge un fichier produit par un outil (image, graphique, pièce d'Igor). */
    suspend fun media(id: String, mid: String): ByteArray {
        val a = porte.appel("GET", "$BASE/${CoeurWire.id(id)}/media/${CoeurWire.id(mid)}", null)
        if (a.status != 200) throw SiteException(a.status, CoeurWire.refus(a.status, "Fichier introuvable."))
        return a.body.toByteArray()
    }

    /** `POST /igor/stt` : transcrit un enregistrement audio ; rend le texte (corps brut signé, voir [PorteStt]). */
    suspend fun stt(audio: ByteArray, mime: String): String {
        val p = porte as? PorteStt ?: throw SiteException(0, "La transcription n'est pas branchée.")
        val a = p.appelBrut("POST", "/site/app/igor/stt", audio, mime)
        if (a.status != 200) throw SiteException(a.status, "Transcription indisponible.")
        val o = CoeurWire.objet(a.body)
        return o.texte("text")?.take(TEXTE_MAX_STT) ?: throw SiteException(0, "Réponse illisible.")
    }

    private fun mode(s: String?) = if (s == "code") ModeFil.CODE else ModeFil.FIL
    private fun memoire(s: String?) = if (s == "partagee") MemoireFil.PARTAGEE else MemoireFil.SEULE

    private fun projet(e: JsonElement?): ProjetRef? {
        val o = e as? JsonObject ?: return null
        val id = o.texte("id")?.takeIf { CoeurWire.ID.matches(it) } ?: return null
        return ProjetRef(id, o.texte("nom", 120) ?: id)
    }

    private fun resume(o: JsonObject): FilResume? {
        val id = o.texte("id")?.takeIf { CoeurWire.ID.matches(it) && !it.contains("..") } ?: return null
        return FilResume(
            id = id, titre = o.texte("titre", TITRE_MAX)?.ifBlank { null } ?: "Fil sans nom", maj = o.long("maj") ?: 0,
            mode = mode(o.texte("mode")), memoire = memoire(o.texte("memoire")), projet = projet(o["projet"]),
            enCours = o.oui("enCours"), extrait = o.texte("extrait", 300) ?: "", epingle = o.oui("epingle"),
        )
    }

    private fun message(o: JsonObject): MessageFil? {
        val deMoi = when (o.texte("role")) { "user" -> true; "assistant" -> false; else -> return null }
        return MessageFil(
            deMoi = deMoi, texte = o.texte("texte", 200_000) ?: "", a = o.long("a") ?: 0,
            etapes = o.objets("etapes").map { Etape(it.texte("outil", 80) ?: "", it.texte("resume", 300) ?: "") },
            pieces = o.objets("pieces").mapNotNull { p -> p.texte("nom", 200)?.let { Piece(it, p.texte("type", 100) ?: "") } },
            dictee = o.oui("dictee"),
            composition = if (deMoi) null else PiecesIgor.lis(o["composition"]),
        )
    }

    companion object {
        const val BASE = "/site/app/fils"
        const val TITRE_MAX = 120
        const val TEXTE_MAX_STT = 20_000
        private val MODELE = Regex("^[A-Za-z0-9._:/@-]{1,100}$")
        private const val PARTI = "Ce fil n'existe plus."
    }
}
