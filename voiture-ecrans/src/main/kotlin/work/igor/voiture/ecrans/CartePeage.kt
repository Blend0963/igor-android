package work.igor.voiture.ecrans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.commun.voiture.CartePeage
import work.igor.theme.creux

/** Le bleu des péages et le vert du carburant (croquis 244), les mêmes que sur le téléphone. */
internal val BLEU_PEAGE = Color(0xFF6FB2E4)
internal val VERT_CARBURANT = Color(0xFF7FC79A)
internal val FOND_PEAGE = degradeCss(160f, listOf(Color(0xF74A4947), Color(0xFA333332)))

object ReglesPeage {
    /** Le même arrondi des distances que le guidage, sans fausse précision. */
    fun dans(m: Int): String = if (m >= 950) "dans ${Textes.nombre(Math.round(m / 100.0) / 10.0, if (m % 1000 in 50..949) 1 else 0)} km" else "dans ${(Math.round(m / 50.0) * 50).coerceAtLeast(50)} m"

    fun detail(c: CartePeage): String = when (c) {
        is CartePeage.Approche -> dans(c.metres)
        is CartePeage.Passe -> "${Textes.nombre(c.total, 2)} € de péages depuis le départ"
    }

    fun prix(c: CartePeage): String = (if (c.estime && c is CartePeage.Approche) "≈ " else "") + "${Textes.nombre(c.eur, 2)} €"
}

/** Le prix du péage (croquis 244, A), au-dessus de la barre du bas ; rien à toucher, elle s'efface seule. */
@Composable
internal fun BoxScope.CartePeagePasse(c: CartePeage, leve: Modifier, guidee: Boolean = false) {
    // Pendant un guidage, elle tient dans la colonne du milieu : les voies à prendre restent visibles.
    Row(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp).then(if (guidee) Modifier.fillMaxWidth().padding(horizontal = 318.dp) else Modifier.width(900.dp)).then(leve).relief(38.dp, fond = FOND_PEAGE).padding(horizontal = 30.dp, vertical = 24.dp),
        Arrangement.spacedBy(20.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(82.dp).creux(41.dp), Alignment.Center) { AuTrait(if (c is CartePeage.Passe) Trait.Ok else Trait.Peage, BLEU_PEAGE, 40.dp) }
        Column(Modifier.weight(1f)) {
            Mot(c.titre, if (guidee) 23f else 27f, lignes = 1)
            Mot(ReglesPeage.detail(c), 19f, Tons.gris, modifier = Modifier.padding(top = 3.dp), lignes = 1)
        }
        Mot(ReglesPeage.prix(c), if (guidee) 38f else 52f, poids = FontWeight.Light, lignes = 1)
    }
}
