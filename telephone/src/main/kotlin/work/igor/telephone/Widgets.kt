package work.igor.telephone

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import work.igor.commun.EntityState
import work.igor.telephone.widgets.VivantWidget
import work.igor.telephone.widgets.WidgetRetire

/**
 * Les données des widgets de la maison et leur rafraîchissement (conception « météo et widgets », § 5). Les états sont
 * lus sur le site quand Android le demande (toutes les 30 min au plus souvent), à l'ouverture de l'application et après
 * chaque toucher ; entre deux lectures, la dernière est montrée.
 */
internal object WidgetData {
    private val json = Json { ignoreUnknownKeys = true }

    /** Les états de la maison (le site, sinon la dernière lecture gardée), ou null si le téléphone n'est pas appairé. */
    suspend fun states(context: Context): List<EntityState>? {
        val prefs = context.getSharedPreferences("igor-widgets", Context.MODE_PRIVATE)
        val fresh = withTimeoutOrNull(12_000) {
            try { Site.client(context)?.let { c -> c.states().also { Site.keep(context, c) } } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
        }
        // Gardé seulement si le téléphone est toujours appairé (l'oubli a pu passer pendant la lecture).
        if (fresh != null && Store(context).saved != null) prefs.edit().putString("states", encode(fresh)).apply()
        return fresh ?: gardes(context)
    }

    /** La dernière lecture gardée, sans le site. */
    fun gardes(context: Context): List<EntityState>? =
        context.getSharedPreferences("igor-widgets", Context.MODE_PRIVATE).getString("states", null)?.let(::decode)

    private fun encode(states: List<EntityState>) = JsonArray(states.map {
        JsonObject(mapOf("entity_id" to JsonPrimitive(it.entityId), "state" to JsonPrimitive(it.state), "attributes" to it.attributes))
    }).toString()

    private fun decode(text: String) = runCatching {
        (json.parseToJsonElement(text) as JsonArray).map {
            val o = it.jsonObject
            EntityState(o["entity_id"]!!.jsonPrimitive.content, o["state"]!!.jsonPrimitive.content, o["attributes"] as? JsonObject ?: JsonObject(emptyMap()))
        }
    }.getOrNull()

    /** Chaque widget d'Igor se redessine (et relit ce qu'il montre, s'il n'est plus frais). */
    suspend fun refreshAll(context: Context) {
        runCatching { VivantWidget.relis(context) }
        runCatching { work.igor.telephone.widgets.MusiqueWidget().updateAll(context) }
        runCatching { AgendaWidget().updateAll(context) }
        // Les widgets retirés déjà posés : « posez le widget Igor » ; le cache de l'ancien widget Météo s'efface.
        runCatching { WidgetRetire().updateAll(context) }
        context.getSharedPreferences(ANCIENNE_METEO, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** Le cache de l'ancien widget Météo (retiré par le widget vivant v2). */
    private const val ANCIENNE_METEO = "igor-widget-meteo"

    /** Ce que l'oubli de l'appairage efface : les widgets, et le réglage du résumé du téléphone. */
    val PREFS_OUBLIEES: List<String> = listOf("igor-widgets", work.igor.telephone.widgets.DonneesMoments.PREFS, ANCIENNE_METEO,
        DonneesAgendaWidget.PREFS, work.igor.telephone.resume.ResumePrefs.PREFS, work.igor.telephone.widgets.DonneesComptes.PREFS, work.igor.telephone.widgets.MusiqueAccueil.PREFS)

    /** L'oubli de l'appairage : ce que les widgets gardaient s'efface. */
    fun oublie(context: Context) {
        for (p in PREFS_OUBLIEES) context.getSharedPreferences(p, Context.MODE_PRIVATE).edit().clear().apply()
        work.igor.telephone.resume.ResumeNotifs.oublie()
        VivantWidget.oublie()
        work.igor.telephone.widgets.MusiqueAccueil.oublie()
        work.igor.telephone.meteo.DernierePosition.oublie(context)
    }
}
