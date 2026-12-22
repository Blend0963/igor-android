package work.igor.telephone.montre

import work.igor.theme.fondEcran
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt

/** Ce que l'écran demande. */
class ActionsAgps(
    val onChoisir: (String) -> Unit = {},
    val onRetirer: (String) -> Unit = {},
    val onFermer: () -> Unit = {},
)

/**
 * « Données satellites (AGPS) » : à quoi elles servent, les chemins demandés par la montre et, pour chacun, le fichier
 * en place (âge, « à remplacer » au-delà de 7 jours), « Choisir le fichier » et « Retirer ». [message] : la phrase du
 * dernier choix qui n'a pas pu partir.
 */
@Composable
fun AgpsVue(lignes: List<LigneAgps>, message: String?, a: ActionsAgps) {
    Column(Modifier.fillMaxSize().background(fondEcran())) {
        TitrePage("Données satellites (AGPS)", a.onFermer)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp)) {
            Tuile(null, Modifier.fillMaxWidth()) {
                Text("Avec ces données, la montre trouve sa position en quelques secondes au lieu de quelques minutes.",
                    style = txt.copy(fontSize = 15.sp))
                Text("Igor ne les télécharge pas : choisissez pour chaque chemin un fichier que vous avez vous-même téléchargé. " +
                    "Igor Connect le vérifie et le donne à la montre, sans Internet.",
                    style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 6.dp))
            }
            message?.let { Text(it, style = txt.copy(fontSize = 14.sp, color = IgorColors.ambre), modifier = Modifier.padding(top = 10.dp)) }
            if (lignes.isEmpty()) {
                Tuile("Chemins demandés", Modifier.padding(top = 10.dp).fillMaxWidth()) {
                    Sous(AgpsRegles.AUCUN_CHEMIN, IgorColors.texte)
                    Sous("Revenez ici après une synchronisation de la montre.", IgorColors.sourd, 3)
                }
            }
            lignes.forEach { l -> CheminVue(l, a) }
        }
    }
}

@Composable
private fun CheminVue(l: LigneAgps, a: ActionsAgps) {
    val couleur = when (l.etat) {
        EtatAgps.AJour -> vertSante
        EtatAgps.ARemplacer, EtatAgps.Refuse -> IgorColors.ambre
        EtatAgps.Aucun -> IgorColors.pale
    }
    Tuile(null, Modifier.padding(top = 10.dp).fillMaxWidth(), droite = l.demande) {
        Text(l.chemin, style = txt.copy(fontSize = 14.sp, color = IgorColors.texte))
        if (l.age != null) Sous(listOfNotNull("Fichier en place", l.taille, l.age).joinToString(" · "), if (l.etat == EtatAgps.ARemplacer) IgorColors.ambre else IgorColors.texte)
        l.phrase?.let { Sous(it, couleur, 3) }
        l.resultat?.let { Sous(it, IgorColors.sourd) }
        Bouton(if (l.age != null) "Remplacer le fichier" else "Choisir le fichier", { a.onChoisir(l.chemin) },
            Modifier.padding(top = 10.dp).fillMaxWidth(), if (l.etat == EtatAgps.AJour) SorteBouton.NORMAL else SorteBouton.PRINCIPAL)
        if (l.age != null) Bouton("Retirer", { a.onRetirer(l.chemin) }, Modifier.padding(top = 6.dp).fillMaxWidth())
    }
}

/** L'écran : le sélecteur d'Android (lecture seule) pour le chemin touché, puis l'envoi à Connect. */
class AgpsActivity : ComponentActivity() {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var cheminChoisi: String? = null
    private val message = mutableStateOf<String?>(null)

    private val choix = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val chemin = cheminChoisi
        if (uri == null || chemin == null || uri.scheme != "content") return@registerForActivityResult
        val ctx = applicationContext
        portee.launch { message.value = AgpsMontre.choisir(ctx, chemin, uri) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cheminChoisi = savedInstanceState?.getString(CLE_CHEMIN)
        Montre.branche(this)
        setContent {
            val e by AgpsMontre.etat.collectAsState()
            // L'âge avance pendant que l'écran est ouvert.
            var maintenant by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) { while (true) { delay(60_000); maintenant = System.currentTimeMillis() } }
            Box(Modifier.fillMaxSize().background(fondEcran()).systemBarsPadding()) {
                AgpsVue(AgpsRegles.lignes(e, maintenant), message.value, ActionsAgps(::choisir, AgpsMontre::retirer, ::finish))
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(CLE_CHEMIN, cheminChoisi)
    }

    private fun choisir(chemin: String) {
        cheminChoisi = chemin
        message.value = null
        // Tout type : les fichiers téléchargés (.bin, .gz, .tar) n'ont souvent pas de type connu d'Android.
        runCatching { choix.launch(arrayOf("*/*")) }
    }

    private companion object { const val CLE_CHEMIN = "chemin" }
}
