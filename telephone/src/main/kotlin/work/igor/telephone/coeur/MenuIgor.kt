package work.igor.telephone.coeur

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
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
    DropdownMenuItem(
        text = { Text(texte, style = txt.copy(fontSize = 15.sp, color = Color.Unspecified)) }, // la couleur vient du menu (active ou non)
        leadingIcon = icone?.let { { Icon(painterResource(it), contentDescription = null, modifier = Modifier.size(20.dp)) } },
        enabled = actif, onClick = onClick,
        colors = MenuDefaults.itemColors(
            textColor = couleurTexte, leadingIconColor = MenuIgor.icone,
            disabledTextColor = MenuIgor.inactif, disabledLeadingIconColor = MenuIgor.inactif,
        ),
    )
}

/** Les entrées du « + » du fil : prendre une photo, joindre un fichier. */
@Composable
internal fun EntreesPieces(onPhoto: (() -> Unit)?, onFichier: (() -> Unit)?, ferme: () -> Unit) {
    EntreeMenuIgor("Prendre une photo", work.igor.telephone.R.drawable.ic_photo, actif = onPhoto != null) { ferme(); onPhoto?.invoke() }
    EntreeMenuIgor("Joindre un fichier", work.igor.telephone.R.drawable.ic_fichier, actif = onFichier != null) { ferme(); onFichier?.invoke() }
}
