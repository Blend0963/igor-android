package work.igor.telephone.voiture

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import java.util.TimeZone
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.telephone.AskActivity
import work.igor.telephone.actions.RemotePhone
import work.igor.theme.SocleIgor
import work.igor.voiture.can.ActionVolant
import work.igor.voiture.can.BordLu
import work.igor.voiture.can.LectureBord
import work.igor.voiture.can.RetourBord
import work.igor.voiture.can.SuiviVolant
import work.igor.voiture.can.ValeursBord
import work.igor.voiture.ecrans.DemandeAutoradio
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.ecrans.TUNNEL_NON_CONNECTE
import work.igor.voiture.ecrans.bord.MessageVolant
import work.igor.voiture.ecrans.bord.PageBord

/**
 * Les boutons du volant (croquis 250), vus du reste de l'autoradio. Sans l'accès Accessibilité, rien ne change : les pages du
 * fabricant s'ouvrent comme avant, et l'ordinateur de bord d'Igor montre ce qu'il calcule. Fil principal.
 */
internal object BoutonsVolant {
    /** Ce qu'un bouton demande aux écrans d'Igor ; sans suite après [DEMANDE_MS] (Igor n'est pas revenu devant), elle tombe. */
    val demande = MutableStateFlow<DemandeAutoradio?>(null)
    /** Ce que la voiture vient d'afficher. */
    val lu = BordLu()
    /** Chaque lecture, pour le kilométrage, l'autonomie et le plein. */
    var recoit: (ValeursBord) -> Unit = {}
    /** Le réglage « Boutons du volant ». */
    var allume: () -> Boolean = { false }
    /** Igor peut-il écouter (le tunnel, le site) ? */
    var joignable: () -> Boolean = { false }
    internal var gestes: GestesVolant? = null
    private val fil = Handler(Looper.getMainLooper())

    fun demande(d: DemandeAutoradio) {
        demande.value = d
        fil.postDelayed({ if (demande.value == d) demande.value = null }, DEMANDE_MS)
    }

    /** L'ordinateur de bord ouvert du doigt : par-dessus la page de la voiture si elle se lit, sinon la page d'Igor seule. */
    fun ouvre() { if (gestes?.ouvreDuDoigt() != true) demande(DemandeAutoradio.Bord) }

    /** Igor ouvre lui-même une application : ce n'est pas un bouton. */
    fun ouvreApplication(paquet: String) { gestes?.suivi?.ouvre(paquet, SystemClock.elapsedRealtime()) }

    /** La voiture est lue quelques secondes ; null : impossible, ou rien lu. Rend la main une fois la page fermée. */
    suspend fun lisUneFois(dureeMs: Long): ValeursBord? {
        val g = gestes ?: return null
        val avant = System.currentTimeMillis()
        if (!g.ouvreDuDoigt()) return null
        delay(dureeMs)
        g.ferme()
        return lu.recent(System.currentTimeMillis())?.takeIf { it.a >= avant }
    }

    /** L'accès donné à la main ; certains autoradios le retirent au contact coupé, et Igor ne peut pas se le redonner. */
    fun autorise(ctx: Context): Boolean = actifs(ctx).any { it == service(ctx) }

    private fun service(ctx: Context) = ComponentName(ctx, LectureCanService::class.java)
    private fun actifs(ctx: Context): List<ComponentName> = runCatching {
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(':').mapNotNull(ComponentName::unflattenFromString)
    }.getOrDefault(emptyList())

    private const val DEMANDE_MS = 3_000L
}

/** Ce que le service fait des deux boutons : fermer la page du fabricant, ou la couvrir en la lisant. Fil principal. */
internal class GestesVolant(private val s: AccessibilityService, private val lisTextes: (String, (List<String>?) -> Unit) -> Unit) {
    val suivi = SuiviVolant(s.packageName, accueils())
    private val fil = Handler(Looper.getMainLooper())
    private val fenetres = s.getSystemService(WindowManager::class.java)
    private var posee: FenetreVolant? = null
    private var retour: RetourBord? = null
    private var ouvertA = 0L
    /** Attendue du volant, pas encore reconnue. */
    private var attente = 0L
    /** La fenêtre du fabricant a parlé depuis l'ouverture. */
    private var parle = false
    val ouverte: Boolean get() = posee != null
    private val tour = Runnable { tourne() }

    init { s.rootInActiveWindow?.packageName?.toString()?.let { suivi.fenetre(it, "", maintenant(), false) } }

    private fun maintenant() = SystemClock.elapsedRealtime()

    private fun accueils(): Set<String> = runCatching {
        s.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }.toSet()
    }.getOrDefault(emptySet())

    /** Une fenêtre vient de s'ouvrir. */
    fun fenetre(paquet: String, classe: String) {
        val a = maintenant()
        if (posee != null || attente > 0) {
            val activite = classe.endsWith("Activity")
            when {
                // Le bouton appuyé de nouveau : retour tout de suite.
                paquet == SuiviVolant.BOITIER && activite && parle && a - ouvertA >= SECOND_MS -> { ferme(); return }
                // Autre chose est passé devant, la page du boîtier n'est plus dessous.
                paquet != SuiviVolant.BOITIER && activite && a - ouvertA >= SECOND_MS / 2 -> retire()
                else -> return
            }
        }
        when (val x = suivi.fenetre(paquet, classe, a, appelEnCours(s, RemotePhone.state.value))) {
            ActionVolant.Aucune -> Unit
            is ActionVolant.Ecoute -> ecoute(x.dansIgor)
            ActionVolant.Bord -> { ouvertA = a; attente = a; parle = false; tourne() }
        }
    }

    private fun ecoute(dansIgor: Boolean) {
        ressort(SuiviVolant.TELEPHONE) {
            when {
                dansIgor -> BoutonsVolant.demande(DemandeAutoradio.Parler)
                !BoutonsVolant.joignable() -> message(TUNNEL_NON_CONNECTE)
                // Par-dessus Waze : le volet de la voix d'Igor, déjà là pour l'assistant d'Android.
                else -> runCatching { s.startActivity(Intent(s, AskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }

    /** Ferme la page du fabricant ; si « retour » n'a pas suffi, l'application d'avant est remise devant. */
    private fun ressort(paquet: String, suite: () -> Unit = {}) {
        s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        fil.postDelayed({
            if (s.rootInActiveWindow?.packageName?.toString() == paquet) suivi.avant?.takeIf { it != paquet }?.let { p ->
                runCatching { s.packageManager.getLaunchIntentForPackage(p)?.let { s.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
            suite()
        }, RETOUR_MS)
    }

    /** Faux : la page du fabricant n'existe pas ici. */
    fun ouvreDuDoigt(): Boolean {
        if (posee != null) return true
        val i = pageBoitier() ?: return false
        pose(volant = false)
        if (posee == null) return false
        parle = false
        return runCatching { s.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess.also { if (!it) retire() else { fil.removeCallbacks(tour); fil.postDelayed(tour, PAS_MS) } }
    }

    /** La page du boîtier, par son entrée du lanceur ou, sans elle, par son nom vu au test du 2 janvier. */
    private fun pageBoitier(): Intent? = runCatching {
        s.packageManager.getLaunchIntentForPackage(SuiviVolant.BOITIER) ?: s.packageManager.getPackageInfo(SuiviVolant.BOITIER, PackageManager.GET_ACTIVITIES).activities.orEmpty()
            .firstOrNull { it.exported && it.permission == null && it.name.endsWith("CanActivity") }?.let { Intent().setClassName(SuiviVolant.BOITIER, it.name) }
    }.getOrNull()

    /** La page d'Igor par-dessus celle de la voiture, qui reste ouverte dessous : c'est elle qui donne les valeurs. */
    fun pose(volant: Boolean) {
        if (posee != null) return
        ouvertA = maintenant(); attente = 0
        val r = RetourBord(volant, ouvertA)
        val f = FenetreVolant(s, { r.touche(maintenant()) }) {
            val route by RouteAutoradio.route.collectAsState()
            val heure by produceState(System.currentTimeMillis()) { while (true) { delay(1_000); value = System.currentTimeMillis() } }
            Planche { PageBord(route.bord, heure, TimeZone.getDefault(), ::ferme) }
        }
        if (runCatching { fenetres.addView(f.vue, parametres(WindowManager.LayoutParams.MATCH_PARENT, toucher = true)) }.isSuccess) { posee = f; retour = r } else f.finit()
    }

    private fun parametres(hauteur: Int, toucher: Boolean) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT, hauteur, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        // Jamais le clavier ni les touches : « retour » va à la page de la voiture, dessous.
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or if (toucher) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.BOTTOM }

    /** Une lecture de la page du fabricant, à nu (le test complet). */
    fun lit(suite: (Boolean) -> Unit) = lisTextes(SuiviVolant.BOITIER) { l ->
        val v = l?.let { LectureBord.lit(it, System.currentTimeMillis()) }
        if (v != null) { BoutonsVolant.lu.recoit(v); BoutonsVolant.recoit(v) }
        suite(v != null)
    }

    /** La lecture continue sous la page posée. */
    fun suite() { parle = true; tourne() }

    private fun tourne() {
        fil.removeCallbacks(tour)
        val depuis = maintenant() - ouvertA
        if (posee == null && attente == 0L) return
        if (attente > 0 && depuis > RECONNU_MS) { attente = 0; return }
        if (retour?.fini(maintenant()) == true) { ferme(); return }
        if (posee != null && retour?.let { !it.volantOuvert } == true && !parle && depuis > MUET_MS) {
            // La voiture ne dit rien : la page d'Igor seule, dans Igor.
            val dansIgor = suivi.avant == s.packageName
            ferme { if (dansIgor) BoutonsVolant.demande(DemandeAutoradio.Bord) }
            return
        }
        lisTextes(SuiviVolant.BOITIER) { l ->
            val v = l?.let { LectureBord.lit(it, System.currentTimeMillis()) }
            if (v != null) {
                parle = true
                if (attente > 0) pose(volant = true)
                BoutonsVolant.lu.recoit(v); BoutonsVolant.recoit(v)
            }
            fil.removeCallbacks(tour); fil.postDelayed(tour, PAS_MS)
        }
    }

    /** La page de la voiture se ferme d'abord, celle d'Igor ensuite : on ne la voit pas passer. */
    fun ferme(suite: () -> Unit = {}) {
        if (posee == null || retour == null) return
        retour = null; fil.removeCallbacks(tour)
        ressort(SuiviVolant.BOITIER, suite)
        fil.postDelayed({ retire() }, RETRAIT_MS)
    }

    fun retire() {
        fil.removeCallbacks(tour)
        attente = 0; retour = null
        posee?.let { f -> posee = null; runCatching { fenetres.removeViewImmediate(f.vue) }; f.finit() }
    }

    private fun message(texte: String) {
        val f = FenetreVolant(s, {}) { MessageVolant(texte) }
        val haut = (140 * s.resources.displayMetrics.density).toInt()
        if (runCatching { fenetres.addView(f.vue, parametres(haut, toucher = false)) }.isSuccess) fil.postDelayed({ runCatching { fenetres.removeViewImmediate(f.vue) }; f.finit() }, MESSAGE_MS) else f.finit()
    }

    fun finit() { retire() }

    private companion object {
        const val PAS_MS = 500L; const val RECONNU_MS = 1_500L; const val SECOND_MS = 1_500L; const val MUET_MS = 3_000L
        const val RETOUR_MS = 700L; const val RETRAIT_MS = 250L; const val MESSAGE_MS = 3_000L
    }
}

/** Une vue Compose dans une fenêtre du service, qui n'est pas une activité. */
private class FenetreVolant(ctx: Context, touche: () -> Unit, contenu: @Composable () -> Unit) : SavedStateRegistryOwner {
    private val vie = LifecycleRegistry(this)
    private val garde = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = vie
    override val savedStateRegistry: SavedStateRegistry get() = garde.savedStateRegistry
    val vue: View = object : FrameLayout(ctx) {
        override fun dispatchTouchEvent(e: MotionEvent): Boolean { touche(); return super.dispatchTouchEvent(e) }
    }.also { v ->
        garde.performRestore(Bundle())
        vie.currentState = Lifecycle.State.RESUMED
        v.setViewTreeLifecycleOwner(this); v.setViewTreeSavedStateRegistryOwner(this)
        v.addView(ComposeView(ctx).apply { setContent { SocleIgor(contenu = contenu) } })
    }
    fun finit() { vie.currentState = Lifecycle.State.DESTROYED }
}
