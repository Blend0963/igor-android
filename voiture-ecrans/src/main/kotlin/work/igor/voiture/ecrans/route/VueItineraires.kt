package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.min
import work.igor.voiture.ecrans.Fluidite
import work.igor.voiture.ecrans.Jauge
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.teinte
import work.igor.voiture.ecrans.touche
import work.igor.voiture.guidage.VueItineraires
import work.igor.voiture.guidage.VueOption

/*
 * Le choix entre les itinéraires proposés par le téléphone, au milieu de l'écran Route : la durée en grand, le nom, puis
 * « km · péage · ZFE · total · météo » (préparé par `voiture/…/guidage/VueMilieu.kt`), les bouchons à droite, le premier
 * teinté, et le compte à rebours « sans choix, le premier est pris dans 18 s ».
 */

/** Le compte à rebours de l'original : sans choix, le téléphone prend le premier au bout de 25 s. */
const val ITINERAIRES_DELAI_S = 25

/**
 * Les itinéraires proposés (croquis 201), cinq au plus, qui se partagent la hauteur. [vue] : `Milieu.Itineraires(vue)` de la
 * vue du milieu ; [onChoix] : le rang touché (le geste vient de `MilieuAuto.choisit(n, trame, maintenant)`).
 */
@Composable
fun ChoixItineraires(vue: VueItineraires, onChoix: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize(), Arrangement.spacedBy(14.dp)) {
        val options = vue.options.take(5)
        val serre = options.size > 3
        Column(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(if (serre) 10.dp else 14.dp)) {
            options.forEachIndexed { i, o -> Option(o, serre, Modifier.fillMaxWidth().weight(1f)) { onChoix(i) } }
        }
        Row(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 6.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Mot(MotsColonne.majuscule(vue.note), 16f, Tons.gris)
            Jauge((vue.resteS.toFloat() / ITINERAIRES_DELAI_S).coerceIn(0f, 1f), Tons.bleu, Modifier.weight(1f), Fluidite.SUIVI_MS)
        }
    }
}

@Composable
private fun Option(o: VueOption, serre: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.then(if (o.premier) Modifier.teinte(Tons.bleu, 24.dp) else Modifier.bosse(24.dp)).touche("${o.nom}, ${o.duree}", onClick = onClick).padding(horizontal = 26.dp),
        Arrangement.spacedBy(if (serre) 18.dp else 26.dp), Alignment.CenterVertically,
    ) {
        val (n, u) = morceauxDuree(o.duree)
        Nombre(n, if (serre) 42 else if (u.isEmpty()) 44 else 62, u, modifier = Modifier.width(132.dp))
        Column(Modifier.weight(1f)) {
            Mot(o.nom, if (serre) 20f else 23f, poids = FontWeight.Medium)
            if (o.detail.isNotEmpty()) Mot(o.detail, if (serre) 16f else 18f, Tons.gris, modifier = Modifier.padding(top = 3.dp), lignes = if (serre) 1 else 2)
        }
        Mot(o.trafic, 18f, if (o.fluide) Tons.vert else Tons.or, FontWeight.Medium)
    }
}

/** « 24 min » → (« 24 », « min ») ; « 1 h 05 » → (« 1 h 05 », « »). */
internal fun morceauxDuree(d: String): Pair<String, String> = if (d.endsWith(" min")) d.removeSuffix(" min") to "min" else d to ""
