package work.igor.telephone.voiture

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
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
    private val fil = Handler(Looper.getMainLooper())
    private const val ATTENTE_MS = 12_000L

    fun appareil() = EssaiMicro.appareil(Build.VERSION.SDK_INT, Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty())

    private fun permet(ctx: Context, oui: Boolean) = runCatching {
        ctx.packageManager.setComponentEnabledSetting(
            ComponentName(ctx, EssaiCanService::class.java),
            if (oui) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
        )
    }

    /**
     * Android n'ajoute le service à sa page que 1 à 10 s après l'avoir allumé, et la page ouverte ne se relit pas : on
     * attend qu'il y soit. Touché de nouveau pendant l'attente de l'autorisation : la page s'ouvre encore.
     */
    fun lance(ctx: Context, absente: () -> Unit) {
        service?.let { it.commence(); return }
        permet(ctx, true)
        vu.value = EssaiCanVu(EtapeCan.Autorisation, appareil())
        fil.removeCallbacksAndMessages(null)
        ouvreQuandPret(ctx, SystemClock.uptimeMillis() + ATTENTE_MS, absente)
    }

    private fun ouvreQuandPret(ctx: Context, limite: Long, absente: () -> Unit) {
        val la = runCatching {
            ctx.getSystemService(AccessibilityManager::class.java).installedAccessibilityServiceList.any { it.resolveInfo.serviceInfo.name == EssaiCanService::class.java.name }
        }.getOrDefault(false)
        if (!la && SystemClock.uptimeMillis() < limite) { fil.postDelayed({ ouvreQuandPret(ctx, limite, absente) }, 300); return }
        runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { vu.value = null; permet(ctx, false); absente() }
    }

    /** Au démarrage d'Igor : un test interrompu (contact coupé, Igor arrêté) ne laisse ni service ni autorisation. */
    fun nettoie(ctx: Context) {
        if (service != null || vu.value != null) return
        val etat = runCatching { ctx.packageManager.getComponentEnabledSetting(ComponentName(ctx, EssaiCanService::class.java)) }.getOrNull()
        if (etat == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) permet(ctx, false)
    }

    fun arrete(ctx: Context) {
        fil.removeCallbacksAndMessages(null)
        service?.finit() ?: run { vu.value = null; permet(ctx, false) }
    }

    internal fun retire(ctx: Context) { permet(ctx, false) }
}

class EssaiCanService : AccessibilityService() {
    private val fil = Handler(Looper.getMainLooper())
    private val fin = Runnable { finit() }
    private val lecture = Runnable { lit() }
    /** L'arbre des autres fenêtres se lit à part : une application lente ne fige pas Igor. */
    private val lecteur by lazy { HandlerThread("essai-can").apply { start() } }
    private val filLecteur by lazy { Handler(lecteur.looper) }
    private var enLecture = false
    private var retourA = 0L
    private var releve: ReleveCan? = null
    private var classes = HashMap<String, String>()
    private var acces: Pair<String, List<String>?>? = null
    private var luA = 0L

    override fun onServiceConnected() {
        // Relié sans qu'un test l'ait demandé (autoradio redémarré pendant un test) : il se retire sans rien lire.
        if (EssaiCan.vu.value?.etape != EtapeCan.Autorisation) { runCatching { disableSelf() }; EssaiCan.retire(this); return }
        EssaiCan.service = this
        commence()
        // Igor revient devant, s'il le peut : la suite s'y lit.
        runCatching { packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    fun commence() {
        val claviers = runCatching { getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName } }.getOrDefault(emptyList())
        releve = ReleveCan(EssaiCan.appareil(), setOf(packageName, "com.android.settings") + claviers, accueils())
        classes.clear(); acces = null; retourA = 0
        EssaiCan.vu.value = releve?.vu(EtapeCan.Ecoute)
        fil.removeCallbacks(fin); fil.postDelayed(fin, DUREE_MS)
    }

    private fun accueils(): Set<String> = runCatching {
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }.toSet()
    }.getOrDefault(emptySet())

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (releve == null) return
        val p = e.packageName?.toString()
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && p != null && classes.size < 20) classes[p] = e.className?.toString().orEmpty()
        if (fil.hasCallbacks(lecture)) return
        fil.postDelayed(lecture, (luA + PAS_MS - SystemClock.uptimeMillis()).coerceIn(0, PAS_MS))
    }

    private fun lit() {
        val r = releve ?: return
        if (enLecture) { fil.postDelayed(lecture, PAS_MS); return }
        enLecture = true
        luA = SystemClock.uptimeMillis()
        filLecteur.post {
            // Android les donne de celle du dessus à celle du dessous ; le relevé les veut dans l'autre sens.
            val vues = runCatching {
                windows.mapNotNull { it.root }.ifEmpty { listOfNotNull(rootInActiveWindow) }.asReversed().groupBy { it.packageName?.toString().orEmpty() }
                    .filterKeys { it.isNotEmpty() }.map { (p, l) -> p to if (p == packageName) emptyList() else textes(l) }
            }.getOrDefault(emptyList())
            fil.post { enLecture = false; if (releve === r) recoit(r, vues) }
        }
    }

    private fun recoit(r: ReleveCan, vues: List<Pair<String, List<String>>>) {
        for ((p, l) in vues) if (p != packageName) r.voit(p, classes[p].orEmpty(), l)
        val ici = vues.map { it.first }
        // De retour dans Igor, la fenêtre fermée : fini, tout de suite si elle a parlé, sinon après 4 s.
        if (!r.vue || r.paquet in ici || packageName !in ici) { retourA = 0; montre(EtapeCan.Ecoute); return }
        val t = SystemClock.uptimeMillis()
        if (retourA == 0L) retourA = t
        if (r.concluant || t - retourA >= RETOUR_MS) finit() else { montre(EtapeCan.Ecoute); fil.removeCallbacks(lecture); fil.postDelayed(lecture, RETOUR_MS) }
    }

    private fun montre(etape: EtapeCan) {
        val r = releve ?: return
        val p = r.paquet
        if (p != null && acces?.first != p) acces = p to ouverts(p)
        EssaiCan.vu.value = r.vu(etape, acces?.second)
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
    private fun ouverts(p: String): List<String>? = runCatching {
        val i = packageManager.getPackageInfo(p, PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS or PackageManager.GET_RECEIVERS)
        i.services.orEmpty().filter { it.exported && it.permission == null }.map { "service " + it.name.substringAfterLast('.') } +
            i.providers.orEmpty().filter { it.exported && it.readPermission == null }.map { "données " + it.authority } +
            i.receivers.orEmpty().filter { it.exported && it.permission == null }.map { "message " + it.name.substringAfterLast('.') }
    }.getOrNull()

    /** Les touches du volant : notées, jamais retenues. Une lettre ou un chiffre tapé n'est pas noté. */
    override fun onKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN && e.unicodeChar == 0) { releve?.touche(KeyEvent.keyCodeToString(e.keyCode).removePrefix("KEYCODE_")); montre(EtapeCan.Ecoute) }
        return false
    }

    override fun onInterrupt() = Unit

    fun finit() {
        fil.removeCallbacksAndMessages(null)
        montre(EtapeCan.Fini)
        releve = null; enLecture = false; EssaiCan.service = null
        runCatching { disableSelf() }
        EssaiCan.retire(this)
    }

    override fun onDestroy() {
        // L'autorisation retirée à la main pendant le test : ce qui a été lu reste montré.
        if (releve != null) finit()
        runCatching { lecteur.quitSafely() }
        super.onDestroy()
    }

    private companion object { const val DUREE_MS = 180_000L; const val PAS_MS = 500L; const val NOEUDS = 600; const val RETOUR_MS = 4_000L }
}
