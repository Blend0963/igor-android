package work.igor.telephone.montre

import android.Manifest
import android.app.Notification
import android.app.Person
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import work.igor.commun.Capability
import work.igor.commun.PhoneAction
import work.igor.commun.montre.Contexte
import work.igor.commun.montre.NotifPhone
import work.igor.commun.montre.SorteNotif
import work.igor.commun.montre.SignesNotif
import work.igor.commun.montre.partirait
import work.igor.commun.montre.passe
import work.igor.telephone.Notices
import work.igor.commun.montre.reponses
import work.igor.commun.montre.sorteDe
import work.igor.connect.contrat.Appel
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.EtatAppel
import work.igor.connect.contrat.Notifier
import work.igor.connect.contrat.Retirer
import work.igor.connect.contrat.SorteDemande
import work.igor.telephone.actions.Abilities
import work.igor.telephone.actions.CallsAbility
import work.igor.telephone.actions.CarLink
import work.igor.telephone.actions.IgorNotificationListener
import work.igor.telephone.actions.NotificationsAbility
import java.security.MessageDigest
import java.util.Calendar

/** Les identifiants donnés à la montre : jamais la clé d'Android elle-même, un condensé court. Pur. */
object IdsMontre {
    fun de(cle: String): String = "n" + MessageDigest.getInstance("SHA-256").digest(cle.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
}

/**
 * Les notifications du téléphone sur la montre (croquis 84, écran 11) : l'écouteur de notifications d'Igor (celui de
 * l'autoradio) passe chaque notification ici ; elle part à Igor Connect si les réglages et les filtres d'Igor
 * (nuit, sport, voiture) le permettent. Un appel qui sonne part comme un appel (accepter, rejeter). Une réponse
 * choisie sur la montre passe par la réponse rapide déjà écrite pour l'autoradio. Rien n'est noté.
 */
object NotifsMontre {
    /** L'identifiant donné à la montre → la clé d'Android (200 au plus, en mémoire vive). */
    private val cles = LinkedHashMap<String, String>()
    private val appel = AppelRelaye()

    fun postee(ctx: Context, sbn: StatusBarNotification) {
        if (!Montre.installee(ctx)) return
        Montre.branche(ctx)
        val n = sbn.notification
        val signes = SignesNotif(sbn.isOngoing, n.flags and Notification.FLAG_GROUP_SUMMARY != 0, n.category, n.extras.getString(Notification.EXTRA_TEMPLATE), n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION))
        if (!partirait(signes)) return
        val propre = sbn.packageName == ctx.packageName
        // Les alertes de santé passent par AlertesMontre (« la montre vibre aussi »), pas ici ; la musique, jamais.
        if (propre && (n.channelId == AlertesMontre.CANAL || sbn.id == Notices.MUSIQUE_ID || sbn.id == Notices.MUSIQUE_VOITURE_ID)) return
        val sonne = n.category == Notification.CATEGORY_CALL && sbn.isOngoing
        val x = n.extras
        val brut = x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val texteBrut = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (brut.isBlank() && texteBrut.isBlank()) return
        // Un code de vérification ne part jamais à la montre (le même masque que l'autoradio).
        val (titre, texte) = ReglesNotifsMontre.contenu(brut, texteBrut)
        val sorte = sorteDe(sbn.packageName, n.category, propre)
        val repondable = n.actions?.any { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true } == true
        val notif = NotifPhone(sbn.packageName, sorte, favori(ctx, n, sorte), repondable)
        val c = Calendar.getInstance()
        val contexte = Contexte(c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE), enSeance = false, enVoiture = CarLink.connected.value)
        val reglages = Montre.reglages(ctx)
        if (!passe(notif, reglages, contexte)) return
        if (sonne) {
            appel.sonne(sbn.key)
            Montre.ordre(Appel(EtatAppel.Sonne, titre.takeIf { it.isNotBlank() }))
            return
        }
        val id = IdsMontre.de(sbn.key)
        synchronized(cles) {
            cles.remove(id); cles[id] = sbn.key
            while (cles.size > 200) cles.remove(cles.keys.first())
        }
        val app = IgorNotificationListener.label(ctx, sbn.packageName, n)
        Montre.ordre(Notifier(id, app, titre, texte, reponses(notif, reglages), sbn.postTime))
    }

    fun retiree(ctx: Context, sbn: StatusBarNotification) {
        if (appel.fini(sbn.key)) { Montre.ordre(Appel(EtatAppel.Fini)); return }
        val id = IdsMontre.de(sbn.key)
        val connue = synchronized(cles) { cles.remove(id) != null }
        if (connue) Montre.ordre(Retirer(id))
    }

    /** Un appui sur la montre. Les appels passent par la capacité « appels » d'Igor, si elle est allumée. */
    fun demande(ctx: Context, d: Demande) {
        // M2 : les notifications d'Igor lui-même d'abord (elles n'ont pas de clé d'Android) : la maison, les questions, le guidage.
        when (d.notification) {
            work.igor.commun.montre.MaisonPoignet.ID -> { MaisonMontre.reponse(ctx, d); return }
            work.igor.commun.montre.QuestionsPoignet.ID -> { QuestionsMontre.reponse(ctx, d); return }
            work.igor.commun.montre.FlechesMontre.ID -> return
        }
        val cle = d.notification?.let { synchronized(cles) { cles[it] } }
        when (d.sorte) {
            SorteDemande.Reponse -> {
                val texte = (d.texte ?: d.action)?.takeIf { it.isNotBlank() } ?: return
                cle?.let { NotificationsAbility.run(ctx, PhoneAction.ReplyNotification(it, texte)) }
            }
            SorteDemande.Rejet -> cle?.let { k -> runCatching { IgorNotificationListener.instance?.get()?.cancelNotification(k) } }
            // Seulement l'appel relayé à la montre : jamais décrocher ou raccrocher un appel qu'elle n'a pas montré.
            SorteDemande.AppelAccepte -> if (appel.peutAgir() && Abilities.wanted(ctx, Capability.Calls)) CallsAbility.run(ctx, PhoneAction.Pickup())
            SorteDemande.AppelRejete -> if (appel.peutAgir() && Abilities.wanted(ctx, Capability.Calls)) CallsAbility.run(ctx, PhoneAction.HangUp)
            // M2 : trouver le téléphone, la musique et la météo ont leurs propres modules (PoignetMontre).
            SorteDemande.TrouverTelephone, SorteDemande.TrouverTelephoneFin, SorteDemande.Musique, SorteDemande.Meteo,
            SorteDemande.Agenda, SorteDemande.Position -> PoignetMontre.demande(ctx, d)
        }
    }

    /** De l'un des contacts favoris (étoilés) ? Seulement si Igor peut lire les contacts ; sinon, non. */
    private fun favori(ctx: Context, n: Notification, sorte: SorteNotif): Boolean {
        if (sorte != SorteNotif.Appel && sorte != SorteNotif.Message) return false
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return false
        if (Build.VERSION.SDK_INT < 28) return false
        @Suppress("DEPRECATION")
        val gens = runCatching { n.extras.getParcelableArrayList<Person>(Notification.EXTRA_PEOPLE_LIST) }.getOrNull().orEmpty()
        return gens.any { p -> p.uri?.let { etoile(ctx, it) } == true }
    }

    private fun etoile(ctx: Context, brute: String): Boolean = runCatching {
        val uri = Uri.parse(brute)
        val cible = if (uri.scheme == "tel") Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(uri.schemeSpecificPart)) else uri
        if (cible.authority != ContactsContract.AUTHORITY) return@runCatching false
        ctx.contentResolver.query(cible, arrayOf(ContactsContract.Contacts.STARRED), null, null, null)?.use { c -> c.moveToFirst() && c.getInt(0) == 1 } ?: false
    }.getOrDefault(false)
}
