package work.igor.telephone.voiture

import work.igor.commun.EntityState
import work.igor.commun.explorer.Maisons
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.DestinationTrame
import work.igor.voiture.EtatVoiture
import work.igor.voiture.guidage.Favori
import work.igor.voiture.trajet.GuidageReprise
import work.igor.voiture.trajet.PasReprise
import work.igor.voiture.trajet.Reprise

/*
 * Ce que la route de l'autoradio donne à la reprise du trajet ([work.igor.voiture.trajet.SuiviReprise]) et ce
 * qu'elle en fait (conception du 6 décembre 2026, atelier `architecture/2026-12-06-reprise-trajet.md`). Pur : essayé
 * sans Android (RepriseAutoradioTest) ; RouteAutoradio le branche.
 */
internal object RepriseAutoradio {
    /** Une position du GPS plus vieille ne dit plus où est la voiture. */
    const val POSITION_FRAICHE_MS = 10_000L
    /** La zone de la maison est relue au site au plus toutes les 30 min (elle ne bouge pas). */
    const val MAISON_MS = 30 * 60_000L
    /** Tant que la dernière lecture a échoué ou n'a pas donné la maison : on redemande après une minute. */
    const val MAISON_ESSAI_MS = 60_000L

    /** Faut-il relire la maison au site ? [essaiA] : le dernier essai (0 : aucun) ; [donnee] : cet essai l'a donnée. */
    fun relireMaison(maintenant: Long, essaiA: Long, donnee: Boolean): Boolean =
        maintenant < essaiA || maintenant - essaiA >= (if (donnee) MAISON_MS else MAISON_ESSAI_MS)

    /**
     * La maison après une lecture ([etats] ; null : ratée) : celle que le site donne, sinon la dernière connue. Une réponse
     * sans `zone.home` (droit retiré, réponse partielle) n'efface rien : seul l'oubli de l'appareil le fait.
     */
    fun maisonGardee(connue: PointGeo?, etats: List<EntityState>?): PointGeo? = etats?.let(::maison) ?: connue

    /** Le centre de la zone `zone.home` dans les états du site ; null : pas de maison. */
    fun maison(etats: List<EntityState>): PointGeo? = Maisons.lis(etats).maison?.centre

    /** Le bouton « Maison » de l'autoradio : la zone de la maison (sinon grisé ; retour du 20 décembre 2026). */
    fun favoriMaison(p: PointGeo?): Favori? = p?.let { Favori("Maison", it.lat, it.lon) }

    /** La maison gardée sur l'autoradio (« lat|lon »), pour servir hors ligne. */
    fun ecritMaison(p: PointGeo?): String? = p?.let { "${it.lat}|${it.lon}" }

    fun litMaison(s: String?): PointGeo? {
        val m = s?.split("|")?.takeIf { it.size == 2 } ?: return null
        val lat = m[0].toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
        val lon = m[1].toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
        return PointGeo(lat, lon)
    }

    /** La position de la voiture, si elle est fraîche (n'importe quelle source). */
    fun position(e: EtatVoiture, maintenant: Long): PointGeo? =
        e.position?.takeIf { maintenant - it.a in 0..POSITION_FRAICHE_MS }?.let { PointGeo(it.lat, it.lon) }

    /** Le guidage du moment : la destination en cours (téléphone ou autoradio), et l'arrivée annoncée. */
    fun guidage(destination: DestinationTrame?, arrivee: Boolean): GuidageReprise =
        GuidageReprise(destination != null, destination?.nom, destination?.let { PointGeo(it.lat, it.lon) }, arrivee)

    /** La phrase à dire une fois quand la question apparaît ; null : rien (muet, pendant un appel, rien de neuf). */
    fun phrase(p: PasReprise?, voix: ModeVoix, appel: Boolean): String? {
        val q = p?.question?.takeIf { p.direQuestion } ?: return null
        if (voix == ModeVoix.MUET || appel) return null
        return Reprise.titre(q)
    }
}
