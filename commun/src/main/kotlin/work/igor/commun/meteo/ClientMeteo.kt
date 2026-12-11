package work.igor.commun.meteo

import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.montre.ClientMontre
import work.igor.commun.montre.MeteoSite

/**
 * La météo d'Igor et les moments du widget vivant, par la porte signée du site (conception « météo et widgets »,
 * § 4.2 et 4.3) : `GET /site/app/meteo?lieu=…`, `GET|POST /site/app/meteo/lieux`, `DELETE /site/app/meteo/lieux/<uuid>`,
 * `GET /site/app/meteo/chercher?q=`, `GET /site/app/moment`. La position d'« ici » part arrondie au centième (≈ 1 km) et
 * seulement pour `ici`. Ce qui est illisible ne part pas (400) ; un refus du site est dit en français.
 */
class ClientMeteo(private val porte: Porte) {
    suspend fun meteo(lieu: String, lat: Double?, lon: Double?): MeteoComplete = meteoEtCorps(lieu, lat, lon).first

    /** La météo lue, et le corps tel quel (sans coordonnées) pour le cache des widgets, relu par [LectureMeteo.lis]. */
    suspend fun meteoEtCorps(lieu: String, lat: Double?, lon: Double?): Pair<MeteoComplete, String> {
        if (!LieuMeteo.idValide(lieu)) throw SiteException(400, "Lieu illisible.")
        val chemin = if (lieu == LieuMeteo.ICI) {
            if (!plausible(lat, lon)) throw SiteException(400, "La position du téléphone est inconnue.")
            "$BASE?lieu=ici&lat=${MeteoSite.arrondi(lat!!)}&lon=${MeteoSite.arrondi(lon!!)}"
        } else "$BASE?lieu=$lieu"
        val a = porte.appel("GET", chemin, null)
        if (a.status != 200) throw refus(a)
        return (LectureMeteo.lis(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")) to a.body
    }

    suspend fun lieux(): List<LieuMeteo> = lis("$BASE/lieux", LectureMeteo::lieux)

    /** Épingle un lieu trouvé ; rend son identifiant. */
    suspend fun ajoute(nom: String, lat: Double, lon: Double): String {
        val propre = LectureMeteo.propre(nom, LectureMeteo.NOM_MAX)
        if (propre.isEmpty() || !plausible(lat, lon)) throw SiteException(400, "Lieu illisible.")
        val corps = """{"nom":${JsonPrimitive(propre)},"lat":${MeteoSite.arrondi(lat)},"lon":${MeteoSite.arrondi(lon)}}"""
        val a = porte.appel("POST", "$BASE/lieux", corps.toByteArray())
        if (a.status != 200) throw refus(a)
        return LectureMeteo.objet(a.body)?.let { o -> (o["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content }
            ?.takeIf { LieuMeteo.UUID.matches(it) } ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    suspend fun retire(id: String) {
        if (!LieuMeteo.UUID.matches(id)) throw SiteException(400, "Lieu illisible.")
        val a = porte.appel("DELETE", "$BASE/lieux/$id", null)
        if (a.status != 200) throw refus(a)
    }

    suspend fun cherche(q: String): List<LieuTrouve> {
        val propre = LectureMeteo.propre(q, 200)
        if (propre.length !in 2..80) throw SiteException(400, "Tapez de 2 à 80 caractères.")
        return lis("$BASE/chercher?q=${encode(propre)}", LectureMeteo::trouves)
    }

    suspend fun moment(): MomentListe = lis("/site/app/moment", Moments::lis)

    private suspend fun <T> lis(chemin: String, lecteur: (String) -> T?): T {
        val a = porte.appel("GET", chemin, null)
        if (a.status != 200) throw refus(a)
        return lecteur(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    companion object {
        const val BASE = "/site/app/meteo"

        /**
         * Encode tout sauf les caractères non réservés (RFC 3986 : lettres ASCII, chiffres, `-._~`), en UTF-8, `%XX`
         * majuscules : aucune couche (transport, mandataire, site) n'a plus rien à réécrire, et le chemin signé reste
         * exactement celui reçu (l'apostrophe en `%27`, l'espace en `%20`, jamais `+`).
         */
        fun encode(s: String): String = buildString {
            for (b in s.toByteArray(Charsets.UTF_8)) {
                val c = (b.toInt() and 0xff)
                val ch = c.toChar()
                if (c < 0x80 && (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch in "-._~")) append(ch)
                else append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
            }
        }

        fun plausible(lat: Double?, lon: Double?) =
            lat != null && lon != null && lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0

        fun refus(a: Answer): SiteException {
            val mot = ClientMontre.mot(a.body)
            val phrase = when (a.status) {
                400 -> "Demande illisible."
                401, 403 -> "Ce téléphone n'a pas le droit de lire la météo."
                404 -> if (mot == "position inconnue") "La position de la maison est inconnue." else "Lieu introuvable (ou site trop ancien)."
                409 -> "Douze lieux au plus : retirez-en un d'abord."
                429 -> "Trop de demandes, réessayez dans un instant."
                502, 503 -> "La météo est indisponible pour l'instant."
                else -> "Le site a répondu ${a.status}."
            }
            return SiteException(a.status, phrase, mot)
        }
    }
}
