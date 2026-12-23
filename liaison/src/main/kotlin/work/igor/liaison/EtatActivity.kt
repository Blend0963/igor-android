package work.igor.liaison

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import work.igor.commun.liaison.LiaisonContrat
import work.igor.compagnon.PageCompagnon
import java.util.Date

/**
 * Le seul écran : « Igor Liaison est prête », ce qui lui manque, le dernier ordre reçu, et un essai (allumer le
 * Bluetooth). Ce qu'il dit est dans [ecranLiaison] ; son dessin, le thème d'Igor, dans [PageCompagnon].
 */
class EtatActivity : Activity() {
    private lateinit var page: PageCompagnon
    private var essai: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = PageCompagnon(this, ::geste).also { it.installe(this) }
    }

    override fun onResume() {
        super.onResume()
        dessine()
    }

    private fun dessine() = page.montre(ecranLiaison(EtatLiaison(
        igor = igorPresente(),
        bluetooth = runCatching { Bluetooth.adaptateur(this)?.isEnabled }.getOrNull(),
        proximite = if (Build.VERSION.SDK_INT < 31) null else checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED,
        dernier = Dernier.lis(this)?.let { (ordre, r, a) -> DernierOrdre(ordre, r, DateFormat.getTimeFormat(this).format(Date(a))) },
        essai = essai,
    )))

    private fun geste(g: String) {
        when (g) {
            AUTORISATIONS -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            ESSAI -> {
                val r = Bluetooth.allume(this)
                essai = "Essai : ${r.phrase}." + if (r.mot == "ok") " Le Bluetooth s'allume (quelques secondes)." else ""
                dessine()
            }
        }
    }

    /** L'application Igor : null absente, false présente sans la permission de signature, true prête. */
    private fun igorPresente(): Boolean? {
        val pm = packageManager
        val la = runCatching { pm.getPackageInfo(IGOR, 0) }.isSuccess
        if (!la) return null
        return pm.checkPermission(LiaisonContrat.PERMISSION, IGOR) == PackageManager.PERMISSION_GRANTED
    }

    private companion object {
        const val IGOR = "work.igor.telephone"
    }
}
