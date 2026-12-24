package work.igor.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInspectionMode
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * La règle des volets : jamais de place vide sous ce qu'ils portent. Un volet a au plus la hauteur prévue ; quand son contenu
 * est plus court, il s'y ajuste. Ce contenu change (une liste arrive, un choix se vide) : le volet y va en douceur. La hauteur
 * prévue change (un doigt, le volet qui monte) : il la suit sans retard.
 */
class CalculVolet {
    private var cible = -1; private var bornee = false
    private var depart = 0
    /** Ce qui se voit maintenant (px) ; -1 avant la première mesure. */
    var affiche = -1; private set

    /**
     * [contenu] : la hauteur mesurée, [borne] au plus. [part] : où en est le mouvement (1 : fini). Rend la hauteur à montrer ;
     * [relance] est appelé quand un mouvement commence, qui part de 0.
     */
    fun hauteur(contenu: Int, borne: Int, part: Float, anime: Boolean, relance: () -> Unit): Int {
        val plein = contenu >= borne
        var p = part
        if (cible >= 0 && contenu != cible && !(plein && bornee) && anime) { depart = affiche; p = 0f; relance() }
        cible = contenu; bornee = plein
        affiche = (if (p >= 1f) contenu else (depart + (contenu - depart) * p).roundToInt()).coerceAtMost(borne)
        return affiche
    }
}

/** La hauteur d'un volet qui épouse son contenu ([epouse]) ; à garder tant que le volet est là, quoi qu'il porte. */
class HauteurVolet internal constructor(private val portee: CoroutineScope, private val ms: Int) {
    private val calcul = CalculVolet()
    private val part = Animatable(1f)
    private var mouvement: Job? = null
    private var attend = false
    internal var anime = true
    /** Ce que le contenu demande (px) ; [ENTIER] : au moins toute la place prévue. */
    var contenu by mutableIntStateOf(ENTIER); internal set
    /** Ce qui se voit (px). */
    var affiche by mutableIntStateOf(-1); internal set

    internal fun mesure(n: Int, borne: Int): Int {
        contenu = if (n >= borne) ENTIER else n
        val vu = part.value
        affiche = calcul.hauteur(n, borne, if (attend) 0f else vu, anime) {
            attend = true; mouvement?.cancel()
            mouvement = portee.launch { part.snapTo(0f); attend = false; part.animateTo(1f, tween(ms, easing = COURBE)) }
        }
        return affiche
    }

    companion object {
        const val ENTIER = Int.MAX_VALUE
        private val COURBE = CubicBezierEasing(.2f, .8f, .3f, 1f)
    }
}

/** [fige] : une capture, où rien ne bouge. */
@Composable
fun rememberHauteurVolet(ms: Int = 420, fige: Boolean = false): HauteurVolet {
    val portee = rememberCoroutineScope()
    val h = remember { HauteurVolet(portee, ms) }
    h.anime = !fige && !animationsReduites() && !LocalInspectionMode.current
    return h
}

/**
 * Le corps d'un volet : aussi haut que son contenu, jamais plus que sa place. [plafond] (px) : la plus grande hauteur que ce
 * volet peut prendre, quand sa place du moment est plus petite (il se tire vers le haut) ; le contenu y est mesuré une fois
 * pour toutes, ce qui dépasse est caché par le bord du volet.
 */
fun Modifier.epouse(h: HauteurVolet, plafond: Int? = null): Modifier = layout { m, c ->
    val borne = (plafond ?: c.maxHeight).coerceAtLeast(0)
    val p = m.measure(c.copy(minHeight = 0, maxHeight = borne))
    val vu = h.mesure(p.height, borne).coerceIn(0, c.maxHeight)
    layout(p.width, vu) { p.place(0, 0) }
}
