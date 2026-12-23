// Igor Connect (AGPL-3.0, voir LICENSE) : le seul écran, « Essai » : l'état de la montre et trois essais.
package work.igor.connect

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import work.igor.connect.contrat.Canal
import work.igor.connect.contrat.Direct
import work.igor.connect.contrat.Synchroniser
import java.util.Date

/**
 * L'état (Igor, Bluetooth, montre, batterie, dernière synchronisation, derniers échanges) et trois boutons :
 * « Appairer », « Synchroniser », « Pouls en direct ». Le pouls s'affiche le temps de l'essai, n'est jamais gardé, et
 * le direct s'arrête quand l'écran n'est plus visible. De simples vues d'Android, palette et police d'Igor (Barlow).
 */
class EssaiActivity : Activity() {
    private lateinit var connect: Connect
    private lateinit var colonne: LinearLayout
    private var portee: CoroutineScope? = null
    private var direct = false
    private var bpm: Int? = null
    private var message: String? = null
    private var appairerApresPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        connect = Connect.de(this)
        colonne = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(40), dp(24), dp(24)) }
        setContentView(ScrollView(this).apply { setBackgroundColor(FOND); addView(colonne) })
        if (savedInstanceState == null && intent?.action == ACTION_APPAIRER) appairer()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_APPAIRER) appairer()
    }

    override fun onStart() {
        super.onStart()
        val p = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        portee = p
        p.launch { connect.pilote.etat.collect { dessine() } }
        p.launch { connect.journal.dernier.collect { dessine() } }
        p.launch { connect.appairage.appairee.collect { dessine() } }
        p.launch { connect.pilote.pouls.collect { bpm = it.bpm; dessine() } }
    }

    override fun onStop() {
        portee?.cancel()
        portee = null
        if (direct) {
            direct = false
            bpm = null
            connect.pilote.recevoir(Direct(false))
        }
        super.onStop()
    }

    // ---------- Les gestes ----------

    private fun appairer() {
        val manquantes = permissionsManquantes()
        if (manquantes.isNotEmpty()) {
            appairerApresPermission = true
            requestPermissions(manquantes.toTypedArray(), DEMANDE_PERMISSIONS)
            return
        }
        connect.journal.note(Evenement.Appairage)
        connect.appairage.demander(this) { raison -> message = "Appairage : $raison."; dessine() }
    }

    private fun permissionsManquantes(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, resultats: IntArray) {
        super.onRequestPermissionsResult(code, permissions, resultats)
        if (code != DEMANDE_PERMISSIONS || !appairerApresPermission) return
        appairerApresPermission = false
        if (connect.lien.bluetoothPermis()) {
            connect.appairage.demander(this) { raison -> message = "Appairage : $raison."; dessine() }
        } else {
            message = "Sans l'autorisation « Appareils à proximité », Igor Connect ne peut pas joindre la montre."
            dessine()
        }
    }

    @Deprecated("Activité simple, sans AndroidX")
    @Suppress("DEPRECATION")
    override fun onActivityResult(code: Int, resultat: Int, donnees: Intent?) {
        super.onActivityResult(code, resultat, donnees)
        if (code != Appairage.DEMANDE) return
        message = if (connect.appairage.resultat(resultat, donnees)) {
            "Montre appairée. Si la montre le demande, acceptez l'appairage sur elle."
        } else {
            "Appairage annulé."
        }
        dessine()
    }

    // ---------- L'écran ----------

    private fun dessine() {
        colonne.removeAllViews()
        val etat = connect.pilote.etat.value
        val appairee = connect.appairage.appairee.value
        texte("Igor Connect", 24f, TEXTE, haut = 0)
        texte("Elle tient la montre pour l'application Igor : synchronisation, pouls en direct, notifications. " +
            "Elle n'a pas Internet ; les données vont à Igor, puis sont effacées d'ici.", 14f, PALE)

        when (igorPresente()) {
            true -> ligne("Igor", "installée, autorisée", true)
            false -> ligne("Igor", "installée, mais pas de la même publication", false)
            null -> ligne("Igor", "absente de ce téléphone", false)
        }
        val permis = connect.lien.bluetoothPermis()
        val bt = runCatching { connect.appairage.adaptateur()?.isEnabled }.getOrNull()
        ligne("Bluetooth", when {
            !permis -> "« Appareils à proximité » non accordé"
            bt == true -> "allumé"
            bt == false -> "éteint"
            else -> "absent"
        }, permis && bt == true)
        ligne("Montre", when {
            !appairee -> "pas appairée"
            etat.connectee -> "${etat.nom ?: "connectée"}, connectée"
            else -> "appairée, pas à portée"
        }, etat.connectee)
        etat.batterie?.let { ligne("Batterie de la montre", "$it %", it > 15) }
        val economie = !Batterie.exemptee(this)
        ligne("Économie de batterie", if (economie) "active : Android peut arrêter Connect" else "Connect exemptée", !economie)
        etat.derniereSynchro?.let { texte("Dernière synchronisation : ${heure(it)}", 14f, PALE) }
        val derniers = connect.journal.derniers(5)
        if (derniers.isNotEmpty()) {
            texte("Derniers échanges", 15f, TEXTE)
            derniers.forEach { texte("${heure(it.t)} — ${it.evenement.texte}", 13f, PALE, haut = 4) }
        }

        bouton(if (appairee) "Appairer une autre montre" else "Appairer la montre") { appairer() }
        if (economie) bouton("Exempter de l'économie de batterie") { Batterie.demander(this) }
        bouton("Synchroniser") {
            connect.pilote.recevoir(Synchroniser)
            message = if (etat.connectee) "Synchronisation demandée." else "La montre n'est pas à portée : elle sera synchronisée à son retour."
            dessine()
        }
        bouton(if (direct) "Arrêter le pouls en direct" else "Pouls en direct") {
            direct = !direct
            bpm = null
            connect.pilote.recevoir(Direct(direct))
            dessine()
        }
        if (direct) {
            texte(bpm?.let { "$it bpm" } ?: (if (etat.connectee) "en attente de la montre…" else "montre pas à portée"),
                if (bpm != null) 40f else 15f, ROUGE)
            if (etat.connectee && !etat.direct && bpm == null) {
                texte("Le pouls en direct demande le protocole « V2 » de la montre.", 13f, PALE)
            }
        }
        message?.let { texte(it, 13f, AMBRE) }
    }

    /** L'application Igor : null absente, false présente sans la permission de signature, true prête. */
    private fun igorPresente(): Boolean? {
        val la = runCatching { packageManager.getPackageInfo(Canal.PAQUET_IGOR, 0) }.isSuccess
        if (!la) return null
        return packageManager.checkPermission(Canal.PERMISSION, Canal.PAQUET_IGOR) == PackageManager.PERMISSION_GRANTED
    }

    private fun heure(t: Long): String = DateFormat.getTimeFormat(this).format(Date(t))

    private fun ligne(nom: String, etat: String, bien: Boolean) = texte("$nom : $etat", 15f, if (bien) TEXTE else AMBRE)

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
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(16) }
        })
    }

    private fun barlow(): Typeface = runCatching { resources.getFont(R.font.barlow_regular) }.getOrDefault(Typeface.DEFAULT)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        /** Ouvrir l'écran et montrer tout de suite le choix de la montre (ordre Appairer d'Igor). */
        const val ACTION_APPAIRER = work.igor.connect.contrat.Canal.ACTION_APPAIRER
        private const val DEMANDE_PERMISSIONS = 1
        // Les gris de ThemeIgor (ce module ne dépend pas de `commun`).
        private val FOND = Color.parseColor("#202020")
        private val CARTE = Color.parseColor("#292929")
        private val TEXTE = Color.parseColor("#ECE7DE")
        private val PALE = Color.parseColor("#A29C92")
        private val AMBRE = Color.parseColor("#E2A94A")
        private val ROUGE = Color.parseColor("#E5323B")
    }
}
