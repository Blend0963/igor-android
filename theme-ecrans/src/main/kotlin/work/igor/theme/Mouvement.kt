package work.igor.theme

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import work.igor.commun.theme.Mouvement

/** La courbe unique du croquis 176 : départ vif, arrivée douce. */
val CourbeIgor = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** Le réglage « supprimer les animations » d'Android (l'échelle des animations à zéro), lu dans [ctx]. */
fun animationsSupprimees(ctx: android.content.Context): Boolean =
    runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) == 0f

/** Impose la réponse de [animationsReduites] (les essais, les captures) ; null : le réglage d'Android. */
val LocalAnimationsReduites = androidx.compose.runtime.compositionLocalOf<Boolean?> { null }

/** Vrai quand Android demande de réduire les animations (échelle des animations à zéro) : tout devient un fondu court. */
@Composable
fun animationsReduites(): Boolean {
    LocalAnimationsReduites.current?.let { return it }
    val ctx = LocalContext.current
    return remember(ctx) { animationsSupprimees(ctx) }
}

/** Une animation d'Igor de [ms] millisecondes (une des durées de [Mouvement]), sur [CourbeIgor]. */
fun <T> mouvement(ms: Int, reduit: Boolean = false): AnimationSpec<T> = tween(Mouvement.duree(ms, reduit), easing = CourbeIgor)

/** Un mouvement d'Igor de [ms], ou rien du tout quand Android demande de supprimer les animations ([reduit]). */
fun <T> mouvementOuRien(ms: Int, reduit: Boolean): androidx.compose.animation.core.FiniteAnimationSpec<T> =
    if (reduit) androidx.compose.animation.core.snap() else tween(ms, easing = CourbeIgor)

/** Une part (de 0 à 1, ou un rang) qui rejoint [cible] en [ms] : l'interrupteur qui roule, la pastille qui glisse. */
@Composable
fun partGlissante(cible: Float, ms: Int = Mouvement.ETAT_MS): androidx.compose.runtime.State<Float> =
    androidx.compose.animation.core.animateFloatAsState(cible, mouvementOuRien(ms, animationsReduites()), label = "part")

/**
 * La pastille d'un sélecteur (croquis 176 : « la pastille glisse d'un choix à l'autre au fond du creux, au lieu de
 * sauter », 220 ms). À poser sur la rangée des choix, tous de même largeur et séparés de [ecart] : la pastille est
 * dessinée dessous, de la largeur d'un choix, à [margeV] du haut et du bas. [position] : pour une capture, le rang
 * (fractionnaire) où la figer ; sinon elle rejoint [choisi].
 */
@Composable
fun Modifier.pastilleGlissante(
    choisi: Int, nombre: Int, couleur: androidx.compose.ui.graphics.Color, rayon: androidx.compose.ui.unit.Dp,
    ecart: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f), margeV: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f), position: Float? = null,
): Modifier {
    val rang = if (position != null) remember(position) { androidx.compose.runtime.mutableFloatStateOf(position) } else partGlissante(choisi.toFloat())
    return this.then(Modifier.drawBehindPastille(nombre, couleur, rayon, ecart, margeV) { rang.value })
}

private fun Modifier.drawBehindPastille(
    nombre: Int, couleur: androidx.compose.ui.graphics.Color, rayon: androidx.compose.ui.unit.Dp, ecart: androidx.compose.ui.unit.Dp, margeV: androidx.compose.ui.unit.Dp, rang: () -> Float,
): Modifier = drawBehind {
    if (nombre <= 0) return@drawBehind
    val (x, l) = Mouvement.pastille(rang(), nombre, size.width, ecart.toPx())
    val m = margeV.toPx()
    drawRoundRect(couleur, androidx.compose.ui.geometry.Offset(x, m), androidx.compose.ui.geometry.Size(l, size.height - 2 * m), androidx.compose.ui.geometry.CornerRadius(rayon.toPx()))
}

/**
 * La bille d'un interrupteur qui ROULE (croquis 176, 220 ms), sans rien demander à la machine au repos : la bille est
 * posée là où elle doit être pour [allume] (comme avant), et ce modificateur ne fait que la décaler pendant qu'elle roule,
 * sur [course] (la distance entre ses deux places). Une translation seule : ni mesure, ni recomposition, ni dessin refait
 * (bon aussi pour l'autoradio). Au repos, les pixels sont ceux d'avant.
 */
@Composable
fun Modifier.billeQuiRoule(allume: Boolean, course: androidx.compose.ui.unit.Dp): Modifier {
    val part = partGlissante(if (allume) 1f else 0f)
    val cible = if (allume) 1f else 0f
    return graphicsLayer { translationX = (part.value - cible) * course.toPx() }
}

/** Les places des choix d'un sélecteur dont les largeurs diffèrent : chaque choix y inscrit la sienne ([placeDeChoix]). */
class PlacesChoix { internal val places = androidx.compose.runtime.mutableStateMapOf<Int, Pair<Float, Float>>() }

/** Ce choix (le [rang]-ième) dit où il est dans la rangée, pour [pastilleSuivie]. */
fun Modifier.placeDeChoix(places: PlacesChoix, rang: Int): Modifier = onPlaced { c ->
    val place = c.positionInParent().x to c.size.width.toFloat()
    if (places.places[rang] != place) places.places[rang] = place
}

/**
 * La pastille d'un sélecteur dont les choix n'ont pas la même largeur (croquis 176) : elle glisse du choix quitté au
 * choix pris et s'ajuste à sa largeur en chemin (220 ms). À poser sur la rangée ; [dessin] peint la pastille dans le
 * rectangle donné (un aplat, un relief). Au repos elle est exactement sur le choix.
 */
@Composable
fun Modifier.pastilleSuivie(places: PlacesChoix, choisi: Int, nombre: Int, dessin: DrawScope.(x: Float, largeur: Float) -> Unit): Modifier {
    val rang = partGlissante(choisi.toFloat())
    return drawBehind {
        val liste = (0 until nombre).map { places.places[it] ?: return@drawBehind }
        val (x, l) = Mouvement.pastilleEntre(rang.value, liste) ?: return@drawBehind
        dessin(x, l)
    }
}

/** Une valeur qui rejoint [cible] en [ms] (la jauge d'une tuile qui se remplit) ; elle part de [cible] : rien ne bouge à l'ouverture. */
@Composable
fun valeurGlissante(cible: Float, ms: Int = Mouvement.ETAT_MS): androidx.compose.runtime.State<Float> = partGlissante(cible, ms)

/**
 * Le verre d'une tuile qui s'allume ou s'éteint (croquis 176) : [verre] au repos, et le fondu du relief au verre (220 ms)
 * quand [allume] change, c'est-à-dire quand la maison a confirmé l'état. Avec les animations supprimées : d'un coup.
 */
@Composable
fun Modifier.verreVivant(rayon: androidx.compose.ui.unit.Dp, allume: androidx.compose.ui.graphics.Color?, matiere: Matiere = Matiere.Igor): Modifier {
    val part = partGlissante(if (allume != null) 1f else 0f)
    // La couleur du verre qui s'en va, tant qu'il n'est pas parti.
    val derniere = remember { arrayOf(allume) }
    if (allume != null) derniere[0] = allume
    val couleur = allume ?: derniere[0] ?: return verre(rayon, null, matiere)
    return verreEntreDeux(rayon, couleur, part.value, matiere)
}

/**
 * Le retour haptique d'Igor (croquis 176) : de petites vibrations fournies par Android, sans permission, par UN seul
 * point d'entrée. Elles suivent le réglage « retour tactile » du téléphone (Android s'en charge : on ne le contourne
 * jamais) et ne font rien sur un appareil sans vibreur (l'autoradio). Jamais décoratives : chacune répond à un geste ou
 * confirme un résultat. Quel motif pour quel geste : [MotifRetour].
 */
class Retour(private val vue: View) {
    /** L'appareil a-t-il un vibreur ? Lu une fois (l'autoradio n'en a pas : rien n'est même demandé à Android). */
    private val vibreur: Boolean by lazy { aUnVibreur(vue.context) }
    internal fun joue(geste: MotifRetour.Geste) {
        val constante = MotifRetour.constante(geste, Build.VERSION.SDK_INT, vibreur) ?: return
        runCatching { vue.performHapticFeedback(constante) }
    }

    /**
     * Un appui. Les boutons, tuiles et onglets n'ont PAS à le demander : [AppuiIgor] joue leur coup tout seul. Pour
     * un toucher qui ne passe pas par un `clickable` (la carte).
     */
    fun appui() = joue(MotifRetour.Geste.APPUI)
    /** Un appui long qui vient d'être reconnu (la feuille d'options s'ouvre). */
    fun appuiLong() = joue(MotifRetour.Geste.APPUI_LONG)
    /** Un cran d'un curseur ou d'une roue, sous le doigt. */
    fun cran() = joue(MotifRetour.Geste.CRAN)
    /** La butée d'un curseur, ou un interrupteur qui arrive au bout de sa course. */
    fun bascule() = joue(MotifRetour.Geste.BUTEE)
    /** Quelque chose s'allume, ou Igor se met à écouter : un coup franc. */
    fun allume() = joue(MotifRetour.Geste.ALLUME)
    /** Quelque chose s'éteint, ou Igor a compris la phrase : le même coup, plus doux. */
    fun eteint() = joue(MotifRetour.Geste.ETEINT)
    /** La maison a confirmé (l'état demandé est arrivé) ou une action importante est faite. */
    fun confirme() = joue(MotifRetour.Geste.CONFIRME)
    /** Refus : code faux, ordre refusé. Rien avant Android 11, plutôt qu'une vibration qui dirait « oui ». */
    fun refus() = joue(MotifRetour.Geste.REFUS)

}

/**
 * Une barre sous le doigt (intensité, chaleur, couleur, volume, vitesse, consigne…) : un cran tous les cinq pour cent, un
 * coup plus net aux deux bouts, un seul coup pour un toucher, et RIEN au lâcher. Un glissé très rapide ne fait pas un
 * bourdonnement : jamais deux crans à moins de [ECART_MS] l'un de l'autre.
 */
class CransBarre internal constructor(private val joue: (MotifRetour.Geste) -> Unit, private val horloge: () -> Long = { System.nanoTime() / 1_000_000 }) {
    constructor(retour: Retour) : this(retour::joue)
    private var place = Float.NaN
    private var dernier = Long.MIN_VALUE / 2
    /** L'écart entre deux crans, en part de la barre : cinq pour cent, sauf un réglage qui a le sien (un demi-degré de consigne). */
    var pas = PAS

    /** La barre a bougé d'elle-même (la maison a répondu) : sa nouvelle place, sans rien jouer. */
    fun pose(part: Float) { place = part.coerceIn(0f, 1f) }

    /** Le doigt a touché la barre sans glisser. */
    fun touche() = joue(MotifRetour.Geste.APPUI)

    /** Le doigt glisse jusqu'à [part] (de 0 à 1). */
    fun glisse(part: Float) {
        val apres = part.coerceIn(0f, 1f); val avant = place
        place = apres
        if (avant.isNaN()) return
        if (Mouvement.buteeAtteinte(avant, apres)) { dernier = horloge(); joue(MotifRetour.Geste.BUTEE) }
        else if (Mouvement.cranFranchi(avant, apres, pas)) cran()
    }

    /** Le doigt glisse sur la roue des couleurs : un cran tous les quinze degrés de teinte, ou tous les dix pour cent vers le bord. */
    fun roue(avantTeinte: Int, avantSaturation: Int, teinte: Int, saturation: Int) {
        // Près du centre, la teinte saute au moindre mouvement et la couleur reste blanche : seul l'éloignement compte.
        val tourne = saturation >= 15 && avantTeinte.mod(360) / 15 != teinte.mod(360) / 15
        if (tourne || avantSaturation / 10 != saturation / 10) cran()
    }

    private fun cran() {
        val t = horloge()
        if (t - dernier < ECART_MS) return
        dernier = t; joue(MotifRetour.Geste.CRAN)
    }

    companion object { const val PAS = 0.05f; const val ECART_MS = 30L }
}

/** Les crans d'une barre de l'écran en cours, remise à [part] (de 0 à 1 ; null : inconnue) quand elle change sans le doigt. */
@Composable
fun crans(part: Float?, pas: Float = CransBarre.PAS): CransBarre {
    val retour = retour()
    val c = remember(retour) { CransBarre(retour) }
    androidx.compose.runtime.SideEffect { c.pas = pas; if (part != null && !part.isNaN()) c.pose(part) }
    return c
}

/** Ce que fait un curseur de Material sous le doigt : [onChange], et le cran ou la butée qu'il vient de passer ([valeur] : celle montrée ; [cran] : l'écart entre deux crans, dans son unité). */
@Composable
fun avecCrans(valeur: Float, plage: ClosedFloatingPointRange<Float>, cran: Float? = null, onChange: (Float) -> Unit): (Float) -> Unit {
    val l = plage.endInclusive - plage.start
    val c = crans(if (l > 0f) (valeur - plage.start) / l else null, if (cran != null && l > 0f) cran / l else CransBarre.PAS)
    return { v -> if (l > 0f) c.glisse((v - plage.start) / l); onChange(v) }
}

/** Quel motif d'Android pour quel geste, selon la version (la logique seule, sans appareil). */
object MotifRetour {
    enum class Geste { APPUI, APPUI_LONG, CRAN, BUTEE, ALLUME, ETEINT, CONFIRME, REFUS }

    /** La constante de `HapticFeedbackConstants` à jouer ; null : rien (pas de vibreur, ou pas de motif juste sur cette version). */
    fun constante(geste: Geste, api: Int, vibreur: Boolean): Int? = if (!vibreur) null else when (geste) {
        Geste.APPUI -> HapticFeedbackConstants.VIRTUAL_KEY
        Geste.APPUI_LONG -> HapticFeedbackConstants.LONG_PRESS
        // Le motif fait pour les crans d'une barre (Android 14) ; avant, le tic de l'horloge. (Celui des poignées de texte, essayé
        // d'abord, ne se sentait presque pas.)
        Geste.CRAN -> if (api >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK
        // Plus net qu'un cran : on sent le bout.
        Geste.BUTEE -> HapticFeedbackConstants.VIRTUAL_KEY
        // Les deux motifs faits pour un interrupteur (Android 14) ; avant, l'appui d'une touche et son relâcher, plus doux (Android 8.1).
        Geste.ALLUME -> if (api >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.VIRTUAL_KEY
        Geste.ETEINT -> if (api >= 34) HapticFeedbackConstants.TOGGLE_OFF else if (api >= 27) HapticFeedbackConstants.VIRTUAL_KEY_RELEASE else HapticFeedbackConstants.CLOCK_TICK
        Geste.CONFIRME -> if (api >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        Geste.REFUS -> if (api >= 30) HapticFeedbackConstants.REJECT else null
    }
}

/** Vrai si l'appareil a un vibreur (le service change de nom à Android 12). Sans réponse : on suppose que non. */
fun aUnVibreur(ctx: android.content.Context): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(android.os.VibratorManager::class.java))?.defaultVibrator?.hasVibrator() == true
    else @Suppress("DEPRECATION") (ctx.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator)?.hasVibrator() == true
}.getOrDefault(false)

/** Le retour haptique de l'écran en cours. */
@Composable
fun retour(): Retour { val vue = LocalView.current; return remember(vue) { Retour(vue) } }
