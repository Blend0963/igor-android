package work.igor.telephone.cards

import work.igor.theme.verreVivant
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.AlarmClockCard
import work.igor.commun.BankModeCard
import work.igor.commun.CameraCard
import work.igor.commun.ClockCard
import work.igor.commun.ControlCard
import work.igor.commun.DnsCard
import work.igor.commun.DockerCard
import work.igor.commun.EntitiesCard
import work.igor.commun.Go
import work.igor.commun.HaTileCard
import work.igor.commun.JournalCard
import work.igor.commun.MarkdownCard
import work.igor.commun.NetCard
import work.igor.commun.NetMapCard
import work.igor.commun.NewsCard
import work.igor.commun.NotificationsCard
import work.igor.commun.PlanCard
import work.igor.commun.ProxmoxCard
import work.igor.commun.Registry
import work.igor.commun.SiteCard
import work.igor.commun.StandbyCard
import work.igor.commun.TalkersCard
import work.igor.commun.WifiCard
import work.igor.commun.WifiScanCard
import work.igor.commun.WorldMapCard
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon

/** The cards that read the site (contract § 7), one line each. */
@Composable
fun SiteCardView(card: SiteCard, env: CardEnv) {
    when (card) {
        is CameraCard -> CameraView(card, env)
        is NotificationsCard -> NotificationsView(card, env)
        is JournalCard -> JournalView(card, env)
        is NewsCard -> NewsView(card, env)
        is WifiCard -> WifiView(card, env)
        is WifiScanCard -> WifiScanView(card, env)
        is TalkersCard -> TalkersView(card, env)
        is DnsCard -> DnsView(card, env)
        is NetCard -> NetView(card, env)
        is DockerCard -> DockerView(card, env)
        is ProxmoxCard -> ProxmoxView(card, env)
        is AlarmClockCard -> AlarmClockView(card, env)
        is ClockCard -> ClockView(env)
        is StandbyCard -> StandbyView(card, env)
        is ControlCard -> ControlView(card, env)
        is PlanCard -> PlanView(card, env)
        is BankModeCard -> BankModeView(card, env)
        is EntitiesCard -> EntitiesView(card, env)
        is HaTileCard -> HaTileView(card, env)
        is MarkdownCard -> MarkdownView(card, env)
        is NetMapCard -> work.igor.telephone.cards.netmap.NetMapView(card, env)
        is WorldMapCard -> work.igor.telephone.cards.worldmap.WorldMapView(card, env)
    }
}

/** The house's registry (rooms, devices), read every 5 min: docker, proxmox and the alarm clock find their entities there. */
@Composable
fun rememberRegistry(env: CardEnv): Registry = rememberRead("registre", 300_000, env) { it.registry() }.value ?: Registry.EMPTY

/** The data of a reading: `limit` and the like. */
fun dataOf(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(pairs.mapNotNull { (k, v) ->
    when (v) { null -> null; is Number -> k to JsonPrimitive(v); is Boolean -> k to JsonPrimitive(v); else -> k to JsonPrimitive(v.toString()) }
}.toMap())

/** A small rounded word, touchable when `onClick` is given. */
@Composable
fun Chip(label: String, modifier: Modifier = Modifier, on: Boolean = false, colour: Color = IgorColors.texte, icon: String? = null, onClick: (() -> Unit)? = null) {
    val view = LocalView.current
    Row(
        modifier.verreVivant(14.dp, if (on) CardColors.acc else null)
            .let { m -> if (onClick != null) m.clickable(role = Role.Button) { Haptics.touch(view); onClick() } else m }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { MdiIcon(icon, colour, 16.dp); Spacer(Modifier.width(4.dp)) }
        Text(label, style = text.copy(fontSize = 13.sp, color = if (on) CardColors.acc else colour), maxLines = 1)
    }
}

/** A quiet line: « Lecture… », « Aucune dépêche. ». */
@Composable
fun Quiet(t: String, modifier: Modifier = Modifier) {
    Text(t, style = text.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = modifier)
}

/** « plus › »: another board or page (the card's `more`). */
@Composable
fun MoreLink(go: Go?, env: CardEnv, label: String = "plus") {
    if (go == null) return
    Chip("$label ›", Modifier.padding(top = 8.dp)) { env.onGo(go) }
}
