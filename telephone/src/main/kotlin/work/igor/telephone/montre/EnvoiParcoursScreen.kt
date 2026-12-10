package work.igor.telephone.montre

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.montre.Formats
import work.igor.commun.montre.parcours.EchangeParcours
import work.igor.commun.montre.parcours.GpxFlux
import work.igor.commun.montre.parcours.LectureGpx
import work.igor.commun.montre.parcours.RaisonGpx
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.Champ
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt
import java.io.File
import java.util.UUID

/** Ce que l'écran demande. */
class ActionsEnvoi(
    val onNom: (String) -> Unit = {},
    val onVirages: (Boolean) -> Unit = {},
    val onCouper: (Boolean) -> Unit = {},
    val onEnvoyer: () -> Unit = {},
    val onReessayer: () -> Unit = {},
    val onFermer: () -> Unit = {},
)

/** « Envoyer à la montre » : l'aperçu du parcours, les étapes si besoin, puis l'avancement. */
@Composable
fun EnvoiParcoursVue(e: EtatEnvoi, a: ActionsEnvoi) {
    Column(Modifier.fillMaxSize().background(IgorColors.fond)) {
        TitrePage("Envoyer à la montre", a.onFermer)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp)) {
            when (e) {
                EtatEnvoi.Lecture -> Sous("Lecture du fichier…")
                is EtatEnvoi.Apercu -> Apercu(e, a)
                is EtatEnvoi.Envoi -> {
                    Tuile("Envoi en cours", Modifier.fillMaxWidth()) {
                        Chiffre("${e.pourcent}", "%")
                        Barre(e.pourcent / 100f)
                        if (e.sur > 1) Sous("Étape ${e.etape} sur ${e.sur}")
                        Sous("La montre reste utilisable. Gardez le téléphone près d'elle.")
                    }
                }
                EtatEnvoi.Fini -> {
                    Tuile("Parcours envoyé", Modifier.fillMaxWidth()) {
                        Sous("Sur la montre : menu Navigation, puis Parcours.", IgorColors.texte, 3)
                    }
                    Bouton("Terminé", a.onFermer, Modifier.padding(top = 18.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
                }
                is EtatEnvoi.Refus -> {
                    Tuile(null, Modifier.fillMaxWidth()) { Text(e.texte, style = txt.copy(fontSize = 16.sp, color = IgorColors.ambre)) }
                    if (e.reessayable) Bouton("Réessayer", a.onReessayer, Modifier.padding(top = 18.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
                    Bouton("Fermer", a.onFermer, Modifier.padding(top = 10.dp).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Apercu(e: EtatEnvoi.Apercu, a: ActionsEnvoi) {
    Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)).background(IgorColors.carte2)) {
        if (e.trace.size >= 2) TraceDessinee(e.trace, emptyList(), Modifier.fillMaxSize().padding(10.dp), epaisseur = 3.dp, quadrillage = false, unie = vertSante)
    }
    e.texteTraces?.let { Sous(it, IgorColors.ambre) }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Bottom) {
        Chiffre(Formats.km(e.resume.metres), "km", 30.sp)
        if (e.resume.montee >= 1) Chiffre("+" + Formats.entier(e.resume.montee.toInt()), "m", 30.sp)
    }
    Spacer(Modifier.height(12.dp))
    Text("Nom sur la montre (15 caractères)", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(bottom = 6.dp))
    Champ(e.nom, a.onNom, "Parcours")
    Spacer(Modifier.height(6.dp))
    Interrupteur("Virages annoncés", e.virages, "La montre prévient avant chaque virage marqué.", a.onVirages)
    e.texteEtapes?.let { t ->
        Tuile(null, Modifier.padding(top = 10.dp).fillMaxWidth()) {
            Text(t, style = txt.copy(fontSize = 15.sp))
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Bouton("Couper en étapes", { a.onCouper(true) }, Modifier.weight(1f), if (e.couper) SorteBouton.PRINCIPAL else SorteBouton.NORMAL)
                Bouton("Envoyer en entier", { a.onCouper(false) }, Modifier.weight(1f), if (!e.couper) SorteBouton.PRINCIPAL else SorteBouton.NORMAL, actif = e.enEntierPossible)
            }
        }
    }
    Bouton("Envoyer", a.onEnvoyer, Modifier.padding(top = 18.dp, bottom = 12.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
}

@Composable
private fun Barre(f: Float) {
    Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(IgorColors.carte2)) {
        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(vertSante))
    }
}

/**
 * L'écran « Envoyer à la montre ». Il reçoit un GPX partagé (SEND) ou ouvert (VIEW), ou s'ouvre de l'onglet Sport (il
 * demande alors le fichier), ou d'Explorer (un fichier préparé dans le cache de l'application, `parcours/`). Le fichier
 * est lu au fil de l'eau, jamais entier en mémoire ; ce qui part à la montre passe par Igor Connect.
 */
class EnvoiParcoursActivity : ComponentActivity() {
    private lateinit var envoi: EnvoiParcours

    private val choix = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) finish() else lis(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Montre.branche(this)
        envoi = EnvoiParcours(Montre::envoieParcours, { UUID.randomUUID().toString() }, System::currentTimeMillis)
        setContent {
            val e by envoi.etat.collectAsState()
            LaunchedEffect(e is EtatEnvoi.Envoi) { while (isActive && envoi.etat.value is EtatEnvoi.Envoi) { delay(1_000); envoi.tic() } }
            Box(Modifier.fillMaxSize().background(IgorColors.fond).systemBarsPadding()) {
                EnvoiParcoursVue(e, ActionsEnvoi(envoi::nom, envoi::virages, envoi::couper, envoi::envoyer, envoi::reessayer, ::finish))
            }
        }
        lifecycleScope.launch { Montre.parcours.collect { it?.let(envoi::recu) } }
        if (savedInstanceState == null) depart(intent)
    }

    private fun depart(i: Intent?) {
        val uri: Uri? = when (i?.action) {
            Intent.ACTION_SEND -> @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
            Intent.ACTION_VIEW -> i.data
            else -> null
        }?.takeIf { it.scheme == "content" } // jamais file:// (il ouvrirait n'importe quel fichier de l'application)
        val interne = i?.getStringExtra(EXTRA_INTERNE)?.let(::fichierInterne)
        when {
            uri != null -> lis(uri)
            // Le fichier préparé par Explorer est lu une fois, puis effacé (une trace de position ne reste pas).
            interne != null -> lis { val o = interne.readBytes(); interne.delete(); o.inputStream() }
            else -> runCatching { choix.launch(arrayOf("application/gpx+xml", "application/octet-stream", "text/xml", "application/xml")) }
                .onFailure { finish() }
        }
    }

    /** Seulement un fichier du dossier `parcours/` du cache, par son nom (jamais un chemin venu d'ailleurs). */
    private fun fichierInterne(nom: String): File? {
        if (!EchangeParcours.nomValide(nom)) return null
        return File(File(cacheDir, DOSSIER), nom).takeIf { it.isFile }
    }

    private fun lis(uri: Uri) = lis { contentResolver.openInputStream(uri) ?: throw java.io.IOException() }

    private fun lis(ouvre: () -> java.io.InputStream) {
        lifecycleScope.launch {
            val l = withContext(Dispatchers.IO) {
                try { ouvre().use { GpxFlux.lis(it) } } catch (_: Exception) { LectureGpx.Refus(RaisonGpx.ILLISIBLE) }
            }
            // La simplification d'un gros tracé prend du temps : jamais sur le fil de l'écran.
            withContext(Dispatchers.Default) {
                try { envoi.lu(l) } catch (_: OutOfMemoryError) { envoi.lu(LectureGpx.Refus(RaisonGpx.TROP_DE_POINTS)) }
            }
        }
    }

    companion object {
        /** Le nom d'un fichier préparé par Explorer dans `cacheDir/parcours/`. */
        const val EXTRA_INTERNE = EchangeParcours.EXTRA
        const val DOSSIER = EchangeParcours.DOSSIER
    }
}
