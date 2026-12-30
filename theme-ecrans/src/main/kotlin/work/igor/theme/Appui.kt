package work.igor.theme

import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import work.igor.theme.clavier.Saisie
import work.igor.theme.clavier.SaisieIgor
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import work.igor.commun.theme.Mouvement

/*
 * L'appui d'Igor (croquis 176 : « ce qu'on touche s'enfonce »), pour TOUTE l'application.
 *
 * Retour du 23 décembre 2026 : un rectangle sombre apparaissait sous le doigt (un onglet de la barre d'Explorer, le bouton
 * « Ajouter » du casier, dont il débordait). Sans thème Material, Compose montre son indication par défaut : un voile noir
 * à 30 % sur tout le rectangle de l'élément touché, quelle que soit sa forme. À la place, une seule indication, posée une
 * fois en haut de chaque application ([SocleIgor]) : la pièce touchée s'enfonce (elle rétrécit à 97 % en 120 ms, puis
 * ressort en 220 ms avec un léger rebond). Elle ne peint RIEN : aucun voile, aucun rectangle, aucun pixel hors de la forme.
 * Une pièce en relief se CREUSE en même temps ([PartAppui]) : ses ombres du dehors s'effacent, celles du dedans montent.
 *
 * Et le doigt la sent (téléphone seulement : rien sans vibreur) : UN coup net quand il se pose, et rien au relâcher (retour
 * du 23 décembre 2026 : le second coup se sentait comme une double vibration). Tout ce qui se touche passe par ici : aucun écran n'a à le demander.
 */
object AppuiIgor : IndicationNodeFactory {
    /** La taille de la pièce sous le doigt, et celle du rebond quand elle ressort. */
    const val ENFONCE = Mouvement.ENFONCE
    const val REBOND = Mouvement.REBOND

    override fun create(interactionSource: InteractionSource): DelegatableNode = Noeud(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 1_760

    /** Le retour sous le doigt seul, pour une pièce qui a déjà son propre dessin d'appui ou qui n'en veut pas (une pastille, un œil). */
    val SansDessin: IndicationNodeFactory = object : IndicationNodeFactory {
        override fun create(interactionSource: InteractionSource): DelegatableNode = Noeud(interactionSource, dessine = false)
        override fun equals(other: Any?): Boolean = other === this
        override fun hashCode(): Int = 1_761
    }

    /**
     * L'appui sans son coup, pour une pièce dont le geste a déjà le sien : une tuile (allumer, éteindre), un interrupteur
     * ([interrupteur]), une action importante (rien avant la réponse). Un geste, UNE vibration.
     */
    val Muet: IndicationNodeFactory = object : IndicationNodeFactory {
        override fun create(interactionSource: InteractionSource): DelegatableNode = Noeud(interactionSource, sonne = false)
        override fun equals(other: Any?): Boolean = other === this
        override fun hashCode(): Int = 1_762
    }

    /** Ni dessin ni coup : l'œil qui écoute, dont le micro donne le coup quand il s'ouvre. */
    val MuetSansDessin: IndicationNodeFactory = object : IndicationNodeFactory {
        override fun create(interactionSource: InteractionSource): DelegatableNode = Noeud(interactionSource, dessine = false, sonne = false)
        override fun equals(other: Any?): Boolean = other === this
        override fun hashCode(): Int = 1_763
    }

    /** Le même appui, et la pièce s'éclaircit de [voile] (coins de [arrondi]) quand une molette ou un bouton physique la désigne. */
    fun avecFocus(interactionSource: InteractionSource, voile: Float, arrondi: Dp): DelegatableNode = Noeud(interactionSource, voileFocus = voile, arrondi = arrondi)

    private class Noeud(
        private val source: InteractionSource, private val dessine: Boolean = true, private val voileFocus: Float = 0f, private val arrondi: Dp = 0.dp,
        private val sonne: Boolean = true,
    ) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode, LayoutAwareModifierNode {
        private val echelle = Animatable(1f)
        private var enCours: Job? = null
        /** La pièce (verre, bouton plein) posée AVANT le `clickable` sur le même élément : c'est elle qui s'enfonce, matière comprise. */
        private var piece: PieceNoeud? = null
        private var cherchee = false
        private var focus = 0
        /** Les pièces du même élément (une matière posée sur une autre) : toutes se creusent. */
        private var creusees: List<PieceNoeud> = emptyList()

        override fun onAttach() {
            val retour = Retour(currentValueOf(LocalView))
            coroutineScope.launch {
                val presses = mutableListOf<PressInteraction.Press>()
                source.interactions.collect { i ->
                    val avant = presses.isNotEmpty()
                    when (i) {
                        is PressInteraction.Press -> { presses += i; if (sonne) coupDuDoigt(i)?.let(retour::joue) }
                        is PressInteraction.Release -> presses -= i.press
                        is PressInteraction.Cancel -> presses -= i.press
                        is FocusInteraction.Focus -> if (voileFocus > 0f) { focus++; invalidateDraw() }
                        is FocusInteraction.Unfocus -> if (voileFocus > 0f) { focus--; invalidateDraw() }
                    }
                    if (!dessine) return@collect
                    val presse = presses.isNotEmpty()
                    if (presse != avant) {
                        cherchePiece()
                        enCours?.cancel()
                        // « Supprimer les animations » (réglage d'Android) : la pièce est enfoncée ou ne l'est pas, sans mouvement.
                        val fige = currentValueOf(LocalAnimationsReduites) ?: animationsSupprimees(currentValueOf(LocalContext))
                        enCours = coroutineScope.launch {
                            if (fige) echelle.snapTo(if (presse) ENFONCE else 1f)
                            else if (presse) echelle.animateTo(ENFONCE, mouvement(Mouvement.APPUI_MS))
                            else {
                                // Un toucher bref : la pièce finit de s'enfoncer avant de ressortir, sinon on ne verrait rien.
                                echelle.animateTo(ENFONCE, mouvement(Mouvement.APPUI_MS))
                                if (rebondit(currentValueOf(LocalContext))) echelle.animateTo(REBOND, mouvement(Mouvement.APPUI_MS))
                                echelle.animateTo(1f, mouvement(Mouvement.ETAT_MS))
                            }
                        }
                    }
                }
            }
        }

        override fun onDetach() {
            piece?.let { it.echelle = null; it.invalidateDraw() }; creusees.forEach { it.enfonce(null) }
            piece = null; creusees = emptyList(); cherchee = false
        }

        /**
         * La pièce la plus en dehors qui occupe EXACTEMENT le rectangle de ce `clickable` : la matière posée avant lui sur
         * le même élément. Jamais celle d'un parent plus grand : toucher un bouton dans une carte n'enfonce pas la carte.
         */
        private fun cherchePiece() {
            // (Une pièce retirée de l'écran, une tuile dont la matière a changé : on la cherche de nouveau.)
            if (piece?.isAttached == false) { piece = null; cherchee = false }
            if (cherchee) return
            // Pas encore posé à l'écran (un appui avant la première mise en page) : on cherchera une fois posé ([onPlaced]).
            val pose = runCatching { requireLayoutCoordinates().let { it.isAttached && it.size != IntSize.Zero } }.getOrDefault(false)
            if (!pose) return
            cherchee = true
            creusees = piecesDuMemeElement().onEach { p -> p.enfonce { echelle.value } }
            piece = creusees.lastOrNull()?.also { it.echelle = { echelle.value }; it.invalidateDraw() }
            if (piece != null) invalidateDraw()
        }

        override fun onPlaced(coordinates: LayoutCoordinates) { if (!cherchee && echelle.value != 1f) cherchePiece() }

        private fun piecesDuMemeElement(): List<PieceNoeud> {
            fun place(n: DelegatableNode) = runCatching { n.requireLayoutCoordinates().takeIf { it.isAttached }?.let { it.positionInRoot() to it.size } }.getOrNull()
            val mienne = place(this) ?: return emptyList()
            val trouvees = mutableListOf<PieceNoeud>()
            traverseAncestors(ClePiece) { n ->
                val p = n as? PieceNoeud
                val sienne = p?.let(::place)
                if (p != null && sienne != null && sienne.second == mienne.second && (sienne.first - mienne.first).getDistance() < 1f) { trouvees += p; true } else false
            }
            return trouvees
        }

        override fun ContentDrawScope.draw() {
            val e = echelle.value
            if (e == 1f || piece != null) drawContent() else scale(e, e, center) { this@draw.drawContent() }
            if (focus > 0 && voileFocus > 0f && e == 1f) drawRoundRect(Color.White.copy(alpha = voileFocus), cornerRadius = CornerRadius(arrondi.toPx()))
        }
    }
}

private object ClePiece

/** Le coup d'un appui : un seul, quand le doigt se pose. Relâcher, faire défiler ou sortir de la pièce : rien. */
internal fun coupDuDoigt(i: PressInteraction): MotifRetour.Geste? = if (i is PressInteraction.Press) MotifRetour.Geste.APPUI else null

/**
 * Un interrupteur qui se touche (sa ligne entière, ou lui seul) : un coup au toucher, un autre quand la bille arrive au bout
 * ([Retour.commande]) : doux puis franc s'il s'allume, franc puis doux s'il s'éteint.
 */
@Composable
fun Modifier.interrupteur(allume: Boolean, actif: Boolean = true, onClick: () -> Unit): Modifier {
    val retour = retour()
    return clickable(interactionSource = null, indication = AppuiIgor.Muet, enabled = actif, role = Role.Switch) {
        onClick()
        retour.commande(!allume, BOUT_MS)
    }
}

/** Quand la bille touche le bout de son creux : elle ralentit sur la fin de ses 220 ms, l'œil la voit arrivée un peu avant. */
private const val BOUT_MS = 150L

/** La pièce ressort-elle avec un rebond ? Pas sur l'autoradio ([Mouvement.rebondit]). */
private fun rebondit(ctx: android.content.Context): Boolean = Mouvement.rebondit(aUnVibreur(ctx), ctx.resources.configuration.smallestScreenWidthDp)

/**
 * De combien une pièce est enfoncée ([part] : 0 au repos, 1 au fond), pour la matière qui la dessine : elle éteint ses
 * ombres du dehors d'autant et fait monter celles du dedans ([creuxSousLeDoigt]). Donné à [piece], lu au dessin : au repos,
 * rien n'est redessiné ni calculé.
 */
class PartAppui {
    internal var echelle: (() -> Float)? by mutableStateOf(null)
    val part: Float get() = echelle?.let { Mouvement.partEnfoncee(it()) } ?: 0f
}

/**
 * Une PIÈCE : ce qui s'enfonce d'un seul tenant sous le doigt, matière comprise (le relief, la plaque, ses ombres, sa
 * lueur). Un `clickable` posé APRÈS la matière sur le même élément n'atteint que ce qui est dessiné après lui (les
 * lettres) : la pièce, posée en tête de la matière ([verre] le fait), reçoit l'échelle de l'appui et se dessine entière
 * à cette échelle. [lueur] : ce que la pièce dessine sous elle et qui s'éteint sous le doigt (le bouton plein du croquis
 * 176 : « sa lueur s'éteint un instant ») ; elle reçoit de combien la pièce est enfoncée (0 au repos, 1 au fond).
 * [appui] : ce que la matière lit pour se creuser. Sans appui, elle ne fait rien : ni calcul ni dessin de plus.
 */
fun Modifier.piece(appui: PartAppui? = null, lueur: (DrawScope.(enfoncee: Float) -> Unit)? = null): Modifier = this then PieceElement(appui, lueur)

private class PieceElement(private val appui: PartAppui?, private val lueur: (DrawScope.(Float) -> Unit)?) : ModifierNodeElement<PieceNoeud>() {
    override fun create() = PieceNoeud(appui, lueur)
    override fun update(node: PieceNoeud) {
        if (node.lueur !== lueur) { node.lueur = lueur; node.invalidateDraw() }
        node.change(appui)
    }
    override fun equals(other: Any?): Boolean = other is PieceElement && other.lueur === lueur && other.appui === appui
    override fun hashCode(): Int = 31 * (lueur?.hashCode() ?: 0) + (appui?.hashCode() ?: 0)
}

internal class PieceNoeud(private var appui: PartAppui?, var lueur: (DrawScope.(Float) -> Unit)?) : Modifier.Node(), DrawModifierNode, TraversableNode {
    override val traverseKey: Any = ClePiece
    private var enfoncee: (() -> Float)? = null

    /** L'échelle de l'appui en cours, transmise à la matière ; null : plus personne n'appuie. */
    fun enfonce(e: (() -> Float)?) { enfoncee = e; appui?.echelle = e }
    /** L'écran s'est recomposé pendant l'appui : la nouvelle matière reste creusée. */
    fun change(a: PartAppui?) { if (a !== appui) { appui = a; a?.echelle = enfoncee } }

    /** L'échelle que lui donne l'appui ; null : personne n'appuie. */
    var echelle: (() -> Float)? = null

    override fun ContentDrawScope.draw() {
        val e = echelle?.invoke() ?: 1f
        if (e == 1f) { lueur?.invoke(this, 0f); drawContent() }
        else scale(e, e, center) { lueur?.invoke(this, Mouvement.partEnfoncee(e)); this@draw.drawContent() }
    }
}

/**
 * Le socle d'une application d'Igor : ce qui vaut pour tous ses écrans, posé une fois autour du contenu de chaque
 * activité. L'appui ([AppuiIgor]) et les lueurs vivantes du fond ([FondVivant]), à l'autoradio le clavier d'Igor ([Saisie]) ; les fenêtres et les feuilles ouvertes
 * dedans en héritent.
 */
@Composable
fun SocleIgor(clavierIgor: Boolean = Saisie.clavierIgor, contenu: @Composable () -> Unit) = CompositionLocalProvider(LocalIndication provides AppuiIgor) {
    FondVivant {
        // Le rôle s'apprend à l'appairage : ce qui est ouvert passe alors d'un clavier à l'autre sans se refaire.
        val vu by rememberUpdatedState(contenu)
        val corps = remember { movableContentOf { vu() } }
        if (clavierIgor) SaisieIgor(corps) else corps()
    }
}
