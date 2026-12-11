package work.igor.commun.montre

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.PorteOctets
import work.igor.commun.SiteException
import work.igor.commun.coeur.PorteStt
import work.igor.commun.sport.PhotoSeance
import work.igor.commun.sport.PhotosSeance

/** Une photo gardée par le site : `{id, t | null, lat | null, lon | null, octets}`. */
data class PhotoSite(val id: String, val t: Long?, val lat: Double?, val lon: Double?, val octets: Long)

/** Ce qu'est devenu un envoi de photo, d'après la réponse du site (mots fermés du contrat, § 3). */
enum class IssuePhoto(val phrase: String) {
    Faite("envoyée"),
    Deja("déjà sur le site"),
    SeanceInconnue("la séance n'est plus sur le site"),
    TropDePhotos("la séance a déjà ${PhotosSortie.PAR_SEANCE_MAX} photos"),
    TropGrosse("photo trop grosse"),
    Refusee("photo refusée par le site"),
    /** Hors d'atteinte pour l'instant (site d'avant, quota, panne) : on garde et on réessaie plus tard. */
    Attendre("nouvel essai plus tard"),
}

/**
 * Les photos de la sortie sur la porte signée du site (`/site/app/montre/seance/<id>/photo…`, téléphone `phone: "tout"`
 * seulement) : l'envoi (par la file, [FilePhotos]), la liste, les octets d'une photo, le retrait.
 */
class ClientPhotos(private val porte: Porte) {
    /** `PUT …/photo/<pid>?t=&lat=&lon=` en `image/jpeg` (le corps brut quand la porte le sait) ; hors ligne, lève. */
    suspend fun envoie(chemin: String, jpeg: ByteArray): Answer =
        (porte as? PorteStt)?.appelBrut("PUT", chemin, jpeg, "image/jpeg") ?: porte.appel("PUT", chemin, jpeg)

    /** `GET …/photos` : les photos de la séance ; vide pour une séance inconnue ou un site d'avant (404). */
    suspend fun liste(seanceId: String): List<PhotoSite> {
        verifie(seanceId)
        val a = porte.appel("GET", "${ClientMontre.BASE}/seance/$seanceId/photos", null)
        if (a.status == 404) return emptyList()
        if (a.status != 200) throw ClientMontre.refus(a)
        return lisListe(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    /**
     * `GET …/photo/<pid>` : le JPEG ; null s'il n'existe pas (404), si la réponse n'est pas un JPEG, ou si la porte ne
     * sait pas lire d'octets. Un autre refus lève.
     */
    suspend fun octets(seanceId: String, pid: String): ByteArray? {
        verifie(seanceId, pid)
        val p = porte as? PorteOctets ?: return null
        val a = p.octets(PhotosSortie.base(seanceId, pid))
        if (a.status == 404) return null
        if (a.status != 200) throw ClientMontre.refus(Answer(a.status, a.bytes.take(64 * 1024).toByteArray().decodeToString()))
        val type = a.type?.substringBefore(';')?.trim()?.lowercase()
        return a.bytes.takeIf { type == "image/jpeg" && PhotosSortie.estJpeg(it) && it.size <= PhotosSortie.OCTETS_MAX }
    }

    /** `DELETE …/photo/<pid>` ; une photo déjà partie (404) compte comme retirée. Un autre refus lève. */
    suspend fun retire(seanceId: String, pid: String) {
        verifie(seanceId, pid)
        val a = porte.appel("DELETE", PhotosSortie.base(seanceId, pid), null)
        if (a.status != 200 && a.status != 404) throw ClientMontre.refus(a)
    }

    private fun verifie(seanceId: String, pid: String? = null) {
        if (!ClientMontre.ID.matches(seanceId)) throw SiteException(400, "Identifiant de séance illisible.")
        if (pid != null && !PhotosSortie.PID.matches(pid)) throw SiteException(400, "Identifiant de photo illisible.")
    }

    companion object {
        /** La réponse d'un envoi → son issue. */
        fun issue(a: Answer): IssuePhoto {
            val mot = ClientMontre.mot(a.body)
            return when {
                a.status == 200 -> if (deja(a.body)) IssuePhoto.Deja else IssuePhoto.Faite
                a.status == 404 && mot == "séance inconnue" -> IssuePhoto.SeanceInconnue
                a.status == 409 && mot == "trop de photos" -> IssuePhoto.TropDePhotos
                a.status == 413 -> IssuePhoto.TropGrosse
                a.status == 400 -> IssuePhoto.Refusee
                else -> IssuePhoto.Attendre
            }
        }

        private fun deja(corps: String): Boolean = try {
            ((Json.parseToJsonElement(corps) as? JsonObject)?.get("deja") as? JsonPrimitive)?.booleanOrNull == true
        } catch (_: Exception) { false }

        /** `{photos: [...]}` lu strictement : un élément mal formé est sauté, une valeur hors règle devient null. */
        fun lisListe(corps: String): List<PhotoSite>? {
            if (corps.length > 1024 * 1024) return null
            val o = try { Json.parseToJsonElement(corps) as? JsonObject } catch (_: Exception) { null } ?: return null
            val l = o["photos"] as? JsonArray ?: return null
            return l.take(PhotosSortie.PAR_SEANCE_MAX * 2).mapNotNull { e ->
                val p = e as? JsonObject ?: return@mapNotNull null
                val id = (p["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(PhotosSortie.PID::matches) ?: return@mapNotNull null
                fun nombre(k: String) = (p[k] as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString }
                val t = nombre("t")?.longOrNull?.takeIf { it > 0 }
                val pos = PhotosSortie.position(nombre("lat")?.doubleOrNull, nombre("lon")?.doubleOrNull)
                PhotoSite(id, t, pos?.first, pos?.second, nombre("octets")?.longOrNull?.coerceAtLeast(0) ?: 0)
            }
        }
    }
}

/**
 * [PhotosSeance] pour la carte Sport, par le site : [liste] retient la séance de chaque photo, pour que [octets]
 * sache où la lire. Une photo d'une liste jamais lue rend null.
 */
class PhotosSeanceSite(private val client: ClientPhotos) : PhotosSeance {
    private val seances = mutableMapOf<String, String>()

    override suspend fun liste(seanceId: String): List<PhotoSeance> {
        val l = client.liste(seanceId)
        synchronized(seances) { l.forEach { seances[it.id] = seanceId } }
        return l.map { PhotoSeance(it.id, it.t, it.lat, it.lon) }
    }

    override suspend fun octets(id: String): ByteArray? {
        val s = synchronized(seances) { seances[id] } ?: return null
        return client.octets(s, id)
    }
}
