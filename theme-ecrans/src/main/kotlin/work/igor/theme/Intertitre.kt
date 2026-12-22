package work.igor.theme

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * L'espacement d'un intertitre (l'étiquette en petites capitales d'un groupe de cartes), le même partout : de l'air
 * au-dessus, pour qu'il se détache de la carte qui précède, et un écart net en dessous, pour qu'il ne touche jamais la
 * carte qu'il annonce (retour du 22 déc. 2026 : des intertitres collés aux cartes).
 */
object Intertitre {
    /** Au-dessus : 26 après une carte ; 16 pour le premier de la page, sous le titre. */
    val HAUT = 26.dp
    val HAUT_PREMIER = 16.dp
    /** En dessous, jusqu'à la carte. */
    val BAS = 10.dp
}

/** Les marges d'un intertitre ; [dejaDessous] : l'écart que la carte du dessous apporte déjà elle-même. */
fun Modifier.intertitre(premier: Boolean = false, dejaDessous: Dp = 0.dp): Modifier =
    padding(top = if (premier) Intertitre.HAUT_PREMIER else Intertitre.HAUT, bottom = (Intertitre.BAS - dejaDessous).coerceAtLeast(0.dp))
