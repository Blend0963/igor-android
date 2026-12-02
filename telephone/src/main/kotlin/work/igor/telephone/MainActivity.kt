package work.igor.telephone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import work.igor.commun.Pairing

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(applicationContext)
        setContent {
            var paired by remember { mutableStateOf(store.saved != null) }
            if (!paired) {
                val pairing = remember { Pairing(DeviceKey.signer(), { HttpTransport() }, save = store::save, pause = { delay(it) }) }
                PairingScreen(pairing) { paired = true }
            } else {
                // Étape 4 du plan : le tableau de bord. En attendant, l'état de l'appairage et le moyen de l'oublier.
                Column(
                    Modifier.fillMaxSize().background(IgorColors.fond).padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Eye(72.dp)
                    Spacer(Modifier.height(20.dp))
                    Text("Appairé à ${store.saved?.host ?: ""}", fontFamily = Barlow, color = IgorColors.texte, fontSize = 20.sp)
                    Spacer(Modifier.height(24.dp))
                    TextButton(onClick = { store.forget(); DeviceKey.forget(); paired = false }) {
                        Text("Oublier ce téléphone", fontFamily = Barlow, color = IgorColors.pale)
                    }
                }
            }
        }
    }
}
