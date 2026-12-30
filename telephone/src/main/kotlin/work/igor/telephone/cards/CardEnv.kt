package work.igor.telephone.cards

import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.ButtonSpec
import work.igor.commun.BankCard
import work.igor.commun.Card
import work.igor.commun.EnergyCard
import work.igor.commun.HistoryCard
import work.igor.commun.MusicCard
import work.igor.commun.SecurityCard
import work.igor.commun.SoundCard
import work.igor.commun.EntityState
import work.igor.commun.Go
import work.igor.commun.ServiceCall
import work.igor.commun.TileSpec
import work.igor.telephone.Barlow
import work.igor.telephone.IgorColors

/** What every card reads and how it acts: a card never talks to the network itself. */
data class CardEnv(
    val states: Map<String, EntityState>,
    val pending: Set<String> = emptySet(),
    /** The entities the whole board shows (for « ce qui ne va pas »). */
    val watched: Set<String> = emptySet(),
    val onTap: (TileSpec) -> Unit = {},
    val onLong: (TileSpec) -> Unit = {},
    val onButton: (ButtonSpec) -> Unit = {},
    val onAsk: () -> Unit = {},
    /** Opens the site (a card not drawn here, a button that opens elsewhere). */
    val onSite: () -> Unit = {},
    /** The tablet: no Igor, no site. */
    val tablet: Boolean = false,
    /** A call from a card's own control (music, the camera's privacy): shown at once, as a tile's. */
    val onCall: (ServiceCall) -> Unit = {},
    /** Opens another board, or a page of this one (the bank's « Ma banque › »). */
    val onGo: (Go) -> Unit = {},
    /** What the cards read besides the states (journal, history, pictures…), never the network itself. */
    val data: work.igor.commun.CardSource = work.igor.commun.CardSource.NONE,
    /** The time the cards show (the captures fix it). */
    val now: () -> java.time.ZonedDateTime = { java.time.ZonedDateTime.now() },
    /** Opens a web page in the browser (an article, a link of a note): https only, never on the tablet. */
    val onLink: (String) -> Unit = {},
    /** Dit une phrase brève sous les onglets (« Enregistré… »). */
    val onDire: (String) -> Unit = {},
    /** Ouvre l'écran Météo (la carte météo, « dehors » de l'accueil) ; null : rien (la tablette, le mur). */
    val onMeteo: (() -> Unit)? = null,
    /** La carte (Explorer), en bouton rond en haut de l'accueil (croquis 182) ; null : pas d'Explorer ici. */
    val onExplorer: (() -> Unit)? = null,
    /** L'écran Bourse de l'application (croquis 138) : le téléphone seulement. */
    val onBourse: (() -> Unit)? = null,
    /**
     * Sous le lecteur de la carte musique : la carte « Reconnues » (croquis 101, A), avec le lecteur choisi ; null : rien
     * (la tablette, le mur, les captures du tableau).
     */
    val sousLecteur: (@Composable (lecteur: String) -> Unit)? = null,
    /**
     * Le son de la maison par le site (`/site/app/son`, contrat « son et tablette » § 4) ; null : la carte son garde
     * l'ancien chemin par les entités (les captures, un appareil non appairé).
     */
    val son: work.igor.commun.son.SourceSon? = null,
    /** La musique de la maison par le site (croquis 238) ; null : la page Musique garde le chemin des entités. */
    val musique: work.igor.telephone.musique.MusiqueTelephone? = null,
)

val text = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** A card's frame: Igor's card colour, rounded, its title small and pale. */
@Composable
fun Frame(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().verre(18.dp).padding(14.dp)) {
        if (!title.isNullOrBlank()) Text(title, style = text.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(bottom = 8.dp), maxLines = 1)
        content()
    }
}

/** One card, whichever it is. */
@Composable
fun AnyCard(card: Card, env: CardEnv, width: androidx.compose.ui.unit.Dp) {
    when (card) {
        is Card.Tiles -> TilesCard(card, env, width)
        is Card.Facts -> FactsCard(card, env)
        is Card.Mini -> MiniCard(card, env)
        is Card.Weather -> WeatherCard(card, env)
        is Card.Alerts -> AlertsCard(card, env)
        is Card.Buttons -> ButtonsCard(card, env)
        // The bar at the bottom already opens the conversation: the wall's « parler » card is not repeated.
        is Card.Assist -> {}
        is Card.Grid -> GridCard(card, env, width)
        is Card.Unknown -> UnknownCard(card, env)
        is EnergyCard -> EnergyView(card, env)
        is BankCard -> BankView(card, env)
        is MusicCard -> {
            MusicView(card, env)
            card.players.firstOrNull()?.let { p -> env.sousLecteur?.invoke(p) }
        }
        is SecurityCard -> SecurityView(card, env)
        is HistoryCard -> HistoryView(card, env)
        is SoundCard -> SoundView(card, env)
        is work.igor.commun.SiteCard -> SiteCardView(card, env)
    }
}
