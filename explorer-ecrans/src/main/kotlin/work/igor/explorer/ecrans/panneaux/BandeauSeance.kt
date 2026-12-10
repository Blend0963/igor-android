package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.Coloration
import work.igor.commun.montre.ModeCouleur
import work.igor.commun.montre.TraceSeance
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.hex

/**
 * Le bandeau d'une séance de la montre ouverte dans Explorer (demande 10) : son nom, ses chiffres, la légende de la
 * coloration (les cinq couleurs de Coloration, du repos au max, ou du lent au rapide), et la croix qui la ferme.
 */
@Composable
fun BandeauSeance(t: TraceSeance, onFerme: () -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(16.dp)
    Column(modifier.clip(forme).background(Couleurs.carteVoile).border(1.dp, Couleurs.trait, forme).padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Texte("Séance de la montre", Couleurs.sourd, 12.sp)
                Texte(t.titre, Couleurs.texte, 18.sp, poids = FontWeight.Medium, lignes = 1)
                if (t.sousTitre.isNotEmpty()) Texte(t.sousTitre, Couleurs.pale, 13.5.sp, lignes = 2)
            }
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onFerme)
                .semantics { contentDescription = "Fermer la séance" }, contentAlignment = Alignment.Center) {
                Texte("✕", Couleurs.pale, 18.sp)
            }
        }
        val mots = when (t.mode) { ModeCouleur.Effort -> Coloration.legende(ModeCouleur.Effort); ModeCouleur.Allure -> Coloration.legende(ModeCouleur.Allure); else -> null }
        if (mots != null) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Coloration.PALETTE.forEach { c -> Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(hex(Coloration.hex(c)))) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 3.dp, end = 10.dp)) {
                mots.forEach { m -> Texte(m, Couleurs.sourd, 11.sp, Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.width(1.dp))
    }
}
