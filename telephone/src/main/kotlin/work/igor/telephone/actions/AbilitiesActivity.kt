package work.igor.telephone.actions

import work.igor.theme.verre
import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import work.igor.telephone.poseIgor
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.Capability
import work.igor.commun.NotificationFilter
import work.igor.commun.Trigger
import work.igor.telephone.AppLock
import work.igor.telephone.Barlow
import work.igor.telephone.IgorColors
import work.igor.telephone.MainActivity
import work.igor.telephone.Store
import work.igor.telephone.actions.Abilities.carAddress
import work.igor.telephone.actions.Abilities.carName
import work.igor.telephone.actions.Abilities.homeSsid
import work.igor.telephone.position.LocationAccess

/** L'écran des capacités, ouvert depuis les réglages (téléphone seulement). Il demande chaque permission au moment d'allumer. */
class AbilitiesActivity : ComponentActivity() {
    private var tick by mutableStateOf(0)
    private var asking: Capability? = null
    private var choosing by mutableStateOf<List<Pair<String, String>>?>(null)
    /** Le choix des applications ignorées, ouvert ; l'ordre reste celui de l'ouverture pendant qu'on coche. */
    private var ignoring by mutableStateOf<List<IgnoredRow>?>(null)

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val cap = asking
        asking = null
        // Refusée deux fois, Android ne demande plus : la page de l'application dans ses réglages.
        if (cap != null && result.values.any { !it } && result.keys.none { shouldShowRequestPermissionRationale(it) }) openAppSettings()
        else if (cap != null) special(cap)
        changed()
    }
    private val bluetooth = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) chooseCar() else say("Sans l'accès au Bluetooth, Igor ne voit pas la voiture.") }
    private val dockLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.none { it }) say("Sans l'accès à la position, les trajets ne s'enregistrent pas.")
        changed()
    }
    private val location = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) useCurrentWifi() else say("Sans l'accès à la position, Android ne donne pas le nom du Wi-Fi.") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Un téléphone seulement : la tablette et l'autoradio ne demandent rien.
        if (!Abilities.phone(this) || Store(applicationContext).saved == null) { finish(); return }
        poseIgor {
            @Suppress("UNUSED_EXPRESSION") tick
            val ctx = this
            val info = AbilitiesInfo(
                rows = Capability.entries.map { AbilityRow(it, Abilities.wanted(ctx, it), Abilities.granted(ctx, it)) },
                triggers = Trigger.entries.associateWith { Abilities.triggerWanted(ctx, it) },
                carName = ctx.carName, homeSsid = ctx.homeSsid, connection = Store(applicationContext).connection,
                ignoredCount = Abilities.ignoredApps(ctx).packages.size,
                dockTrips = Abilities.dockTrips(ctx), location = LocationAccess.any(ctx), overlay = Abilities.overlayGranted(ctx),
                carAddress = ctx.carAddress, dockWireless = Abilities.dockWireless(ctx),
                liaison = work.igor.telephone.socle.Liaison.etat(ctx),
                monteeEtat = work.igor.telephone.socle.MonteeLink.resume(ctx),
                liaisonDernier = work.igor.telephone.socle.Liaison.dernier(ctx)?.let { (o, r, _) -> work.igor.commun.liaison.LiaisonContrat.resume(o, r) },
                charge = Abilities.chargeVoiture(ctx), baisseLuminosite = Abilities.baisseLuminosite(ctx),
                carMessages = Abilities.carMessages(ctx),
                listener = work.igor.commun.EtatEcouteur.phrase(
                    voulue = Abilities.wanted(ctx, Capability.Notifications), accordee = Abilities.listenerGranted(ctx),
                    branche = IgorNotificationListener.connected(), gardees = IgorNotificationListener.visible(ctx, null).size,
                ),
            )
            Box(Modifier.fillMaxSize()) {
                AbilitiesView(info, AbilitiesActions(
                    onCapability = { cap, on -> Abilities.setWanted(ctx, cap, on); if (on) grant(cap); changed() },
                    onGrant = ::grant,
                    onTrigger = { t, on ->
                        Abilities.setTriggerWanted(ctx, t, on)
                        if (on && t == Trigger.Car && ctx.carAddress == null) chooseCar()
                        if (on && (t == Trigger.HomeWifi || t == Trigger.Home) && ctx.homeSsid == null) useCurrentWifi()
                        changed()
                    },
                    onChooseCar = ::chooseCar,
                    onUseCurrentWifi = ::useCurrentWifi,
                    onIgnored = ::chooseIgnored,
                    onDockTrips = { on ->
                        Abilities.setDockTrips(ctx, on)
                        if (on && ctx.carAddress == null) chooseCar() else if (on && !LocationAccess.any(ctx)) dockLocation.launch(LocationAccess.foreground)
                        changed()
                    },
                    onGrantLocation = { dockLocation.launch(LocationAccess.foreground) },
                    onDockWireless = { on ->
                        Abilities.setDockWireless(ctx, on)
                        // L'appareil de la voiture et l'accès au Bluetooth : chooseCar demande l'accès d'abord.
                        val acces = Abilities.bluetoothPermission()?.let { Abilities.has(ctx, it) } ?: true
                        if (on && (ctx.carAddress == null || !acces)) chooseCar()
                        changed()
                    },
                    onBaisseLuminosite = { on -> Abilities.setBaisseLuminosite(ctx, on); changed() },
                    onCarMessages = { on -> Abilities.setCarMessages(ctx, on); changed() },
                    onOverlay = { open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) },
                    onBack = ::finish,
                ))
                ignoring?.let { rows ->
                    BackHandler { ignoring = null }
                    IgnoredAppsChooser(rows, onToggle = { r ->
                        val now = Abilities.ignoredApps(ctx).let { if (r.ignored) it.remove(r.pkg) else it.add(r.pkg) }
                        Abilities.setIgnoredApps(ctx, now)
                        ignoring = rows.map { if (it.pkg == r.pkg) it.copy(ignored = r.pkg in now.packages) else it }
                        changed()
                    }, onClose = { ignoring = null })
                }
                choosing?.let { list ->
                    BackHandler { choosing = null }
                    CarChooser(list, onPick = { (name, address) -> ctx.carName = name; ctx.carAddress = address; choosing = null; changed() },
                        onNone = if (ctx.carAddress == null) null else ({ ctx.carName = null; ctx.carAddress = null; choosing = null; changed() }), onCancel = { choosing = null })
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Le verrou de l'application vaut ici aussi.
        if (AppLock.mustAsk(this)) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        // De retour des réglages d'Android (accès aux notifications, ne pas déranger) ; l'écouteur oublié est rebranché.
        IgorNotificationListener.rebranche(this)
        IgorNotificationListener.instance?.get()?.let { l -> runCatching { l.relit() } }
        changed()
    }

    private fun changed() {
        tick++
        PhoneLink.refresh()
        work.igor.telephone.socle.SocleLink.refresh()
        work.igor.telephone.voiture.FinTrajetLink.refresh()
        work.igor.telephone.socle.MonteeLink.refresh()
    }

    private fun say(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    /** Les permissions d'Android de la capacité, puis son accès spécial s'il en faut un. */
    private fun grant(cap: Capability) {
        val missing = Abilities.permissions(cap).filter { !Abilities.has(this, it) }
        if (missing.isNotEmpty()) { asking = cap; permissions.launch(missing.toTypedArray()); return }
        special(cap)
    }

    private fun special(cap: Capability) {
        when (Abilities.special(cap)) {
            Abilities.Special.NotificationListener -> if (!Abilities.listenerGranted(this)) open(
                if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(this, IgorNotificationListener::class.java).flattenToString())
                else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            )
            Abilities.Special.DoNotDisturb -> if (!Abilities.dndGranted(this)) open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), null)
            null -> if (cap == Capability.Torch && !Torch.available(this)) say("Ce téléphone n'a pas de lampe.")
        }
    }

    private fun open(intent: Intent, fallback: Intent?) {
        try { startActivity(intent) } catch (_: Exception) { fallback?.let { runCatching { startActivity(it) } } }
    }

    private fun openAppSettings() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")), null)

    @SuppressLint("MissingPermission")
    private fun chooseCar() {
        Abilities.bluetoothPermission()?.let { p -> if (!Abilities.has(this, p)) { bluetooth.launch(p); return } }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        val list = runCatching { adapter?.bondedDevices?.map { (it.name ?: it.address) to it.address } }.getOrNull().orEmpty().sortedBy { it.first }
        if (list.isEmpty() && carAddress == null) say("Aucun appareil Bluetooth appairé : appairez d'abord la voiture dans Android.") else choosing = list
    }

    /** Les ignorées d'abord, puis les applications vues dans les notifications, puis celles du lanceur. */
    private fun chooseIgnored() {
        val pm = packageManager
        val installed = runCatching {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName }
        }.getOrDefault(emptyList())
        val choices = Abilities.ignoredApps(this).choices(IgorNotificationListener.seenPackages(), installed, packageName)
        val rows = choices.map { (pkg, on) -> IgnoredRow(pkg, IgorNotificationListener.label(this, pkg).let { if (it == pkg) NotificationFilter.DEFAULT_NAMES[pkg] ?: pkg else it }, on) }
        // Les ignorées en tête, puis celles qui ont envoyé des notifications (les plus récentes d'abord), puis les autres, par nom.
        val seen = IgorNotificationListener.seenPackages().toSet()
        val (recent, others) = rows.filter { !it.ignored }.partition { it.pkg in seen }
        ignoring = rows.filter { it.ignored }.sortedBy { it.label.lowercase() } + recent + others.sortedBy { it.label.lowercase() }
    }

    private fun useCurrentWifi() {
        if (!Abilities.has(this, Manifest.permission.ACCESS_FINE_LOCATION)) { location.launch(Manifest.permission.ACCESS_FINE_LOCATION); return }
        val ssid = Triggers.currentSsid(this)
        if (ssid == null) say("Android ne donne pas le nom du Wi-Fi : soyez connecté au Wi-Fi de la maison, position activée.")
        else { homeSsid = ssid; changed() }
    }
}

@androidx.compose.runtime.Composable
private fun CarChooser(list: List<Pair<String, String>>, onPick: (Pair<String, String>) -> Unit, onNone: (() -> Unit)?, onCancel: () -> Unit) {
    val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)
    Box(Modifier.fillMaxSize().background(Color(0xCC0C0B0A)).clickable(onClick = onCancel), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(24.dp).verre(16.dp)
            .clickable(interactionSource = null, indication = null) {}.padding(16.dp).verticalScroll(rememberScrollState())) {
            Text("L'appareil Bluetooth de la voiture", style = style.copy(fontSize = 17.sp), modifier = Modifier.padding(bottom = 8.dp))
            for (d in list) Text(d.first, style = style.copy(fontSize = 15.sp),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(d) }.padding(vertical = 12.dp, horizontal = 8.dp))
            if (onNone != null) Text("Aucun appareil", style = style.copy(color = IgorColors.pale, fontSize = 15.sp),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onNone).padding(vertical = 12.dp, horizontal = 8.dp))
            Text("Annuler", style = style.copy(color = IgorColors.pale, fontSize = 14.sp), modifier = Modifier.clickable(onClick = onCancel).padding(top = 10.dp, start = 8.dp, bottom = 4.dp))
        }
    }
}
