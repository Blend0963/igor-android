package work.igor.liaison

import work.igor.commun.theme.ThemeIgor
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import work.igor.commun.liaison.LiaisonContrat
import java.util.Date

/**
 * Le seul écran : « Igor Liaison est prête », ce qui lui manque, le dernier ordre reçu, et un essai (allumer le
 * Bluetooth). De simples vues d'Android, dans la palette d'Igor et sa police (Barlow).
 */
class EtatActivity : Activity() {
    private lateinit var colonne: LinearLayout
    private var essai: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        colonne = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(40), dp(24), dp(24)) }
        setContentView(ScrollView(this).apply { setBackgroundColor(FOND); addView(colonne) })
    }

    override fun onResume() {
        super.onResume()
        dessine()
    }

    private fun dessine() {
        colonne.removeAllViews()
        val igor = igorPresente()
        val proximite = Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val prete = igor == true && proximite
        texte(if (prete) "Igor Liaison est prête" else "Igor Liaison", 24f, TEXTE, haut = 0)
        texte("Elle n'a pas d'écran à elle : quand le téléphone est posé sur le socle de la voiture et que la voiture (ou son " +
            "autoradio) démarre, l'application Igor lui demande d'allumer le Bluetooth et de se connecter à la voiture.", 14f, PALE)

        when (igor) {
            true -> ligne("Igor", "installée, autorisée à lui parler", true)
            false -> {
                ligne("Igor", "installée, mais pas autorisée", false)
                texte("Les deux applications doivent venir de la même publication (même signature), dans l'ordre que vous " +
                    "voulez. Réinstallez celle qui vient d'ailleurs, ou toutes les deux depuis la même publication d'Igor.", 13f, AMBRE)
            }
            null -> ligne("Igor", "absente de ce téléphone", false)
        }
        val bt = runCatching { Bluetooth.adaptateur(this)?.isEnabled }.getOrNull()
        ligne("Bluetooth", when (bt) { true -> "allumé"; false -> "éteint"; null -> "absent ou illisible" }, bt == true)
        if (Build.VERSION.SDK_INT >= 31) {
            ligne("Appareils à proximité", if (proximite) "accordé" else "non accordé", proximite)
            if (!proximite) bouton("Ouvrir les autorisations de Liaison") {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        }
        Dernier.lis(this)?.let { (ordre, r, a) ->
            texte("Dernier ordre : $ordre — ${r.phrase}, ${DateFormat.getTimeFormat(this).format(Date(a))}", 13f, PALE)
        }
        bouton("Essai : allumer le Bluetooth") {
            val r = Bluetooth.allume(this)
            essai = "Essai : ${r.phrase}." + if (r.mot == "ok") " Le Bluetooth s'allume (quelques secondes)." else ""
            dessine()
        }
        essai?.let { texte(it, 13f, TEXTE) }
    }

    /** L'application Igor : null absente, false présente sans la permission de signature, true prête. */
    private fun igorPresente(): Boolean? {
        val pm = packageManager
        val la = runCatching { pm.getPackageInfo(IGOR, 0) }.isSuccess
        if (!la) return null
        return pm.checkPermission(LiaisonContrat.PERMISSION, IGOR) == PackageManager.PERMISSION_GRANTED
    }

    private fun ligne(nom: String, etat: String, bien: Boolean) {
        texte("$nom : $etat", 15f, if (bien) TEXTE else AMBRE)
    }

    private fun texte(t: String, taille: Float, couleur: Int, haut: Int = 14) {
        colonne.addView(TextView(this).apply {
            text = t; textSize = taille; setTextColor(couleur); typeface = barlow()
            setPadding(0, dp(haut), 0, 0)
        })
    }

    private fun bouton(t: String, action: () -> Unit) {
        colonne.addView(TextView(this).apply {
            text = t; textSize = 15f; setTextColor(AMBRE); typeface = barlow(); gravity = Gravity.CENTER
            background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(CARTE) }
            setPadding(dp(16), dp(12), dp(16), dp(12))
            isClickable = true
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) }
        })
    }

    private fun barlow(): Typeface = runCatching { resources.getFont(R.font.barlow_regular) }.getOrDefault(Typeface.DEFAULT)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val IGOR = "work.igor.telephone"
        val FOND = ThemeIgor.MATIERE.toInt()
        val CARTE = ThemeIgor.BOSSE_BAS.toInt()
        val TEXTE = Color.parseColor("#ECE7DE")
        val PALE = ThemeIgor.PALE.toInt()
        val AMBRE = Color.parseColor("#E2A94A")
    }
}
