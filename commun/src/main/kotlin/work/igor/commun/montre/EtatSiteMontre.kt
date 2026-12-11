package work.igor.commun.montre

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * L'état de la montre tel qu'il part au site (`POST /site/app/montre/etat`) : seulement ces cinq champs, un champ
 * inconnu (null) n'est pas envoyé. Personnel, comme la santé : il ne va qu'au site, jamais à Home Assistant.
 */
data class EtatSiteMontre(
    val batterie: Int? = null,
    val enCharge: Boolean? = null,
    val derniereSynchro: Long? = null,
    val micrologiciel: String? = null,
    val nom: String? = null,
) {
    fun vide(): Boolean = this == EtatSiteMontre()

    fun json(): String = buildJsonObject {
        batterie?.let { put("batterie", it.coerceIn(0, 100)) }
        enCharge?.let { put("enCharge", it) }
        derniereSynchro?.let { put("derniereSynchro", it) }
        micrologiciel?.let { put("micrologiciel", it.take(TEXTE_MAX)) }
        nom?.let { put("nom", it.take(TEXTE_MAX)) }
    }.toString()

    companion object { const val TEXTE_MAX = 40 }
}

/**
 * Quand envoyer l'état au site : quand il change, et au plus une fois tous les [intervalleMs] (15 min). Un envoi
 * manqué (hors ligne) compte comme un essai : le suivant attend lui aussi. Les appels sont faits par la minuterie de
 * la montre et à chaque état reçu de Connect.
 */
class EnvoiEtatMontre(private val horloge: () -> Long, private val intervalleMs: Long = INTERVALLE_MS) {
    private val verrou = Mutex()
    private var envoye: EtatSiteMontre? = null
    private var dernierEssai: Long? = null

    /** Envoie [e] par [poste] s'il le faut ; vrai s'il est parti. [poste] lève hors ligne ou si le site refuse. */
    suspend fun envoie(e: EtatSiteMontre, poste: suspend (EtatSiteMontre) -> Unit): Boolean = verrou.withLock {
        if (e.vide() || e == envoye) return@withLock false
        val t = horloge()
        if (dernierEssai?.let { t - it < intervalleMs } == true) return@withLock false
        dernierEssai = t
        try {
            poste(e)
            envoye = e
            true
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
            false
        }
    }

    /** « Oublier la montre » : le prochain état part tout de suite. */
    suspend fun oublie() = verrou.withLock { envoye = null; dernierEssai = null }

    companion object { const val INTERVALLE_MS = 15 * 60_000L }
}
