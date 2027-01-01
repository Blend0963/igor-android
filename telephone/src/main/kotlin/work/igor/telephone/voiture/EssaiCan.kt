package work.igor.telephone.voiture

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.voiture.can.EssaiCanVu
import work.igor.voiture.can.EtapeCan
import work.igor.voiture.can.ReleveCan
import work.igor.voiture.ecrans.parler.EssaiMicro

/**
 * « Tester le boîtier CAN ». Le service d'accessibilité est éteint dans le manifeste : il n'apparaît dans Android que
 * le temps du test, puis se retire lui-même. Tout se passe sur le fil principal.
 */
internal object EssaiCan {
    val vu = MutableStateFlow<EssaiCanVu?>(null)
    internal var service: EssaiCanService? = null

    fun appareil() = EssaiMicro.appareil(Build.VERSION.SDK_INT, Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty())

    private fun permet(ctx: Context, oui: Boolean) = runCatching {
        ctx.packageManager.setComponentEnabledSetting(
            ComponentName(ctx, EssaiCanService::class.java),
            if (oui) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
        )
    }

    /** Rend faux si la page Accessibilité n'existe pas sur cet autoradio. */
    fun lance(ctx: Context): Boolean {
        service?.let { it.commence(); return true }
        permet(ctx, true)
        vu.value = EssaiCanVu(EtapeCan.Autorisation, appareil())
        return runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { vu.value = null; permet(ctx, false) }.isSuccess
    }

    fun arrete(ctx: Context) {
        service?.finit() ?: run { vu.value = null; permet(ctx, false) }
    }

    internal fun retire(ctx: Context) { permet(ctx, false) }
}

class EssaiCanService : AccessibilityService() {
    private val fil = Handler(Looper.getMainLooper())
    private val fin = Runnable { finit() }
    private val lecture = Runnable { lit() }
    private var releve: ReleveCan? = null
    private var classes = HashMap<String, String>()
    private var acces: Pair<String, List<String>>? = null
    private var luA = 0L

    override fun onServiceConnected() {
        EssaiCan.service = this
        commence()
        // Igor revient devant, s'il le peut : la suite s'y lit.
        runCatching { packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    fun commence() {
        val claviers = runCatching { getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName } }.getOrDefault(emptyList())
        releve = ReleveCan(EssaiCan.appareil(), setOf(packageName, "com.android.settings") + claviers)
        classes.clear(); acces = null
        EssaiCan.vu.value = releve?.vu(EtapeCan.Ecoute)
        fil.removeCallbacks(fin); fil.postDelayed(fin, DUREE_MS)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (releve == null) return
        val p = e.packageName?.toString()
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && p != null && classes.size < 20) classes[p] = e.className?.toString().orEmpty()
        if (fil.hasCallbacks(lecture)) return
        fil.postDelayed(lecture, (luA + PAS_MS - SystemClock.uptimeMillis()).coerceIn(0, PAS_MS))
    }

    private fun lit() {
        val r = releve ?: return
        luA = SystemClock.uptimeMillis()
        val racines = runCatching { windows.mapNotNull { it.root } }.getOrDefault(emptyList()).ifEmpty { listOfNotNull(runCatching { rootInActiveWindow }.getOrNull()) }
        val ici = HashSet<String>()
        for ((p, l) in racines.groupBy { it.packageName?.toString().orEmpty() }) {
            if (p.isEmpty()) continue
            ici += p
            if (p != packageName) r.voit(p, classes[p].orEmpty(), textes(l))
        }
        if (r.concluant && r.paquet !in ici && packageName in ici) finit() else montre(EtapeCan.Ecoute)
    }

    private fun montre(etape: EtapeCan) {
        val r = releve ?: return
        val p = r.paquet
        if (p != null && acces?.first != p) acces = p to ouverts(p)
        EssaiCan.vu.value = r.vu(etape, acces?.second.orEmpty())
    }

    /** Les textes affichés, dans l'ordre de l'écran ; jamais un champ de saisie ni un mot de passe. */
    private fun textes(racines: List<AccessibilityNodeInfo>): List<String> {
        val sortie = ArrayList<String>(); val file = ArrayDeque(racines); var n = 0
        while (file.isNotEmpty() && n++ < NOEUDS && sortie.size < ReleveCan.TEXTES) runCatching {
            val x = file.removeFirst()
            if (!x.isPassword && !x.isEditable) (x.text ?: x.contentDescription)?.toString()?.let { if (it.isNotBlank()) sortie += it }
            for (i in x.childCount - 1 downTo 0) x.getChild(i)?.let(file::addFirst)
        }
        return sortie
    }

    /** Ce que cette application laisse ouvert aux autres, sans permission : de quoi savoir si une lecture continue est possible. */
    private fun ouverts(p: String): List<String> = runCatching {
        val i = packageManager.getPackageInfo(p, PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS or PackageManager.GET_RECEIVERS)
        i.services.orEmpty().filter { it.exported && it.permission == null }.map { "service " + it.name.substringAfterLast('.') } +
            i.providers.orEmpty().filter { it.exported && it.readPermission == null }.map { "données " + it.authority } +
            i.receivers.orEmpty().filter { it.exported && it.permission == null }.map { "message " + it.name.substringAfterLast('.') }
    }.getOrDefault(emptyList())

    /** Les touches du volant : notées, jamais retenues. Une lettre ou un chiffre tapé n'est pas noté. */
    override fun onKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN && e.unicodeChar == 0) { releve?.touche(KeyEvent.keyCodeToString(e.keyCode).removePrefix("KEYCODE_")); montre(EtapeCan.Ecoute) }
        return false
    }

    override fun onInterrupt() = Unit

    fun finit() {
        fil.removeCallbacksAndMessages(null)
        montre(EtapeCan.Fini)
        releve = null; EssaiCan.service = null
        runCatching { disableSelf() }
        EssaiCan.retire(this)
    }

    override fun onDestroy() {
        // L'autorisation retirée à la main pendant le test : ce qui a été lu reste montré.
        if (releve != null) finit()
        super.onDestroy()
    }

    private companion object { const val DUREE_MS = 180_000L; const val PAS_MS = 500L; const val NOEUDS = 600 }
}
