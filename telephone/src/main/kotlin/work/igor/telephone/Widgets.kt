package work.igor.telephone

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import work.igor.commun.Dashboard
import work.igor.commun.EntityState
import work.igor.commun.Tile
import java.time.LocalDateTime

/**
 * The widgets of croquis 50: talk, the house's state, three lamps, the big
 * block, and the whole page. They read the site when Android asks them to
 * (every 30 minutes at most often), when the application opens, and after
 * each touch; between two readings they show the last one.
 */
internal object WidgetData {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun load(context: Context): Dashboard? {
        val prefs = context.getSharedPreferences("igor-widgets", Context.MODE_PRIVATE)
        val fresh = withTimeoutOrNull(12_000) {
            try { Site.client(context)?.let { c -> c.states().also { Site.keep(context, c) } } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
        }
        if (fresh != null) prefs.edit().putString("states", encode(fresh)).apply()
        val states = fresh ?: prefs.getString("states", null)?.let(::decode) ?: return null
        return Dashboard.of(states, LocalDateTime.now())
    }

    private fun encode(states: List<EntityState>) = JsonArray(states.map {
        JsonObject(mapOf("entity_id" to JsonPrimitive(it.entityId), "state" to JsonPrimitive(it.state), "attributes" to it.attributes))
    }).toString()

    private fun decode(text: String) = runCatching {
        json.parseToJsonElement(text) as JsonArray
    }.getOrNull()?.map {
        val o = it.jsonObject
        EntityState(o["entity_id"]!!.jsonPrimitive.content, o["state"]!!.jsonPrimitive.content, o["attributes"] as? JsonObject ?: JsonObject(emptyMap()))
    }

    suspend fun refreshAll(context: Context) {
        ParlerWidget().updateAll(context)
        EtatWidget().updateAll(context)
        LampesWidget().updateAll(context)
        GrandWidget().updateAll(context)
        PageWidget().updateAll(context)
        AgendaWidget().updateAll(context)
    }
}

private val ENTITY = ActionParameters.Key<String>("entite")
private val SERVICE = ActionParameters.Key<String>("service")

/** A lamp touched on a widget: the site does it, then every widget reads again. */
class ToggleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        // Read-only while the phone is locked, whatever shows the widget.
        if ((context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked) return
        // Igor's own lock, when chosen: the widget does nothing, it opens Igor to unlock it.
        if (AppLock.mustAsk(context)) {
            context.startActivity(android.content.Intent(context, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val entity = parameters[ENTITY] ?: return
        val service = parameters[SERVICE] ?: return
        Site.client(context)?.let { c -> runCatching { c.service(service, listOf(entity)) }; Site.keep(context, c) }
        WidgetData.refreshAll(context)
    }
}

private object W {
    val fond = ColorProvider(IgorColors.fond)
    val carte = ColorProvider(IgorColors.carte)
    val texte = ColorProvider(IgorColors.texte)
    val pale = ColorProvider(IgorColors.pale)
    val sourd = ColorProvider(IgorColors.sourd)
    val ambre = ColorProvider(IgorColors.ambre)
    val fondClair = ColorProvider(IgorColors.texte)
    val texteSombre = ColorProvider(IgorColors.fond)
    fun t(size: Int, color: ColorProvider = texte, weight: FontWeight = FontWeight.Normal) = TextStyle(color = color, fontSize = size.sp, fontWeight = weight)
}

private val talk = actionStartActivity<AskActivity>()
private val open = actionStartActivity<MainActivity>()

@Composable
private fun Card(modifier: GlanceModifier = GlanceModifier, content: @Composable () -> Unit) =
    Box(modifier.background(W.fond).cornerRadius(22.dp).padding(12.dp)) { content() }

@Composable
private fun TileCell(t: Tile, modifier: GlanceModifier) {
    val on = t.on
    Column(
        modifier.background(if (on) W.fondClair else W.carte).cornerRadius(13.dp).padding(10.dp)
            .let { if (t.enabled) it.clickable(actionRunCallback<ToggleAction>(actionParametersOf(ENTITY to t.entityId, SERVICE to t.service))) else it },
    ) {
        Box(GlanceModifier.size(7.dp).background(if (on) W.ambre else W.sourd).cornerRadius(4.dp)) {}
        Spacer(GlanceModifier.defaultWeight())
        Text(t.name, style = W.t(12, if (on) W.texteSombre else W.texte, FontWeight.Medium), maxLines = 1)
    }
}

@Composable
private fun TileRow(tiles: List<Tile>, height: Int) {
    Row(GlanceModifier.fillMaxWidth().height(height.dp)) {
        tiles.forEachIndexed { i, t ->
            if (i > 0) Spacer(GlanceModifier.width(6.dp))
            TileCell(t, GlanceModifier.defaultWeight().height(height.dp))
        }
    }
}

@Composable
private fun AskBar() {
    Row(GlanceModifier.fillMaxWidth().height(38.dp).background(W.carte).cornerRadius(19.dp).padding(horizontal = 6.dp).clickable(talk), verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(R.drawable.oeil), "Parler à Igor", GlanceModifier.size(26.dp))
        Spacer(GlanceModifier.width(8.dp))
        Text("Demander à Igor…", style = W.t(13, W.sourd))
    }
}

@Composable
private fun NotPaired() = Text("Ouvrez Igor pour appairer ce téléphone.", style = W.t(13, W.pale), modifier = GlanceModifier.clickable(open))

class ParlerWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        Card(GlanceModifier.fillMaxSize().clickable(talk)) {
            Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(R.drawable.oeil), "Parler à Igor", GlanceModifier.size(44.dp))
                Spacer(GlanceModifier.height(8.dp))
                Text("Parler à Igor", style = W.t(11, W.pale))
            }
        }
    }
}

class EtatWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent {
            Card(GlanceModifier.fillMaxSize().clickable(open)) {
                Column(GlanceModifier.fillMaxSize()) {
                    Text("Maison", style = W.t(11, W.pale))
                    Text(d?.inside ?: "—", style = W.t(28, weight = FontWeight.Normal))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(d?.status ?: "Pas de nouvelles du site.", style = W.t(11, W.pale), maxLines = 2)
                }
            }
        }
    }
}

class LampesWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent {
            Card(GlanceModifier.fillMaxSize()) {
                if (d == null) NotPaired() else TileRow(d.tiles.filter { it.entityId.startsWith("light.") }.take(3).ifEmpty { d.tiles.take(3) }, 76)
            }
        }
    }
}

class GrandWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent {
            Card(GlanceModifier.fillMaxSize()) {
                if (d == null) NotPaired() else Column(GlanceModifier.fillMaxSize()) {
                    Text(d.date, style = W.t(11, W.pale))
                    Text(d.greeting, style = W.t(20))
                    Text(listOfNotNull(d.status, d.inside?.let { "$it dedans" }).joinToString(" · "), style = W.t(11, W.pale), maxLines = 1)
                    Spacer(GlanceModifier.height(10.dp))
                    TileRow(d.tiles.take(3), 58)
                    Spacer(GlanceModifier.defaultWeight())
                    AskBar()
                }
            }
        }
    }
}

/** The whole page: placed alone on a home screen page, stretched to fill it. */
class PageWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent {
            Box(GlanceModifier.fillMaxSize().background(W.fond).cornerRadius(26.dp).padding(16.dp)) {
                if (d == null) NotPaired() else Column(GlanceModifier.fillMaxSize()) {
                    Text(d.date, style = W.t(12, W.pale))
                    Text(d.greeting, style = W.t(28))
                    Text(d.status, style = W.t(13, W.pale))
                    Spacer(GlanceModifier.height(14.dp))
                    d.tiles.take(6).chunked(2).forEach { pair ->
                        TileRow(pair, 64)
                        Spacer(GlanceModifier.height(6.dp))
                    }
                    d.inside?.let { inside ->
                        Column(GlanceModifier.fillMaxWidth().background(W.carte).cornerRadius(16.dp).padding(12.dp).clickable(open)) {
                            Text(inside, style = W.t(24))
                            Text(d.insideDetail ?: "", style = W.t(12, W.pale))
                        }
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    AskBar()
                }
            }
        }
    }
}

class ParlerReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = ParlerWidget() }
class EtatReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = EtatWidget() }
class LampesReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LampesWidget() }
class GrandReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = GrandWidget() }
class PageReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = PageWidget() }
