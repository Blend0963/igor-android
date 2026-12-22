package work.igor.telephone.maison

import work.igor.theme.fondEcran
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import work.igor.telephone.AppLock
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt

/**
 * Désactiver le mode invité (croquis 170, G4) : seulement d'ici, et seulement après l'empreinte (ou le code du
 * téléphone). Sans verrou du téléphone, rien ne part. Ouverte par « Désactiver » de la notification ou de la carte de
 * l'accueil. Privée (non exportée), protégée des captures et des fenêtres posées par-dessus.
 */
class DesactiverInviteActivity : FragmentActivity() {
    private var dit by mutableStateOf<String?>(null)
    private var fait by mutableStateOf(false)
    private var occupe by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (android.os.Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        setContent {
            LaunchedEffect(fait) { if (fait) { delay(1_500); finish() } }
            DesactiverInviteVue(dit, fait, occupe, onDesactiver = ::demande, onAnnuler = ::finish)
        }
        if (savedInstanceState == null) demande()
    }

    private fun demande() {
        if (occupe || fait) return
        if (!ReglesMaison.peutDesactiver(AppLock.biometricAvailable(this))) { dit = ReglesMaison.SANS_VERROU; return }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                occupe = true; dit = null
                MaisonTelephone.invite(this@DesactiverInviteActivity, false) { ok ->
                    runOnUiThread {
                        occupe = false
                        if (ok) { fait = true; dit = "Le mur est revenu à la normale." }
                        else dit = MaisonTelephone.refus.value ?: "Le site n'a pas répondu : rien n'a changé."
                    }
                }
            }
            override fun onAuthenticationError(code: Int, msg: CharSequence) { dit = "Rien n'a changé : $msg" }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Désactiver le mode invité ?")
                .setSubtitle("Le mur retrouvera l'agenda, les messages et le reste.")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build(),
        )
    }
}

@Composable
fun DesactiverInviteVue(dit: String?, fait: Boolean, occupe: Boolean, onDesactiver: () -> Unit, onAnnuler: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(fondEcran()).padding(28.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (fait) "Mode invité désactivé" else "Désactiver le mode invité ?", style = txt.copy(fontSize = 24.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
        Text("Le mur retrouvera l'agenda, les messages et le reste. L'empreinte (ou le code du téléphone) est demandée.",
            style = txt.copy(fontSize = 15.sp, color = IgorColors.pale, textAlign = TextAlign.Center), modifier = Modifier.padding(top = 10.dp))
        dit?.let { Text(it, style = txt.copy(fontSize = 15.sp, color = if (fait) IgorColors.vert else IgorColors.ambre, textAlign = TextAlign.Center), modifier = Modifier.padding(top = 18.dp)) }
        if (!fait) {
            Bouton(if (occupe) "Désactivation…" else "Désactiver", onDesactiver, Modifier.padding(top = 30.dp).fillMaxWidth(), SorteBouton.PRINCIPAL, actif = !occupe)
            Bouton("Annuler", onAnnuler, Modifier.padding(top = 10.dp).fillMaxWidth())
        }
    }
}
