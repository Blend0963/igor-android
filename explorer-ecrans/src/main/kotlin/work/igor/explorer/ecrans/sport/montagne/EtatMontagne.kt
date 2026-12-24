package work.igor.explorer.ecrans.sport.montagne

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.igor.commun.explorer.PointGeo
import work.igor.commun.sport.montagne.CadrageMontagne
import work.igor.commun.sport.montagne.CadreScene
import work.igor.commun.sport.montagne.CameraMontagne
import work.igor.commun.sport.montagne.ImageMontagne
import work.igor.commun.sport.montagne.PointEcran
import work.igor.commun.sport.montagne.SceneSport
import work.igor.commun.sport.montagne.SourceMontagne
import work.igor.commun.sport.montagne.Terrain
import work.igor.commun.sport.montagne.TraceScene
import work.igor.commun.sport.montagne.VolMontagne
import java.util.concurrent.ConcurrentHashMap

/** Où en est la montagne. [SANS_RELIEF] : la maison ne donne pas le relief ; [REFUSEE] : ce téléphone ne sait pas la dessiner. */
enum class PhaseMontagne { ATTENTE, PRETE, SANS_RELIEF, REFUSEE }

/** Pour les captures : un terrain et ses départs déjà là, et de quoi en peindre l'image, sans fil ni OpenGL. */
class MontagneFigee(val terrain: Terrain, val departs: List<work.igor.commun.explorer.DepartCourse>, val peint: (ImageMontagne) -> ImageBitmap?)

val LocalMontagneFigee = staticCompositionLocalOf<MontagneFigee?> { null }

/** La montagne d'Igor Sport (croquis 207) : une seule pour toutes les pages, qui vont chacune y montrer leur scène. */
class EtatMontagne(val source: SourceMontagne) {
    var phase by mutableStateOf(PhaseMontagne.ATTENTE)
        private set
    var image by mutableStateOf<ImageMontagne?>(null)
        internal set
    /** Change à chaque vol : ce qui le fait avancer repart. */
    internal var envol by mutableIntStateOf(0)
        private set
    private val vol = VolMontagne()
    private val traces = ConcurrentHashMap<String, TraceScene>()

    /** Il y a quelque chose à voir ; sinon l'écran garde la carte. */
    val visible: Boolean get() = image != null && phase != PhaseMontagne.REFUSEE
    val impossible: Boolean get() = phase == PhaseMontagne.REFUSEE || (phase == PhaseMontagne.SANS_RELIEF && image == null)

    internal suspend fun va(s: SceneSport, c: CadreScene, reduit: Boolean) {
        if (phase == PhaseMontagne.REFUSEE) return
        val e = s.emprise(image?.terrain?.emprise) ?: return
        val t = source.pret(e) ?: source.terrain(e)
        if (t == null) { phase = PhaseMontagne.SANS_RELIEF; return }
        val i = withContext(Dispatchers.Default) { if (traces.size > 60) traces.clear(); s.image(t, c, traces) }
        phase = PhaseMontagne.PRETE
        val dessin = s.dessin
        withFrameMillis { h -> if (dessin != null) vol.va(i, h, reduit, dessin = dessin) else vol.va(i, h, reduit); image = vol.image }
        envol++
    }

    internal suspend fun vole() { while (vol.encore) withFrameMillis { image = vol.avance(it) } }

    fun refuse() { phase = PhaseMontagne.REFUSEE }

    /** Le doigt la tourne ([dx], [dy] en dp). */
    fun tourne(dx: Float, dy: Float) {
        vol.arrete()
        vol.image?.let { val n = it.copy(vue = CadrageMontagne.tourne(it.vue, dx, dy)); vol.tiens(n); image = n }
    }

    /** Elle regarde le nord (le bouton de la boussole). */
    fun auNord() { vol.arrete(); vol.image?.let { val n = it.copy(vue = it.vue.copy(a = 0f)); vol.tiens(n); image = n } }

    val cap: Float get() = image?.vue?.a ?: 0f
    /** La relecture : la trace se redessine jusqu'à [avance] (0 à 1), la montagne tourne doucement autour d'elle. */
    fun relis(depart: Float, avance: Float) { vol.arrete(); vol.image?.let { val n = it.copy(vue = it.vue.copy(a = depart + 1.1f * avance), prog = avance.coerceIn(.001f, 1f)); vol.tiens(n); image = n } }
    /** Après la relecture ou le doigt : la montagne revient à la scène de la page. */
    suspend fun revient(reduit: Boolean) { val b = vol.but ?: return; withFrameMillis { vol.va(b, it, reduit); image = vol.image }; envol++ }
}

/** Où tombent à l'écran (dp) les lieux et la trace de l'image [i]. */
class PlacesMontagne(private val i: ImageMontagne, largeur: Float, hauteur: Float) {
    private val camera = CameraMontagne(i.terrain, i.vue, largeur, hauteur)
    /** Un vrai lieu ; null : il n'est pas sur ce bloc. */
    fun lieu(p: PointGeo): PointEcran? {
        val e = i.terrain.emprise
        if (!e.contient(p)) return null
        return camera.ecran(e.x(p).toFloat(), e.y(p).toFloat())
    }
    /** Le point de la trace à la part [t] de sa longueur. */
    fun surLaTrace(t: Float): PointEcran? = i.trace?.trace?.point(t.coerceIn(0f, 1f))?.let { (x, y) -> camera.ecran(x, y) }
    fun altitude(t: Float): Float? = i.trace?.trace?.point(t.coerceIn(0f, 1f))?.let { (x, y) -> i.terrain.hauteur(x, y) }
}

/** Mène la montagne à la scène de la page ; sans scène, elle reste où elle est. */
@Composable
fun SuisLaScene(m: EtatMontagne, scene: SceneSport?, cadre: CadreScene) {
    val figee = LocalMontagneFigee.current
    if (figee != null) { remember(scene?.cle, cadre, figee) { m.image = scene?.takeIf { it.emprise(figee.terrain.emprise) != null }?.image(figee.terrain, cadre) }; return }
    val reduit = work.igor.theme.animationsReduites()
    LaunchedEffect(m, scene?.cle, cadre) { scene?.let { m.va(it, cadre, reduit) } }
    LaunchedEffect(m, m.envol) { m.vole() }
}

/** La montagne elle-même, sur toute la place de l'écran ; ses pages se posent dessus. */
@Composable
fun Montagne(m: EtatMontagne, modifier: Modifier = Modifier) {
    val i = m.image ?: return
    val figee = LocalMontagneFigee.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (figee != null) { remember(i) { figee.peint(i) }?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }; return@BoxWithConstraints }
        val contexte = LocalContext.current; val densite = LocalDensity.current.density
        AndroidView(factory = { VueGlMontagne(contexte, densite) { m.refuse() } }, update = { it.montre(i) }, modifier = Modifier.fillMaxSize())
    }
}
