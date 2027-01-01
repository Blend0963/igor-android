package work.igor.telephone

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import work.igor.commun.Event
import work.igor.commun.SharedEvents
import work.igor.commun.SiteException

/**
 * Le flux des changements (/site/app/evenements), UN seul pour toute
 * l'application : l'écran (House) et la connexion permanente (ConnectionService)
 * le partagent. Le site en limite trois par appareil ; ouvert, gardé et relâché
 * par [SharedEvents] (commun), qui est essayé sur la JVM.
 */
object Live {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var hub: SharedEvents? = null
    private var key: String? = null

    /** Les événements, comme `SiteClient.events()`, mais d'un flux partagé. */
    fun events(ctx: Context): Flow<Event> {
        val app = ctx.applicationContext
        val saved = Store(app).saved ?: return flow { throw SiteException(0, "Ce téléphone n'est pas appairé.") }
        val k = "${saved.host}/${saved.deviceId}"
        val h = synchronized(this) {
            hub?.takeIf { key == k } ?: run {
                hub?.close()
                key = k
                SharedEvents(scope) {
                    // Un client neuf à chaque ouverture : l'heure du site apprise est gardée pour la suivante.
                    val c = Site.client(app) ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
                    c.events().onCompletion { Site.keep(app, c) }
                }.also { hub = it }
            }
        }
        return h.events()
    }

    /** Le tunnel vient d'être refait : le flux d'avant est mort sans le dire, ses lecteurs en rouvrent un autre. */
    fun relance() { synchronized(this) { hub }?.relance() }

    /** Oublié (désappairé) : le flux est relâché. */
    @Synchronized fun forget() {
        hub?.close()
        hub = null
        key = null
    }
}
