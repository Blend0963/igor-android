package work.igor.voiture.ecrans.route

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Grand
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.guidage.VueItineraires
import work.igor.voiture.guidage.VueOption

/*
 * Croquis 68, écran 5 : le choix entre les itinéraires proposés par le téléphone (inventaire n° 36), au milieu de
 * l'écran Route. Durée en grand, nom, puis « km · péage · ZFE · total · météo » (le détail préparé par
 * `voiture/…/guidage/VueMilieu.kt`), les bouchons à droite (« +6 min » ambre, « fluide » vert), le premier liseré, le
 * compte à rebours « sans choix, le premier est pris dans 18 s ». Jusqu'à 5 itinéraires : les lignes se resserrent,
 * jamais sous 60 (48 dp sur l'écran 1280 × 720). La météo de l'arrivée en tête, plutôt que sur chaque ligne.
 */

/** Le compte à rebours de l'original : sans choix, le téléphone prend le premier au bout de 25 s. */
const val ITINERAIRES_DELAI_S = 25

/** La hauteur d'une ligne selon leur nombre et la place : 84 pour trois, jamais moins de 60. */
internal fun hauteurOption(n: Int, place: Dp): Dp {
    if (n <= 0) return CIBLE
    val ecarts = 8.dp * (n - 1)
    return ((place - ecarts) / n).coerceIn(CIBLE, 84.dp)
}

/**
 * Les itinéraires proposés. [vue] : `Milieu.Itineraires(vue)` de la vue du milieu ; [onChoix] : le rang touché (le
 * geste vient de `MilieuAuto.choisit(n, trame, maintenant)`) ; [meteoArrivee] : « pluie à l'arrivée », en tête.
 */
@Composable
fun ChoixItineraires(vue: VueItineraires, onChoix: (Int) -> Unit, meteoArrivee: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Couleurs.carte).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte(vue.titre.replaceFirstChar { it.uppercase() } + " · proposés par le téléphone", 14, Couleurs.pale, FontWeight.Medium, lignes = 1, modifier = Modifier.weight(1f))
            if (!meteoArrivee.isNullOrBlank()) {
                PictoTrace(TracesRoute.PLUIE, Couleurs.bleu, 16.dp, Modifier.padding(start = 8.dp, end = 5.dp))
                Texte(meteoArrivee, 14, Couleurs.bleu, lignes = 1)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val options = vue.options.take(5)
            val h = hauteurOption(options.size, maxHeight)
            // Trop peu de place pour cinq lignes de 60 : la liste glisse sous le doigt.
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { i, o -> Option(o, h) { onChoix(i) } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte(vue.note, 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(end = 12.dp))
            val part = (vue.resteS.toFloat() / ITINERAIRES_DELAI_S).coerceIn(0f, 1f)
            Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.trait)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(part).background(Couleurs.cyan))
            }
        }
    }
}

@Composable
private fun Option(o: VueOption, hauteur: Dp, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    val compacte = hauteur < 72.dp
    Row(
        Modifier.fillMaxWidth().height(hauteur).clip(forme).background(if (o.premier) Couleurs.teinte(Couleurs.cyan, 0.12f) else Couleurs.carte2)
            .border(if (o.premier) 1.5.dp else 1.dp, if (o.premier) Couleurs.cyan.copy(alpha = 0.7f) else Couleurs.trait, forme)
            .cible("${o.nom}, ${o.duree}", onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val (n, u) = morceauxDuree(o.duree)
        Box(Modifier.width(if (compacte) 92.dp else 104.dp)) { Grand(n, u, if (compacte) 32 else 40) }
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Texte(o.nom, if (compacte) 17 else 19, lignes = 1)
            if (o.detail.isNotEmpty()) Texte(o.detail, 13, Couleurs.pale, lignes = 1)
        }
        val k = if (o.fluide) Couleurs.vert else Couleurs.ambre
        Box(Modifier.clip(RoundedCornerShape(9.dp)).background(Couleurs.teinte(k, 0.2f)).padding(horizontal = 9.dp, vertical = 4.dp)) {
            Texte(o.trafic, 14, k, lignes = 1)
        }
    }
}

/** « 24 min » → (« 24 », « min ») ; « 1 h 05 » → (« 1 h 05 », « »). */
internal fun morceauxDuree(d: String): Pair<String, String> = if (d.endsWith(" min")) d.removeSuffix(" min") to "min" else d to ""
