package work.igor.telephone.coeur

import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.coeur.Rouleau
import work.igor.telephone.IgorColors
import kotlin.math.abs

/*
 * L'heure du réveil, en deux rouleaux qu'on fait tourner au doigt (heures 00 à 23, minutes 00 à 59, qui bouclent) :
 * le chiffre choisi au centre, en grand, entre deux traits fins ; ses voisins plus petits et pâles ; le rouleau
 * s'arrête sur le chiffre le plus proche quand on le lâche. La logique (indice, valeur, « HH:MM ») est dans [Rouleau].
 */

// Croquis 172 : la roue montre le chiffre choisi (Rubik léger 36, entre deux traits) et un voisin de chaque côté.
private val HAUTEUR_CHIFFRE = 29.dp
private const val VISIBLES = 3
/** La bande du chiffre choisi, entre ses deux traits. */
private val BANDE = 47.dp

/** Les deux rouleaux ; [onHeure] reçoit « HH:MM » à chaque chiffre qui passe au centre. */
@Composable
internal fun RouleauxHeure(heure: String, onHeure: (String) -> Unit, modifier: Modifier = Modifier) {
    val (h, m) = Rouleau.lit(heure)
    val hActuel by rememberUpdatedState(h)
    val mActuel by rememberUpdatedState(m)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        RouleauChiffres(24, h, "heures", { onHeure(Rouleau.hhmm(it, mActuel)) })
        Text(":", style = chiffres.copy(fontSize = 30.sp, color = IgorColors.sourd))
        RouleauChiffres(60, m, "minutes", { onHeure(Rouleau.hhmm(hActuel, it)) })
    }
}

/** Un rouleau de [n] valeurs qui montre [valeur] au centre ; [nom] sert à la lecture d'écran (« heures 07 »). */
@Composable
internal fun RouleauChiffres(n: Int, valeur: Int, nom: String, onValeur: (Int) -> Unit, modifier: Modifier = Modifier) {
    val etat = rememberLazyListState(initialFirstVisibleItemIndex = Rouleau.depart(valeur, n) - VISIBLES / 2)
    val scope = rememberCoroutineScope()
    val centre by remember { derivedStateOf { centre(etat) } }
    val rappel by rememberUpdatedState(onValeur)
    val voulu by rememberUpdatedState(valeur)

    // Chaque chiffre qui s'installe au centre devient la valeur choisie.
    LaunchedEffect(etat, n) {
        snapshotFlow { Rouleau.valeur(centre, n) }.collect { v -> if (v != voulu) rappel(v) }
    }
    // Une valeur changée ailleurs (l'heure réglée revenue du site) : le rouleau la rejoint par le plus court chemin.
    LaunchedEffect(valeur, n) {
        if (etat.isScrollInProgress) return@LaunchedEffect
        val ecart = Math.floorMod(valeur - Rouleau.valeur(centre, n), n).let { if (it > n / 2) it - n else it }
        if (ecart != 0) etat.scrollToItem(centre + ecart - VISIBLES / 2)
    }

    fun tourne(pas: Int): Boolean {
        scope.launch { etat.animateScrollToItem(centre + pas - VISIBLES / 2) }
        return true
    }

    val trait = work.igor.theme.Teintes.lisere
    Box(
        modifier
            .width(64.dp).height(HAUTEUR_CHIFFRE * VISIBLES)
            .clearAndSetSemantics {
                contentDescription = "$nom ${Rouleau.deux(valeur)}"
                customActions = listOf(
                    CustomAccessibilityAction("Monter") { tourne(1) },
                    CustomAccessibilityAction("Descendre") { tourne(-1) },
                )
            }
            .drawWithContent {
                drawContent()
                val haut = (size.height - BANDE.toPx()) / 2
                val bas = haut + BANDE.toPx()
                val epais = 1.dp.toPx()
                drawLine(trait, Offset(0f, haut), Offset(size.width, haut), epais)
                drawLine(trait, Offset(0f, bas), Offset(size.width, bas), epais)
            },
    ) {
        LazyColumn(
            state = etat,
            flingBehavior = rememberSnapFlingBehavior(etat, SnapPosition.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(Rouleau.TOTAL) { i ->
                val loin = abs(i - centre)
                val (taille, couleur) = if (loin == 0) 36.sp to IgorColors.texte else 17.sp to IgorColors.sourd
                Box(Modifier.height(HAUTEUR_CHIFFRE).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(Rouleau.deux(Rouleau.valeur(i, n)),
                        style = chiffres.copy(fontSize = taille, color = couleur), maxLines = 1, softWrap = false,
                        // (Croquis 175 : un cadre de 47 et deux rangées de 20 ; les voisins se serrent donc vers les bords.)
                        modifier = Modifier.wrapContentHeight(unbounded = true).offset(y = if (i < centre) (-4.5).dp else if (i > centre) 4.5.dp else 0.dp))
                }
            }
        }
    }
}

/** L'indice de l'élément le plus proche du milieu du rouleau. */
private fun centre(etat: LazyListState): Int {
    val info = etat.layoutInfo
    val milieu = (info.viewportStartOffset + info.viewportEndOffset) / 2
    return info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - milieu) }?.index
        ?: (etat.firstVisibleItemIndex + VISIBLES / 2)
}
