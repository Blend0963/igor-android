package work.igor.telephone.cards

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import work.igor.commun.AlarmClockCard
import work.igor.commun.ButtonAction
import work.igor.commun.ButtonSpec
import work.igor.commun.CameraCard
import work.igor.commun.ControlCard
import work.igor.commun.JournalCard
import work.igor.commun.NewsCard
import work.igor.commun.NotificationsCard
import work.igor.commun.PlanCard
import work.igor.commun.ServiceCall
import work.igor.commun.StandbyCard
import work.igor.commun.ImageSampling
import work.igor.commun.TileSpec
import work.igor.commun.alarmClockLook
import work.igor.commun.clockLook
import work.igor.commun.journalLook
import work.igor.commun.newsLook
import work.igor.commun.notificationsLook
import work.igor.commun.standbyLook
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon
import kotlin.math.cos
import kotlin.math.sin

private val small = text.copy(fontSize = 12.sp, color = IgorColors.pale)

/** Its size read first: cut down to 1920 px a side, refused past 40 Mpx (a huge picture must not exhaust the memory). */
private fun decodeBounded(b: ByteArray): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(b, 0, b.size, bounds)
    val sample = ImageSampling.sample(bounds.outWidth, bounds.outHeight) ?: return null
    return BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}

/** A camera's picture, again every `interval` seconds, only while it is on the screen. */
@Composable
fun CameraView(card: CameraCard, env: CardEnv) {
    val r = rememberRead("img:${card.entity}", card.seconds * 1000L, env) { it.image(card.entity) }
    val picture: ImageBitmap? = remember(r.value) {
        r.value?.let { b -> runCatching { decodeBounded(b) }.getOrNull() }
    }
    Frame(card.title ?: env.states[card.entity]?.name) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(IgorColors.fond), contentAlignment = Alignment.Center) {
            if (picture != null) Image(picture, card.title ?: "caméra", Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Crop)
            else Quiet(if (r.failed) "Image indisponible." else "Lecture…")
        }
    }
}

/** The notifications Igor and the house sent (read every 60 s). */
@Composable
fun NotificationsView(card: NotificationsCard, env: CardEnv) {
    val r = rememberRead("notif:${card.limit}", 60_000, env) { it.read("nives.notifications", dataOf("limit" to card.limit)) }
    val now = env.now()
    val rows = notificationsLook(r.value, now.toInstant().toEpochMilli(), now.zone)
    Frame(card.title ?: "notifications") {
        if (rows.isEmpty()) Quiet(if (r.value == null) "Lecture…" else "Aucune notification envoyée.")
        rows.forEach { n ->
            Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(n.time, style = small.copy(color = IgorColors.sourd))
                    Spacer(Modifier.width(8.dp))
                    Text(n.title.ifBlank { "notification" }, style = text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(n.channel, style = small)
                }
                if (n.message.isNotBlank()) MarkdownText(n.message.take(600), env, 13)
            }
        }
    }
}

/** What Igor heard and did (read every 60 s). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalView(card: JournalCard, env: CardEnv) {
    val r = rememberRead("journal:${card.limit}", 60_000, env) { it.read("nives.journal", dataOf("limit" to card.limit)) }
    val now = env.now()
    val look = journalLook(r.value, env.states, now.toInstant().toEpochMilli(), now.zone)
    Frame(card.title ?: "journal") {
        if (r.value != null) Text("aujourd'hui ${look.today.first} échanges · ${look.today.second} sur place · ${look.today.third} en moyenne", style = small)
        (if (r.value == null) "Lecture…" else look.empty)?.let { Quiet(it, Modifier.padding(top = 4.dp)) }
        look.rows.take(card.limit).forEach { j ->
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(j.time, style = small.copy(color = IgorColors.sourd))
                    Spacer(Modifier.width(8.dp))
                    Text("« ${j.words} »", style = text.copy(fontSize = 14.sp), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (j.badge.isNotBlank()) Text(j.badge, style = small.copy(color = levelColor(j.level, IgorColors.pale)))
                }
                j.answer?.let { Text(it, style = small, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                if (j.chips.isNotEmpty()) FlowRow(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    j.chips.forEach { Text(it, style = small.copy(fontSize = 11.sp, color = CardColors.acc)) }
                }
                j.failures.forEach { Text(it, style = small.copy(fontSize = 11.sp, color = CardColors.bad)) }
            }
        }
    }
}

/** A news feed (read every 10 min); an article opens in the browser (never on the tablet). */
@Composable
fun NewsView(card: NewsCard, env: CardEnv) {
    val r = rememberRead("news:${card.url}:${card.limit}", 600_000, env) { it.read("nives.news", dataOf("url" to card.url, "limit" to card.limit)) }
    val now = env.now()
    val look = newsLook(r.value, now.toInstant().toEpochMilli(), now.zone)
    val view = LocalView.current
    Frame(card.title ?: look.source.ifBlank { "actualités" }) {
        (if (r.value == null) "Lecture…" else look.empty)?.let { Quiet(it) }
        look.rows.forEach { n ->
            val link = n.link?.takeIf { !env.tablet }
            Row(
                Modifier.fillMaxWidth().let { m -> if (link != null) m.clickable(role = Role.Button) { Haptics.touch(view); env.onLink(link) } else m }.padding(vertical = 5.dp),
            ) {
                Text(n.time, style = small.copy(color = IgorColors.sourd), modifier = Modifier.width(44.dp))
                Text(n.title, style = text.copy(fontSize = 14.sp, color = if (n.old) IgorColors.pale else IgorColors.texte), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** An alarm clock: its hour and days, switched on or off, snoozed or stopped while it rings. */
@Composable
fun AlarmClockView(card: AlarmClockCard, env: CardEnv) {
    val look = alarmClockLook(card, rememberRegistry(env), env.states, env.now().toInstant().toEpochMilli())
    val view = LocalView.current
    Frame(null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(look.main, style = text.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = if (look.ringing) IgorColors.ambre else IgorColors.texte), maxLines = 1)
                Text(look.sub, style = small, maxLines = 1)
            }
            look.enabled?.let { sw ->
                Box(
                    Modifier.size(46.dp, 26.dp).clip(RoundedCornerShape(13.dp)).background(if (look.on) CardColors.acc else IgorColors.trait)
                        .clickable(role = Role.Switch) { Haptics.touch(view); env.onCall(ServiceCall("switch.toggle", sw)) }.padding(3.dp),
                    contentAlignment = if (look.on) Alignment.CenterEnd else Alignment.CenterStart,
                ) { Box(Modifier.size(20.dp).clip(CircleShape).background(IgorColors.texte)) }
            }
        }
        if (look.ringing) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            look.snooze?.let { b -> Chip("répéter") { env.onCall(ServiceCall("button.press", b)) } }
            look.dismiss?.let { b -> Chip("arrêter", colour = IgorColors.ambre) { env.onCall(ServiceCall("button.press", b)) } }
        }
    }
}

/** The time, kept to the minute while it is shown. */
@Composable
private fun rememberMinute(env: CardEnv): java.time.ZonedDateTime {
    var now by remember { mutableStateOf(env.now()) }
    val shown = LocalCardsShown.current
    LaunchedEffect(shown) {
        while (shown) {
            delay(60_000L - (env.now().second * 1000L + env.now().nano / 1_000_000) + 50)
            now = env.now()
        }
    }
    return now
}

/** The time, large, and the date. */
@Composable
fun ClockView(env: CardEnv) {
    val (time, date) = clockLook(rememberMinute(env))
    Frame(null) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(time, style = text.copy(fontSize = 56.sp, fontWeight = FontWeight.Light))
            Text(date, style = text.copy(fontSize = 15.sp, color = IgorColors.pale))
        }
    }
}

/** The standby: the time, a sentence on the house, a few figures, the lights as dots. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StandbyView(card: StandbyCard, env: CardEnv) {
    val now = rememberMinute(env)
    val (time, date) = clockLook(now)
    val look = standbyLook(card, env.states, now.zone)
    Frame(null) {
        Text(time, style = text.copy(fontSize = 52.sp, fontWeight = FontWeight.Light))
        Text(date, style = text.copy(fontSize = 14.sp, color = IgorColors.pale))
        look.sentences.forEachIndexed { i, s -> Text(s, style = text.copy(fontSize = if (i == 0) 18.sp else 14.sp, color = if (i == 0) IgorColors.texte else IgorColors.pale), modifier = Modifier.padding(top = if (i == 0) 10.dp else 2.dp)) }
        look.details.forEach { Text("· $it", style = small.copy(color = IgorColors.ambre)) }
        if (look.glance.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            look.glance.forEach { (name, v, unit) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(v + if (unit.isEmpty() || unit.startsWith("°")) unit else " $unit", style = text.copy(fontSize = 20.sp))
                    if (name.isNotBlank()) Text(name, style = small.copy(fontSize = 11.sp))
                }
            }
        }
        if (look.dots.isNotEmpty()) FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            look.dots.forEach { (name, on) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (on) IgorColors.ambre else IgorColors.trait))
                    Spacer(Modifier.width(4.dp))
                    Text(name, style = small.copy(fontSize = 11.sp))
                }
            }
        }
    }
}

private val ACTION_WORDS = mapOf("open_cover" to "ouvrir", "close_cover" to "fermer", "stop_cover" to "stop", "start" to "lancer", "pause" to "pause",
    "stop" to "stop", "return_to_base" to "base", "toggle" to "basculer", "turn_on" to "allumer", "turn_off" to "éteindre", "locate" to "trouver")

/** One thing and its buttons (a shutter, a vacuum): a touch calls the button's service. */
@Composable
fun ControlView(card: ControlCard, env: CardEnv) {
    val s = env.states[card.entity]
    val view = LocalView.current
    Frame(null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (card.icon != null) { MdiIcon(card.icon, IgorColors.texte, 24.dp); Spacer(Modifier.width(10.dp)) }
            Column(Modifier.weight(1f)) {
                Text(card.name ?: s?.name ?: card.entity, style = text.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(work.igor.commun.rowValue(s), style = small, maxLines = 1)
            }
            card.buttons.forEach { b ->
                Box(
                    Modifier.padding(start = 6.dp).size(40.dp).clip(CircleShape).background(IgorColors.carte2).clickable(role = Role.Button) {
                        Haptics.touch(view)
                        env.onButton(ButtonSpec(card.name ?: s?.name ?: "", b.icon, ButtonAction.Service(b.service, b.entities.ifEmpty { listOf(card.entity) }, b.data)))
                    },
                    contentAlignment = Alignment.Center,
                ) { if (b.icon != null) MdiIcon(b.icon, IgorColors.texte, 20.dp) else Text(ACTION_WORDS[b.service.substringAfter('.')] ?: b.service.substringAfter('.').replace('_', ' ').take(8), style = small.copy(fontSize = 10.sp), maxLines = 1) }
            }
        }
    }
}

/** The home as volumes: a room lit with its light; a touch switches it, a long touch opens it. */
@Composable
fun PlanView(card: PlanCard, env: CardEnv) {
    val measurer = rememberTextMeasurer()
    val view = LocalView.current
    val c30 = cos(Math.PI / 6).toFloat(); val s30 = sin(Math.PI / 6).toFloat()
    fun iso(x: Double, y: Double, z: Double) = Offset(((x - y) * c30).toFloat(), ((x + y) * s30 - z).toFloat())
    val rooms = card.rooms.filter { it.points.size >= 3 }.sortedBy { r -> r.points.sumOf { it.first + it.second } / r.points.size }
    val all = rooms.flatMap { r -> r.points.flatMap { (x, y) -> listOf(iso(x, y, 0.0), iso(x, y, r.height ?: card.height)) } }
    if (all.isEmpty()) { Frame("plan") { Quiet("Plan vide.") }; return }
    val minX = all.minOf { it.x }; val maxX = all.maxOf { it.x }; val minY = all.minOf { it.y }; val maxY = all.maxOf { it.y }
    // Floors in the canvas' pixels, kept for the touches.
    var floors by remember { mutableStateOf<List<Pair<work.igor.commun.PlanRoom, List<Offset>>>>(emptyList()) }
    fun hit(p: Offset) = floors.lastOrNull { (_, poly) -> inside(p, poly) }?.first?.takeIf { it.light != null }
    Frame(null) {
        Canvas(
            Modifier.fillMaxWidth().height(240.dp).pointerInput(floors) {
                detectTapGestures(
                    onTap = { p -> hit(p)?.let { r -> Haptics.touch(view); env.onTap(TileSpec(r.light, r.name, "mdi:lightbulb")) } },
                    onLongPress = { p -> hit(p)?.let { r -> env.onLong(TileSpec(r.light, r.name, "mdi:lightbulb")) } },
                )
            },
        ) {
            val k = minOf(size.width / (maxX - minX).coerceAtLeast(1e-3f), size.height / (maxY - minY).coerceAtLeast(1e-3f)) * 0.94f
            val dx = (size.width - (maxX - minX) * k) / 2 - minX * k; val dy = (size.height - (maxY - minY) * k) / 2 - minY * k
            fun px(o: Offset) = Offset(o.x * k + dx, o.y * k + dy)
            val kept = mutableListOf<Pair<work.igor.commun.PlanRoom, List<Offset>>>()
            for (r in rooms) {
                val h = r.height ?: card.height
                val lit = r.light?.let { env.states[it]?.state == "on" } == true
                val floor = r.points.map { (x, y) -> px(iso(x, y, 0.0)) }
                val top = r.points.map { (x, y) -> px(iso(x, y, h)) }
                kept += r to floor
                fun path(p: List<Offset>) = Path().apply { p.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }; close() }
                drawPath(path(floor), if (lit) IgorColors.ambre.copy(alpha = 0.45f) else IgorColors.carte2)
                for (i in floor.indices) {
                    val j = (i + 1) % floor.size
                    drawPath(path(listOf(floor[i], floor[j], top[j], top[i])), (if (lit) IgorColors.ambre else IgorColors.pale).copy(alpha = 0.07f))
                }
                drawPath(path(top), (if (lit) IgorColors.ambre else IgorColors.trait), style = Stroke(1.2.dp.toPx()))
                val at = r.label?.let { (x, y) -> px(iso(x, y, 0.0)) } ?: Offset(floor.map { it.x }.average().toFloat(), floor.map { it.y }.average().toFloat())
                r.name?.let { n ->
                    val t = measurer.measure(n, text.copy(fontSize = 10.sp, color = if (lit) IgorColors.texte else IgorColors.pale))
                    drawText(t, topLeft = Offset(at.x - t.size.width / 2, at.y - t.size.height / 2))
                }
            }
            card.cover?.let { cv ->
                val open = env.states[cv.entity]?.state == "open"
                drawLine(if (open) CardColors.acc else IgorColors.pale, px(iso(cv.from.first, cv.from.second, 0.0)), px(iso(cv.to.first, cv.to.second, 0.0)), 3.dp.toPx())
            }
            if (kept.map { it.second } != floors.map { it.second }) floors = kept
        }
    }
}

private fun inside(p: Offset, poly: List<Offset>): Boolean {
    var c = false
    var j = poly.size - 1
    for (i in poly.indices) {
        val a = poly[i]; val b = poly[j]
        if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) c = !c
        j = i
    }
    return c
}

