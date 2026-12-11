package work.igor.commun.musique

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.coeur.ClientNotes
import work.igor.commun.coeur.CoeurWire
import work.igor.commun.coeur.LignesNote
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.NouvelleNote
import work.igor.commun.coeur.OpListe
import work.igor.commun.coeur.SorteNote
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * Les musiques reconnues (conception du 11 décembre 2026, croquis 101, disposition A) : chaque reconnaissance réussie
 * est rangée par le site dans un carnet de la personne ; l'application le lit (`GET /site/app/musique/reconnues`),
 * supprime une ligne, efface tout. Lecture stricte, comme les autres lecteurs du protocole : un champ inconnu est
 * ignoré, une ligne mal formée est oubliée (jamais devinée). Jamais l'audio, jamais de lieu : seulement l'appareil.
 */

/** L'appareil qui a écouté : jamais d'adresse ni de lieu. */
enum class AppareilReconnu(val cle: String, val nom: String, val dans: String) {
    TELEPHONE("telephone", "téléphone", "au téléphone"),
    VOITURE("voiture", "voiture", "dans la voiture"),
    MAISON("maison", "maison", "à la maison"),
}

data class Reconnue(
    val id: String, val a: Long, val titre: String, val artiste: String, val album: String?, val dureeS: Int?,
    val deezer: String?, val appareil: AppareilReconnu, val fois: Int,
)

/** Une page de la liste, la plus récente d'abord ; [suite] : l'`avant` de la page suivante, ou null à la fin. */
data class PageReconnues(val reconnues: List<Reconnue>, val suite: Long?)

/** Le client des routes (droit des notes : l'appareil avec un propriétaire qui peut parler à Igor). */
class ClientReconnues(private val porte: Porte) {
    suspend fun liste(avant: Long? = null, n: Int = N_DEFAUT, q: String? = null, appareil: AppareilReconnu? = null): PageReconnues {
        val p = buildList {
            avant?.takeIf { it >= 0 }?.let { add("avant=$it") }
            add("n=${n.coerceIn(1, N_MAX)}")
            q?.trim()?.take(Q_MAX)?.takeIf { it.isNotEmpty() }?.let { add("q=${CoeurWire.q(it)}") }
            appareil?.let { add("appareil=${it.cle}") }
        }
        val page = LectureReconnues.page(demande("GET", "$BASE?${p.joinToString("&")}"))
        // Une suite qui ne recule pas ferait tourner la pagination en rond : la liste s'arrête là.
        return if (avant != null && page.suite != null && page.suite >= avant) page.copy(suite = null) else page
    }

    /**
     * La page suivante, sans ce que [deja] contient : si une page n'apporte rien de nouveau (des lignes qui ont glissé),
     * la suivante est demandée, [SUITES_MAX] demandes au plus.
     */
    suspend fun suivante(deja: List<Reconnue>, avant: Long, q: String? = null, appareil: AppareilReconnu? = null): PageReconnues {
        val vus = deja.map { it.id }.toHashSet()
        var a = avant
        var tours = 0
        while (true) {
            val p = liste(avant = a, q = q, appareil = appareil)
            val neuves = p.reconnues.filter { vus.add(it.id) }
            tours++
            if (neuves.isNotEmpty() || p.suite == null || tours >= SUITES_MAX) return PageReconnues(neuves, p.suite)
            a = p.suite
        }
    }

    suspend fun supprime(id: String) { demande("DELETE", "$BASE/${idSur(id)}", introuvable = DEJA_PARTIE) }

    /** Tout le carnet de la personne ; rend le nombre de morceaux effacés. */
    suspend fun effaceTout(): Int {
        val o = CoeurWire.objet(demande("POST", "$BASE/effacer-tout", CoeurWire.corps("confirmer" to JsonPrimitive(true))))
        return (o["effaces"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.coerceIn(0, Int.MAX_VALUE.toLong())?.toInt() ?: 0
    }

    /**
     * Joue le morceau rangé sous [id] sur [lecteur] (route du site 0.81.0) : le site construit lui-même la recherche à
     * partir de la ligne rangée, l'application n'envoie que le lecteur. Un lecteur ou un identifiant mal formé ne part pas.
     */
    suspend fun joue(id: String, lecteur: String) {
        val chemin = "$BASE/${idSur(id)}/jouer"
        if (!LECTEUR.matches(lecteur)) throw SiteException(0, "Lecteur illisible.")
        val a = porte.appel("POST", chemin, CoeurWire.corps("lecteur" to JsonPrimitive(lecteur)))
        if (a.status in 200..299) {
            val ok = CoeurWire.objet(a.body)["ok"] as? JsonPrimitive
            if (ok == null || ok.isString || ok.content != "true") CoeurWire.illisible()
            return
        }
        val mot = CoeurWire.mot(a.body)
        val dit = when (a.status) {
            404 -> if (mot == INCONNUE) DEJA_PARTIE else JOUER_PAS_ENCORE
            403 -> LECTEUR_REFUSE
            502 -> MAISON_INJOIGNABLE
            else -> CoeurWire.refus(a.status)
        }
        throw SiteException(a.status, dit, mot)
    }

    private suspend fun demande(methode: String, chemin: String, corps: ByteArray? = null, introuvable: String = PAS_ENCORE): String {
        val a = porte.appel(methode, chemin, corps)
        if (a.status in 200..299) return a.body
        val dit = when (a.status) {
            404 -> introuvable
            403 -> REFUSE
            else -> CoeurWire.refus(a.status)
        }
        throw SiteException(a.status, dit, CoeurWire.mot(a.body))
    }

    companion object {
        const val BASE = "/site/app/musique/reconnues"
        const val N_DEFAUT = 50
        const val N_MAX = 100
        const val SUITES_MAX = 3
        const val Q_MAX = 60
        const val PAS_ENCORE = "Le site n'a pas encore les musiques reconnues : mettez Igor à jour."
        const val REFUSE = "Cet appareil ne peut pas lire les musiques reconnues."
        const val DEJA_PARTIE = "Ce morceau n'est plus dans la liste."
        const val JOUER_PAS_ENCORE = "Mettez Igor à jour pour jouer ce morceau."
        const val LECTEUR_REFUSE = "Ce lecteur n'est pas permis à cet appareil."
        const val MAISON_INJOIGNABLE = "La maison ne répond pas : réessayez dans un instant."
        /** Le mot du site quand la ligne a été effacée ailleurs. */
        const val INCONNUE = "musique inconnue"
        /** Un `media_player` comme le site l'accepte. */
        val LECTEUR = Regex("^media_player\\.[a-z0-9_]+$")

        /** Le refus de jouer d'un morceau effacé ailleurs (404 `musique inconnue`) : la ligne peut partir d'ici aussi. */
        fun musiqueInconnue(x: Throwable): Boolean = x is SiteException && x.status == 404 && x.error == INCONNUE

        /** Un identifiant (uuid) sûr pour l'adresse, ou une [SiteException] de statut 0 : rien ne part. */
        fun idSur(id: String): String {
            if (!LectureReconnues.ID.matches(id)) throw SiteException(0, "Identifiant illisible.")
            return id
        }
    }
}

object LectureReconnues {
    val ID = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    private val DEEZER = Regex("^[0-9]{1,20}$")
    const val TITRE_MAX = 120
    const val ARTISTE_MAX = 80
    const val ALBUM_MAX = 120
    /** Une durée au-delà de 24 h n'est pas celle d'un morceau. */
    const val DUREE_MAX = 86_400
    const val LIGNES_MAX = 100

    /** `{reconnues: [...], suite}` ; sans la liste, la réponse est illisible. */
    fun page(body: String): PageReconnues {
        val o = CoeurWire.objet(body)
        val l = o["reconnues"] as? JsonArray ?: CoeurWire.illisible()
        return PageReconnues(lignes(l), entier(o["suite"])?.takeIf { it >= 0 })
    }

    fun reconnue(o: JsonObject): Reconnue? {
        val id = (o["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { ID.matches(it) } ?: return null
        val a = entier(o["a"])?.takeIf { it >= 0 } ?: return null
        val titre = texte(o["titre"], TITRE_MAX) ?: return null
        // Un artiste vide est permis (le site le range ainsi quand la reconnaissance n'en donne pas).
        val artiste = texte(o["artiste"], ARTISTE_MAX, vide = true) ?: return null
        val album = facultatif(o["album"]) { texte(it, ALBUM_MAX) } ?: return null
        val duree = facultatif(o["dureeS"]) { e -> entier(e)?.takeIf { it in 0..DUREE_MAX.toLong() }?.toInt() } ?: return null
        val deezer = facultatif(o["deezer"]) { e -> (e as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { DEEZER.matches(it) } } ?: return null
        val appareil = (o["appareil"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?.let { c -> AppareilReconnu.entries.firstOrNull { it.cle == c } } ?: return null
        val fois = entier(o["fois"])?.takeIf { it in 1..Int.MAX_VALUE.toLong() }?.toInt() ?: return null
        return Reconnue(id, a, titre, artiste, album.valeur, duree.valeur, deezer.valeur, appareil, fois)
    }

    fun versJson(r: Reconnue): JsonObject = JsonObject(mapOf(
        "id" to JsonPrimitive(r.id), "a" to JsonPrimitive(r.a), "titre" to JsonPrimitive(r.titre), "artiste" to JsonPrimitive(r.artiste),
        "album" to (r.album?.let(::JsonPrimitive) ?: JsonNull), "dureeS" to (r.dureeS?.let(::JsonPrimitive) ?: JsonNull),
        "deezer" to (r.deezer?.let(::JsonPrimitive) ?: JsonNull), "appareil" to JsonPrimitive(r.appareil.cle), "fois" to JsonPrimitive(r.fois),
    ))

    /** La copie du téléphone (la dernière liste lue, montrée hors ligne) : la forme du site, relue avec la même prudence. */
    fun versCopie(l: List<Reconnue>): String = JsonArray(l.take(LIGNES_MAX).map(::versJson)).toString()

    fun depuisCopie(texte: String): List<Reconnue> =
        (runCatching { CoeurWire.json.parseToJsonElement(texte) }.getOrNull() as? JsonArray)?.let(::lignes) ?: emptyList()

    private fun lignes(l: JsonArray): List<Reconnue> = l.asSequence().mapNotNull { (it as? JsonObject)?.let(::reconnue) }.take(LIGNES_MAX).toList()

    /** Un vrai entier JSON (ni texte, ni nombre à virgule), sinon null. */
    private fun entier(e: JsonElement?): Long? {
        val p = e as? JsonPrimitive ?: return null
        if (p.isString || p is JsonNull) return null
        return p.content.toLongOrNull()
    }

    /**
     * Un texte nettoyé (caractères cachés retirés, lignes aplaties), dans sa borne comptée en points de code comme le
     * site ; vide seulement si [vide] le permet ; sinon null.
     */
    private fun texte(e: JsonElement?, max: Int, vide: Boolean = false): String? {
        val brut = (e as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        if (brut.codePointCount(0, brut.length) > max) return null
        return CoeurWire.propre(brut, brut.length).replace(Regex("\\s+"), " ").trim().takeIf { vide || it.isNotEmpty() }
    }

    /** Un champ qui peut manquer ou valoir null ; présent mais mal formé : null (la ligne est oubliée). */
    private class Champ<T>(val valeur: T?)

    private fun <T> facultatif(e: JsonElement?, lis: (JsonElement) -> T?): Champ<T>? =
        if (e == null || e is JsonNull) Champ(null) else lis(e)?.let { Champ(it) }
}

/** Les jours de la page complète : « Aujourd'hui », « Hier », « Mercredi 9 décembre ». */
data class JourReconnues(val titre: String, val compte: String, val reconnues: List<Reconnue>)

/** Ce que l'écran montre d'une reconnue, sans Android : textes, initiales, teinte, recherche. Testé à part. */
object VueReconnues {
    private val FR = Locale.FRENCH
    private val ARTICLES = setOf("le", "la", "les", "l", "un", "une", "des", "du", "de", "d", "au", "aux", "the", "et", "and")

    fun jours(l: List<Reconnue>, maintenant: Long, zone: ZoneId): List<JourReconnues> {
        val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        return l.sortedByDescending { it.a }.groupBy { Instant.ofEpochMilli(it.a).atZone(zone).toLocalDate() }.map { (d, r) ->
            val titre = when (ChronoUnit.DAYS.between(d, auj)) {
                0L -> "Aujourd'hui"
                1L -> "Hier"
                else -> d.format(DateTimeFormatter.ofPattern(if (d.year == auj.year) "EEEE d MMMM" else "EEEE d MMMM yyyy", FR)).replaceFirstChar { it.titlecase(FR) }
            }
            JourReconnues(titre, if (r.size == 1) "1 morceau" else "${r.size} morceaux", r)
        }
    }

    /** « à l'instant », « il y a 12 min », « ce matin, 10:05 », « hier, 18:22 », « mercredi, 21:47 », « 3 nov. ». */
    fun quand(a: Long, maintenant: Long, zone: ZoneId): String {
        val ecart = maintenant - a
        if (ecart < 60_000) return "à l'instant"
        if (ecart < 3_600_000) return "il y a ${ecart / 60_000} min"
        val z = Instant.ofEpochMilli(a).atZone(zone)
        val jour = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val h = heure(a, zone)
        return when (val n = ChronoUnit.DAYS.between(z.toLocalDate(), jour)) {
            0L -> when { z.hour < 12 -> "ce matin, $h"; z.hour < 18 -> "cet après-midi, $h"; else -> "ce soir, $h" }
            1L -> "hier, $h"
            else -> if (n in 2L..6L) "${z.format(DateTimeFormatter.ofPattern("EEEE", FR))}, $h"
                else z.format(DateTimeFormatter.ofPattern(if (z.year == jour.year) "d MMM" else "d MMM yyyy", FR))
        }
    }

    fun heure(a: Long, zone: ZoneId): String = Instant.ofEpochMilli(a).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }

    /** La petite ligne de la carte : « il y a 12 min · voiture », « · ×2 » si reconnue plusieurs fois. */
    fun meta(r: Reconnue, maintenant: Long, zone: ZoneId): String =
        "${quand(r.a, maintenant, zone)} · ${r.appareil.nom}" + if (r.fois > 1) " · ×${r.fois}" else ""

    /** La petite ligne de la page (l'heure est à droite) : « Téléphone · reconnue 2 fois ». */
    fun metaPage(r: Reconnue): String = r.appareil.nom.replaceFirstChar { it.titlecase(FR) } + if (r.fois > 1) " · reconnue ${r.fois} fois" else ""

    /** La fiche : « Lumières lentes · 3:42 ». */
    fun details(r: Reconnue): String = listOfNotNull(r.album, r.dureeS?.let(::duree)).joinToString(" · ")

    fun duree(s: Int): String = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)

    /** « Reconnue aujourd'hui à 18:38, dans la voiture ». */
    fun reconnueLe(r: Reconnue, maintenant: Long, zone: ZoneId): String {
        val d = Instant.ofEpochMilli(r.a).atZone(zone)
        val jour = when (ChronoUnit.DAYS.between(d.toLocalDate(), Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate())) {
            0L -> "aujourd'hui"
            1L -> "hier"
            else -> "le " + d.format(DateTimeFormatter.ofPattern(if (d.year == Instant.ofEpochMilli(maintenant).atZone(zone).year) "EEEE d MMMM" else "EEEE d MMMM yyyy", FR))
        }
        val fois = if (r.fois > 1) " ${r.fois} fois," else ""
        return "Reconnue$fois $jour à ${heure(r.a, zone)}, ${r.appareil.dans}"
    }

    /** Les initiales de la pochette : celles de l'artiste (sans les articles), sinon du titre ; « ? » à défaut. */
    /** L'artiste montré : « Artiste inconnu » quand le site n'en a pas. */
    fun artiste(r: Reconnue): String = r.artiste.ifBlank { "Artiste inconnu" }

    fun initiales(r: Reconnue): String = initialesDe(r.artiste) ?: initialesDe(r.titre) ?: "?"

    private fun initialesDe(s: String): String? {
        val mots = s.replace('’', '\'').split(Regex("[^\\p{L}\\p{N}']+"))
            .map { it.replace(Regex("^\\p{L}{1,2}'", RegexOption.IGNORE_CASE), "").trim('\'') }
            .filter { it.isNotEmpty() && LignesNote.plier(it) !in ARTICLES }
        val i = when {
            mots.isEmpty() -> return null
            mots.size == 1 -> mots[0].take(2)
            else -> "${mots[0].first()}${mots[1].first()}"
        }
        return i.uppercase(FR)
    }

    /** La teinte de la pochette parmi [n] : la même pour un même artiste. */
    fun teinte(r: Reconnue, n: Int): Int = Math.floorMod(LignesNote.plier(r.artiste).hashCode(), n.coerceAtLeast(1))

    /** La recherche (sans accents ni casse : titre, artiste, album) et le filtre par appareil, sur une liste déjà lue. */
    fun filtre(l: List<Reconnue>, q: String, appareil: AppareilReconnu?): List<Reconnue> {
        val k = LignesNote.plier(q.trim())
        return l.filter { r ->
            (appareil == null || r.appareil == appareil) &&
                (k.isEmpty() || listOfNotNull(r.titre, r.artiste, r.album).any { LignesNote.plier(it).contains(k) })
        }
    }

    /** La page suivante ajoutée à la liste, sans doublon (une ligne qui a glissé entre deux pages). */
    fun ajoute(l: List<Reconnue>, suite: List<Reconnue>): List<Reconnue> {
        val vus = l.map { it.id }.toHashSet()
        return l + suite.filter { vus.add(it.id) }
    }

    /** Deezer sans numéro : une recherche « titre artiste » (l'application Deezer l'intercepte si elle est là). */
    fun rechercheDeezer(r: Reconnue): String = "https://www.deezer.com/search/" + CoeurWire.q(listOf(r.titre, r.artiste).filter { it.isNotBlank() }.joinToString(" "))

    /** L'adresse à ouvrir : le morceau par son numéro, sinon la recherche. */
    fun lienDeezer(r: Reconnue): String = MusiqueParIgor.lienDeezer(r.deezer) ?: rechercheDeezer(r)

    /**
     * Les lecteurs à proposer pour « Jouer sur … » : seulement les `media_player` que l'application montre déjà (les
     * vues du rôle), [premier] (celui de la carte musique) d'abord s'il en est ; [nom] : le nom montré, sinon l'entité.
     */
    fun lecteurs(montres: Collection<String>, premier: String?, nom: (String) -> String?): List<LecteurMontre> {
        val ids = montres.filter { ClientReconnues.LECTEUR.matches(it) }.distinct()
        val ordre = if (premier != null && premier in ids) listOf(premier) + (ids - premier) else ids
        return ordre.map { LecteurMontre(it, nom(it)?.takeIf { n -> n.isNotBlank() } ?: it) }
    }
}

/** Un lecteur proposé pour « Jouer sur … » : l'entité, et le nom montré. */
data class LecteurMontre(val id: String, val nom: String)

enum class AjoutNote { Ajoutee, DejaLa, Refusee }

/** La note « Musiques à écouter » : une liste ordinaire de l'onglet Notes, créée la première fois, une case par morceau. */
object MusiquesAEcouter {
    const val TITRE = "Musiques à écouter"

    fun element(r: Reconnue): String = if (r.artiste.isBlank()) r.titre else "${r.titre} — ${r.artiste}"

    fun trouve(notes: List<Note>): Note? =
        notes.firstOrNull { it.sorte == SorteNote.LISTE && it.supprimee == null && LignesNote.plier(it.titre) == LignesNote.plier(TITRE) }

    suspend fun ajoute(notes: ClientNotes, r: Reconnue): AjoutNote {
        val n = trouve(notes.liste().notes) ?: notes.cree(NouvelleNote(ClientNotes.nouvelId(), "# $TITRE\n", SorteNote.LISTE)).first
        val res = notes.ops(n.id, listOf(OpListe.Ajoute(element(r))))
        return when {
            res.ajoutes.isNotEmpty() -> AjoutNote.Ajoutee
            res.deja.isNotEmpty() -> AjoutNote.DejaLa
            else -> AjoutNote.Refusee
        }
    }
}
