package work.igor.explorer.ecrans.ui

import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.reprise.BoutonReprise
import work.igor.commun.reprise.EncartReprise
import work.igor.commun.reprise.PontReprise

/*
 * « Reprendre le trajet ? » de l'autoradio, quand Explorer (la carte) est ouvert sur lui (conception du 6 décembre
 * 2026, atelier `architecture/2026-12-06-reprise-trajet.md`). La route de l'autoradio décide et pose l'encart dans
 * [PontReprise] ; ici, on le dessine en bas à droite, à l'écart de la manœuvre (en haut) et des boutons de la carte.
 * Sur un téléphone, rien n'est jamais posé : rien n'apparaît.
 */

/** L'encart du moment, s'il y en a un, à sa place dans la boîte de l'écran d'Explorer. */
@Composable
fun BoxScope.RepriseSurLaCarte() {
    val e by PontReprise.encart.collectAsState()
    val encart = e ?: return
    EncartRepriseCarte(
        encart, PontReprise::repond,
        Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars).padding(end = 14.dp, bottom = 14.dp)
            .width(if (encart.question) 440.dp else 420.dp).widthIn(max = 440.dp),
    )
}

@Composable
fun EncartRepriseCarte(e: EncartReprise, onReponse: (Boolean?) -> Unit, modifier: Modifier = Modifier) = CompositionLocalProvider(LocalTeinte provides LocalTeinte.current.dansVolet()) {
    val forme = RoundedCornerShape(20.dp)
    // Croquis 183 : le verre fumé des volets d'Explorer, la carte floutée derrière ; sans elle, presque plein.
    val fond = modifier.drawBehind { ombreDuVerre(forme) }.clip(forme).verreDeVolet(LocalTeinte.current.verre, 0f, 1f).border(1.5.dp, Couleurs.cyan.copy(alpha = if (e.question) 0.75f else 0.5f), forme)
    if (e.question) {
        Column(fond.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picto("history", Couleurs.cyan, 26.dp, Modifier.padding(end = 10.dp))
                Texte(e.titre, Couleurs.texte, 21.sp, Modifier.weight(1f), poids = FontWeight.Medium, lignes = 2)
                Croix(onReponse)
            }
            Texte(e.detail, Couleurs.pale, 16.sp, Modifier.padding(top = 4.dp), lignes = 1)
            if (e.pied.isNotEmpty()) Texte(e.pied, Couleurs.sourd, 13.sp, Modifier.padding(top = 2.dp), lignes = 1)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (b in e.boutons) BoutonReprise(b, Modifier.weight(if (b.principal) 1f else 1.4f).height(64.dp), onReponse)
            }
        }
    } else {
        Row(fond.padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Texte(e.titre, Couleurs.texte, 18.sp, poids = FontWeight.Medium, lignes = 1)
                if (e.detail.isNotEmpty()) Texte(e.detail, Couleurs.pale, 14.sp, lignes = 1)
            }
            for (b in e.boutons) BoutonReprise(b, Modifier.padding(start = 10.dp).height(64.dp), onReponse)
            Croix(onReponse)
        }
    }
}

/** Efface l'encart tout de suite, sans répondre. */
@Composable
private fun Croix(onReponse: (Boolean?) -> Unit) =
    Box(Modifier.padding(start = 10.dp).size(56.dp).verre(28.dp, matiere = Couleurs.matiere).clickable(role = Role.Button, onClickLabel = "Fermer") { onReponse(null) }, Alignment.Center) { Picto("close", Couleurs.texte, 26.dp) }

@Composable
private fun BoutonReprise(b: BoutonReprise, modifier: Modifier, onReponse: (Boolean?) -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Box(
        modifier.verre(12.dp, matiere = Couleurs.matiere).then(if (b.principal) Modifier.border(1.dp, Couleurs.cyan.copy(alpha = 0.55f), forme) else Modifier)
            .clickable(role = Role.Button, onClickLabel = b.texte) { onReponse(b.reprendre) }.padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Texte(b.texte, if (b.principal) Couleurs.cyan else Couleurs.texte, 16.sp, poids = FontWeight.Medium, lignes = 1)
    }
}
