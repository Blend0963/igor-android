package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.text.Normalizer
import java.util.Locale

/**
 * Un genre de lieu cherché (12 décembre, demande de l'utilisateur) : une tuile « Autour de vous » ou un mot tapé
 * (« pharmacie », « boulangerie »). [sousClasses] : les sous-classes d'Igor (places/near, les tuiles de Mapbox) ;
 * [sortes] : les genres que connaît car_pois (TomTom) dans igor-geo.
 */
data class GenreCherche(val nom: String, val sousClasses: List<String>, val sortes: List<String>, val categorie: Categorie? = null) {
    fun contient(l: Lieu): Boolean = l.sousClasse in sousClasses || l.classe in sousClasses
}

/**
 * Chercher un genre de lieu dans la zone que l'on regarde, pas autour de soi (12 décembre) : « si je vais à l'autre bout
 * du monde et que je tape pharmacie, je veux voir les pharmacies qui sont là où je regarde ». Tout est pur ici ; le
 * moteur (MoteurChercher) interroge les sources et pose le résultat.
 *
 * - Le rayon part de la zone affichée (ZoneVisible.rayonM : du centre de l'écran au coin le plus loin), borné à
 *   [RAYON_MIN] (une zone trop petite, trop zoomé) et [RAYON_MAX] (le plus que car_pois accepte, 20 km).
 * - Trop peu de résultats : la recherche s'élargit autour du centre de l'écran, par paliers ([paliers]).
 * - Les résultats sont triés par distance au centre de l'écran, ou à l'utilisateur s'il est dans la zone ([reference]).
 * - La carte se cadre ensuite sur eux, si elle ne les montre pas déjà tous ([aCadrer]).
 */
object ZoneRecherche {
    const val RAYON_MIN = 1_000
    const val RAYON_MAX = 20_000
    const val FACTEUR = 3.0
    const val MAX_PALIERS = 4
    /** Moins que ça : on élargit. */
    const val ASSEZ = 5
    /** Rien, ni dans la zone, ni en élargissant. */
    const val RIEN = "Rien trouvé dans cette zone, ni autour."
    /** Au plus, dans la liste et sur la carte. */
    const val NOMBRE = 60
    /** Deux résultats de même nom à moins de 60 m, ou de même genre à moins de 15 m : un seul lieu. */
    private const val MEME_NOM_M = 60.0
    private const val MEME_LIEU_M = 15.0

    /** Les rayons successifs (m) : celui de la vue (borné), puis ×3 jusqu'à 20 km ; quatre au plus. */
    fun paliers(rayonVueM: Double): List<Int> {
        val r0 = rayonVueM.takeIf { it.isFinite() }?.coerceIn(RAYON_MIN.toDouble(), RAYON_MAX.toDouble()) ?: RAYON_MIN.toDouble()
        val out = mutableListOf<Int>()
        var r = r0
        while (out.size < MAX_PALIERS) {
            val k = r.coerceAtMost(RAYON_MAX.toDouble()).toInt()
            if (out.lastOrNull() == k) break
            out += k
            r *= FACTEUR
        }
        return out
    }

    /** D'où l'on mesure (le tri, les distances de la liste) : l'utilisateur s'il est dans la zone regardée, sinon le centre. */
    fun reference(centre: PointGeo, position: PointGeo?, vue: Vue?): PointGeo =
        if (position != null && (vue == null || vue.contient(position))) position else centre

    fun trie(lieux: List<Lieu>, depuis: PointGeo): List<Lieu> = lieux.sortedBy { Distance.metres(depuis, it.position) }

    /**
     * Les lieux de toutes les sources, du genre cherché, sans doublon : la première source qui donne un lieu le garde
     * (l'ordre des sources est celui de la richesse de leurs fiches), complétée du nom d'une autre si elle n'en a pas.
     */
    fun reunis(sources: List<List<Lieu>>, genre: GenreCherche): List<Lieu> {
        val out = mutableListOf<Lieu>()
        for (l in sources.flatten()) {
            if (!genre.contient(l)) continue
            val n = norme(l.nom)
            val i = out.indexOfFirst { o ->
                val d = Distance.metres(o.position, l.position)
                d < MEME_LIEU_M || (n.isNotEmpty() && norme(o.nom) == n && d < MEME_NOM_M)
            }
            if (i < 0) out += l
            else if (out[i].nom.isBlank() && l.nom.isNotBlank()) out[i] = out[i].copy(nom = l.nom)
        }
        return out
    }

    /**
     * Les points sur lesquels cadrer la carte : null si la zone regardée les montre déjà tous (la carte ne bouge pas) ;
     * sinon les [max] plus proches et le centre regardé (on garde ses repères). La carte dézoome ainsi au besoin.
     */
    fun aCadrer(lieux: List<Lieu>, centre: PointGeo, vue: Vue?, max: Int = 20): List<PointGeo>? {
        if (lieux.isEmpty()) return null
        val pts = lieux.take(max).map { it.position }
        if (vue != null && pts.all { vue.contient(it) }) return null
        return pts + centre
    }

    /** Comme ci-dessus, avec la zone vraiment vue (le trapèze d'une carte penchée, ZoneVisible.coins), pas sa boîte. */
    fun aCadrer(lieux: List<Lieu>, centre: PointGeo, zone: List<PointGeo>?, max: Int = 20): List<PointGeo>? {
        if (lieux.isEmpty()) return null
        val pts = lieux.take(max).map { it.position }
        if (zone != null && pts.all { ZoneVisible.contient(zone, it) }) return null
        return pts + centre
    }

    /** La boîte d'un palier de [rayonM] mètres autour de [centre], pour igor-geo : « sud,ouest,nord,est ». */
    fun boite(centre: PointGeo, rayonM: Int): String {
        val dLat = rayonM / 111_320.0
        val dLon = rayonM / (111_320.0 * Math.cos(Math.toRadians(centre.lat)).coerceAtLeast(0.05))
        return "%.5f,%.5f,%.5f,%.5f".format(java.util.Locale.ROOT, centre.lat - dLat, centre.lon - dLon, centre.lat + dLat, centre.lon + dLon)
    }

    /**
     * Les sortes que comprend places/box d'igor-geo (la liste fermée SORTES de geo/igor_geo/areas/lieux_boite.py, 0.84.0,
     * recopiée ici) : on n'envoie qu'elles (une sorte inconnue serait ignorée, aucune connue serait refusée en 400), et
     * 40 au plus (ce que la route garde).
     */
    val SORTES_BOITE: Set<String> = setOf(
        "aerodrome", "airport", "alcohol", "alcohol_shop", "alpine_hut", "apartment", "aquarium",
        "archaeological_site", "art_gallery", "arts_centre", "artwork", "atm", "attraction", "bakery", "bank", "bar",
        "beach", "beauty", "beer", "bicycle", "bicycle_rental", "biergarten", "books", "bus", "bus_station",
        "bus_stop", "butcher", "cafe", "camp_site", "campsite", "car", "car_parts", "car_rental", "car_repair",
        "car_wash", "caravan_site", "castle", "cemetery", "chalet", "charging_station", "chemist", "cinema",
        "clinic", "clothes", "clothing_store", "college", "confectionery", "convenience", "dentist",
        "department_store", "doctor", "doctors", "dog_park", "drinking_water", "dry_cleaning", "fast_food",
        "ferry_terminal", "fire_station", "florist", "food_court", "fuel", "gallery", "garden", "garden_centre",
        "golf", "golf_course", "grave_yard", "greengrocer", "grocery", "guest_house", "hairdresser", "halt",
        "hospital", "hostel", "hotel", "ice_cream", "information", "kindergarten", "laundry", "library", "lodging",
        "mall", "marketplace", "memorial", "monument", "motel", "museum", "music", "nature_reserve", "park",
        "parking", "pastry", "peak", "pharmacy", "picnic_site", "pitch", "place_of_worship", "playground", "police",
        "post", "post_office", "pub", "railway", "recycling", "restaurant", "ruins", "school", "shelter", "shoes",
        "sports_centre", "spring", "stadium", "station", "subway", "supermarket", "swimming", "swimming_pool",
        "theatre", "theme_park", "toilets", "town_hall", "townhall", "tram_stop", "tyres", "university",
        "veterinary", "viewpoint", "water_park", "water_point", "wilderness_hut", "wine", "zoo"
    )
    const val SORTES_BOITE_MAX = 40

    /** Les sous-classes du genre que places/box comprend ; vide : la route n'est pas demandée pour ce genre. */
    fun sortesBoite(g: GenreCherche): List<String> = g.sousClasses.filter { it in SORTES_BOITE }.distinct().take(SORTES_BOITE_MAX)

    /** La réponse de places/box (même forme de lieu que places/near) ; null si elle n'est pas « ok ». */
    fun lieuxDeBoite(e: kotlinx.serialization.json.JsonElement): List<Lieu>? {
        val o = e as? JsonObject ?: return null
        if (texte(o["ok"]) != "true") return null
        return Lecture.lieuxProches(o)
    }

    /** places/near (ou places/status) dit que la bibliothèque d'igor-geo est vide : une liste vide n'y veut rien dire. */
    fun bibliothequeVide(e: kotlinx.serialization.json.JsonElement): Boolean = texte((e as? JsonObject)?.get("library")) == "empty"

    /** Les genres que l'on reconnaît à un mot tapé (pour les essais : leurs sortes sont celles d'igor-geo). */
    internal val genresTapes: Collection<GenreCherche> get() = MOTS.values.toSet()

    // --- le mot tapé ---

    private val ARTICLES = setOf("un", "une", "des", "la", "le", "les", "l", "du", "de", "d")

    /** Le mot normalisé (sans accents ni article, au singulier) → le genre cherché. */
    private val MOTS: Map<String, GenreCherche> by lazy {
        val m = LinkedHashMap<String, GenreCherche>()
        fun cat(c: Categorie, vararg mots: String) { val g = deCategorie(c); mots.forEach { m[it] = g } }
        fun genre(nom: String, sous: List<String>, sortes: List<String>, vararg mots: String) { val g = GenreCherche(nom, sous, sortes); mots.forEach { m[it] = g } }
        cat(Categorie.PHARMACIES, "pharmacie")
        cat(Categorie.RESTAURANTS, "restaurant", "resto")
        cat(Categorie.CAFES, "cafe", "bar", "pub")
        cat(Categorie.CARBURANT, "carburant", "essence", "station service", "station essence", "station carburant", "pompe essence")
        cat(Categorie.RECHARGE, "borne", "borne recharge", "recharge", "borne electrique")
        cat(Categorie.PARKINGS, "parking")
        cat(Categorie.TOILETTES, "toilette", "wc")
        cat(Categorie.HOTELS, "hotel")
        cat(Categorie.POINTS_DE_VUE, "point vue", "belvedere", "panorama")
        genre("Boulangeries", listOf("bakery"), listOf("bakery"), "boulangerie", "patisserie")
        genre("Supermarchés", listOf("supermarket", "convenience", "grocery"), listOf("supermarket"), "supermarche", "epicerie", "superette", "course")
        genre("Gares", listOf("station", "halt"), listOf("station"), "gare")
        genre("Distributeurs", listOf("atm", "bank"), listOf("atm"), "distributeur", "dab", "distributeur billet", "banque")
        genre("Bureaux de poste", listOf("post_office", "post"), listOf("post"), "poste", "bureau poste")
        genre("Hôpitaux", listOf("hospital"), listOf("hospital"), "hopital", "hopitaux", "urgence")
        genre("Médecins", listOf("doctors", "clinic"), emptyList(), "medecin", "docteur")
        genre("Musées", listOf("museum"), listOf("museum"), "musee")
        genre("Cinémas", listOf("cinema"), listOf("cinema"), "cinema")
        genre("Campings", listOf("camp_site", "campsite", "caravan_site"), listOf("camping"), "camping")
        genre("Garages", listOf("car_repair"), listOf("car_repair"), "garage")
        genre("Boucheries", listOf("butcher"), emptyList(), "boucherie")
        genre("Fleuristes", listOf("florist"), emptyList(), "fleuriste")
        genre("Coiffeurs", listOf("hairdresser"), emptyList(), "coiffeur")
        m
    }

    /**
     * Le texte tapé n'est-il qu'un genre de lieu (« pharmacie », « des boulangeries », « station-service ») ? Alors on
     * cherche dans la zone regardée ; un nom précis (« pharmacie du Centre », une adresse) garde la recherche par nom.
     */
    fun genreDuMot(texte: String): GenreCherche? {
        val mots = norme(texte).split(' ').filter { it.isNotEmpty() }
        val sans = mots.dropWhile { it in ARTICLES }.filter { it !in setOf("de", "d", "a") }
        if (sans.isEmpty() || sans.size > 3) return null
        return MOTS[sans.joinToString(" ") { singulier(it) }] ?: MOTS[sans.joinToString(" ")]
    }

    fun deCategorie(c: Categorie): GenreCherche = GenreCherche(c.nom, c.sousClasses, c.sortes, c)

    private fun singulier(m: String): String = if (m.length > 3 && (m.endsWith("s") || m.endsWith("x"))) m.dropLast(1) else m

    fun norme(s: String): String = Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^a-z0-9]+"), " ").trim()

    // --- les services d'igor-geo ---

    /** Le genre d'igor-geo (car_pois) → la sous-classe d'Igor (l'épingle, le filtre). */
    val SOUS_CLASSE_DE_SORTE: Map<String, String> = mapOf(
        "fuel" to "fuel", "charging" to "charging_station", "parking" to "parking", "toilets" to "toilets", "pharmacy" to "pharmacy",
        "restaurant" to "restaurant", "cafe" to "cafe", "supermarket" to "supermarket", "bakery" to "bakery", "hotel" to "hotel",
        "station" to "station", "atm" to "atm", "bank" to "bank", "post" to "post_office", "hospital" to "hospital", "museum" to "museum",
        "cinema" to "cinema", "camping" to "camp_site", "car_repair" to "car_repair", "car_wash" to "car_wash", "police" to "police",
        "attraction" to "attraction", "car_rental" to "car_rental", "airport" to "airport", "beach" to "beach", "zoo" to "zoo",
        "theme_park" to "theme_park", "rest" to "rest_area",
    )

    /** Les données de call/car_pois (les lieux de TomTom autour d'un point) : rayon en km, de 0,5 à 20. */
    fun demandePois(centre: PointGeo, rayonM: Int, sortes: List<String>): JsonObject = JsonObject(mapOf(
        "latitude" to JsonPrimitive(centre.lat), "longitude" to JsonPrimitive(centre.lon),
        "radius_km" to JsonPrimitive((rayonM / 1000.0).coerceIn(0.5, 20.0)), "kinds" to JsonPrimitive(sortes.joinToString(",")),
    ))

    /** La réponse de car_pois ; null si le service refuse (pas de clé TomTom, genres tous refusés). */
    fun lieuxDePois(o: JsonObject): List<Lieu>? {
        if (texte(o["ok"]) != "true") return null
        return (o["pois"] as? JsonArray).orEmpty().mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            val p = point(x) ?: return@mapNotNull null
            val sous = SOUS_CLASSE_DE_SORTE[texte(x["kind"]).orEmpty()] ?: return@mapNotNull null
            val nom = texte(x["label"]).orEmpty().ifBlank { texte(x["brand"]).orEmpty() }.trim().take(80)
            Lieu("tt:" + (texte(x["id"]) ?: "%.5f,%.5f".format(Locale.ROOT, p.lat, p.lon)).take(64), p, sous, sous, nom, 3)
        }
    }

    private fun texte(e: kotlinx.serialization.json.JsonElement?): String? = (e as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun point(x: JsonObject): PointGeo? {
        val lat = (x["lat"] as? JsonPrimitive)?.doubleOrNull ?: return null
        val lon = (x["lon"] as? JsonPrimitive)?.doubleOrNull ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return PointGeo(lat, lon)
    }
}
