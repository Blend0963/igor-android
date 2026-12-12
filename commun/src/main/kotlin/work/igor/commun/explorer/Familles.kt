package work.igor.commun.explorer

/**
 * Les familles de lieux (carte du site : GPS_PLACE_FAM, gps-places.js), chacune avec une couleur de la palette
 * d'Igor (croquis 59, image 4 : ambre pour manger, vert pour se soigner, bleu pour rouler…) : pas les couleurs du site,
 * qui n'étaient pas celles d'Igor.
 */
enum class Famille(val cle: String, val nom: String, val couleur: String) {
    MANGER("manger", "Manger et boire", PaletteExplorer.AMBRE),
    COURSES("courses", "Commerces", PaletteExplorer.CYAN),
    SANTE("sante", "Santé", PaletteExplorer.VERT),
    VOITURE("voiture", "Voiture", PaletteExplorer.BLEU),
    TRANSPORT("transport", "Transports", PaletteExplorer.CYAN),
    TOURISME("tourisme", "Tourisme et culture", PaletteExplorer.VIOLET),
    NATURE("nature", "Nature et loisirs", PaletteExplorer.VERT),
    HEBERGEMENT("hebergement", "Hébergement", PaletteExplorer.VIOLET),
    SERVICES("services", "Services publics", PaletteExplorer.CYAN);

    companion object {
        fun de(cle: String?): Famille? = entries.firstOrNull { it.cle == cle }
    }
}

/** Ce qu'un lieu est pour l'œil : sa famille, son pictogramme, son genre dit en français. */
data class Genre(val famille: Famille, val picto: String, val nom: String)

object Genres {
    /** Le genre d'un lieu, par sa sous-classe puis sa classe ; inconnu : « services », l'épingle. */
    fun de(sousClasse: String, classe: String = ""): Genre {
        // La pompe à essence n'est pas dans la table du site (ses stations y sont dessinées à part) : de la voiture.
        if (sousClasse == "fuel" || (sousClasse.isEmpty() && classe == "fuel")) return Genre(Famille.VOITURE, "gas-station", "Station-service")
        val g = GenresLieux.DE[sousClasse] ?: GenresLieux.DE[classe]
        val famille = Famille.de(g?.first) ?: Famille.SERVICES
        val nom = GenresLieux.NOMS[sousClasse] ?: GenresLieux.NOMS[classe] ?: if (g != null) famille.nom else ""
        return Genre(famille, g?.second ?: "map-marker", nom)
    }

    fun de(l: Lieu): Genre = de(l.sousClasse, l.classe)

    /** Les sous-classes d'une famille (pour places/near ?s=…). */
    fun sousClasses(f: Famille): List<String> = GenresLieux.DE.filterValues { it.first == f.cle }.keys.toList()
}

/**
 * Les douze tuiles « Autour de vous » (croquis 59, image 4) : un toucher montre les lieux de ces sous-classes dans la zone
 * regardée (ZoneRecherche, depuis le 12 décembre). [calque] : la tuile allume aussi un calque (Randos : les sentiers).
 */
enum class Categorie(
    val nom: String, val picto: String, val couleur: String, val sousClasses: List<String>, val calque: Calque? = null,
    /** Les genres des services d'igor-geo (car_pois chez TomTom, car_nearby chez OpenStreetMap) ; vide : ces services ne savent pas. */
    val sortes: List<String> = emptyList(),
) {
    RESTAURANTS("Restaurants", "silverware-fork-knife", PaletteExplorer.AMBRE, listOf("restaurant", "fast_food", "food_court"), sortes = listOf("restaurant")),
    CAFES("Cafés", "coffee", PaletteExplorer.AMBRE, listOf("cafe", "bar", "pub", "biergarten"), sortes = listOf("cafe")),
    CARBURANT("Carburant", "gas-station", PaletteExplorer.BLEU, listOf("fuel"), sortes = listOf("fuel")),
    RECHARGE("Recharge", "ev-station", PaletteExplorer.BLEU, listOf("charging_station"), sortes = listOf("charging")),
    PARKINGS("Parkings", "parking", PaletteExplorer.BLEU, listOf("parking"), sortes = listOf("parking")),
    PHARMACIES("Pharmacies", "pill", PaletteExplorer.VERT, listOf("pharmacy", "chemist"), sortes = listOf("pharmacy")),
    COURSES("Courses", "cart", PaletteExplorer.CYAN, listOf("supermarket", "convenience", "grocery", "greengrocer", "bakery"), sortes = listOf("supermarket", "bakery")),
    TOILETTES("Toilettes", "human-male-female", PaletteExplorer.CYAN, listOf("toilets"), sortes = listOf("toilets")),
    HOTELS("Hôtels", "bed", PaletteExplorer.VIOLET, listOf("hotel", "hostel", "guest_house", "motel", "lodging", "apartment", "chalet"), sortes = listOf("hotel")),
    POINTS_DE_VUE("Points de vue", "binoculars", PaletteExplorer.VIOLET, listOf("viewpoint")),
    TRANSPORTS("Transports", "subway-variant", PaletteExplorer.CYAN, listOf("station", "halt", "subway", "tram_stop", "bus_station", "railway", "ferry_terminal"), sortes = listOf("station")),
    RANDOS("Randos", "hiking", PaletteExplorer.VERT,
        listOf("viewpoint", "drinking_water", "water_point", "spring", "shelter", "alpine_hut", "wilderness_hut", "camp_site", "campsite", "picnic_site", "information"),
        calque = Calque.SENTIERS);

    companion object {
        /** Sans caméra connue, le premier rayon (m) ; combien de lieux demander à places/near. */
        const val RAYON_M = 2000
        const val NOMBRE = 60
    }
}

/** Les puces de filtre d'« Autour de moi » (gps-around-me.js : AR_FILTERS). */
enum class FiltreAutour(val nom: String, val familles: List<Famille>?, val sousClasses: List<String>?) {
    TOUT("Tout", null, null),
    MANGER("Manger", listOf(Famille.MANGER), null),
    A_VOIR("À voir", listOf(Famille.TOURISME, Famille.NATURE), null),
    TRANSPORTS("Transports", listOf(Famille.TRANSPORT), null),
    COMMERCES("Commerces", listOf(Famille.COURSES), null),
    DISTRIBUTEURS("Distributeurs", null, listOf("atm", "bank", "post", "post_office")),
    SANTE("Santé", listOf(Famille.SANTE, Famille.SERVICES), null),
    RANDO("Rando", null, listOf("viewpoint", "drinking_water", "water_point", "spring", "shelter", "alpine_hut", "wilderness_hut", "camp_site", "picnic_site", "toilets", "information"));

    /** Les sous-classes demandées à places/near, ou null pour tout. */
    fun sousClassesDemandees(): List<String>? = sousClasses ?: familles?.flatMap(Genres::sousClasses)
}
