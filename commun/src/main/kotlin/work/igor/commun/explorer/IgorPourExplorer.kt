package work.igor.commun.explorer

import work.igor.commun.EntityState

/**
 * Ce qu'Explorer demande au site en dehors d'igor-geo : parler à Igor (POST /site/app/igor/ask, comme la phrase
 * d'Igor du site passe par /site/api/igor/ask) et lire les états de la maison (zone.home, zones, présence).
 */
interface IgorPourExplorer {
    /** Une question à Igor ; sa réponse en texte. */
    suspend fun demande(texte: String): String
    /** Les états de Home Assistant que le rôle de l'appareil lit (GET /site/app/states). */
    suspend fun etats(): List<EntityState>
}

/** Branché par l'application (module téléphone) au démarrage, comme [SourceGeo]. */
object SourceIgor {
    @Volatile var ouvre: (() -> IgorPourExplorer?)? = null

    val igor: IgorPourExplorer? get() = ouvre?.invoke()

    /**
     * « Igor prépare » (une randonnée) : la question à Igor. null : rien de branché (les captures, les essais) ;
     * l'appareil est relu à chaque question, et une erreur dit d'appairer s'il ne l'est pas.
     */
    val demande: (suspend (String) -> String)?
        get() = if (ouvre == null) null else { q ->
            (igor ?: throw work.igor.commun.SiteException(0, "Ouvrez d'abord Igor pour appairer ce téléphone.")).demande(q)
        }
}

/** Le client du site, vu d'Explorer. */
class IgorDuSite(private val site: work.igor.commun.SiteClient) : IgorPourExplorer {
    override suspend fun demande(texte: String): String = site.ask(texte.take(6000)).text
    override suspend fun etats(): List<EntityState> = site.states()
}
