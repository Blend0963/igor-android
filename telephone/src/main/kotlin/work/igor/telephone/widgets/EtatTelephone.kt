package work.igor.telephone.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import work.igor.telephone.AgendaReceiver

/** Ce que le téléphone dit de lui-même : au résumé envoyé au site la batterie, la charge, le casque ; au widget vivant le casque. */
data class TelephoneLocal(val batterie: Int, val enCharge: Boolean, val casque: Boolean)

object EtatTelephone {
    fun lis(ctx: Context): TelephoneLocal {
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val niveau = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }.getOrNull()?.takeIf { it in 0..100 } ?: 0
        val charge = runCatching { bm?.isCharging }.getOrNull() ?: false
        return TelephoneLocal(niveau, charge, casque(ctx))
    }

    private val CASQUES = buildSet {
        add(AudioDeviceInfo.TYPE_WIRED_HEADSET); add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES); add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        add(AudioDeviceInfo.TYPE_USB_HEADSET)
        if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
    }

    /** Un casque (filaire, USB ou Bluetooth) est-il branché ? */
    fun casque(ctx: Context): Boolean = runCatching {
        ctx.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any { it.type in CASQUES }
    }.getOrNull() ?: false

    /** Un widget Agenda est-il posé sur l'écran d'accueil ? */
    fun agendaPose(ctx: Context): Boolean = runCatching {
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, AgendaReceiver::class.java)).isNotEmpty()
    }.getOrDefault(false)
}
