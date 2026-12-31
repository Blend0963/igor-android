package work.igor.telephone.voiture

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.igor.commun.Porte
import work.igor.commun.voiture.ClientDepenses
import work.igor.commun.voiture.PaiementAuBadge
import work.igor.commun.voiture.PaiementPeage
import work.igor.telephone.Site
import work.igor.telephone.Store
import work.igor.telephone.actions.IgorNotificationListener

/**
 * Les sommes payées au badge (croquis 244), lues dans la notification de son application : seules la somme et l'heure sont
 * gardées, jamais le texte. Envoyées au site, qui remplace l'estimation du péage ; sans réseau, elles attendent ici.
 */
object PeageBadge {
    private const val PREFS = "igor-peages-badge"
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val envoi = Mutex()
    /** Un seul pour toutes les [File] : la notification, l'envoi et l'oubli viennent de fils différents. */
    private val VERROU = Any()

    /**
     * La file et la mémoire de ce qui a été lu, en texte (« id;centimes;heure ») ; à part d'Android, pour les essais.
     * [vus] : ce qui a déjà été compté, envoyé ou non.
     */
    class File(private val lit: (String) -> String?, private val ecrit: (String, String) -> Unit) {
        private fun l(cle: String) = lit(cle).orEmpty().lines().mapNotNull { x ->
            val (id, c, a) = x.split(';').takeIf { it.size == 3 } ?: return@mapNotNull null
            PaiementAuBadge(id, (c.toLongOrNull() ?: return@mapNotNull null) / 100.0, a.toLongOrNull() ?: return@mapNotNull null)
        }
        private fun e(cle: String, l: List<PaiementAuBadge>) = ecrit(cle, l.takeLast(MAX).joinToString("\n") { "${it.id};${Math.round(it.eur * 100)};${it.a}" })
        val attendent: List<PaiementAuBadge> get() = l("file")

        /** null : déjà compté (la même notification, ou la même somme moins de 5 min après : une notification refaite). */
        fun ajoute(cle: String, eur: Double, a: Long): PaiementAuBadge? = synchronized(VERROU) {
            val p = PaiementAuBadge(condense("$cle|${Math.round(eur * 100)}|$a"), eur, a)
            val vus = l("vus")
            if (vus.any { it.id == p.id || Math.abs(it.a - a) < MEME_MS && Math.abs(it.eur - eur) < 0.005 }) return@synchronized null
            e("vus", vus + p); e("file", attendent + p)
            p
        }

        private fun retire(id: String) = synchronized(VERROU) { e("file", attendent.filterNot { it.id == id }) }

        suspend fun envoie(porte: Porte) { val c = ClientDepenses(porte); for (p in attendent) if (c.paye(p)) retire(p.id) else break }

        private fun condense(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(s.encodeToByteArray()).take(16).joinToString("") { "%02x".format(it) }
        private companion object { const val MAX = 60; const val MEME_MS = 5 * 60_000L }
    }

    private fun file(c: Context): File {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return File({ p.getString(it, null) }, { k, v -> p.edit().putString(k, v).apply() })
    }

    /** Une notification d'une autre application ; appelée seulement quand la capacité « notifications » est allumée. */
    fun notification(c: Context, sbn: StatusBarNotification) {
        val n = sbn.notification
        if (sbn.packageName == c.packageName || sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val x = n.extras
        val texte = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val eur = PaiementPeage.lit(sbn.packageName, IgorNotificationListener.label(c, sbn.packageName, n), x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), texte) ?: return
        val p = synchronized(VERROU) { if (runCatching { Store(c).saved }.getOrNull() == null) null else file(c).ajoute(sbn.key, eur, sbn.postTime) } ?: return
        FinTrajetLink.paye(p)
        envoie(c)
    }

    fun envoie(c: Context) {
        portee.launch { envoi.withLock { runCatching { if (file(c).attendent.isNotEmpty()) Site.client(c)?.porte()?.let { file(c).envoie(it) } } } }
    }

    fun oublie(c: Context) { synchronized(VERROU) { runCatching { c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() } } }
}
