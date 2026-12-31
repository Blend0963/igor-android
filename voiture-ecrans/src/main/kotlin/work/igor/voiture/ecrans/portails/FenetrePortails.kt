package work.igor.voiture.ecrans.portails

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import work.igor.theme.creux
import work.igor.voiture.PositionVoiture
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Confirmation
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.arreteToucher
import work.igor.theme.defileSansCouper
import work.igor.voiture.ecrans.degradeCss
import work.igor.voiture.ecrans.pleine
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.touche
import work.igor.voiture.portail.Eloignement
import work.igor.voiture.portail.EtatPortail
import work.igor.voiture.portail.PortailVu

/** Une seconde : la même impulsion ouvre ou ferme, un frôlement ne doit jamais l'envoyer. */
internal const val TENIR_MS = 1_000
/** Sans geste, le menu s'en va. */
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

/** Loin du portail, ou position inconnue : la question à poser avant l'impulsion ; null : elle part tout de suite. */
internal fun questionPortail(g: GesteAutoradio.OuvrirPortail, portails: List<PortailVu>, voiture: PositionVoiture?, maintenant: Long): Confirmation? {
    val p = portails.firstOrNull { it.numero == g.numero } ?: return null
    val nom = p.nom ?: SANS_NOM
    return when (val e = Eloignement.de(p.lieu, voiture, maintenant)) {
        is Eloignement.A -> if (e.aConfirmer) Confirmation(g, "$nom semble loin", "${e.mot} d'ici", "Confirmer") else null
        Eloignement.Inconnu -> Confirmation(g, "Position inconnue", "Distance de $nom non vérifiée", "Confirmer")
        Eloignement.SansLieu -> null
    }
}

/**
 * Le menu « Portails » (croquis 241, choix A), au-dessus de son bouton : une ligne par portail, le plus proche en premier, que
 * l'ordre parte par le boîtier branché ou par l'interphone. Maintenir [TENIR_MS] : la ligne se remplit, l'impulsion part, une fois par appui.
 */
@Composable
internal fun MenuPortails(portails: List<PortailVu>, voiture: PositionVoiture?, maintenant: Long, actif: Boolean, modifier: Modifier = Modifier, onFerme: () -> Unit, onTenu: (PortailVu) -> Unit) {
    var gestes by remember { mutableStateOf(0) }
    val ferme by rememberUpdatedState(onFerme)
    LaunchedEffect(gestes, portails.map { it.etat }) { delay(FENETRE_MS); ferme() }
    // L'ordre est celui de l'ouverture : une ligne ne change jamais de place sous le doigt.
    val rang = remember { Eloignement.range(portails, voiture, maintenant).map { it.numero } }
    val vus = portails.sortedBy { p -> rang.indexOf(p.numero).let { if (it < 0) rang.size else it } }
    Column(
        modifier.width(640.dp).heightIn(max = 538.dp).relief(38.dp, fond = FOND_MENU).arreteToucher().then(if (vus.size > 4) Modifier.defileSansCouper() else Modifier).padding(16.dp),
        Arrangement.spacedBy(12.dp),
    ) { for (p in vus) key(p.numero) { LignePortail(p, Eloignement.de(p.lieu, voiture, maintenant), actif, { gestes++ }) { onTenu(p) } } }
}

@Composable
private fun LignePortail(p: PortailVu, loin: Eloignement, actif: Boolean, onPose: () -> Unit, onTenu: () -> Unit) {
    var tient by remember { mutableStateOf(false) }
    var leveTot by remember { mutableStateOf(false) }
    val tenu by rememberUpdatedState(onTenu); val pose by rememberUpdatedState(onPose)
    val vu = motPortail(p.etat, tient, leveTot)
    val pret = actif && vu.pret
    LaunchedEffect(leveTot, tient) { if (leveTot && !tient) { delay(2_000); leveTot = false } }
    val part by animateFloatAsState(if (tient && pret) 1f else 0f, if (tient) tween(TENIR_MS, easing = LinearEasing) else snap(), label = "portail")
    val distance = when (loin) { is Eloignement.A -> loin.mot; Eloignement.Inconnu -> "Position inconnue"; Eloignement.SansLieu -> null }
    Row(
        Modifier.fillMaxWidth().height(118.dp).relief(28.dp).clip(RoundedCornerShape(28.dp))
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
                        // null : le délai est passé, le doigt toujours posé sur la ligne.
                        val fini = withTimeoutOrNull(TENIR_MS.toLong()) { waitForUpOrCancellation(); true }
                        tient = false
                        if (fini == null) tenu() else leveTot = true
                    }
                } finally { tient = false }
            }
            .drawBehind { if (part > 0f) drawRect(Brush.horizontalGradient(listOf(Couleurs.ambre.copy(alpha = .13f), Couleurs.ambre.copy(alpha = .4f)), 0f, size.width * part), size = size.copy(width = size.width * part)) }
            .padding(start = 18.dp, end = 26.dp),
        Arrangement.spacedBy(20.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(82.dp).creux(41.dp), Alignment.Center) { AuTrait(if (p.etat == EtatPortail.Emis) Trait.Ok else Trait.Portail, if (vu.pret) Tons.texte else vu.couleur, 38.dp) }
        Column(Modifier.weight(1f)) {
            Mot(p.nom ?: SANS_NOM, 29f, if (vu.couleur == Couleurs.sourd) Tons.gris else Tons.texte)
            distance?.let { Mot(it, 19f, if ((loin as? Eloignement.A)?.pres == true) Couleurs.vert else Tons.gris, modifier = Modifier.padding(top = 2.dp)) }
        }
        Mot(vu.mot, 20f, vu.couleur)
    }
}

/** « <Nom> semble loin » : rien ne part sans « Confirmer ». Sans réponse, la question s'en va, et l'ordre avec elle. */
@Composable
internal fun ConfirmePortail(c: Confirmation, modifier: Modifier = Modifier, onNon: () -> Unit, onOui: () -> Unit) {
    val non by rememberUpdatedState(onNon)
    LaunchedEffect(c) { delay(FENETRE_MS); non() }
    Column(modifier.width(640.dp).relief(38.dp).arreteToucher().padding(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AuTrait(Trait.Alerte, Couleurs.ambre, 58.dp)
        Mot(c.titre, 42f, poids = FontWeight.Light, modifier = Modifier.padding(top = 14.dp))
        Mot(c.detail, 24f, Tons.gris, modifier = Modifier.padding(top = 10.dp, bottom = 34.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp)) {
            Box(Modifier.weight(1f).height(80.dp).relief(40.dp).touche("Annuler", onClick = onNon), Alignment.Center) { Mot("Annuler", 24f) }
            Box(Modifier.weight(1f).height(80.dp).pleine(40.dp, AMBRE_PLEIN, Color(0x55E2A94A), 6.dp, 20.dp).touche(c.bouton, onClick = onOui), Alignment.Center) { Mot(c.bouton, 24f, Color(0xFF2A1C05), FontWeight.Medium) }
        }
    }
}

private val FOND_MENU = degradeCss(160f, listOf(Color(0xFF4A4947), Color(0xFF333332)))
private val AMBRE_PLEIN = degradeCss(150f, listOf(Color(0xFFF0C069), Color(0xFFCF9434)))
