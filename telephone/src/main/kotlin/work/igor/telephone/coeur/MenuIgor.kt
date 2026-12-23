package work.igor.telephone.coeur

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.telephone.IgorColors

/*
 * Les menus déroulants dans la palette d'Igor (défaut 15). L'application n'a pas de MaterialTheme : sans couleurs
 * données, le menu de Material 3 prend son schéma clair par défaut (un fond presque blanc) alors que le texte d'Igor
 * est crème, d'où le « blanc sur blanc ». Igor n'a qu'une palette, sombre, qui ne suit pas le thème clair ou sombre
 * d'Android : en donnant ici toutes les couleurs, le menu est le même dans les deux.
 */
object MenuIgor {
    val fond: Color = IgorColors.carte2
    val texte: Color = IgorColors.texte
    val icone: Color = IgorColors.texte
    val inactif: Color = IgorColors.sourd
    val forme = RoundedCornerShape(14.dp)
}

/** Un menu déroulant d'Igor : son fond, sa forme, son liseré. */
@Composable
fun MenuDeroulantIgor(ouvert: Boolean, onFerme: () -> Unit, contenu: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = ouvert, onDismissRequest = onFerme, shape = MenuIgor.forme, containerColor = MenuIgor.fond,
        border = androidx.compose.foundation.BorderStroke(1.dp, IgorColors.trait), content = contenu,
    )
}

/** Une entrée de menu d'Igor (texte crème sur le fond sombre, icône à gauche ; effacée si indisponible). */
@Composable
fun EntreeMenuIgor(texte: String, icone: Int?, actif: Boolean = true, couleurTexte: Color = MenuIgor.texte, onClick: () -> Unit) {
    // Une ligne à nous (celle de Material garde son ondulation, quoi qu'on fasse) aux mesures de Material : 48 de haut, 12 de
    // marge, 112 de large au moins ; l'appui est celui de toute l'application.
    val encre = if (actif) couleurTexte else MenuIgor.inactif
    Row(
        Modifier.fillMaxWidth().widthIn(min = 112.dp, max = 280.dp).heightIn(min = 48.dp).clickable(enabled = actif, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) {
            Box(Modifier.widthIn(min = 24.dp)) { Icon(painterResource(icone), contentDescription = null, modifier = Modifier.size(20.dp), tint = if (actif) MenuIgor.icone else MenuIgor.inactif) }
            Spacer(Modifier.width(12.dp))
        }
        Text(texte, style = txt.copy(fontSize = 15.sp, color = encre))
    }
}

/** Les entrées du « + » du fil : prendre une photo, joindre un fichier. */
@Composable
internal fun EntreesPieces(onPhoto: (() -> Unit)?, onFichier: (() -> Unit)?, ferme: () -> Unit) {
    EntreeMenuIgor("Prendre une photo", work.igor.telephone.R.drawable.ic_photo, actif = onPhoto != null) { ferme(); onPhoto?.invoke() }
    EntreeMenuIgor("Joindre un fichier", work.igor.telephone.R.drawable.ic_fichier, actif = onFichier != null) { ferme(); onFichier?.invoke() }
}
