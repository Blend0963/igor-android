package work.igor.telephone.musique

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import work.igor.commun.DeviceRules
import work.igor.telephone.AppLock
import work.igor.telephone.Connection
import work.igor.telephone.MainActivity
import work.igor.telephone.Orders
import work.igor.telephone.Store
import work.igor.telephone.Unlock
import work.igor.telephone.installeFonduDemarrage
import work.igor.telephone.page205.musique.MusiqueSeule
import work.igor.telephone.poseIgor
import work.igor.voiture.ecrans.musique.VueMusique

/** Qui a l'application « Musique » : un téléphone appairé ; ailleurs, son icône ouvre Igor (l'appairage, la tablette, l'autoradio). */
object ReglesAppMusique { fun ici(appaire: Boolean, role: String?, vues: Boolean): Boolean = appaire && !vues && !DeviceRules.fillsScreen(role) }

/**
 * « Musique », une application à part dans le lanceur et les applications récentes : la page Musique seule, derrière le même
 * verrou qu'Igor. La notification de lecture et la carte du système mènent ici, sur ce qui joue ([ouvre]). « Retour » la quitte.
 */
class MusiqueActivity : FragmentActivity() {
    private val musique by lazy { MusiqueTelephone.duSite(applicationContext) }
    private var verrouillee by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installeFonduDemarrage(this)
        if (Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        if (renvoie()) return
        if (savedInstanceState == null) recoit(intent)
        Connection.start(this)
        poseIgor { if (verrouillee) Unlock { verrouillee = false } else { MusiqueSeule(musique); Reconnu() } }
    }

    /** « Ouvrir avec Igor », une fois le verrou passé. */
    @Composable private fun Reconnu() {
        val x by OuvrirAvecIgor.demande.collectAsState()
        LaunchedEffect(x) { x?.let { d -> val e = musique.etat; OuvrirAvecIgor.demande.value = null; if (!d.fraiche(android.os.SystemClock.elapsedRealtime())) return@let; musique.montreLecture(); e.avis = null; lifecycleScope.launch { OuvrirAvecIgor.joue(musique, d.titre) } } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); recoit(intent) }

    private fun recoit(i: Intent?) {
        if (i?.getBooleanExtra(EXTRA_LECTURE, false) == true) musique.montreLecture()
        if (i?.getBooleanExtra(EXTRA_RECHERCHE, false) == true) musique.montreRecherche()
    }

    override fun onStart() {
        super.onStart()
        Orders.visible.incrementAndGet()
        AppLock.back(this)
        verrouillee = AppLock.mustAsk(this)
        // L'appareil a pu être oublié entre-temps.
        renvoie()
    }

    override fun onStop() {
        if (Orders.visible.decrementAndGet() == 0) AppLock.away()
        super.onStop()
    }

    private fun renvoie(): Boolean {
        val s = Store(applicationContext)
        if (isFinishing || ReglesAppMusique.ici(s.saved != null, s.role, s.vues)) return isFinishing
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finishAndRemoveTask()
        return true
    }

    companion object {
        private const val EXTRA_LECTURE = "igor.musique.lecture"
        private const val EXTRA_RECHERCHE = "igor.musique.recherche"
        fun intention(ctx: Context): Intent = Intent(ctx, MusiqueActivity::class.java).putExtra(EXTRA_LECTURE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Ouvre « Musique » sur ce qui joue, fermée ou déjà ouverte. */
        fun ouvre(ctx: Context): PendingIntent = PendingIntent.getActivity(
            ctx, 27, intention(ctx), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** Ouvre « Musique » sur sa recherche (le widget Musique). */
        fun cherche(ctx: Context): PendingIntent = PendingIntent.getActivity(
            ctx, 28, Intent(ctx, MusiqueActivity::class.java).putExtra(EXTRA_RECHERCHE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** La page de ce qui joue, quel que soit l'âge d'Igor. */
internal fun MusiqueTelephone.montreLecture() { val p = partout; if (p != null) p.montre(etat, PageMusiqueTel.Lecture) else etat.montre(VueMusique.Lecture) }

/** La recherche, prête à écrire, depuis la bibliothèque. */
internal fun MusiqueTelephone.montreRecherche() { val p = partout; if (p != null) p.montre(etat, PageMusiqueTel.Bibliotheque) else etat.montre(VueMusique.Bibliotheque); etat.ouvreRecherche(clavier = false) }
