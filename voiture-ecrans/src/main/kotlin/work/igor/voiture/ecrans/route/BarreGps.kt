package work.igor.voiture.ecrans.route

import work.igor.voiture.ecrans.pleinRouge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.styleTexte
import work.igor.voiture.ecrans.verreBouton
import work.igor.theme.verre
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.guidage.AccentBouton
import work.igor.voiture.guidage.ActionBouton
import work.igor.voiture.guidage.Bouton
import work.igor.voiture.guidage.VueBouton
import work.igor.voiture.guidage.VueBoutons

/*
 * Croquis 68, écrans 1 et 2 : la rangée des boutons du GPS au-dessus du milieu (Chercher, Maison, Travail, Stations,
 * Étape, Voix, Waze, Stop). Ce qui se montre, ce qui est grisé et ce que chaque bouton fait vient de
 * `voiture/…/guidage/Boutons.kt` (déjà essayé) ; ici, seulement le dessin.
 *
 * Chaque bouton fait 60 de haut et 60 de large au moins sur la planche (48 dp sur l'écran 1280 × 720) : huit boutons
 * demandent [TailleBarreGps.LARGEUR_MIN] ; plus étroit, la rangée glisse sous le doigt plutôt que de rapetisser ses cibles.
 */

/** Les pictogrammes de la route (Material Design Icons, Apache 2.0, grille de 24) qui ne sont pas dans [Icone]. Aucun logo. */
internal object TracesRoute {
    const val CHERCHER = "M9.5,3A6.5,6.5 0 0,1 16,9.5C16,11.11 15.41,12.59 14.44,13.73L14.71,14H15.5L20.5,19L19,20.5L14,15.5V14.71L13.73,14.44C12.59,15.41 11.11,16 9.5,16A6.5,6.5 0 0,1 3,9.5A6.5,6.5 0 0,1 9.5,3M9.5,5C7,5 5,7 5,9.5C5,12 7,14 9.5,14C12,14 14,12 14,9.5C14,7 12,5 9.5,5Z"
    const val MAISON = "M10,20V14H14V20H19V12H22L12,3L2,12H5V20H10Z"
    const val TRAVAIL = "M10,2H14A2,2 0 0,1 16,4V6H20A2,2 0 0,1 22,8V19A2,2 0 0,1 20,21H4C2.89,21 2,20.1 2,19V8C2,6.89 2.89,6 4,6H8V4C8,2.89 8.89,2 10,2M14,6V4H10V6H14Z"
    const val POMPE = "M18,10A1,1 0 0,1 17,9A1,1 0 0,1 18,8A1,1 0 0,1 19,9A1,1 0 0,1 18,10M12,10H6V5H12M19.77,7.23L19.78,7.22L16.06,3.5L15,4.56L17.11,6.67C16.17,7 15.5,7.93 15.5,9A2.5,2.5 0 0,0 18,11.5C18.36,11.5 18.69,11.42 19,11.29V18.5A1,1 0 0,1 18,19.5A1,1 0 0,1 17,18.5V14A2,2 0 0,0 15,12H14V5A2,2 0 0,0 12,3H6A2,2 0 0,0 4,5V21H14V13.5H15.5V18.5A2.5,2.5 0 0,0 18,21A2.5,2.5 0 0,0 20.5,18.5V9C20.5,8.31 20.22,7.68 19.77,7.23Z"
    const val ETAPE = "M9,11.5A2.5,2.5 0 0,0 11.5,9A2.5,2.5 0 0,0 9,6.5A2.5,2.5 0 0,0 6.5,9A2.5,2.5 0 0,0 9,11.5M9,2C12.86,2 16,5.13 16,9C16,14.25 9,22 9,22C9,22 2,14.25 2,9A7,7 0 0,1 9,2M15,17H18V14H20V17H23V19H20V22H18V19H15V17Z"
    const val LIEU = "M12,11.5A2.5,2.5 0 0,1 9.5,9A2.5,2.5 0 0,1 12,6.5A2.5,2.5 0 0,1 14.5,9A2.5,2.5 0 0,1 12,11.5M12,2A7,7 0 0,0 5,9C5,14.25 12,22 12,22C12,22 19,14.25 19,9A7,7 0 0,0 12,2Z"
    const val VOIX = "M14,3.23V5.29C16.89,6.15 19,8.83 19,12C19,15.17 16.89,17.84 14,18.7V20.77C18,19.86 21,16.28 21,12C21,7.72 18,4.14 14,3.23M16.5,12C16.5,10.23 15.5,8.71 14,7.97V16C15.5,15.29 16.5,13.76 16.5,12M3,9V15H7L12,20V4L7,9H3Z"
    const val VOIX_ALERTES = "M5,9V15H9L14,20V4L9,9M18.5,12C18.5,10.23 17.5,8.71 16,7.97V16C17.5,15.29 18.5,13.76 18.5,12Z"
    const val VOIX_COUPEE = "M12,4L9.91,6.09L12,8.18M4.27,3L3,4.27L7.73,9H3V15H7L12,20V13.27L16.25,17.53C15.58,18.04 14.83,18.46 14,18.7V20.77C15.38,20.45 16.63,19.82 17.68,18.96L19.73,21L21,19.73L12,10.73M19,12C19,12.94 18.8,13.82 18.46,14.64L19.97,16.15C20.62,14.91 21,13.5 21,12C21,7.72 18,4.14 14,3.23V5.29C16.89,6.15 19,8.83 19,12M16.5,12C16.5,10.23 15.5,8.71 14,7.97V10.18L16.45,12.63C16.5,12.43 16.5,12.21 16.5,12Z"
    /** Material Design Icons « road-variant » (Apache 2.0). */
    const val ROUTE = "M18.1,4.8C18,4.3 17.6,4 17.1,4H13L13.2,7H10.8L11,4H6.8C6.3,4 5.9,4.4 5.8,4.8L3.1,18.8C3,19.4 3.5,20 4.1,20H10L10.3,15H13.7L14,20H19.8C20.4,20 20.9,19.4 20.8,18.8L18.1,4.8M10.4,13L10.6,9H13.2L13.4,13H10.4Z"
    const val STOP = "M18,18H6V6H18V18Z"
    const val MICRO = "M12,2A3,3 0 0,1 15,5V11A3,3 0 0,1 12,14A3,3 0 0,1 9,11V5A3,3 0 0,1 12,2M19,11C19,14.53 16.39,17.44 13,17.93V21H11V17.93C7.61,17.44 5,14.53 5,11H7A5,5 0 0,0 12,16A5,5 0 0,0 17,11H19Z"
    const val EFFACER = "M19,15.59L17.59,17L14,13.41L10.41,17L9,15.59L12.59,12L9,8.41L10.41,7L14,10.59L17.59,7L19,8.41L15.41,12L19,15.59M22,3A2,2 0 0,1 24,5V19A2,2 0 0,1 22,21H7C6.31,21 5.77,20.64 5.41,20.11L0,12L5.41,3.88C5.77,3.35 6.31,3 7,3H22M22,5H7L2.28,12L7,19H22V5Z"
    const val MAJUSCULE = "M12,8.41L16.59,13H13V19H11V13H7.41L12,8.41M12,6L5,13H9V21H15V13H19L12,6Z"
    const val PLUIE = "M9,12C9.53,12.14 9.85,12.69 9.71,13.22L8.41,18.05C8.27,18.59 7.72,18.9 7.19,18.76C6.65,18.62 6.34,18.07 6.5,17.54L7.78,12.71C7.92,12.17 8.47,11.86 9,12M13,12C13.53,12.14 13.85,12.69 13.71,13.22L11.64,20.95C11.5,21.5 10.95,21.8 10.41,21.66C9.88,21.5 9.56,20.97 9.7,20.43L11.78,12.71C11.92,12.17 12.47,11.86 13,12M17,12C17.53,12.14 17.85,12.69 17.71,13.22L16.41,18.05C16.27,18.59 15.72,18.9 15.19,18.76C14.65,18.62 14.34,18.07 14.5,17.54L15.78,12.71C15.92,12.17 16.47,11.86 17,12M17,10V9A5,5 0 0,0 12,4C9.5,4 7.45,5.82 7.06,8.19C6.73,8.07 6.37,8 6,8A3,3 0 0,0 3,11C3,12.11 3.6,13.08 4.5,13.6V13.59C5,13.87 5.14,14.5 4.87,14.96C4.59,15.43 4,15.6 3.5,15.32V15.33C2,14.47 1,12.85 1,11A5,5 0 0,1 6,6C7,3.65 9.3,2 12,2C15.43,2 18.24,4.66 18.5,8.03L19,8A4,4 0 0,1 23,12C23,13.5 22.2,14.77 21,15.46V15.46C20.5,15.73 19.91,15.57 19.63,15.09C19.36,14.61 19.5,14 20,13.72V13.73C20.6,13.39 21,12.74 21,12A2,2 0 0,0 19,10H17Z"

    /** Le pictogramme d'un bouton de la rangée, d'après le nom donné par [work.igor.voiture.guidage.Boutons]. */
    fun duBouton(picto: String): String = when (picto) {
        "magnify" -> CHERCHER
        "home" -> MAISON
        "briefcase" -> TRAVAIL
        "gas-station" -> POMPE
        "flag-checkered", "map-marker-plus" -> ETAPE
        "volume-high" -> VOIX
        "volume-medium" -> VOIX_ALERTES
        "volume-off" -> VOIX_COUPEE
        // Waze : la flèche de navigation, jamais son logo.
        "road-variant" -> ROUTE
        "waze" -> Icone.Navigation.trace
        "stop" -> STOP
        else -> LIEU
    }
}

/** Un pictogramme tracé (grille de 24). */
@Composable
internal fun PictoTrace(trace: String, couleur: Color = Couleurs.pale, taille: Dp = 22.dp, modifier: Modifier = Modifier) {
    work.igor.voiture.ecrans.PictoDeTrace(trace, couleur, taille, modifier)
}

object TailleBarreGps {
    /** La largeur que demandent huit boutons de 60 et leurs écarts de 4, sur la planche. */
    val LARGEUR_MIN = CIBLE * 8 + 4.dp * 7
    val HAUTEUR = CIBLE + 4.dp
}

/**
 * La rangée des boutons du GPS. [vue] : `Boutons.vue(…)` ; [onAction] reçoit l'action du bouton touché (jamais celle
 * d'un bouton grisé). Rien n'est dessiné si la rangée n'est pas visible (hors ligne : véhicule seulement).
 */
@Composable
fun BarreGps(vue: VueBoutons, onAction: (ActionBouton) -> Unit, modifier: Modifier = Modifier) {
    if (!vue.visible || vue.boutons.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxWidth().height(TailleBarreGps.HAUTEUR)) {
        val n = vue.boutons.size
        val tient = maxWidth >= CIBLE * n + 6.dp * (n - 1)
        val rangee = if (tient) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState())
        Row(rangee.fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (b in vue.boutons) {
                val m = if (tient) Modifier.weight(1f) else Modifier.width(CIBLE + 8.dp)
                BoutonGps(b, vue.noms, m.fillMaxHeight()) { b.action?.let(onAction) }
            }
        }
    }
}

@Composable
private fun BoutonGps(b: VueBouton, nomVisible: Boolean, modifier: Modifier, onClick: () -> Unit) {
    // Croquis 175 : un relief (rayon 14), le pictogramme clair ; éteint : le même relief, le mot grisé ;
    // « Stop » : le rouge plein, en relief ; une voix ou un favori allumé : du verre ambre.
    val rouge = b.actif && b.accent == AccentBouton.Rouge
    val k: Color? = when {
        !b.actif -> null
        b.accent == AccentBouton.Allume -> Couleurs.ambre
        b.accent == AccentBouton.Waze -> Couleurs.cyan
        else -> null
    }
    val couleur = if (!b.actif) Couleurs.sourd else if (rouge) Color.White else k ?: Couleurs.texte
    val nom = nomBouton(b)
    val fond = when {
        // « .c-act .c-b.off » : le relief doux.
        !b.actif -> Modifier.verreBouton(14.dp, doux = true)
        rouge -> Modifier.pleinRouge(14.dp)
        k != null && b.bouton != Bouton.Waze -> Modifier.verre(14.dp, allume = k)
        else -> Modifier.verreBouton(14.dp)
    }
    Column(
        modifier.then(fond).cible(nom, b.actif, onClick).padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        // « .c-act .c-b.r svg » : sur le rouge, le carré de l'arrêt est plein et blanc, en 20.
        if (rouge && b.bouton == Bouton.Stop) androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
            val u = size.minDimension / 24f
            drawRoundRect(Color.White, androidx.compose.ui.geometry.Offset(5.55f * u, 5.55f * u), androidx.compose.ui.geometry.Size(12.9f * u, 12.9f * u), androidx.compose.ui.geometry.CornerRadius(2.9f * u))
        } else PictoTrace(TracesRoute.duBouton(b.picto), couleur, 22.dp)
        if (nomVisible) {
            Spacer(Modifier.height(4.dp))
            Text(nom, maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleTexte(13, couleur, FontWeight.Medium, centre = true).copy(fontSize = 13.5.sp, lineHeight = 16.2.sp))
        }
    }
}

/** « chercher » → « Chercher » ; la voix dit son cran à TalkBack. */
internal fun nomBouton(b: VueBouton): String = b.nom.replaceFirstChar { it.uppercase() }
