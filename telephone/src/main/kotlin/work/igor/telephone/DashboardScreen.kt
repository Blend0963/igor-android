package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.EntityState
import work.igor.commun.Outcome
import work.igor.commun.SiteException
import java.io.IOException
import java.time.LocalDateTime
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.Dashboard
import work.igor.commun.Tile

private val base = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** The « page entière » of croquis 50: the moment, the things to switch, the warmth, and the bar to ask. */
@Composable
fun DashboardView(d: Dashboard?, problem: String?, onTile: (Tile) -> Unit, onAsk: () -> Unit, onDisarm: (() -> Unit)? = null, onForget: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize().background(IgorColors.fond).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(28.dp))
        Text(d?.date ?: "", style = base.copy(color = IgorColors.pale, fontSize = 13.sp))
        Text(d?.greeting ?: "Bonjour.", style = base.copy(fontSize = 34.sp, fontWeight = FontWeight.Light))
        Text(problem ?: d?.status ?: "…", style = base.copy(color = if (problem != null) IgorColors.ambre else IgorColors.pale, fontSize = 15.sp))
        Spacer(Modifier.height(18.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(d?.tiles ?: emptyList(), key = { it.entityId }) { TileView(it, onTile) }
            if (d?.inside != null) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                Column(Modifier.clip(RoundedCornerShape(16.dp)).background(IgorColors.carte).padding(14.dp).fillMaxWidth()) {
                    Text(d.inside!!, style = base.copy(fontSize = 30.sp, fontWeight = FontWeight.Light))
                    Text(d.insideDetail ?: "", style = base.copy(color = IgorColors.pale, fontSize = 13.sp))
                }
            }
        }
        // Removed on the site (or restored without its key): the way back to pairing.
        if (onForget != null) Text(
            "Oublier ce téléphone et l'appairer de nouveau",
            style = base.copy(color = IgorColors.ambre, fontSize = 14.sp),
            modifier = Modifier.padding(top = 10.dp).clickable(onClick = onForget).padding(vertical = 6.dp),
        )
        if (onDisarm != null) Text(
            "Désarmer l'alarme",
            style = base.copy(color = IgorColors.pale, fontSize = 14.sp),
            modifier = Modifier.padding(top = 10.dp).clickable(onClick = onDisarm).padding(vertical = 6.dp),
        )
        Row(
            Modifier.padding(vertical = 14.dp).fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(IgorColors.carte).clickable(onClick = onAsk).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Eye(34.dp)
            Spacer(Modifier.size(10.dp))
            Text("Demander à Igor…", style = base.copy(color = IgorColors.sourd, fontSize = 15.sp))
        }
    }
}

@Composable
private fun TileView(t: Tile, onTile: (Tile) -> Unit) {
    val on = t.on
    Box(
        Modifier.height(84.dp).clip(RoundedCornerShape(16.dp)).background(if (on) IgorColors.texte else IgorColors.carte)
            .clickable(enabled = t.enabled) { onTile(t) }.padding(12.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (on) IgorColors.ambre else IgorColors.sourd).align(Alignment.TopStart))
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(t.name, style = base.copy(color = if (on) IgorColors.fond else IgorColors.texte, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            Text(t.detail, style = base.copy(color = if (on) IgorColors.carte2.copy(alpha = .7f) else IgorColors.pale, fontSize = 12.sp), maxLines = 1)
        }
    }
}


/** The dashboard, read from the site every 30 s while it is shown, and after each touch. */
@Composable
fun DashboardScreen(onAsk: () -> Unit, onDisarm: () -> Unit, onForget: () -> Unit) {
    val context = LocalContext.current
    val client = remember { Site.client(context) } ?: return
    var states by remember { mutableStateOf<List<EntityState>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var mayDisarm by remember { mutableStateOf(false) }
    var notKnown by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun read() {
        problem = try {
            states = client.states()
            null
        } catch (e: SiteException) {
            notKnown = e.status == 401
            e.message
        } catch (_: IOException) {
            "Le site ne répond pas."
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            "Réponse du site illisible."
        }
        now = LocalDateTime.now()
        Site.keep(context, client)
    }
    LaunchedEffect(Unit) {
        mayDisarm = try { client.me()?.disarm == true } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { false }
        while (true) {
            read()
            delay(30_000)
        }
    }
    DashboardView(states?.let { Dashboard.of(it, now) }, problem, onTile = { t ->
        scope.launch {
            val outcome = try { client.service(t.service, listOf(t.entityId)) } catch (_: IOException) { Outcome.Failed("Le site ne répond pas.") } catch (e: SiteException) { Outcome.Failed(e.message ?: "") } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { Outcome.Failed("Réponse du site illisible.") }
            if (outcome is Outcome.Failed) problem = outcome.reason
            delay(400)
            read()
            WidgetData.refreshAll(context)
        }
    }, onAsk = onAsk, onDisarm = if (mayDisarm) onDisarm else null, onForget = if (notKnown) onForget else null)
}
