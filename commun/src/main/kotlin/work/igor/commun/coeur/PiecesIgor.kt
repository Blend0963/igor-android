package work.igor.commun.coeur

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.meteo.HeureMeteo
import work.igor.commun.meteo.JourMeteo
import work.igor.commun.meteo.LectureMeteo
import work.igor.commun.meteo.Maintenant

/*
 * Les pièces d'Igor dans l'application (contrat v1 du cœur, `docs/pieces-igor.md` du dépôt Igor, `pieces/schema.ts`).
 * Une réponse d'Igor peut porter une **composition** : une phrase, des pièces (une météo, une question, des appareils…)
 * et des boutons de suite. Ce fichier la lit, sans rien d'Android ; les dessins sont dans `telephone/…/coeur/pieces/`.
 *
 * Mêmes bornes que le schéma zod du cœur, et formes strictes (une clé inconnue refuse l'objet, comme zod) :
 * - la composition entière est refusée si son enveloppe est fausse (version, clé inconnue, trop de pièces) ;
 * - une pièce fausse (ref invalide pour son type, bouton ⚡ sans jeton…) est laissée de côté, les autres restent
 *   (choix de l'application : zod refuserait tout, mais le cœur a déjà relu la composition avant de l'envoyer) ;
 * - un type que l'application ne dessine pas, ou qu'elle ne connaît pas encore (un type ajouté au cœur plus tard),
 *   devient une pièce [ContenuPiece.Ailleurs] : « À voir sur le mur ou sur le site ».
 * Tout texte est nettoyé comme le cœur le fait (balises, caractères invisibles retirés, coupé à sa borne) : il est posé
 * en `Text`, jamais interprété.
 */

enum class Sorte(val cle: String) {
    NATIVE("native"), COMPOSEE("composee"), QUESTION("question");

    companion object { fun de(s: String) = entries.firstOrNull { it.cle == s } }
}

enum class GenreBouton(val cle: String) {
    /** ⚡ : `POST /pieces/agir {jeton}`, rien d'autre. */
    ACTION("action"),
    /** ✦ : le texte part comme le message suivant de la personne. */
    DEMANDE("demande"),
    /** L'écran agit seul (changer le lieu d'une météo). */
    LOCAL("local"),
    /** L'écran ouvre une de ses vues (`cible.ecran`, par exemple `explorer`). */
    OUVRIR("ouvrir");

    companion object { fun de(s: String) = entries.firstOrNull { it.cle == s } }
}

/** Un bouton d'une pièce ou de la suite. [cible] : ses valeurs en texte (« local » et « ouvrir »). */
data class BoutonPiece(
    val id: String, val libelle: String, val genre: GenreBouton,
    val jeton: String? = null, val texte: String? = null, val cible: Map<String, String> = emptyMap(),
) {
    override fun toString() = "BoutonPiece($id, $libelle, $genre)"
}

data class CoutPiece(val niveau: Int, val centimes: Double)

data class PieceIgor(
    val id: String,
    /** Le type tel que le cœur l'a donné (`meteo`, `question`…) ; pour [ContenuPiece.Ailleurs], le type d'origine. */
    val type: String,
    val sorte: Sorte,
    val titre: String?,
    val contenu: ContenuPiece,
    val boutons: List<BoutonPiece> = emptyList(),
    /** Les boutons ⚡ et la question ne valent plus après (ms). */
    val vitJusqua: Long? = null,
    val cout: CoutPiece? = null,
) {
    /** Encore valable à [maintenant] (sans date : toujours). */
    fun vivante(maintenant: Long) = vitJusqua == null || maintenant <= vitJusqua
}

data class Composition(
    val phrase: String,
    val pieces: List<PieceIgor>,
    val suite: List<BoutonPiece> = emptyList(),
    /** L'id de la pièce `question` qui attend une réponse. */
    val question: String? = null,
) {
    val vide get() = pieces.isEmpty() && suite.isEmpty()
}

data class ChoixQuestion(val texte: String, val detail: String? = null, val valeur: String? = null)

enum class GenreChamp(val cle: String) { CHOIX("choix"), NOMBRE("nombre"), TUILES("tuiles") }

data class ChampFormulaire(
    val nom: String, val libelle: String, val genre: GenreChamp, val options: List<String> = emptyList(),
    val min: Double? = null, val max: Double? = null, val pas: Double? = null,
    /** La valeur de départ : un texte (choix, tuiles) ou un nombre. */
    val valeur: String? = null, val valeurNombre: Double? = null,
)

data class Appareil(val entite: String, val nom: String, val etat: String, val domaine: String, val jeton: String? = null)

data class LigneCommande(val entite: String, val nom: String, val service: String, val avant: String?, val apres: String?, val ok: Boolean)

data class LieuPiece(val id: String, val nom: String)

data class Passage(val ligne: String, val direction: String, val minutes: Int?)

/** Une cellule de tableau : un texte ou un nombre. */
data class CellulePiece(val texte: String, val nombre: Double? = null)

sealed interface ContenuPiece {
    data class Meteo(
        val ok: Boolean, val lieu: LieuPiece, val quand: String, val lieux: List<LieuPiece>,
        val maintenant: Maintenant? = null, val heures: List<HeureMeteo> = emptyList(), val jours: List<JourMeteo> = emptyList(),
    ) : ContenuPiece

    data class Question(val question: String, val choix: List<ChoixQuestion>, val multiple: Boolean) : ContenuPiece

    data class Formulaire(val titre: String?, val champs: List<ChampFormulaire>, val action: String?) : ContenuPiece

    data class Graphique(val spec: SpecGraphique) : ContenuPiece

    data class Texte(val titre: String?, val corps: String) : ContenuPiece

    data class Tableau(val titre: String, val colonnes: List<String>, val lignes: List<List<CellulePiece>>) : ContenuPiece

    data class Recette(val titre: String?, val etapes: List<String>) : ContenuPiece

    data class Appareils(val appareils: List<Appareil>) : ContenuPiece

    data class Commandes(val lignes: List<LigneCommande>) : ContenuPiece

    /** Ce qui joue (les données du cœur ne sont pas encore figées : lues avec tolérance). */
    data class Musique(val titre: String?, val artiste: String?, val album: String?, val lecteur: String?, val enLecture: Boolean) : ContenuPiece

    /** Un morceau (une musique reconnue, un numéro Deezer). */
    data class Morceau(val titre: String?, val artiste: String?, val album: String?, val deezer: String?, val reconnue: String?) : ContenuPiece

    data class Passages(val arret: String?, val passages: List<Passage>) : ContenuPiece

    /** Un type que l'application ne dessine pas : « À voir sur le mur ou sur le site » (ses boutons restent). */
    data class Ailleurs(val type: String) : ContenuPiece { val texte get() = PiecesIgor.AILLEURS }
}

object PiecesIgor {
    const val VERSION = 1
    const val AILLEURS = "À voir sur le mur ou sur le site"

    /** Les bornes du schéma du cœur (`BORNES` de `pieces/schema.ts`). */
    const val PIECES_MAX = 6
    const val SUITE_MAX = 4
    const val BOUTONS_PAR_PIECE = 4
    const val PHRASE = 300
    const val TITRE = 60
    const val LIBELLE = 40
    const val TEXTE_DEMANDE = 200
    const val CHOIX_MIN = 2
    const val CHOIX_MAX = 6
    const val CHAMPS = 4
    const val CORPS = 1500
    const val LIGNES = 50
    const val COLONNES = 8
    const val ETAPES = 30
    const val APPAREILS = 12

    /** Les types de la v1 (`TYPES_PIECES`). */
    val TYPES = listOf(
        "meteo", "minuteur", "calculatrice", "tableau", "texte", "camera", "homelab", "graphique",
        "vignette", "explorer", "passages", "appareils", "commandes", "question", "formulaire", "graphique-valeurs",
        "musique", "bibliotheque", "enceintes", "morceau", "agenda", "taches", "courses", "page", "suivi", "recette",
    )

    /** Ce que l'application dessine elle-même (annoncé au cœur par `X-Igor-Pieces`). */
    val DESSINES = listOf(
        "meteo", "question", "formulaire", "graphique-valeurs", "tableau", "texte", "appareils", "commandes",
        "musique", "morceau", "passages", "recette",
    )

    /** En roulant, l'autoradio ne montre que ceux-là (grands boutons) ; le reste attend dans la conversation. */
    val EN_ROULANT = setOf("musique", "question")

    /** L'en-tête qui annonce ce que l'écran dessine (types connus seulement, 40 au plus). */
    const val ENTETE = "X-Igor-Pieces"

    fun annonce(types: List<String> = DESSINES): String = types.filter { it in TYPES }.distinct().take(40).joinToString(",")

    /** La sorte d'un type, quand la pièce ne la donne pas bien (`sorteDe` du cœur). */
    fun sorteDe(type: String): Sorte = when (type) {
        "question" -> Sorte.QUESTION
        "texte", "tableau", "graphique-valeurs", "formulaire", "recette", "suivi" -> Sorte.COMPOSEE
        else -> Sorte.NATIVE
    }

    private val strict = Json { ignoreUnknownKeys = false; isLenient = false; coerceInputValues = false; explicitNulls = false }

    private val ID_PIECE = Regex("^p[A-Za-z0-9]{10}$")
    private val ID_BOUTON = Regex("^b[A-Za-z0-9]{1,16}$")
    val JETON = Regex("^[A-Za-z0-9_-]{22}$")
    private val CLE_CIBLE = Regex("^[a-z_]{1,20}$")
    val ENTITE = Regex("^[a-z_]+\\.[a-z0-9_]+$")
    private val LIEU_METEO = Regex("^(maison|zone\\.[a-z0-9_]{1,60}|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$")
    private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val NOM_CHAMP = Regex("^[a-z0-9_]{1,30}$")
    private val PIECE_HA = Regex("^[a-z0-9_]{1,60}$")
    private val DOMAINES = setOf("light", "cover", "media_player", "switch", "climate", "fan", "lock", "alarm_control_panel", "vacuum", "button", "scene")

    // Contrôles, formats (bidi, largeur nulle), séparateurs de ligne : comme `INVISIBLES` du cœur.
    private val INVISIBLES = Regex("[\\u0000-\\u0008\\u000B-\\u001F\\u007F-\\u009F\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\u2028\\u2029\\uFEFF]")
    private val BALISE = Regex("<[^>]*>")
    // Flèches (U+2190–21FF) et traits de boîte, blocs, formes (U+2500–25FF) : `DESSIN` du cœur.
    private val DESSIN = Regex("[\\u2190-\\u21FF\\u2500-\\u25FF]")

    /** Un texte sûr (`propre` du cœur) : sans balise ni invisible, espaces simples (retours à la ligne gardés si [lignes]). */
    fun propre(s: String, max: Int, lignes: Boolean = false): String {
        var t = s.replace(BALISE, "").replace(INVISIBLES, " ")
        t = if (lignes) t.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n") else t.replace(Regex("\\s+"), " ")
        val cp = t.trim().codePoints().limit(max.toLong()).toArray()
        return String(cp, 0, cp.size).trim()
    }

    /** Un texte du modèle fait surtout de dessin, ou qui porte un bloc de code : refusé (`estUnDessin` du cœur). */
    fun estUnDessin(s: String): Boolean {
        if (s.contains("```")) return true
        val n = DESSIN.findAll(s).count()
        val visibles = s.replace(Regex("\\s"), "").length
        return n >= 12 || (visibles > 0 && n.toDouble() / visibles > 0.15)
    }

    // ----- Lecture -----

    /** La composition d'une réponse (`composition` de `/igor/ask`, d'un message de fil, de l'évènement `fin`), ou null. */
    fun lis(e: JsonElement?): Composition? = runCatching { compose(strict.decodeFromJsonElement<CompositionBrute>(e as? JsonObject ?: return null)) }.getOrNull()

    fun lis(texte: String): Composition? = runCatching { lis(strict.parseToJsonElement(texte)) }.getOrNull()

    private fun compose(c: CompositionBrute): Composition? {
        if (c.v != VERSION || c.pieces.size > PIECES_MAX || c.suite.size > SUITE_MAX) return null
        val phrase = texte(c.phrase, PHRASE) ?: return null
        val suite = c.suite.map { bouton(it) ?: return null }
        val pieces = c.pieces.mapNotNull { runCatching { piece(strict.decodeFromJsonElement<PieceBrute>(it)) }.getOrNull() }
        val question = c.question?.takeIf { q -> ID_PIECE.matches(q) && pieces.any { it.id == q && it.contenu is ContenuPiece.Question } }
        return Composition(phrase, pieces, suite, question)
    }

    private fun bouton(b: BoutonBrut): BoutonPiece? {
        if (!ID_BOUTON.matches(b.id)) return null
        val libelle = texteRempli(b.libelle, LIBELLE) ?: return null
        val genre = GenreBouton.de(b.genre) ?: return null
        val jeton = b.jeton?.also { if (!JETON.matches(it)) return null }
        val texte = b.texte?.let { texteRempli(it, TEXTE_DEMANDE) ?: return null }
        if (genre == GenreBouton.ACTION && jeton == null) return null
        if (genre == GenreBouton.DEMANDE && texte == null) return null
        val cible = b.cible?.let { o ->
            if (o.size > 6) return null
            o.mapValues { (k, v) ->
                if (!CLE_CIBLE.matches(k)) return null
                val p = v as? JsonPrimitive ?: return null
                when {
                    p.isString -> texte(p.content, 200) ?: return null
                    p.booleanOrNull != null -> p.content
                    p.doubleOrNull?.isFinite() == true -> p.content
                    else -> return null
                }
            }
        } ?: emptyMap()
        return BoutonPiece(b.id, libelle, genre, jeton, texte, cible)
    }

    private fun piece(p: PieceBrute): PieceIgor? {
        if (!ID_PIECE.matches(p.id)) return null
        val type = if (p.type == "carte") "vignette" else p.type
        val sorte = Sorte.de(p.sorte) ?: return null
        val titre = p.titre?.let { texteRempli(it, TITRE) ?: return null }
        if ((p.boutons?.size ?: 0) > BOUTONS_PAR_PIECE) return null
        val boutons = p.boutons.orEmpty().map { bouton(it) ?: return null }
        if (p.vitJusqua != null && p.vitJusqua !in 0L..10_000_000_000_000L) return null
        val cout = p.cout?.let { c -> if (c.niveau !in 1..2 || !c.centimes.isFinite() || c.centimes !in 0.0..1000.0) return null else CoutPiece(c.niveau, c.centimes) }
        val contenu: ContenuPiece = if (type in TYPES) contenu(type, p.ref, p.donnees) ?: return null else ContenuPiece.Ailleurs(type.take(40))
        return PieceIgor(p.id, type, sorte, titre, contenu, boutons, p.vitJusqua, cout)
    }

    /** Le contenu d'une pièce d'un type connu ; null : sa ref est fausse (la pièce est laissée de côté). */
    private fun contenu(type: String, ref: JsonObject, d: JsonObject): ContenuPiece? = runCatching {
        when (type) {
            "meteo" -> meteo(strict.decodeFromJsonElement(ref), d)
            "question" -> question(strict.decodeFromJsonElement(ref))
            "formulaire" -> formulaire(strict.decodeFromJsonElement(ref))
            "graphique-valeurs" -> graphique(strict.decodeFromJsonElement(ref))
            "texte" -> texteRef(strict.decodeFromJsonElement(ref))
            "tableau" -> tableau(strict.decodeFromJsonElement(ref))
            "recette" -> recette(strict.decodeFromJsonElement(ref))
            "appareils" -> appareils(strict.decodeFromJsonElement(ref), d)
            "commandes" -> { strict.decodeFromJsonElement<RefVide>(ref); commandes(d) }
            "musique" -> musique(strict.decodeFromJsonElement(ref), d)
            "morceau" -> morceau(strict.decodeFromJsonElement(ref), d)
            "passages" -> passages(strict.decodeFromJsonElement(ref), d)
            else -> ContenuPiece.Ailleurs(type)
        }
    }.getOrNull()

    private fun meteo(r: RefMeteo, d: JsonObject): ContenuPiece? {
        if (!LIEU_METEO.matches(r.lieu)) return null
        if (r.quand != null && r.quand != "maintenant" && r.quand != "demain" && !DATE.matches(r.quand)) return null
        val lieu = (d["lieu"] as? JsonObject)?.let(::lieuPiece) ?: LieuPiece(r.lieu, if (r.lieu == "maison") "Maison" else r.lieu)
        val lieux = (d["lieux"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::lieuPiece) }.take(12)
        val ok = d.mot("etat") == "ok"
        val m = if (ok) (d["meteo"] as? JsonObject)?.let(::lisMeteo) else null
        return ContenuPiece.Meteo(
            ok = ok && m != null, lieu = lieu, quand = d.mot("quand", 20) ?: r.quand ?: "maintenant", lieux = lieux,
            maintenant = m?.maintenant, heures = m?.heures.orEmpty(), jours = m?.jours.orEmpty(),
        )
    }

    /** La météo des données : la même forme que la météo d'Igor (`/meteo`), relue par [LectureMeteo] (le lieu est déjà lu). */
    private fun lisMeteo(o: JsonObject) = LectureMeteo.lis(
        JsonObject(o + mapOf("v" to JsonPrimitive(1), "lieu" to JsonObject(mapOf("id" to JsonPrimitive("maison"), "nom" to JsonPrimitive("Maison"))))).toString(),
    )

    /** Un lieu de météo des données (la maison, une zone de Home Assistant, un lieu enregistré). */
    fun lieuPiece(o: JsonObject): LieuPiece? {
        val id = o.mot("id", 100)?.takeIf { LIEU_METEO.matches(it) } ?: return null
        return LieuPiece(id, o.mot("nom", 60)?.ifBlank { null } ?: id)
    }

    private fun question(r: RefQuestion): ContenuPiece? {
        if (r.choix.size !in CHOIX_MIN..CHOIX_MAX) return null
        val q = texteRempli(r.question, 200) ?: return null
        val choix = r.choix.map { c ->
            ChoixQuestion(texteRempli(c.texte, 60) ?: return null, c.detail?.let { texte(it, 80) ?: return null }?.ifEmpty { null }, c.valeur?.let { texte(it, 60) ?: return null }?.ifEmpty { null })
        }
        return ContenuPiece.Question(q, choix, r.multiple == true)
    }

    private fun formulaire(r: RefFormulaire): ContenuPiece? {
        if (r.champs.size !in 1..CHAMPS) return null
        val titre = r.titre?.let { texteRempli(it, 60) ?: return null }
        val action = r.action?.let { texteRempli(it, LIBELLE) ?: return null }
        val champs = r.champs.map { c ->
            if (!NOM_CHAMP.matches(c.nom)) return null
            val genre = GenreChamp.entries.firstOrNull { it.cle == c.genre } ?: return null
            val options = c.options?.let { o -> if (o.size !in 2..8) return null; o.map { texteRempli(it, 40) ?: return null } } ?: emptyList()
            if (listOfNotNull(c.min, c.max, c.pas).any { !it.isFinite() } || (c.pas != null && c.pas <= 0)) return null
            val v = c.valeur as? JsonPrimitive
            if (c.valeur != null && c.valeur !is JsonNull && v == null) return null
            val vNombre = v?.takeIf { !it.isString }?.doubleOrNull?.also { if (!it.isFinite()) return null }
            if (v != null && !v.isString && vNombre == null) return null
            ChampFormulaire(
                c.nom, texteRempli(c.libelle, 60) ?: return null, genre, options, c.min, c.max, c.pas,
                valeur = v?.takeIf { it.isString }?.let { texte(it.content, 40) ?: return null }, valeurNombre = vNombre,
            )
        }
        return ContenuPiece.Formulaire(titre, champs, action)
    }

    private fun graphique(r: RefGraphique): ContenuPiece? {
        val type = TypeGraphique.entries.firstOrNull { it.cle == r.type } ?: return null
        val etiquettes = r.labels.take(200).map { texte(it, 40) ?: return null }
        if (etiquettes.isEmpty() || r.series.isEmpty()) return null
        val series = r.series.take(6).map { s ->
            val valeurs = s.data.take(200).map { e ->
                if (e is JsonNull) null else (e as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() } ?: return null
            }
            // Le dessin veut une valeur par étiquette : complétée par des trous, ou coupée.
            SerieGraphique(texte(s.name, 40) ?: return null, List(etiquettes.size) { valeurs.getOrNull(it) })
        }
        return ContenuPiece.Graphique(SpecGraphique(type, r.title?.let { texte(it, 80) ?: return null }?.ifEmpty { null }, r.unit?.let { texte(it, 12) ?: return null }?.ifEmpty { null }, etiquettes, series))
    }

    private fun texteRef(r: RefTexte): ContenuPiece? {
        val corps = texteRempli(r.corps, CORPS, lignes = true) ?: return null
        if (estUnDessin(corps)) return null
        return ContenuPiece.Texte(r.titre?.let { texteRempli(it, 120) ?: return null }, corps)
    }

    private fun tableau(r: RefTableau): ContenuPiece? {
        if (r.colonnes.size !in 1..COLONNES) return null
        val colonnes = r.colonnes.map { texte(it, 60) ?: return null }
        val lignes = r.lignes.take(LIGNES).map { l ->
            l.take(COLONNES).map { e ->
                val p = e as? JsonPrimitive ?: return null
                if (p.isString) CellulePiece(texte(p.content, 200) ?: return null)
                else CellulePiece(RenduFil.nombre(p.doubleOrNull?.takeIf { it.isFinite() } ?: return null), p.doubleOrNull)
            }
        }
        if (estUnDessin(lignes.flatten().joinToString(" ") { it.texte })) return null
        return ContenuPiece.Tableau(texte(r.titre, 120) ?: return null, colonnes, lignes)
    }

    private fun recette(r: RefRecette): ContenuPiece? {
        if (r.etapes.size !in 1..ETAPES) return null
        return ContenuPiece.Recette(r.titre?.let { texteRempli(it, 60) ?: return null }, r.etapes.map { texteRempli(it, 300) ?: return null })
    }

    private fun appareils(r: RefAppareils, d: JsonObject): ContenuPiece? {
        if (r.piece != null && !PIECE_HA.matches(r.piece)) return null
        if (r.type != null && r.type !in DOMAINES) return null
        if (r.entites != null && (r.entites.size !in 1..APPAREILS || r.entites.any { !ENTITE.matches(it) || it.length > 120 })) return null
        val liste = (d["appareils"] as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val entite = o.mot("entite", 120)?.takeIf { ENTITE.matches(it) } ?: return@mapNotNull null
            Appareil(
                entite, o.mot("nom", 60)?.ifBlank { null } ?: entite, o.mot("etat", 40) ?: "unknown",
                o.mot("domaine", 40) ?: entite.substringBefore('.'), o.mot("jeton", 22)?.takeIf { JETON.matches(it) },
            )
        }.take(APPAREILS)
        return ContenuPiece.Appareils(liste)
    }

    private fun commandes(d: JsonObject): ContenuPiece = ContenuPiece.Commandes((d["lignes"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val entite = o.mot("entite", 120)?.takeIf { ENTITE.matches(it) } ?: return@mapNotNull null
        LigneCommande(entite, o.mot("nom", 60)?.ifBlank { null } ?: entite, o.mot("service", 80) ?: "", o.mot("avant", 40), o.mot("apres", 40), o.oui("ok"))
    }.take(APPAREILS))

    private fun musique(r: RefMusique, d: JsonObject): ContenuPiece? {
        if (r.lecteur != null && !Regex("^media_player\\.[a-z0-9_]+$").matches(r.lecteur)) return null
        val etat = d.mot("etat", 20)
        return ContenuPiece.Musique(
            d.mot("titre", 120), d.mot("artiste", 120), d.mot("album", 120),
            d.mot("lecteur", 60) ?: (d["lecteur"] as? JsonObject)?.mot("nom", 60), etat == "playing" || etat == "lecture" || d.oui("enLecture"),
        )
    }

    private fun morceau(r: RefMorceau, d: JsonObject): ContenuPiece? {
        if (r.reconnue != null && !Regex("^[A-Za-z0-9_-]{1,64}$").matches(r.reconnue)) return null
        if (r.deezer != null && !Regex("^\\d{1,15}$").matches(r.deezer)) return null
        val deezer = r.deezer ?: d.mot("deezer", 15)?.takeIf { Regex("^\\d{1,15}$").matches(it) } ?: d.nombreEntier("deezer")?.toString()
        return ContenuPiece.Morceau(d.mot("titre", 120), d.mot("artiste", 120), d.mot("album", 120), deezer, r.reconnue)
    }

    private fun passages(r: RefPassages, d: JsonObject): ContenuPiece? {
        if (r.arret != "habituel" && !Regex("^[A-Za-z0-9_:.-]{1,80}$").matches(r.arret)) return null
        val arret = d.mot("arret", 80) ?: (d["arret"] as? JsonObject)?.mot("nom", 80)
        val liste = (d["passages"] as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val ligne = o.mot("ligne", 20) ?: return@mapNotNull null
            Passage(ligne, o.mot("direction", 80) ?: "", o.nombreEntier("minutes")?.toInt()?.takeIf { it in 0..999 })
        }.take(8)
        return ContenuPiece.Passages(arret, liste)
    }

    /** Un texte de zod `texte(max)` : refusé au-delà de 4 fois sa borne, nettoyé et coupé (peut être vide). */
    private fun texte(s: String, max: Int, lignes: Boolean = false): String? = if (s.length > max * 4) null else propre(s, max, lignes)

    /** Un texte de zod `texteRempli(max)` : comme [texte], jamais vide. */
    private fun texteRempli(s: String, max: Int, lignes: Boolean = false): String? = texte(s, max, lignes)?.ifEmpty { null }

    private fun JsonObject.mot(k: String, max: Int = 200): String? =
        (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { propre(it, max) }?.ifEmpty { null }

    private fun JsonObject.oui(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: false

    private fun JsonObject.nombreEntier(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull

    // ----- Les réponses que l'écran envoie, en message ordinaire de la personne -----

    /**
     * La réponse à une question : « question : choix » (plusieurs joints par « , », dans l'ordre de la question), comme
     * la réponse d'un sondage du fil ([RenduFil.reponseSondages]). null : aucun choix.
     */
    fun reponse(q: ContenuPiece.Question, choisis: Set<Int>): String? {
        val noms = q.choix.filterIndexed { i, _ -> i in choisis }.map { it.texte }
        if (noms.isEmpty()) return null
        return "${q.question} : ${noms.joinToString(", ")}"
    }

    /** Le formulaire rempli : son titre (s'il en a un), puis une ligne par champ « libellé : valeur ». */
    fun reponse(f: ContenuPiece.Formulaire, valeurs: Map<String, String>): String =
        (listOfNotNull(f.titre) + f.champs.map { c -> "${c.libelle} : ${valeurs[c.nom] ?: valeurDepart(c)}" }).joinToString("\n")

    /** La valeur montrée avant tout toucher : celle du modèle, sinon la première option, sinon le minimum. */
    fun valeurDepart(c: ChampFormulaire): String = c.valeur?.takeIf { it.isNotEmpty() }
        ?: c.valeurNombre?.let(RenduFil::nombre)
        ?: c.options.firstOrNull()
        ?: c.min?.let(RenduFil::nombre)
        ?: ""

    /** Un nombre d'un champ, borné et posé sur son pas ([sens] : -1, +1). */
    fun pas(c: ChampFormulaire, actuel: Double, sens: Int): Double {
        val p = c.pas ?: 1.0
        var v = Math.round((actuel + sens * p) / p) * p
        c.min?.let { v = maxOf(v, it) }
        c.max?.let { v = minOf(v, it) }
        return v
    }

    /** Les états relus après un ⚡ (`etats: [{entite, etat}]`) posés sur une pièce `appareils` ; les autres pièces ne changent pas. */
    fun avecEtats(p: PieceIgor, etats: Map<String, String>): PieceIgor {
        val a = p.contenu as? ContenuPiece.Appareils ?: return p
        if (etats.isEmpty()) return p
        return p.copy(contenu = a.copy(appareils = a.appareils.map { x -> etats[x.entite]?.let { x.copy(etat = it) } ?: x }))
    }

    /** Une autre météo (« Réessayer », un autre lieu : `GET /pieces/meteo`) posée sur la pièce ; null : réponse illisible. */
    fun avecMeteo(p: PieceIgor, corps: String): PieceIgor? {
        val m = p.contenu as? ContenuPiece.Meteo ?: return null
        val o = runCatching { strict.parseToJsonElement(corps) as? JsonObject }.getOrNull() ?: return null
        val ref = RefMeteo((o["lieu"] as? JsonObject)?.let(::lieuPiece)?.id ?: m.lieu.id, m.quand.takeIf { it == "demain" || it == "maintenant" })
        val lu = runCatching { meteo(ref, o) }.getOrNull() as? ContenuPiece.Meteo ?: return null
        return p.copy(contenu = lu.copy(lieux = lu.lieux.ifEmpty { m.lieux }), titre = p.titre?.let { "Météo · ${lu.lieu.nom}" })
    }

    /** Pour l'autoradio en roulant : ce qui se montre (musique, question) ; le reste est rangé dans la conversation. */
    fun enRoulant(c: Composition): List<PieceIgor> = c.pieces.filter { it.type in EN_ROULANT }

    /** Ce que la voix dit d'une composition : la phrase seulement, jamais les pièces (conception, § 3.5). */
    fun pourLaVoix(c: Composition): String = c.phrase
}

// ----- Les formes brutes, strictes (une clé inconnue refuse, comme zod `.strict()`) -----

@Serializable private class CompositionBrute(val v: Int, val phrase: String, val pieces: List<JsonElement>, val suite: List<BoutonBrut> = emptyList(), val question: String? = null)

@Serializable private class BoutonBrut(val id: String, val libelle: String, val genre: String, val jeton: String? = null, val texte: String? = null, val cible: JsonObject? = null)

@Serializable private class CoutBrut(val niveau: Int, val centimes: Double)

@Serializable private class PieceBrute(
    val id: String, val type: String, val sorte: String, val titre: String? = null,
    val ref: JsonObject, val donnees: JsonObject, val boutons: List<BoutonBrut>? = null,
    @SerialName("vit_jusqua") val vitJusqua: Long? = null, val cout: CoutBrut? = null,
)

@Serializable private class RefVide

@Serializable private class RefMeteo(val lieu: String = "maison", val quand: String? = null)

@Serializable private class ChoixBrut(val texte: String, val detail: String? = null, val valeur: String? = null)

@Serializable private class RefQuestion(val question: String, val choix: List<ChoixBrut>, val multiple: Boolean? = null)

@Serializable private class ChampBrut(
    val nom: String, val libelle: String, val genre: String, val options: List<String>? = null,
    val min: Double? = null, val max: Double? = null, val pas: Double? = null, val valeur: JsonElement? = null,
)

@Serializable private class RefFormulaire(val titre: String? = null, val champs: List<ChampBrut>, val action: String? = null)

@Serializable private class SerieBrute(val name: String = "", val data: List<JsonElement>)

@Serializable private class RefGraphique(val type: String = "bar", val title: String? = null, val unit: String? = null, val labels: List<String>, val series: List<SerieBrute>)

@Serializable private class RefTexte(val titre: String? = null, val corps: String)

@Serializable private class RefTableau(val titre: String, val colonnes: List<String>, val lignes: List<List<JsonElement>>)

@Serializable private class RefRecette(val titre: String? = null, val etapes: List<String>)

@Serializable private class RefAppareils(val piece: String? = null, val type: String? = null, val entites: List<String>? = null)

@Serializable private class RefMusique(val lecteur: String? = null)

@Serializable private class RefMorceau(val reconnue: String? = null, val deezer: String? = null)

@Serializable private class RefPassages(val arret: String = "habituel")
