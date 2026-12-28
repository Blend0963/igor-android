package work.igor.telephone.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.Aim
import work.igor.commun.ContainerRow
import work.igor.commun.DnsCard
import work.igor.commun.DnsEntry
import work.igor.commun.DockerAction
import work.igor.commun.DockerCard
import work.igor.commun.Gauge
import work.igor.commun.NetCard
import work.igor.commun.ProxmoxCard
import work.igor.commun.RelanceTunnel
import work.igor.commun.ServiceCall
import work.igor.commun.TalkersCard
import work.igor.commun.WifiCard
import work.igor.commun.WifiLine
import work.igor.commun.WifiScanCard
import work.igor.commun.dnsEntries
import work.igor.commun.dnsLook
import work.igor.commun.dnsMerge
import work.igor.commun.dockerLook
import work.igor.commun.netLook
import work.igor.commun.proxmoxLook
import work.igor.commun.relanceTunnel
import work.igor.commun.resample
import work.igor.commun.scanLook
import work.igor.commun.talkersLook
import work.igor.commun.wifiLook
import work.igor.telephone.IgorColors
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private val small = text.copy(fontSize = 12.sp, color = IgorColors.pale)

/** Who is on the Wi-Fi, access point by access point (read every `interval`, 15 s at least). */
@Composable
fun WifiView(card: WifiCard, env: CardEnv) {
    val r = rememberRead("wifi", card.seconds * 1000L, env) { it.read("nives.wifi_clients") }
    val look = wifiLook(card, r.value)
    Frame(card.title ?: "wi-fi") {
        if (look.total > 0) Text("${look.total} appareil${if (look.total > 1) "s" else ""}", style = small, modifier = Modifier.padding(bottom = 4.dp))
        look.empty?.let { Quiet(it) }
        look.lines.forEach { l ->
            when (l) {
                is WifiLine.Ap -> Text(l.name, style = text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(top = 8.dp))
                is WifiLine.Network -> Text("${l.ssid} · ${l.info}", style = small.copy(color = CardColors.acc), modifier = Modifier.padding(top = 4.dp))
                is WifiLine.Note -> Text(l.text, style = small)
                is WifiLine.Device -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    SignalBars(l.bars)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.name, style = text.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(l.ip, l.rates).filter { it.isNotBlank() }.joinToString(" · "), style = small, maxLines = 1)
                    }
                    Text(l.since, style = small)
                }
            }
        }
        MoreLink(card.more, env)
    }
}

/** The neighbours' networks: read only when asked (a scan can cut the house's Wi-Fi a second or two). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WifiScanView(card: WifiScanCard, env: CardEnv) {
    val scope = rememberCoroutineScope()
    var result by remember(env.data) { mutableStateOf(env.data.kept("scan") as? kotlinx.serialization.json.JsonElement) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Frame(card.title ?: "wi-fi voisins") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip(if (busy) "recherche…" else "scanner") {
                if (busy) return@Chip
                busy = true; failed = false
                scope.launch {
                    val got = env.data.read("nives.wifi_scan")
                    if (got != null) { result = got; env.data.keep("scan", got) } else failed = true
                    busy = false
                }
            }
            Spacer(Modifier.width(10.dp))
            Text("Le Wi-Fi de la maison peut se couper une ou deux secondes.", style = small, modifier = Modifier.weight(1f))
        }
        if (failed) Quiet("La recherche n'a pas abouti.", Modifier.padding(top = 6.dp))
        val look = result?.let(::scanLook) ?: return@Frame
        Text("${look.count} réseau${if (look.count > 1) "x" else ""}", style = small, modifier = Modifier.padding(top = 8.dp))
        look.errors.forEach { Text(it, style = small.copy(color = CardColors.bad)) }
        look.bands.forEach { b ->
            Text(b.name, style = small, modifier = Modifier.padding(top = 6.dp))
            BarChart(b.channels.map { it.second.toDouble() }, -1, height = 36.dp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (b.channels.size <= 13) b.channels.forEach { Text("${it.first}", style = small.copy(fontSize = 9.sp)) }
            }
        }
        look.rows.take(60).forEach { n ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                SignalBars(n.bars)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(n.ssid, style = text.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(n.where, style = small)
                }
                Text(n.security, style = small.copy(color = if (n.open) IgorColors.ambre else IgorColors.pale))
            }
        }
    }
}

/** Who talks the most on the network, or each VLAN (the network map's traffic, read every 60 s). */
@Composable
fun TalkersView(card: TalkersCard, env: CardEnv) {
    val r = rememberRead("netmap", 60_000, env) { it.read("nives.net_map") }
    val look = talkersLook(card, r.value)
    Frame(card.title ?: if (card.byVlan) "trafic par vlan" else "qui parle sur le réseau") {
        look.empty?.let { Quiet(it) }
        look.rows.forEach { t ->
            val colour = CardColors.nets[t.colour % CardColors.nets.size]
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colour))
                    Spacer(Modifier.width(8.dp))
                    Text(t.name, style = text.copy(fontSize = 14.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.value, style = small)
                }
                Meter(t.share, colour, Modifier.padding(top = 3.dp))
            }
        }
        MoreLink(card.more, env)
    }
}

/** AdGuard's last queries, newest first (read every 15 s while shown), by client, blocked only if asked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DnsView(card: DnsCard, env: CardEnv) {
    var paused by remember { mutableStateOf(false) }
    var blockedOnly by remember { mutableStateOf(card.blocked) }
    var client by remember { mutableStateOf<String?>(null) }
    @Suppress("UNCHECKED_CAST")
    var lines by remember(env.data) { mutableStateOf(env.data.kept("dns-lines") as? List<DnsEntry> ?: emptyList()) }
    val r = rememberRead(if (paused) "dns-pause" else "dns:$blockedOnly", 15_000, env) { src ->
        if (paused) null else src.read("nives.dns_log", dataOf("limit" to card.rows.coerceAtMost(500), "blocked_only" to blockedOnly))?.let(::dnsEntries)
    }
    LaunchedEffect(r.value) {
        val fresh = r.value ?: return@LaunchedEffect
        lines = dnsMerge(lines, fresh.entries.filter { !blockedOnly || it.status == "blocked" }, 300)
        env.data.keep("dns-lines", lines)
    }
    val now = env.now()
    val look = dnsLook(card, lines.filter { !blockedOnly || it.status == "blocked" }, client, now.toInstant().toEpochMilli(), now.zone, paused, r.value?.error)
    Frame(card.title ?: "dns") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(look.summary, style = small, modifier = Modifier.weight(1f))
            Chip("bloquées", on = blockedOnly) { blockedOnly = !blockedOnly; lines = emptyList() }
            Spacer(Modifier.width(6.dp))
            Chip(if (paused) "reprendre" else "pause", on = paused) { paused = !paused }
        }
        if (look.chips.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            look.chips.forEach { (who, n) -> Chip("$who $n", on = client == who) { client = if (client == who) null else who } }
        }
        (if (r.value == null && lines.isEmpty() && !paused) "Lecture…" else look.empty)?.let { Quiet(it, Modifier.padding(top = 8.dp)) }
        look.rows.forEach { d ->
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(d.time, style = small.copy(color = IgorColors.sourd))
                    Spacer(Modifier.width(6.dp))
                    Text(d.domain, style = text.copy(fontSize = 13.sp, color = if (d.blocked) CardColors.bad else IgorColors.texte),
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(d.ms, style = small.copy(color = IgorColors.sourd))
                }
                Text(listOfNotNull(d.who, d.why).joinToString(" · "), style = small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        MoreLink(card.more, env)
    }
}

/** The router: its traffic now and its curve (read every 60 s), its gateways and interfaces. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetView(card: NetCard, env: CardEnv) {
    val look = netLook(card, env.states)
    val ids = listOfNotNull(card.down, card.up)
    val h = rememberRead("h:${ids.joinToString(",")}:${card.hours}", 60_000, env) { it.history(ids, card.hours) }.value
    Frame(card.title ?: "réseau") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(look.down, style = text.copy(fontSize = 26.sp, fontWeight = FontWeight.Light, color = CardColors.acc))
            Spacer(Modifier.width(12.dp))
            Text(look.up ?: card.unit, style = text.copy(fontSize = 16.sp, color = CardColors.ok), modifier = Modifier.padding(bottom = 3.dp))
        }
        val items = listOfNotNull(look.status) + look.extras
        if (items.isNotEmpty()) FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEach { (t, l) -> Text(t, style = small.copy(color = levelColor(l, IgorColors.pale))) }
        }
        if (h != null) {
            val now = env.now().toInstant().toEpochMilli()
            val lines = ids.map { id -> resample(h[id] ?: emptyList(), card.hours, 90, now).map { it * card.scale } }
            if (lines.any { it.isNotEmpty() }) {
                val top = lines.flatten().maxOrNull() ?: 1.0
                LineChart(lines.zip(listOf(CardColors.acc, CardColors.ok)), lines.map { 0.0 to top.coerceAtLeast(0.001) }, Modifier.padding(top = 8.dp), 90.dp)
                TimeAxis(card.hours)
            }
        }
        if (look.gateways.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            look.gateways.forEach { g -> Text(g.text, style = small.copy(color = if (g.on) CardColors.ok else if (g.bad) CardColors.bad else IgorColors.pale)) }
        }
        relanceTunnel(env.states)?.let { RelanceLigne(it, env) }
        look.interfaces.forEach { i ->
            Column(Modifier.padding(top = 6.dp)) {
                Row {
                    Text(i.name, style = text.copy(fontSize = 13.sp), modifier = Modifier.weight(1f), maxLines = 1)
                    Text("↓ ${i.down} · ↑ ${i.up}", style = small)
                }
                Meter(i.share, CardColors.acc, Modifier.padding(top = 3.dp))
            }
        }
    }
}

/** « Relancer le tunnel » : deux touchers, car internet se coupe un instant ; sans second toucher, il se désarme. */
@Composable
private fun RelanceLigne(r: RelanceTunnel, env: CardEnv) {
    var sur by remember(r.script, r.enCours) { mutableStateOf(false) }
    LaunchedEffect(sur) { if (sur) { delay(4_000); sur = false } }
    val dit = when {
        r.enCours -> "internet se coupe un instant"
        sur -> "internet se coupera un instant"
        r.derniere != null -> "dernière relance " + DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.FRENCH).format(Instant.ofEpochMilli(r.derniere!!).atZone(env.now().zone))
        else -> "tunnel"
    }
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(dit, style = small, modifier = Modifier.weight(1f), maxLines = 1)
        Spacer(Modifier.width(8.dp))
        if (r.enCours) Chip("Relance…", colour = IgorColors.pale)
        else Chip(if (sur) "Confirmer ?" else r.nom, colour = if (sur) CardColors.bad else IgorColors.texte, on = sur) {
            if (!sur) sur = true else { sur = false; env.onCall(ServiceCall("script.turn_on", r.script, aim = Aim("on"))) }
        }
    }
}

/** A button of docker: pressed at once, or after a second touch for what stops or rebuilds. */
@Composable
private fun DockerButton(a: DockerAction, armed: String?, onArm: (String?) -> Unit, env: CardEnv) {
    val sure = armed == a.button
    Chip(if (sure) "${a.label} ?" else a.label, colour = if (a.danger) CardColors.bad else IgorColors.texte, on = sure) {
        if (a.danger && !sure) onArm(a.button) else { onArm(null); env.onCall(ServiceCall("button.press", a.button)) }
    }
}

/** Portainer's containers (found by their device), and their buttons on the managing card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DockerView(card: DockerCard, env: CardEnv) {
    val registry = rememberRegistry(env)
    val look = dockerLook(card, registry, env.states, env.now().toInstant().toEpochMilli())
    var armed by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    Frame(card.title ?: "docker") {
        Text(look.summary, style = small)
        if (look.totals.isNotEmpty()) FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            look.totals.forEach { (k, v) -> Text("$k $v", style = small) }
        }
        if (card.manage && look.tools.isNotEmpty()) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            look.tools.forEach { DockerButton(it, armed, { armed = it }, env) }
        }
        look.empty?.let { Quiet(it, Modifier.padding(top = 6.dp)) }
        look.rows.forEach { c -> ContainerLine(c, card.manage, open == c.entity, { open = if (open == c.entity) null else c.entity }, armed, { armed = it }, env) }
        look.hidden?.let { Text(it, style = small.copy(color = IgorColors.sourd), modifier = Modifier.padding(top = 6.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContainerLine(c: ContainerRow, manage: Boolean, open: Boolean, toggle: () -> Unit, armed: String?, onArm: (String?) -> Unit, env: CardEnv) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = if (manage && c.actions.isNotEmpty()) Modifier.fillMaxWidth().clickableQuiet(toggle) else Modifier.fillMaxWidth()) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (c.up) CardColors.ok else IgorColors.sourd))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(c.name + if (c.update) "  ⬆" else "", style = text.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(c.word, c.info).filter { it.isNotBlank() }.joinToString(" · "), style = small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(c.cpu, style = small)
                Text(c.memory, style = small)
            }
        }
        if (c.memShare > 0f) Meter(c.memShare, CardColors.acc, Modifier.padding(top = 3.dp))
        if (open) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            c.actions.forEach { DockerButton(it, armed, onArm, env) }
        }
    }
}

@Composable
private fun GaugeLine(label: String, g: Gauge, labelWidth: Int = 34) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Text(label, style = small.copy(fontSize = 11.sp), modifier = Modifier.width(labelWidth.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Meter(g.share / 100f, levelColor(g.level, CardColors.acc), Modifier.weight(1f))
        Spacer(Modifier.width(6.dp))
        Text(g.text, style = small.copy(fontSize = 11.sp), modifier = Modifier.width(66.dp), maxLines = 1)
    }
}

/** The Proxmox host, its machines and its storage (found by their devices). */
@Composable
fun ProxmoxView(card: ProxmoxCard, env: CardEnv) {
    val look = proxmoxLook(rememberRegistry(env), env.states, env.now().toInstant().toEpochMilli())
    Frame(card.title ?: "proxmox") {
        Text(look.summary, style = small.copy(color = if (look.warn) IgorColors.ambre else IgorColors.pale))
        look.rows.forEach { r ->
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (!r.known) IgorColors.sourd else if (r.up) CardColors.ok else CardColors.bad))
                    Spacer(Modifier.width(8.dp))
                    Text(r.name, style = text.copy(fontSize = 14.sp, fontWeight = if (r.node) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.weight(1f), maxLines = 1)
                    Text(listOf(r.tag, r.since).filter { it.isNotBlank() }.joinToString(" · "), style = small)
                }
                if (r.up) { GaugeLine("cpu", r.cpu); GaugeLine("ram", r.ram) }
                if (r.extra.isNotBlank()) Text(r.extra, style = small.copy(fontSize = 11.sp))
            }
        }
        if (look.storages.isNotEmpty()) Text("stockage", style = small, modifier = Modifier.padding(top = 8.dp))
        look.storages.forEach { (name, g) -> GaugeLine(name, g, 90) }
        if (look.foot.isNotBlank()) Text(look.foot, style = small.copy(color = IgorColors.sourd), modifier = Modifier.padding(top = 6.dp))
    }
}

/** A touch without ripple nor role, for a line that opens. */
fun Modifier.clickableQuiet(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClick = onClick))
