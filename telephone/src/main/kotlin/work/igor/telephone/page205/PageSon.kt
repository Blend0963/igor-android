package work.igor.telephone.page205

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import work.igor.commun.Board
import work.igor.commun.MusicButton
import work.igor.commun.MusicCard
import work.igor.commun.Presence
import work.igor.commun.SoundCard
import work.igor.commun.ecran.RolePage
import work.igor.commun.maquette.PageMaquette
import work.igor.commun.musicCall
import work.igor.commun.nowPlaying
import work.igor.commun.son.ActionBluetooth
import work.igor.commun.son.CibleSon
import work.igor.commun.son.GesteSon
import work.igor.commun.son.VueSon
import work.igor.commun.soundLook
import work.igor.commun.soundVolumeText
import work.igor.commun.volumeCall
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.cards.suisSon
import work.igor.telephone.maquette.TrouMaquette
import work.igor.telephone.maquette.maquetteIci
import work.igor.theme.interrupteur

/*
 * Le son (croquis 205) : la maquette et ce qui joue, les volumes, le casque, tout couper, la musique. Deux chemins, comme la carte
 * « Son du salon » d'avant : celui du site, sinon les entités de la maison. Un volume n'est envoyé qu'au lâcher. Ce que le croquis
 * n'a pas (le volume général, la sortie, le Bluetooth et l'appareil connecté) est gardé : une ligne, et une carte discrète.
 */

/** Une page Son existe si la maison a de quoi la remplir. */
internal fun aDuSon(b: Board?, env: CardEnv): Boolean = env.son != null || b?.views.orEmpty().any { v -> v.cartes().any { it is SoundCard || it is MusicCard } }

@Composable
internal fun PageSon(env: CardEnv, visible: Boolean) {
    val chemins = LocalChemins.current
    val cartes = remember(chemins.board) { chemins.board?.views.orEmpty().flatMap { it.cartes() } }
    val site = env.son?.let { suisSon(it, visible) }; val e = site?.etat
    val ancienne = if (e == null) cartes.filterIsInstance<SoundCard>().firstOrNull()?.let { soundLook(it, env.states) } else null
    val lecteurs = cartes.filterIsInstance<MusicCard>().flatMap { it.players }.distinct().filter { env.states[it] != null }
    val lecteur = lecteurs.firstOrNull { env.states[it]?.state == "playing" } ?: lecteurs.firstOrNull()
    val joue = lecteur?.let { nowPlaying(it, env.states[it]) }
    val maquette = maquetteIci(visible)

    PageObjet(if (maquette == null) null else ({ TrouMaquette(maquette, PageMaquette.SON, env, 480, visible, tuiles = tuilesDuTableau()) })) {
        val lignes = buildList<@Composable () -> Unit> {
            if (joue?.volume != null) add { Volume(Traits205.note, "Musique", joue.title.takeIf { joue.playing }, joue.volume!!.roundToInt(), Tons.violet) { env.onCall(volumeCall(joue.player, it.toFloat())) } }
            if (e?.tele != null) add { Volume(Traits205.film, "Télé", null, e.tele!!, Tons.bleu) { site.agis(GesteSon.Volume(CibleSon.Tele, it)) } }
            ancienne?.volume?.let { o ->
                val large = (o.max - o.min).takeIf { it > 0 } ?: 1f
                add { Volume(Traits205.film, "Télé", null, ((o.value - o.min) / large * 100).roundToInt(), Tons.bleu, dit = { soundVolumeText(o, o.min + it / 100f * large) }) { env.onCall(o.call(o.min + it / 100f * large)) } }
            }
            if (e != null) add { Volume(Traits205.son, "Général", e.sortie.mot, e.general, Tons.gris, if (e.muet) "muet" else null) { site.agis(GesteSon.Volume(CibleSon.General, it)) } }
        }
        if (lignes.isNotEmpty()) Carte { lignes.forEach { it() } }
        else if (lecteur == null) Text(site?.panne ?: "Le son ne répond pas.", style = mots(25, Tons.pale))

        val gestes = buildList<@Composable (Modifier) -> Unit> {
            val appaire: (() -> Unit)? = if (e != null) ({ site.agis(GesteSon.Bluetooth(ActionBluetooth.Appairer)) }) else ancienne?.pairCall?.let { c -> { env.onCall(c) } }
            if (appaire != null) add { m -> Tuile(Traits205.mobile, "Casque", "appairer", m, onClick = appaire) }
            val jouent = lecteurs.filter { env.states[it]?.state == "playing" }
            if (e != null) add { m -> Tuile(if (e.muet) Traits205.lecture else Traits205.pause, if (e.muet) "Remettre" else "Tout couper", "le son", m, couleur = if (e.muet) Tons.ambre else null) { site.agis(GesteSon.Muet(!e.muet)) } }
            else if (lecteurs.isNotEmpty()) add { m -> Tuile(Traits205.pause, "Tout couper", if (jouent.isEmpty()) "rien ne joue" else "mettre en pause", m) { jouent.forEach { env.onCall(musicCall(it, MusicButton.PlayPause)) } } }
            (chemins.va(RolePage.MUSIQUE) ?: chemins.vue { it is MusicCard })?.let { f -> add { m -> Tuile(Traits205.note, "Musique", "ouvrir", m, couleur = Tons.violet, onClick = f) } }
        }
        if (gestes.isNotEmpty()) Grille(3, gestes)

        // Le Bluetooth : allumé ou non, l'appareil connecté, « Déconnecter ».
        if (e != null) Bluetooth(e.bluetoothActif, VueSon.appareil(e), { site.agis(GesteSon.Bluetooth(if (e.bluetoothActif) ActionBluetooth.Eteindre else ActionBluetooth.Allumer)) }, if (e.appareil != null) ({ site.agis(GesteSon.Bluetooth(ActionBluetooth.Deconnecter)) }) else null)
        else if (ancienne != null && ancienne.bluetoothPresence != Presence.Absent) Bluetooth(ancienne.bluetoothOn, ancienne.device, ancienne.bluetoothCall?.let { c -> { env.onCall(c) } }, ancienne.disconnectCall?.let { c -> { env.onCall(c) } })
        if (e != null) site.panne?.let { Text(it, style = mots(22, Tons.ambre)) }
    }
}

/** Un volume : son dessin, son nom, ce qui joue, le nombre ; il suit le doigt et part au lâcher. */
@Composable
private fun Volume(trait: Trait205, nom: String, detail: String?, valeur: Int, couleur: Color, muet: String? = null, dit: (Int) -> String = { "$it" }, onLache: (Int) -> Unit) {
    var tenu by remember(nom, valeur) { mutableStateOf<Float?>(null) }
    val part = tenu ?: (valeur / 100f)
    Row(Modifier.fillMaxWidth().height(112.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u)) {
        BoitePicto(trait, couleur)
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(nom, style = mots(27, Tons.clair), maxLines = 1)
                Text(detail ?: "", style = mots(21, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.u, end = 12.u, bottom = 2.u))
                Text(if (tenu == null && muet != null) muet else dit((part * 100).roundToInt()), style = chiffres(27, if (muet != null && tenu == null) Tons.pale else Tons.clair), maxLines = 1)
            }
            Curseur(part, if (muet != null) Tons.gris else couleur, "Volume, $nom", Modifier.padding(top = 14.u), onChange = { tenu = it }) { v -> tenu = v; onLache((v * 100).roundToInt().coerceIn(0, 100)) }
        }
    }
}

@Composable
private fun Bluetooth(allume: Boolean, appareil: String, onBascule: (() -> Unit)?, onDeconnecte: (() -> Unit)?) = Carte {
    Row(
        Modifier.fillMaxWidth().alpha(if (onBascule == null) .45f else 1f).semantics { stateDescription = if (allume) "oui" else "non" }.interrupteur(allume, actif = onBascule != null) { onBascule?.invoke() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Bluetooth", style = mots(27, Tons.clair, FontWeight.Medium))
            Text(appareil, style = mots(21, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Bascule(allume)
    }
    if (onDeconnecte != null) Pilule("Déconnecter", Modifier.padding(top = 18.u), onClick = onDeconnecte)
}
