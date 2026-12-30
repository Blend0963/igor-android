package work.igor.voiture.ecrans

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.lanceurs.BarreLanceurs
import work.igor.voiture.ecrans.lanceurs.EcranLanceur
import work.igor.voiture.ecrans.lanceurs.LanceurVu
import work.igor.voiture.ecrans.parler.SpecEcouteAutoradio
import work.igor.theme.creux

/*
 * La barre du bas (croquis 201) : la pilule rouge « Parler à Igor », les lanceurs réglés, « Plus ». Elle est posée par
 * l'hôte, sur les cinq onglets. Quand Igor écoute, elle s'efface en descendant de 14 ([BarreBas] « partie ») : la pilule
 * s'étire à sa place (ZoneParler.kt).
 */

val MARGE_BARRE = 14.dp
private const val PARLER = "Parler à Igor"

/** La largeur de la pilule rouge pour ce mot : 20 + l'œil (30) + 12 + le mot (19) + 28. */
@Composable
internal fun largeurPilule(mot: String): Dp {
    val m = rememberTextMeasurer(); val d = LocalDensity.current
    return remember(mot, d) { with(d) { m.measure(mot, lettres(19f, poids = FontWeight.SemiBold), maxLines = 1, softWrap = false).size.width.toDp() } + 90.dp }
}

@Composable
internal fun BarreBas(
    lanceurs: List<LanceurVu>, onLanceur: (EcranLanceur) -> Unit, onParler: () -> Unit, onPlus: () -> Unit,
    parlerActif: Boolean, partie: Boolean, reduits: Boolean, modifier: Modifier = Modifier,
    /** Le nombre de portails ; un seul bouton pour tous, enfoncé tant que leur fenêtre est ouverte ([portailsOuverts]). */
    portails: Int = 0, portailsActif: Boolean = true, portailsOuverts: Boolean = false, onPortails: () -> Unit = {},
    /** La largeur de « Parler à Igor » : la barre de la voix en part et y revient. */
    onPilule: (Dp) -> Unit = {},
) {
    val vus = lanceurs.take(BarreLanceurs.PLACES)
    val large = minOf(portails, 1) + vus.size + 1 <= TUILES_LARGES
    val part = animateFloatAsState(
        if (partie) 1f else 0f, tween(if (reduits) SpecEcouteAutoradio.REDUIT_MS else SpecEcouteAutoradio.LANCEURS_MS, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)), label = "barre",
    )
    Row(
        modifier.graphicsLayer { val p = part.value; if (p > 0f) { alpha = 1f - p; translationY = SpecEcouteAutoradio.LANCEURS_DESCENTE.dp.toPx() * p } }
            .fillMaxWidth().height(82.dp)
            .drawBehind { ombreCss(Color(0x99000000), 41.dp.toPx(), 0f, 10.dp.toPx(), 26.dp.toPx()) }
            .clip(RoundedCornerShape(41.dp)).drawBehind { drawRect(FOND_BARRE); contour(Color(0x10FFFFFF), 41.dp.toPx()) }
            .padding(start = 8.dp, end = if (large) 8.dp else 14.dp),
        horizontalArrangement = Arrangement.spacedBy(if (large) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = if (parlerActif) Color.White else Couleurs.sourd
        val densite = LocalDensity.current
        Row(
            (if (large) Modifier.weight(1f) else Modifier).onSizeChanged { onPilule(with(densite) { it.width.toDp() }) }.then(if (parlerActif) Modifier.pleine(33.dp, ROUGE_PILULE, Color(0x55E84648), 6.dp, 20.dp) else Modifier.voile(33.dp, Color(0x14FFFFFF)))
                .touche(PARLER, parlerActif && !partie, onParler).height(66.dp).padding(start = if (large) 12.dp else 20.dp, end = if (large) 12.dp else 28.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, if (large) Alignment.CenterHorizontally else Alignment.Start), verticalAlignment = Alignment.CenterVertically,
        ) {
            Oeil(30.dp, couleur = c, anneau = 3.dp, pupille = 12.dp)
            Mot(LocalMotParler.current ?: PARLER, 19f, c, FontWeight.SemiBold)
        }
        if (portails > 0) TuileBarre(if (portails > 1) "Portails" else "Portail", Trait.Portail, Modifier.weight(1f), !partie && portailsActif, large, enfoncee = portailsOuverts, onClick = onPortails)
        for (l in vus) TuileBarre(l.nom, traitLanceur(l.ecran), Modifier.weight(1f), !partie, large, l.picto?.trace) { onLanceur(l.ecran) }
        TuileBarre("Plus", Trait.Plus, Modifier.weight(1f), !partie, large, onClick = onPlus)
    }
}

private val FOND_BARRE = degradeCss(170f, listOf(Color(0xFF3A3A3A), Color(0xFF2C2C2C)))
internal val ROUGE_PILULE = degradeCss(170f, listOf(Color(0xFFEE4248), Color(0xFFCF2530)))
private val GRIS_PILULE = degradeCss(170f, listOf(Color(0xFF545454), Color(0xFF424242)))
internal val GRIS_BARRE = Color(0xFFC9C4BA)

/** Jusqu'à ce nombre de tuiles, chacune a la forme et la taille de « Parler à Igor », en gris ; au-delà, l'icône au-dessus du nom. */
internal const val TUILES_LARGES = 5

@Composable
private fun TuileBarre(nom: String, trait: Trait, modifier: Modifier, actif: Boolean, large: Boolean, choisi: String? = null, enfoncee: Boolean = false, onClick: () -> Unit) {
    CorpsTuile(large, modifier.height(66.dp).then(if (enfoncee) Modifier.creux(33.dp) else Modifier.matiereTuile(large)).touche(nom, actif, onClick)) {
        // Un pictogramme choisi dans les Réglages (« Lanceurs du bas ») passe avant celui du genre.
        val c = if (enfoncee) Couleurs.ambre else if (large) Couleurs.texte else GRIS_BARRE; val taille = if (large) 28.dp else 24.dp
        if (choisi != null) PictoDeTrace(choisi, c, taille, trait = 1.8f) else AuTrait(trait, c, taille)
        MotTuile(nom, c, large)
    }
}

@Composable
internal fun Modifier.matiereTuile(large: Boolean): Modifier =
    if (large) pleine(33.dp, GRIS_PILULE, Color(0x66000000), 6.dp, 16.dp) else clip(RoundedCornerShape(33.dp))

/** L'icône et le nom : côte à côte dans une tuile large, l'un sous l'autre dans une petite. */
@Composable
internal fun CorpsTuile(large: Boolean, modifier: Modifier, contenu: @Composable () -> Unit) {
    if (large) Row(modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { contenu() }
    else Column(modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { contenu() }
}

/** Le nom d'une tuile. Large : la taille de « Parler à Igor », un peu moins pour un mot trop long, jamais coupé tant que 14 suffit. */
@Composable
internal fun MotTuile(mot: String, couleur: Color, large: Boolean) {
    if (!large) { Mot(mot, 14f, couleur, FontWeight.Medium); return }
    val mesure = rememberTextMeasurer()
    val styles = listOf(19f, 17f, 15.5f, 14f).associateWith { lettres(it, couleur, FontWeight.SemiBold) }
    BoxWithConstraints {
        val place = constraints.maxWidth
        val taille = remember(mot, place) { styles.entries.firstOrNull { mesure.measure(mot, it.value, maxLines = 1, softWrap = false).size.width <= place }?.key ?: 14f }
        Mot(mot, taille, couleur, FontWeight.SemiBold)
    }
}

/** Le pictogramme d'une page d'Igor. */
internal fun traitLanceur(e: EcranLanceur): Trait = when (e) {
    EcranLanceur.Telephone -> Trait.Tel
    EcranLanceur.Chercher -> Trait.Loupe
    EcranLanceur.Stations -> Trait.Pompe
    EcranLanceur.Telemetrie -> Trait.Gps
    EcranLanceur.Diagnostic -> Trait.Clef
    EcranLanceur.Carnet -> Trait.Liste
    EcranLanceur.Musique -> Trait.Note
    EcranLanceur.Reglages -> Trait.Roue
}

internal fun traitGenre(g: GenreApplication): Trait = when (g) {
    GenreApplication.Navigation -> Trait.Nav
    GenreApplication.Musique -> Trait.Note
    GenreApplication.Radio -> Trait.Radio
    GenreApplication.Video -> Trait.Video
    GenreApplication.Son -> Trait.Son
    GenreApplication.Vehicule -> Trait.Auto
    GenreApplication.Navigateur -> Trait.Gps
    GenreApplication.Boutique -> Trait.Valise
    GenreApplication.Reglages -> Trait.Roue
    GenreApplication.Autre -> Trait.Ecran
}
