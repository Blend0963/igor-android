// Igor Connect (AGPL-3.0, voir LICENSE) : le seul écran, « Essai » : l'état de la montre et trois essais.
package work.igor.connect

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import work.igor.compagnon.PageCompagnon
import work.igor.connect.contrat.Canal
import work.igor.connect.contrat.Direct
import work.igor.connect.contrat.Synchroniser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * L'état (Igor, Bluetooth, montre, batterie, dernière synchronisation, derniers échanges) et trois boutons :
 * « Appairer », « Synchroniser », « Pouls en direct ». Le pouls s'affiche le temps de l'essai, n'est jamais gardé, et
 * le direct s'arrête quand l'écran n'est plus visible. Ce qu'il dit est dans [ecranConnect] ; son dessin, le thème d'Igor,
 * dans [PageCompagnon].
 */
class EssaiActivity : Activity() {
    private lateinit var connect: Connect
    private lateinit var page: PageCompagnon
    private var portee: CoroutineScope? = null
    private var direct = false
    private var bpm: Int? = null
    private var message: String? = null
    private var appairerApresPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        connect = Connect.de(this)
        page = PageCompagnon(this, ::geste).also { it.installe(this) }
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
        val etat = connect.pilote.etat.value
        page.montre(ecranConnect(EtatConnect(
            igor = igorPresente(),
            bluetoothPermis = connect.lien.bluetoothPermis(),
            bluetooth = runCatching { connect.appairage.adaptateur()?.isEnabled }.getOrNull(),
            appairee = connect.appairage.appairee.value, connectee = etat.connectee, nom = etat.nom, batterie = etat.batterie,
            synchro = etat.derniereSynchro?.let { Moment(heure(it), jour(it)) },
            exemptee = Batterie.exemptee(this),
            direct = direct, directOuvert = etat.direct, bpm = bpm,
            echanges = connect.journal.derniers(5).map { it.evenement.texte to heure(it.t) },
            message = message,
        )))
    }

    private fun geste(g: String) {
        when (g) {
            APPAIRER -> appairer()
            EXEMPTER -> Batterie.demander(this)
            SYNCHRONISER -> {
                connect.pilote.recevoir(Synchroniser)
                message = if (connect.pilote.etat.value.connectee) "Synchronisation demandée." else "La montre n'est pas à portée : elle sera synchronisée à son retour."
                dessine()
            }
            POULS -> {
                direct = !direct
                bpm = null
                message = null
                connect.pilote.recevoir(Direct(direct))
                dessine()
            }
        }
    }

    /** L'application Igor : null absente, false présente sans la permission de signature, true prête. */
    private fun igorPresente(): Boolean? {
        val la = runCatching { packageManager.getPackageInfo(Canal.PAQUET_IGOR, 0) }.isSuccess
        if (!la) return null
        return packageManager.checkPermission(Canal.PERMISSION, Canal.PAQUET_IGOR) == PackageManager.PERMISSION_GRANTED
    }

    private fun heure(t: Long): String = DateFormat.getTimeFormat(this).format(Date(t))

    private fun jour(t: Long): String = when {
        DateUtils.isToday(t) -> "aujourd'hui"
        DateUtils.isToday(t + DateUtils.DAY_IN_MILLIS) -> "hier"
        else -> SimpleDateFormat("d MMMM", Locale.FRENCH).format(Date(t))
    }

    companion object {
        /** Ouvrir l'écran et montrer tout de suite le choix de la montre (ordre Appairer d'Igor). */
        const val ACTION_APPAIRER = work.igor.connect.contrat.Canal.ACTION_APPAIRER
        private const val DEMANDE_PERMISSIONS = 1
        // Les gris de ThemeIgor (ce module ne dépend pas de `commun`).
    }
}
