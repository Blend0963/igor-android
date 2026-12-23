package work.igor.commun.explorer

/**
 * Depuis Igor Sport (croquis 148, 19 décembre 2026), la couche raster de Waymarked Trails n'est plus posée : floue de
 * près, elle cachait les sentiers vectoriels d'igor-geo (Couche.SENTIERS), qui restent seuls, nets à tout zoom, avec
 * les pistes de ski (Couche.PISTES). [visible] rend toujours faux ; l'adresse reste pour mémoire.
 *
 * Avant : les sentiers balisés du monde entier par Waymarked Trails (conception GPS du 10 décembre 2026, § 6) : leur couche
 * « hiking » (données OpenStreetMap, mise à jour chaque jour, sans clé), en surimpression raster du zoom 8 au zoom 17,
 * avec ses écussons de balisage. Les tuiles partent du téléphone vers Waymarked Trails, comme celles de Mapbox (ils
 * voient la zone regardée). Le calque vectoriel d'igor-geo reste pour la fiche du sentier au toucher.
 *
 * Avec le thème Randonnée, s'ajoutent les courbes de niveau de Mapbox (« mapbox-terrain-v2 », calque « contour »)
 * à partir du zoom 12 (§ 5). Pur : le moteur de carte (module explorer) lit ces valeurs.
 */
object SentiersWaymarked {
    const val URL = "https://tile.waymarkedtrails.org/hiking/{z}/{x}/{y}.png"
    const val ZOOM_MIN = 8
    const val ZOOM_MAX = 17
    const val TUILE = 256
    const val ATTRIBUTION = "Sentiers et pistes : données © OpenStreetMap"
    const val OPACITE = 0.9

    const val COURBES_SOURCE = "mapbox://mapbox.mapbox-terrain-v2"
    const val COURBES_CALQUE = "contour"
    const val COURBES_ZOOM = 12.0
    /** La version discrète des courbes, en Sport (croquis 178, planche C) : une sur cinq, très pâle, de plus près. */
    const val COURBES_DISCRETES_ZOOM = 13.0
    const val COURBES_DISCRETES_OPACITE = 0.25

    /** Une courbe sur cinq : les rangs 5 et 10 du champ « index » (documentation de Mapbox Terrain v2) ; null : toutes. */
    fun filtreCourbes(discretes: Boolean): String? = if (discretes) """["match",["get","index"],[5,10],true,false]""" else null

    /** La couche raster n'est plus jamais montée (les sentiers sont vectoriels). */
    @Suppress("UNUSED_PARAMETER")
    fun visible(calqueSentiers: Boolean, themeRandonnee: Boolean): Boolean = false

    /** L'attribution d'OpenStreetMap se montre avec les sentiers ou les pistes. */
    fun attribution(calques: Set<Calque>): Boolean = Calque.SENTIERS in calques || Calque.PISTES in calques

    /** Les courbes de niveau : avec le thème Randonnée. */
    fun courbes(themeRandonnee: Boolean): Boolean = themeRandonnee
}

/** Ce que la carte allume pour la randonnée (Carte.randonnee) : la couche de Waymarked Trails, les courbes de niveau, [discretes] en Sport. */
data class VueRandonnee(val sentiers: Boolean, val courbes: Boolean, val discretes: Boolean = false)

/**
 * Les thèmes par usage (Conduite, Ville, Randonnée, Transports), proposés par igor-geo (`themes/defauts`) dans la
 * palette d'Igor. Un thème porte son [ThemeCartePerso.Theme.usage] : la carte en déduit ce qu'elle allume.
 */
object ThemesUsage {
    const val RANDONNEE = "randonnee"

    /** Le thème choisi est-il un thème Randonnée ? (ce qu'un autre lot branche sur le relief automatique) */
    fun randonnee(theme: ThemeCartePerso.Theme?): Boolean = theme?.usage == RANDONNEE

    /**
     * Choisir un thème d'Igor l'enregistre comme une copie à soi (la carte n'applique qu'un thème gardé par igor-geo) :
     * s'il en existe déjà une (même nom, même base, même usage), on la reprend au lieu d'en refaire une.
     */
    fun copieDe(depart: ThemeCartePerso.Theme, miens: List<Pair<String, ThemeCartePerso.Theme>>): String? =
        miens.firstOrNull { (_, t) -> t.nom == depart.nom && t.base == depart.base && t.usage == depart.usage }?.first
}
