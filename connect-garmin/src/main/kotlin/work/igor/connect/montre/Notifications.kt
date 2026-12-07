// Igor Connect (AGPL-3.0, voir LICENSE) : les notifications du téléphone sur la montre.
// Les messages 5033 à 5036 sont ceux de NotificationsHandler, repris de Gadgetbridge (commit 87c7c32) ; ici, on
// traduit le contrat d'Igor (Notifier, Retirer, Appel) en NotificationSpec et CallSpec, et les appuis sur la
// montre en Demande. Jamais de contenu de notification dans le journal.
package work.igor.connect.montre

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventCallControl
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventNotificationControl
import nodomain.freeyourgadget.gadgetbridge.model.CallSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationType
import work.igor.connect.contrat.Appel
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.EtatAppel
import work.igor.connect.contrat.Notifier
import work.igor.connect.contrat.SorteDemande

/**
 * Rien ne part avant que la montre s'abonne (5036) : ce qui arrive avant est gardé, [EN_ATTENTE_MAX] au plus (les plus
 * récentes), et part à l'abonnement. Chaque réponse rapide devient une action de la montre (5 au plus, limite de
 * Gadgetbridge et de la montre), suivie de « Effacer ».
 */
class Notifications(private val session: Session) {
    private val verrou = Mutex()
    private val numeros = HashMap<String, Int>() // identifiant d'Igor → identifiant de la montre
    private val identifiants = HashMap<Int, String>()
    private val reponses = HashMap<Int, List<String>>()
    private val enAttente = LinkedHashMap<String, Notifier>()
    /**
     * Les poignées des réponses réellement données à la montre ([POIGNEES_MAX] dernières). Pour CUSTOM_ACTION_k sans
     * k-ième action, Gadgetbridge laisse comme poignée le numéro brut de la notification, que [traduire] lirait comme
     * `(numéro shl 8) | index` : après 256 notifications, une réponse viserait une autre notification. D'où deux
     * gardes : chaque poignée émise porte la marque [MARQUE] (bit 40, qu'un numéro de notification, entier sur 31 bits,
     * n'a jamais), et toute poignée absente d'ici est refusée.
     */
    private val poignees = LinkedHashSet<Long>()
    private var prochain = 1

    val demandes: Flow<Demande> = session.controles.mapNotNull { traduire(it) }

    init {
        session.scope.launch {
            session.abonnement.collect { abonnee -> if (abonnee) envoyerEnAttente() }
        }
    }

    suspend fun notifier(n: Notifier) {
        val spec = verrou.withLock {
            if (!session.abonnement.value) {
                enAttente.remove(n.id)
                enAttente[n.id] = n
                while (enAttente.size > EN_ATTENTE_MAX) enAttente.remove(enAttente.keys.first())
                return
            }
            preparer(n)
        }
        session.avecNotifications { it.onNotification(spec) }
    }

    suspend fun retirer(id: String) {
        val numero = verrou.withLock {
            if (enAttente.remove(id) != null) return
            val numero = numeros.remove(id) ?: return
            identifiants.remove(numero)
            reponses.remove(numero)
            numero
        }
        session.avecNotifications { it.onDeleteNotification(numero) }
    }

    suspend fun appel(a: Appel) {
        val spec = CallSpec().apply {
            command = if (a.etat == EtatAppel.Sonne) CallSpec.CALL_INCOMING else CallSpec.CALL_END
            name = a.nom
        }
        session.avecNotifications { it.onSetCallState(spec) }
    }

    private suspend fun envoyerEnAttente() {
        val specs = verrou.withLock {
            val liste = enAttente.values.map { preparer(it) }
            enAttente.clear()
            liste
        }
        for (spec in specs) session.avecNotifications { it.onNotification(spec) }
    }

    /** Sous le verrou : le numéro de la montre, les réponses gardées et la NotificationSpec. */
    private fun preparer(n: Notifier): NotificationSpec {
        val numero = numeros.getOrPut(n.id) { prochain++ }
        identifiants[numero] = n.id
        val choix = n.reponses.filter { it.isNotBlank() }.take(REPONSES_MAX).map { it.take(TAILLE_REPONSE_MAX) }
        reponses[numero] = choix
        val actions = ArrayList<NotificationSpec.Action>()
        choix.forEachIndexed { i, texte ->
            val p = poignee(numero, i)
            poignees.remove(p); poignees.add(p)
            actions += NotificationSpec.Action(NotificationSpec.Action.TYPE_CUSTOM_SIMPLE, p, texte)
        }
        while (poignees.size > POIGNEES_MAX) poignees.remove(poignees.first())
        actions += NotificationSpec.Action(NotificationSpec.Action.TYPE_SYNTHETIC_DISMISS, poignee(numero, 0xff), "Effacer")
        return NotificationSpec(numero).apply {
            title = n.titre
            body = n.texte
            sourceAppId = n.app
            `when` = n.quand
            type = NotificationType.UNKNOWN
            attachedActions = actions
        }
    }

    private suspend fun traduire(e: GBDeviceEvent): Demande? = when (e) {
        is GBDeviceEventCallControl -> when (e.event) {
            GBDeviceEventCallControl.Event.ACCEPT -> Demande(SorteDemande.AppelAccepte)
            GBDeviceEventCallControl.Event.REJECT -> Demande(SorteDemande.AppelRejete)
            else -> null
        }
        is GBDeviceEventNotificationControl -> verrou.withLock {
            when (e.event) {
                GBDeviceEventNotificationControl.Event.DISMISS ->
                    identifiants[e.handle.toInt()]?.let { Demande(SorteDemande.Rejet, it) }
                GBDeviceEventNotificationControl.Event.REPLY -> if (e.handle !in poignees) null else {
                    // Une action personnalisée : la poignée porte le numéro de la notification et celui de la réponse.
                    val numero = ((e.handle and MARQUE.inv()) shr 8).toInt()
                    val index = (e.handle and 0xff).toInt()
                    val id = identifiants[numero]
                    val texte = reponses[numero]?.getOrNull(index)
                    if (id != null && texte != null) Demande(SorteDemande.Reponse, id, (index + 1).toString(), texte) else null
                }
                else -> null
            }
        }
        else -> null
    }

    private fun poignee(numero: Int, index: Int): Long = MARQUE or (numero.toLong() shl 8) or index.toLong()

    private companion object {
        const val EN_ATTENTE_MAX = 20
        const val POIGNEES_MAX = 200
        const val MARQUE = 1L shl 40
        const val REPONSES_MAX = 5
        /** La montre reçoit les libellés des actions avec une taille sur un octet. */
        const val TAILLE_REPONSE_MAX = 60
    }
}
