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
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import work.igor.commun.Pairing

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        // The widgets read again each time the application is opened.
        if (Store(applicationContext).saved != null) lifecycleScope.launch { WidgetData.refreshAll(applicationContext) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(applicationContext)
        // The icon's shortcut « Parler à Igor »: straight to the panel.
        if (intent?.action == "work.igor.telephone.PARLER" && store.saved != null) {
            startActivity(android.content.Intent(this, AskActivity::class.java))
            finish()
            return
        }
        setContent {
            var paired by remember { mutableStateOf(store.saved != null) }
            if (!paired) {
                val pairing = remember { Pairing(DeviceKey.signer(), { HttpTransport() }, save = store::save, pause = { delay(it) }) }
                PairingScreen(pairing) { paired = true }
            } else {
                DashboardScreen(
                    onAsk = { startActivity(android.content.Intent(this, AskActivity::class.java)) },
                    onDisarm = { startActivity(android.content.Intent(this, DisarmActivity::class.java)) },
                )
            }
        }
    }
}
