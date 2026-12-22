package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.TraceGpx
import work.igor.commun.explorer.TracesGardees
import work.igor.explorer.ecrans.etat.EtatSentiers
import work.igor.explorer.ecrans.ui.Barlow
import work.igor.explorer.ecrans.ui.Bloc
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.hex

/** Ce qui est ouvert sous un tracé : sa palette, son renommage, la question avant de le supprimer. */
enum class OuvertTrace { COULEUR, NOM, SUPPRIMER }

/**
 * « Mes tracés » (conception GPS du 10 décembre 2026, § 4) : par tracé, l'œil (affiché ou masqué), la pastille de sa
 * couleur (toucher : les huit couleurs), son nom et sa longueur (toucher : sa fiche), renommer, supprimer (après une
 * question). [ouvertAuDebut] : un tracé déjà ouvert (captures).
 */
@Composable
internal fun MesTraces(s: EtatSentiers, ouvertAuDebut: Pair<String, OuvertTrace>? = null) {
    val gardees by s.gardees.collectAsState()
    var ouvert by remember { mutableStateOf(ouvertAuDebut) }
    Bloc {
        gardees.forEachIndexed { i, t ->
            val ici = ouvert?.takeIf { it.first == t.nom }?.second
            LigneTrace(
                t, ici, derniere = i == gardees.lastIndex,
                onOuvre = { o -> ouvert = if (ici == o) null else t.nom to o },
                onFerme = { ouvert = null },
                onChoisis = { s.choisisTrace(t) },
                onVisible = { s.montre(t, it) },
                onCouleur = { s.colore(t, it); ouvert = null },
                onNom = { s.renomme(t, it); ouvert = null },
                onSupprime = { s.supprime(t); ouvert = null },
            )
        }
    }
}

@Composable
private fun LigneTrace(
    t: TraceGpx, ouvert: OuvertTrace?, derniere: Boolean,
    onOuvre: (OuvertTrace) -> Unit, onFerme: () -> Unit, onChoisis: () -> Unit, onVisible: (Boolean) -> Unit,
    onCouleur: (String) -> Unit, onNom: (String) -> Unit, onSupprime: () -> Unit,
) {
    val couleur = hex(t.couleur)
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Bouton(if (t.visible) "eye-outline" else "eye-off-outline", if (t.visible) Couleurs.texte else Couleurs.sourd,
                if (t.visible) "Masquer « ${t.nom} »" else "Afficher « ${t.nom} »") { onVisible(!t.visible) }
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { onOuvre(OuvertTrace.COULEUR) }
                    .semantics { contentDescription = "Couleur de « ${t.nom} »" },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(if (t.visible) couleur else couleur.copy(alpha = 0.35f)).border(2.dp, Couleurs.texte.copy(alpha = 0.8f), CircleShape))
            }
            Column(Modifier.weight(1f).clickable(role = Role.Button, onClick = onChoisis).padding(vertical = 5.dp, horizontal = 4.dp)) {
                // Un nom trop long finit par « … ».
                androidx.compose.material3.Text(t.nom, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = Barlow, color = if (t.visible) Couleurs.texte else Couleurs.pale, fontSize = 15.5.sp))
                Texte(resume(t.km, t.montee) + if (t.visible) "" else " · masqué", Couleurs.sourd, 12.5.sp, lignes = 1)
            }
            Bouton("pencil-outline", Couleurs.pale, "Renommer « ${t.nom} »") { onOuvre(OuvertTrace.NOM) }
            Bouton("delete-outline", Couleurs.pale, "Supprimer « ${t.nom} »") { onOuvre(OuvertTrace.SUPPRIMER) }
        }
        when (ouvert) {
            OuvertTrace.COULEUR -> Palette(t.couleur, onCouleur)
            OuvertTrace.NOM -> Renommage(t.nom, onNom, onFerme)
            OuvertTrace.SUPPRIMER -> Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Texte("Supprimer ce tracé ?", Couleurs.texte, 14.sp, Modifier.weight(1f))
                PetitBouton("Non", Couleurs.carte, Couleurs.texte, onFerme)
                PetitBouton("Supprimer", Couleurs.rouge, Couleurs.texte, onSupprime)
            }
            null -> {}
        }
        if (!derniere) Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
    }
}

/** Les huit couleurs de la palette d'Igor, celle du tracé cerclée. */
@Composable
private fun Palette(choisie: String, onCouleur: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        TracesGardees.COULEURS.forEachIndexed { i, c ->
            val oui = c == choisie
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.RadioButton) { onCouleur(c) }
                    .semantics { contentDescription = "Couleur ${i + 1}"; selected = oui },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(if (oui) 30.dp else 24.dp).clip(CircleShape).border(2.dp, if (oui) Couleurs.texte else Couleurs.trait, CircleShape).padding(if (oui) 4.dp else 0.dp)
                    .clip(CircleShape).background(hex(c)))
            }
        }
    }
}

/** Le nom à changer, en place : Entrée ou ✓ garde, ✕ annule. */
@Composable
private fun Renommage(nom: String, onNom: (String) -> Unit, onFerme: () -> Unit) {
    var texte by remember(nom) { mutableStateOf(nom) }
    val forme = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.weight(1f).height(44.dp).clip(forme).background(Couleurs.fond).border(1.dp, Couleurs.trait, forme).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            BasicTextField(
                texte, { texte = it.take(TracesGardees.NOM_MAX) }, Modifier.fillMaxWidth().semantics { contentDescription = "Nom du tracé" }, singleLine = true,
                textStyle = TextStyle(fontFamily = Barlow, color = Couleurs.texte, fontSize = 15.sp), cursorBrush = SolidColor(Couleurs.rouge),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onNom(texte) }),
            )
        }
        Bouton("check", Couleurs.vert, "Garder le nom") { onNom(texte) }
        Bouton("close", Couleurs.pale, "Annuler") { onFerme() }
    }
}

@Composable
private fun Bouton(picto: String, teinte: androidx.compose.ui.graphics.Color, description: String, taille: Dp = 40.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(taille).clip(RoundedCornerShape(11.dp)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Picto(picto, teinte, 21.dp) }
}

@Composable
private fun PetitBouton(nom: String, fond: androidx.compose.ui.graphics.Color, texte: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(10.dp)).background(fond).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Texte(nom, texte, 14.sp, lignes = 1) }
}
