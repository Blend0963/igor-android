package work.igor.telephone.actions

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import work.igor.commun.CallGuard
import work.igor.commun.Capability
import work.igor.commun.explorer.ReglageCharge
import work.igor.commun.SeenIds
import work.igor.commun.DeviceRules
import work.igor.commun.IgnoredApps
import work.igor.commun.SmsLimit
import work.igor.commun.Trigger
import work.igor.telephone.Store

/**
 * « Ce qu'Igor peut faire sur ce téléphone » : chaque capacité et chaque
 * déclencheur s'allume à part, éteint par défaut. Une capacité n'est annoncée
 * au site que si la personne l'a allumée ET qu'Android l'a permise, et
 * seulement sur un téléphone (ni la tablette ni l'autoradio).
 */
object Abilities {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("igor-capacites", Context.MODE_PRIVATE)

    /** Ce qu'Android doit accorder en plus des permissions : l'accès aux notifications, ou au « ne pas déranger ». */
    enum class Special { NotificationListener, DoNotDisturb }

    /** Les permissions d'Android demandées en allumant la capacité (selon la version : faux « Android 13 » des autoradios). */
    fun permissions(cap: Capability): List<String> = when (cap) {
        Capability.Contacts -> listOf(Manifest.permission.READ_CONTACTS)
        Capability.Calls -> listOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS)
        Capability.CallLog -> listOf(Manifest.permission.READ_CALL_LOG)
        Capability.Sms -> listOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS)
        Capability.Calendar -> listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        Capability.Remote -> listOf(Manifest.permission.READ_PHONE_STATE)
        Capability.Notifications, Capability.Sound, Capability.Timer, Capability.Media, Capability.Torch, Capability.Apps -> emptyList()
    }

    fun special(cap: Capability): Special? = when (cap) {
        Capability.Notifications, Capability.Media -> Special.NotificationListener
        Capability.Sound -> Special.DoNotDisturb
        else -> null
    }

    fun has(ctx: Context, permission: String) = ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED

    fun listenerGranted(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(ctx, IgorNotificationListener::class.java)
        return flat.split(':').mapNotNull(ComponentName::unflattenFromString).any { it == me }
    }

    fun dndGranted(ctx: Context): Boolean = ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    /** Android l'a-t-il permise ? */
    fun granted(ctx: Context, cap: Capability): Boolean {
        if (!permissions(cap).all { has(ctx, it) }) return false
        return when (special(cap)) {
            Special.NotificationListener -> listenerGranted(ctx)
            Special.DoNotDisturb -> dndGranted(ctx)
            null -> cap != Capability.Torch || Torch.available(ctx)
        }
    }

    fun wanted(ctx: Context, cap: Capability): Boolean = prefs(ctx).getBoolean("cap-${cap.wire}", false)

    fun setWanted(ctx: Context, cap: Capability, on: Boolean) {
        prefs(ctx).edit().putBoolean("cap-${cap.wire}", on).apply()
        if (cap == Capability.Notifications && !on) IgorNotificationListener.forgetAll()
    }

    fun phone(ctx: Context): Boolean = DeviceRules.phoneActions(Store(ctx.applicationContext).role)

    /** Ce que le téléphone annonce : allumé, permis, et seulement sur un téléphone. */
    fun announced(ctx: Context): Set<Capability> =
        if (!phone(ctx)) emptySet() else Capability.entries.filter { wanted(ctx, it) && granted(ctx, it) }.toSet()

    /**
     * « Lire mes messages dans la voiture » (éteint au départ) : avec « Notifications » et « Télécommande », les derniers
     * messages vont à l'autoradio du même propriétaire, téléphone dans la voiture, pour être lus à voix haute.
     */
    fun carMessages(ctx: Context): Boolean = prefs(ctx).getBoolean("messages-voiture", false)
    fun setCarMessages(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("messages-voiture", on).apply()
        if (!on) MessagesVoiture.table.oublie()
    }

    /* Les déclencheurs. */

    fun triggerWanted(ctx: Context, t: Trigger): Boolean = prefs(ctx).getBoolean("decl-${t.wire}", false)
    fun setTriggerWanted(ctx: Context, t: Trigger, on: Boolean) { prefs(ctx).edit().putBoolean("decl-${t.wire}", on).apply() }

    /** Les déclencheurs allumés (annoncés au site par leur nom), sur un téléphone seulement. */
    fun triggersOn(ctx: Context): List<Trigger> = if (!phone(ctx)) emptyList() else Trigger.entries.filter { triggerWanted(ctx, it) }

    /* La batterie en écran déporté : mesurée et gardée par la carte (ChargeTelephone), montrée ici. */
    private fun charge(c: Context) = c.applicationContext.getSharedPreferences(ReglageCharge.PREFS, Context.MODE_PRIVATE)
    fun chargeVoiture(c: Context): String? = charge(c).getString(ReglageCharge.DERNIER, null)
    fun baisseLuminosite(c: Context): Boolean = charge(c).getBoolean(ReglageCharge.BAISSER, false)
    fun setBaisseLuminosite(c: Context, on: Boolean) { charge(c).edit().putBoolean(ReglageCharge.BAISSER, on).apply() }

    /** Le socle : enregistrer les trajets quand le téléphone charge, connecté à la voiture (éteint au départ). */
    fun dockTrips(ctx: Context): Boolean = prefs(ctx).getBoolean("socle-trajets", true) // croquis 153 : allumé par défaut
    fun setDockTrips(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("socle-trajets", on).apply() }

    /**
     * « Allumer et connecter le Bluetooth quand le téléphone est sur le socle et la voiture démarrée » (allumé au départ) :
     * sur un chargeur sans fil, la voiture ou son autoradio démarrés (dit par le site), le téléphone allume son Bluetooth
     * et se connecte à l'appareil de la voiture (socle/MonteeLink, par Igor Liaison). La clé garde son ancien nom.
     */
    fun dockWireless(ctx: Context): Boolean = prefs(ctx).getBoolean("socle-sans-fil", true)
    fun setDockWireless(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("socle-sans-fil", on).apply() }

    /** « Afficher par-dessus les autres applications » : Explorer s'ouvre seul quand un trajet commence. */
    fun overlayGranted(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    /** L'appareil Bluetooth de la voiture : son adresse et son nom, choisis dans les appareils appairés. */
    var Context.carAddress: String?
        get() = prefs(this).getString("voiture-adresse", null)
        set(v) { prefs(this).edit().putString("voiture-adresse", v).apply() }
    var Context.carName: String?
        get() = prefs(this).getString("voiture-nom", null)
        set(v) { prefs(this).edit().putString("voiture-nom", v).apply() }

    /** Le nom du Wi-Fi de la maison (choisi : « le Wi-Fi actuel »). */
    var Context.homeSsid: String?
        get() = prefs(this).getString("wifi-maison", null)
        set(v) { prefs(this).edit().putString("wifi-maison", v).apply() }

    /** Les applications dont Igor ignore les notifications (Home Assistant, le système… au départ). */
    fun ignoredApps(ctx: Context): IgnoredApps = IgnoredApps.of(prefs(ctx).getString("notifications-ignorees", null))
    fun setIgnoredApps(ctx: Context, l: IgnoredApps) { prefs(ctx).edit().putString("notifications-ignorees", l.encode()).apply() }

    /** Les SMS envoyés dans l'heure (dix au plus), gardés entre deux lancements. */
    fun smsLimit(ctx: Context): SmsLimit = SmsLimit.decode(prefs(ctx).getString("sms", null))
    fun keepSms(ctx: Context, l: SmsLimit) { prefs(ctx).edit().putString("sms", l.encode()).apply() }

    /** Les appels passés par Igor (cinq par dix minutes), gardés entre deux lancements. */
    fun callLimit(ctx: Context): SmsLimit = CallGuard.quota(prefs(ctx).getString("appels", null))
    fun keepCalls(ctx: Context, l: SmsLimit) { prefs(ctx).edit().putString("appels", l.encode()).apply() }

    /** Les identifiants des actions déjà reçues (200 dernières) : une action rejouée après un redémarrage n'est pas refaite. */
    fun seenActions(ctx: Context): SeenIds = SeenIds.decode(prefs(ctx).getString("actions-vues", null), 200)
    fun keepSeenActions(ctx: Context, s: SeenIds) { prefs(ctx).edit().putString("actions-vues", s.encode()).apply() }

    /** Android 12 et plus : le Bluetooth demande BLUETOOTH_CONNECT ; avant, BLUETOOTH suffit (accordée à l'installation). */
    fun bluetoothPermission(): String? = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_CONNECT else null
}
