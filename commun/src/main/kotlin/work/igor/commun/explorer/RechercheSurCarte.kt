package work.igor.commun.explorer

/**
 * Ce qu'est un résultat de la recherche, pour savoir de combien s'en approcher : le géocodeur d'igor-geo (car_search)
 * ne donne pas l'emprise du lieu, seulement son type (« geo », « street », « addr », « poi ») et sa ville.
 */
enum class NatureLieu(val cle: String, val zoom: Double) {
    /** Un pays, une région, un département : on voit l'ensemble. */
    PAYS_REGION("region", 6.0),
    /** Une ville : elle et son agglomération. */
    VILLE("ville", 11.5),
    /** Sans type connu (igor-geo plus ancien, lieu gardé) : le quartier. */
    AUTRE("autre", 14.0),
    RUE("rue", 15.0),
    /** Un commerce, un monument : lui et ses voisins. */
    LIEU("lieu", 16.5),
    /** Une adresse : le pâté de maisons. */
    ADRESSE("adresse", 17.0);

    companion object {
        fun deCle(cle: String?): NatureLieu? = entries.firstOrNull { it.cle == cle }

        /** Le type du géocodeur, sa ville et son adresse → la nature. Un « geo » sans ville est plus grand qu'une ville. */
        fun de(type: String?, ville: String?, adresse: String?): NatureLieu = when (type) {
            "geo" -> if (ville.isNullOrBlank()) PAYS_REGION else VILLE
            "street" -> RUE
            "addr" -> ADRESSE
            "poi" -> LIEU
            // OpenStreetMap ne range pas un pays parmi les « geo » : ni ville ni adresse, c'en est un.
            "other" -> if (ville.isNullOrBlank() && adresse.isNullOrBlank()) PAYS_REGION else AUTRE
            else -> AUTRE
        }
    }
}

/**
 * La recherche validée (Entrée) montrée sur la carte, comme toute application de cartes (22 décembre) : un lieu précis
 * (« Orléans », une adresse) → la carte y va, au zoom de sa nature, une épingle dessus, sa fiche ouverte ; un genre de
 * lieu (« boulangerie ») → tous ceux du secteur en épingles, la carte cadrée sur eux. Tout est pur ici ; le moteur
 * (MoteurChercher) interroge igor-geo et déplace la carte.
 */
object RechercheSurCarte {
    sealed interface AMontrer
    /** Le premier résultat sur la carte, au [zoom] de sa nature ; les [autres] restent dans la liste. */
    data class UnLieu(val premier: ResultatRecherche, val zoom: Double, val autres: List<ResultatRecherche>) : AMontrer
    /** Tous les lieux de ce [genre] dans le secteur regardé (ZoneRecherche). */
    data class DesLieux(val genre: GenreCherche) : AMontrer
    /** Rien trouvé : la carte ne bouge pas. */
    data object Rien : AMontrer

    /** Que montrer pour ce [texte] validé ? [resultats] : ceux du géocodeur (null : recherche impossible). */
    fun decide(texte: String, resultats: List<ResultatRecherche>?): AMontrer {
        if (texte.isBlank()) return Rien
        ZoneRecherche.genreDuMot(texte)?.let { return DesLieux(it) }
        val premier = resultats?.firstOrNull() ?: return Rien
        return UnLieu(premier, premier.nature.zoom, resultats.drop(1))
    }

    /** Ce qui couvre le bas de la carte quand on montre : la fiche d'un lieu, ou la liste repliée. */
    enum class Dessous(val part: Double) { FICHE(0.6), LISTE(PART_REPLIEE) }

    /** La feuille de la recherche repliée : cette part de la hauteur de l'écran, au plus (téléphone ; sur un écran large elle est à gauche et ne cache pas la carte). */
    const val PART_REPLIEE = 0.36
    /** Au-delà de cette largeur (dp), l'écran est large (autoradio, tablette) : la feuille tient à gauche. */
    const val LARGE_DP = 600
    private const val FEUILLE_LARGE_DP = 560
    private const val BARRE_DU_BAS_DP = 78
    /** La barre de recherche (14 + 56 dp et un peu d'air), et la hauteur d'une épingle : elle dépasse au-dessus de son lieu. */
    private const val RECHERCHE_DP = 96 + 34
    private const val BOUTONS_DP = 74

    /**
     * La place que l'interface prend autour de la carte de [largeur] × [hauteur] dp : la barre de recherche en haut, les
     * boutons à droite, la barre du bas, et la feuille (en bas sur un téléphone, à gauche sur un écran large). La
     * hauteur de la feuille est estimée (sa part de l'écran) : elle n'est pas encore à l'écran quand la carte part.
     */
    fun marges(largeur: Int, hauteur: Int, dessous: Dessous): MargesCadre =
        if (largeur > LARGE_DP) MargesCadre(haut = 32 + 34, droite = BOUTONS_DP, bas = BARRE_DU_BAS_DP + 16, gauche = FEUILLE_LARGE_DP + 16)
        else MargesCadre(haut = RECHERCHE_DP, droite = BOUTONS_DP, bas = BARRE_DU_BAS_DP + (hauteur * dessous.part).toInt() + 16, gauche = 24)

    /** La caméra qui pose [point] au milieu de la place libre, au [zoom] donné ; [cap] : ce que la carte a en haut (0 : le nord). */
    fun camera(point: PointGeo, zoom: Double, largeur: Int, hauteur: Int, marges: MargesCadre, cap: Double = 0.0): Cadrage.Camera =
        Cadrage.pose(point, zoom, largeur.toDouble(), hauteur.toDouble(), marges, cap)

    /** Un lieu plus loin que cela des autres (en multiples de la distance médiane) n'est pas cadré : il reste dans la liste. */
    private const val ECART_MAX = 4.0
    private const val ECART_MIN_M = 2_000.0

    /**
     * Les lieux sur lesquels cadrer la carte : les [max] plus proches de [reference] (là où l'on regarde), sans ceux
     * qui sont très loin des autres (une boulangerie à 300 km ne fait pas dézoomer sur le pays). Deux lieux : les deux.
     */
    fun aCadrer(lieux: List<PointGeo>, reference: PointGeo, max: Int = 20): List<PointGeo> {
        val tries = lieux.filter(Cadrage::valide).map { it to Distance.metres(reference, it) }.sortedBy { it.second }.take(max)
        if (tries.size <= 2) return tries.map { it.first }
        val mediane = tries[tries.size / 2].second
        val borne = maxOf(mediane * ECART_MAX, ECART_MIN_M)
        return tries.filter { it.second <= borne }.map { it.first }
    }
}
