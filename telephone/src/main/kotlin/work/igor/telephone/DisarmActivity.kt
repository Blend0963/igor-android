package work.igor.telephone

import work.igor.theme.fondEcran
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.Disarm
import work.igor.commun.SiteException
import java.io.IOException

/**
 * Disarming the alarm with its numeric code: typed each time, never kept,
 * checked by Home Assistant. Three wrong codes lock this phone until the owner
 * gives it back on the site. The screen cannot be captured.
 */
class DisarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // A window of another application laid over this one could show a false message: hidden here.
        if (android.os.Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        setContent {
            var code by remember { mutableStateOf("") }
            var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
            var busy by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            DisarmView(code, message, busy, { code = it.filter(Char::isDigit).take(12) }) {
                busy = true
                val typed = code
                code = ""
                scope.launch {
                    val client = Site.client(applicationContext)
                    message = if (client == null) "Ce téléphone n'est pas appairé." to false else try {
                        when (val r = client.disarm(typed)) {
                            Disarm.Done -> "Alarme désarmée." to true
                            is Disarm.Wrong -> (if (r.left == 0) "Code faux. Ce téléphone est bloqué : rétablissez-le sur la page « Appareils » du site." else "Code faux. Encore ${r.left} essai${if (r.left > 1) "s" else ""}.") to false
                            Disarm.Locked -> "Ce téléphone est bloqué après trois codes faux : rétablissez-le sur la page « Appareils » du site." to false
                            Disarm.Invalid -> "Le code a de 4 à 12 chiffres." to false
                            is Disarm.Failed -> r.reason to false
                        }
                    } catch (e: SiteException) { (e.message ?: "Refusé.") to false } catch (_: IOException) {
                        "Le site ne répond pas : l'essai a peut-être été compté. Vérifiez l'état de l'alarme." to false
                    }
                    client?.let { Site.keep(applicationContext, it) }
                    busy = false
                }
            }
        }
    }
}

@Composable
fun DisarmView(code: String, message: Pair<String, Boolean>?, busy: Boolean, onCode: (String) -> Unit, onSubmit: () -> Unit) {
    val text = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 17.sp)
    // Le clavier ouvert : la page se raccourcit au-dessus de lui et défile ; sans clavier, centrée.
    BoxWithConstraints(Modifier.fillMaxSize().background(fondEcran()).systemBarsPadding().imePadding()) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Eye(60.dp)
        Spacer(Modifier.height(20.dp))
        Text("Désarmer l'alarme", style = text.copy(fontSize = 24.sp, fontWeight = FontWeight.Light))
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = code, onValueChange = onCode, singleLine = true,
            label = { Text("Code de l'alarme", fontFamily = Barlow) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            textStyle = text.copy(fontSize = 24.sp, letterSpacing = 6.sp, textAlign = TextAlign.Center),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = IgorColors.pale, unfocusedBorderColor = IgorColors.trait, focusedLabelColor = IgorColors.pale, unfocusedLabelColor = IgorColors.sourd, cursorColor = IgorColors.texte),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        message?.let { (m, good) -> Text(m, style = text.copy(color = if (good) IgorColors.texte else IgorColors.ambre, fontSize = 15.sp, textAlign = TextAlign.Center)) }
        Spacer(Modifier.height(16.dp))
        Button(
            enabled = !busy && code.length >= 4, onClick = onSubmit, shape = RoundedCornerShape(23.dp),
            colors = ButtonDefaults.buttonColors(containerColor = IgorColors.texte, contentColor = IgorColors.fond),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) { Text("Désarmer", style = text.copy(color = IgorColors.fond, fontWeight = FontWeight.Medium)) }
    }
    }
}
