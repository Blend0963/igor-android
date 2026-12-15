package work.igor.telephone.actions

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.PhoneStateListener
import android.telephony.SmsManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.commun.Actions
import work.igor.commun.CallGuard
import work.igor.commun.CallInfo
import work.igor.commun.CallKind
import work.igor.commun.CallLogEntry
import work.igor.commun.CallStatus
import work.igor.commun.Contact
import work.igor.commun.HautParleur
import work.igor.commun.ContactNumber
import work.igor.commun.PhoneAction
import work.igor.commun.Privacy
import work.igor.commun.Results
import work.igor.commun.SmsEntry

internal fun ok(o: kotlinx.serialization.json.JsonObject = Results.empty()) = ActionOutcome.Ok(o)
internal fun err(e: ActionError, m: String? = null) = ActionOutcome.Err(e, m)

/** Le nom d'un numéro dans les contacts, si la permission de les lire est accordée ; sinon null. */
internal fun contactName(ctx: Context, number: String?): String? {
    if (number.isNullOrBlank() || !Abilities.has(ctx, Manifest.permission.READ_CONTACTS)) return null
    val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
    return runCatching {
        ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}

/** Contacts : chercher par nom (10 au plus), avec leurs numéros. */
object ContactsAbility {
    fun run(ctx: Context, a: PhoneAction.Contacts): ActionOutcome {
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val cols = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL,
        )
        val found = LinkedHashMap<Long, Pair<String, MutableList<ContactNumber>>>()
        ctx.contentResolver.query(
            uri, cols, "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%${a.query.replace("%", "").replace("_", "")}%"),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                if (!found.containsKey(id) && found.size >= 10) continue
                val type = ContactsContract.CommonDataKinds.Phone.getTypeLabel(ctx.resources, c.getInt(3), c.getString(4) ?: "").toString().lowercase()
                found.getOrPut(id) { (c.getString(1) ?: "") to mutableListOf() }.second
                    .let { list -> c.getString(2)?.let { n -> if (list.none { PhoneNumberUtils.compare(it.number, n) }) list += ContactNumber(n, type) } }
            }
        }
        if (found.isEmpty()) return err(ActionError.NotFound, "Aucun contact « ${a.query} ».")
        return ok(Results.contacts(found.values.map { Contact(it.first, it.second) }))
    }
}

/**
 * Appels : appeler (par TelecomManager, sans ouvrir d'écran : Android 10 et
 * plus bloquent une activité lancée de l'arrière-plan), répondre (Android 8),
 * raccrocher (Android 9 et plus), l'appel en cours ([CallWatcher]).
 */
object CallsAbility {
    @SuppressLint("MissingPermission")
    fun run(ctx: Context, a: PhoneAction): ActionOutcome {
        val telecom = ctx.getSystemService(TelecomManager::class.java)
        return when (a) {
            is PhoneAction.Dial -> {
                val number = a.number.filter { it.isDigit() || it == '+' }
                // Vu aussi par le répartiteur : ici encore, juste avant d'appeler.
                if (CallGuard.emergency(number) || emergency(ctx, number)) return err(ActionError.Refused, CallGuard.EMERGENCY_REFUSAL)
                telecom.placeCall(Uri.fromParts("tel", number, null), null)
                CallWatcher.dialled(number)
                Traces.called(ctx, number)
                if (a.hautParleur) Speaker.soon(ctx)
                ok()
            }
            is PhoneAction.Pickup -> {
                if (CallWatcher.read(ctx).status != CallStatus.Ringing) return err(ActionError.NotFound, "Aucun appel ne sonne.")
                @Suppress("DEPRECATION") telecom.acceptRingingCall()
                if (a.hautParleur) Speaker.soon(ctx)
                ok()
            }
            PhoneAction.HangUp -> {
                if (Build.VERSION.SDK_INT < 28) return err(ActionError.Failed, "Raccrocher demande Android 9 ou plus.")
                if (CallWatcher.read(ctx).status == CallStatus.None) return err(ActionError.NotFound, "Aucun appel en cours.")
                @Suppress("DEPRECATION") if (telecom.endCall()) ok() else err(ActionError.Failed, "Android n'a pas raccroché.")
            }
            PhoneAction.CurrentCall -> ok(Results.call(CallWatcher.read(ctx)))
            else -> err(ActionError.Invalid)
        }
    }

    /** La liste d'urgence d'Android (celle du réseau et de la carte SIM) ; la liste fixe de [CallGuard] s'y ajoute. */
    fun emergency(ctx: Context, number: String): Boolean {
        val n = number.filter { it.isDigit() || it == '+' }
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching { ctx.getSystemService(TelephonyManager::class.java)?.isEmergencyNumber(n) }.getOrNull()?.let { if (it) return true }
        }
        @Suppress("DEPRECATION")
        return runCatching { PhoneNumberUtils.isEmergencyNumber(n) }.getOrDefault(false)
    }
}

/**
 * Le haut-parleur de l'appel (le micro et le haut-parleur restent ceux du téléphone, rien ne passe par Bluetooth).
 * La route audio d'un appel s'établit en retard : on réessaie à 300 ms, 1 s, 2 s et 4 s, tant que l'appel est actif
 * ([HautParleur] décide ; ici, seulement l'appel système). Essayé sur le vrai téléphone seulement.
 */
internal object Speaker {
    private val main = Handler(Looper.getMainLooper())
    /** Un seul enchaînement à la fois : un nouvel ordre repart de zéro. */
    private var token = Any()

    fun soon(ctx: Context) {
        val c = ctx.applicationContext
        val mine = Any().also { token = it }
        // Android annonce l'appel un peu après placeCall : tant qu'on ne l'a pas vu, on continue d'attendre ; une fois vu puis fini, on s'arrête.
        var vu = false
        fun essai(n: Int) {
            val wait = HautParleur.attenteAvant(n, !vu || CallWatcher.read(c).status != CallStatus.None) ?: return
            main.postDelayed({
                if (token !== mine) return@postDelayed
                if (CallWatcher.read(c).status != CallStatus.None) { vu = true; runCatching { on(c) } }
                essai(n + 1)
            }, wait)
        }
        essai(0)
    }

    private fun on(ctx: Context) {
        val audio = ctx.getSystemService(AudioManager::class.java) ?: return
        when (HautParleur.methode(Build.VERSION.SDK_INT)) {
            HautParleur.Methode.PeripheriqueDeCommunication -> if (Build.VERSION.SDK_INT >= 31) {
                val speaker = audio.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                if (speaker != null && audio.communicationDevice?.id != speaker.id) audio.setCommunicationDevice(speaker)
            }
            HautParleur.Methode.DrapeauHautParleur -> @Suppress("DEPRECATION") { if (!audio.isSpeakerphoneOn) audio.isSpeakerphoneOn = true }
        }
    }
}

/** Journal d'appels : les derniers (20 au plus). */
object CallLogAbility {
    fun run(ctx: Context, a: PhoneAction.CallLog): ActionOutcome = ok(Results.callLog(read(ctx, a.limit)))

    fun read(ctx: Context, limit: Int): List<CallLogEntry> {
        val cols = arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION)
        val out = mutableListOf<CallLogEntry>()
        ctx.contentResolver.query(CallLog.Calls.CONTENT_URI, cols, null, null, "${CallLog.Calls.DATE} DESC")?.use { c ->
            while (c.moveToNext() && out.size < limit) {
                val kind = when (c.getInt(2)) {
                    CallLog.Calls.INCOMING_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> CallKind.Incoming
                    CallLog.Calls.OUTGOING_TYPE -> CallKind.Outgoing
                    CallLog.Calls.MISSED_TYPE -> CallKind.Missed
                    CallLog.Calls.REJECTED_TYPE, CallLog.Calls.BLOCKED_TYPE -> CallKind.Rejected
                    else -> continue
                }
                out += CallLogEntry(c.getString(0) ?: "", c.getString(1)?.takeIf { it.isNotBlank() }, kind, c.getLong(3), c.getLong(4))
            }
        }
        return out
    }
}

/** SMS : envoyer (SmsManager), lire les derniers reçus ; les codes à usage unique ne sont jamais lus. */
object SmsAbility {
    private fun manager(ctx: Context): SmsManager =
        if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()

    /** Les parties du SMS telles qu'Android les découpera (chacune compte dans les dix de l'heure). */
    fun parts(ctx: Context, text: String): Int = runCatching { manager(ctx).divideMessage(text).size }.getOrNull()?.takeIf { it > 0 } ?: Actions.smsParts(text)

    @SuppressLint("MissingPermission")
    fun run(ctx: Context, a: PhoneAction): ActionOutcome = when (a) {
        is PhoneAction.SendSms -> {
            val sms = manager(ctx)
            val number = a.number.filter { it.isDigit() || it == '+' }
            val parts = sms.divideMessage(a.text)
            if (parts.size > 1) sms.sendMultipartTextMessage(number, null, parts, null, null) else sms.sendTextMessage(number, null, a.text, null, null)
            Traces.sms(ctx, number)
            ok()
        }
        is PhoneAction.ReadSms -> ok(Results.sms(read(ctx, a.number, a.limit)))
        else -> err(ActionError.Invalid)
    }

    private fun read(ctx: Context, number: String?, limit: Int): List<SmsEntry> {
        val out = mutableListOf<SmsEntry>()
        ctx.contentResolver.query(Uri.parse("content://sms/inbox"), arrayOf("address", "body", "date"), null, null, "date DESC")?.use { c ->
            var seen = 0
            while (c.moveToNext() && out.size < limit && seen < 500) {
                seen++
                val from = c.getString(0) ?: continue
                if (number != null && !PhoneNumberUtils.compare(from, number)) continue
                out += SmsEntry(from, contactName(ctx, from), Privacy.shown(c.getString(1) ?: ""), c.getLong(2))
            }
        }
        return out
    }
}

/**
 * L'appel en cours, suivi pendant que la connexion tourne (capacité
 * « appels » ou « télécommande ») : TelephonyCallback (Android 12 et plus)
 * ou PhoneStateListener (avant) ; le numéro qui appelle, par ce dernier
 * seulement (journal d'appels permis), ou celui qu'Igor a composé.
 */
@SuppressLint("StaticFieldLeak")
object CallWatcher {
    private val _call = MutableStateFlow(CallInfo(CallStatus.None, null, null))
    val call: StateFlow<CallInfo> = _call.asStateFlow()
    private var app: Context? = null
    private var number: String? = null
    private var stopper: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())

    fun dialled(n: String) { number = n }

    /** L'état, suivi ou lu à l'instant. */
    @SuppressLint("MissingPermission")
    fun read(ctx: Context): CallInfo {
        if (stopper != null) return _call.value
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        val s = runCatching { @Suppress("DEPRECATION") tm.callState }.getOrDefault(TelephonyManager.CALL_STATE_IDLE)
        return info(ctx, s)
    }

    private fun info(ctx: Context, s: Int): CallInfo {
        val status = when (s) {
            TelephonyManager.CALL_STATE_RINGING -> CallStatus.Ringing
            TelephonyManager.CALL_STATE_OFFHOOK -> CallStatus.InCall
            else -> CallStatus.None
        }
        if (status == CallStatus.None) return CallInfo(CallStatus.None, null, null)
        val n = number?.takeIf { it.isNotBlank() }
        return CallInfo(status, n, contactName(ctx, n))
    }

    private fun changed(s: Int) {
        val c = app ?: return
        if (s == TelephonyManager.CALL_STATE_IDLE) number = null
        _call.value = info(c, s)
    }

    @SuppressLint("MissingPermission")
    fun start(ctx: Context) {
        if (stopper != null) return
        val c = ctx.applicationContext
        if (!Abilities.has(c, Manifest.permission.READ_PHONE_STATE)) return
        app = c
        val tm = c.getSystemService(TelephonyManager::class.java)
        // Pas d'annonce ACTION_PHONE_STATE_CHANGED : exportée, n'importe quelle application pourrait y glisser
        // un faux numéro. L'état vient du système seul ; le numéro, de l'écouteur d'avant Android 12 (READ_CALL_LOG)
        // ou de l'appel qu'Igor a passé lui-même ; sinon, pas de numéro.
        val stopListening: () -> Unit
        if (Build.VERSION.SDK_INT >= 31) {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) = changed(state)
            }
            tm.registerTelephonyCallback(ContextCompat.getMainExecutor(c), cb)
            stopListening = { tm.unregisterTelephonyCallback(cb) }
        } else {
            @Suppress("DEPRECATION")
            val l = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    // Donné par le système (vide sans READ_CALL_LOG).
                    if (!phoneNumber.isNullOrBlank() && Abilities.has(c, Manifest.permission.READ_CALL_LOG)) number = phoneNumber
                    changed(state)
                }
            }
            main.post { @Suppress("DEPRECATION") tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE) }
            @Suppress("DEPRECATION")
            stopListening = { main.post { tm.listen(l, PhoneStateListener.LISTEN_NONE) } }
        }
        stopper = { runCatching { stopListening() } }
    }

    fun stop() {
        stopper?.invoke()
        stopper = null
        app = null
    }
}
