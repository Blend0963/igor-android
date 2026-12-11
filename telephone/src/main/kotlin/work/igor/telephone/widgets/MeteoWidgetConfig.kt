package work.igor.telephone.widgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.meteo.ClientMeteo
import work.igor.commun.meteo.LieuMeteo
import work.igor.telephone.AppLock
import work.igor.telephone.Eye
import work.igor.telephone.IgorColors
import work.igor.telephone.Site
import work.igor.telephone.cards.text

/**
 * Le choix du lieu d'un widget Météo, à la pose (et plus tard, Android 12 et plus : « reconfigurable ») : Ici (le
 * téléphone : ce choix vaut accord pour sa position arrondie), Maison (par défaut, sans choix), ou un lieu enregistré sur le site. Rien d'autre n'est réglé ici. Lancée par le
 * lanceur avec l'identifiant du widget ; un identifiant qui n'est pas celui d'un widget Météo d'Igor ne change rien.
 */
class MeteoWidgetConfig : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        // Exportée (le lanceur l'ouvre) : seulement pour un widget Météo d'Igor, jamais pour un autre identifiant.
        val fournisseur = runCatching { AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider }.getOrNull()
        if (fournisseur != android.content.ComponentName(this, MeteoReceiver::class.java)) { finish(); return }
        // Le verrou d'Igor choisi : les lieux enregistrés (leurs noms) ne se lisent pas sans le lever ; Ici et Maison restent.
        val verrou = AppLock.mustAsk(this)
        setContent {
            var lieux by remember { mutableStateOf<List<LieuMeteo>>(emptyList()) }
            LaunchedEffect(Unit) {
                if (verrou) return@LaunchedEffect
                lieux = withTimeoutOrNull(8_000) {
                    runCatching { Site.client(this@MeteoWidgetConfig)?.let { c -> try { ClientMeteo(c.porte()).lieux() } finally { Site.keep(this@MeteoWidgetConfig, c) } } }.getOrNull()
                } ?: emptyList()
            }
            ChoixLieuWidget(lieux) { choisi -> choisis(id, choisi) }
        }
    }

    private fun choisis(id: Int, lieu: String) {
        // Choisir Ici, avec la mention de la position arrondie, vaut accord : il est gardé.
        if (lieu == LieuMeteo.ICI) work.igor.telephone.meteo.ConsentementIci.accepter(this)
        lifecycleScope.launch {
            val ok = runCatching {
                val gid = GlanceAppWidgetManager(this@MeteoWidgetConfig).getGlanceIdBy(id)
                updateAppWidgetState(this@MeteoWidgetConfig, PreferencesGlanceStateDefinition, gid) { p -> p.toMutablePreferences().apply { this[LIEU_WIDGET] = lieu } }
                MeteoWidget().update(this@MeteoWidgetConfig, gid)
            }.isSuccess
            if (ok) setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            finish()
        }
    }
}

@Composable
private fun ChoixLieuWidget(lieux: List<LieuMeteo>, onChoix: (String) -> Unit) {
    Column(Modifier.fillMaxSize().background(IgorColors.fond).systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Eye(30.dp)
        Spacer(Modifier.height(10.dp))
        Text("Quel lieu pour ce widget ?", style = text.copy(fontSize = 22.sp, fontWeight = FontWeight.Medium))
        Text("Toucher le widget ouvrira la météo de ce lieu.", style = text.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
        Option("Maison", "La maison d'Igor") { onChoix(LieuMeteo.MAISON) }
        Option("Ici", "Là où est le téléphone : sa position, arrondie à 1 km, part au site d'Igor pour la météo") { onChoix(LieuMeteo.ICI) }
        lieux.forEach { l -> Option(l.nom, "Lieu enregistré") { onChoix(l.id) } }
    }
}

@Composable
private fun Option(titre: String, detail: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(IgorColors.carte)
        .clickable(role = Role.Button, onClick = onClick).padding(14.dp)) {
        Text(titre, style = text.copy(fontSize = 17.sp))
        Text(detail, style = text.copy(fontSize = 13.sp, color = IgorColors.pale))
    }
}
