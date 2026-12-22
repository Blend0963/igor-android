package work.igor.telephone

import work.igor.theme.fondEcran
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.DeviceMessage
import work.igor.commun.DeviceRules
import work.igor.commun.RetourMur
import work.igor.commun.explorer.PointGeo

/**
 * Le retour à la maison sur le mur, côté tablette : le message `retour` du site ([RetourMur]) montre le tracé seul,
 * plein écran par-dessus le tableau, [RetourMur.DUREE_MS] ; un toucher le ferme. Jamais sur le téléphone ni
 * l'autoradio ([DeviceRules.retourMur]). Rien n'est gardé : le tracé ne vit qu'en mémoire, le temps d'être montré.
 */
object RetourMurTablette {
    private val main = Handler(Looper.getMainLooper())
    private val _trace = MutableStateFlow<List<PointGeo>?>(null)
    val trace: StateFlow<List<PointGeo>?> = _trace.asStateFlow()
    private val fin = Runnable { _trace.value = null }

    /** [siteNow] : l'heure du site, pour juger le message frais (5 minutes au plus). */
    fun recu(ctx: Context, m: DeviceMessage, siteNow: Long) {
        val t = m.trace ?: return
        if (!DeviceRules.retourMur(Store(ctx.applicationContext).role) || !RetourMur.frais(m.at, siteNow)) return
        main.post {
            main.removeCallbacks(fin)
            _trace.value = t
            main.postDelayed(fin, RetourMur.DUREE_MS)
        }
    }

    fun ferme() = main.post { main.removeCallbacks(fin); _trace.value = null }
}

/** Le tracé seul : un trait d'Igor sur le fond, sans carte, sans chiffre, le départ et l'arrivée marqués. */
@Composable
fun RetourMurVue(points: List<PointGeo>, onFerme: () -> Unit) {
    Box(Modifier.fillMaxSize().background(fondEcran()).pointerInput(Unit) { detectTapGestures { onFerme() } }) {
        Canvas(Modifier.fillMaxSize()) {
            val marge = minOf(size.width, size.height) * 0.12f
            val p = RetourMur.projette(points, size.width, size.height, marge)
            if (p.size < 2) return@Canvas
            val chemin = Path().apply {
                moveTo(p[0].first, p[0].second)
                p.drop(1).forEach { (x, y) -> lineTo(x, y) }
            }
            val epais = minOf(size.width, size.height) * 0.012f
            drawPath(chemin, IgorColors.cyan.copy(alpha = 0.25f), style = Stroke(epais * 3, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(chemin, IgorColors.cyan, style = Stroke(epais, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(IgorColors.pale, epais * 1.6f, Offset(p.first().first, p.first().second))
            drawCircle(IgorColors.texte, epais * 2.2f, Offset(p.last().first, p.last().second))
        }
    }
}
