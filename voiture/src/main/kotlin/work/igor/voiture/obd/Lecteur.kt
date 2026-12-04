package work.igor.voiture.obd

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import work.igor.voiture.Horloge
import work.igor.voiture.Mesure
import java.io.IOException

/**
 * La lecture en boucle. Les mesures rapides sont lues à la suite, aussi vite que le calculateur répond (un
 * calculateur KWP2000 met environ 80 ms par demande) ; une mesure lente est glissée toutes les [LENTES_MS] / n :
 * chaque lente est donc lue une fois par [LENTES_MS] sans ralentir les rapides. Porté du `PidPoller` d'obd2mqtt.
 */
class Lecteur(
    private val elm: Elm327,
    private val rapides: List<Int>,
    private val lentes: List<Int>,
    private val horloge: Horloge,
) {
    private val cycle = MutableStateFlow<Long?>(null)
    /** La durée d'un cycle (les rapides, plus la lente due), lissée pour que l'écran ne tremble pas ; null avant le premier. */
    val cycleMs: StateFlow<Long?> = cycle.asStateFlow()

    /** Sans fin : s'arrête quand on cesse de l'écouter, ou par une `IOException` après [PANNES_MAX] pannes de suite. */
    fun mesures(): Flow<Mesure> = flow {
        var pannes = 0
        val pasLent = if (lentes.isEmpty()) 0L else LENTES_MS / lentes.size
        var rangLent = 0
        var prochaineLente = horloge.ecoule()
        while (true) {
            val debut = horloge.ecoule()

            val lot = rapides.toMutableList()
            var dues = 0
            while (lentes.isNotEmpty() && debut >= prochaineLente && dues < LENTES_PAR_CYCLE) {
                lot += lentes[rangLent]
                rangLent = (rangLent + 1) % lentes.size
                prochaineLente += pasLent
                dues++
            }
            // Plus de lentes que la liaison ne peut en lire : ne pas laisser grossir un retard sans fin
            if (lentes.isNotEmpty() && debut - prochaineLente > LENTES_MS) prochaineLente = debut

            for (pid in lot) {
                try {
                    val reponse = elm.commande(PidRegistry.command(pid))
                    PidParser.parse(pid, reponse)?.let {
                        pannes = 0
                        emit(Mesure(pid, it, horloge.maintenant()))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    if (++pannes >= PANNES_MAX) throw IOException("$pannes échecs de suite : liaison perdue", e)
                }
            }

            val duree = horloge.ecoule() - debut
            if (rapides.isNotEmpty()) cycle.value = cycle.value?.let { (it * 3 + duree) / 4 } ?: duree
            // Sans rapides, dormir jusqu'à la prochaine lente ; sinon seulement éviter de tourner à vide
            // quand l'adaptateur répond dans l'instant
            val attente = if (rapides.isEmpty()) prochaineLente - horloge.ecoule() else CYCLE_MIN_MS - duree
            if (attente > 0) delay(attente)
        }
    }

    companion object {
        const val LENTES_MS = 10_000L
        const val CYCLE_MIN_MS = 100L
        private const val LENTES_PAR_CYCLE = 2
        private const val PANNES_MAX = 5
    }
}
