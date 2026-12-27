package work.igor.telephone.position

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.commun.Fix
import work.igor.commun.PositionDemandee
import work.igor.commun.PositionPolicy
import work.igor.commun.RecherchePosition
import work.igor.telephone.Store

/**
 * L'action `position` (« Retrouver mon téléphone ») : une position fraîche du téléphone, par le GPS et le réseau
 * d'Android (sans les services de Google), 20 secondes au plus ; sinon la dernière connue, dite ancienne
 * ([RecherchePosition], [PositionDemandee]). Elle part dans la réponse à l'action, jamais par `POST /position`.
 *
 * Donnée seulement si « Position » est allumée et autorisée sur ce téléphone : la demande n'ouvre rien de plus que ce
 * que la personne envoie déjà. L'application fermée, Android ne donne une position que si l'autorisation « Toujours »
 * est accordée (le service de la connexion a alors le type `location`). Rien n'est écrit dans les journaux.
 */
object PositionDemande {
    /** Une recherche à la fois : deux demandes de suite ne lancent pas deux fois le GPS. */
    private val verrou = Mutex()
    /** La dernière position fraîche trouvée (mémoire seulement) : elle répond aux demandes des 5 secondes qui suivent. */
    @Volatile private var trouvee: Fix? = null

    suspend fun run(ctx: Context): ActionOutcome {
        val app = ctx.applicationContext
        PositionDemandee.refus(Store(app).role, PositionPrefs(app).phonePosition, LocationAccess.any(app))?.let { return ActionOutcome.Err(ActionError.Refused, it) }
        return verrou.withLock {
            trouvee?.takeIf { RecherchePosition.suffit(it, siteNow(app)) }?.let { return@withLock PositionDemandee.reponse(it, null) }
            val fraiche = cherche(app)
            if (fraiche != null) trouvee = fraiche
            PositionDemandee.reponse(fraiche, if (fraiche == null) connue(app) else null)
        }
    }

    private fun siteNow(app: Context) = System.currentTimeMillis() + Store(app).clockOffset

    /** Le GPS demande la position précise ; le réseau se contente de l'approximative. */
    private fun fournisseurs(app: Context, lm: LocationManager): List<String> = buildList {
        if (LocationAccess.fine(app) && runCatching { lm.allProviders.contains(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) add(LocationManager.GPS_PROVIDER)
        if (runCatching { lm.allProviders.contains(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) add(LocationManager.NETWORK_PROVIDER)
    }

    /** La position d'Android à l'heure du site, datée par son âge (l'horloge du GPS et celle du téléphone diffèrent). */
    private fun fix(l: Location, maintenant: Long): Fix {
        val age = ((SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000L).coerceAtLeast(0)
        return l.toFix(0).copy(at = maintenant - age)
    }

    @SuppressLint("MissingPermission")
    private suspend fun cherche(app: Context): Fix? {
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val fournisseurs = fournisseurs(app, lm)
        if (fournisseurs.isEmpty()) return null
        val recherche = RecherchePosition(siteNow(app))
        val recues = Channel<Pair<Fix, Boolean>>(Channel.UNLIMITED)
        val ecoute = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                // Une position donnée par une application de position n'est pas celle du téléphone.
                if (!location.mock()) recues.trySend(fix(location, siteNow(app)) to (location.provider == LocationManager.GPS_PROVIDER))
            }
            // Avant Android 11, ces méthodes étaient abstraites : sans elles, l'écouteur plante.
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Android 10 et avant") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        try {
            withContext(Dispatchers.Main) { for (p in fournisseurs) lm.requestLocationUpdates(p, 0L, 0f, ecoute, Looper.getMainLooper()) }
            while (true) {
                val maintenant = siteNow(app)
                recherche.echue(maintenant)?.let { return it }
                if (recherche.finie(maintenant)) return null
                val (recue, gps) = withTimeoutOrNull(recherche.attente(maintenant).coerceAtLeast(1)) { recues.receive() } ?: continue
                recherche.recu(recue, gps, siteNow(app))?.let { return it }
            }
        } catch (_: SecurityException) {
            // L'autorisation retirée entre-temps : pas de position fraîche.
            return null
        } catch (_: IllegalArgumentException) {
            // Un fournisseur disparu entre-temps.
            return null
        } finally {
            withContext(NonCancellable + Dispatchers.Main) { runCatching { lm.removeUpdates(ecoute) } }
        }
    }

    /** La dernière position qu'Android garde (GPS, réseau), la meilleure des deux. */
    @SuppressLint("MissingPermission")
    private fun connue(app: Context): Fix? {
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val maintenant = siteNow(app)
        var meilleure: Fix? = null
        for (p in fournisseurs(app, lm)) {
            val l = runCatching { lm.getLastKnownLocation(p) }.getOrNull()?.takeIf { !it.mock() } ?: continue
            val f = fix(l, maintenant)
            if (PositionPolicy.better(meilleure, f)) meilleure = f
        }
        return meilleure
    }
}
