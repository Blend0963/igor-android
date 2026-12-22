package work.igor.telephone.actions

import work.igor.theme.defileSansCouper
import work.igor.theme.fondIgor
import work.igor.theme.verre
import work.igor.telephone.coeur.plein
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.commun.CallInfo
import work.igor.commun.CallKind
import work.igor.commun.CallLogEntry
import work.igor.commun.CallStatus
import work.igor.commun.Contact
import work.igor.commun.DeviceRules
import work.igor.commun.MediaCommand
import work.igor.commun.MediaInfo
import work.igor.commun.PhoneAction
import work.igor.commun.Results
import work.igor.telephone.Barlow
import work.igor.telephone.IgorColors
import work.igor.telephone.Site
import work.igor.telephone.Store
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** Ce que montre l'écran « Téléphone » de l'autoradio. */
data class CarPhoneUi(
    val call: CallInfo? = null,
    val media: MediaInfo? = null,
    val query: String = "",
    val contacts: List<Contact>? = null,
    val recent: List<CallLogEntry>? = null,
    /** « Appeler Paul ? » : le nom et le numéro, en attente du second geste. */
    val confirm: Pair<String, String>? = null,
    val message: String? = null,
    /** Le message est un refus du site dit tel quel (le téléphone n'est pas dans la voiture) : montré discrètement. */
    val quiet: Boolean = false,
)

class CarPhoneActions(
    val onQuery: (String) -> Unit = {},
    val onPick: (name: String, number: String) -> Unit = { _, _ -> },
    val onConfirm: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onAnswer: () -> Unit = {},
    val onHangUp: () -> Unit = {},
    val onMedia: (MediaCommand) -> Unit = {},
    val onBack: () -> Unit = {},
)

/**
 * L'écran « Téléphone » de l'autoradio (contrat § 5) : l'appel en cours
 * (Répondre, Raccrocher, gros boutons), la musique, la recherche d'un contact
 * et l'appel en deux temps (« Appeler Paul ? »), les derniers appels. Paysage,
 * 1024×600 et 1280×720 (853×480 dp, le plus serré).
 */
@Composable
fun CarPhoneView(ui: CarPhoneUi, actions: CarPhoneActions) {
    Box(Modifier.fillMaxSize().fondIgor()) {
        Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Text("‹  Téléphone", style = style.copy(fontSize = 22.sp), modifier = Modifier.clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = actions.onBack).padding(vertical = 6.dp, horizontal = 4.dp))
                Spacer(Modifier.height(10.dp))
                CallCard(ui.call, actions)
                Spacer(Modifier.height(12.dp))
                MediaCard(ui.media, actions)
                Spacer(Modifier.weight(1f))
                Text("Le son de l'appel passe par le Bluetooth de l'autoradio.", style = style.copy(color = IgorColors.sourd, fontSize = 13.sp))
            }
            Column(Modifier.weight(1.15f).fillMaxHeight()) {
                Search(ui.query, actions.onQuery)
                ui.message?.let { Text(it, style = style.copy(color = if (ui.quiet) IgorColors.pale else IgorColors.ambre, fontSize = if (ui.quiet) 14.sp else 15.sp), modifier = Modifier.padding(top = 8.dp)) }
                Column(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp).defileSansCouper()) {
                    val found = ui.contacts
                    if (ui.query.isNotBlank() && found != null) {
                        if (found.isEmpty()) Text("Aucun contact.", style = style.copy(color = IgorColors.pale, fontSize = 16.sp), modifier = Modifier.padding(8.dp))
                        for (c in found) for (n in c.numbers) Entry(c.name, "${n.type} · ${n.number}") { actions.onPick(c.name, n.number) }
                    } else {
                        Text("Derniers appels", style = style.copy(color = IgorColors.pale, fontSize = 14.sp), modifier = Modifier.padding(vertical = 6.dp))
                        val recent = ui.recent
                        if (recent == null) Text("Lecture…", style = style.copy(color = IgorColors.sourd, fontSize = 15.sp))
                        else if (recent.isEmpty()) Text("Aucun.", style = style.copy(color = IgorColors.sourd, fontSize = 15.sp))
                        for (r in recent.orEmpty()) Entry(r.name ?: r.number, "${kind(r.kind)} · ${hour(r.at)}", warn = r.kind == CallKind.Missed) {
                            actions.onPick(r.name ?: r.number, r.number)
                        }
                    }
                }
            }
        }
        ui.confirm?.let { (name, number) ->
            Box(Modifier.fillMaxSize().background(Color(0xE60C0B0A)).clickable(onClick = actions.onCancel), contentAlignment = Alignment.Center) {
                Column(Modifier.verre(20.dp).clickable(interactionSource = null, indication = null) {}.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Appeler $name ?", style = style.copy(fontSize = 30.sp, fontWeight = FontWeight.Medium))
                    if (name != number) Text(number, style = style.copy(color = IgorColors.pale, fontSize = 18.sp), modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Big("Annuler", Sorte.NEUTRE, actions.onCancel)
                        Big("Appeler", Sorte.PLEIN, actions.onConfirm)
                    }
                }
            }
        }
    }
}

@Composable
private fun CallCard(call: CallInfo?, actions: CarPhoneActions) {
    Column(Modifier.fillMaxWidth().verre(18.dp).padding(16.dp)) {
        val who = call?.name ?: call?.number
        when (call?.status) {
            CallStatus.Ringing -> {
                Text("Appel entrant", style = style.copy(color = IgorColors.pale, fontSize = 15.sp))
                Text(who ?: "Numéro masqué", style = style.copy(fontSize = 28.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Big("Répondre", Sorte.PLEIN, actions.onAnswer, Modifier.weight(1f))
                    Big("Raccrocher", Sorte.DANGER, actions.onHangUp, Modifier.weight(1f))
                }
            }
            CallStatus.InCall -> {
                Text("En communication", style = style.copy(color = IgorColors.pale, fontSize = 15.sp))
                Text(who ?: "Appel en cours", style = style.copy(fontSize = 28.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Big("Raccrocher", Sorte.DANGER, actions.onHangUp, Modifier.padding(top = 12.dp).fillMaxWidth())
            }
            else -> Text(if (call == null) "Téléphone : lecture…" else "Aucun appel", style = style.copy(color = IgorColors.pale, fontSize = 18.sp), modifier = Modifier.padding(vertical = 6.dp))
        }
    }
}

@Composable
private fun MediaCard(media: MediaInfo?, actions: CarPhoneActions) {
    Column(Modifier.fillMaxWidth().verre(18.dp).padding(16.dp)) {
        Text(media?.title ?: "Aucune musique", style = style.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(media?.artist, media?.app).joinToString(" · ").ifEmpty { " " }, style = style.copy(color = IgorColors.pale, fontSize = 14.sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Big("Précédent", Sorte.NEUTRE, { actions.onMedia(MediaCommand.Previous) }, Modifier.weight(1f), small = true)
            Big(if (media?.playing == true) "Pause" else "Lecture", Sorte.ALLUME, { actions.onMedia(MediaCommand.Toggle) }, Modifier.weight(1f), small = true)
            Big("Suivant", Sorte.NEUTRE, { actions.onMedia(MediaCommand.Next) }, Modifier.weight(1f), small = true)
        }
    }
}

@Composable
private fun Search(query: String, onQuery: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().height(56.dp).verre(16.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        if (query.isEmpty()) Text("Chercher un contact", style = style.copy(color = IgorColors.sourd, fontSize = 18.sp))
        BasicTextField(query, { onQuery(it.take(60)) }, singleLine = true, textStyle = style.copy(fontSize = 18.sp), cursorBrush = SolidColor(IgorColors.texte),
            modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Entry(title: String, detail: String, warn: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(min = 60.dp).verre(14.dp)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center) {
        Text(title, style = style.copy(fontSize = 18.sp, color = if (warn) IgorColors.ambre else IgorColors.texte), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, style = style.copy(color = IgorColors.pale, fontSize = 13.sp), maxLines = 1)
    }
}

/** Ce qu'est un gros bouton (croquis 175) : en relief, LE bouton plein ambre, allumé (verre ambre : la musique joue), ou le danger en verre rouge. */
private enum class Sorte { NEUTRE, PLEIN, ALLUME, DANGER }

@Composable
private fun Big(label: String, sorte: Sorte, onClick: () -> Unit, modifier: Modifier = Modifier, small: Boolean = false) {
    val fg = when (sorte) { Sorte.NEUTRE -> IgorColors.texte; Sorte.PLEIN -> work.igor.theme.Teintes.encre; Sorte.ALLUME -> IgorColors.ambre; Sorte.DANGER -> work.igor.theme.Teintes.rougeClair }
    val matiere = when (sorte) {
        Sorte.NEUTRE -> Modifier.verre(18.dp)
        Sorte.PLEIN -> Modifier.plein(18.dp)
        Sorte.ALLUME -> Modifier.verre(18.dp, allume = IgorColors.ambre)
        Sorte.DANGER -> Modifier.verre(18.dp, allume = IgorColors.rouge)
    }
    Box(modifier.height(if (small) 56.dp else 72.dp).widthIn(min = if (small) 0.dp else 150.dp)
        .then(matiere).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, style = style.copy(color = fg, fontSize = if (small) 17.sp else 22.sp, fontWeight = FontWeight.Medium), maxLines = 1)
    }
}

private fun kind(k: CallKind) = when (k) {
    CallKind.Incoming -> "reçu"
    CallKind.Outgoing -> "passé"
    CallKind.Missed -> "manqué"
    CallKind.Rejected -> "refusé"
}

private fun hour(at: Long): String = SimpleDateFormat("EEE HH:mm", Locale.FRANCE).format(Date(at))

/** Les mots d'une erreur relayée par le site, pour l'écran de l'autoradio. */
/** Un refus dont le site donne la raison : dit discrètement, ce n'est pas une panne. */
internal fun carQuiet(o: ActionOutcome.Err): Boolean = o.error == ActionError.Refused && o.message != null

internal fun carWords(o: ActionOutcome.Err): String = when (o.error) {
    ActionError.Offline -> "Le téléphone n'est pas joignable (connexion permanente coupée ?)."
    // Le site dit lui-même pourquoi (le téléphone n'est pas dans la voiture) : tel quel.
    ActionError.Refused -> o.message ?: "Sur le téléphone, allumez « Télécommande de l'autoradio » et la capacité demandée."
    ActionError.Timeout -> "Le téléphone ne répond pas."
    ActionError.NotFound -> o.message ?: "Introuvable."
    ActionError.Limit -> "Trop de demandes : un instant."
    ActionError.NoReply -> o.message ?: "Cette application ne permet pas de répondre."
    ActionError.Invalid, ActionError.Failed -> o.message ?: "Le téléphone n'a pas pu le faire."
}

/** L'écran « Téléphone » de l'autoradio, ouvert depuis son tableau (rôle autoradio seulement). */
class CarPhoneActivity : ComponentActivity() {
    private var ui by mutableStateOf(CarPhoneUi())
    private var search: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!DeviceRules.phoneRemote(Store(applicationContext).role) || Store(applicationContext).saved == null) { finish(); return }
        setContent {
            val pushed by RemotePhone.state.collectAsState()
            // L'état poussé par le site (`event: telephone`) remplace celui lu à l'ouverture.
            LaunchedEffect(pushed) { pushed?.let { ui = ui.copy(call = it.call, media = it.media) } }
            CarPhoneView(ui, CarPhoneActions(
                onQuery = ::query,
                onPick = { name, number -> ui = ui.copy(confirm = name to number) },
                onConfirm = {
                    val number = ui.confirm?.second
                    ui = ui.copy(confirm = null)
                    if (number != null) send(PhoneAction.Dial(number)) { ui = ui.copy(message = null) }
                },
                onCancel = { ui = ui.copy(confirm = null) },
                onAnswer = { send(PhoneAction.Pickup()) {} },
                onHangUp = { send(PhoneAction.HangUp) {} },
                onMedia = { c -> send(PhoneAction.Media(c)) { refreshMedia() } },
                onBack = ::finish,
            ))
        }
        send(PhoneAction.CurrentCall) { o -> Results.readCall(o.result)?.let { ui = ui.copy(call = it) } }
        refreshMedia()
        send(PhoneAction.CallLog(8)) { o -> ui = ui.copy(recent = Results.readCallLog(o.result) ?: emptyList()) }
    }

    private fun refreshMedia() = send(PhoneAction.MediaState) { o -> Results.readMedia(o.result)?.let { ui = ui.copy(media = it) } }

    private fun query(q: String) {
        ui = ui.copy(query = q, contacts = if (q.isBlank()) null else ui.contacts)
        search?.cancel()
        if (q.trim().length < 2) return
        search = lifecycleScope.launch {
            delay(400)
            send(PhoneAction.Contacts(q.trim())) { o -> ui = ui.copy(contacts = Results.readContacts(o.result) ?: emptyList()) }
        }
    }

    /** Par le site (`POST /telecommande`), qui relaie au téléphone du propriétaire. */
    private fun send(a: PhoneAction, onOk: (ActionOutcome.Ok) -> Unit) {
        lifecycleScope.launch {
            val c = Site.client(applicationContext) ?: return@launch
            val o = try { c.remote(a) } catch (e: Exception) { ActionOutcome.Err(ActionError.Failed, "Le site ne répond pas.") }
            Site.keep(applicationContext, c)
            when (o) {
                is ActionOutcome.Ok -> onOk(o)
                is ActionOutcome.Err -> {
                    if (a is PhoneAction.Contacts && o.error == ActionError.NotFound) ui = ui.copy(contacts = emptyList())
                    else ui = ui.copy(message = carWords(o), quiet = carQuiet(o))
                }
            }
        }
    }

    companion object {
        fun open(ctx: android.content.Context) = ctx.startActivity(Intent(ctx, CarPhoneActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
