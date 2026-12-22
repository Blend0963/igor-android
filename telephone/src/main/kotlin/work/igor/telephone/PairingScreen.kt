package work.igor.telephone

import work.igor.theme.fondEcran
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.Pairing
import work.igor.commun.PairingState

/** Pairing: the site's address, the code of the page « Appareils », then the print to compare. */
@Composable
fun PairingScreen(pairing: Pairing, store: Store, onPaired: (PairingState.Paired) -> Unit) {
    var address by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    // A wait begun before the application was closed is taken up again (the code is spent, the owner may confirm).
    var state by remember { mutableStateOf<PairingState?>(store.pending?.let { runCatching { pairing.resume(it.host, it.deviceId) }.getOrNull() }) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    suspend fun wait(w: PairingState.Waiting) {
        busy = true
        val end = pairing.waitForOwner(w)
        state = end
        if (end !is PairingState.Paired) store.pending = null
        if (end is PairingState.Paired) onPaired(end)
        busy = false
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { (state as? PairingState.Waiting)?.let { wait(it) } }
    PairingView(state, address, code, busy, { address = it }, { code = it.take(12) }) {
        busy = true
        scope.launch {
            val first = pairing.start(address, code)
            state = first
            busy = false
            if (first is PairingState.Waiting) {
                store.pending = work.igor.commun.Saved(first.site.host, first.deviceId)
                wait(first)
            }
        }
    }
}

/** What pairing shows, without any of its doing (drawn as is by the screenshot tests). */
@Composable
fun PairingView(
    state: PairingState?, address: String, code: String, busy: Boolean,
    onAddress: (String) -> Unit, onCode: (String) -> Unit, onSubmit: () -> Unit,
) {
    val text = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 17.sp)
    // Le clavier ouvert : la page se raccourcit au-dessus de lui et défile (le bouton « Appairer » reste atteignable) ;
    // sans clavier, le contenu reste centré (hauteur minimale : celle de l'écran).
    BoxWithConstraints(Modifier.fillMaxSize().background(fondEcran()).systemBarsPadding().imePadding()) { Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Eye(72.dp)
        Spacer(Modifier.height(20.dp))
        when (state) {
            is PairingState.Waiting -> {
                Text("Comparez cette empreinte", style = text.copy(fontSize = 22.sp, fontWeight = FontWeight.Light))
                Spacer(Modifier.height(18.dp))
                Text(state.fingerprint, style = text.copy(fontSize = 30.sp, fontWeight = FontWeight.Medium, letterSpacing = 2.sp))
                Spacer(Modifier.height(18.dp))
                Text(
                    "avec celle de la page « Appareils » du site. Si elles sont identiques, confirmez-y ce téléphone. Sinon, ne confirmez pas.",
                    style = text.copy(color = IgorColors.pale, fontSize = 15.sp, textAlign = TextAlign.Center),
                )
                Spacer(Modifier.height(14.dp))
                Text("En attente de votre confirmation…", style = text.copy(color = IgorColors.sourd, fontSize = 14.sp))
            }
            else -> {
                Text("Appairer ce téléphone", style = text.copy(fontSize = 24.sp, fontWeight = FontWeight.Light))
                Spacer(Modifier.height(24.dp))
                Field("Adresse du site", address, onAddress, KeyboardType.Uri, KeyboardCapitalization.None)
                Spacer(Modifier.height(12.dp))
                Field("Code de la page « Appareils »", code, onCode, KeyboardType.Ascii, KeyboardCapitalization.Characters)
                Spacer(Modifier.height(10.dp))
                if (state is PairingState.Error) Text(state.message, style = text.copy(color = IgorColors.ambre, fontSize = 15.sp, textAlign = TextAlign.Center))
                Spacer(Modifier.height(16.dp))
                Button(
                    enabled = !busy && address.isNotBlank() && code.isNotBlank(),
                    onClick = onSubmit,
                    shape = RoundedCornerShape(23.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IgorColors.texte, contentColor = IgorColors.fond),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Appairer", style = text.copy(color = IgorColors.fond, fontWeight = FontWeight.Medium)) }
            }
        }
    } }
}


@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, type: KeyboardType, caps: KeyboardCapitalization) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontFamily = Barlow) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type, capitalization = caps, autoCorrectEnabled = false),
        textStyle = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 18.sp),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = IgorColors.pale, unfocusedBorderColor = IgorColors.trait,
            focusedLabelColor = IgorColors.pale, unfocusedLabelColor = IgorColors.sourd, cursorColor = IgorColors.texte,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
