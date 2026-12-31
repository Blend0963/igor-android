package work.igor.voiture.releve

import kotlinx.coroutines.CancellationException
import work.igor.commun.Porte
import work.igor.commun.voiture.ReleveVoiture
import work.igor.voiture.Horloge

/**
 * L'envoi des relevés finis (`POST /site/app/voiture/releves`), à part de la file (12 Ko) : un relevé en fait davantage.
 * Reçu ou refusé pour sa forme, il est effacé ; un site trop ancien (404, ou 413 : sa borne est plus basse) ou qui ne
 * reconnaît pas cet autoradio (403) n'est redemandé qu'au démarrage suivant (ou un jour après) ; sinon, le délai grandit. Une seule coroutine l'appelle.
 */
class EnvoiReleves(private val releves: EnregistreurReleve, private val horloge: Horloge, private val serie: () -> String? = { null }) {
    private var echecs = 0
    /** Le site a demandé d'attendre : le retour du réseau n'y change rien. */
    private var pasAvant: Long? = null

    /** Envoie ce qui attend. Rend le délai avant le prochain essai ; null : rien n'attend. Ne lève jamais (sauf annulation). */
    suspend fun envoie(porte: Porte?): Long? {
        if (releves.finis().isEmpty()) { echecs = 0; return null }
        pasAvant?.let { val reste = it - horloge.ecoule(); if (reste > 0) return reste }
        pasAvant = null
        if (porte == null) return DELAIS.last()
        for (id in releves.finis()) {
            val r = releves.lit(id)
            if (r == null) { releves.efface(id); continue }
            val statut = try {
                porte.appel("POST", ROUTE, corps(r.copy(serie = serie()))).status
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return recule()
            }
            when (statut) {
                200, 400 -> { releves.efface(id); echecs = 0 }
                403, 404, 413 -> return JOUR_MS.also { pasAvant = horloge.ecoule() + it }
                else -> return recule().also { pasAvant = horloge.ecoule() + it }
            }
        }
        return null
    }

    private fun recule(): Long = DELAIS[echecs.coerceAtMost(DELAIS.size - 1)].also { echecs++ }

    companion object {
        const val ROUTE = "/site/app/voiture/releves"
        val DELAIS = listOf(15_000L, 60_000L, 5 * 60_000L, 15 * 60_000L, 30 * 60_000L)
        const val JOUR_MS = 24 * 3_600_000L
        /** Le site prend 512 Ko, enveloppe comprise. */
        const val GZ_MAX = 500 * 1024

        internal fun corps(r: ReleveVoiture): ByteArray = "{\"v\":1,\"id\":${r.id},\"gz\":\"${tient(r)}\"}".toByteArray()

        /** Un très long trajet : une seconde sur deux, sur quatre… plutôt que d'être refusé. */
        private fun tient(r: ReleveVoiture): String {
            var g = r.gz()
            var pas = 2
            while (g.length > GZ_MAX && pas <= 16) {
                g = r.copy(colonnes = r.colonnes.mapValues { (_, l) -> l.mapIndexed { i, v -> v.takeIf { i % pas == 0 } } }).gz()
                pas *= 2
            }
            return g
        }
    }
}
