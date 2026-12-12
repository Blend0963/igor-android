package work.igor.explorer.ecrans.panneaux

// Les petits éléments des panneaux des transports, des sentiers, des souvenirs et des trajets (croquis 59 :
// .row, .btn, .btn.main, .chip.k, .igor). Internes à ces panneaux.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Pastille
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Oeil
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.hex

/** La pastille d'une ligne, à sa couleur officielle (24 dp, ronde ; carrée pour « RER » et les trams). */
@Composable
internal fun PastilleLigne(p: Pastille) {
    val forme = RoundedCornerShape(if (p.carree) 6.dp else 12.dp)
    Box(Modifier.defaultMinSize(minWidth = 24.dp).height(24.dp).clip(forme).background(hex(p.couleur)).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center) {
        Texte(p.texte, hex(p.couleurTexte), 12.sp, poids = FontWeight.Medium, lignes = 1)
    }
}

/** Un bloc de rangées (fond carte2, coins de 14), comme « Prochains passages ». */
@Composable
internal fun Bloc(fond: Color = Couleurs.carte2, contenu: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(fond).padding(horizontal = 12.dp), content = contenu)

/** Une rangée (.row : 11 dp en haut et en bas, filet dessous sauf la dernière). */
@Composable
internal fun Rangee(derniere: Boolean = false, onClick: (() -> Unit)? = null, contenu: @Composable RowScope.() -> Unit) {
    Column {
        Row(
            (if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).fillMaxWidth().padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = contenu,
        )
        if (!derniere) Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
    }
}

/** Une puce teintée (.chip.k) : « en attente » en ambre, « autoradio » en bleu… */
@Composable
internal fun Puce(t: String, k: Color, picto: String? = null) {
    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Couleurs.teinte(k, 0.2f)).border(1.dp, k.copy(alpha = .45f), RoundedCornerShape(10.dp))
        .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (picto != null) { Picto(picto, k, 15.dp); Spacer(Modifier.width(6.dp)) }
        Texte(t, k, 13.sp, lignes = 1)
    }
}

/** La phrase d'Igor, marquée de l'œil (.igor). */
@Composable
internal fun PhraseIgor(t: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Couleurs.carte2).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Oeil(18.dp, Modifier.padding(top = 2.dp))
        Texte(t, Couleurs.texte, 14.5.sp)
    }
}

/** Un bouton de panneau (.btn, 62 dp ; .btn.main : teinté de l'accent, turquoise). */
@Composable
internal fun BoutonPanneau(nom: String, picto: String, modifier: Modifier = Modifier, principal: Boolean = false, k: Color = Couleurs.accent, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    // Croquis 107 : l'action principale est pleine, son encre lisible dessus.
    val c = if (principal) Couleurs.encreSur(k) else Couleurs.texte
    Column(
        modifier.height(62.dp).clip(forme).background(if (principal) k else Couleurs.carte2)
            .border(1.dp, if (principal) k else Couleurs.trait, forme).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Picto(picto, if (principal) c else Couleurs.pale, 20.dp)
        Spacer(Modifier.height(5.dp))
        Texte(nom, c, 13.sp, lignes = 1)
    }
}

/** Une rangée de boutons, le premier plus large (1,3 fr comme le croquis). */
@Composable
internal fun Boutons(vararg b: Triple<String, String, () -> Unit>, premierPrincipal: Boolean = true) {
    // Quatre au plus par rangée (sur un téléphone, « Igor prépare » ne tiendrait pas dans un cinquième).
    val rangees = (b.size + 3) / 4
    val parRangee = if (rangees == 0) 1 else (b.size + rangees - 1) / rangees
    b.toList().chunked(parRangee).forEachIndexed { r, morceau ->
        Row(Modifier.fillMaxWidth().padding(top = if (r == 0) 10.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            morceau.forEachIndexed { j, (nom, picto, f) ->
                val premier = r == 0 && j == 0 && premierPrincipal
                BoutonPanneau(nom, picto, Modifier.weight(if (premier) 1.3f else 1f), principal = premier, onClick = f)
            }
        }
    }
}

/** Un texte d'attente ou d'erreur, discret. */
@Composable
internal fun Mot(t: String) = Texte(t, Couleurs.pale, 14.sp, Modifier.padding(vertical = 8.dp))
