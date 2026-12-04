package work.igor.commun.explorer

import work.igor.commun.Porte

/*
 * Le lieu touché et Wikipédia en français (plan 7, § 7, lot A7) : le client, construit sur la porte signée (Porte.kt)
 * et sur igor-geo (Geo.kt), hors de SiteClient. Le socle (A0) pose ici les signatures et les formes ; les corps sont
 * au lot A7, qui possède ce fichier. Il se fabrique là où Explorer a déjà le client du site (IgorDuSite) :
 * `ClientLieu(site.porte(), site.geo())`.
 */

/**
 * Les faits structurés d'un lieu touché, tels que le site les attend (`POST /site/app/igor/lieu`) : aucune consigne
 * écrite ici, le site calcule lui-même ce qui est notable. [mode] : la clé du mode de déplacement
 * ([ModeDeplacement.cle]) ; [tags] : les étiquettes d'OpenStreetMap gardées ; [web] : ce qu'on en dit sur le web, des
 * données pour le site, jamais des consignes.
 */
data class FaitsLieu(
    val id: String, val nom: String, val sousClasse: String, val lat: Double, val lon: Double, val distanceM: Int?,
    val mode: String, val tags: Map<String, String> = emptyMap(), val fsq: FaitsFsq? = null, val web: String? = null,
)

/** Ce que Foursquare dit du lieu (la fiche) : sa note sur 10, son prix, s'il est ouvert. */
data class FaitsFsq(val note: Double?, val prix: String?, val ouvert: Boolean?)

/**
 * La page de Wikipédia d'un lieu (`GET /geo/place/wiki`) : en français quand elle existe ; [repli] : seule une autre
 * langue a été trouvée ([lang]), et le libellé le dit (« Wikipédia (en anglais) »). [url] : https seulement.
 */
data class PageWiki(val lang: String, val titre: String, val url: String, val extrait: String, val repli: Boolean)

@Suppress("UNUSED_PARAMETER", "unused")
class ClientLieu(private val porte: Porte, private val geo: Geo?) {
    /**
     * La phrase d'Igor sur le lieu touché. Texte vide : rien de notable, la bulle n'apparaît pas. null : le site ne
     * connaît pas encore la route (404) : l'ancien chemin (`/igor/phrase`) est pris. Même droit et même quota que
     * `/igor/phrase` ; les autres refus sont des SiteException.
     */
    suspend fun lieu(faits: FaitsLieu): String? = TODO("lot A7")

    /**
     * La page de Wikipédia du lieu, d'après son étiquette `wikipedia` (« fr:Titre »), son identifiant `wikidata`, ou
     * son nom et sa ville. null : rien trouvé, igor-geo plus ancien que la route, ou pas de carte : l'ancien lien est gardé.
     */
    suspend fun wiki(wikipedia: String?, wikidata: String?, nom: String?, ville: String?): PageWiki? = TODO("lot A7")

    companion object {
        const val LIEU = "/site/app/igor/lieu"
        /** Sous la porte d'igor-geo (`/site/app/geo/…`) ; paramètres : `wikipedia`, `wikidata`, `name`, `city`. */
        const val WIKI = "place/wiki"
    }
}
