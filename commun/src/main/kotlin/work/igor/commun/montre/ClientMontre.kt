package work.igor.commun.montre

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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
 * `PUT fit/<id>` (octets bruts), `PUT brut/<id>?type=<type FIT>` (un fichier de la montre gardé tel quel, 4 Mo au plus)
 * → `{"ok":true}` ou `{"ok":true,"deja":true}`. Hors de la file : `POST etat` (l'état de la montre, [etat]).
 * Lectures : `GET meteo?lat&lon` (M2, [MeteoSite]), `GET resume?de&a`, `GET detections?de&a`, `GET seances?avant&n`, `GET seance/<id>`, `GET`/`POST reglages`, lues dans
 * [LecturesSite]. Renommer : `POST seance/<id>/nom` ([renomme]). Effacer : `DELETE seance/<id>`, `POST effacer-tout` avec exactement `{"confirmer":true}`.
 * Quotas du site : 120 écritures et 240 lectures par minute (429 : la file s'arrête et reprend plus tard).
 */
class ClientMontre(private val porte: Porte) {
    /** Un élément de la file, rendu tel quel à [FileMontre.envoie] ; hors ligne, l'appel lève. */
    suspend fun envoie(methode: String, chemin: String, corps: ByteArray): Answer = porte.appel(methode, chemin, corps)

    suspend fun resume(de: LocalDate, a: LocalDate): ResumeMontre =
        lis("$BASE/resume?de=$de&a=$a", LecturesSite::resume)

    /** Les activités détectées seules par la montre et les aperçus santé ; un site d'avant (404) : rien. */
    suspend fun detections(de: LocalDate, a: LocalDate): Detections {
        val r = porte.appel("GET", "$BASE/detections?de=$de&a=$a", null)
        if (r.status == 404) return Detections()
        if (r.status != 200) throw refus(r)
        return LecturesSite.detections(r.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    suspend fun seances(avant: Long?, n: Int = 20): ListeSeances =
        lis("$BASE/seances?" + (avant?.let { "avant=$it&" } ?: "") + "n=${n.coerceIn(1, 50)}", LecturesSite::seances)

    suspend fun seance(id: String): SeanceDetail {
        if (!ID.matches(id)) throw SiteException(400, "Identifiant de séance illisible.")
        return lis("$BASE/seance/$id", LecturesSite::seance)
    }

    suspend fun reglages(): ReglagesSite = lis("$BASE/reglages", LecturesSite::reglages)

    /** La météo pour la montre (M2), à la position donnée arrondie à 0,01°, ou à la maison ; hors ligne ou refusée, lève. */
    suspend fun meteo(lat: Double?, lon: Double?): work.igor.connect.contrat.Meteo = lis(MeteoSite.chemin(lat, lon), MeteoSite::lis)

    /** Changement strict (un champ à null est retiré) ; rend les réglages obtenus, ou [r] si la réponse est illisible. */
    suspend fun ecrisReglages(r: ReglagesSite): ReglagesSite {
        val a = porte.appel("POST", "$BASE/reglages", r.json().toByteArray())
        if (a.status != 200) throw refus(a)
        return LecturesSite.reglages(a.body)?.takeIf { a.body.contains("\"seuilHaut\"") } ?: r
    }

    /**
     * Renomme une séance et la range dans une catégorie (demande 9) ; un nom vide (ou null) rend le titre du sport.
     * Rend le nom et la catégorie gardés par le site (ceux demandés si la réponse est illisible).
     */
    suspend fun renomme(id: String, nom: String?, categorie: Categorie): Pair<String?, Categorie> {
        if (!ID.matches(id)) throw SiteException(400, "Identifiant de séance illisible.")
        val propre = Categorie.nettoyerNom(nom)
        val corps = buildJsonObject { put("nom", propre); put("categorie", categorie.cle) }.toString()
        val a = porte.appel("POST", "$BASE/seance/$id/nom", corps.toByteArray())
        if (a.status != 200) throw refus(a)
        return LecturesSite.etiquette(a.body) ?: (propre to categorie)
    }

    /**
     * L'état de la montre (batterie, en charge, dernière synchronisation, micrologiciel, nom) : le site garde le
     * dernier. Lève hors ligne ou si le site refuse ([EnvoiEtatMontre] réessaie plus tard).
     */
    suspend fun etat(e: EtatSiteMontre) {
        val a = porte.appel("POST", "$BASE/etat", e.json().toByteArray())
        if (a.status != 200) throw refus(a)
    }

    /** Efface une séance du site (son FIT compris, côté site). */
    suspend fun efface(id: String) {
        if (!ID.matches(id)) throw SiteException(400, "Identifiant de séance illisible.")
        val a = porte.appel("DELETE", "$BASE/seance/$id", null)
        if (a.status != 200) throw refus(a)
    }

    /** Efface toute la santé gardée sur le site ; la confirmation exacte est exigée par le site. */
    suspend fun effaceTout() {
        val a = porte.appel("POST", "$BASE/effacer-tout", """{"confirmer":true}""".toByteArray())
        if (a.status != 200) throw refus(a)
    }

    /**
     * « Tous mes passages » : les tracés des séances du même [sport] (clé d'activité) des [jours] derniers jours
     * (1 à 3 650), `GET passages?sport=&jours=` ; 200 tracés au plus, 300 points au plus chacun.
     */
    suspend fun passages(sport: String, jours: Int): List<List<work.igor.commun.explorer.PointGeo>> {
        if (!work.igor.commun.sport.OptionsCarteSport.SPORT.matches(sport)) throw SiteException(400, "Sport illisible.")
        return lis("$BASE/passages?sport=$sport&jours=${jours.coerceIn(1, 3650)}", work.igor.commun.sport.LecturesSport::passages)
    }

    private suspend fun <T> lis(chemin: String, lecteur: (String) -> T?): T {
        val a = porte.appel("GET", chemin, null)
        if (a.status != 200) throw refus(a)
        return lecteur(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    companion object {
        const val BASE = "/site/app/montre"
        /** Un identifiant qui peut entrer dans une adresse (règle du site) : minuscules, chiffres, « - » et « _ », 80 au plus. */
        val ID = Regex("^[a-z0-9_-]{1,80}$")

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

        /**
         * Les mots fermés des erreurs que le site renvoie vraiment sous `/site/app/` (app-router.ts, app-montre.ts) :
         * seul un de ceux-là dit que le refus vient du site. Tout autre corps, même un JSON avec « error »
         * (`{"error":"Payload Too Large"}` d'un relais), vient d'un intermédiaire.
         */
        val MOTS_DU_SITE = setOf(
            "requête refusée", "bad request", "too large", "introuvable", "not found", "too soon", "not allowed",
            "refused", "no role", "clock", "replayed", "non réglé", "carnet plein",
        )

        /** Le mot d'erreur du site, seulement s'il est l'un de [MOTS_DU_SITE]. */
        fun motDuSite(corps: String): String? = mot(corps)?.takeIf { it in MOTS_DU_SITE }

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

    /**
     * Un fichier de la montre gardé tel quel (Sorte.Brut), avec son type FIT (0 à 255) : mêmes règles que [fit]. Sans
     * type, plus gros que [BRUT_MAX] ou sans en-tête FIT ([enteteFit]) — le site le refuserait —, il ne part pas.
     */
    fun brut(id: String, typeFit: Int?, octets: ByteArray): Pair<ElementMontre, ByteArray>? = when {
        !ClientMontre.ID.matches(id) || typeFit == null || typeFit !in 0..255 || octets.size > BRUT_MAX || !enteteFit(octets) -> null
        else -> ElementMontre(id, Sorte.Brut, "PUT", "${ClientMontre.BASE}/brut/$id?type=$typeFit") to octets
    }

    const val BRUT_MAX = 4 * 1024 * 1024

    /** L'en-tête d'un fichier FIT : 14 octets au moins, « .FIT » aux octets 8 à 11. */
    fun enteteFit(o: ByteArray): Boolean = o.size >= 14 && String(o, 8, 4, Charsets.US_ASCII) == ".FIT"
}
