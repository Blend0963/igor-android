package work.igor.commun.explorer

import work.igor.commun.EntityState

/** Comment Igor doit répondre : une phrase en texte, ou un objet JSON (« Demander à Igor » sur la carte). */
enum class FormatPhrase(val cle: String) { TEXTE("texte"), JSON("json") }

/**
 * Ce qu'Explorer demande à Igor : une phrase, jamais un tour d'Igor avec ses outils (POST /site/app/igor/phrase).
 * [question] : les mots de l'utilisateur, et rien d'autre (null quand il n'a rien tapé : la phrase sur un lieu,
 * « Igor prépare » ; une consigne fixe de l'application pour le repli court, InviteIgor.CONSIGNE_REPLI) ; [contexte] : tout le reste, dont ce qui vient du web (fiches, noms de lieux, avis), que le site
 * traite comme des données.
 */
data class DemandePhrase(val question: String?, val contexte: String, val format: FormatPhrase = FormatPhrase.TEXTE) {
    companion object {
        /** Ce que le site accepte (/site/app/igor/phrase) : on reste dessous. */
        const val QUESTION_MAX = 500
        const val CONTEXTE_MAX = 4000
        /**
         * La consigne de vouvoiement, en tête de chaque invite (décision de l'utilisateur : des réponses arrivaient en
         * « tu ») : ce qu'Igor dit est toujours en français et au « vous », même si la personne le tutoie.
         */
        const val VOUVOIEMENT = "Réponds toujours en français et vouvoie toujours la personne à qui tu parles (« vous », jamais « tu »), même si elle te tutoie.\n"
        /** Le site est plus ancien que la route des phrases : rien n'est demandé autrement, on le dit sans insister. */
        const val SITE_ANCIEN = "Mettez Igor à jour pour avoir l'avis d'Igor sur la carte."
    }
}

/**
 * Ce qu'Explorer demande au site en dehors d'igor-geo : une phrase d'Igor (sans outils) et les états de la maison
 * (zone.home, zones, présence).
 */
interface IgorPourExplorer {
    /** La phrase d'Igor ; null : le site ne connaît pas encore la route (trop ancien), rien d'autre n'est essayé. */
    suspend fun phrase(d: DemandePhrase): String?
    /**
     * La phrase d'Igor sur un lieu touché, d'après des faits (POST /site/app/igor/lieu) : texte vide, Igor n'a rien à
     * dire ; null : le site ne connaît pas encore cette route, l'ancien chemin ([phrase]) sert alors.
     */
    suspend fun lieu(f: FaitsLieu): String? = null
    /** Vrai sur l'autoradio (rôle voiture) : le repli court y est coupé à 120 caractères, comme `/igor/lieu`. */
    val court: Boolean get() = false
    /** L'article de Wikipédia d'un lieu, en français d'abord (GET /site/app/geo/place/wiki) ; null : l'ancien lien reste. */
    suspend fun wiki(d: DemandeWiki): PageWiki? = null
    /** Les états de Home Assistant que le rôle de l'appareil lit (GET /site/app/states). */
    suspend fun etats(): List<EntityState>
    /** La voix d'Igor pour une phrase du guidage (le MP3, ou pourquoi il n'y en a pas) ; sans elle : comme un site trop ancien. */
    suspend fun voix(texte: String): work.igor.commun.explorer.guidage.Synthese =
        work.igor.commun.explorer.guidage.Synthese.Refus(work.igor.commun.explorer.guidage.RefusVoix.SITE_ANCIEN)
    /** Le meilleur passage déjà fait sur ce tracé (POST /site/app/montre/fantome, Igor Sport) ; null : aucun. */
    suspend fun fantome(trace: List<PointGeo>): work.igor.commun.montre.FantomeSport? = null
    /** Ce que le cœur sait du sport (collection, territoire, casier, Body Battery, agenda, ciel) près de [ici] ; null : rien. */
    suspend fun sport(ici: PointGeo?): DonneesSport? = null
    /** Le Training Effect aérobie de la séance de montre commencée après [depuisMs] (moins 10 min), si elle est arrivée. */
    suspend fun effetEntrainement(depuisMs: Long): Double? = null
    /** Mes séances pour la carte Igor Sport « façon jeu » (croquis 156) ; null : rien (pas appairé, panne). */
    suspend fun seancesCarte(): List<SeanceCarte>? = null
    /** Les courses des tuiles déjà faites (croquis 156) ; null : rien. */
    suspend fun coursesFaites(): CoursesFaites? = null
    /** L'application Igor Sport (croquis 149) : séances, casier, collection ; null sans site (captures, essais). */
    val appliSport: work.igor.commun.sport.SportPourAppli? get() = null
}

/**
 * L'article de Wikipédia d'un lieu ou d'un sentier, pour les fiches : null sans Igor (pas appairé, les captures), sans
 * rien à demander, ou quand rien n'est venu (l'ancien lien reste alors). Ne lève jamais, sauf l'annulation.
 */
suspend fun IgorPourExplorer?.pageWiki(d: DemandeWiki?): PageWiki? {
    if (this == null || d == null) return null
    return try { wiki(d) } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (_: Exception) { null }
}

/** Branché par l'application (module téléphone) au démarrage, comme [SourceGeo]. */
object SourceIgor {
    @Volatile var ouvre: (() -> IgorPourExplorer?)? = null

    val igor: IgorPourExplorer? get() = ouvre?.invoke()

    /**
     * « Igor prépare » (une randonnée) : la phrase demandée à Igor. null : rien de branché (les captures, les essais) ;
     * l'appareil est relu à chaque demande, et une erreur dit d'appairer s'il ne l'est pas.
     */
    val phrase: (suspend (DemandePhrase) -> String?)?
        get() = if (ouvre == null) null else { d ->
            (igor ?: throw work.igor.commun.SiteException(0, "Ouvrez d'abord Igor pour appairer ce téléphone.")).phrase(d)
        }
}

/**
 * Le client du site, vu d'Explorer : la route des phrases, celle du lieu touché et celle de la voix seulement, jamais
 * celle des questions à Igor (ask).
 */
class IgorDuSite(private val site: work.igor.commun.SiteClient, override val court: Boolean = false) : IgorPourExplorer {
    private val lieux by lazy { ClientLieu(site.porte(), site.geo()) }
    override suspend fun lieu(f: FaitsLieu): String? = lieux.lieu(f)
    override suspend fun wiki(d: DemandeWiki): PageWiki? = lieux.wiki(d.wikipedia, d.wikidata, d.nom, d.ville)
    override suspend fun phrase(d: DemandePhrase): String? = site.phrase(d.question, d.contexte, d.format)
    override suspend fun etats(): List<EntityState> = site.states()
    override suspend fun voix(texte: String) = site.tts(texte)
    override val appliSport: work.igor.commun.sport.SportPourAppli by lazy { work.igor.commun.sport.SportDuSite(site.porte()) }
    override suspend fun fantome(trace: List<PointGeo>) = work.igor.commun.montre.ClientSport(site.porte()).fantome(trace)
    override suspend fun seancesCarte(): List<SeanceCarte> = work.igor.commun.montre.ClientSport(site.porte()).seancesCarte()
    override suspend fun coursesFaites(): CoursesFaites = work.igor.commun.montre.ClientSport(site.porte()).coursesFaites()
    override suspend fun effetEntrainement(depuisMs: Long): Double? =
        work.igor.commun.montre.ClientMontre(site.porte()).seances(null, 5).seances
            .firstOrNull { it.debut >= depuisMs - 10 * 60_000L }?.teAerobie
    override suspend fun sport(ici: PointGeo?): DonneesSport {
        val porte = site.porte()
        val s = work.igor.commun.montre.ClientSport(porte)
        val m = work.igor.commun.montre.ClientMontre(porte)
        val zone = java.time.ZoneId.systemDefault()
        val auj = java.time.LocalDate.now(zone)
        suspend fun <T> ou(f: suspend () -> T): T? =
            try { f() } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (_: Exception) { null }
        return DonneesSport(
            collection = ou { s.collection() },
            territoire = ou { s.territoire() },
            casier = ou { s.casier() } ?: emptyList(),
            // La Body Battery du jour, telle que la montre l'a mesurée (dernier relevé) ; jamais estimée.
            energie = ou { m.resume(auj, auj) }?.jours?.lastOrNull { it.date == auj.toString() }?.energieFin,
            occupe = ou { work.igor.commun.coeur.ClientAgenda(porte).evenements(auj, auj) }
                ?.let { AgendaSport.occupe(it, System.currentTimeMillis(), zone) } ?: emptyList(),
            heures = ou { m.meteo(ici?.lat, ici?.lon) }?.heures ?: emptyList(),
        )
    }
}
