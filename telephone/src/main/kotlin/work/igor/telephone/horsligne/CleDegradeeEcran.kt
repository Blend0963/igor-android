package work.igor.telephone.horsligne

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import work.igor.commun.DeviceRules
import work.igor.commun.Garde
import work.igor.commun.LockRules
import work.igor.telephone.AppLock
import work.igor.telephone.ConfirmeGeste
import work.igor.telephone.LockAgain
import work.igor.telephone.coeur.GardeRegle
import work.igor.telephone.coeur.activiteFragment
import work.igor.commun.degrade.ApercuDegrade
import work.igor.telephone.Barlow
import work.igor.telephone.IgorColors

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** Ce que la ligne de la clé montre (jamais la clé) ; [saisie] : le téléphone administrateur peut la remplacer. */
data class CleDegradeeUi(
    val apercu: ApercuDegrade,
    val saisie: Boolean,
    val edition: Boolean = false,
    val tape: String = "",
    val confirmeEffacer: Boolean = false,
    val occupe: Boolean = false,
    val dit: String? = null,
) {
    /** Jamais la clé tapée dans une description (journal, rapport de plantage). */
    override fun toString() =
        "CleDegradeeUi(apercu=$apercu, saisie=$saisie, edition=$edition, tape=${if (tape.isEmpty()) "vide" else "•••"}, confirmeEffacer=$confirmeEffacer, occupe=$occupe, dit=$dit)"
}

class CleDegradeeActions(
    val onRemplacer: () -> Unit = {},
    val onTape: (String) -> Unit = {},
    val onEnvoyer: () -> Unit = {},
    val onAnnuler: () -> Unit = {},
    val onEffacer: () -> Unit = {},
)

/**
 * « Mode dégradé » dans les réglages (conception du 11 décembre 2026) : un champ en écriture seule. L'état (« enregistrée
 * •••• 1234 », « reçue du site », « aucune »), Remplacer (saisie masquée, le clavier ne l'apprend pas) et Effacer ; rien
 * ne permet de relire la clé. L'autoradio et un téléphone non administrateur voient l'état seulement.
 */
@Composable
fun CleDegradeeVue(ui: CleDegradeeUi, actions: CleDegradeeActions) {
    Text("Mode dégradé", style = style.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(top = 22.dp, bottom = 2.dp))
    Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(IgorColors.carte).padding(14.dp)) {
        Text("Clé Mistral du mode dégradé", style = style.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium))
        Text(ui.apercu.texte(), style = style.copy(fontSize = 14.sp, color = if (ui.apercu.sorte == ApercuDegrade.Sorte.AUCUNE) IgorColors.sourd else IgorColors.pale),
            modifier = Modifier.padding(top = 4.dp))
        Text("Quand le site d'Igor ne répond pas, Igor parle depuis l'appareil avec Mistral : sans la maison ni la mémoire, 60 demandes par jour au plus.",
            style = style.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 6.dp))
        if (ui.saisie) {
            when {
                ui.edition -> {
                    OutlinedTextField(
                        value = ui.tape, onValueChange = actions.onTape, singleLine = true,
                        label = { Text("Nouvelle clé", fontFamily = Barlow) },
                        // Masquée, et le clavier ne l'apprend pas (type « mot de passe »).
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                        textStyle = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 17.sp),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = IgorColors.pale, unfocusedBorderColor = IgorColors.trait,
                            focusedLabelColor = IgorColors.pale, unfocusedLabelColor = IgorColors.sourd, cursorColor = IgorColors.texte,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pastille("Envoyer", !ui.occupe && ui.tape.isNotEmpty(), actions.onEnvoyer)
                        Pastille("Annuler", !ui.occupe, actions.onAnnuler)
                    }
                }
                else -> Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pastille("Remplacer", !ui.occupe, actions.onRemplacer)
                    if (ui.apercu.sorte != ApercuDegrade.Sorte.AUCUNE) Pastille(if (ui.confirmeEffacer) "Effacer vraiment ?" else "Effacer", !ui.occupe, actions.onEffacer, warn = true)
                }
            }
            Text("Dans Réglages d'Igor, l'interrupteur « Donner aussi la clé Mistral du site aux appareils » fait partir la clé du site sans rien saisir ici.",
                style = style.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 10.dp))
        }
        ui.dit?.let { Text(it, style = style.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun Pastille(label: String, enabled: Boolean, onClick: () -> Unit, warn: Boolean = false) {
    Text(label, style = style.copy(fontSize = 14.sp, color = if (!enabled) IgorColors.sourd else if (warn) IgorColors.ambre else IgorColors.texte),
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(IgorColors.carte2)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp))
}

/** Un geste qui attend le verrou de l'application : le code, ou la confirmation à l'écran (sans verrou). */
private class GesteEnAttente(val question: String, val code: Boolean, val action: () -> Unit)

/**
 * La section vivante : téléphone et autoradio ([DeviceRules.modeDegrade]) ; la saisie au téléphone administrateur
 * seulement. La clé tapée quitte l'état dès « Envoyer » ; l'état n'est pas sauvegardé (remember, pas rememberSaveable).
 * Remplacer et effacer redemandent le verrou de l'application ([LockRules.garde], comme les réglages d'Igor) ; l'état
 * de la clé est lu (déchiffré) hors du fil principal.
 */
@Composable
fun CleDegradeeSection(role: String?, admin: Boolean) {
    if (!DeviceRules.modeDegrade(role)) return
    val contexte = LocalContext.current
    val ctx = contexte.applicationContext
    val activity = contexte.activiteFragment()
    val scope = rememberCoroutineScope()
    var tic by remember { mutableIntStateOf(0) }
    val apercu by produceState(ApercuDegrade(ApercuDegrade.Sorte.AUCUNE, null, false), tic) { value = ModeDegrade.apercu(ctx) }
    var ui by remember { mutableStateOf(CleDegradeeUi(apercu, DeviceRules.cleDegradeeSaisie(role, admin))) }
    var attente by remember { mutableStateOf<GesteEnAttente?>(null) }
    val refus = { ui = ui.copy(edition = false, occupe = false, dit = "Rien n'a été fait.") }

    /** Le geste passe après le verrou (le code, l'empreinte) ou, sans verrou, une confirmation (aucune si déjà faite). */
    fun protege(question: String, dejaConfirme: Boolean, action: () -> Unit) {
        val a = activity ?: run { ui = ui.copy(edition = false, occupe = false, dit = GardeRegle.SANS_ECRAN); return }
        when (LockRules.garde(AppLock.mode(a), dejaConfirme)) {
            Garde.Passe -> action()
            Garde.Confirmation -> attente = GesteEnAttente(question, false, action)
            Garde.Code -> attente = GesteEnAttente(question, true, action)
            Garde.Empreinte -> AppLock.askBiometric(a, action) { refus() }
        }
    }

    val vue = ui.copy(apercu = apercu)
    CleDegradeeVue(vue, CleDegradeeActions(
        onRemplacer = { ui = ui.copy(edition = true, tape = "", confirmeEffacer = false, dit = null) },
        onTape = { ui = ui.copy(tape = it.take(200)) },
        onAnnuler = { ui = ui.copy(edition = false, tape = "", dit = null) },
        onEnvoyer = {
            val cle = ui.tape.trim()
            ui = ui.copy(tape = "", occupe = true, dit = null)
            protege("Enregistrer la nouvelle clé Mistral du mode dégradé ?", dejaConfirme = false) {
                scope.launch {
                    val dit = ModeDegrade.remplace(ctx, cle)
                    ui = ui.copy(edition = false, occupe = false, dit = dit); tic++
                }
            }
        },
        onEffacer = {
            if (!ui.confirmeEffacer) { ui = ui.copy(confirmeEffacer = true, dit = null); return@CleDegradeeActions }
            ui = ui.copy(confirmeEffacer = false, occupe = true)
            protege("Effacer la clé Mistral du mode dégradé ?", dejaConfirme = true) {
                scope.launch {
                    val dit = ModeDegrade.efface(ctx)
                    ui = ui.copy(occupe = false, dit = dit); tic++
                }
            }
        },
    ))
    attente?.let { g ->
        // Plein écran, au-dessus des réglages : le code (LockAgain) ou la confirmation (ConfirmeGeste).
        Dialog(onDismissRequest = { attente = null; refus() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            if (g.code && activity != null) LockAgain(activity, onOpen = { attente = null; g.action() }, onCancel = { attente = null; refus() })
            else ConfirmeGeste(g.question, onOui = { attente = null; g.action() }, onNon = { attente = null; refus() })
        }
    }
}
