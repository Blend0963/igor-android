package work.igor.telephone.montre

import work.igor.theme.fondIgor
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import work.igor.telephone.poseIgor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.CauseSonnerie
import work.igor.commun.SonnerieRegles
import work.igor.commun.montre.GesteTrouver
import work.igor.commun.montre.TrouverRegles
import work.igor.connect.contrat.SorteDemande
import work.igor.telephone.IgorColors
import work.igor.telephone.Sonnerie
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt

/**
 * « Trouver le téléphone » lancé de la montre : la même sonnerie que l'ordre « sonner » d'Igor ([Sonnerie] : flux de
 * l'alarme, volume au maximum le temps de sonner puis remis, donc même en silencieux) et une notification plein écran
 * avec « Arrêter ». Elle s'arrête toujours : sur l'arrêt de la montre, sur « Arrêter » (la notification ou l'écran),
 * ou après 2 minutes ([TrouverRegles.DUREE_MS]).
 */
object TrouverMontre {
    fun demande(ctx: Context, sorte: SorteDemande) {
        val c = ctx.applicationContext
        when (TrouverRegles.geste(sorte, Montre.reglages(c).trouverTelephone)) {
            GesteTrouver.Sonner -> Sonnerie.sonne(c, CauseSonnerie.MONTRE)
            GesteTrouver.Arreter -> Sonnerie.arrete(c)
            null -> {}
        }
    }
}

/** « Arrêter » ou « Je l'ai » de la notification (ou la notification effacée). Privé (non exporté). */
class ArretTrouver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Sonnerie.arrete(context)
}

/**
 * L'écran plein, même verrouillé : qui cherche le téléphone, et le bouton qui le fait taire (« Je l'ai » pour Igor,
 * « Arrêter » pour la montre). Privé (non exporté) ; il se ferme dès que plus rien ne sonne.
 */
class TrouverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        poseIgor {
            val cause by Sonnerie.cause.collectAsState()
            LaunchedEffect(cause) { if (cause == null) finish() }
            // Les mots de celui qui a fait sonner restent le temps que l'écran se ferme.
            val montree = cause ?: CauseSonnerie.IGOR
            TrouverVue(montree) { Sonnerie.arrete(this); finish() }
        }
    }
}

@Composable
fun TrouverVue(cause: CauseSonnerie = CauseSonnerie.MONTRE, onArreter: () -> Unit) {
    Column(Modifier.fillMaxSize().fondIgor().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(SonnerieRegles.titre(cause, pleinEcran = true), style = txt.copy(fontSize = 26.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
        Text("Il sonne, même en silencieux, deux minutes au plus.", style = txt.copy(fontSize = 15.sp, color = IgorColors.pale, textAlign = TextAlign.Center), modifier = Modifier.padding(top = 10.dp))
        Bouton(SonnerieRegles.bouton(cause, pleinEcran = true), onArreter, Modifier.padding(top = 36.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
    }
}
