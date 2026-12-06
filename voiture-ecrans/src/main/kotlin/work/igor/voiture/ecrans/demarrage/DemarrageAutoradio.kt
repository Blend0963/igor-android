package work.igor.voiture.ecrans.demarrage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Planche
import kotlin.math.max

/*
 * Croquis 74, 1.4 « Les lanceurs en compte-tours » : l'habillage de démarrage de l'autoradio, par-dessus l'écran Route.
 * La rangée du bas s'allume comme une barre de régime (les deux derniers crans en rouge) pendant que la pupille de
 * l'œil du milieu se dilate ; au plus haut, tout bat une fois ; puis la lumière monte dans les cartes, de bas en haut ;
 * l'œil file en haut à gauche, à sa place. Les durées et la coupure sont dans [SpecDemarrage].
 *
 * Dessin simple (un voile sombre qui recule vers le haut, des barres sur la rangée, l'œil) : léger pour l'Unisoc de
 * l'autoradio. Non essayé sur le vrai autoradio.
 */

/** Combien de crans a la rangée du bas (« Parler à Igor » + lanceurs + « Plus »). */
private const val CRANS = 8

/**
 * L'habillage, posé par-dessus la Route. [ms] : le temps écoulé ; [coupeeA] : l'instant où la Route est devenue prête
 * (ou le toucher), sinon null ; [reduit] : mouvements réduits (l'état final, sans balayage).
 */
@Composable
fun DemarrageAutoradio(ms: Long, coupeeA: Long? = null, reduit: Boolean = false, modifier: Modifier = Modifier) {
    val opacite = if (reduit) 1f - SpecDemarrage.partReduite(ms) else SpecDemarrage.opacite(ms, coupeeA)
    Canvas(modifier.fillMaxSize()) {
        if (opacite <= 0.001f) return@Canvas
        if (reduit) dessineReduit(ms) else dessine(ms, opacite)
    }
}

/** Où s'arrête l'habillage : la rangée du bas, la zone des cartes, la place de l'œil en haut à gauche. */
private class Gabarit(d: DrawScope) {
    val w = d.size.width
    val h = d.size.height
    val rowBottom = h - d.run { 10.dp.toPx() }
    val rowTop = rowBottom - d.run { 72.dp.toPx() }
    val rowLeft = d.run { 14.dp.toPx() }
    val rowRight = w - d.run { 14.dp.toPx() }
    val bandeauBas = d.run { 61.dp.toPx() }
    val cartesHaut = bandeauBas + d.run { 10.dp.toPx() }
    val cartesBas = rowTop - d.run { 10.dp.toPx() }
    val oeilMx = w / 2
    val oeilMy = h * 0.46f
    val oeilMd = h * 0.20f
    val placeX = d.run { 29.dp.toPx() }
    val placeY = d.run { 30.dp.toPx() }
    val placeD = d.run { 26.dp.toPx() }
}

private fun DrawScope.dessine(ms: Long, opacite: Float) {
    val g = Gabarit(this)
    val front = SpecDemarrage.frontLumiere(ms)
    // La lumière monte : au-dessus de cette ligne, la Route n'est pas encore allumée (voile sombre) ; en dessous, elle paraît.
    val ligne = g.cartesBas - front * (g.cartesBas - g.cartesHaut)
    // Le voile cache le bandeau et les cartes encore éteintes (la « Route vide » du premier dessin).
    val hautVoile = (ligne).coerceAtLeast(0f)
    if (hautVoile > 0f) drawRect(Couleurs.fond.copy(alpha = 0.93f * opacite), size = Size(g.w, hautVoile))
    // Le front chaud de la lumière qui monte.
    if (front > 0f && front < 1f) {
        val bande = 90f
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, 0.5f to Couleurs.teinte(Couleurs.ambre, 0.5f).copy(alpha = 0.22f * opacite), 1f to Color.Transparent,
                startY = ligne - bande, endY = ligne + bande,
            ),
            topLeft = Offset(0f, ligne - bande), size = Size(g.w, bande * 2),
        )
    }
    // La rangée du bas : la barre de régime. Chaque cran s'allume de gauche à droite ; les deux derniers en rouge.
    val ecart = 10.dp.toPx()
    val largeur = (g.rowRight - g.rowLeft - ecart * (CRANS - 1)) / CRANS
    val battement = SpecDemarrage.battement(ms)
    for (i in 0 until CRANS) {
        val x = g.rowLeft + i * (largeur + ecart)
        val allume = SpecDemarrage.cranAllume(i, CRANS, ms)
        val rouge = SpecDemarrage.cranRouge(i, CRANS)
        val k = if (rouge) Couleurs.rouge else Couleurs.texte
        val a = (allume * 0.9f + battement * 0.5f).coerceIn(0f, 1f) * opacite
        if (a <= 0.01f) continue
        dessineCran(x, g.rowTop, largeur, g.rowBottom - g.rowTop, k, a, (allume + battement).coerceIn(0f, 1f))
    }
    // L'œil : au milieu (la pupille dilatée), puis il file à sa place.
    val vol = SpecDemarrage.volOeil(ms)
    val cx = lerp(g.oeilMx, g.placeX, vol)
    val cy = lerp(g.oeilMy, g.placeY, vol)
    val d = lerp(g.oeilMd, g.placeD, vol)
    if (!SpecDemarrage.oeilPose(ms)) {
        val pupille = 46f / 256f + (if (vol <= 0f) SpecDemarrage.dilatationPupille(ms) else 0f)
        dessineOeil(cx, cy, d, opacite, pupille, lueur = SpecDemarrage.niveauBarre(ms) * 0.8f * (1 - vol))
    }
}

/** Mouvements réduits : la rangée et les cartes posées allumées, l'œil déjà à sa place, qui s'efface. */
private fun DrawScope.dessineReduit(ms: Long) {
    val g = Gabarit(this)
    val a = 1f - SpecDemarrage.partReduite(ms)
    if (a <= 0.01f) return
    drawRect(Couleurs.fond.copy(alpha = 0.6f * a), size = Size(g.w, g.cartesBas))
    dessineOeil(g.placeX, g.placeY, g.placeD, a, 46f / 256f, 0f)
}

private fun DrawScope.dessineCran(x: Float, y: Float, w: Float, h: Float, k: Color, a: Float, force: Float) {
    val r = 14.dp.toPx()
    drawRoundRect(
        Couleurs.teinte(k, 0.12f + 0.5f * force).copy(alpha = a), topLeft = Offset(x, y), size = Size(w, h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
    )
    drawRoundRect(
        k.copy(alpha = a * (0.5f + 0.5f * force)), topLeft = Offset(x, y), size = Size(w, h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r), style = Stroke((1.5f + force).dp.toPx()),
    )
}

/** L'œil d'Igor : l'anneau (105/256, épais 36/256) et sa pupille ([pupille] en fraction du diamètre). */
private fun DrawScope.dessineOeil(cx: Float, cy: Float, d: Float, a: Float, pupille: Float, lueur: Float) {
    if (d < 1f || a <= 0.01f) return
    drawCircle(Couleurs.rouge.copy(alpha = a), radius = d * 105f / 256f, center = Offset(cx, cy), style = Stroke(d * 36f / 256f))
    // Une lueur douce sous la pupille quand le régime monte.
    if (lueur > 0.01f) drawCircle(Couleurs.rouge.copy(alpha = a * 0.25f * lueur.coerceIn(0f, 1f)), radius = d * pupille * 1.9f, center = Offset(cx, cy))
    drawCircle(Couleurs.rouge.copy(alpha = a), radius = d * pupille, center = Offset(cx, cy))
}

private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k.coerceIn(0f, 1f)

/**
 * L'orchestrateur : le [contenu] (la Route) dessous, l'habillage de démarrage par-dessus tant qu'il dure. [prete] :
 * la Route est prête (on coupe net) ; un toucher coupe aussi. [reduit] : mouvements réduits. [onFini] : l'habillage
 * s'est retiré. [horloge] : l'heure (les captures la fixent).
 */
@Composable
fun DemarrageAutoradioOverlay(
    prete: Boolean,
    reduit: Boolean = false,
    horloge: () -> Long = System::currentTimeMillis,
    onFini: () -> Unit = {},
    contenu: @Composable () -> Unit,
) {
    val t0 = remember { horloge() }
    var ms by remember { mutableLongStateOf(0L) }
    var coupeeA by remember { mutableStateOf<Long?>(null) }
    var fini by remember { mutableStateOf(false) }

    // La Route devenue prête (le contenu composé) coupe net.
    LaunchedEffect(prete) { if (prete && coupeeA == null) coupeeA = (horloge() - t0).coerceAtLeast(0) }
    LaunchedEffect(Unit) {
        while (!fini) {
            withFrameMillis { ms = (horloge() - t0).coerceAtLeast(0) }
            val base = coupeeA ?: SpecDemarrage.DUREE
            val limite = if (reduit) SpecDemarrage.REDUIT_DUREE else base + SpecDemarrage.FONDU
            if (ms >= limite) { fini = true; onFini() }
        }
    }

    Box(Modifier.fillMaxSize()) {
        contenu()
        if (!fini) Planche {
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(); if (coupeeA == null) coupeeA = max(ms, 0) } } },
            ) {
                DemarrageAutoradio(ms, coupeeA, reduit)
            }
        }
    }
}
