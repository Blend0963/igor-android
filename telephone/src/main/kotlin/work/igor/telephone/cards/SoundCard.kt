package work.igor.telephone.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.Presence
import work.igor.commun.son.ActionBluetooth
import work.igor.commun.son.CheminSon
import work.igor.commun.son.CibleSon
import work.igor.commun.son.ClientSon
import work.igor.commun.son.EtatSon
import work.igor.commun.son.GesteSon
import work.igor.commun.son.LectureSonSite
import work.igor.commun.son.VueSon
import work.igor.commun.SoundCard
import work.igor.commun.soundLook
import work.igor.commun.soundVolumeText
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import kotlin.math.roundToInt

/**
 * « Son du salon » : par le site d'Igor quand il propose le son (`/site/app/son`, relu toutes les 5 s tant que la
 * carte est montrée), sinon l'ancien chemin par les entités de Home Assistant.
 */
@Composable
fun SoundView(card: SoundCard, env: CardEnv) {
    val son = env.son
    if (son == null) { SoundEntitesView(card, env); return }
    var chemin by remember(son) { mutableStateOf(SonGarde.chemin) }
    var etat by remember(son) { mutableStateOf(SonGarde.etat) }
    var panne by remember(son) { mutableStateOf<String?>(null) }
    val shown = LocalCardsShown.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    fun recoit(l: LectureSonSite) {
        chemin = CheminSon.apres(chemin, l); SonGarde.chemin = chemin
        when (l) {
            is LectureSonSite.Etat -> { etat = l.etat; SonGarde.etat = l.etat; panne = null }
            is LectureSonSite.Panne -> panne = l.raison
            LectureSonSite.Absent -> panne = null
        }
    }
    LaunchedEffect(son, shown) {
        if (!shown) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                recoit(son.lis())
                delay(ClientSon.RELIRE_MS)
            }
        }
    }
    val e = etat
    if (chemin == CheminSon.Site && e != null) {
        SonSiteVue(card.title, e, panne) { g ->
            // Montré tout de suite (comme une tuile), puis l'état que le son rend.
            etat = SonGarde.optimiste(e, g)
            scope.launch { recoit(son.agis(g)) }
        }
    } else {
        SoundEntitesView(card, env)
    }
}

/** Le dernier chemin et le dernier état, gardés le temps du processus : une carte remontrée n'attend pas. */
private object SonGarde {
    var chemin = CheminSon.Inconnu
    var etat: EtatSon? = null

    fun optimiste(e: EtatSon, g: GesteSon): EtatSon = when (g) {
        is GesteSon.Volume -> if (g.cible == CibleSon.General) e.copy(general = g.volume) else e.copy(tele = g.volume)
        is GesteSon.Muet -> e.copy(muet = g.muet)
        is GesteSon.Bluetooth -> when (g.action) {
            ActionBluetooth.Allumer -> e.copy(bluetoothActif = true)
            ActionBluetooth.Eteindre -> e.copy(bluetoothActif = false)
            else -> e
        }
    }
}

/**
 * Le son par le site : le volume général (et le muet, la sortie), celui de la télé quand il y a une boucle télé, le
 * Bluetooth (allumé ou non, « Appairer », « Déconnecter », l'appareil connecté). Un curseur n'envoie qu'au lâcher.
 */
@Composable
fun SonSiteVue(title: String, e: EtatSon, panne: String?, onGeste: (GesteSon) -> Unit) {
    val view = LocalView.current
    Frame(title) {
        VolumeSon("Volume", if (e.muet) "Muet" else VueSon.volume(e.general), e.general, sourdine = e.muet) { onGeste(GesteSon.Volume(CibleSon.General, it)) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(VueSon.sortie(e.sortie), style = text.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.weight(1f), maxLines = 1)
            SonPilule(if (e.muet) "Remettre le son" else "Couper le son", Modifier) { Haptics.touch(view); onGeste(GesteSon.Muet(!e.muet)) }
        }
        e.tele?.let { t ->
            Box(Modifier.padding(top = 10.dp)) {
                VolumeSon("Télé", VueSon.volume(t), t, sourdine = false) { onGeste(GesteSon.Volume(CibleSon.Tele, it)) }
            }
        }
        val on = e.bluetoothActif
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2)
                .semantics { stateDescription = if (on) "oui" else "non" }
                .clickable(role = Role.Switch) { Haptics.touch(view); onGeste(GesteSon.Bluetooth(if (on) ActionBluetooth.Eteindre else ActionBluetooth.Allumer)) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Bluetooth", style = text.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
            Box(Modifier.width(40.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (on) IgorColors.texte else IgorColors.trait).padding(3.dp),
                contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
                Box(Modifier.size(18.dp).clip(CircleShape).background(if (on) IgorColors.fond else IgorColors.sourd))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoundButton("Appairer", true, Modifier.weight(1f)) { Haptics.touch(view); onGeste(GesteSon.Bluetooth(ActionBluetooth.Appairer)) }
            SoundButton("Déconnecter", e.appareil != null, Modifier.weight(1f)) {
                Haptics.touch(view); onGeste(GesteSon.Bluetooth(ActionBluetooth.Deconnecter))
            }
        }
        Text(VueSon.appareil(e), style = text.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp))
        if (panne != null) Text(panne, style = text.copy(fontSize = 13.sp, color = IgorColors.ambre), maxLines = 2, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Un volume de 0 à 100 % : le nombre suit le doigt, la valeur part au lâcher. */
@Composable
private fun VolumeSon(label: String, dit: String, valeur: Int, sourdine: Boolean, onLache: (Int) -> Unit) {
    var held by remember(label, valeur) { mutableStateOf<Float?>(null) }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = text.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
            Text(held?.let { VueSon.volume(it.roundToInt()) } ?: dit, style = text.copy(fontSize = 15.sp, color = if (sourdine && held == null) IgorColors.sourd else IgorColors.texte))
        }
        Slider(
            value = held ?: valeur.toFloat(), onValueChange = { held = it }, valueRange = 0f..100f,
            onValueChangeFinished = { held?.let { onLache(it.roundToInt().coerceIn(0, 100)) }; held = null },
            modifier = Modifier.semantics { contentDescription = label },
            colors = SliderDefaults.colors(thumbColor = IgorColors.texte, activeTrackColor = if (sourdine) IgorColors.sourd else IgorColors.texte,
                inactiveTrackColor = IgorColors.carte2, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        )
    }
}

@Composable
private fun SonPilule(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(IgorColors.carte2)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = text.copy(fontSize = 14.sp), maxLines = 1) }
}

/**
 * « Son du salon »: the television's volume (sent when the finger lets go,
 * as the music's), Bluetooth on or off, « Appairer », « Déconnecter », and
 * the device connected. A missing entity hides its control; one not
 * answering greys it.
 */
@Composable
private fun SoundEntitesView(card: SoundCard, env: CardEnv) {
    val view = LocalView.current
    val look = soundLook(card, env.states)
    Frame(card.title) {
        if (look.volumePresence != Presence.Absent) {
            val o = look.volume
            var held by remember(card.volume, o?.value) { mutableStateOf<Float?>(null) }
            val shown = o?.let { soundVolumeText(it, held ?: it.value) } ?: "injoignable"
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Volume", style = text.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
                Text(shown, style = text.copy(fontSize = 15.sp, color = if (o == null) IgorColors.sourd else IgorColors.texte))
            }
            if (o != null) {
                val steps = (((o.max - o.min) / o.step).roundToInt() - 1).coerceIn(0, 200)
                Slider(
                    value = held ?: o.value, onValueChange = { held = it }, valueRange = o.min..o.max,
                    steps = if (steps <= 100) steps else 0,
                    onValueChangeFinished = { held?.let { env.onCall(o.call(it)) }; held = null },
                    modifier = Modifier.semantics { contentDescription = "Volume" },
                    colors = SliderDefaults.colors(thumbColor = IgorColors.texte, activeTrackColor = IgorColors.texte, inactiveTrackColor = IgorColors.carte2,
                        activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                )
            } else {
                Box(Modifier.fillMaxWidth().padding(vertical = 18.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.carte2))
            }
        }
        if (look.bluetoothPresence != Presence.Absent) {
            val on = look.bluetoothOn
            val call = look.bluetoothCall
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2)
                    .alpha(if (call == null) .45f else 1f)
                    .semantics { stateDescription = if (on) "oui" else "non" }
                    .clickable(enabled = call != null, role = Role.Switch) { call?.let { Haptics.touch(view); env.onCall(it) } }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Bluetooth", style = text.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
                Box(Modifier.width(40.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (on) IgorColors.texte else IgorColors.trait).padding(3.dp),
                    contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(if (on) IgorColors.fond else IgorColors.sourd))
                }
            }
        }
        val buttons = listOfNotNull(
            Triple("Appairer", look.pairCall, look.pairPresence).takeIf { look.pairPresence != Presence.Absent },
            Triple("Déconnecter", look.disconnectCall, look.disconnectPresence).takeIf { look.disconnectPresence != Presence.Absent },
        )
        if (buttons.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            buttons.forEach { (label, call, _) -> SoundButton(label, call != null, Modifier.weight(1f)) { call?.let { Haptics.touch(view); env.onCall(it) } } }
        }
        Text(
            look.device, style = text.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun SoundButton(label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2).alpha(if (enabled) 1f else .45f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = text.copy(fontSize = 14.sp), maxLines = 1) }
}
