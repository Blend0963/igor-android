package work.igor.telephone.cards

import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.MusicButton
import work.igor.commun.MusicCard
import work.igor.commun.favoriteCall
import work.igor.commun.musicCall
import work.igor.commun.nowPlaying
import work.igor.commun.volumeCall
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon

/**
 * What plays: the title, previous / play-pause / next, the volume; the
 * favourites, played on the chosen player (the site plays only a favourite
 * its views list: a refusal is shown as any refused call); the players to
 * choose when there are several.
 */
@Composable
fun MusicView(card: MusicCard, env: CardEnv) {
    val view = LocalView.current
    var player by rememberSaveable(card.players) { mutableStateOf(card.players.first()) }
    val now = nowPlaying(player, env.states[player])
    Frame(card.title ?: "musique") {
        Text(now.who, style = text.copy(fontSize = 12.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(now.title, style = text.copy(fontSize = 18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        if (now.detail.isNotBlank()) Text(now.detail, style = text.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).alpha(if (now.gone) .45f else 1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(
                Triple(MusicButton.Previous, "mdi:skip-previous", "Précédent"),
                Triple(MusicButton.PlayPause, if (now.playing) "mdi:pause" else "mdi:play", if (now.playing) "Pause" else "Lecture"),
                Triple(MusicButton.Next, "mdi:skip-next", "Suivant"),
            ).forEach { (b, icon, label) ->
                Box(
                    Modifier.size(if (b == MusicButton.PlayPause) 52.dp else 44.dp).clip(CircleShape)
                        .background(if (b == MusicButton.PlayPause) IgorColors.texte else IgorColors.carte2)
                        .semantics { contentDescription = label }
                        .clickable(enabled = !now.gone, role = Role.Button) { Haptics.touch(view); env.onCall(musicCall(player, b)) },
                    contentAlignment = Alignment.Center,
                ) { MdiIcon(icon, if (b == MusicButton.PlayPause) IgorColors.fond else IgorColors.texte, 24.dp) }
            }
            Spacer(Modifier.width(4.dp))
            now.volume?.let { v ->
                // Followed while the finger moves, sent once when it lets go.
                var held by remember(player) { mutableStateOf<Float?>(null) }
                Slider(
                    value = held ?: v, onValueChange = work.igor.theme.avecCrans(held ?: v, 0f..100f) { held = it }, valueRange = 0f..100f,
                    onValueChangeFinished = { held?.let { env.onCall(volumeCall(player, it)) }; held = null },
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Volume" },
                    colors = SliderDefaults.colors(thumbColor = IgorColors.texte, activeTrackColor = IgorColors.texte, inactiveTrackColor = IgorColors.carte2),
                )
            }
        }
        if (card.favorites.isNotEmpty()) Row(
            Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()).alpha(if (now.gone) .45f else 1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            card.favorites.forEach { fav ->
                Row(
                    Modifier.verre(14.dp)
                        .clickable(enabled = !now.gone, role = Role.Button) { Haptics.touch(view); env.onCall(favoriteCall(player, fav)) }
                        .padding(start = if (fav.icon != null) 9.dp else 12.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (fav.icon != null) MdiIcon(fav.icon, IgorColors.texte, 16.dp)
                    Text(fav.name, style = text.copy(fontSize = 13.sp), maxLines = 1)
                }
            }
        }
        if (card.players.size > 1) Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            card.players.forEach { id ->
                val on = id == player
                Text(
                    env.states[id]?.name ?: id,
                    style = text.copy(fontSize = 13.sp, color = if (on) IgorColors.fond else IgorColors.texte),
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) IgorColors.texte else IgorColors.carte2)
                        .clickable(role = Role.Tab) { player = id }.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}
