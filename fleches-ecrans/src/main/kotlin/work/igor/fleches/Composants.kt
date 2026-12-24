package work.igor.fleches

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.commun.guidage.CodeVoies
import work.igor.commun.guidage.Encre
import work.igor.commun.guidage.Fleches
import work.igor.commun.guidage.Pictos
import work.igor.commun.guidage.VoieLue

/**
 * La couleur du chemin d'un pictogramme : [arrivee] pour l'arrivée, [etape] pour l'étape, sinon [chemin] (la couleur
 * du tronçon, ou l'ambre). Le guidage passe les couleurs du trajet (croquis 106) ; par défaut, vert et violet.
 */
fun couleurDe(picto: String, chemin: Color, etape: Color = CouleursFleches.violet, arrivee: Color = CouleursFleches.vert): Color = when (Pictos.teinte(picto)) {
    Encre.Arrivee -> arrivee
    Encre.Etape -> etape
    else -> chemin
}

/**
 * Une manœuvre de la famille d'Igor, dans un carré de [taille] : le dessin complet à 28 dp et plus, le chemin seul en
 * dessous. [fond] : la couleur de la tuile (le liseré du chemin). [rang] / [angle] : le rond-point, l'étape. Le numéro
 * d'un rond-point (et le « € » du péage) est dans une pastille qui déborde du carré vers un coin haut de la tuile
 * (le gauche quand la sortie va à droite, croquis 125) : la tuile ne doit pas couper ce qu'elle contient (son fond par `background(couleur, forme)`, sans `clip`). [plein] (croquis 116) : la
 * tuile est pleine, de la couleur [fond] ; [couleur] est l'encre sombre de tout le dessin (drapeaux compris).
 */
@Composable
fun Manoeuvre(
    picto: String, couleur: Color, taille: Dp, modifier: Modifier = Modifier, fond: Color = Color.Transparent,
    rang: Int? = null, angle: Int? = null, police: FontFamily? = null,
    etape: Color = CouleursFleches.violet, arrivee: Color = CouleursFleches.vert, plein: Boolean = false,
) {
    val dessin = remember(picto, taille, rang, angle) { Fleches.dessin(picto, taille.value < Fleches.SEUIL_SIMPLE, rang, angle) }
    val mesure = rememberTextMeasurer()
    val c = if (plein) couleur else couleurDe(picto, couleur, etape, arrivee)
    Canvas(modifier.size(taille)) { peinsManoeuvre(dessin, 0f, 0f, size.minDimension, c, fond, mesure = mesure, police = police, plein = plein) }
}

/** Le dessin tourne-t-il dans layoutlib (aperçu, capture Paparazzi) plutôt que sur un vrai Android ? Lu une fois. */
private val SOUS_LAYOUTLIB: Boolean by lazy { runCatching { Class.forName("com.android.layoutlib.bridge.Bridge") }.isSuccess }

/** Android demande-t-il des animations réduites (échelle des animations à 0) ? Jamais d'animation dans les captures. */
@Composable
fun animationsPermises(): Boolean {
    // Les aperçus et les captures (Paparazzi : layoutlib) montrent le dessin fini.
    if (LocalInspectionMode.current || LocalView.current.isInEditMode || SOUS_LAYOUTLIB) return false
    val ctx = LocalContext.current
    return remember(ctx) { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) > 0f }
}

/**
 * La manœuvre de la colonne, animée sobrement (croquis 78) : à chaque nouvelle manœuvre ([cle] change), le trait se
 * trace du pied vers la pointe en 350 ms, puis la pointe ; quand [proche] devient vrai (50 m), un halo unique de
 * 400 ms. Rien en boucle ; rien du tout si Android demande des animations réduites. Seul le dessin est repeint
 * (les valeurs animées ne sont lues qu'au moment de peindre).
 */
@Composable
fun ManoeuvreAnimee(
    picto: String, couleur: Color, taille: Dp, cle: Any, proche: Boolean, modifier: Modifier = Modifier, fond: Color = Color.Transparent,
    rang: Int? = null, angle: Int? = null, police: FontFamily? = null,
    etape: Color = CouleursFleches.violet, arrivee: Color = CouleursFleches.vert, plein: Boolean = false,
) {
    val anime = animationsPermises()
    val dessin = remember(picto, taille, rang, angle) { Fleches.dessin(picto, taille.value < Fleches.SEUIL_SIMPLE, rang, angle) }
    val mesure = rememberTextMeasurer()
    val c = if (plein) couleur else couleurDe(picto, couleur, etape, arrivee)
    val trait = remember(cle) { Animatable(if (anime) 0f else 1f) }
    val halo = remember(cle) { Animatable(0f) }
    LaunchedEffect(cle, anime) { if (anime) trait.animateTo(1f, tween(DUREE_TRAIT_MS, easing = LinearEasing)) else trait.snapTo(1f) }
    LaunchedEffect(cle, proche, anime) {
        if (anime && proche) { halo.snapTo(1f); halo.animateTo(0f, tween(DUREE_HALO_MS)) }
    }
    Canvas(modifier.size(taille)) {
        peinsManoeuvre(dessin, 0f, 0f, size.minDimension, c, fond, trace = trait.value, halo = halo.value, mesure = mesure, police = police, plein = plein)
    }
}

const val DUREE_TRAIT_MS = 350
const val DUREE_HALO_MS = 400

/**
 * La barre des voies dans [place] (la règle de largeur de `CodeVoies.barre`) : jamais plus large que [place], rien de
 * coupé jusqu'à 12 voies (au-delà de la place, les voies conseillées ± 1 et des compteurs). [caseMax] : la case la
 * plus large permise (40 dp, soit 40 × 48 ; moins là où la hauteur manque).
 */
@Composable
fun BarreDeVoies(
    voies: List<VoieLue>, place: Dp, couleur: Color, modifier: Modifier = Modifier, police: FontFamily? = null, caseMax: Dp = CodeVoies.MAX.dp,
    teintes: TeintesVoies = TeintesVoies.SOMBRE,
    /** Le GPS du téléphone (croquis 172, planche F) : une tuile par voie, moins haute (36 × 38 dans une case de 40). */
    tuiles: Boolean = false,
) {
    if (voies.isEmpty()) return
    val b = remember(voies, place, caseMax, tuiles, teintes) {
        CodeVoies.barre(voies, place.value.toDouble(), caseMax.value.toDouble()).let { if (tuiles) it.copy(hauteur = if (teintes.prise != null) it.case - 5 else it.case * 0.95) else it }
    }
    val mesure = rememberTextMeasurer()
    val dit = "${voies.size} voies" + voies.mapIndexedNotNull { i, v -> if (v.conseillee) i + 1 else null }.takeIf { it.isNotEmpty() }?.let { " · voies conseillées ${it.joinToString(", ")}" }.orEmpty()
    Canvas(modifier.size(b.largeur.toFloat().dp, b.hauteur.toFloat().dp).semantics { contentDescription = dit }) {
        peinsVoies(b, 0f, 0f, couleur, mesure, police, teintes, tuiles)
    }
}
