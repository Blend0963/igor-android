package work.igor.telephone

import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.defileSansCouper
import work.igor.theme.fondDePageIgor
import work.igor.theme.verre
import work.igor.telephone.coeur.plein
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.AdminDevice
import work.igor.commun.AdminRole
import work.igor.commun.DeviceGesture
import work.igor.commun.DeviceList
import work.igor.commun.DeviceStatus
import work.igor.commun.Garde
import work.igor.commun.LockMode
import work.igor.commun.LockRules
import work.igor.commun.Outcome
import work.igor.commun.PairingCode
import work.igor.commun.SiteException
import java.io.IOException

/*
 * « Appareils » dans les réglages (téléphone administrateur seulement ;
 * contrat § 8, cartes-apk.md « Ajout ») : la liste, l'ajout (nom, rôle), le code
 * à saisir sur l'autre appareil, la confirmation après comparaison des
 * empreintes, déverrouiller, révoquer, la notification d'essai.
 * Garde-fou : le verrou est un choix (6 décembre) ; s'il est réglé, chaque
 * geste le redemande ; sinon, une confirmation à l'écran (LockRules.garde).
 * Le site garde ses propres garde-fous (signature de l'appareil, rôle administrateur).
 */

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** Ce que l'écran montre (lu par [DevicesPage] ; tel quel dans les captures). */
data class DevicesUi(
    /** Un verrou est réglé (code ou empreinte) : il est redemandé à chaque geste ; sinon une confirmation à l'écran. */
    val lockSet: Boolean,
    val list: DeviceList? = null,
    /** Cet appareil-ci (« vous »). */
    val me: String? = null,
    /** L'heure du site, pour « vu il y a » et l'expiration du code. */
    val now: Long = 0,
    val problem: String? = null,
    /** Une phrase après un geste (fait, ou refusé). */
    val said: String? = null,
    val busy: Boolean = false,
    val adding: Boolean = false,
    val name: String = "",
    val role: String? = null,
    val code: PairingCode? = null,
    /** L'appareil dont la révocation attend un second toucher. */
    val revoking: String? = null,
)

class DevicesActions(
    val onBack: () -> Unit = {},
    val onChooseLock: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onName: (String) -> Unit = {},
    val onRole: (String) -> Unit = {},
    val onMakeCode: () -> Unit = {},
    val onCloseCode: () -> Unit = {},
    val onGesture: (DeviceGesture, AdminDevice) -> Unit = { _, _ -> },
)

/** « il y a 3 min », « il y a 2 h », « il y a 4 j ». */
fun agoText(at: Long?, now: Long): String {
    if (at == null) return "jamais vu"
    val s = ((now - at) / 1000).coerceAtLeast(0)
    return when {
        s < 60 -> "vu à l'instant"
        s < 3600 -> "vu il y a ${s / 60} min"
        s < 86_400 -> "vu il y a ${s / 3600} h"
        else -> "vu il y a ${s / 86_400} j"
    }
}

@Composable
fun DevicesView(ui: DevicesUi, actions: DevicesActions) {
    Column(Modifier.fillMaxSize().fondDePageIgor().margeHaut().margeBas().auDessusDuClavier(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().defileSansCouper().padding(16.dp)) {
            Text("‹  Appareils", style = style.copy(fontSize = 20.sp), modifier = Modifier.clickable(role = Role.Button, onClick = actions.onBack).padding(vertical = 8.dp))
            Text("Si vous avez mis un verrou, il vous est redemandé à chaque geste ; sinon, une confirmation à l'écran.",
                style = style.copy(color = IgorColors.sourd, fontSize = 13.sp), modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
            ui.said?.let { Text(it, style = style.copy(color = IgorColors.ambre, fontSize = 14.sp), modifier = Modifier.padding(vertical = 6.dp)) }
            ui.problem?.let { Text(it, style = style.copy(color = IgorColors.ambre, fontSize = 15.sp), modifier = Modifier.padding(vertical = 6.dp)) }

            val code = ui.code
            when {
                code != null -> CodeShown(code, ui, actions)
                ui.adding -> Adding(ui, actions)
                else -> Big("Ajouter un appareil", actions.onAdd, enabled = !ui.busy && ui.list != null)
            }

            val list = ui.list
            if (list == null && ui.problem == null) Text("Lecture…", style = style.copy(color = IgorColors.sourd, fontSize = 14.sp), modifier = Modifier.padding(top = 16.dp))
            list?.devices?.sortedBy { it.status.ordinal }?.forEach { d -> DeviceRow(d, ui, actions) }
            Spacer(Modifier.height(14.dp))
            Text("Actualiser", style = style.copy(color = IgorColors.pale, fontSize = 15.sp),
                modifier = Modifier.clickable(role = Role.Button, onClick = actions.onRefresh).padding(vertical = 12.dp))
        }
    }
}

@Composable
private fun Adding(ui: DevicesUi, actions: DevicesActions) {
    Card {
        Text("Nouvel appareil", style = style.copy(color = IgorColors.pale, fontSize = 13.sp))
        OutlinedTextField(
            value = ui.name, onValueChange = actions.onName, singleLine = true,
            label = { Text("Nom (par exemple « Tablette du salon »)", fontFamily = Barlow) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            textStyle = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 17.sp),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = IgorColors.pale, unfocusedBorderColor = IgorColors.trait,
                focusedLabelColor = IgorColors.pale, unfocusedLabelColor = IgorColors.sourd, cursorColor = IgorColors.texte,
            ),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Text("Rôle", style = style.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(top = 12.dp))
        ui.list?.roles?.forEach { r -> RoleChoice(r, r.name == ui.role && !r.pairedFromSite) { actions.onRole(r.name) } }
        Spacer(Modifier.height(12.dp))
        Big("Créer le code", actions.onMakeCode, enabled = !ui.busy && ui.name.isNotBlank() && ui.role != null)
    }
}

@Composable
private fun RoleChoice(r: AdminRole, on: Boolean, onClick: () -> Unit) {
    // Un rôle administrateur s'appaire depuis la page Appareils du site : grisé ici (le site le refuserait).
    val offered = !r.pairedFromSite
    Row(
        Modifier.padding(top = 6.dp).fillMaxWidth()
            // Croquis 175 : le choix retenu est un verre allumé, plus un aplat ivoire.
            .then(if (on) Modifier.verre(12.dp, allume = IgorColors.ambre) else Modifier.clip(RoundedCornerShape(12.dp)).background(IgorColors.carte2))
            .clickable(enabled = offered, role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(r.name, style = style.copy(fontSize = 15.sp, color = if (on) IgorColors.ambre else if (offered) IgorColors.texte else IgorColors.sourd), modifier = Modifier.weight(1f))
        if (!offered) Text("à appairer depuis la page Appareils du site", style = style.copy(fontSize = 13.sp, color = IgorColors.sourd))
    }
}

@Composable
private fun CodeShown(code: PairingCode, ui: DevicesUi, actions: DevicesActions) {
    Card {
        Text("Code à saisir sur l'autre appareil", style = style.copy(color = IgorColors.pale, fontSize = 13.sp))
        Text(code.code.chunked(3).joinToString(" "), style = style.copy(fontSize = 34.sp, fontWeight = FontWeight.Medium, letterSpacing = 2.sp), modifier = Modifier.padding(vertical = 8.dp))
        val left = ((code.expires - ui.now) / 60_000).coerceAtLeast(0)
        Text(if (code.expires <= ui.now) "Expiré : créez-en un autre." else "Valable encore ${if (left < 1) "moins d'une" else left} min.",
            style = style.copy(color = IgorColors.sourd, fontSize = 13.sp))
        Text("Une fois saisi, l'appareil apparaît « en attente » ci-dessous : comparez son empreinte avec celle qu'il affiche, puis confirmez.",
            style = style.copy(color = IgorColors.pale, fontSize = 14.sp), modifier = Modifier.padding(top = 8.dp))
        Text("Fermer", style = style.copy(color = IgorColors.pale, fontSize = 15.sp),
            modifier = Modifier.clickable(role = Role.Button, onClick = actions.onCloseCode).padding(top = 10.dp, bottom = 2.dp))
    }
}

@Composable
private fun DeviceRow(d: AdminDevice, ui: DevicesUi, actions: DevicesActions) {
    val self = d.isMe(ui.me)
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(d.name + if (self) " (cet appareil)" else "", style = style.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
            Text(d.status.text, style = style.copy(fontSize = 13.sp, color = when (d.status) {
                DeviceStatus.Pending -> IgorColors.ambre; DeviceStatus.Active -> IgorColors.pale; DeviceStatus.Revoked -> IgorColors.sourd
            }))
        }
        val admin = ui.list?.roles?.firstOrNull { it.name == d.role }?.admin == true
        Text("Rôle : ${d.role}" + (if (admin) " · tous les droits" else "") + " · " + agoText(d.seen, ui.now),
            style = style.copy(color = IgorColors.sourd, fontSize = 13.sp), modifier = Modifier.padding(top = 2.dp))
        d.reported?.let { r ->
            val parts = listOfNotNull(
                r.battery?.let { "batterie $it %" + if (r.charging == true) " (en charge)" else "" },
                r.screenOn?.let { if (it) "écran allumé" else "écran éteint" },
            )
            if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = style.copy(color = IgorColors.sourd, fontSize = 13.sp))
        }
        if (d.capacites.isNotEmpty()) Text("Capacités : " + d.capacites.joinToString(", ") { it.replace('_', ' ') },
            style = style.copy(color = IgorColors.sourd, fontSize = 13.sp))
        if (d.locked) Text("Alarme bloquée : trois codes faux." + if (self) " À débloquer depuis un autre appareil administrateur ou depuis le site." else "", style = style.copy(color = IgorColors.ambre, fontSize = 13.sp))
        if (d.status == DeviceStatus.Pending) {
            Text("Empreinte", style = style.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
            Text(d.fingerprint, style = style.copy(fontSize = 24.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp))
            Text("La même que celle affichée sur l'appareil ? Sinon, ne confirmez pas.", style = style.copy(color = IgorColors.pale, fontSize = 13.sp))
        }
        if (d.status == DeviceStatus.Pending && admin) Text("Un appareil administrateur se confirme depuis la page Appareils du site.",
            style = style.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 6.dp))
        if (d.status != DeviceStatus.Revoked) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val go = { g: DeviceGesture -> { actions.onGesture(g, d) } }
            if (d.status == DeviceStatus.Pending && !admin) Small("Confirmer", !ui.busy, go(DeviceGesture.Confirm))
            if (d.locked && !self) Small("Déverrouiller", !ui.busy, go(DeviceGesture.Unlock))
            if (d.status == DeviceStatus.Active) Small("Essai", !ui.busy, go(DeviceGesture.Test))
            Small(if (ui.revoking == d.id) "Révoquer vraiment ?" else "Révoquer", !ui.busy, go(DeviceGesture.Revoke), warn = true)
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().verre(16.dp).padding(14.dp)) { content() }
}

@Composable
private fun Big(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    // Croquis 175 : LE bouton plein de l'écran, ambre et en relief ; hors service, un simple relief.
    Text(label, style = style.copy(fontSize = 16.sp, color = if (enabled) work.igor.theme.Teintes.encre else IgorColors.sourd, fontWeight = FontWeight.Medium),
        modifier = Modifier.padding(top = 10.dp).fillMaxWidth().then(if (enabled) Modifier.plein(24.dp) else Modifier.verre(24.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 13.dp))
}

@Composable
private fun Small(label: String, enabled: Boolean, onClick: () -> Unit, warn: Boolean = false) {
    Text(label, style = style.copy(fontSize = 14.sp, color = if (!enabled) IgorColors.sourd else if (warn) IgorColors.ambre else IgorColors.texte),
        modifier = Modifier.verre(16.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp))
}

/**
 * L'écran vivant : lit la liste, et ne fait chaque geste qu'après le verrou
 * redemandé ([askLock] : l'empreinte d'Android, ou le code sur [CodePad]).
 */
@Composable
fun DevicesPage(activity: FragmentActivity, onBack: () -> Unit, onChooseLock: () -> Unit) {
    val scope = rememberCoroutineScope()
    var ui by remember { mutableStateOf(DevicesUi(lockSet = AppLock.mode(activity) != LockMode.None)) }
    /** Le geste qui attend le code (verrou « code »). */
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    /** Le geste qui attend sa confirmation à l'écran (sans verrou) : la question, puis le geste. */
    var confirming by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    fun now() = House.client(activity)?.siteNow() ?: System.currentTimeMillis()

    suspend fun <T> call(block: suspend (work.igor.commun.SiteClient) -> T): Result<T> {
        val c = Site.client(activity) ?: return Result.failure(SiteException(0, "Ce téléphone n'est pas appairé."))
        return try {
            Result.success(block(c))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SiteException) {
            Result.failure(e)
        } catch (_: IOException) {
            Result.failure(SiteException(0, "Le site ne répond pas."))
        } catch (_: Exception) {
            Result.failure(SiteException(0, "Réponse du site illisible."))
        } finally {
            Site.keep(activity, c)
        }
    }

    fun refresh() {
        scope.launch {
            call { it.appareils() }.fold(
                { ui = ui.copy(list = it, problem = null, me = Store(activity).saved?.deviceId, now = now()) },
                { ui = ui.copy(problem = it.message, now = now()) },
            )
        }
    }

    /** La garde, à chaque geste (jamais retenue d'un geste à l'autre) : le verrou s'il est réglé, sinon une confirmation. */
    fun askLock(question: String, dejaConfirme: Boolean = false, then: () -> Unit) {
        ui = ui.copy(lockSet = AppLock.mode(activity) != LockMode.None)
        when (LockRules.garde(AppLock.mode(activity), dejaConfirme)) {
            Garde.Empreinte -> AppLock.askBiometric(activity, then) { ui = ui.copy(said = it) }
            Garde.Code -> pending = then
            Garde.Confirmation -> confirming = question to then
            Garde.Passe -> then()
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val waiting = pending
    if (waiting != null) {
        LockAgain(activity, onOpen = { pending = null; waiting() }, onCancel = { pending = null })
        return
    }
    val asked = confirming
    if (asked != null) {
        ConfirmeGeste(asked.first, onOui = { confirming = null; asked.second() }, onNon = { confirming = null; ui = ui.copy(said = "Rien n'a été fait.") })
        return
    }
    BackHandler { onBack() }
    DevicesView(ui, DevicesActions(
        onBack = onBack,
        onChooseLock = onChooseLock,
        onRefresh = { ui = ui.copy(said = null); refresh() },
        onAdd = { ui = ui.copy(adding = true, name = "", role = null, said = null) },
        onName = { ui = ui.copy(name = it.take(60)) },
        onRole = { ui = ui.copy(role = it) },
        onMakeCode = {
            val name = ui.name
            val role = ui.role ?: return@DevicesActions
            askLock("Créer un code d'appairage pour « ${name.ifBlank { "le nouvel appareil" }} » ?") {
                ui = ui.copy(busy = true)
                scope.launch {
                    call { it.appareilCode(name, role) }.fold(
                        { ui = ui.copy(busy = false, adding = false, code = it, said = null, now = now()) },
                        { ui = ui.copy(busy = false, said = it.message) },
                    )
                }
            }
        },
        onCloseCode = { ui = ui.copy(code = null); refresh() },
        onGesture = { g, d ->
            // Révoquer : un second toucher d'abord.
            if (g == DeviceGesture.Revoke && ui.revoking != d.id) { ui = ui.copy(revoking = d.id); return@DevicesActions }
            val question = when (g) {
                DeviceGesture.Confirm -> "Confirmer « ${d.name} » ?"
                DeviceGesture.Unlock -> "Déverrouiller « ${d.name} » ?"
                DeviceGesture.Revoke -> "Révoquer « ${d.name} » ?"
                DeviceGesture.Test -> "Envoyer une notification d'essai à « ${d.name} » ?"
            }
            // Révoquer a déjà eu son second toucher : c'est sa confirmation.
            askLock(question, dejaConfirme = g == DeviceGesture.Revoke) {
                ui = ui.copy(busy = true, revoking = null)
                scope.launch {
                    val r = call { it.appareilGeste(g, d.id) }.getOrElse { Outcome.Failed(it.message ?: "Le site ne répond pas.") }
                    ui = ui.copy(busy = false, said = when (r) {
                        Outcome.Done -> when (g) {
                            DeviceGesture.Confirm -> "${d.name} est confirmé."
                            DeviceGesture.Unlock -> "${d.name} est déverrouillé."
                            DeviceGesture.Revoke -> "${d.name} est révoqué."
                            DeviceGesture.Test -> "Notification d'essai envoyée à ${d.name}."
                        }
                        is Outcome.Failed -> r.reason
                    })
                    refresh()
                }
            }
        },
    ))
}

/** Le code de l'application, redemandé pour un geste (sans rien ouvrir d'autre) ; aussi pour les réglages d'Igor. */
@Composable
internal fun LockAgain(activity: FragmentActivity, onOpen: () -> Unit, onCancel: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    BackHandler { onCancel() }
    CodePad(
        title = "Votre code, pour ce geste",
        typed = typed,
        length = AppLock.codeLength(activity),
        message = message,
        onDigit = { d ->
            if (checking) return@CodePad
            typed += d
            if (typed.length >= AppLock.codeLength(activity)) {
                val code = typed
                checking = true
                scope.launch {
                    val r = withContext(Dispatchers.Default) { AppLock.tryCode(activity, code) }
                    typed = ""
                    checking = false
                    when (r) {
                        AppLock.Tried.Open -> onOpen()
                        is AppLock.Tried.Wrong -> { Haptics.refused(activity.window.decorView); message = if (r.waitMs > 0) "Code faux. Attendez ${r.waitMs / 1000} s." else "Code faux." }
                        is AppLock.Tried.Wait -> message = "Attendez encore ${r.ms / 1000 + 1} s."
                    }
                }
            }
        },
        onErase = { typed = typed.dropLast(1) },
    )
}
