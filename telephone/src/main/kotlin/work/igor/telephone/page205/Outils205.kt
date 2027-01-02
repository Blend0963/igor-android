package work.igor.telephone.page205

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Board
import work.igor.commun.Card
import work.igor.commun.EntityState
import work.igor.commun.TileLook
import work.igor.commun.TileSpec
import work.igor.commun.View
import work.igor.commun.ecran.OngletsTelephone
import work.igor.commun.ecran.RolePage
import work.igor.commun.tileColour
import work.igor.commun.tileLook
import work.igor.telephone.MdiIcon
import work.igor.telephone.cards.AnyCard
import work.igor.telephone.cards.CardEnv

/*
 * Ce que se partagent les pages de la maison : où mener (une autre page, un écran), les cartes qu'une page ne redessine pas,
 * et la tuile d'un appareil. Une page redessinée finit toujours par [AutresCartes] : ce que le croquis ne montre pas reste là.
 */

/** Où mènent les pages : [sorties], hors des pages ; [va], une page par son rôle (null : elle n'existe pas ici) ; [ouvre], par sa clé. */
class Chemins(val sorties: SortiesTelephone = SortiesTelephone(), private val roles: Map<RolePage, String> = emptyMap(), val ouvre: (String) -> Unit = {}, val board: Board? = null) {
    fun va(r: RolePage): (() -> Unit)? = roles[r]?.let { p -> { ouvre(p) } }
    /** La vue du tableau (sous-vues comprises) qui contient une telle carte ; [sauf] : pas celle-ci. */
    fun vue(sauf: String? = null, carte: (Card) -> Boolean): (() -> Unit)? =
        board?.views?.filter { it.path != sauf }?.sortedBy { v -> OngletsTelephone.cartes(v).size }?.firstOrNull { v -> OngletsTelephone.cartes(v).any(carte) }?.let { v -> { ouvre(v.path) } }
}
val LocalChemins = compositionLocalOf { Chemins() }

/** Les cartes d'une vue, celles des grilles comprises. */
internal fun View.cartes(): List<Card> = OngletsTelephone.cartes(this)

/** Les cartes de la vue que la page n'a pas redessinées ([prises]), comme partout ailleurs ; une grille entamée garde le reste. */
@Composable
internal fun AutresCartes(vue: View, prises: Collection<Card>, env: CardEnv) {
    fun reste(c: Card): Card? = when {
        prises.any { it === c } -> null
        c is Card.Grid -> c.cards.mapNotNull(::reste).let { l -> if (l.isEmpty()) null else if (l.size == c.cards.size) c else if (l.size == 1) l[0] else c.copy(cards = l) }
        else -> c
    }
    val l = remember(vue, prises) { vue.columns.flatten().mapNotNull(::reste) }
    if (l.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth()) {
        val large = maxWidth
        Column(verticalArrangement = Arrangement.spacedBy(20.u)) { l.forEach { AnyCard(it, env, large) } }
    }
}

/** L'heure qu'il est, relue à chaque minute ; dans une capture, celle de [CardEnv.now]. */
@Composable
internal fun maintenant(env: CardEnv): ZonedDateTime {
    var t by remember { mutableStateOf(env.now()) }
    if (!LocalInspectionMode.current) LaunchedEffect(Unit) { while (true) { delay(60_000L - System.currentTimeMillis() % 60_000L + 5); t = env.now() } }
    return t
}

/** Lit [lire] tant que la page est regardée ([visible]) et l'application devant, puis toutes les [chaque] ms ; la dernière valeur reste. */
@Composable
internal fun <T> tantQueVue(visible: Boolean, depart: T, chaque: Long, lire: suspend () -> T): T {
    var v by remember { mutableStateOf(depart) }
    val devant = LocalLifecycleOwner.current
    if (!LocalInspectionMode.current) LaunchedEffect(visible) {
        if (visible) devant.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { v = lire(); delay(chaque) } }
    }
    return v
}

/** La tuile d'un appareil, comme sur le croquis : mêmes règles, mêmes gestes et même vibration qu'avant (TilesCard). [sansGeste] : juste dessinée. */
@Composable
internal fun TuileMaison(t: TileSpec, env: CardEnv, modifier: Modifier = Modifier, sansGeste: Boolean = false) {
    val etat = t.entity?.let(env.states::get)
    val look = if (t.alarm) TileLook(false, null, "régler") else tileLook(t, etat)
    val nom = t.name ?: etat?.name ?: t.entity ?: ""
    val dessin = if (!look.on && t.iconOff != null) t.iconOff else t.icon ?: (etat?.attributes?.get("icon") as? JsonPrimitive)?.content
    val domaine = etat?.domain ?: t.entity?.substringBefore('.')
    Tuile(
        nom, look.detail, modifier, couleur = tileColour(t, etat, look)?.let { Color(it) }, pale = look.gone, attente = t.entity in env.pending, alerte = look.alarm, muette = true,
        onLong = { env.onLong(t) }, onClick = { env.onTap(t) }, sansGeste = sansGeste,
    ) { c -> if (domaine == "cover" && dessin == null) Picto(Traits205.volet, c, 32.u) else MdiIcon(dessin ?: if (domaine == "light") "mdi:lightbulb" else null, c, 32.u) }
}

/** Les tuiles d'une vue par entité : la pastille d'un appareil sur la maquette fait exactement ce que fait sa tuile. */
@Composable
internal fun tuilesDuTableau(): Map<String, TileSpec> {
    val b = LocalChemins.current.board
    return remember(b) { b?.views.orEmpty().flatMap { it.cartes() }.filterIsInstance<Card.Tiles>().flatMap { it.tiles }.filter { it.entity != null }.reversed().associateBy { it.entity!! } }
}

/** Le nombre d'un état (« 21.4 »), ou null. */
internal fun EntityState?.nombre(): Double? = this?.state?.toDoubleOrNull()?.takeIf { it.isFinite() }
internal fun EntityState.attribut(cle: String): String? = (attributes[cle] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

/** De grands chiffres dans une ligne de [h], comme sur le croquis : Android donnerait plus de place à la lettre, au-dessus et au-dessous. */
internal fun Modifier.hauteurDeLettres(h: Dp): Modifier = layout { m, c -> val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity)); val v = h.roundToPx(); layout(p.width, v) { p.place(0, (v - p.height) / 2) } }
