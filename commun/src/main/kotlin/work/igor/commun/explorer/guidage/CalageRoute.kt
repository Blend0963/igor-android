package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.PointGeo

/**
 * Une route de la carte autour de la position (lue dans les tuiles affichées) : [id] la reconnaît d'un relevé à
 * l'autre, [ligne] son tracé, [sens] vrai pour un sens unique (dans l'ordre de la ligne).
 */
data class RouteProche(val id: String, val ligne: List<PointGeo>, val sens: Boolean = false)

/** Ce que le calage garde d'un relevé au suivant : la route retenue, celle qui la conteste et depuis combien de relevés. */
data class EtatCalage(val route: String? = null, val rivale: String? = null, val fois: Int = 0, val cap: Double? = null)

/**
 * La position à montrer : [point] et [cap] calés sur [route] (ou bruts si [cale] est faux). [ligne] : la route retenue
 * autour du point, orientée dans le sens de la marche, pour que le repère avance le long d'elle (Glisseur). [sorte] :
 * ce qu'en a fait la garde de la voiture ([GardeVoiture] : tenue à l'arrêt, jetée si impossible) ; PRISE hors d'elle.
 */
data class Calage(
    val point: PointGeo, val cap: Double?, val route: String?, val cale: Boolean, val etat: EtatCalage,
    val ligne: List<PointGeo>? = null, val sorte: SorteGarde = SorteGarde.PRISE,
)

/**
 * Le calage de la position sur la route la plus plausible (conception GPS du 10 décembre 2026, § 3), sans Android :
 * - en guidage, sur l'itinéraire si l'écart est sous la marge et le cap concorde (moins de 45°, dans son sens) ;
 * - sinon sur les routes autour (40 m au plus), cap compatible (moins de 60°, dans les deux sens sauf sens unique) ;
 * - on reste sur la route actuelle tant qu'elle est plausible : une autre ne la remplace que plus proche d'au moins
 *   8 m pendant 3 relevés de suite ; l'actuelle à plus de 25 m ou à contre-cap est quittée tout de suite ;
 * - seulement en voiture au-dessus de 2 m/s : à pied, à vélo, à l'arrêt, la position brute.
 */
object CalageRoute {
    const val ITINERAIRE = "itineraire"
    const val VITESSE_MIN = 2.0
    const val RAYON_M = 40.0
    const val PLUS_PROCHE_M = 8.0
    const val RELEVES = 3
    const val TROP_LOIN_M = 25.0
    const val CAP_ROUTE = 60.0
    const val CAP_ITINERAIRE = 45.0
    /** Une route qui épouse l'itinéraire (à 2 m près) : c'est l'itinéraire. */
    private const val MEME_TRACE_M = 2.0

    /** Les classes de route (tuiles Mapbox Streets, « class ») où roule une voiture. */
    val CLASSES_VOITURE = setOf(
        "motorway", "motorway_link", "trunk", "trunk_link", "primary", "primary_link", "secondary", "secondary_link",
        "tertiary", "tertiary_link", "street", "street_limited", "service",
    )

    fun pourLaVoiture(classe: String?): Boolean = classe != null && classe in CLASSES_VOITURE

    /**
     * Le filtre de la lecture des routes dans la carte : seulement les classes de la voiture, triées par le moteur
     * avant de passer à l'application (les chemins, trottoirs et pistes d'une ville en 3D ne sont plus convertis).
     */
    val FILTRE_VOITURE_JSON: String =
        """["match",["get","class"],[${CLASSES_VOITURE.sorted().joinToString(",") { "\"$it\"" }}],true,false]"""

    private class Candidat(val id: String, val sur: SurLigne, val sens: Boolean, val ligne: List<PointGeo>) {
        val d get() = sur.distance
    }

    /**
     * Cale le relevé [r]. [itineraire] : la trace du guidage en cours (null sans guidage), [marge] l'écart admis
     * (Geodesie.confiance, 25 à 120 m) ; [routes] : les routes autour ; [avant] : l'état rendu au relevé précédent.
     */
    fun cale(
        r: Releve,
        itineraire: List<PointGeo>? = null,
        marge: Double = TROP_LOIN_M,
        routes: List<RouteProche> = emptyList(),
        avant: EtatCalage = EtatCalage(),
        enVoiture: Boolean = true,
    ): Calage {
        fun brut(e: EtatCalage) = Calage(r.point, r.cap, null, false, e)
        if (!enVoiture || r.vitesse <= VITESSE_MIN) return brut(avant.copy(rivale = null, fois = 0))
        val cap = r.cap ?: avant.cap

        val candidats = mutableListOf<Candidat>()
        if (itineraire != null && itineraire.size >= 2) {
            // Une route prise deux fois (un aller-retour) : le passage du sens où l'on roule, pas la voie d'en face.
            Geodesie.passages(r.point, itineraire, cap = cap).minByOrNull { it.distance }?.let { s ->
                if (s.distance <= marge && (cap == null || Geodesie.ecart(cap, s.cap) < CAP_ITINERAIRE)) candidats += Candidat(ITINERAIRE, s, true, autour(itineraire, s))
            }
        }
        // Une route coupée en morceaux (tuiles) : son morceau le plus proche.
        for ((id, morceaux) in routes.filter { it.ligne.size >= 2 && it.id != ITINERAIRE }.groupBy { it.id }) {
            val proches = morceaux.mapNotNull { m -> Geodesie.surLigne(r.point, m.ligne)?.let { Triple(it, m.sens, m.ligne) } }
                .filter { (s, sens) -> s.distance <= RAYON_M && (cap == null || ecartCap(cap, s.cap, sens) < CAP_ROUTE) }
            proches.minByOrNull { it.first.distance }?.let { (s, sens, l) -> candidats += Candidat(id, s, sens, l) }
        }
        if (candidats.isEmpty()) return brut(EtatCalage(cap = avant.cap))

        val itin = candidats.firstOrNull { it.id == ITINERAIRE }
        val actuelle = candidats.firstOrNull { it.id == avant.route && it.d <= TROP_LOIN_M }
        val plusProche = candidats.minBy { it.d }
        var rivale: String? = null
        var fois = 0
        val retenue = when {
            actuelle == null -> if (itin != null && itin.d <= plusProche.d + PLUS_PROCHE_M) itin else plusProche
            // Revenu sur une route qui épouse l'itinéraire : c'est l'itinéraire.
            actuelle !== itin && itin != null && itin.d <= actuelle.d + MEME_TRACE_M -> itin
            else -> {
                val autre = candidats.filter { it !== actuelle && it.d <= actuelle.d - PLUS_PROCHE_M }.minByOrNull { it.d }
                if (autre == null) actuelle
                else {
                    fois = if (autre.id == avant.rivale) avant.fois + 1 else 1
                    rivale = autre.id
                    if (fois >= RELEVES) { rivale = null; fois = 0; autre } else actuelle
                }
            }
        }
        val capAffiche = capSur(retenue, cap)
        // Dans le sens de la marche : à rebours de la ligne si le cap montré est l'inverse du sien.
        val ligne = if (Geodesie.ecart(capAffiche, retenue.sur.cap) > 90) retenue.ligne.asReversed() else retenue.ligne
        return Calage(retenue.sur.point, capAffiche, retenue.id, true, EtatCalage(retenue.id, rivale, fois, capAffiche), ligne)
    }

    /** Le morceau de l'itinéraire autour de [s] : 100 m en arrière, 400 m devant (le repère n'en voit pas plus en une seconde). */
    private fun autour(itineraire: List<PointGeo>, s: SurLigne): List<PointGeo> {
        val cu = Geodesie.cumuls(itineraire)
        val a = cu[s.segment - 1] + Geodesie.distance(itineraire[s.segment - 1], s.point)
        return Geodesie.morceau(itineraire, cu, maxOf(0.0, a - 100.0), minOf(cu.last(), a + 400.0)).takeIf { it.size >= 2 } ?: itineraire
    }

    /** L'écart entre le cap suivi et celui d'une route : dans son sens seul pour un sens unique, sinon dans les deux. */
    private fun ecartCap(cap: Double, route: Double, sens: Boolean): Double =
        if (sens) Geodesie.ecart(cap, route) else minOf(Geodesie.ecart(cap, route), Geodesie.ecart(cap, route + 180))

    /** Le cap de la route retenue, dans le sens où l'on roule. */
    private fun capSur(c: Candidat, cap: Double?): Double {
        val s = c.sur.cap
        if (c.sens || cap == null) return s
        return if (Geodesie.ecart(cap, s) <= 90) s else (s + 180) % 360
    }
}
