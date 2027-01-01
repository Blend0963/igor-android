package work.igor.voiture.ecrans.route

/** Le faux de la porte geo : des réponses posées, les demandes notées. Aucun réseau. */
class FauxChercheur(
    private val lieux: List<LieuTrouve> = emptyList(),
    private val stations: PrixStations = PrixStations(emptyList(), null),
    private val refus: String? = null,
    private val pendant: () -> Unit = {},
    private val leLong: List<work.igor.commun.explorer.LieuLeLong> = emptyList(),
) : ChercheurLieux {
    val demandes = mutableListOf<String>()

    override suspend fun lieux(texte: String): ReponseGeo<List<LieuTrouve>> {
        demandes += texte
        pendant()
        return if (refus != null) ReponseGeo.Refus(refus) else ReponseGeo.Ok(lieux)
    }

    override suspend fun stations(carburant: Carburant): ReponseGeo<PrixStations> {
        demandes += carburant.code
        pendant()
        return if (refus != null) ReponseGeo.Refus(refus) else ReponseGeo.Ok(stations)
    }

    override suspend fun leLong(genres: List<String>): ReponseGeo<List<work.igor.commun.explorer.LieuLeLong>> {
        demandes += "le long " + genres.joinToString(" ")
        return if (refus != null) ReponseGeo.Refus(refus) else ReponseGeo.Ok(leLong)
    }
}
