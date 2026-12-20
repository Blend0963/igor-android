package work.igor.explorer.ecrans.etat

/**
 * Les sessions de guidage du processus, une par application : Explorer (la ville, qui guide la voiture) et Igor Sport.
 * Avant (retour du 20 décembre 2026) il n'y en avait qu'une : Igor Sport resté ouvert, Explorer rouvert par la voiture
 * reprenait son état (mode Sport, sans trajet) ; Igor Sport ouvert pendant un guidage arrêtait celui d'Explorer, GPS
 * compris. Désormais chacun a sa place, et seul un nouvel état de la même place termine l'ancienne session. Pur.
 */
class PlacesGuidage<S : Any>(private val finie: (S) -> Boolean, private val termine: (S) -> Unit) {
    enum class Place { EXPLORER, SPORT }

    private val places = HashMap<Place, S>()

    /** La session en cours à cette place, ou null. */
    fun en(place: Place): S? = places[place]?.takeIf { !finie(it) }

    /** La session de cette place si elle est la [meme] ; sinon l'ancienne se termine et [cree] la remplace. */
    fun pour(place: Place, meme: (S) -> Boolean, cree: () -> S): S {
        places[place]?.let { s ->
            if (!finie(s) && meme(s)) return s
            if (!finie(s)) termine(s)
        }
        return cree().also { places[place] = it }
    }
}
