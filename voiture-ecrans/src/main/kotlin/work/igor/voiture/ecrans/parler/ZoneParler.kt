package work.igor.voiture.ecrans.parler

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.LocalContexteEcoute
import work.igor.voiture.ecrans.MARGE_BARRE
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.ROUGE_PILULE
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.contour
import work.igor.voiture.ecrans.degradeCss
import work.igor.voiture.ecrans.largeurPilule
import work.igor.voiture.ecrans.lettres
import work.igor.voiture.ecrans.pleine
import work.igor.voiture.ecrans.touche
import work.igor.voiture.ecrans.voile
import work.igor.voiture.ecrans.parler.SpecEcouteAutoradio as S

/*
 * « Parler à Igor » (croquis 201) : la barre animée du mur. La pilule rouge s'étire sur toute la barre du bas ; l'œil, ce
 * qu'Igor entend ou répond, et « Annuler » ou « Stop » au bout. Rien d'autre ne bouge à l'écran. La barre garde tout ce
 * que faisait la zone d'avant : Envoyer, Écouter la musique, Ouvrir dans Deezer, les pièces en roulant, oui ou non,
 * « parlez plus fort », le mode dégradé, l'échec. En roulant, une ligne de réponse (trois au plus à l'arrêt : la barre
 * monte d'autant). La toucher pendant l'écoute ou la réflexion annule ; pendant la réponse, seul Stop agit.
 */
@Composable
fun ZoneParler(
    etat: EtatParler, @Suppress("UNUSED_PARAMETER") heure: String, onArreter: () -> Unit, mouvementsReduits: Boolean = false,
    fermeture: Boolean = false, onFermeture: () -> Unit = {}, modifier: Modifier = Modifier,
    onDeezer: (String) -> Unit = {}, onPiece: (GesteRoulant) -> Unit = {}, onEnvoyer: () -> Unit = {},
    musiqueJouait: Boolean = false, onMusique: () -> Unit = {},
) {
    val ctx = LocalContexteEcoute.current
    val reduits = mouvementsReduits || ctx.mouvementsReduits
    val sorte = S.sorte(etat)
    // 0 : la pilule ; 1 : toute la barre. Mouvements réduits (et les captures) : ouverte d'un coup.
    val etire = remember { Animatable(if (reduits) 1f else 0f) }
    val contenu = remember { Animatable(if (reduits) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduits) return@LaunchedEffect
        launch { contenu.animateTo(1f, tween(S.CONTENU_MS, S.CONTENU_ATTEND_MS)) }
        etire.animateTo(1f, tween(S.ETIRE_MS, easing = RESSORT))
    }
    // La fin : la barre rentre dans sa pilule, puis l'hôte la retire.
    LaunchedEffect(fermeture) {
        if (!fermeture) return@LaunchedEffect
        ctx.onFin(null)
        launch { contenu.animateTo(0f, tween(S.CONTENU_PART_MS)) }
        if (reduits) kotlinx.coroutines.delay(S.REDUIT_MS.toLong()) else etire.animateTo(0f, tween(S.ETIRE_MS, easing = RESSORT))
        onFermeture()
    }
    val arreter = { ctx.onFin(S.motFin(sorte)); onArreter() }
    val repond = etat as? EtatParler.Repond
    val pieces = repond?.let { PiecesEnRoulant.boutons(it.pieces) }.orEmpty()
    val boutons = repond != null && !fermeture && !ctx.manoeuvreProche && (repond.deezer != null || pieces.isNotEmpty())
    val permises = if (ctx.manoeuvreProche) 1 else S.lignesReponse(ctx.enRoulant)
    val pilule = work.igor.voiture.ecrans.LocalLargeurParler.current ?: largeurPilule("Parler à Igor")
    val mesure = rememberTextMeasurer()

    BoxWithConstraints(modifier.fillMaxSize().padding(start = MARGE_BARRE, end = MARGE_BARRE, bottom = 12.dp), contentAlignment = Alignment.BottomStart) {
        // Les lignes dont la réponse a vraiment besoin : la barre ne monte pas pour une phrase courte.
        val place = with(LocalDensity.current) { (maxWidth - 260.dp).roundToPx().coerceAtLeast(1) }
        val lignes = if (repond == null || permises == 1) 1 else remember(repond.texte, place, permises) {
            mesure.measure(repond.texte, lettres(18f), maxLines = permises, constraints = Constraints(maxWidth = place)).lineCount
        }
        val haut by animateDpAsState(S.hauteurZone(sorte, lignes, ctx.manoeuvreProche, boutons).dp, tween(if (reduits) 0 else S.MONTE_MS, easing = FastOutSlowInEasing), label = "hauteur")
        val ecoute = sorte == SorteZone.Ecoute
        val annule = S.appui(sorte) == AppuiZone.Annuler
        Box(
            Modifier.fillMaxWidth().height(haut).drawBehind { fondBarre(etire.value, pilule.toPx(), ecoute) }
                .let { if (annule && !fermeture) it.clickable(interactionSource = null, indication = null, onClickLabel = "Annuler", onClick = arreter) else it }
                .graphicsLayer { alpha = contenu.value },
        ) {
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().height(if (boutons) haut - (S.BOUTON + 8).dp else haut).padding(start = 17.dp, end = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                when (etat) {
                    is EtatParler.Ecoute -> {
                        val m = etat.micro
                        OeilVoix(if (m.faible) Tons.or else ROUGE_OEIL, if (m.niveau > ENTEND) Pupille.Grande else Pupille.Respire, reduits)
                        val petit = listOfNotNull(etat.essai?.takeIf { it.isNotBlank() }?.let { "essai · $it" }, etat.diagnostic?.takeIf { it.isNotBlank() }).joinToString(" · ")
                        val dit = etat.phrase?.takeIf { it.isNotBlank() }
                        Dit("Igor écoute", if (m.faible) PARLEZ_PLUS_FORT else dit?.let { "« ${S.motsEcoute(it)} »" } ?: "", if (m.faible) Tons.or else QUI, petit = petit)
                        if (musiqueJouait) Geste(ECOUTER_LA_MUSIQUE, Trait.Note, onClick = onMusique)
                        Geste(ENVOYER, Trait.Envoi, actif = ReglesParler.envoiPossible(etat), onClick = onEnvoyer)
                        Geste("Annuler", onClick = arreter)
                    }
                    is EtatParler.Musique -> {
                        DisqueMusique(50.dp, tourne = !reduits)
                        Dit(if (etat.cherche) "Igor cherche" else "Igor écoute la musique", if (etat.cherche) CHERCHE_MORCEAU else ECOUTE_MORCEAU, QUI)
                        if (!etat.cherche) Egaliseur(etat.niveau, etat.tick, 120.dp, 34.dp, barres = 9, couleur = Tons.bleu)
                        Geste("Annuler", onClick = arreter)
                    }
                    is EtatParler.Reflechit -> {
                        OeilVoix(Tons.blanc, Pupille.Tourne, reduits)
                        Dit("Igor réfléchit", etat.texte.trim().let { if (it.isEmpty()) "" else "« ${S.motsEcoute(it)} »" }, QUI)
                        Geste("Annuler", onClick = arreter)
                    }
                    is EtatParler.Repond -> {
                        if (etat.deezer != null || etat.enregistree) DisqueMusique(50.dp, tourne = false) else OeilVoix(ROUGE_OEIL, Pupille.Parle, reduits)
                        val sous = listOfNotNull(sousReponse(etat).ifEmpty { null }, if (etat.enregistree) "✓ $ENREGISTREE" else null).joinToString(" · ")
                        Dit(if (sous.isEmpty()) "Igor répond" else "Igor répond · $sous", etat.texte, QUI, lignes)
                        Stop(arreter)
                    }
                    is EtatParler.Echec -> {
                        OeilVoix(Tons.or, Pupille.Fixe, reduits)
                        Dit("Igor", etat.texte, Tons.or, 2)
                        Stop(arreter)
                    }
                }
            }
            if (boutons && repond != null) Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 9.dp, end = 9.dp, bottom = 9.dp).height(S.BOUTON.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pieces.isNotEmpty()) RangeeEnRoulant(pieces, onPiece, Modifier.weight(1f), hauteur = S.BOUTON.dp)
                repond.deezer?.let { n -> Geste(OUVRIR_DEEZER, Trait.Note, onClick = { onDeezer(n) }) }
            }
        }
    }
}

/** Le ressort du mur, comme une courbe de [S.ETIRE_MS]. */
private val RESSORT = Easing { S.ressort(it * S.ETIRE_MS / 1000f) }

private val FOND_ECOUTE = degradeCss(180f, listOf(Color(0xFF4A1A1F), Color(0xFF2C0E12)))
private val FOND_CALME = degradeCss(170f, listOf(Color(0xFF3C3C3C), Color(0xFF2B2B2B)))
private val LISERE_ECOUTE = Color(0x8CE84648)
private val LISERE_CALME = Color(0x1CFFFFFF)
private val ROUGE_OEIL = Color(0xFFFF5A63)
private val QUI = Color(0xFFD5CEC3)
/** Le niveau du micro à partir duquel la pupille s'ouvre. */
private const val ENTEND = 0.35f

/** Le fond de la barre, vu à travers une découpe qui va de la pilule ([part] 0) à toute la barre (1). */
private fun DrawScope.fondBarre(part: Float, pilule: Float, ecoute: Boolean) {
    val bord = 8.dp.toPx(); val reste = 1f - part
    val gauche = (bord * reste).coerceAtLeast(0f)
    val droite = (size.width - (size.width - bord - pilule) * reste).coerceIn(gauche + 1f, size.width)
    val haut = ((size.height - 82.dp.toPx() + bord) * reste).coerceAtLeast(0f)
    val bas = (size.height - bord * reste).coerceAtMost(size.height)
    val decoupe = Path().apply { addRoundRect(RoundRect(gauche, haut, droite, bas, CornerRadius((33 + 8 * part).dp.toPx()))) }
    clipPath(decoupe) {
        drawRect(if (ecoute) FOND_ECOUTE else FOND_CALME)
        contour(if (ecoute) LISERE_ECOUTE else LISERE_CALME, 41.dp.toPx())
    }
}

private enum class Pupille { Respire, Grande, Tourne, Parle, Fixe }
private val VIVE = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** L'œil de la barre (50, bord de 3,5, pupille de 17) : il respire à l'écoute, s'ouvre quand il entend, tourne en pointillé quand il réfléchit. */
@Composable
private fun OeilVoix(c: Color, p: Pupille, reduits: Boolean) {
    val grande = animateFloatAsState(if (p == Pupille.Grande) 1.6f else 1f, tween(if (reduits) 0 else 160, easing = VIVE), label = "pupille")
    // Une seule horloge, et seulement pour l'état qui bouge.
    val battement = if (reduits || p == Pupille.Fixe || p == Pupille.Grande) null else androidx.compose.runtime.key(p) {
        rememberInfiniteTransition(label = "œil").animateFloat(
            0f, 1f, infiniteRepeatable(
                tween(when (p) { Pupille.Tourne -> 6_000; Pupille.Parle -> 800; else -> 1_800 }, easing = if (p == Pupille.Tourne) LinearEasing else FastOutSlowInEasing),
                if (p == Pupille.Tourne) RepeatMode.Restart else RepeatMode.Reverse,
            ), label = "battement",
        )
    }
    Canvas(Modifier.size(50.dp).graphicsLayer {
        val b = battement?.value ?: 0f
        if (p == Pupille.Tourne) rotationZ = 360f * b
        if (p == Pupille.Respire) { scaleX = 1f + 0.06f * b; scaleY = scaleX }
    }) {
        val e = 3.5.dp.toPx(); val r = (size.minDimension - e) / 2
        val tour = (2 * Math.PI * r).toFloat()
        // Les tirets d'une bordure CSS « dashed » : deux fois l'épaisseur, autant de vide, un nombre entier sur le tour.
        val n = Math.round(tour / (4 * e)).coerceAtLeast(1)
        drawCircle(c, r, style = Stroke(e, pathEffect = if (p == Pupille.Tourne) PathEffect.dashPathEffect(floatArrayOf(tour / n / 2, tour / n / 2)) else null))
        val k = grande.value * if (p == Pupille.Parle) 1f - 0.28f * (battement?.value ?: 0f) else 1f
        drawCircle(c, 8.5.dp.toPx() * k)
    }
}

/** Le mot de l'état (21) et ce qui est entendu ou répondu (18) ; [petit] : l'essai du micro. */
@Composable
private fun RowScope.Dit(mot: String, texte: String, couleur: Color, lignes: Int = 1, petit: String = "") {
    Column(Modifier.weight(1f)) {
        Mot(mot, 21f, poids = FontWeight.Medium)
        if (texte.isNotEmpty()) Mot(texte, 18f, couleur, lignes = lignes)
        if (petit.isNotEmpty()) Mot(petit, 13f, Tons.gris)
    }
}

/** Un bouton de la barre : 64 de haut, un voile clair, le mot en 19. */
@Composable
private fun Geste(nom: String, trait: Trait? = null, actif: Boolean = true, onClick: () -> Unit) {
    val c = if (actif) Tons.texte else Tons.texte.copy(alpha = 0.4f)
    Row(
        Modifier.height(S.BOUTON.dp).voile(32.dp, Color(0x1AFFFFFF)).touche(nom, actif, onClick).padding(horizontal = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (trait != null) AuTrait(trait, c)
        Mot(nom, 19f, c, FontWeight.Medium)
    }
}

/** « Stop » : rouge plein, le carré de l'arrêt. */
@Composable
private fun Stop(onClick: () -> Unit) {
    Row(
        Modifier.height(S.BOUTON.dp).pleine(32.dp, ROUGE_PILULE).touche("Arrêter", onClick = onClick).padding(horizontal = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(17.dp)) { drawRoundRect(Color.White, cornerRadius = CornerRadius(4.dp.toPx())) }
        Mot("Stop", 19f, Color.White, FontWeight.Medium)
    }
}

/** Après « Igor répond » : oui ou non, le mode dégradé, le morceau. */
private fun sousReponse(e: EtatParler.Repond): String = when {
    e.ouiNon -> "dites « oui » ou « non »"
    e.degrade -> MODE_DEGRADE_VOITURE
    else -> PiecesEnRoulant.ligneMusique(e.pieces) ?: ""
}
