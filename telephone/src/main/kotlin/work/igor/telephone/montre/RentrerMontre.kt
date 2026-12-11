package work.igor.telephone.montre

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.DeviceMessage
import work.igor.commun.SiteClient
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.LectureGardes
import work.igor.commun.explorer.LieuxGardesGeo
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.Maisons
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.ModeRentrer
import work.igor.commun.montre.ParcoursRentrer
import work.igor.commun.montre.RentrerPoignet
import work.igor.commun.montre.parcours.GpxFlux
import work.igor.telephone.House
import work.igor.telephone.Notices
import work.igor.telephone.Site
import work.igor.telephone.position.LocationAccess
import java.util.UUID
import kotlin.coroutines.resume

/**
 * « Rentrer » (conception « Finir la montre », § 2), demandé par la montre (question toute faite) ou par Igor (l'ordre
 * `rentrer`) : la position du téléphone, l'itinéraire vers la maison (igor-geo, `route`, à pied ou à vélo), envoyé à la
 * montre en parcours par le chemin GPX qui existe déjà ([EnvoiParcours]), puis la notification « Maison : 2,3 km, cap
 * 145° (SE) » dans la notification « Igor » de la montre. Sans itinéraire, le cap et la distance seuls ; sans montre
 * connectée, une notification sur le téléphone le dit. Un « Rentrer » à la fois. Jamais de position dans le journal.
 */
object RentrerMontre {
    private const val JOURNAL = "IgorMontre"
    /** Une position plus vieille ne dit plus où l'on est. */
    private const val POSITION_MAX_MS = 2 * 60_000L
    /** Une nouvelle position est attendue au plus ce temps-là ; sinon, la dernière connue de moins de [REPLI_MAX_MS]. */
    private const val ATTENTE_POSITION_MS = 20_000L
    private const val REPLI_MAX_MS = 30 * 60_000L
    /** L'envoi du parcours (quelques secondes pour un trajet à pied) ; au-delà, on le dit sans l'attendre plus. */
    private const val ENVOI_MAX_MS = 3 * 60_000L
    private const val ID_TELEPHONE = "rentrer"

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val enCours = Mutex()

    fun lance(ctx: Context, mode: ModeRentrer) {
        val c = ctx.applicationContext
        if (!enCours.tryLock()) return
        portee.launch {
            try { rentre(c, mode) } catch (e: CancellationException) { throw e } catch (_: Exception) {
                Log.i(JOURNAL, "rentrer : échec")
            } finally { enCours.unlock() }
        }
    }

    private suspend fun rentre(c: Context, mode: ModeRentrer) {
        if (Montre.installee(c)) Montre.branche(c)
        val client = Site.client(c)
        try {
            val ici = position(c) ?: return dit(c, RentrerPoignet.SANS_POSITION)
            val maison = maison(client) ?: return dit(c, RentrerPoignet.SANS_MAISON)
            if (!Montre.etat.value.connectee) {
                Log.i(JOURNAL, "rentrer : montre absente")
                return telephone(c, RentrerPoignet.sansMontre(ici, maison))
            }
            val ligneDroite = RentrerPoignet.ligne(ici, maison)
            if (ligneDroite == RentrerPoignet.A_LA_MAISON) return QuestionsMontre.montre(c, ligneDroite)
            val route = client?.let { itineraire(it, ici, maison, mode) }
            val gpx = route?.trace?.let(RentrerPoignet::gpx)
            val parcours = if (gpx == null) ParcoursRentrer.SansItineraire else envoie(gpx)
            Log.i(JOURNAL, "rentrer : " + when (parcours) { ParcoursRentrer.Envoye -> "parcours envoyé"; is ParcoursRentrer.Refuse -> "parcours refusé"; ParcoursRentrer.SansItineraire -> "sans itinéraire" })
            QuestionsMontre.montre(c, RentrerPoignet.texte(ici, maison, mode, route?.distanceM, parcours))
        } finally { client?.let { Site.keep(c, it) } }
    }

    /** Un refus dit là où l'on regarde : la montre si elle est connectée, sinon le téléphone. */
    private fun dit(c: Context, texte: String) {
        if (Montre.etat.value.connectee) QuestionsMontre.montre(c, texte) else telephone(c, texte)
    }

    private fun telephone(c: Context, texte: String) {
        Notices.channels(c)
        Notices.message(c, DeviceMessage(ID_TELEPHONE, "Rentrer à la maison", texte, System.currentTimeMillis()))
    }

    /** La maison : la zone `zone.home` que l'application connaît déjà, sinon relue au site, sinon la Maison d'igor-geo. */
    private suspend fun maison(client: SiteClient?): PointGeo? {
        Maisons.lis(House.store.states.value.values.toList()).maison?.centre?.let { return it }
        if (client == null) return null
        runCatching { Maisons.lis(client.states()).maison?.centre }.getOrNull()?.let { return it }
        return try {
            LectureGardes.mesLieux(client.geo().get(LieuxGardesGeo.CHEMIN), partage = true).maison?.position
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }

    /** Le premier itinéraire d'igor-geo (même porte et même forme qu'Explorer) ; null s'il n'y en a pas. */
    private suspend fun itineraire(client: SiteClient, ici: PointGeo, maison: PointGeo, mode: ModeRentrer): Itineraire? = try {
        Lecture.itineraires(client.geo().appel("route", RentrerPoignet.corpsRoute(ici, maison, mode))).routes.firstOrNull()?.takeIf { it.trace.size >= 2 }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    /** Le parcours « Maison » vers la montre, par le même chemin que l'écran « Envoyer à la montre ». */
    private suspend fun envoie(gpx: String): ParcoursRentrer {
        val envoi = EnvoiParcours(Montre::envoieParcours, { UUID.randomUUID().toString() }, System::currentTimeMillis)
        envoi.lu(GpxFlux.lis(gpx.byteInputStream()))
        (envoi.etat.value as? EtatEnvoi.Refus)?.let { return ParcoursRentrer.Refuse(it.texte) }
        envoi.nom(RentrerPoignet.NOM_PARCOURS)
        val suivi = portee.launch { Montre.parcours.collect { it?.let(envoi::recu) } }
        try {
            envoi.envoyer()
            val fin = withTimeoutOrNull(ENVOI_MAX_MS) {
                var r: ParcoursRentrer? = null
                while (r == null) {
                    r = when (val e = envoi.etat.value) {
                        EtatEnvoi.Fini -> ParcoursRentrer.Envoye
                        is EtatEnvoi.Refus -> ParcoursRentrer.Refuse(e.texte)
                        else -> null
                    }
                    if (r == null) { delay(1_000); envoi.tic() }
                }
                r
            }
            return fin ?: ParcoursRentrer.Refuse("l'envoi n'est pas fini, la montre le reçoit peut-être encore.")
        } finally { suivi.cancel() }
    }

    /** Une position fraîche : la dernière connue si elle a moins de 2 min, sinon une nouvelle (20 s au plus), sinon une de moins de 30 min. */
    private suspend fun position(c: Context): PointGeo? {
        if (!LocationAccess.any(c)) return null
        val lm = c.getSystemService(LocationManager::class.java) ?: return null
        val derniere = derniere(lm)
        if (derniere != null && System.currentTimeMillis() - derniere.time <= POSITION_MAX_MS) return derniere.point()
        val neuve = withTimeoutOrNull(ATTENTE_POSITION_MS) { une(c, lm) }
        return neuve?.point() ?: derniere?.takeIf { System.currentTimeMillis() - it.time <= REPLI_MAX_MS }?.point()
    }

    private fun Location.point() = PointGeo(latitude, longitude)

    @SuppressLint("MissingPermission")
    private fun derniere(lm: LocationManager): Location? = runCatching {
        lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }.getOrNull()

    @SuppressLint("MissingPermission")
    private suspend fun une(c: Context, lm: LocationManager): Location? = withContext(Dispatchers.Main) {
        val fournisseurs = buildList {
            if (LocationAccess.fine(c) && runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) add(LocationManager.GPS_PROVIDER)
            if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) add(LocationManager.NETWORK_PROVIDER)
        }
        if (fournisseurs.isEmpty()) return@withContext null
        suspendCancellableCoroutine { suite ->
            val auditeur = object : LocationListener {
                override fun onLocationChanged(l: Location) {
                    runCatching { lm.removeUpdates(this) }
                    if (suite.isActive) suite.resume(l)
                }
                @Deprecated("Android < 10") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }
            val ok = fournisseurs.count { runCatching { lm.requestLocationUpdates(it, 1_000L, 0f, auditeur, Looper.getMainLooper()) }.isSuccess }
            if (ok == 0) suite.resume(null)
            suite.invokeOnCancellation { runCatching { lm.removeUpdates(auditeur) } }
        }
    }
}
