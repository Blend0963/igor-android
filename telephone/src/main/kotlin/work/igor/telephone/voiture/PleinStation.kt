package work.igor.telephone.voiture

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.explorer.guidage.Carburant
import work.igor.commun.explorer.guidage.StationService
import work.igor.commun.voiture.ClientPompe
import work.igor.commun.voiture.ClientTrajets
import work.igor.commun.voiture.Envoi
import work.igor.commun.voiture.MontantPaye
import work.igor.commun.voiture.PleinAttendu
import work.igor.commun.voiture.PleinPropose
import work.igor.commun.voiture.PleinTelephone
import work.igor.commun.voiture.StationPlein
import work.igor.telephone.MainActivity
import work.igor.telephone.Notices
import work.igor.telephone.R
import work.igor.telephone.Site

/**
 * Le plein proposé par le téléphone (croquis 242, B et C) : la voiture quittée à 50 m d'une station ([FinTrajetLink]), une seule
 * notification, sans son ni montre. Le montant se tape dedans, se lit sur le ticket, ou dans la notification du paiement ;
 * « Noter » reste toujours à la personne. Tout s'efface après 4 h, ou dès que le plein est noté ailleurs.
 */
object PleinStation {
    private const val PREFS = "igor-plein"
    private const val CLE = "attendu"
    const val ACTION_MONTANT = "work.igor.telephone.plein.MONTANT"
    const val ACTION_NOTER = "work.igor.telephone.plein.NOTER"
    private const val CHAMP = "montant"
    private const val VEILLE_MS = 2 * 60_000L

    internal val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val envoi = Mutex()
    /** Le plein attendu ; null : aucun. L'écran le suit. */
    val attendu = MutableStateFlow<PleinAttendu?>(null)
    private var lu = false
    private var vuA = 0L

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized fun lit(c: Context): PleinAttendu? {
        if (!lu) { lu = true; attendu.value = PleinAttendu.lit(prefs(c).getString(CLE, null)) }
        val p = attendu.value ?: return null
        if (!p.vivant(System.currentTimeMillis())) { retire(c); return null }
        return p
    }

    @Synchronized private fun garde(c: Context, p: PleinAttendu?) {
        lu = true
        attendu.value = p
        prefs(c).edit().apply { if (p == null) remove(CLE) else putString(CLE, p.ecrit()) }.apply()
    }

    /** Change le plein attendu s'il est toujours celui de [id]. */
    @Synchronized private fun change(c: Context, id: String, f: (PleinAttendu) -> PleinAttendu): PleinAttendu? =
        lit(c)?.takeIf { it.id == id }?.let(f)?.also { garde(c, it) }

    fun retire(c: Context) { garde(c, null); runCatching { NotificationManagerCompat.from(c).cancel(Notices.PLEIN_ID) } }

    private fun carburant(c: Context) =
        Carburant.lis(c.getSharedPreferences(work.igor.commun.guidage.ItineraireGarde.PREFS, Context.MODE_PRIVATE).getString("carburant", null))

    /** La voiture vient d'être quittée à cette station. */
    suspend fun arret(c: Context, s: StationService) {
        val t = System.currentTimeMillis()
        if (lit(c)?.let { t - it.a < 20 * 60_000L } == true) return
        val p = Site.client(c)?.porte()?.let { ClientPompe(it).lit() }
        // La maison ne sait pas noter, le plein vient d'être noté, ou presque aucun carburant brûlé depuis le dernier.
        if (p != null && (!p.plein || p.noteDepuis(30 * 60_000L) || (p.litres ?: 99.0) < PleinPropose.LITRES_MIN)) return
        vuA = t
        garde(c, PleinAttendu(PleinTelephone.nouvelId(), t, StationPlein(s.nom.ifBlank { s.marque }.take(40), s.prix[carburant(c).cle]), p?.km, p?.litres))
        montre(c)
        // Payé juste avant que l'arrêt soit reconnu : la notification est peut-être encore là.
        work.igor.telephone.actions.IgorNotificationListener.paiements(c)
    }

    /** Toutes les 2 min tant qu'un plein est attendu : noté sur l'autoradio, la notification s'en va. */
    suspend fun veille(c: Context) {
        val t = System.currentTimeMillis()
        val p = lit(c) ?: return
        if (t - vuA < VEILLE_MS) return
        vuA = t
        val v = Site.client(c)?.porte()?.let { ClientPompe(it).lit() } ?: return
        if (v.noteDepuis(t - p.a)) { if (attendu.value?.id == p.id) retire(c); return }
        if (p.km == null && v.km != null || p.litresEstimes == null && v.litres != null)
            change(c, p.id) { it.copy(km = it.km ?: v.km, litresEstimes = it.litresEstimes ?: v.litres) }?.let { montre(c) }
    }

    /**
     * Une notification d'une autre application, pendant qu'un plein est attendu : seule la somme d'un paiement est retenue,
     * jamais le texte ; et jamais par-dessus une somme déjà là.
     */
    fun notification(c: Context, sbn: StatusBarNotification) {
        if (attendu.value == null && lu || sbn.packageName == c.packageName) return
        val p = lit(c) ?: return
        val n = sbn.notification
        if (p.montant != null || sbn.postTime !in p.a - MontantPaye.AVANT_MS..p.a + MontantPaye.APRES_MS || n.flags and Notification.FLAG_GROUP_SUMMARY != 0 || sbn.isOngoing) return
        val x = n.extras
        val texte = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val eur = MontantPaye.lit(sbn.packageName, n.category, x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), texte, p.station.prix, p.litresEstimes) ?: return
        montant(c, p.id, eur)
    }

    /** La somme payée : gardée, donnée à l'autoradio (par le site), la notification mise à jour. */
    fun montant(c: Context, id: String, eur: Double) {
        if (PleinPropose.montantValable(eur) == null) return
        change(c, id) { it.copy(montant = eur) } ?: return
        montre(c)
        portee.launch { runCatching { Site.client(c)?.porte()?.let { ClientPompe(it).montant(eur) } } }
    }

    fun corrige(c: Context, id: String, prix: Double?, km: Int?) { change(c, id) { it.copy(km = km, station = it.station.copy(prix = prix)) } }

    /** « Noter » ; le même identifiant à chaque essai : jamais deux fois. Null : noté ; sinon ce qui l'en empêche. */
    suspend fun note(c: Context, id: String): String? {
        val p = lit(c)?.takeIf { it.id == id } ?: return "Ce plein est déjà noté"
        val q = p.plein() ?: return "Il manque le montant, le prix ou le compteur"
        if (!envoi.tryLock()) return "Envoi en cours"
        try {
            val porte = Site.client(c)?.porte() ?: return "Ce téléphone n'est pas appairé à Igor"
            // Noté sur l'autoradio il y a un instant : une fois suffit.
            if (ClientPompe(porte).lit()?.noteDepuis(System.currentTimeMillis() - p.a) == true) { retire(c); return "Ce plein est déjà noté" }
            return when (val e = runCatching { ClientTrajets(porte).plein(q) }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; Envoi.Plustard("Igor hors ligne") }) {
                Envoi.Fait -> { garde(c, null); montre(c, "Plein noté", resume(p), geste = false); null }
                is Envoi.Refuse -> e.raison
                is Envoi.Plustard -> e.raison
            }
        } finally { envoi.unlock() }
    }

    internal fun resume(p: PleinAttendu) = listOfNotNull(
        p.montant?.let(PleinPropose::eur), p.litres?.let { "${PleinPropose.nombre(it, 2)} L" }, p.km?.let { "%,d km".format(java.util.Locale.FRENCH, it) },
    ).joinToString(" · ")

    internal fun sous(c: Context, p: PleinAttendu) = (carburant(c).nom + (p.station.prix?.let { " ${PleinPropose.nombre(it, 3)} €/L" } ?: "")).trim()

    /** La notification du plein attendu ; [refus] : pourquoi « Noter » n'a pas abouti. */
    fun montre(c: Context, refus: String? = null) {
        val p = lit(c) ?: return
        val titre = "Plein à ${PleinPropose.lieu(p.station.nom)}"
        montre(c, titre, refus ?: if (p.montant == null) sous(c, p) else listOfNotNull(resume(p), "compteur à saisir".takeIf { p.km == null }, "prix à saisir".takeIf { p.station.prix == null }).joinToString(" · "), geste = true, p)
    }

    private fun montre(c: Context, titre: String, texte: String, geste: Boolean, p: PleinAttendu? = null) {
        if (!Notices.allowed(c)) return
        TrajetsTelephone.canal(c)
        val b = NotificationCompat.Builder(c, TrajetsTelephone.CANAL).setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(titre).setContentText(texte).setContentIntent(ouvre(c, if (geste) "plein" else "liste", 4711))
            // Jamais de son, jamais la montre.
            .setSilent(true).setLocalOnly(true).setOnlyAlertOnce(true).setAutoCancel(!geste)
            .setTimeoutAfter(if (p == null) 60_000L else (p.a + PleinPropose.ATTENTE_MS - System.currentTimeMillis()).coerceAtLeast(1_000L))
        if (geste && p != null) {
            if (p.plein() != null) b.addAction(0, "Noter", action(c, ACTION_NOTER, p.id, 4712, 0))
            val saisie = androidx.core.app.RemoteInput.Builder(CHAMP).setLabel("Montant payé, en euros").build()
            b.addAction(NotificationCompat.Action.Builder(0, "Montant", action(c, ACTION_MONTANT, p.id, 4713, PendingIntent.FLAG_MUTABLE)).addRemoteInput(saisie).setAllowGeneratedReplies(false).build())
            b.addAction(0, "Ticket", ouvre(c, "ticket", 4714))
        }
        try { NotificationManagerCompat.from(c).notify(Notices.PLEIN_ID, b.build()) } catch (_: SecurityException) {}
    }

    private fun ouvre(c: Context, quoi: String, code: Int) = PendingIntent.getActivity(
        c, code, Intent(c, MainActivity::class.java).putExtra(TrajetsTelephone.EXTRA, quoi).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(c: Context, action: String, id: String, code: Int, mutable: Int) = PendingIntent.getBroadcast(
        c, code, Intent(c, GestesPlein::class.java).setAction(action).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or if (mutable != 0 && android.os.Build.VERSION.SDK_INT >= 31) mutable else if (mutable != 0) 0 else PendingIntent.FLAG_IMMUTABLE,
    )

    internal fun saisi(i: Intent): Double? = RemoteInput.getResultsFromIntent(i)?.getCharSequence(CHAMP)?.toString()?.let(PleinPropose::tape)
}

/** Les boutons de la notification du plein : « Montant » (tapé dedans) et « Noter ». Non exporté. */
class GestesPlein : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext
        val id = i.getStringExtra("id") ?: return
        when (i.action) {
            PleinStation.ACTION_MONTANT -> PleinStation.saisi(i)?.let { PleinStation.montant(app, id, it) } ?: PleinStation.montre(app, "Montant illisible, par exemple 77,70")
            PleinStation.ACTION_NOTER -> {
                val attente = goAsync()
                PleinStation.portee.launch {
                    // Android n'attend un bouton que 10 s ; le même identifiant repart au prochain appui.
                    try {
                        var fini = false; var refus: String? = null
                        withTimeoutOrNull(8_000) { refus = PleinStation.note(app, id); fini = true }
                        (if (fini) refus else "Igor hors ligne")?.let { PleinStation.montre(app, it) }
                    } finally { attente.finish() }
                }
            }
        }
    }
}
