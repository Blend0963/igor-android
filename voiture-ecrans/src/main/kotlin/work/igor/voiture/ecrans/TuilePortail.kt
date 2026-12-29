package work.igor.voiture.ecrans

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import work.igor.voiture.portail.EtatPortail
import work.igor.voiture.portail.PortailVu

/** Ce que dit la tuile « Portail » (croquis 76, planche 2) : un mot et sa couleur. Jamais « ouvert » : personne ne le sait. */
internal data class MotPortail(val mot: String, val couleur: Color, val prete: Boolean)

/** [appui] : le doigt est posé, ou vient de se lever trop tôt. */
internal fun motPortail(p: PortailVu, appui: Boolean): MotPortail = when (p.etat) {
    EtatPortail.Absent, EtatPortail.Deconnecte -> MotPortail("Déconnecté", Couleurs.sourd, false)
    EtatPortail.Pret -> if (appui) MotPortail("Maintenir", Couleurs.ambre, true) else MotPortail(p.nom ?: "Portail", GRIS_BARRE, true)
    EtatPortail.Envoi -> MotPortail("Envoi…", Couleurs.ambre, false)
    EtatPortail.Emis -> MotPortail("Émis", Couleurs.vert, false)
    EtatPortail.Attendre -> MotPortail("Patienter", Couleurs.ambre, false)
    EtatPortail.SansReponse -> MotPortail("Pas de réponse", Couleurs.rouge, false)
    EtatPortail.Echec -> MotPortail("Échec", Couleurs.rouge, false)
    EtatPortail.EnAttente -> MotPortail(p.nom ?: "Portail", Couleurs.sourd, false)
}

/** Pour une fenêtre posée par-dessus : ce qu'on touche dans son vide ne passe pas à ce qu'elle cache. */
internal fun Modifier.arreteToucher(): Modifier = pointerInput(Unit) {}

/** Une demi-seconde : assez pour qu'un frôlement en roulant n'ouvre rien. */
internal const val TENIR_MS = 500

/**
 * Le bouton « Portail » : tenu [TENIR_MS], l'ordre part, une fois par appui. Lever le doigt, sortir de la tuile ou
 * glisser vers un autre onglet annule. Présent dans la barre seulement si le boîtier a été reconnu. Celui de l'interphone
 * se touche simplement : l'écran demande ensuite une confirmation ([EtatEcrans.demande]).
 */
@Composable
internal fun TuilePortail(p: PortailVu, modifier: Modifier, actif: Boolean, onTenu: () -> Unit) {
    val simple = p.interphone
    var tient by remember { mutableStateOf(false) }
    var leveTot by remember { mutableStateOf(false) }
    val tenu by rememberUpdatedState(onTenu)
    val vu = motPortail(p, tient || leveTot)
    val prete = actif && vu.prete
    LaunchedEffect(leveTot, tient) { if (leveTot && !tient) { delay(1_500); leveTot = false } }
    val part by animateFloatAsState(if (tient && prete) 1f else 0f, if (tient) tween(TENIR_MS, easing = LinearEasing) else snap(), label = "portail")
    Column(
        modifier.height(66.dp).clip(RoundedCornerShape(33.dp))
            .drawBehind { if (part > 0f) drawRect(Couleurs.ambre.copy(alpha = 0.28f), size = Size(size.width * part, size.height)) }
            .semantics(mergeDescendants = true) {
                role = Role.Button; contentDescription = listOfNotNull("Portail", p.nom).joinToString(" ")
                stateDescription = if (p.etat == EtatPortail.EnAttente) "En attente de construction" else vu.mot
                if (!prete) disabled()
                else if (simple) onClick("Ouvrir le portail") { tenu(); true }
                else onLongClick("Ouvrir le portail") { tenu(); true }
            }
            .pointerInput(prete, simple) {
                if (!prete) return@pointerInput
                if (simple) {
                    awaitEachGesture { awaitFirstDown(); if (waitForUpOrCancellation() != null) tenu() }
                    return@pointerInput
                }
                try {
                    awaitEachGesture {
                        awaitFirstDown()
                        tient = true; leveTot = false
                        // null : le délai est passé, le doigt toujours posé sur la tuile.
                        val fini = withTimeoutOrNull(TENIR_MS.toLong()) { waitForUpOrCancellation(); true }
                        tient = false
                        if (fini == null) tenu() else leveTot = true
                    }
                } finally { tient = false }
            }
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AuTrait(Trait.Portail, vu.couleur)
        Mot(vu.mot, 14f, vu.couleur, FontWeight.Medium)
    }
}
