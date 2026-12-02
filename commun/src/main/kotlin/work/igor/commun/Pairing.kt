package work.igor.commun

import java.io.IOException

sealed interface PairingState {
    /** Claimed: the phone shows its print; the owner compares it with the site's and confirms there. */
    data class Waiting(val site: SiteAddress, val deviceId: String, val fingerprint: String) : PairingState
    data class Paired(val name: String, val role: String) : PairingState
    data class Error(val message: String) : PairingState
}

/** What the phone keeps once paired: no secret (the key stays in Android's keystore). */
data class Saved(val host: String, val deviceId: String)

/**
 * Pairing, from the phone's side: the site's address and the code of the
 * page « Appareils », then waiting for the owner's confirmation.
 */
class Pairing(
    private val signer: Signer,
    private val transport: (SiteAddress) -> Transport,
    private val save: (Saved) -> Unit,
    private val pause: suspend (Long) -> Unit,
) {
    suspend fun start(address: String, code: String): PairingState {
        val site = try { SiteAddress.parse(address) } catch (e: IllegalArgumentException) { return PairingState.Error(e.message ?: "Adresse illisible.") }
        if (Protocol.normalizeCode(code).length != 9) return PairingState.Error("Le code a neuf caractères.")
        return try {
            when (val p = SiteClient(site, signer, transport(site), deviceId = null).pair(code)) {
                is Paired.Waiting -> PairingState.Waiting(site, p.deviceId, p.fingerprint)
                is Paired.Refused -> PairingState.Error(p.reason)
            }
        } catch (_: IOException) {
            PairingState.Error("Le site ne répond pas. Vérifiez l'adresse et la connexion.")
        } catch (e: SiteException) {
            PairingState.Error(e.message ?: "Le site a refusé.")
        }
    }

    /** A wait begun before the application was closed: the same device, the same print. */
    fun resume(host: String, deviceId: String): PairingState.Waiting =
        PairingState.Waiting(SiteAddress.parse(host), deviceId, Protocol.fingerprint(signer.publicKey))

    /** Asks every three seconds, ten minutes at most (the site forgets an unconfirmed device after ten). */
    suspend fun waitForOwner(w: PairingState.Waiting): PairingState {
        val client = SiteClient(w.site, signer, transport(w.site), deviceId = w.deviceId)
        repeat(200) {
            // A site busy, restarting or unreachable for a moment: the wait goes on.
            val me = try { client.me() } catch (_: IOException) { null } catch (_: SiteException) { null }
            if (me != null) {
                save(Saved(w.site.host, w.deviceId))
                return PairingState.Paired(me.name, me.role)
            }
            pause(3_000)
        }
        return PairingState.Error("Pas de confirmation sur le site en dix minutes : recommencez avec un nouveau code.")
    }
}
