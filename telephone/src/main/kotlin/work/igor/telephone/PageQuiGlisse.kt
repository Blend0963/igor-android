package work.igor.telephone

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.IntSize
import work.igor.commun.theme.Mouvement
import work.igor.theme.animationsReduites
import work.igor.theme.mouvement

/**
 * Le passage d'une page à l'autre sur le téléphone (croquis 176, 280 ms) : la nouvelle page arrive par la droite,
 * l'ancienne s'efface en reculant un peu ; « retour » fait l'inverse. L'ancienne page n'est plus composée : c'est son
 * DERNIER DESSIN qui recule (gardé le temps du mouvement, puis rendu). La nouvelle est tout de suite en place : elle se
 * touche et se remplit sans attendre, seul son dessin glisse. [profondeur] : où est la page ; à même profondeur, avec
 * [actif] faux ou les animations supprimées, la page change d'un coup, comme avant.
 */
@Composable
internal fun PageQuiGlisse(cle: Any, profondeur: Int, actif: Boolean, modifier: Modifier = Modifier, contenu: @Composable BoxScope.() -> Unit) {
    if (!actif) { Box(modifier, content = contenu); return }
    val reduit = animationsReduites()
    val contexte = LocalGraphicsContext.current
    val p = remember { Passage(cle, profondeur, contexte.createGraphicsLayer(), contexte.createGraphicsLayer()) }
    DisposableEffect(p) { onDispose { contexte.releaseGraphicsLayer(p.courant); contexte.releaseGraphicsLayer(p.ancien) } }
    // Avant le premier dessin de la nouvelle page : elle n'est jamais montrée une image en place avant de partir du bord.
    SideEffect { p.change(cle, profondeur, reduit) }
    LaunchedEffect(cle) {
        if (p.reste > 0f) {
            animate(p.reste, 0f, animationSpec = mouvement(Mouvement.PAGE_MS)) { v, _ -> p.reste = v }
            p.libere()
        }
    }
    Box(modifier.drawWithContent { with(p) { dessine() } }, content = contenu)
}

/** Les deux dessins (la page en cours, celle qui s'en va) et où en est le passage. Sans horloge : l'essai le pose où il veut. */
internal class Passage(private var cle: Any, private var profondeur: Int, var courant: GraphicsLayer, var ancien: GraphicsLayer) {
    /** Ce qui reste à parcourir : 1 au départ, 0 en place. */
    var reste by mutableFloatStateOf(0f)
    private var sens = 0
    private var aLiberer = false

    fun change(c: Any, prof: Int, reduit: Boolean) {
        if (c == cle) return
        val s = Mouvement.sensPage(profondeur, prof)
        cle = c; profondeur = prof
        if (s == 0 || reduit || courant.size == IntSize.Zero) { reste = 0f; return }
        sens = s
        val a = ancien; ancien = courant; courant = a
        reste = 1f
    }

    /** Le dessin de l'ancienne page (ses images) n'est pas gardé en mémoire une fois parti. */
    fun libere() { aLiberer = true }

    fun ContentDrawScope.dessine() {
        val r = reste
        courant.record { this@dessine.drawContent() }
        if (r <= 0f) {
            if (aLiberer) { aLiberer = false; ancien.record(IntSize(1, 1)) {} }
            courant.alpha = 1f; drawLayer(courant); return
        }
        // La page du dessus (la nouvelle quand on avance, l'ancienne au retour) et celle qui est dessous.
        val dessus = if (sens > 0) courant else ancien
        val dessous = if (sens > 0) ancien else courant
        val entree = if (sens > 0) r else 1f - r
        val bord = Mouvement.bordPage(entree, size.width)
        // (L'opacité est lue par Android au moment de l'affichage, pas au `drawLayer` : ne pas la remettre à 1 ici.)
        dessous.alpha = Mouvement.clartePageDessous(entree); dessus.alpha = 1f
        // Les pages n'ont pas de fond à elles (il ne bouge pas) : celle du dessous s'arrête où commence l'autre.
        clipRect(right = bord) { translate(left = Mouvement.reculPage(entree, size.width)) { drawLayer(dessous) } }
        clipRect { translate(left = bord) { drawLayer(dessus) } }
    }
}
