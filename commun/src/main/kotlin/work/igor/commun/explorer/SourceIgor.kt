package work.igor.commun.explorer

/**
 * Demander quelque chose à Igor depuis Explorer (« Igor prépare » une randonnée) : l'application (module telephone)
 * branche ici la question au site (SiteClient.ask), comme [SourceGeo]. null : pas appairé (ou les captures).
 */
object SourceIgor {
    @Volatile var demande: (suspend (String) -> String)? = null
}
