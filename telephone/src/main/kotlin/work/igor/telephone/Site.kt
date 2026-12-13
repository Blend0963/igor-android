package work.igor.telephone

import android.content.Context
import work.igor.commun.SiteAddress
import work.igor.commun.SiteClient

/** The site's client as this phone is paired, or null when it is not. */
object Site {
    fun client(context: Context, readTimeoutMs: Int = 30_000): SiteClient? {
        val store = Store(context.applicationContext)
        val saved = store.saved ?: return null
        return SiteClient(SiteAddress.parse(saved.host), DeviceKey.signer(), HttpTransport(readTimeoutMs), saved.deviceId, clockOffset = store.clockOffset, stream = HttpStreamTransport(),
            // Les pièces d'Igor que l'application dessine (coeur/pieces/) : annoncées sur les questions et les fils.
            piecesAnnoncees = work.igor.commun.coeur.PiecesIgor.annonce())
    }

    /** Keeps what the client learnt of the site's clock for the next run. */
    fun keep(context: Context, client: SiteClient) {
        Store(context.applicationContext).clockOffset = client.clockOffset
    }
}
