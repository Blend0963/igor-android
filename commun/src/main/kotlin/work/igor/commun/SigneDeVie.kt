package work.igor.commun

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Le signe de vie de l'autoradio. Le site le compte hors ligne après 90 s sans demande signée
 * (`site/autoradio-en-ligne.ts`), même son flux ouvert ; allumé sans lecture OBD, l'autoradio n'enverrait rien, et le
 * téléphone posé sur son socle, contact mis moteur arrêté, ne monterait pas en voiture. Tant que le flux est ouvert
 * ([LinkStatus.Connected]), une demande signée légère toutes les [periodeMs] (le premier [periodeMs] après l'ouverture,
 * qui compte déjà pour le site) ; flux fermé, rien. [estAutoradio] est relu à chaque ouverture : un autre appareil
 * n'envoie jamais rien. Un échec (réseau, 429) n'arrête pas les suivants.
 */
class SigneDeVie(
    private val envoie: suspend () -> Unit,
    private val periodeMs: Long = PERIODE_MS,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    suspend fun suis(statut: Flow<LinkStatus>, estAutoradio: () -> Boolean) {
        statut.map { it == LinkStatus.Connected }.distinctUntilChanged().collectLatest { ouvert ->
            if (!ouvert || !estAutoradio()) return@collectLatest
            while (true) {
                pause(periodeMs)
                try { envoie() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            }
        }
    }

    companion object {
        /** Sous les 90 s du site, au-dessus de son quota de `/etat` (429 sous 2 s). */
        const val PERIODE_MS = 60_000L
    }
}
