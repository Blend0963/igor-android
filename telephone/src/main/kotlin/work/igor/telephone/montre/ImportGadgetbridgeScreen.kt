package work.igor.telephone.montre

import work.igor.theme.defileSansCouper
import work.igor.telephone.coeur.rail
import work.igor.theme.fondIgor
import work.igor.theme.verre
import work.igor.telephone.margesFenetre
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.montre.Formats
import work.igor.connect.contrat.ImportEtat
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * L'import de l'historique de Gadgetbridge dans l'application (conception : atelier,
 * architecture/2026-12-10-import-gadgetbridge.md). Il vit avec le processus, pas avec l'écran : on peut quitter l'écran,
 * l'import continue ; s'il est interrompu (application arrêtée), il reprend où il en était au prochain lancement.
 */
object ImportMontre {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _etat = MutableStateFlow(EtatImport())
    val etat: StateFlow<EtatImport> = _etat.asStateFlow()
    @Volatile private var import: ImportGadgetbridge? = null
    private var travail: Job? = null
    private var relais: Job? = null
    /** Le dernier export choisi, pour « Reprendre » (seulement en mémoire). */
    @Volatile var dernier: Uri? = null
        private set

    const val PAS_INSTALLE = "Igor Connect n'est pas installé : installez-le depuis la page Montre, puis revenez."
    const val PAS_LIE = "Igor Connect ne répond pas : ouvrez-le une fois, puis reprenez l'import."

    /** Le message quand Connect ne répond pas, avec sa raison quand on la connaît. */
    fun pasLie(cause: String?): String =
        if (cause == null) PAS_LIE else "Igor Connect ne répond pas : $cause, puis reprenez l'import."
    /** La mémoire des fichiers déjà passés, dans `filesDir`. */
    const val MEMOIRE = "montre/import-gadgetbridge.txt"

    /** Après « Tout renvoyer » : le zip n'est pas gardé par le téléphone. */
    const val RECHOISIR = "Tout repartira : choisissez à nouveau l'export de Gadgetbridge (le téléphone ne le garde pas)."

    fun recu(e: ImportEtat) { import?.recu(e) }
    fun jour(date: String) { import?.jour(date) }
    fun apercu(id: String) { import?.apercu(id) }

    @Synchronized fun lance(ctx: Context, uri: Uri) {
        if (travail?.isActive == true) return
        val c = ctx.applicationContext
        dernier = uri
        Montre.branche(c)
        if (!Montre.etat.value.installee) { _etat.value = EtatImport(PhaseImport.Erreur, message = PAS_INSTALLE); return }
        val i = ImportGadgetbridge(
            envoyer = Montre::envoieImport,
            memoire = MemoireImportFichier(File(c.filesDir, MEMOIRE)),
            nouvelId = { UUID.randomUUID().toString() },
            place = Montre::placePourImport,
            fin = { Montre.envoie() },
        )
        import = i
        relais?.cancel()
        relais = portee.launch { i.etat.collect { _etat.value = it } }
        travail = portee.launch {
            // La liaison avec Connect se fait juste après le branchement ; Connect peut mettre du temps à démarrer à froid.
            // Sans réponse, un second essai (une liaison qui avait échoué est redemandée ; une liaison en cours n'est pas
            // coupée), puis le message dit pourquoi.
            if (withTimeoutOrNull(10_000) { Montre.etat.first { it.liee } } == null) {
                Montre.branche(c)
                if (withTimeoutOrNull(10_000) { Montre.etat.first { it.liee } } == null) {
                    relais?.cancel()
                    _etat.value = EtatImport(PhaseImport.Erreur, message = pasLie(Montre.causeLien()))
                    return@launch
                }
            }
            i.importe { c.contentResolver.openInputStream(uri) ?: throw IOException("export introuvable") }
        }
    }

    fun arrete() { travail?.cancel() }

    /**
     * Un effacement (« Oublier la montre », « Oublier cet appareil », « Effacer ma santé… ») : l'import en cours
     * s'arrête, et l'écran revient au départ. Appelé avant d'effacer.
     */
    @Synchronized fun annule() {
        travail?.cancel(); relais?.cancel()
        travail = null; relais = null
        import?.remetAZero(); import = null
        dernier = null
        _etat.value = EtatImport()
    }

    /** [annule], puis attend (2 s au plus) que l'import soit bien arrêté. */
    suspend fun annuleEtAttends() {
        val t = travail
        annule()
        withTimeoutOrNull(2_000) { t?.join() }
    }

    /** « Effacer ma santé et mon sport sur le site », « Oublier la montre » : un prochain import renverra tout. */
    fun oublie(ctx: Context) = oublie(ctx.applicationContext.filesDir)

    private fun oublie(filesDir: File) { runCatching { File(filesDir, MEMOIRE).delete() } }

    /** [toutRenvoyerEtAttends], lancé hors de l'écran. */
    fun toutRenvoyer(filesDir: File) { portee.launch { toutRenvoyerEtAttends(filesDir) } }

    /**
     * « Tout renvoyer » ([filesDir] : celui de l'application) : l'import en cours s'arrête, et on attend qu'il soit
     * bien arrêté (2 s au plus) avant d'effacer sa mémoire (sinon un dernier fichier passé l'y remettrait) ; ce que la
     * file a mis de côté repart en attente vers le site ; l'écran demande de choisir à nouveau l'export. Sans risque :
     * le site dédoublonne les séances par identifiant et fusionne les jours.
     */
    suspend fun toutRenvoyerEtAttends(filesDir: File) {
        annuleEtAttends()
        oublie(filesDir)
        Montre.remetDeCoteEnAttente()
        _etat.value = EtatImport(message = RECHOISIR)
    }
}

/** Ce que l'écran demande. */
class ActionsImport(
    val onChoisir: () -> Unit = {},
    val onArreter: () -> Unit = {},
    val onReprendre: (() -> Unit)? = null,
    val onFermer: () -> Unit = {},
    /** « Tout renvoyer » : oublie ce que l'import a passé, remet en attente ce qui était de côté, puis demande l'export ; null : pas de bouton. */
    val onToutRenvoyer: (() -> Unit)? = null,
)

private val CHEMIN = "Gadgetbridge › Réglages › Gestion des données › Exporter"

/** « Importer l'historique de Gadgetbridge » : l'explication, puis l'avancement, puis le bilan. */
@Composable
fun ImportVue(e: EtatImport, a: ActionsImport) {
    Column(Modifier.fillMaxSize().fondIgor()) {
        TitrePage("Historique de Gadgetbridge", a.onFermer)
        Column(Modifier.fillMaxWidth().defileSansCouper().padding(horizontal = 16.dp, vertical = 6.dp)) {
            when (e.phase) {
                PhaseImport.Repos -> {
                    Tuile("Reprendre vos données", Modifier.fillMaxWidth()) {
                        Text("Igor peut reprendre les séances, les nuits et le suivi de la journée que Gadgetbridge a gardés.",
                            style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 6.dp))
                        Text("1. Dans $CHEMIN.", style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 8.dp))
                        Text("2. Ici, choisissez le fichier zip obtenu.", style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 4.dp))
                    }
                    e.message?.let { Sous(it, IgorColors.ambre, 3) }
                    Confidentialite()
                    Bouton("Choisir l'export (.zip)", a.onChoisir, Modifier.padding(top = 18.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
                }
                PhaseImport.Lecture -> Sous("Lecture de l'export…")
                PhaseImport.Envoi -> {
                    Tuile("Import en cours", Modifier.fillMaxWidth()) {
                        Chiffre(Formats.entier(e.faits), "sur ${Formats.entier(e.total)} fichiers")
                        Barre(if (e.total > 0) e.faits.toFloat() / e.total else 0f)
                        Compteurs(e)
                        if (e.attenteSite) Sous("En attente de l'envoi au site…", IgorColors.ambre)
                        Sous("Vous pouvez quitter cet écran : l'import continue.", IgorColors.sourd)
                    }
                    Bouton("Arrêter", a.onArreter, Modifier.padding(top = 18.dp).fillMaxWidth())
                }
                PhaseImport.Fini -> {
                    Tuile("Import terminé", Modifier.fillMaxWidth()) {
                        Chiffre(Formats.entier(e.envoyes), if (e.envoyes > 1) "fichiers importés" else "fichier importé")
                        Compteurs(e)
                        e.message?.let { Sous(it, IgorColors.ambre, 3) }
                        Sous("Igor range chaque donnée et l'envoie au site : comptez quelques minutes.", IgorColors.texte, 3)
                    }
                    Bouton("Terminé", a.onFermer, Modifier.padding(top = 18.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
                    a.onToutRenvoyer?.let { ToutRenvoyer(it) }
                }
                PhaseImport.Arrete -> {
                    Tuile("Import arrêté", Modifier.fillMaxWidth()) {
                        Chiffre(Formats.entier(e.faits), "sur ${Formats.entier(e.total)} fichiers")
                        Compteurs(e)
                        Sous("Ce qui est passé reste acquis : l'import reprendra au fichier suivant.", IgorColors.texte, 3)
                    }
                    a.onReprendre?.let { Bouton("Reprendre", it, Modifier.padding(top = 18.dp).fillMaxWidth(), SorteBouton.PRINCIPAL) }
                    Bouton("Fermer", a.onFermer, Modifier.padding(top = 10.dp).fillMaxWidth())
                }
                PhaseImport.Erreur -> {
                    Tuile(null, Modifier.fillMaxWidth()) {
                        Text(e.message ?: "L'import n'a pas pu se faire.", style = txt.copy(fontSize = 16.sp, color = IgorColors.ambre))
                        if (e.total > 0) Compteurs(e)
                    }
                    a.onReprendre?.let { Bouton("Reprendre", it, Modifier.padding(top = 18.dp).fillMaxWidth(), SorteBouton.PRINCIPAL) }
                    Bouton("Choisir un autre fichier", a.onChoisir, Modifier.padding(top = 10.dp).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Compteurs(e: EtatImport) {
    Sous("${e.seances} séance${s(e.seances)} · ${e.nuits} nuit${s(e.nuits)} · ${Formats.entier(e.suivis)} fichier${s(e.suivis)} de suivi", IgorColors.texte)
    if (e.jours > 0) Sous("${Formats.entier(e.jours)} jour${s(e.jours)} reçu${s(e.jours)} par Igor")
    if (e.apercus > 0) Sous("${Formats.entier(e.apercus)} aperçu${s(e.apercus)} santé (dans Santé, pas dans Sport)")
    if (e.dejaLa > 0) Sous("${Formats.entier(e.dejaLa)} déjà importé${s(e.dejaLa)} : pas renvoyé${s(e.dejaLa)}")
    if (e.erreurs > 0) Sous("${e.erreurs} refusé${s(e.erreurs)} par Igor Connect", IgorColors.ambre)
    if (e.tropGros > 0) Sous("${e.tropGros} trop gros (plus de 10 Mo), laissé${s(e.tropGros)} de côté", IgorColors.ambre)
}

private fun s(n: Int) = if (n > 1) "s" else ""

/** « Tout renvoyer », avec ce qu'il fait (aussi dans les réglages de la montre). */
@Composable
fun ToutRenvoyer(onToutRenvoyer: () -> Unit, modifier: Modifier = Modifier.padding(top = 10.dp).fillMaxWidth()) {
    Column(modifier) {
        Text(TOUT_RENVOYER, style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp))
        Bouton("Tout renvoyer", onToutRenvoyer, Modifier.padding(top = 4.dp).fillMaxWidth())
    }
}

const val TOUT_RENVOYER = "Une séance manque ? « Tout renvoyer » oublie ce que l'import a déjà passé et redonne au site ce qu'il avait refusé ; " +
    "choisissez ensuite à nouveau l'export : tout repart. Sans risque, le site ne garde rien en double."

@Composable
private fun Confidentialite() {
    Tuile(null, Modifier.padding(top = 10.dp).fillMaxWidth()) {
        Text("Seuls les fichiers de la montre sont lus. Les réglages, la base et les journaux de Gadgetbridge ne sont jamais ouverts. " +
            "Les données passent par Igor Connect, puis le site d'Igor, comme celles de la montre.",
            style = txt.copy(fontSize = 14.sp, color = IgorColors.pale))
    }
}

@Composable
private fun Barre(f: Float) {
    Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(8.dp).rail(4.dp)) {
        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(vertSante))
    }
}

/** L'écran de l'import : il choisit le zip (document, lecture seule), puis suit l'import d'[ImportMontre]. */
class ImportGadgetbridgeActivity : ComponentActivity() {
    private val choix = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && uri.scheme == "content") ImportMontre.lance(this, uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Montre.branche(this)
        setContent {
            val e by ImportMontre.etat.collectAsState()
            val reprendre = ImportMontre.dernier?.let { u -> { ImportMontre.lance(this, u) } }
            Box(Modifier.fillMaxSize().fondIgor().margesFenetre()) {
                ImportVue(e, ActionsImport(::choisir, ImportMontre::arrete, reprendre, ::finish) { ImportMontre.toutRenvoyer(filesDir) })
            }
        }
    }

    private fun choisir() {
        runCatching { choix.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
    }
}
