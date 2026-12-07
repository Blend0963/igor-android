package work.igor.commun.montre

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.connect.contrat.Jour
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Seance
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.Wire
import java.time.LocalDate

/**
 * Les routes de la montre sur la porte signée du site (`/site/app/montre/…`, réservées au téléphone de la personne,
 * rôle `phone: "tout"`). L'application ne parle jamais à Home Assistant, et rien de la santé n'y va.
 *
 * Écritures (par la file, [FileMontre]) : `POST jour`, `POST nuit`, `POST seance` (flux réduit à 5 000 points),
 * `PUT fit/<id>` (octets bruts) → `{"ok":true}` ou `{"ok":true,"deja":true}`.
 * Lectures : `GET resume?de&a`, `GET seances?avant&n`, `GET seance/<id>`, `GET`/`POST reglages`. Leur forme est lue
 * dans [LecturesSite] (un seul fichier à ajuster).
 */
class ClientMontre(private val porte: Porte) {
    /** Un élément de la file, rendu tel quel à [FileMontre.envoie] ; hors ligne, l'appel lève. */
    suspend fun envoie(methode: String, chemin: String, corps: ByteArray): Answer = porte.appel(methode, chemin, corps)

    suspend fun resume(de: LocalDate, a: LocalDate): ResumeMontre =
        lis("$BASE/resume?de=$de&a=$a", LecturesSite::resume)

    suspend fun seances(avant: Long?, n: Int = 20): ListeSeances =
        lis("$BASE/seances?" + (avant?.let { "avant=$it&" } ?: "") + "n=${n.coerceIn(1, 50)}", LecturesSite::seances)

    suspend fun seance(id: String): SeanceDetail {
        if (!ID.matches(id)) throw SiteException(400, "Identifiant de séance illisible.")
        return lis("$BASE/seance/$id", LecturesSite::seance)
    }

    suspend fun reglages(): ReglagesSite = lis("$BASE/reglages", LecturesSite::reglages)

    suspend fun ecrisReglages(r: ReglagesSite) {
        val a = porte.appel("POST", "$BASE/reglages", r.json().toByteArray())
        if (a.status != 200) throw refus(a)
    }

    private suspend fun <T> lis(chemin: String, lecteur: (String) -> T?): T {
        val a = porte.appel("GET", chemin, null)
        if (a.status != 200) throw refus(a)
        return lecteur(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    companion object {
        const val BASE = "/site/app/montre"
        /** Un identifiant qui peut entrer dans une adresse : lettres, chiffres, « - » et « _ ». */
        val ID = Regex("^[A-Za-z0-9_-]{1,100}$")

        fun refus(a: Answer): SiteException {
            val phrase = when (a.status) {
                401, 403 -> "Ce téléphone n'a pas le droit de lire la santé."
                404 -> "Introuvable sur le site (ou site trop ancien)."
                429 -> "Trop de demandes, réessayez dans un instant."
                502 -> "Le site ne répond pas."
                503 -> "La santé n'est pas réglée sur le site."
                else -> "Le site a répondu ${a.status}."
            }
            return SiteException(a.status, phrase, mot(a.body))
        }

        /** Le mot d'erreur du site (`{"ok":false,"error":"<mot>"}`), borné. */
        fun mot(corps: String): String? = try {
            if (corps.length > 64 * 1024) null
            else ((Json.parseToJsonElement(corps) as? JsonObject)?.get("error") as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.length <= 40 }
        } catch (_: Exception) { null }
    }
}

/** Les éléments de la file, prêts à partir : l'en-tête et le corps. Null si la donnée ne peut pas partir. */
object ElementsMontre {
    fun jour(id: String, j: Jour): Pair<ElementMontre, ByteArray>? =
        ElementMontre(id, Sorte.Jour, "POST", "${ClientMontre.BASE}/jour") to Wire.encode(j).toByteArray()

    fun nuit(id: String, n: Nuit): Pair<ElementMontre, ByteArray>? =
        ElementMontre(id, Sorte.Nuit, "POST", "${ClientMontre.BASE}/nuit") to Wire.encode(n).toByteArray()

    /** Le flux est réduit à 5 000 points avant l'envoi (le site affiche, il ne garde pas la seconde près). */
    fun seance(id: String, s: Seance): Pair<ElementMontre, ByteArray>? =
        ElementMontre(id, Sorte.Seance, "POST", "${ClientMontre.BASE}/seance") to Wire.encode(s.copy(flux = reduire(s.flux))).toByteArray()

    /** Le FIT brut, pour l'export ; son identifiant (celui de Connect, `fitId`) entre dans l'adresse : il est vérifié. */
    fun fit(id: String, octets: ByteArray): Pair<ElementMontre, ByteArray>? =
        if (!ClientMontre.ID.matches(id)) null else ElementMontre(id, Sorte.Fit, "PUT", "${ClientMontre.BASE}/fit/$id") to octets
}
