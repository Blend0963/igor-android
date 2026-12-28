package work.igor.voiture.ecrans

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.lanceurs.BarreLanceurs
import work.igor.voiture.ecrans.lanceurs.EcranLanceur
import work.igor.voiture.ecrans.lanceurs.Lanceur
import work.igor.voiture.ecrans.lanceurs.LanceurVu
import work.igor.voiture.ecrans.parler.SpecEcouteAutoradio
import work.igor.voiture.portail.PortailVu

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
    lanceurs: List<LanceurVu>, onLanceur: (Lanceur) -> Unit, onParler: () -> Unit, onPlus: () -> Unit,
    parlerActif: Boolean, partie: Boolean, reduits: Boolean, modifier: Modifier = Modifier,
    portails: List<PortailVu> = emptyList(), portailActif: Boolean = true, onPortail: (Int) -> Unit = {},
) {
    val part = animateFloatAsState(
        if (partie) 1f else 0f, tween(if (reduits) SpecEcouteAutoradio.REDUIT_MS else SpecEcouteAutoradio.LANCEURS_MS, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)), label = "barre",
    )
    Row(
        modifier.graphicsLayer { val p = part.value; if (p > 0f) { alpha = 1f - p; translationY = SpecEcouteAutoradio.LANCEURS_DESCENTE.dp.toPx() * p } }
            .fillMaxWidth().height(82.dp)
            .drawBehind { ombreCss(Color(0x99000000), 41.dp.toPx(), 0f, 10.dp.toPx(), 26.dp.toPx()) }
            .clip(RoundedCornerShape(41.dp)).drawBehind { drawRect(FOND_BARRE); contour(Color(0x10FFFFFF), 41.dp.toPx()) }
            .padding(start = 8.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = if (parlerActif) Color.White else Couleurs.sourd
        Row(
            (if (parlerActif) Modifier.pleine(33.dp, ROUGE_PILULE, Color(0x55E84648), 6.dp, 20.dp) else Modifier.voile(33.dp, Color(0x14FFFFFF)))
                .touche(PARLER, parlerActif && !partie, onParler).height(66.dp).padding(start = 20.dp, end = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Oeil(30.dp, couleur = c, anneau = 3.dp, pupille = 12.dp)
            Mot(LocalMotParler.current ?: PARLER, 19f, c, FontWeight.SemiBold)
        }
        for (p in portails) androidx.compose.runtime.key(p.numero) { TuilePortail(p, Modifier.weight(1.3f), !partie && portailActif) { onPortail(p.numero) } }
        for (l in lanceurs.take(BarreLanceurs.PLACES)) TuileBarre(l.nom, traitLanceur(l), Modifier.weight(1f), !partie, l.picto?.trace) { onLanceur(l.lanceur) }
        TuileBarre("Plus", Trait.Plus, Modifier.weight(1f), !partie, onClick = onPlus)
    }
}

private val FOND_BARRE = degradeCss(170f, listOf(Color(0xFF3A3A3A), Color(0xFF2C2C2C)))
internal val ROUGE_PILULE = degradeCss(170f, listOf(Color(0xFFEE4248), Color(0xFFCF2530)))
internal val GRIS_BARRE = Color(0xFFC9C4BA)

@Composable
private fun TuileBarre(nom: String, trait: Trait, modifier: Modifier, actif: Boolean, choisi: String? = null, onClick: () -> Unit) {
    Column(
        modifier.height(66.dp).clip(RoundedCornerShape(33.dp)).touche(nom, actif, onClick).padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Un pictogramme choisi dans les Réglages (« Lanceurs du bas ») passe avant celui du genre.
        if (choisi != null) PictoDeTrace(choisi, GRIS_BARRE, 24.dp, trait = 1.8f) else AuTrait(trait, GRIS_BARRE)
        Mot(nom, 14f, GRIS_BARRE, FontWeight.Medium)
    }
}

/** Le pictogramme d'un lanceur : celui de son genre (jamais un logo), ou celui de l'écran d'Igor. */
internal fun traitLanceur(v: LanceurVu): Trait = when (val l = v.lanceur) {
    is Lanceur.Application -> traitGenre(v.genre ?: GenreApplication.Autre)
    is Lanceur.Ecran -> when (l.ecran) {
        EcranLanceur.Telephone -> Trait.Tel
        EcranLanceur.Chercher -> Trait.Loupe
        EcranLanceur.Stations -> Trait.Pompe
        EcranLanceur.Telemetrie -> Trait.Gps
        EcranLanceur.Diagnostic -> Trait.Clef
        EcranLanceur.Carnet -> Trait.Liste
        EcranLanceur.Reglages -> Trait.Roue
    }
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
