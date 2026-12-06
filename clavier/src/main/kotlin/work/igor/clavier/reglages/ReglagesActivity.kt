package work.igor.clavier.reglages

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.clavier.noyau.Dispositions
import work.igor.clavier.noyau.Gabarit
import work.igor.clavier.noyau.ReglagesClavier
import work.igor.clavier.noyau.ReglesChamp
import work.igor.clavier.ui.Clavier
import work.igor.clavier.ui.Da
import work.igor.clavier.ui.Texte
import work.igor.clavier.ui.VueClavier
import work.igor.clavier.ui.cible

/*
 * Croquis 73 — la page des réglages du clavier. Elle sert surtout à l'activer et à le choisir : l'application Igor
 * peut ouvrir l'écran « Langues et saisie » (ACTION_INPUT_METHOD_SETTINGS), puis montrer le sélecteur de clavier,
 * même si le menu de l'autoradio cache l'écran (à essayer sur l'appareil). Les réglages de disposition (A/B, Fold,
 * ligne de chiffres, nuit) seront branchés à DataStore dans un morceau à part ; ici, l'aperçu et l'activation.
 */
class ReglagesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Page(::ouvrirReglagesClavier, ::choisirClavier) }
    }

    private fun ouvrirReglagesClavier() = startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    private fun choisirClavier() = (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.showInputMethodPicker()
}

@Composable
private fun Page(onActiver: () -> Unit, onChoisir: () -> Unit) {
    val p = Da.Jour
    Column(Modifier.fillMaxSize().background(p.fond).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Texte("Clavier d'Igor", 26, p.texte, FontWeight.Medium)
        Texte("Un clavier à part, sans Internet ni micro : rien de ce que vous tapez ne part sur le réseau. Les suggestions et la dictée passent par l'application Igor.", 16, p.pale, lignes = 5)
        Bouton("Activer le clavier (Langues et saisie)", p.texte, onActiver)
        Bouton("Choisir le clavier d'Igor", p.rouge, onChoisir)
        Texte("Le clavier d'origine reste installé, en secours : vous pouvez toujours y revenir.", 14, p.sourd, lignes = 3)
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp))) {
            Clavier(VueClavier(
                disposition = Dispositions.choisir(Gabarit.Telephone, ReglagesClavier()),
                regles = ReglesChamp(true, true, true, true, true, true, false),
                mots = listOf("Bonjour", "Bonsoir", "Salut"),
            ))
        }
    }
}

@Composable
private fun Bouton(nom: String, couleur: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val p = Da.Jour
    Box(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(p.fonction).cible(nom, onClick = onClick),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) { Texte(nom, 16, couleur, FontWeight.Medium, lignes = 1) }
}
