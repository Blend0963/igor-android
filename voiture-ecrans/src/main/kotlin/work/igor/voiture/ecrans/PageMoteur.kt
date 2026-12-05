package work.igor.voiture.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * « Chiffres du moteur » : les chiffres d'usine, gardés sur l'autoradio, pour la courbe et les estimations. Un champ
 * vide prend le chiffre du carnet d'Igor (montré en gris) ; « Reprendre les chiffres d'Igor » efface ceux réglés ici.
 */
@Composable
internal fun PageMoteur(v: Vue) {
    val r = v.reglages
    Entete("Chiffres du moteur", "Ceux de la fiche technique. Un champ laissé vide prend le chiffre du carnet d'Igor.")
    Groupe {
        ChampMoteur.entries.forEachIndexed { i, c ->
            if (i > 0) Filet()
            Champ(c, r.chiffresLocaux[c], r.chiffresIgor[c], v.geste)
        }
    }
    Boutons {
        Bouton("Reprendre les chiffres d'Igor", Icone.Relire, actif = r.chiffresLocaux.isNotEmpty() && r.chiffresIgor.isNotEmpty()) {
            v.geste(GesteAutoradio.ReprendreChiffresIgor)
        }
    }
    val note = if (r.moteur == null) "Sans les quatre premiers chiffres, la puissance et le couple ne sont pas estimés." else ""
    if (note.isNotEmpty()) Texte(note, 15, Couleurs.pale, modifier = Modifier.padding(top = 10.dp), lignes = 2)
}

@Composable
private fun Champ(c: ChampMoteur, local: Int?, igor: Int?, geste: (GesteAutoradio) -> Unit) {
    var texte by remember(local) { mutableStateOf(local?.toString().orEmpty()) }
    var faux by remember(local) { mutableStateOf(false) }
    fun valide() {
        val t = texte.trim()
        if (t.isEmpty()) {
            faux = false
            if (local != null) geste(GesteAutoradio.ChiffreMoteur(c, null))
            return
        }
        val n = c.lit(t)
        faux = n == null
        if (n != null && n != local) geste(GesteAutoradio.ChiffreMoteur(c, n))
    }
    val detail = when {
        faux -> c.bornes
        local != null -> "réglé ici"
        igor != null -> "chiffre d'Igor"
        c.facultatif -> "facultatif · ${Textes.entier(ChiffresMoteur.FIN_PLATEAU_DEFAUT)} sans réglage"
        else -> "à régler"
    }
    Ligne(c.nom, detail = detail) {
        BasicTextField(
            value = texte,
            onValueChange = { t -> texte = t.filter { it.isDigit() }.take(6) },
            singleLine = true,
            textStyle = TextStyle(color = if (faux) Couleurs.rouge else Couleurs.texte, fontSize = 18.sp, fontFamily = Barlow, textAlign = TextAlign.End),
            cursorBrush = SolidColor(Couleurs.ambre),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { valide() }),
            modifier = Modifier.width(130.dp).height(CIBLE).onFocusChanged { if (!it.isFocused) valide() },
            decorationBox = { champ ->
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Couleurs.carte2).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    if (texte.isEmpty()) Texte(igor?.let { Textes.entier(it) } ?: Textes.VIDE, 18, Couleurs.sourd, lignes = 1)
                    champ()
                }
            },
        )
        Texte(c.unite, 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 8.dp).width(48.dp))
    }
}
