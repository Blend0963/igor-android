package work.igor.explorer.ecrans.carte

/**
 * La carte vue par les écrans, qui retient les couches de trop :
 * - en mode Sport, celles de la ville ([Couche.deLaVille] ; croquis 148, demande du 19 décembre : « sur la carte sport
 *   ne mettez pas les POI normaux, que les POI spéciaux sport ») ;
 * - quand le téléphone sert d'écran à l'autoradio, tout ce qui n'est pas de la route ([Couche.deLaRoute] ; demande du
 *   24 décembre) : ni transports, ni recherche, ni souvenirs, ni sentiers choisis dans Explorer.
 * Les lieux du fond, eux, s'éteignent par LiaisonCarte. Au retour, le dernier état de chaque couche est rendu tel quel.
 */
class CarteSportive(internal val vraie: Carte) : Carte by vraie {
    private var sport = false
    private var deporte = false
    private val points = mutableMapOf<Couche, List<PointCarte>>()
    private val lignes = mutableMapOf<Couche, List<LigneCarte>>()
    private val zones = mutableMapOf<Couche, ZoneCarte?>()

    val enSport: Boolean get() = sport

    private fun retenue(c: Couche) = (sport && c.deLaVille) || (deporte && !c.deLaRoute)

    /** Ville → Sport : la ville s'efface ; Sport → Ville : elle revient comme on l'a laissée. */
    fun sport(oui: Boolean) = change { sport = oui }

    /** L'écran de l'autoradio : la route seule ; en le quittant, Explorer revient comme on l'a laissé. */
    fun deporte(oui: Boolean) = change { deporte = oui }

    /** Ne redessine que les couches dont le sort change. */
    private fun change(regle: () -> Unit) {
        val avant = Couche.entries.filter(::retenue).toSet()
        regle()
        for (c in Couche.entries) {
            val cache = retenue(c)
            if (cache == (c in avant)) continue
            points[c]?.let { vraie.points(c, if (cache) emptyList() else it) }
            lignes[c]?.let { vraie.lignes(c, if (cache) emptyList() else it) }
            if (c in zones) vraie.zone(c, if (cache) null else zones[c])
        }
    }

    override fun points(couche: Couche, points: List<PointCarte>) {
        this.points[couche] = points
        if (!retenue(couche)) vraie.points(couche, points)
    }

    override fun lignes(couche: Couche, lignes: List<LigneCarte>) {
        this.lignes[couche] = lignes
        if (!retenue(couche)) vraie.lignes(couche, lignes)
    }

    override fun zone(couche: Couche, zone: ZoneCarte?) {
        zones[couche] = zone
        if (!retenue(couche)) vraie.zone(couche, zone)
    }
}
