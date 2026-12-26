package work.igor.telephone.actions

import android.annotation.SuppressLint
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import work.igor.commun.ActionDispatcher
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.commun.ActionRequest
import work.igor.commun.PhoneAction
import work.igor.commun.PhoneState
import work.igor.telephone.Site
import work.igor.telephone.Store

/**
 * Le répartiteur des actions d'Igor (contrat téléphone-IA § 2) : reçoit
 * l'événement `action` de la connexion permanente, vérifie capacité,
 * permission et expiration (dans `commun`, [ActionDispatcher]), exécute hors
 * du fil principal en moins de 12 s, et répond (`POST /reponse`).
 */
@SuppressLint("StaticFieldLeak")
object PhoneActions {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var dispatcher: ActionDispatcher? = null

    private fun dispatcher(ctx: Context): ActionDispatcher = dispatcher ?: synchronized(this) {
        dispatcher ?: ActionDispatcher(
            capabilities = { Abilities.announced(ctx) },
            execute = { a -> execute(ctx, a) },
            reply = { id, o ->
                // Hors ligne : rien à faire, le site rendra `delai` à l'outil.
                Site.client(ctx)?.let { c -> runCatching { c.answer(id, o) }; Site.keep(ctx, c) }
            },
            siteNow = { System.currentTimeMillis() + Store(ctx).clockOffset },
            smsLimit = Abilities.smsLimit(ctx),
            onSms = { Abilities.keepSms(ctx, it) },
            smsParts = { SmsAbility.parts(ctx, it) },
            seen = Abilities.seenActions(ctx),
            onSeen = { Abilities.keepSeenActions(ctx, it) },
            callLimit = Abilities.callLimit(ctx),
            onCall = { Abilities.keepCalls(ctx, it) },
            isEmergency = { CallsAbility.emergency(ctx, it) },
            // « Capacité éteinte » ou « accès d'Android absent », dit en clair (jamais « pas de notification »).
            refusal = { c -> work.igor.commun.Actions.refusCapacite(c, Abilities.wanted(ctx, c)) },
        ).also { dispatcher = it }
    }

    /** Appelé par la connexion (fil du flux) : rend la main tout de suite. */
    fun handle(ctx: Context, r: ActionRequest) {
        val app = ctx.applicationContext
        // Rien sur la tablette ni l'autoradio : le site ne les vise pas ; refusé s'il le faisait.
        scope.launch { dispatcher(app).handle(r) }
    }

    /** Une action, déjà vérifiée (capacité annoncée, arguments du contrat). */
    private suspend fun execute(ctx: Context, a: PhoneAction): ActionOutcome = try {
        when (a) {
            is PhoneAction.Contacts -> ContactsAbility.run(ctx, a)
            is PhoneAction.Dial, is PhoneAction.Pickup, PhoneAction.HangUp, PhoneAction.CurrentCall -> CallsAbility.run(ctx, a)
            is PhoneAction.CallLog -> CallLogAbility.run(ctx, a)
            is PhoneAction.SendSms, is PhoneAction.ReadSms -> SmsAbility.run(ctx, a)
            is PhoneAction.ReadNotifications, is PhoneAction.ReplyNotification, is PhoneAction.ClearNotifications,
            is PhoneAction.MessageReply, is PhoneAction.MessageRead -> NotificationsAbility.run(ctx, a)
            is PhoneAction.SetSound -> SoundAbility.run(ctx, a)
            is PhoneAction.Timer, is PhoneAction.SetAlarm, PhoneAction.NextAlarm -> ClockAbility.run(ctx, a)
            is PhoneAction.ReadCalendar, is PhoneAction.CreateEvent -> CalendarAbility.run(ctx, a)
            is PhoneAction.Media, PhoneAction.MediaState -> MediaAbility.run(ctx, a)
            is PhoneAction.Torch -> Torch.run(ctx, a)
            is PhoneAction.OpenApp -> AppsAbility.run(ctx, a)
            PhoneAction.State -> StateAbility.run(ctx)
            // « Retrouver mon téléphone » : une position fraîche, seulement si le téléphone envoie déjà la sienne.
            PhoneAction.Position -> work.igor.telephone.position.PositionDemande.run(ctx)
            // Le trajet demandé par l'autoradio : au moteur du guidage d'Explorer (TrajetDistant.kt).
            is PhoneAction.Trajet -> TrajetDistant.run(ctx, a)
        }
    } catch (_: SecurityException) {
        // Une permission retirée depuis : la capacité n'est plus annoncée au prochain état.
        ActionOutcome.Err(ActionError.Refused, "Android a retiré la permission.")
    }
}

/** L'autoradio : le dernier état du téléphone poussé par le site (`event: telephone`). */
object RemotePhone {
    private val _state = MutableStateFlow<PhoneState?>(null)
    val state: StateFlow<PhoneState?> = _state.asStateFlow()

    /** Quand le dernier état est arrivé (horloge monotone) : un téléphone muet trop longtemps est dit absent ([work.igor.commun.CarReport.present]). */
    @Volatile var recuA: Long = 0L; private set

    fun update(s: PhoneState) { recuA = android.os.SystemClock.elapsedRealtime(); _state.value = s }

    /** L'appareil est oublié (désappairé) : rien du téléphone de l'ancien propriétaire ne reste. */
    fun clear() { _state.value = null }

    /** Le flux du site est perdu : les messages ne sont plus tenus à jour (lus ailleurs, téléphone sorti), ils s'oublient. */
    fun oublieMessages() { _state.value = _state.value?.let { if (it.messages == null) it else it.copy(messages = null) } }
}
