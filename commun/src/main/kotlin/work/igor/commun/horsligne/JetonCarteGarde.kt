package work.igor.commun.horsligne

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.CarteMapbox
import work.igor.commun.SiteException

/**
 * Le jeton public de Mapbox gardé chiffré dans le coffre (décision du 11 décembre 2026) : Explorer s'ouvre sans le
 * site, et la copie est rafraîchie chaque fois que le site répond. Un refus net du site (401, 403 : appareil oublié,
 * rôle sans carte) efface la copie : elle ne sert jamais à contourner un refus.
 */
class JetonCarteGarde(private val coffre: CoffreCles) {
    fun lis(): CarteMapbox? = coffre.lis(NOM)?.let { runCatching { CarteMapbox.lis(it) }.getOrNull() }

    fun garde(c: CarteMapbox) {
        runCatching { coffre.enregistre(NOM, JsonObject(mapOf("token" to JsonPrimitive(c.jeton), "style" to (c.style?.let(::JsonPrimitive) ?: JsonNull))).toString()) }
    }

    fun efface() = coffre.efface(NOM)

    /**
     * Le site d'abord ; avec une copie gardée, il est attendu [ATTENTE_MS] au plus (un site injoignable ne fait pas
     * patienter la carte), puis la copie sert.
     */
    suspend fun obtiens(site: suspend () -> CarteMapbox): CarteMapbox {
        val garde = lis()
        suspend fun demande(): CarteMapbox = site().also(::garde)
        try {
            if (garde == null) return demande()
            return withTimeoutOrNull(ATTENTE_MS) { demande() } ?: garde
        } catch (e: CancellationException) {
            throw e
        } catch (e: SiteException) {
            // Les refus qui arrêtent aussi le suivi de la maison ; un rejeu ou une horloge (401) n'effacent rien.
            if (e.status == 403 || (e.status == 401 && e.error != "replayed" && e.error != "clock")) { efface(); throw e }
            return garde ?: throw e
        } catch (e: Exception) {
            return garde ?: throw e
        }
    }

    companion object {
        const val NOM = "carte-mapbox"
        const val ATTENTE_MS = 4_000L
    }
}
