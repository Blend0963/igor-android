package work.igor.commun.explorer

import java.net.URLEncoder
import java.time.LocalDateTime

/** Une puce de la fiche (croquis 59, image 3) : [couleur] null = puce neutre. */
data class Puce(val texte: String, val picto: String? = null, val couleur: String? = null)

/** Un lien de la fiche (Wikipédia, Uber, Citymapper…) : ouvert par l'application. */
data class LienFiche(val nom: String, val picto: String, val url: String)

/** Ce qu'on demande à `place/wiki` pour un lieu : son étiquette `wikipedia`, son identifiant `wikidata`, son nom, sa ville. */
data class DemandeWiki(val wikipedia: String?, val wikidata: String?, val nom: String?, val ville: String?)

/** Ce que la fiche d'un lieu montre, tout en texte : l'écran ne calcule rien. */
data class VueFiche(
    val nom: String,
    val genre: Genre,
    /** « Bistrot · 12 rue Voltaire » : le genre et l'adresse. */
    val sousTitre: String,
    val distance: String?,
    val temps: String?,
    val puces: List<Puce>,
    val telephone: String?,
    val site: String?,
    val liens: List<LienFiche>,
    /** Ce que la feuille de partage d'Android envoie. */
    val partage: String,
    val resumeWeb: String?,
    val sources: List<Source>,
)

/** La fiche d'un lieu : ce qui se lit (places/info, place/more), dit comme sur le site (placeVignette). */
object Fiches {
    private val CUISINES = mapOf(
        "french" to "Française", "italian" to "Italienne", "pizza" to "Pizza", "burger" to "Burgers", "japanese" to "Japonaise",
        "sushi" to "Sushis", "chinese" to "Chinoise", "indian" to "Indienne", "kebab" to "Kebab", "asian" to "Asiatique",
        "thai" to "Thaïe", "vietnamese" to "Vietnamienne", "lebanese" to "Libanaise", "mexican" to "Mexicaine", "crepe" to "Crêpes",
        "regional" to "Régionale", "seafood" to "Fruits de mer", "steak_house" to "Grillades", "sandwich" to "Sandwichs",
        "coffee_shop" to "Café", "vegetarian" to "Végétarienne", "vegan" to "Végane", "bistro" to "Bistrot", "brasserie" to "Brasserie",
        "ice_cream" to "Glaces", "chicken" to "Poulet", "korean" to "Coréenne", "greek" to "Grecque", "spanish" to "Espagnole",
        "moroccan" to "Marocaine", "african" to "Africaine", "tea" to "Thé", "bagel" to "Bagels", "breakfast" to "Petit-déjeuner",
    )

    fun adresse(infos: Map<String, String>): String {
        val rue = listOfNotNull(infos["addr:housenumber"], infos["addr:street"]).joinToString(" ")
        return listOf(rue, infos["addr:city"].orEmpty()).filter { it.isNotBlank() }.joinToString(", ")
            .ifEmpty { infos[ADRESSE].orEmpty() }
    }

    /** L'adresse toute faite d'un résultat de recherche ou d'un lieu gardé, quand le lieu n'a pas d'« addr:* ». */
    const val ADRESSE = "address"

    fun telephone(l: Lieu, f: FicheLieu?): String? =
        (l.infos["phone"] ?: l.infos["contact:phone"] ?: f?.telephone)?.trim()?.takeIf { it.isNotEmpty() }

    /** Le numéro pour « tel: » : chiffres et « + » seulement. */
    fun numero(t: String): String = t.replace(Regex("[^+\\d]"), "").take(20)

    fun site(l: Lieu, f: FicheLieu?): String? = (l.infos["website"] ?: l.infos["contact:website"] ?: f?.site)?.trim()?.takeIf { it.isNotEmpty() }?.let(::https)

    /** Un site sans « http » : en https ; autre chose qu'http(s) (javascript:, intent:…) : refusé. */
    fun https(u: String): String? {
        val t = u.trim()
        if (Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(t)) return t.takeIf { !it.contains(' ') }
        if (t.contains(':') || t.contains(' ') || t.isEmpty()) return null
        return "https://$t"
    }

    /** Les mots-clés : la cuisine (en français), la marque, la catégorie de Foursquare. */
    fun motsCles(l: Lieu, f: FicheLieu?): List<String> {
        val cuisine = l.infos["cuisine"].orEmpty().split(';', ',').map { it.trim() }.filter { it.isNotEmpty() }
            .map { CUISINES[it] ?: it.replace('_', ' ').replaceFirstChar(Char::uppercase) }
        val marque = l.infos["brand"]?.takeIf { it.isNotBlank() && !it.equals(l.nom, ignoreCase = true) }
        return (cuisine + listOfNotNull(marque, f?.categorie)).distinct().take(4)
    }

    /**
     * L'ancien lien de Wikipédia, fait sur le téléphone : l'article que nomme l'étiquette (dans sa langue), sinon une
     * recherche. Il sert pendant qu'igor-geo cherche l'article en français, et quand rien n'est venu ([lienWiki]).
     */
    fun wikipedia(l: Lieu): String {
        val m = Regex("^([a-z-]{2,12}):(.+)$", RegexOption.IGNORE_CASE).matchEntire(l.infos["wikipedia"].orEmpty())
        if (m != null) return "https://${m.groupValues[1].lowercase()}.m.wikipedia.org/wiki/" + enc(m.groupValues[2].replace(' ', '_')).replace("+", "_")
        val q = listOf(l.nom, l.infos["addr:city"].orEmpty()).filter { it.isNotBlank() }.joinToString(" ")
        return "https://fr.m.wikipedia.org/w/index.php?search=" + enc(q)
    }

    /** Ce qu'on demande à igor-geo (`place/wiki`) pour ce lieu ; null : ni étiquette ni nom, rien à demander. */
    fun demandeWiki(l: Lieu): DemandeWiki? {
        fun mot(k: String) = l.infos[k]?.trim()?.takeIf { it.isNotEmpty() }
        val d = DemandeWiki(mot("wikipedia"), mot("wikidata"), l.nom.trim().takeIf { it.isNotEmpty() }, mot("addr:city"))
        return d.takeIf { it.wikipedia != null || it.wikidata != null || it.nom != null }
    }

    /** « Wikipédia », ou la langue de l'article quand il n'existe pas en français (comme la carte du site, gpsWikiLabel). */
    fun libelleWiki(p: PageWiki?): String = when {
        p == null || !p.repli -> "Wikipédia"
        p.lang == "en" -> "Wikipédia (en anglais)"
        else -> "Wikipédia (pas en français)"
    }

    /** Le lien de la fiche : l'article reçu d'igor-geo ([page]) ; sans lui (recherche en cours, rien trouvé, site ancien), l'ancien lien. */
    fun lienWiki(l: Lieu, page: PageWiki?) = LienFiche(libelleWiki(page), PICTO_WIKI, page?.url ?: wikipedia(l))

    /** Le picto du lien de Wikipédia : c'est à lui qu'on le reconnaît, son nom change avec la langue. */
    const val PICTO_WIKI = "wikipedia"

    fun uber(p: PointGeo, nom: String) =
        "https://m.uber.com/ul/?action=setPickup&pickup=my_location&dropoff%5Blatitude%5D=${p.lat}&dropoff%5Blongitude%5D=${p.lon}&dropoff%5Bnickname%5D=" + enc(nom)

    fun citymapper(p: PointGeo, nom: String) = "https://citymapper.com/directions?endcoord=${p.lat}%2C${p.lon}&endname=" + enc(nom)

    fun osm(p: PointGeo) = "https://www.openstreetmap.org/?mlat=${p.lat}&mlon=${p.lon}#map=18/${p.lat}/${p.lon}"

    /**
     * La fiche à montrer. [ici] : votre position (null : ni distance ni temps) ; [maintenant] : pour les horaires ;
     * [wiki] : l'article de Wikipédia trouvé par igor-geo (null : pas encore, ou rien).
     */
    fun vue(l: Lieu, f: FicheLieu?, ici: PointGeo?, maintenant: LocalDateTime, wiki: PageWiki? = null): VueFiche {
        val genre = Genres.de(l)
        val nom = l.nom.ifBlank { genre.nom.ifBlank { "Lieu" } }.take(60)
        val adresse = adresse(l.infos)
        val dist = ici?.let { Distance.metres(it, l.position) }
        val puces = mutableListOf<Puce>()
        val ouverture = Horaires.maintenant(l.infos["opening_hours"] ?: f?.horaires, maintenant)
        when {
            ouverture != null -> puces += Puce(ouverture.texte, "clock-outline", if (ouverture.ouvert) PaletteExplorer.BON else PaletteExplorer.SOURD)
            f?.ouvert == true -> puces += Puce("Ouvert", "clock-outline", PaletteExplorer.BON)
            f?.ouvert == false -> puces += Puce("Fermé", "clock-outline", PaletteExplorer.SOURD)
        }
        f?.note?.let { puces += Puce(note(it), "star", null) }
        f?.prix?.let { puces += Puce(it) }
        motsCles(l, f).forEach { puces += Puce(it) }
        val liens = listOf(
            lienWiki(l, wiki),
            LienFiche("Uber", "taxi", uber(l.position, nom)),
            LienFiche("Citymapper", "bus-multiple", citymapper(l.position, nom)),
        )
        return VueFiche(
            nom = nom, genre = genre,
            sousTitre = listOf(genre.nom, adresse).filter { it.isNotBlank() }.joinToString(" · "),
            distance = dist?.let(Formats::distance), temps = dist?.let { Distance.temps(it, ModeDeplacement.A_PIED) },
            puces = puces, telephone = telephone(l, f), site = site(l, f), liens = liens,
            partage = listOf(nom + if (genre.nom.isNotBlank()) " · ${genre.nom}" else "", adresse, osm(l.position)).filter { it.isNotBlank() }.joinToString("\n"),
            resumeWeb = f?.resume, sources = f?.sources.orEmpty().take(3),
        )
    }

    /** La note de Foursquare, sur 10 : « 8,8/10 ». */
    fun note(n: Double): String = "%.1f".format(java.util.Locale.FRANCE, n).removeSuffix(",0") + "/10"

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
