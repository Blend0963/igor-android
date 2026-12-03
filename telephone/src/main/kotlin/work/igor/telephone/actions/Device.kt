package work.igor.telephone.actions

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.commun.CalendarEvent
import work.igor.commun.Network
import work.igor.commun.PhoneAction
import work.igor.commun.PhoneStatus
import work.igor.commun.Results
import work.igor.commun.SoundMode
import work.igor.commun.SoundState
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Android 10 et plus bloquent une activité ouverte de l'arrière-plan (l'horloge,
 * une application). Igor devant (son volet, son écran) : elle s'ouvre ; sinon
 * une notification la propose d'un toucher, et Igor le dit (`echec`).
 */
internal object Front {
    fun visible(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    fun open(ctx: Context, intent: Intent, what: String): ActionOutcome {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (visible()) {
            return try { ctx.startActivity(intent); ok() } catch (_: Exception) { err(ActionError.Failed, "Aucune application du téléphone ne sait le faire.") }
        }
        Traces.offer(ctx, what, intent)
        return err(ActionError.Failed, "Android bloque l'ouverture en arrière-plan : la notification d'Igor sur le téléphone le fait d'un toucher.")
    }
}

/** Son : mode (normal, vibreur, silencieux, ne pas déranger) et volumes de la sonnerie et des médias. */
object SoundAbility {
    fun run(ctx: Context, a: PhoneAction.SetSound): ActionOutcome {
        val am = ctx.getSystemService(AudioManager::class.java)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        try {
            when (a.mode) {
                SoundMode.Normal -> { dnd(nm, NotificationManager.INTERRUPTION_FILTER_ALL); am.ringerMode = AudioManager.RINGER_MODE_NORMAL }
                SoundMode.Vibrate -> { dnd(nm, NotificationManager.INTERRUPTION_FILTER_ALL); am.ringerMode = AudioManager.RINGER_MODE_VIBRATE }
                SoundMode.Silent -> { dnd(nm, NotificationManager.INTERRUPTION_FILTER_ALL); am.ringerMode = AudioManager.RINGER_MODE_SILENT }
                SoundMode.DoNotDisturb -> dnd(nm, NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                null -> {}
            }
            a.ring?.let { volume(am, AudioManager.STREAM_RING, it) }
            a.media?.let { volume(am, AudioManager.STREAM_MUSIC, it) }
        } catch (_: SecurityException) {
            return err(ActionError.Refused, "L'accès « Ne pas déranger » n'est pas accordé à Igor.")
        }
        return ok(Results.sound(read(ctx)))
    }

    private fun dnd(nm: NotificationManager, filter: Int) {
        if (nm.isNotificationPolicyAccessGranted && nm.currentInterruptionFilter != filter) nm.setInterruptionFilter(filter)
    }

    private fun volume(am: AudioManager, stream: Int, percent: Int) {
        val max = am.getStreamMaxVolume(stream)
        am.setStreamVolume(stream, (percent / 100.0 * max).roundToInt().coerceIn(0, max), 0)
    }

    private fun percent(am: AudioManager, stream: Int): Int {
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        return (am.getStreamVolume(stream) * 100.0 / max).roundToInt()
    }

    fun mode(ctx: Context): SoundMode {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL) return SoundMode.DoNotDisturb
        return when (ctx.getSystemService(AudioManager::class.java).ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> SoundMode.Vibrate
            AudioManager.RINGER_MODE_SILENT -> SoundMode.Silent
            else -> SoundMode.Normal
        }
    }

    fun read(ctx: Context): SoundState {
        val am = ctx.getSystemService(AudioManager::class.java)
        return SoundState(mode(ctx), percent(am, AudioManager.STREAM_RING), percent(am, AudioManager.STREAM_MUSIC))
    }
}

/** Minuteur et réveil : l'horloge d'Android (SET_ALARM), sans l'ouvrir ; le prochain réveil par AlarmManager. */
object ClockAbility {
    fun run(ctx: Context, a: PhoneAction): ActionOutcome = when (a) {
        is PhoneAction.Timer -> Front.open(ctx, Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, a.seconds)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .apply { a.label?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it) } }, "Lancer le minuteur")
        is PhoneAction.SetAlarm -> Front.open(ctx, Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, a.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, a.minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .apply {
                a.label?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it) }
                // 1 = lundi … 7 = dimanche ; Calendar : dimanche = 1.
                if (a.days.isNotEmpty()) putExtra(AlarmClock.EXTRA_DAYS, ArrayList(a.days.map { if (it == 7) Calendar.SUNDAY else it + 1 }))
            }, "Régler le réveil")
        PhoneAction.NextAlarm -> ok(Results.nextAlarm(ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime))
        else -> err(ActionError.Invalid)
    }
}

/** Agenda : lire les rendez-vous d'une période (50 au plus), en créer un dans l'agenda principal. */
object CalendarAbility {
    fun run(ctx: Context, a: PhoneAction): ActionOutcome = when (a) {
        is PhoneAction.ReadCalendar -> ok(Results.calendar(read(ctx, a.start, a.end)))
        is PhoneAction.CreateEvent -> create(ctx, a)
        else -> err(ActionError.Invalid)
    }

    private fun read(ctx: Context, start: Long, end: Long): List<CalendarEvent> {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            android.content.ContentUris.appendId(it, start)
            android.content.ContentUris.appendId(it, end)
        }.build()
        val cols = arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.ALL_DAY)
        val out = mutableListOf<CalendarEvent>()
        ctx.contentResolver.query(uri, cols, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext() && out.size < 50) {
                out += CalendarEvent(c.getString(0) ?: "(sans titre)", c.getLong(1), c.getLong(2), c.getString(3)?.takeIf { it.isNotBlank() }, c.getInt(4) == 1)
            }
        }
        return out
    }

    private fun create(ctx: Context, a: PhoneAction.CreateEvent): ActionOutcome {
        val id = calendar(ctx) ?: return err(ActionError.NotFound, "Aucun agenda modifiable sur le téléphone.")
        var start = a.start
        var end = a.end
        val zone = if (a.allDay) "UTC" else TimeZone.getDefault().id
        if (a.allDay) {
            // A whole day: Android wants it from midnight UTC of the local date, the end excluded.
            start = utcDay(a.start)
            end = maxOf(start + 86_400_000L, utcDay(a.end))
        }
        val v = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, id)
            put(CalendarContract.Events.TITLE, a.title)
            put(CalendarContract.Events.DTSTART, start)
            put(CalendarContract.Events.DTEND, end)
            put(CalendarContract.Events.EVENT_TIMEZONE, zone)
            put(CalendarContract.Events.ALL_DAY, if (a.allDay) 1 else 0)
            a.place?.let { put(CalendarContract.Events.EVENT_LOCATION, it) }
        }
        return if (ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) != null) ok() else err(ActionError.Failed, "L'agenda a refusé le rendez-vous.")
    }

    private fun utcDay(ms: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = ms }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    /** L'agenda principal visible et modifiable, sinon le premier modifiable. */
    private fun calendar(ctx: Context): Long? {
        val cols = arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.IS_PRIMARY)
        val sel = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ? AND ${CalendarContract.Calendars.VISIBLE} = 1"
        var first: Long? = null
        ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, cols, sel, arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()), null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getInt(1) == 1) return c.getLong(0)
                if (first == null) first = c.getLong(0)
            }
        }
        return first
    }
}

/** Lampe torche : la caméra arrière qui a un flash. */
object Torch {
    private fun camera(ctx: Context): String? {
        val cm = ctx.getSystemService(CameraManager::class.java) ?: return null
        return runCatching { cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull()
    }

    fun available(ctx: Context): Boolean = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) && camera(ctx) != null

    fun run(ctx: Context, a: PhoneAction.Torch): ActionOutcome {
        val id = camera(ctx) ?: return err(ActionError.NotFound, "Pas de lampe sur ce téléphone.")
        return try { ctx.getSystemService(CameraManager::class.java).setTorchMode(id, a.on); ok() } catch (_: Exception) { err(ActionError.Failed, "La caméra est occupée.") }
    }
}

/** Applications : ouvrir celle dont le nom ressemble le plus (exact, puis début, puis contenu). */
object AppsAbility {
    fun run(ctx: Context, a: PhoneAction.OpenApp): ActionOutcome {
        val pm = ctx.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        val want = IgorNotificationListener.fold(a.label)
        val pick = apps.firstOrNull { IgorNotificationListener.fold(it.first) == want }
            ?: apps.firstOrNull { IgorNotificationListener.fold(it.first).startsWith(want) }
            ?: apps.firstOrNull { IgorNotificationListener.fold(it.first).contains(want) }
            ?: return err(ActionError.NotFound, "Aucune application « ${a.label} ».")
        val intent = pm.getLaunchIntentForPackage(pick.second) ?: return err(ActionError.NotFound, "« ${pick.first} » ne s'ouvre pas.")
        val o = Front.open(ctx, intent, "Ouvrir ${pick.first}")
        return if (o is ActionOutcome.Ok) ok(Results.opened(pick.first)) else o
    }
}

/** L'état du téléphone (toujours permis) : batterie, charge, réseau, mode du son, capacités annoncées. */
object StateAbility {
    fun run(ctx: Context): ActionOutcome {
        val b = runCatching { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val battery = if (level >= 0 && scale > 0) level * 100 / scale else null
        val charging = b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)?.takeIf { it >= 0 }?.let { it != 0 }
        val network = runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            when {
                caps == null -> Network.None
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Network.Wifi
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Network.Mobile
                else -> Network.None
            }
        }.getOrNull()
        val sound = runCatching { SoundAbility.mode(ctx) }.getOrNull()
        return ok(Results.state(PhoneStatus(battery, charging, network, sound, Abilities.announced(ctx).sortedBy { it.ordinal })))
    }
}
