package work.igor.commun.explorer

import java.util.Locale

/**
 * Les lieux de Mapbox (le jeu « poi » de l'import « basemap » du style Standard), lus comme ceux d'Igor : la carte du
 * site fait de même (cards/src/map/gps-places.js : MBX_MAKI, MBX_CLASS ; gps-layers-igor-warnings.js : placeAt).
 * Le nom Maki de leur icône donne le genre d'Igor (sous-classe d'OpenMapTiles), sinon leur classe, sinon leur groupe.
 */
object PoisMapbox {
    /** Nom Maki → sous-classe d'Igor (MBX_MAKI du site, plus « fuel »). */
    val MAKI: Map<String, String> = mapOf(
        "restaurant" to "restaurant", "restaurant-pizza" to "restaurant", "restaurant-noodle" to "restaurant",
        "restaurant-seafood" to "restaurant", "fast-food" to "fast_food", "cafe" to "cafe", "bar" to "bar", "beer" to "pub",
        "ice-cream" to "ice_cream", "bakery" to "bakery", "confectionery" to "confectionery", "grocery" to "supermarket",
        "shop" to "shop", "clothing-store" to "clothes", "shoe" to "shoes", "alcohol-shop" to "alcohol_shop",
        "florist" to "florist", "hairdresser" to "hairdresser", "laundry" to "laundry", "music" to "music",
        "bicycle" to "bicycle", "pharmacy" to "pharmacy", "hospital" to "hospital", "doctor" to "doctors", "dentist" to "dentist",
        "veterinary" to "veterinary", "parking" to "parking", "parking-garage" to "parking", "car" to "car",
        "car-repair" to "car_repair", "car-rental" to "car_rental", "charging-station" to "charging_station", "rail" to "station",
        "rail-metro" to "subway", "rail-light" to "tram_stop", "bus" to "bus_station", "airport" to "airport",
        "ferry" to "ferry_terminal", "bicycle-share" to "bicycle_rental", "attraction" to "attraction",
        "landmark" to "attraction", "monument" to "monument", "museum" to "museum", "art-gallery" to "art_gallery",
        "castle" to "castle", "theatre" to "theatre", "cinema" to "cinema", "zoo" to "zoo", "aquarium" to "aquarium",
        "amusement-park" to "theme_park", "information" to "information", "viewpoint" to "viewpoint", "park" to "park",
        "garden" to "garden", "campsite" to "campsite", "picnic-site" to "picnic_site", "playground" to "playground",
        "swimming" to "swimming_pool", "golf" to "golf", "stadium" to "stadium", "fitness-centre" to "sports_centre",
        "beach" to "beach", "dog-park" to "dog_park", "lodging" to "hotel", "bank" to "bank", "post" to "post",
        "police" to "police", "fire-station" to "fire_station", "town-hall" to "town_hall", "library" to "library",
        "school" to "school", "college" to "college", "place-of-worship" to "place_of_worship",
        "religious-christian" to "place_of_worship", "religious-jewish" to "place_of_worship",
        "religious-muslim" to "place_of_worship", "cemetery" to "cemetery", "toilet" to "toilets",
        "drinking-water" to "drinking_water", "recycling" to "recycling", "fuel" to "fuel",
    )

    /** Classe (ou groupe) de Mapbox → sous-classe d'Igor (MBX_CLASS du site). */
    val CLASSES: Map<String, String> = mapOf(
        "food_and_drink" to "restaurant", "food_and_drink_stores" to "supermarket", "store_like" to "shop", "lodging" to "hotel",
        "medical" to "clinic", "park_like" to "park", "education" to "school", "religion" to "place_of_worship",
        "sport_and_leisure" to "sports_centre", "arts_and_entertainment" to "attraction", "historic" to "monument",
        "landmark" to "attraction", "visitor_amenities" to "information", "commercial_services" to "shop",
        "public_facilities" to "town_hall",
    )

    /**
     * Le lieu touché sur la carte : null si sa position est hors du monde. [id] : l'identifiant de Mapbox s'il en a un
     * (sinon la position, au cent-millième). Le nom est gardé tel quel (80 caractères au plus) ; vide, la fiche dira le genre.
     */
    fun lieu(nom: String?, maki: String?, classe: String?, groupe: String?, position: PointGeo, id: String?): Lieu? {
        if (position.lat.isNaN() || position.lon.isNaN() || position.lat !in -90.0..90.0 || position.lon !in -180.0..180.0) return null
        val sorte = MAKI[maki.orEmpty()] ?: CLASSES[classe.orEmpty()] ?: CLASSES[groupe.orEmpty()] ?: ""
        val genre = CLASSES[classe.orEmpty()] ?: CLASSES[groupe.orEmpty()] ?: sorte
        val ident = id?.trim()?.takeIf { it.isNotEmpty() }?.take(64)
            ?: "%.5f,%.5f".format(Locale.ROOT, position.lat, position.lon)
        return Lieu("mbx:$ident", position, genre, sorte, nom.orEmpty().trim().take(80), 3)
    }

    /**
     * Un lieu lu dans les tuiles de Mapbox (« poi_label » de mapbox-streets-v8), comme le site les lit pour « Autour de
     * moi » (aroundMbxPlaces) : son nom français d'abord, son genre par son icône puis sa classe ; sans nom ou sans
     * genre connu, rien.
     */
    fun deSource(nomFr: String?, nom: String?, maki: String?, classe: String?, position: PointGeo): Lieu? {
        val n = nomFr?.trim()?.takeIf { it.isNotEmpty() } ?: nom?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val sorte = MAKI[maki.orEmpty()] ?: CLASSES[classe.orEmpty()] ?: return null
        return lieu(n, maki, classe, null, position, null)?.copy(classe = sorte, sousClasse = sorte)
    }
}
