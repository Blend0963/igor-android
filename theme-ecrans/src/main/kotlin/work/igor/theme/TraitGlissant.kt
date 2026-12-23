package work.igor.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import work.igor.commun.theme.Mouvement

/**
 * Le trait des onglets en mots (croquis 176 : « le trait rouge glisse et s'ajuste à la largeur du mot au lieu de
 * sauter », 220 ms) : UN seul trait pour la rangée. Chaque onglet garde la place du sien (un vide, [placeDuTrait]) ; au
 * repos le trait est exactement là. Rien d'autre n'est dessiné sous la rangée.
 */
class PlacesTrait {
    internal val traits = HashMap<Any, LayoutCoordinates>()
    internal var rangee: LayoutCoordinates? = null
    private var compteur = 0
    /** Lu par le dessin seul : une place a bougé, on redessine (la mise en page n'en dépend jamais). */
    internal var poses by mutableIntStateOf(0)
    internal fun bouge() { compteur++; poses = compteur }
}

/** Le vide que l'onglet [cle] garde pour le trait. */
fun Modifier.placeDuTrait(places: PlacesTrait, cle: Any): Modifier = onPlaced { places.traits[cle] = it; places.bouge() }

/** À poser sur la rangée : dessine le trait sous l'onglet [choisi] (une des [cles], dans l'ordre), et le fait glisser. */
@Composable
fun Modifier.traitGlissant(places: PlacesTrait, cles: List<Any>, choisi: Any?, couleur: Color): Modifier {
    val rang = partGlissante(cles.indexOf(choisi ?: "").toFloat())
    return onPlaced { places.rangee = it; places.bouge() }.drawBehind {
        places.poses
        val r = places.rangee?.takeIf { it.isAttached } ?: return@drawBehind
        val v = rang.value
        if (v < 0f || cles.isEmpty()) return@drawBehind
        val boites = cles.map { k ->
            val c = places.traits[k]?.takeIf { it.isAttached } ?: return@drawBehind
            r.localPositionOf(c, Offset.Zero) to c.size
        }
        val (x, l) = Mouvement.pastilleEntre(v, boites.map { it.first.x to it.second.width.toFloat() }) ?: return@drawBehind
        val (place, taille) = boites[v.toInt().coerceIn(0, boites.size - 1)]
        drawRoundRect(couleur, Offset(x, place.y), Size(l, taille.height.toFloat()), CornerRadius(minOf(2.dp.toPx(), taille.height / 2f)))
    }
}
