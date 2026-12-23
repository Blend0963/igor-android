package work.igor.telephone

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.telephone.coeur.plein
import work.igor.theme.fondIgor
import work.igor.theme.verre

/** Les pièces du croquis 176 sous le doigt (ou non) : tuile, bouton rond, pilule, touche du code, bouton plein ambre. */
internal object PiecesAppuyees {
    class Bornes { val pieces = linkedMapOf<String, Rect>() }

    @Composable private fun Piece(nom: String, presse: Boolean, b: Bornes, modifier: Modifier, mot: String, encre: androidx.compose.ui.graphics.Color = IgorColors.texte) {
        val source = remember { MutableInteractionSource() }
        if (presse) LaunchedEffect(Unit) { repeat(3) { kotlinx.coroutines.yield() }; source.emit(PressInteraction.Press(Offset(20f, 20f))) }
        Box(Modifier.onGloballyPositioned { b.pieces[nom] = it.boundsInRoot() }.then(modifier).clickable(source, LocalIndication.current, role = Role.Button) {}, contentAlignment = Alignment.Center) {
            Text(mot, style = TextStyle(fontFamily = Barlow, fontSize = 17.sp, color = encre))
        }
    }

    @Composable fun Vue(presse: Boolean, b: Bornes) = Column(
        Modifier.fillMaxSize().fondIgor().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(40.dp),
    ) {
        Piece("tuile", presse, b, Modifier.size(150.dp, 110.dp).verre(22.dp), "Salon")
        Piece("bouton rond", presse, b, Modifier.size(56.dp).verre(28.dp), "+")
        Piece("pilule", presse, b, Modifier.width(150.dp).height(48.dp).verre(24.dp), "Écouter")
        Piece("touche du code", presse, b, Modifier.size(72.dp).verre(36.dp), "7")
        Piece("bouton plein", presse, b, Modifier.width(150.dp).height(52.dp).plein(26.dp), "Lancer", IgorColors.fond)
    }
}
