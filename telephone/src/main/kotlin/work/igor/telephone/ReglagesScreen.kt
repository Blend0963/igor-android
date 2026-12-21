package work.igor.telephone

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import work.igor.commun.KeyState
import work.igor.commun.Garde
import work.igor.commun.LockMode
import work.igor.commun.LockRules
import work.igor.commun.ReglagesWire
import work.igor.commun.ServiceKey
import work.igor.commun.SiteException
import java.io.IOException

/*
 * « Réglages d'Igor » (téléphone administrateur seulement ; plan
 * 2026-12-03-reglages-cles) : la rubrique « Clés des services ». Les clés sont
 * écrites seulement : l'écran montre « réglée » ou « pas réglée », jamais la
 * valeur. Garde-fous : le verrou est un choix (6 décembre) ; s'il est réglé, il
 * est redemandé avant chaque envoi, sinon une confirmation à l'écran (LockRules.garde) ; la valeur saisie quitte l'état dès qu'on touche « Envoyer » (elle ne
 * vit plus que le temps du verrou et de la requête), n'est jamais journalisée
 * ni gardée (pas d'état sauvegardé, pas de toString qui la montre).
 */

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** Un envoi qui attend le verrou : la clé, et sa nouvelle valeur (null : effacer). Jamais montré. */
class KeySending(val name: String, val value: String?) {
    override fun toString() = "KeySending($name, ${if (value == null) "effacer" else "remplacer"})"
}

/** Ce que l'écran montre (lu par [ReglagesPage] ; tel quel dans les captures et les essais). */
data class ReglagesUi(
    /** Un verrou est réglé (code ou empreinte) : il est redemandé à chaque envoi ; sinon une confirmation à l'écran. */
    val lockSet: Boolean,
    val keys: List<ServiceKey>? = null,
    val problem: String? = null,
    /** Une phrase après un envoi (fait, ou refusé). */
    val said: String? = null,
    val busy: Boolean = false,
    /** La clé dont le champ « Remplacer » est ouvert. */
    val editing: String? = null,
    /** Ce qui est tapé dans ce champ : vidé dès l'envoi. */
    val typed: String = "",
    /** La clé dont l'effacement attend la confirmation. */
    val clearing: String? = null,
    /** « Overpass de la maison » (croquis 157, planche C), lecture seule ; absent si le site ne le donne pas. */
    val overpass: work.igor.commun.PresentationOverpass? = null,
) {
    /** Jamais la valeur tapée (un journal, une trace d'erreur). */
    override fun toString() = "ReglagesUi(lockSet=$lockSet, keys=$keys, problem=$problem, said=$said, busy=$busy, editing=$editing, " +
        "typed=${if (typed.isEmpty()) "vide" else "masqué"}, clearing=$clearing, overpass=${overpass != null})"

    private fun label(name: String) = keys?.firstOrNull { it.name == name }?.label ?: name

    /** « Remplacer » : le champ s'ouvre, vide. */
    fun replace(name: String) = copy(editing = name, typed = "", clearing = null, said = null)

    fun type(text: String) = if (editing == null) this else copy(typed = text)

    /** « Annuler » : rien n'est gardé. */
    fun cancel() = copy(editing = null, typed = "", clearing = null)

    /** « Effacer » : une confirmation d'abord. */
    fun askClear(name: String) = copy(clearing = name, editing = null, typed = "", said = null)

    /**
     * « Envoyer » : une valeur que le site refuserait reste dans le champ (pour la
     * corriger), avec la raison ; sinon elle quitte l'état tout de suite et part
     * vers le verrou, puis le site.
     */
    fun send(): Pair<ReglagesUi, KeySending?> {
        val name = editing ?: return this to null
        ReglagesWire.problem(name, typed)?.let { return copy(said = it) to null }
        return copy(editing = null, typed = "", said = null) to KeySending(name, typed)
    }

    /** « Effacer vraiment » : l'effacement part vers le verrou, puis le site. */
    fun confirmClear(): Pair<ReglagesUi, KeySending?> {
        val name = clearing ?: return this to null
        return copy(clearing = null, said = null) to KeySending(name, null)
    }

    /** Le verrou n'a pas été ouvert : rien n'est parti, rien n'est gardé. */
    fun notSent(why: String? = null) = copy(busy = false, said = why ?: "Rien n'a été envoyé.")

    fun sending() = copy(busy = true)

    /** Le site a répondu : l'état de la clé, jamais sa valeur. */
    fun sent(s: KeyState, erased: Boolean) = copy(
        busy = false,
        keys = keys?.map { if (it.name == s.name) it.copy(set = s.set) else it },
        said = "${label(s.name)} : clé ${if (erased) "effacée" else "remplacée"}.",
    )

    fun failed(why: String) = copy(busy = false, said = why)
}

class ReglagesActions(
    val onBack: () -> Unit = {},
    val onChooseLock: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onReplace: (String) -> Unit = {},
    val onType: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onClear: (String) -> Unit = {},
    val onConfirmClear: () -> Unit = {},
)

@Composable
fun ReglagesView(ui: ReglagesUi, actions: ReglagesActions) {
    Column(Modifier.fillMaxSize().background(IgorColors.fond).statusBarsPadding().navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("‹  Réglages d'Igor", style = style.copy(fontSize = 20.sp), modifier = Modifier.clickable(role = Role.Button, onClick = actions.onBack).padding(vertical = 8.dp))
            ui.said?.let { Text(it, style = style.copy(color = IgorColors.ambre, fontSize = 14.sp), modifier = Modifier.padding(vertical = 6.dp)) }
            ui.problem?.let { Text(it, style = style.copy(color = IgorColors.ambre, fontSize = 15.sp), modifier = Modifier.padding(vertical = 6.dp)) }

            ui.overpass?.let { CarteOverpass(it) }

            Text("Clés des services", style = style.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(top = 14.dp))
            Text("Écrites seulement : Igor ne les montre jamais, même ici. Si vous avez mis un verrou, il vous est redemandé à chaque envoi.",
                style = style.copy(color = IgorColors.sourd, fontSize = 13.sp), modifier = Modifier.padding(top = 2.dp))

            val keys = ui.keys
            if (keys == null && ui.problem == null) Text("Lecture…", style = style.copy(color = IgorColors.sourd, fontSize = 14.sp), modifier = Modifier.padding(top = 16.dp))
            if (keys != null) ReglagesWire.groups(keys).forEach { (group, list) ->
                Text(group, style = style.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(top = 18.dp, bottom = 2.dp))
                list.forEach { KeyRow(it, ui, actions) }
            }
            Spacer(Modifier.height(14.dp))
            Text("Actualiser", style = style.copy(color = IgorColors.pale, fontSize = 15.sp),
                modifier = Modifier.clickable(role = Role.Button, onClick = actions.onRefresh).padding(vertical = 12.dp))
        }
    }
}

@Composable
private fun KeyRow(k: ServiceKey, ui: ReglagesUi, actions: ReglagesActions) {
    Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(IgorColors.carte).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(k.label, style = style.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
            Text(if (k.set) "réglée" else "pas réglée", style = style.copy(fontSize = 13.sp, color = if (k.set) IgorColors.pale else IgorColors.sourd))
        }
        when {
            ui.editing == k.name -> {
                OutlinedTextField(
                    value = ui.typed, onValueChange = actions.onType, singleLine = true,
                    label = { Text("Nouvelle valeur", fontFamily = Barlow) },
                    // Masquée, et le clavier ne l'apprend pas (type « mot de passe »).
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    textStyle = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 17.sp),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IgorColors.pale, unfocusedBorderColor = IgorColors.trait,
                        focusedLabelColor = IgorColors.pale, unfocusedLabelColor = IgorColors.sourd, cursorColor = IgorColors.texte,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyPill("Envoyer", !ui.busy && ui.typed.isNotEmpty(), actions.onSend)
                    KeyPill("Annuler", true, actions.onCancel)
                }
            }
            ui.clearing == k.name -> {
                Text("Effacer cette clé ? Le service qui s'en sert s'arrêtera.", style = style.copy(color = IgorColors.pale, fontSize = 14.sp), modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyPill("Effacer vraiment", !ui.busy, actions.onConfirmClear, warn = true)
                    KeyPill("Annuler", true, actions.onCancel)
                }
            }
            else -> Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyPill("Remplacer", !ui.busy, { actions.onReplace(k.name) })
                if (k.set) KeyPill("Effacer", !ui.busy, { actions.onClear(k.name) }, warn = true)
            }
        }
    }
}

@Composable
private fun KeyWide(label: String, onClick: () -> Unit) {
    Text(label, style = style.copy(fontSize = 16.sp, color = IgorColors.fond, fontWeight = FontWeight.Medium),
        modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(IgorColors.texte)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 13.dp))
}

@Composable
private fun KeyPill(label: String, enabled: Boolean, onClick: () -> Unit, warn: Boolean = false) {
    Text(label, style = style.copy(fontSize = 14.sp, color = if (!enabled) IgorColors.sourd else if (warn) IgorColors.ambre else IgorColors.texte),
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(IgorColors.carte2)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp))
}

/**
 * L'écran vivant : lit les clés, et n'envoie qu'après le verrou redemandé
 * ([askLock] : l'empreinte d'Android, ou le code sur [LockAgain]). Rien n'est
 * journalisé ; l'état n'est pas sauvegardé (remember, pas rememberSaveable).
 */
@Composable
fun ReglagesPage(activity: FragmentActivity, onBack: () -> Unit, onChooseLock: () -> Unit) {
    val scope = rememberCoroutineScope()
    var ui by remember { mutableStateOf(ReglagesUi(lockSet = AppLock.mode(activity) != LockMode.None)) }
    /** L'envoi qui attend le code (verrou « code ») ; oublié s'il est annulé. */
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    /** L'envoi qui attend sa confirmation à l'écran (sans verrou) ; oublié s'il est annulé. */
    var confirming by remember { mutableStateOf<KeySending?>(null) }
    // Pas de capture d'écran ni d'aperçu dans les applications récentes tant que cet écran est ouvert (on y tape des clés).
    DisposableEffect(activity) {
        activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }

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
            call { it.reglagesCles() }.fold(
                { ui = ui.copy(keys = it, problem = null) },
                { ui = ui.copy(problem = it.message) },
            )
            // Lecture seule ; un site d'avant la 0.100 répond 404 : la carte reste absente, sans message.
            call { it.etatOverpass() }.onSuccess { e ->
                ui = ui.copy(overpass = work.igor.commun.OverpassWire.presente(e, java.time.LocalDate.now()))
            }
        }
    }

    fun go(s: KeySending) {
        ui = ui.sending()
        scope.launch {
            call { it.reglageCle(s.name, s.value) }.fold(
                { ui = ui.sent(it, erased = s.value == null) },
                { ui = ui.failed(it.message ?: "Le site ne répond pas.") },
            )
        }
    }

    /**
     * La garde, avant chaque envoi (jamais retenue d'un envoi à l'autre) : le verrou s'il est réglé ; sinon une
     * confirmation à l'écran, sauf pour l'effacement, déjà confirmé (« Effacer vraiment »).
     */
    fun askLock(s: KeySending) {
        ui = ui.copy(lockSet = AppLock.mode(activity) != LockMode.None)
        when (LockRules.garde(AppLock.mode(activity), dejaConfirme = s.value == null)) {
            Garde.Empreinte -> AppLock.askBiometric(activity, { go(s) }) { ui = ui.notSent(it) }
            Garde.Code -> pending = { go(s) }
            Garde.Confirmation -> confirming = s
            Garde.Passe -> go(s)
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val waiting = pending
    if (waiting != null) {
        LockAgain(activity, onOpen = { pending = null; waiting() }, onCancel = { pending = null; ui = ui.notSent() })
        return
    }
    val asked = confirming
    if (asked != null) {
        val nom = ui.keys?.firstOrNull { it.name == asked.name }?.label ?: asked.name
        ConfirmeGeste("Envoyer la nouvelle clé de « $nom » ?", onOui = { confirming = null; go(asked) }, onNon = { confirming = null; ui = ui.notSent() })
        return
    }
    BackHandler { onBack() }
    ReglagesView(ui, ReglagesActions(
        onBack = onBack,
        onChooseLock = onChooseLock,
        onRefresh = { ui = ui.copy(said = null); refresh() },
        onReplace = { ui = ui.replace(it) },
        onType = { ui = ui.type(it) },
        onSend = { val (next, s) = ui.send(); ui = next; s?.let(::askLock) },
        onCancel = { ui = ui.cancel() },
        onClear = { ui = ui.askClear(it) },
        onConfirmClear = { val (next, s) = ui.confirmClear(); ui = next; s?.let(::askLock) },
    ))
}
