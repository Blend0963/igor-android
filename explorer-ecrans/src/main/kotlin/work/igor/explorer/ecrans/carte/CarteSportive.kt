package work.igor.explorer.ecrans.carte

/**
 * La carte vue par les écrans, qui sépare la ville du sport (croquis 148, demande du 19 décembre : « sur la carte sport
 * ne mettez pas les POI normaux, que les POI spéciaux sport ») : en mode Sport, les couches de la ville
 * ([Couche.deLaVille]) sont retenues (les lieux du fond, eux, s'éteignent par LiaisonCarte) ; au retour en Ville, le dernier état de chacune est rendu
 * tel quel. Tout le reste passe à la vraie carte.
 */
class CarteSportive(internal val vraie: Carte) : Carte by vraie {
    private var sport = false
    private val points = mutableMapOf<Couche, List<PointCarte>>()
    private val lignes = mutableMapOf<Couche, List<LigneCarte>>()
    private val zones = mutableMapOf<Couche, ZoneCarte?>()

    val enSport: Boolean get() = sport

    /** Ville → Sport : la ville s'efface ; Sport → Ville : elle revient comme on l'a laissée. */
    fun sport(oui: Boolean) {
        if (oui == sport) return
        sport = oui
        for ((c, l) in points) vraie.points(c, if (oui) emptyList() else l)
        for ((c, l) in lignes) vraie.lignes(c, if (oui) emptyList() else l)
        for ((c, z) in zones) vraie.zone(c, if (oui) null else z)
    }

    override fun points(couche: Couche, points: List<PointCarte>) {
        if (couche.deLaVille) { this.points[couche] = points; if (sport) return }
        vraie.points(couche, points)
    }

    override fun lignes(couche: Couche, lignes: List<LigneCarte>) {
        if (couche.deLaVille) { this.lignes[couche] = lignes; if (sport) return }
        vraie.lignes(couche, lignes)
    }

    override fun zone(couche: Couche, zone: ZoneCarte?) {
        if (couche.deLaVille) { zones[couche] = zone; if (sport) return }
        vraie.zone(couche, zone)
    }

}
