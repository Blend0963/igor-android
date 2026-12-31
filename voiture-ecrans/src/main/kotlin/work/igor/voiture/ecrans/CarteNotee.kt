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
import androidx.compose.ui.unit.dp
import work.igor.commun.voiture.CodeVu
import work.igor.theme.creux

/** Un code qui apparaît, ou un moment noté (croquis 245, D et E). [cle] : une carte par événement. */
data class CarteNotee(val cle: String, val titre: String, val sous: String, val code: Boolean) {
    companion object {
        /** Elle reste ce temps à l'écran, puis s'efface seule. */
        const val MONTREE_MS = 12_000L
        /** Retenue par une consigne ou une carte plus importante : passé ce temps, elle ne se montre plus. */
        const val VIE_MS = 2 * 60_000L

        private fun sous(debut: String, enregistre: Boolean) = if (enregistre) "$debut · mesures enregistrées" else debut

        fun code(c: CodeVu, enregistre: Boolean) =
            CarteNotee("code:${c.code}:${c.a}", c.description.ifBlank { "Défaut moteur" }.replaceFirstChar(Char::uppercase), sous(c.code, enregistre), true)

        fun moment(texte: String, a: Long, enregistre: Boolean) =
            CarteNotee("moment:$a", "« ${texte.replaceFirstChar(Char::uppercase)} »", sous("noté", enregistre), false)
    }
}

/** La même carte que celle du péage, au-dessus de la barre du bas ; rien à toucher, elle s'efface seule. */
@Composable
internal fun BoxScope.CarteNoteePosee(c: CarteNotee, leve: Modifier, guidee: Boolean = false) {
    Row(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp).then(if (guidee) Modifier.fillMaxWidth().padding(horizontal = 318.dp) else Modifier.width(900.dp)).then(leve).relief(38.dp, fond = FOND_PEAGE).padding(horizontal = 30.dp, vertical = 24.dp),
        Arrangement.spacedBy(20.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(82.dp).creux(41.dp), Alignment.Center) { AuTrait(if (c.code) Trait.Alerte else Trait.Ok, BLEU_PEAGE, 40.dp) }
        Column(Modifier.weight(1f)) {
            // Le titre peut être long (une description, une phrase dite) : deux lignes, puis il se coupe.
            Mot(c.titre, if (guidee) 23f else 27f, lignes = 2)
            Mot(c.sous, 19f, Tons.gris, modifier = Modifier.padding(top = 3.dp), lignes = 1)
        }
    }
}
