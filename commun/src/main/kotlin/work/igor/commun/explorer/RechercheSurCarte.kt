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

    /** La feuille de la recherche repliée : cette part de la hauteur de l'écran, au plus (quand la feuille est en bas). */
    const val PART_REPLIEE = 0.36
    /** La feuille d'un écran large (dp), et l'air entre elle et ce que l'on montre. */
    private const val FEUILLE_LARGE_DP = 560
    private const val AIR_DP = 16
    private const val BARRE_DU_BAS_DP = 78
    /** Le bas de la barre de recherche (14 + 56 dp), un peu d'air, et la hauteur d'une épingle : elle dépasse au-dessus de son lieu. */
    private const val BAS_RECHERCHE_DP = 70
    private const val EPINGLE_DP = 34
    private const val HAUT_DP = BAS_RECHERCHE_DP + 26 + EPINGLE_DP
    private const val BOUTONS_DP = 74
    /** La largeur de carte qu'il faut garder à droite d'une feuille posée à gauche pour y montrer quelque chose. */
    private const val LARGEUR_UTILE_DP = 200

    /**
     * La feuille est-elle à côté de ce que l'on montre (à gauche, sur l'autoradio : 853 et 1024 dp), ou dessus, en bas
     * (un téléphone) ? Entre 601 et 849 dp (pliant, tablette étroite, téléphone couché) l'écran est « large », mais
     * une feuille de 560 dp à gauche ne laisserait presque rien : on montre au-dessus d'elle, comme sur un téléphone.
     */
    fun feuilleACote(largeur: Int): Boolean = largeur - FEUILLE_LARGE_DP - AIR_DP - BOUTONS_DP >= LARGEUR_UTILE_DP

    /**
     * La place que l'interface prend autour de la carte de [largeur] × [hauteur] dp : la barre de recherche en haut, les
     * boutons à droite, la barre du bas, et la feuille (en bas, ou à gauche : [feuilleACote]). [feuilleDp] : la hauteur
     * réelle de la feuille quand elle est connue ; sinon elle est estimée (sa part de l'écran : elle n'est pas encore
     * là quand la carte part).
     *
     * Le côté de la feuille n'est jamais rogné (rien ne doit finir dessous) : quand la place manque, c'est le haut qui
     * cède — la hauteur de l'épingle, puis l'air sous la barre de recherche, puis la barre elle-même. Les marges
     * rendues sont [MargesCadre.tenues] : le cadrage les prend telles quelles.
     */
    fun marges(largeur: Int, hauteur: Int, dessous: Dessous, feuilleDp: Int? = null): MargesCadre {
        if (feuilleACote(largeur)) return MargesCadre(haut = 32 + EPINGLE_DP, droite = BOUTONS_DP, bas = BARRE_DU_BAS_DP + AIR_DP, gauche = FEUILLE_LARGE_DP + AIR_DP, tenues = true)
        val feuille = BARRE_DU_BAS_DP + (feuilleDp ?: (hauteur * dessous.part).toInt())
        var bas = feuille + AIR_DP
        val haut = when {
            hauteur - bas - HAUT_DP >= 3 * EPINGLE_DP -> HAUT_DP
            hauteur - bas - (BAS_RECHERCHE_DP + EPINGLE_DP) >= 2 * EPINGLE_DP -> BAS_RECHERCHE_DP + EPINGLE_DP
            hauteur - bas - BAS_RECHERCHE_DP >= PLACE_MIN_DP -> BAS_RECHERCHE_DP
            // Presque rien entre la barre de recherche et la feuille : juste au-dessus de la feuille.
            else -> { bas = feuille; maxOf(0, hauteur - feuille - 2 * PRES_DP) }
        }
        return MargesCadre(haut = haut, droite = BOUTONS_DP, bas = bas, gauche = 24, tenues = true)
    }
    private const val PLACE_MIN_DP = 40
    private const val PRES_DP = 8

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
