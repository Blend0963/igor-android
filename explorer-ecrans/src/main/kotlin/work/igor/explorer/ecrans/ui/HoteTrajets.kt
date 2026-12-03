package work.igor.explorer.ecrans.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import work.igor.commun.explorer.Gpx
import work.igor.commun.explorer.SocleTrajets
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.ModeExplorer
import work.igor.explorer.ecrans.etat.Panneau

/**
 * Ce que l'activité d'Explorer fait pour les transports, les sentiers et les trajets (ici pour que ce soit compilé et
 * essayé avec les écrans) : partager, ouvrir un lien, choisir un fichier GPX, garder les tracés dans les préférences
 * de l'appareil, et revenir au mode trajet quand on touche la notification « Trajet en cours ».
 */
class HoteTrajets(private val activite: ComponentActivity, private val etat: ExplorerEtat) {
    private val prefs = activite.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var choix: ActivityResultLauncher<Array<String>>? = null

    init {
        etat.sentiers.charge(lisTraces())
        etat.sentiers.range = ::gardeTraces
        // Sans propriétaire de cycle de vie : permis à tout moment ; désinscrit avec l'activité (detache).
        choix = activite.activityResultRegistry.register(CLE, ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::lisGpx) }
    }

    fun detache() { choix?.unregister(); choix = null }

    /** L'intention qui a ouvert (ou rouvert) Explorer : « mode=trajet » depuis la notification du socle. */
    fun intent(i: Intent?) {
        if (i?.getStringExtra(EXTRA_MODE) == MODE_TRAJET && SocleTrajets.enCours.value != null) etat.passeEnMode(ModeExplorer.TRAJET)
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
        lance(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    fun importeGpx() {
        try { choix?.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "application/octet-stream", "*/*")) }
        catch (_: ActivityNotFoundException) { etat.sentiers.message.value = "Aucune application pour choisir un fichier sur ce téléphone." }
    }

    fun lisTraces(): String? = prefs.getString(TRACES, null)
    fun gardeTraces(texte: String) { prefs.edit().putString(TRACES, texte).apply() }

    private fun lisGpx(uri: Uri) {
        val r = activite.contentResolver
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
        if (texte == null) { etat.sentiers.message.value = "Ce fichier est illisible ou trop gros (6 Mo au plus)."; return }
        if (etat.sentiers.importe(texte, nom)) etat.panneaux.ouvre(Panneau.SENTIER)
    }

    private fun lance(i: Intent) {
        try { activite.startActivity(i) } catch (_: ActivityNotFoundException) { }
    }

    companion object {
        const val EXTRA_MODE = "work.igor.explorer.MODE"
        const val MODE_TRAJET = "trajet"
        private const val PREFS = "explorer-traces"
        private const val TRACES = "traces-gpx"
        private const val CLE = "explorer-gpx"
    }
}
