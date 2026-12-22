package work.igor.explorer.ecrans.sport.appli

import work.igor.explorer.ecrans.sport.*

import android.animation.ValueAnimator
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/**
 * La fiche d'une séance qui défile comme une page (retour du 20 décembre : « comme avant, comme Strava ») : faire
 * défiler vers le haut la monte d'abord, puis son contenu défile ; revenu au début du contenu, continuer vers le bas
 * la redescend. La poignée la tire aussi.
 * Tout est en pixels ; sans Compose, la règle est essayée telle quelle (FicheMontanteTest).
 */
object FicheMontante {
    /** Ce que la fiche prend d'un défilement vers le haut ([delta] négatif) avant le contenu : ce qui lui manque. */
    fun avantLeContenu(hauteur: Float, delta: Float, max: Float): Float =
        if (delta < 0f && hauteur < max) delta.coerceAtLeast(hauteur - max) else 0f

    /** Ce que la fiche prend de ce que le contenu n'a pas pu défiler vers le bas ([reste] positif, contenu au début). */
    fun apresLeContenu(hauteur: Float, reste: Float, min: Float): Float =
        if (reste > 0f && hauteur > min) reste.coerceAtMost(hauteur - min) else 0f

    /** La hauteur après un déplacement [delta] du doigt (négatif vers le haut), entre [min] et [max]. */
    fun hauteur(hauteur: Float, delta: Float, min: Float, max: Float): Float = (hauteur - delta).coerceIn(min, maxOf(min, max))
}

/**
 * La fiche d'une séance à crans (croquis 164, planche B) : tirée par la poignée ou en faisant défiler, elle se pose au
 * lâcher sur le cran voulu ([CransFiche.auLacher]). [disponible] est la hauteur au-dessus des onglets ; [onCran] dit le
 * cran choisi. Animations coupées dans Android : elle s'y pose d'un coup.
 */
@Composable
fun FicheQuiMonte(disponible: Dp, cran: CranFiche, onCran: (CranFiche) -> Unit, modifier: Modifier = Modifier, contenu: @Composable () -> Unit) {
    val densite = LocalDensity.current.density
    val hauteurs = CransFiche.hauteurs(disponible.value)
    val min = hauteurs.first() * densite
    val max = hauteurs.last() * densite
    val cible = hauteurs[cran.ordinal] * densite
    val h = remember { mutableFloatStateOf(cible) }
    var tire by remember { mutableStateOf(false) }
    LaunchedEffect(cible, tire) {
        if (tire) return@LaunchedEffect
        if (!ValueAnimator.areAnimatorsEnabled()) h.floatValue = cible
        else animate(h.floatValue, cible, animationSpec = tween(250)) { v, _ -> h.floatValue = v }
    }
    val choisit by rememberUpdatedState(onCran)
    // [vitesse] en pixels par seconde, positive vers le bas.
    fun lache(vitesse: Float) {
        choisit(CransFiche.auLacher(h.floatValue / densite, vitesse / densite, hauteurs))
        tire = false
    }
    val lien = remember(min, max) {
        object : NestedScrollConnection {
            private fun bouge(pris: Float) {
                if (pris == 0f) return
                tire = true
                h.floatValue = FicheMontante.hauteur(h.floatValue, pris, min, max)
            }

            // Seul le doigt déplace la fiche : l'élan du contenu qui arrive au début ne la fait pas descendre.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val pris = if (source == NestedScrollSource.UserInput) FicheMontante.avantLeContenu(h.floatValue, available.y, max) else 0f
                bouge(pris)
                return Offset(0f, pris)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val pris = if (source == NestedScrollSource.UserInput) FicheMontante.apresLeContenu(h.floatValue, available.y, min) else 0f
                bouge(pris)
                return Offset(0f, pris)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!tire) return Velocity.Zero
                // Arrivée en haut : l'élan reste au contenu.
                val enHaut = h.floatValue >= max - 0.5f
                lache(if (enHaut) 0f else available.y)
                return if (enHaut) Velocity.Zero else available
            }
        }
    }
    val poignee = rememberDraggableState { d -> h.floatValue = FicheMontante.hauteur(h.floatValue, d, min, max) }
    Column(modifier.fillMaxWidth().height((h.floatValue / densite).dp).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
        .background(TenueSport.feuille).nestedScroll(lien)) {
        Box(Modifier.fillMaxWidth().draggable(poignee, Orientation.Vertical, onDragStarted = { tire = true }, onDragStopped = { lache(it) })
            .padding(top = 8.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(androidx.compose.ui.graphics.Color(0x33FFFFFF)))
        }
        Box(Modifier.weight(1f)) { contenu() }
    }
}
