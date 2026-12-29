package work.igor.voiture.ecrans.portails

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import work.igor.theme.animationsReduites
import work.igor.theme.creux
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.arreteToucher
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.touche
import work.igor.voiture.portail.EtatPortail
import work.igor.voiture.portail.PortailVu

/** Une seconde : la même impulsion ouvre ou ferme, un frôlement ne doit jamais l'envoyer. */
internal const val TENIR_MS = 1_000
/** Sans geste, la fenêtre s'en va : elle couvre la route. */
internal const val FENETRE_MS = 45_000L
internal const val SANS_NOM = "Portail"

/** Ce que dit la carte d'un portail : un mot, sa couleur, et s'il se commande. Jamais « ouvert » ni « fermé » : personne ne le sait. */
internal data class MotPortail(val mot: String, val couleur: Color, val pret: Boolean = false)

/** [tient] : le doigt est posé ; [leveTot] : il vient de se lever avant la fin. */
internal fun motPortail(e: EtatPortail, tient: Boolean = false, leveTot: Boolean = false): MotPortail = when (e) {
    EtatPortail.Absent, EtatPortail.Deconnecte -> MotPortail("Déconnecté", Couleurs.sourd)
    EtatPortail.Pret -> if (tient) MotPortail("Maintenir", Couleurs.ambre, true) else if (leveTot) MotPortail("Maintenir une seconde", Couleurs.ambre, true) else MotPortail("Maintenir", Tons.gris, true)
    EtatPortail.Envoi -> MotPortail("Envoi", Couleurs.ambre)
    EtatPortail.Emis -> MotPortail("Impulsion envoyée", Couleurs.vert)
    EtatPortail.Attendre -> MotPortail("Patienter", Couleurs.ambre)
    EtatPortail.SansReponse -> MotPortail("Sans réponse", Couleurs.rouge)
    EtatPortail.Echec -> MotPortail("Échec", Couleurs.rouge)
    EtatPortail.EnAttente -> MotPortail("En attente", Couleurs.sourd)
}

/**
 * La fenêtre « Portails » (croquis 238, choix A) : une carte par portail, toutes identiques, que l'ordre parte par le boîtier
 * branché ou par l'interphone. Maintenir [TENIR_MS] : l'anneau se remplit, l'impulsion part, une fois par appui.
 */
@Composable
internal fun FenetrePortails(portails: List<PortailVu>, actif: Boolean, modifier: Modifier = Modifier, onFerme: () -> Unit, onTenu: (PortailVu) -> Unit) {
    var gestes by remember { mutableStateOf(0) }
    val ferme by rememberUpdatedState(onFerme)
    LaunchedEffect(gestes, portails.map { it.etat }) { delay(FENETRE_MS); ferme() }
    Column(modifier.width(if (portails.size > 1) 900.dp else 484.dp).relief(40.dp).arreteToucher().padding(start = 34.dp, end = 34.dp, top = 24.dp, bottom = 34.dp)) {
        Row(Modifier.fillMaxWidth().height(60.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Mot(if (portails.size > 1) "Portails" else SANS_NOM, 28f, poids = FontWeight.Light)
            Box(Modifier.size(60.dp).touche("Fermer", onClick = onFerme), Alignment.Center) { AuTrait(Trait.Croix, Tons.gris, 28.dp) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(26.dp)) {
            for (p in portails) key(p.numero) { CartePortail(p, actif, Modifier.weight(1f), { gestes++ }) { onTenu(p) } }
        }
    }
}

@Composable
private fun CartePortail(p: PortailVu, actif: Boolean, modifier: Modifier, onPose: () -> Unit, onTenu: () -> Unit) {
    var tient by remember { mutableStateOf(false) }
    var leveTot by remember { mutableStateOf(false) }
    val tenu by rememberUpdatedState(onTenu); val pose by rememberUpdatedState(onPose)
    val vu = motPortail(p.etat, tient, leveTot)
    val pret = actif && vu.pret
    LaunchedEffect(leveTot, tient) { if (leveTot && !tient) { delay(2_000); leveTot = false } }
    val part by animateFloatAsState(if (tient && pret) 1f else 0f, if (tient) tween(TENIR_MS, easing = LinearEasing) else snap(), label = "portail")
    Column(
        modifier.height(300.dp).relief(30.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button; contentDescription = "Portail ${p.nom.orEmpty()}".trim(); stateDescription = vu.mot
                if (!pret) disabled() else onLongClick("Envoyer une impulsion") { tenu(); true }
            }
            .pointerInput(pret) {
                if (!pret) return@pointerInput
                try {
                    awaitEachGesture {
                        awaitFirstDown()
                        tient = true; leveTot = false; pose()
                        // null : le délai est passé, le doigt toujours posé sur la carte.
                        val fini = withTimeoutOrNull(TENIR_MS.toLong()) { waitForUpOrCancellation(); true }
                        tient = false
                        if (fini == null) tenu() else leveTot = true
                    }
                } finally { tient = false }
            },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Anneau(p.etat, vu, part)
        Mot(p.nom ?: SANS_NOM, 31f, if (vu.couleur == Couleurs.sourd) Tons.gris else Tons.texte, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp))
        Mot(vu.mot, 20f, vu.couleur, modifier = Modifier.padding(top = 4.dp))
    }
}

/** L'anneau : il se remplit sous le doigt, tourne pendant l'envoi, reste plein et vert quand l'impulsion est partie. */
@Composable
private fun Anneau(e: EtatPortail, vu: MotPortail, part: Float) {
    val tourne = e == EtatPortail.Envoi
    val angle = if (tourne && !animationsReduites()) rememberInfiniteTransition(label = "envoi").animateFloat(0f, 360f, infiniteRepeatable(tween(1_100, easing = LinearEasing), RepeatMode.Restart), label = "envoi").value else 0f
    Box(
        Modifier.size(150.dp).creux(75.dp).drawBehind {
            val t = 6.dp.toPx(); val m = t / 2 + 3.dp.toPx()
            fun arc(c: Color, depart: Float, tour: Float) = drawArc(c, depart - 90f, tour, false, Offset(m, m), Size(size.width - 2 * m, size.height - 2 * m), style = Stroke(t, cap = StrokeCap.Round))
            when {
                tourne -> arc(vu.couleur, angle, 80f)
                e == EtatPortail.Emis || e == EtatPortail.SansReponse || e == EtatPortail.Echec -> arc(vu.couleur, 0f, 360f)
                part > 0f -> arc(Couleurs.ambre, 0f, 360f * part)
            }
        }, Alignment.Center,
    ) { AuTrait(if (e == EtatPortail.Emis) Trait.Ok else Trait.Portail, if (vu.pret) Tons.texte else vu.couleur, 64.dp) }
}
