package work.igor.telephone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.provider.Settings
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot
import kotlin.math.max

/*
 * Croquis 74, 3.4 « La paupière d'abord » : l'habillage d'ouverture de l'application. L'œil de l'icône cligne, descend
 * dans la barre « Demander à Igor », puis une onde légère part de la barre et éveille l'accueil (du plus proche au plus
 * loin). Les durées sont dans [SpecOuverture]. Dessin simple (un voile qui recule depuis la barre, l'œil, une onde
 * rouge discrète). Non essayé sur un vrai téléphone.
 */

/** La place de la barre « Demander à Igor » (fractions de l'écran) : l'œil y descend, l'onde en part. */
private const val BARRE_X = 0.12f
private const val BARRE_Y = 0.935f

/**
 * L'habillage d'ouverture, par-dessus l'accueil. [ms] : le temps depuis que l'application a la main ; [reduit] :
 * mouvements réduits (un simple fondu).
 */
@Composable
fun OuvertureApp(ms: Long, reduit: Boolean = false, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        if (reduit) { dessineReduit(ms); return@Canvas }
        dessine(ms)
    }
}

private fun DrawScope.dessine(ms: Long) {
    val bx = size.width * BARRE_X
    val by = size.height * BARRE_Y
    val maxDist = hypot(size.width, size.height)
    val onde = SpecOuverture.onde(ms)
    // Le voile sombre recule depuis la barre au passage de l'onde : dedans, l'accueil paraît ; dehors, il est encore éteint.
    val dark = IgorColors.fond.copy(alpha = 0.96f)
    val f = onde.coerceIn(0f, 1f)
    drawRect(
        Brush.radialGradient(
            colorStops = arrayOf(0f to Color.Transparent, max(0f, f - 0.08f) to Color.Transparent, f to dark, 1f to dark),
            center = Offset(bx, by), radius = maxDist,
        ),
    )
    // Une onde rouge discrète au front.
    if (onde > 0f && onde < 1f) {
        val r = onde * maxDist
        drawCircle(
            Brush.radialGradient(
                colorStops = arrayOf(0f to Color.Transparent, 0.8f to IgorColors.rouge.copy(alpha = 0.07f), 1f to Color.Transparent),
                center = Offset(bx, by), radius = r + 40f,
            ),
            radius = r + 40f, center = Offset(bx, by),
        )
    }
    // L'œil : au milieu, cligne, puis descend dans la barre.
    val d = descenteFrac(ms)
    val ex = lerp(size.width / 2, bx, d)
    val ey = lerp(size.height / 2, by, d)
    val taille = lerp(106f, 26f, d) // l'icône du démarrage (D_SPLASH) → l'œil de la barre
    oeilTelephone(ex, ey, taille, SpecOuverture.clin(ms), 1f)
}

private fun DrawScope.dessineReduit(ms: Long) {
    val a = 1f - SpecOuverture.partReduite(ms)
    if (a <= 0.01f) return
    drawRect(IgorColors.fond.copy(alpha = 0.9f * a))
    oeilTelephone(size.width * BARRE_X, size.height * BARRE_Y, 26f, 1f, a)
}

private fun descenteFrac(ms: Long): Float = SpecOuverture.descente(ms)

/** L'œil d'Igor du téléphone (anneau 0,14, pupille 0,18), avec une paupière ([lid] 0 = fermé, un trait ; 1 = ouvert). */
private fun DrawScope.oeilTelephone(cx: Float, cy: Float, taille: Float, lid: Float, alpha: Float) {
    val d = taille.dp.toPx()
    if (alpha <= 0.01f) return
    if (lid < 0.04f) {
        val ep = max(2f.dp.toPx(), d * 0.08f)
        val w = d * 0.9f
        drawRoundRect(
            IgorColors.rouge.copy(alpha = alpha), topLeft = Offset(cx - w / 2, cy - ep / 2), size = Size(w, ep),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(ep / 2),
        )
        return
    }
    val ry = max(0.3f, d * 0.5f * lid)
    val forme = Path().apply { addOval(Rect(Offset(cx - d / 2, cy - ry), Size(d, ry * 2))) }
    val ring = d * 0.14f
    clipPath(forme) {
        drawCircle(IgorColors.rouge.copy(alpha = alpha), radius = d / 2 - ring / 2, center = Offset(cx, cy), style = Stroke(ring))
        drawCircle(IgorColors.rouge.copy(alpha = alpha), radius = d * 0.18f, center = Offset(cx, cy))
    }
}

private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k.coerceIn(0f, 1f)

/**
 * L'orchestrateur : l'accueil [contenu] dessous, l'habillage d'ouverture par-dessus tant qu'il dure. [reduit] :
 * mouvements réduits. [onFini] : l'habillage s'est retiré.
 */
@Composable
fun OuvertureAppOverlay(reduit: Boolean = false, onFini: () -> Unit = {}, contenu: @Composable () -> Unit) {
    val t0 = remember { System.currentTimeMillis() }
    var ms by remember { mutableLongStateOf(0L) }
    var fini by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val fin = if (reduit) SpecOuverture.REDUIT_DUREE else SpecOuverture.DUREE
        while (!fini) {
            withFrameMillis { ms = System.currentTimeMillis() - t0 }
            if (ms >= fin) { fini = true; onFini() }
        }
    }
    Box(Modifier.fillMaxSize()) {
        contenu()
        if (!fini) OuvertureApp(ms, reduit)
    }
}

/**
 * L'habillage d'ouverture, posé par-dessus l'accueil déjà en place, joué une seule fois par lancement de l'application
 * (croquis 74, 3.4). [actif] : l'accueil est prêt (on ne joue pas sur un écran d'attente vide). « Mouvements réduits »
 * (réglage d'Android) le remplace par un simple fondu. À poser en dernier enfant, par-dessus le tableau du téléphone.
 */
@Composable
fun OuvertureAppUneFois(actif: Boolean, modifier: Modifier = Modifier) {
    if (!actif) return
    val ctx = LocalContext.current.applicationContext
    var jouer by remember { mutableStateOf(OuvertureUneFois.aJouer()) }
    if (!jouer) return
    val reduit = remember { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
    val t0 = remember { System.currentTimeMillis() }
    var ms by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val fin = if (reduit) SpecOuverture.REDUIT_DUREE else SpecOuverture.DUREE
        while (ms < fin) withFrameMillis { ms = System.currentTimeMillis() - t0 }
        jouer = false
    }
    if (jouer) OuvertureApp(ms, reduit, modifier)
}

/** Une seule fois par lancement : l'ouverture ne rejoue pas à chaque retour sur le tableau. */
private object OuvertureUneFois {
    private val restant = AtomicBoolean(true)
    fun aJouer(): Boolean = restant.getAndSet(false)
}
