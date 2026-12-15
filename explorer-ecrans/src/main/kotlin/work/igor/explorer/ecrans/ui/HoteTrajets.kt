package work.igor.explorer.ecrans.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import work.igor.commun.explorer.TrajetsDemandes
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.explorer.Gpx
import work.igor.commun.explorer.TraceGpx
import work.igor.commun.montre.parcours.EchangeParcours
import work.igor.commun.explorer.TracesGardees
import work.igor.commun.explorer.SocleTrajets
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.ModeExplorer
import work.igor.explorer.ecrans.etat.Panneau

/**
 * Ce que l'activité d'Explorer fait pour les transports, les sentiers et les trajets (ici pour que ce soit compilé et
 * essayé avec les écrans) : partager, ouvrir un lien, choisir un fichier GPX (lu hors du fil de l'écran), garder les
 * tracés dans un fichier privé de l'application, et revenir au mode trajet quand on touche la notification « Trajet en cours ».
 */
class HoteTrajets(private val activite: ComponentActivity, private val etat: ExplorerEtat) {
    private val prefs = activite.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var choix: ActivityResultLauncher<Array<String>>? = null
    /** Les tracés gardés : un fichier privé de l'application (plus les préférences, trop petites pour 8 tracés). */
    private val fichier = File(activite.filesDir, FICHIER)

    init {
        activite.lifecycleScope.launch {
            val l = withContext(disque) { TracesGardees.lis(lisTraces()) }
            // Un tracé importé pendant la lecture n'est pas écrasé.
            if (etat.sentiers.gardees.value.isEmpty()) etat.sentiers.charge(l)
        }
        // Écrit même si l'écran se ferme juste après (portée du processus, pas celle de l'activité).
        etat.sentiers.range = { l -> ecritures.launch { gardeTraces(TracesGardees.enTexte(l)) } }
        // Sans propriétaire de cycle de vie : permis à tout moment ; désinscrit avec l'activité (detache).
        choix = activite.activityResultRegistry.register(CLE, ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::lisGpx) }
    }

    fun detache() { choix?.unregister(); choix = null }

    /** L'intention qui a ouvert (ou rouvert) Explorer : « mode=trajet » depuis la notification du socle. */
    fun intent(i: Intent?) {
        if (i?.getStringExtra(EXTRA_MODE) == MODE_TRAJET && SocleTrajets.enCours.value != null) etat.passeEnMode(ModeExplorer.TRAJET)
        // « Itinéraire vers … » (l'ordre « destination » d'Igor, sa notification touchée) : le choix du trajet, prêt,
        // avec le jeton de ce processus (TrajetsDemandes) ; sans lui, Explorer s'ouvre comme d'habitude. Rien ne part seul.
        destination(i)?.let(etat.itineraires::demandeDeDehors)
    }

    private fun destination(i: Intent?): work.igor.commun.explorer.TrajetDemande? {
        if (i == null || !i.hasExtra(TrajetsDemandes.EXTRA_JETON)) return null
        // Pris une fois : une activité recréée (même intention) ne rouvre pas le choix.
        val jeton = runCatching { i.getStringExtra(TrajetsDemandes.EXTRA_JETON) }.getOrNull()
        runCatching { i.removeExtra(TrajetsDemandes.EXTRA_JETON) }
        return runCatching {
            TrajetsDemandes.depuisExtras(
                jeton, i.getStringExtra(TrajetsDemandes.EXTRA_NOM),
                if (i.hasExtra(TrajetsDemandes.EXTRA_LAT)) i.getDoubleExtra(TrajetsDemandes.EXTRA_LAT, Double.NaN) else null,
                if (i.hasExtra(TrajetsDemandes.EXTRA_LON)) i.getDoubleExtra(TrajetsDemandes.EXTRA_LON, Double.NaN) else null,
                i.getStringExtra(TrajetsDemandes.EXTRA_MODE),
            )
        }.getOrNull()
    }

    /** La taille de l'écran en dp, pour les carreaux de la vue. */
    fun taille(): Pair<Int, Int> = activite.resources.configuration.let { it.screenWidthDp.coerceAtLeast(200) to it.screenHeightDp.coerceAtLeast(200) }

    fun partage(titre: String, texte: String) {
        val envoi = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, titre).putExtra(Intent.EXTRA_TEXT, texte)
        lance(Intent.createChooser(envoi, titre))
    }

    fun ouvreLien(url: String) {
        // Seulement le web : rien d'autre ne sort d'Explorer par ici.
        if (!url.startsWith("https://") && !url.startsWith("http://")) return
        // Comme un lien touché dans un navigateur : seule une application qui accepte les liens du web l'ouvre.
        lance(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
    }

    fun importeGpx() {
        try { choix?.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "application/octet-stream", "*/*")) }
        catch (_: ActivityNotFoundException) { etat.sentiers.message.value = "Aucune application pour choisir un fichier sur ce téléphone." }
    }

    /** Igor Connect est installée (elle porte l'envoi à la montre). */
    fun montrePossible(): Boolean = runCatching {
        activite.packageManager.getPackageInfo(EchangeParcours.PAQUET_CONNECT, 0); true
    }.getOrDefault(false)

    /** Le tracé devient un petit GPX du cache privé, que l'écran « Envoyer à la montre » de l'application relit. */
    fun envoieMontre(t: TraceGpx) {
        activite.lifecycleScope.launch {
            val nom = withContext(disque) {
                runCatching {
                    val dossier = File(activite.cacheDir, EchangeParcours.DOSSIER).apply { mkdirs() }
                    // Les anciens fichiers d'Explorer s'en vont (un seul à la fois suffit).
                    dossier.listFiles()?.forEach { if (it.name.startsWith("explorer-")) it.delete() }
                    val n = EchangeParcours.nouveauNom(System.currentTimeMillis())
                    File(dossier, n).writeText(EchangeParcours.gpx(t.nom, t.lignes))
                    n
                }.getOrNull()
            } ?: return@launch
            lance(Intent().setClassName(activite.packageName, EchangeParcours.ACTIVITE).putExtra(EchangeParcours.EXTRA, nom))
        }
    }

    /** Le fichier des tracés ; la première fois, ce que les préférences gardaient (repris, puis effacé d'elles). */
    private fun lisTraces(): String? {
        if (fichier.isFile) return runCatching { fichier.readText() }.getOrNull()
        val ancien = prefs.getString(TRACES, null) ?: return null
        gardeTraces(ancien)
        prefs.edit().remove(TRACES).apply()
        return ancien
    }

    private fun gardeTraces(texte: String) {
        // Écrit à côté puis renommé : un arrêt en plein milieu ne laisse pas un fichier à moitié écrit.
        runCatching {
            val tmp = File(fichier.parentFile, "$FICHIER.tmp")
            tmp.writeText(texte)
            if (!tmp.renameTo(fichier)) { fichier.delete(); tmp.renameTo(fichier) }
        }
    }

    private fun lisGpx(uri: Uri) {
        // Le fichier est lu (disque) puis analysé (Default) hors du fil de l'écran.
        activite.lifecycleScope.launch { litGpx(uri) }
    }

    private suspend fun litGpx(uri: Uri) {
        val r = activite.contentResolver
        val lu = withContext(Dispatchers.IO) { lisFichier(r, uri) }
        if (lu.second == null) { etat.sentiers.message.value = "Ce fichier est illisible ou trop gros (6 Mo au plus)."; return }
        if (etat.sentiers.importe(lu.second!!, lu.first)) etat.panneaux.ouvre(Panneau.SENTIER)
    }

    private fun lisFichier(r: android.content.ContentResolver, uri: Uri): Pair<String?, String?> {
        val nom = runCatching {
            r.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        // Lu par morceaux, jamais plus de Gpx.TAILLE_MAX : un fichier énorme est refusé sans tout charger.
        val texte = runCatching {
            r.openInputStream(uri)?.use { flux ->
                val tampon = java.io.ByteArrayOutputStream()
                val b = ByteArray(64 * 1024)
                while (true) {
                    val n = flux.read(b)
                    if (n < 0) break
                    tampon.write(b, 0, n)
                    if (tampon.size() > Gpx.TAILLE_MAX) return@use null
                }
                tampon.toString("UTF-8")
            }
        }.getOrNull()
        return nom to texte
    }

    private fun lance(i: Intent) {
        try { activite.startActivity(i) } catch (_: ActivityNotFoundException) { }
    }

    companion object {
        const val EXTRA_MODE = "work.igor.explorer.MODE"
        const val MODE_TRAJET = "trajet"
        private const val PREFS = "explorer-traces"
        private const val TRACES = "traces-gpx"
        private const val FICHIER = "explorer-traces.json"
        /** Les écritures du fichier, une à la fois et dans l'ordre, hors du fil de l'écran. */
        private val disque = Dispatchers.IO.limitedParallelism(1)
        private val ecritures = CoroutineScope(SupervisorJob() + disque)
        private const val CLE = "explorer-gpx"
    }
}
