package work.igor.fleches

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import work.igor.commun.explorer.guidage.Decompte
import work.igor.commun.explorer.guidage.DistanceFluide
import work.igor.commun.explorer.guidage.DistanceVive
import work.igor.commun.theme.Mouvement
import work.igor.theme.CourbeIgor

/** L'horloge du décompte : des millisecondes qui ne reculent pas. */
private fun horloge(): Long = System.nanoTime() / 1_000_000

/** L'horloge que les écrans donnent au décompte ; une image d'essai la fige, sinon le mètre montré dépendrait de la vitesse du banc. */
val LocalHorlogeDecompte = staticCompositionLocalOf<() -> Long> { ::horloge }

/**
 * Le décompte d'une distance à l'écran : le calcul ([Decompte]), la dernière position donnée et le texte montré. Un dessin
 * peut le partager avec le texte (le virage de l'autoradio) : le chiffre et le dessin avancent alors ensemble.
 */
class DistanceTenue(depart: DistanceVive?, private val horloge: () -> Long = ::horloge) {
    internal val decompte = Decompte()
    /** Le texte montré : il n'est réécrit que quand le mètre montré change. */
    internal val texte = mutableStateOf("")
    private var dernier: DistanceVive? = null
    private var cran = Long.MIN_VALUE

    // La première position est prise à la création : la première image montre déjà le bon mètre.
    init { depart?.let(::recoit) }

    /** La distance prolongée à l'instant (m) ; NaN tant qu'aucune position n'est connue. */
    fun metres(): Double = decompte.affichee(horloge())

    /** La même, négative une fois la manœuvre passée (le dessin du virage). */
    fun metresEtApres(): Double = decompte.prolongee(horloge())

    /** La manœuvre que le décompte suit ; null : aucune. */
    val cle: String? get() = dernier?.cle

    /** Rien ne bougera avant la prochaine position. */
    fun figee(): Boolean = decompte.fige(horloge())

    /** La vitesse du compteur (m/s), à chaque changement ; null : inconnue, celle des positions suffit. */
    fun allure(vitesse: Double?) = decompte.allure(vitesse, horloge())

    fun recoit(v: DistanceVive) {
        if (v == dernier) return
        dernier = v
        decompte.releve(v.cle, v.metres, v.vitesse, horloge())
        lis()
    }

    /** Relit le décompte ; ne fabrique une chaîne (et ne réveille l'écran) que si le mètre montré a changé. */
    internal fun lis() {
        val m = decompte.affichee(horloge())
        if (m.isNaN()) return
        val c = DistanceFluide.cran(m)
        if (c != cran) { cran = c; texte.value = DistanceFluide.texte(m) }
    }
}

/**
 * La distance du bandeau, qui décompte au mètre entre deux positions du GPS (croquis 176) : « 300 m », « 299 m »,
 * « 298 m »… Le calcul est celui de [Decompte] ; ici on ne fait que le lire à chaque image (téléphone) ou tous les
 * [pasMs] (l'autoradio : 33 ms, trente lectures par seconde au plus). Seul [contenu] est redessiné, et seulement quand
 * le mètre montré change. Sans [vive] (pas de guidage, mode dégradé), c'est [repli] tel quel ; si [vive] se retire
 * après un décompte (la consigne qui sort), le dernier mètre montré reste.
 */
@Composable
fun DistanceQuiDecompte(vive: DistanceVive?, repli: String, pasMs: Long = 0L, tenue: DistanceTenue = LocalHorlogeDecompte.current.let { h -> remember { DistanceTenue(vive, h) } }, contenu: @Composable (String) -> Unit) {
    // Chaque position recale le décompte, hors de la composition.
    LaunchedEffect(tenue, vive) { if (vive != null) tenue.recoit(vive) }
    LaunchedEffect(tenue, pasMs) {
        while (true) {
            // Arrêtée, ou sans position : rien ne bouge, on ne réveille pas l'écran à chaque image.
            if (tenue.figee()) delay(200) else if (pasMs > 0) delay(pasMs) else withFrameMillis { }
            tenue.lis()
        }
    }
    val montre = tenue.texte.value
    contenu(if (montre.isEmpty() || (vive == null && !tenue.decompte.suit)) repli else montre)
}

/** La même, quand on n'a que la distance en mètres (l'autoradio : la vitesse se déduit des distances reçues). */
@Composable
fun DistanceQuiDecompte(cle: String, metres: Int?, repli: String, pasMs: Long = PAS_AUTORADIO_MS, contenu: @Composable (String) -> Unit) =
    DistanceQuiDecompte(remember(cle, metres) { metres?.let { DistanceVive(cle, it.toDouble(), null) } }, repli, pasMs, contenu = contenu)

/**
 * Ce qui reste jusqu'à un point du trajet [cle] (la destination, une étape) : [loin] tel quel à partir du kilomètre, puis le
 * même décompte au mètre que la manœuvre, à [vitesse] m/s (null : lue sur les distances).
 */
@Composable
fun DistanceQuiReste(cle: String, metres: Double, vitesse: Double?, loin: String, pasMs: Long = 0L, contenu: @Composable (String) -> Unit) {
    if (metres >= 1000 || metres.isNaN()) contenu(loin) else DistanceQuiDecompte(DistanceVive(cle, metres, vitesse), loin, pasMs, contenu = contenu)
}

/** Sur l'autoradio, le décompte est lu trente fois par seconde au plus : chaque mètre se voit jusqu'à 110 km/h. */
const val PAS_AUTORADIO_MS = 33L

/**
 * Android demande-t-il de réduire les animations (« Supprimer les animations » : l'échelle des animations ou celle des
 * transitions à zéro) ? Le réglage est suivi : s'il change pendant que l'écran est ouvert, la réponse change aussi.
 */
@Composable
fun animationsReduitesSuivies(): Boolean {
    val ctx = LocalContext.current
    fun lis(): Boolean = runCatching {
        val r = ctx.contentResolver
        Settings.Global.getFloat(r, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f || Settings.Global.getFloat(r, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    val reduit = remember(ctx) { mutableStateOf(lis()) }
    DisposableEffect(ctx) {
        val guet = runCatching {
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) { reduit.value = lis() }
            }.also { g ->
                ctx.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, g)
                ctx.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.TRANSITION_ANIMATION_SCALE), false, g)
            }
        }.getOrNull()
        onDispose { guet?.let { runCatching { ctx.contentResolver.unregisterContentObserver(it) } } }
    }
    return reduit.value
}

/**
 * D'une manœuvre à la suivante (croquis 176) : quand [cle] change, l'ancienne consigne sort à gauche et la nouvelle
 * entre par la droite, en fondu (220 ms, 40 dp). Sans [glisse] (l'autoradio) : un fondu enchaîné de 160 ms, rien ne
 * bouge. Animations réduites (réglage d'Android) : un fondu court. Toujours sur la courbe d'Igor, la plaque qui
 * change de taille comprise (pas de ressort). Tant que [cle] ne change pas, le contenu se met à jour sans transition.
 */
@Composable
fun <T> EnchaineManoeuvres(etat: T, cle: (T) -> Any, modifier: Modifier = Modifier, glisse: Boolean = true, contenu: @Composable (T) -> Unit) {
    val reduit = animationsReduitesSuivies()
    val pas = with(LocalDensity.current) { 40.dp.roundToPx() }
    AnimatedContent(etat, modifier, transitionSpec = {
        val d = Mouvement.duree(if (glisse) Mouvement.ETAT_MS else Mouvement.FONDU_AUTO_MS, reduit)
        if (glisse && !reduit) {
            (fadeIn(tween(d, easing = CourbeIgor)) + slideInHorizontally(tween(d, easing = CourbeIgor)) { pas })
                .togetherWith(fadeOut(tween(d, easing = CourbeIgor)) + slideOutHorizontally(tween(d, easing = CourbeIgor)) { -pas })
        } else {
            fadeIn(tween(d, easing = CourbeIgor)).togetherWith(fadeOut(tween(d, easing = CourbeIgor)))
        }.using(SizeTransform(clip = false) { _, _ -> tween(d, easing = CourbeIgor) })
    }, contentKey = cle, label = "manœuvre") { contenu(it) }
}

/**
 * [ManoeuvreAnimee] pour l'autoradio (croquis 176) : d'une manœuvre à la suivante, l'ancienne flèche s'efface et la
 * nouvelle paraît dans un fondu enchaîné de 160 ms sur la courbe d'Igor, sans glissement. Mêmes paramètres, même dessin.
 */
@Composable
fun ManoeuvreEnFondu(
    picto: String, couleur: Color, taille: Dp, cle: Any, proche: Boolean, modifier: Modifier = Modifier, fond: Color = Color.Transparent,
    rang: Int? = null, angle: Int? = null, police: FontFamily? = null,
    etape: Color = CouleursFleches.violet, arrivee: Color = CouleursFleches.vert, plein: Boolean = false,
) {
    val reduit = animationsReduitesSuivies()
    Crossfade(FlecheMontree(picto, rang, angle, cle), modifier, tween(Mouvement.duree(Mouvement.FONDU_AUTO_MS, reduit), easing = CourbeIgor), label = "flèche") { f ->
        ManoeuvreAnimee(f.picto, couleur, taille, f.cle, proche && f.cle == cle, fond = fond, rang = f.rang, angle = f.angle, police = police, etape = etape, arrivee = arrivee, plein = plein)
    }
}

private data class FlecheMontree(val picto: String, val rang: Int?, val angle: Int?, val cle: Any)
