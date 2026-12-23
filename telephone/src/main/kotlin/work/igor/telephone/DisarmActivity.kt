package work.igor.telephone

import work.igor.theme.defileSansCouper
import work.igor.theme.fondIgor
import work.igor.telephone.coeur.plein
import work.igor.theme.verre
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
        poseIgor {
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
                    // Croquis 176 : le résultat se sent (désarmée : confirmation ; code faux ou refus : le motif du refus).
                    if (message?.second == true) work.igor.theme.Retour(window.decorView).confirme() else Haptics.refused(window.decorView)
                    busy = false
                }
            }
        }
    }
}

/**
 * Croquis 172, planche A : l'œil rouge (c'est Igor qui garde), le code en points, un pavé à grandes touches, l'erreur en
 * ambre et « Désarmer », le seul bouton plein. Le code se tape sur le pavé de l'écran : aucun clavier ne l'apprend.
 */
@Composable
fun DisarmView(code: String, message: Pair<String, Boolean>?, busy: Boolean, onCode: (String) -> Unit, onSubmit: () -> Unit) {
    val text = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 14.sp)
    // Un écran bas (paysage) : la page défile ; sinon le bouton reste en bas.
    BoxWithConstraints(Modifier.fillMaxSize().fondIgor().margesFenetre()) {
        Column(Modifier.fillMaxWidth().defileSansCouper().heightIn(min = maxHeight), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(60.dp))
            Eye(58.dp, trait = 3.5.dp, pupille = 30.dp)
            Text("Désarmer l'alarme", style = text.copy(fontSize = 28.sp, fontWeight = FontWeight.Light), modifier = Modifier.padding(top = 22.dp))
            Text("Le code de l'alarme, puis « Désarmer ».", style = text.copy(color = IgorColors.pale), modifier = Modifier.padding(top = 6.dp))
            // Le code : un point par chiffre tapé (six places montrées, douze au plus), jamais les chiffres.
            Row(Modifier.padding(top = 30.dp).semantics { contentDescription = "Code de l'alarme : ${code.length} chiffre${if (code.length > 1) "s" else ""}" },
                horizontalArrangement = Arrangement.spacedBy(if (code.length > 8) 8.dp else 14.dp)) {
                repeat(maxOf(6, code.length)) { i ->
                    Box(Modifier.size(14.dp).clip(CircleShape).then(if (i < code.length) Modifier.background(IgorColors.texte) else Modifier.border(1.dp, IgorColors.sourd, CircleShape)))
                }
            }
            Text(message?.first ?: " ", style = text.copy(color = if (message?.second == true) IgorColors.texte else IgorColors.ambre, textAlign = TextAlign.Center),
                modifier = Modifier.padding(top = 14.dp).padding(horizontal = 20.dp))
            Column(Modifier.widthIn(max = 412.dp).fillMaxWidth().padding(start = 44.dp, end = 44.dp, top = 30.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("123", "456", "789", " 0<").forEach { rang ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rang.forEach { t ->
                            when (t) {
                                ' ' -> Spacer(Modifier.weight(1f))
                                '<' -> Box(Modifier.weight(1f).height(62.dp).verre(22.dp).semantics { contentDescription = "Effacer le dernier chiffre" }
                                    .clickable(enabled = code.isNotEmpty(), role = androidx.compose.ui.semantics.Role.Button) { onCode(code.dropLast(1)) }, contentAlignment = Alignment.Center) {
                                    MdiIcon("close", IgorColors.pale, 22.dp)
                                }
                                else -> Box(Modifier.weight(1f).height(62.dp).verre(22.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) { onCode(code + t) }, contentAlignment = Alignment.Center) {
                                    // Les chiffres tabulaires de Rubik (« 1 » avec son pied), comme sur le croquis.
                                    Text("$t", style = TextStyle(fontFamily = work.igor.theme.Lettres.rubik, fontWeight = FontWeight.Light, fontSize = 26.sp, color = IgorColors.texte, fontFeatureSettings = "tnum"))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
            val pret = !busy && code.length >= 4
            Box(Modifier.widthIn(max = 412.dp).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 26.dp).height(48.dp).plein(24.dp)
                .then(if (pret) Modifier else Modifier.background(work.igor.theme.Matiere.Igor.fond.copy(alpha = 0.5f))).clickable(enabled = pret, role = androidx.compose.ui.semantics.Role.Button, onClick = onSubmit), contentAlignment = Alignment.Center) {
                Text("Désarmer", style = text.copy(fontSize = 15.sp, color = work.igor.theme.Teintes.encre.copy(alpha = if (pret) 1f else 0.5f), fontWeight = FontWeight.Medium))
            }
        }
    }
}
