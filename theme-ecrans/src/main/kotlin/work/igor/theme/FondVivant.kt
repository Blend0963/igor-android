package work.igor.theme

import androidx.compose.animation.VectorConverter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import work.igor.commun.theme.LueursFond

/*
 * Les lueurs du fond, vivantes (croquis 177). L'exigence : une lueur n'apparaît, ne disparaît et ne change de couleur
 * QU'EN FONDU, jamais d'un coup — à l'ouverture de l'application (elle monte depuis zéro), à la reconnexion, d'un onglet
 * à l'autre, et quand deux changements se suivent de près (le fondu repart de la valeur en cours).
 *
 * Une seule source : [FondVivant], posé une fois en haut de l'application. L'écran qui sait quelque chose le dit avec
 * [LueursDuFond] ; le fond unique ([fondIgor]) relit la valeur animée à chaque image. Rien d'autre ne peint de lueur.
 */

/** Ce qu'un écran veut à un endroit du fond : une [couleur] (son alpha est sa force) ; [vive] : elle arrive en 0,6 s. */
data class LueurVoulue(val couleur: Color, val vive: Boolean = false, private val melange: List<Color> = emptyList(), private val fonduMs: Int = LueursFond.FONDU_MS) {
    /** La durée du fondu qui y mène. */
    val dureeMs: Int get() = if (vive) minOf(LueursFond.ALERTE_MS, fonduMs) else fonduMs
    /** Le milieu, la gauche et la droite : une couleur seule est au milieu ; deux, de chaque côté ; trois, partout, un peu moins fortes. */
    val milieu: LueurVoulue? get() = when (melange.size) { 0, 1 -> LueurVoulue(melange.firstOrNull() ?: couleur, vive, fonduMs = fonduMs); 2 -> null; else -> cote(1) }
    val gauche: LueurVoulue? get() = if (melange.size < 2) null else cote(0)
    val droite: LueurVoulue? get() = if (melange.size < 2) null else cote(if (melange.size == 2) 1 else 2)
    private fun cote(i: Int) = LueurVoulue(melange[i].let { if (melange.size > 2) it.copy(alpha = it.alpha * 0.7f) else it }, vive)
}

/** Une lueur de la règle commune ([LueursFond]) : sa teinte, à sa force. */
fun LueursFond.Voulue.voulue(): LueurVoulue = couleurs.map { Color(it).copy(alpha = force) }.let { LueurVoulue(it.first(), vive, it) }

/** Une lueur d'une couleur quelconque (la discipline d'Igor Sport), à cette [force]. */
fun lueurDe(couleur: Color, force: Float): LueurVoulue = LueurVoulue(couleur.copy(alpha = force))

/** Le fondu d'une lueur, de [dureeMs] : il part de la valeur en cours, sans saut, et se pose en douceur. */
fun fonduLueur(dureeMs: Int): AnimationSpec<Color> = tween(dureeMs, easing = LinearOutSlowInEasing)

/**
 * D'où part et où mène le fondu depuis [enCours] vers [voulue] : une lueur qui s'éteint garde sa teinte et perd sa force
 * (elle ne vire pas au noir) ; une lueur qui naît part de SA teinte, à force nulle. La force de départ est toujours celle
 * en cours : rien ne saute.
 */
internal fun departEtArrivee(enCours: Color, voulue: LueurVoulue?): Pair<Color, Color> = when {
    voulue == null -> enCours to enCours.copy(alpha = 0f)
    enCours.alpha <= 0f -> voulue.couleur.copy(alpha = 0f) to voulue.couleur
    else -> enCours to voulue.couleur
}

/** Une lueur animée : toujours éteinte au départ. */
@Stable
class LueurVivante internal constructor() {
    internal val anime = Animatable(Color.Transparent, Color.VectorConverter(ColorSpaces.Srgb))
    val couleur: Color get() = anime.value

    /** Va vers [voulue] en fondu, depuis la valeur en cours (un fondu déjà parti est repris là où il en est). */
    suspend fun vers(voulue: LueurVoulue?) {
        val (depart, arrivee) = departEtArrivee(anime.value, voulue)
        if (depart != anime.value) anime.snapTo(depart)   // même force (nulle), autre teinte : rien ne se voit
        anime.animateTo(arrivee, fonduLueur(voulue?.dureeMs ?: LueursFond.FONDU_MS))
    }
}

/** Les deux lueurs vivantes d'une application, et ce que ses écrans en veulent. */
@Stable
class EtatFondVivant internal constructor(private val figees: Boolean = false) {
    val haut = LueurVivante()
    val gauche = LueurVivante()
    val droite = LueurVivante()
    val bas = LueurVivante()
    var voulueHaut by mutableStateOf<LueurVoulue?>(null)
    var voulueBas by mutableStateOf<LueurVoulue?>(null)
    /** Lu par le fond, à chaque image. */
    val lueurs: () -> Lueurs = {
        fun fixe(v: LueurVoulue?) = Lueur(v?.couleur ?: Color.Transparent)
        if (figees) Lueurs(fixe(voulueHaut?.milieu), fixe(voulueBas), fixe(voulueHaut?.gauche), fixe(voulueHaut?.droite))
        else Lueurs(Lueur(haut.couleur), Lueur(bas.couleur), Lueur(gauche.couleur), Lueur(droite.couleur))
    }
}

val LocalFondVivant = compositionLocalOf<EtatFondVivant?> { null }

/**
 * Pour les captures d'écran seulement (une image fixe ne montre pas un fondu) : vrai, les lueurs sont montrées telles
 * qu'elles seront une fois le fondu fini. Aucune application ne le pose.
 */
val LocalLueursFigees = compositionLocalOf { false }

/**
 * Pose les lueurs vivantes autour d'une application : tout fond ([fondIgor]) dessiné dedans les montre. Au départ, rien :
 * la première lueur monte depuis zéro.
 */
@Composable
fun FondVivant(contenu: @Composable () -> Unit) {
    val figees = LocalLueursFigees.current
    val etat = remember(figees) { EtatFondVivant(figees) }
    LaunchedEffect(etat.voulueHaut?.milieu) { etat.haut.vers(etat.voulueHaut?.milieu) }
    LaunchedEffect(etat.voulueHaut?.gauche) { etat.gauche.vers(etat.voulueHaut?.gauche) }
    LaunchedEffect(etat.voulueHaut?.droite) { etat.droite.vers(etat.voulueHaut?.droite) }
    LaunchedEffect(etat.voulueBas) { etat.bas.vers(etat.voulueBas) }
    CompositionLocalProvider(LocalFondVivant provides etat, LocalLueurs provides etat.lueurs, content = contenu)
}

/**
 * Ce que l'écran a à dire au fond : [haut] et [bas] (null : rien). À poser UNE fois, là où l'application connaît son
 * état ; un état inconnu ou perdu se dit par null : la lueur s'éteint en fondu, elle ne reste jamais figée.
 */
@Composable
fun LueursDuFond(haut: LueurVoulue?, bas: LueurVoulue?) {
    val etat = LocalFondVivant.current ?: return
    SideEffect { etat.voulueHaut = haut; etat.voulueBas = bas }
    // L'écran qui parlait s'en va : plus rien à dire, la lueur s'éteint en fondu.
    DisposableEffect(etat) { onDispose { etat.voulueHaut = null; etat.voulueBas = null } }
}

@Composable
fun LueursDuFond(voulues: LueursFond.Voulues) = LueursDuFond(voulues.haut?.voulue(), voulues.bas?.voulue())
