package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Une couche qu'on retouche : son nom, sa couleur, son verrou (base Standard) et, parfois, une taille. */
data class CoucheRetouche(
    val key: String,
    val nom: String,
    val couleur: String?,
    val verrou: Boolean,
    val taille: Double? = null,
    val tailleMin: Double = 0.0,
    val tailleMax: Double = 1.0,
)

/** Le détail d'un contrôle de lisibilité (le nom du contrôle et son niveau 0/1/2). */
data class LigneLisibilite(val nom: String, val niveau: Int)

/** Les teintes proposées pour retoucher une couche (palette d'Igor + quelques neutres). */
private val NUANCIER = listOf(
    "#E0372F", "#E2A94A", "#5CC28F", "#6CC4F5", "#B48CE0", "#59D0E0",
    "#ECE7DE", "#9A948A", "#6B665E", "#2C2A27", "#1B1A18", "#131211",
)

/**
 * Les RETOUCHES d'un thème sur le téléphone fermé (croquis 75) : un sous-ensemble sûr de
 * couches, la couleur et (pour quelques-unes) la taille. L'éditeur complet est sur le site
 * et le Pixel Fold ouvert. Une base Standard verrouille les couches du fond (cadenas).
 *
 * Le contrôle de lisibilité AVERTIT seulement : il n'empêche jamais de choisir, et ne bascule
 * jamais sur le secours. Vue pure, pilotée par ses paramètres (aucun Mapbox).
 */
@Composable
fun RetoucheTheme(
    nom: String,
    variante: String,
    couches: List<CoucheRetouche>,
    choisie: String?,
    controleMot: String,
    controleNiveau: Int,
    controles: List<LigneLisibilite>,
    modifier: Modifier = Modifier,
    peutAnnuler: Boolean = false,
    /** Faux quand la vue est posée dans un panneau qui défile déjà (la feuille d'Explorer). */
    defile: Boolean = true,
    surVariante: (String) -> Unit = {},
    surChoix: (String) -> Unit = {},
    surCouleur: (String, String) -> Unit = { _, _ -> },
    surTaille: (String, Double) -> Unit = { _, _ -> },
    surAnnuler: () -> Unit = {},
) {
    Column(if (defile) modifier.background(Couleurs.fond).verticalScroll(rememberScrollState()).padding(14.dp) else modifier) {
        // En-tête : le nom du thème, nuit/jour, annuler.
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte(nom, taille = 18.sp, poids = FontWeight.Medium, modifier = Modifier.weight(1f), lignes = 1)
            Puce("Nuit", variante == "nuit") { surVariante("nuit") }
            Box(Modifier.size(6.dp))
            Puce("Jour", variante == "jour") { surVariante("jour") }
        }

        // L'avertissement de lisibilité (il avertit, il ne décide pas).
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(couleurNiveau(controleNiveau).copy(alpha = 0.16f)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(couleurNiveau(controleNiveau)))
            Column(Modifier.padding(start = 8.dp)) {
                Texte(controleMot.replaceFirstChar { it.uppercase() }, couleurNiveau(controleNiveau), 14.sp, poids = FontWeight.Medium)
                Texte("Un avertissement : vous gardez le thème choisi.", Couleurs.pale, 11.sp)
            }
        }

        Section("Couches")
        couches.forEach { c -> Couche(c, c.key == choisie, surChoix) }

        // Les réglages de la couche choisie : les teintes, puis la taille.
        val cible = couches.firstOrNull { it.key == choisie }
        if (cible != null && !cible.verrou) {
            Section("Couleur de « ${cible.nom} »")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NUANCIER.take(6).forEach { h -> Nuance(h, cible.couleur) { surCouleur(cible.key, h) } }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NUANCIER.drop(6).forEach { h -> Nuance(h, cible.couleur) { surCouleur(cible.key, h) } }
            }
            if (cible.taille != null) {
                Section("Taille")
                Curseur(cible.taille, cible.tailleMin, cible.tailleMax) { surTaille(cible.key, it) }
            }
        } else if (cible != null && cible.verrou) {
            Section("Couleur de « ${cible.nom} »")
            Texte("Cette couche est dessinée par Mapbox Standard : on ne la retouche pas ici.", Couleurs.pale, 12.sp)
        }

        if (peutAnnuler) {
            Box(
                Modifier.padding(top = 14.dp).clip(RoundedCornerShape(12.dp)).background(Couleurs.carte2)
                    .border(1.dp, Couleurs.trait, RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = surAnnuler).padding(horizontal = 16.dp, vertical = 10.dp),
            ) { Texte("Annuler", Couleurs.texte, 14.sp, poids = FontWeight.Medium) }
        }
    }
}

/** Une petite puce nuit/jour. */
@Composable
private fun Puce(t: String, actif: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp)).background(if (actif) Couleurs.rouge.copy(alpha = 0.18f) else Couleurs.carte2)
            .border(1.dp, if (actif) Couleurs.rouge else Couleurs.trait, RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    ) { Texte(t, if (actif) Couleurs.texte else Couleurs.pale, 13.sp, poids = FontWeight.Medium) }
}

/** Une ligne de couche : sa pastille de couleur, son nom, le cadenas si elle est verrouillée. */
@Composable
private fun Couche(c: CoucheRetouche, choisie: Boolean, surChoix: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp))
            .background(if (choisie) Couleurs.carte2 else Color.Transparent)
            .border(1.dp, if (choisie) Couleurs.rouge else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button) { surChoix(c.key) }
            .semantics { contentDescription = c.nom }.padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(coul(c.couleur)).border(1.dp, Couleurs.trait, RoundedCornerShape(6.dp)))
        Texte(c.nom, taille = 14.sp, modifier = Modifier.weight(1f).padding(start = 10.dp))
        if (c.verrou) Texte("🔒", Couleurs.sourd, 13.sp)
        else if (c.taille != null) Texte("${c.taille.toInt()} px", Couleurs.pale, 12.sp)
    }
}

/** Une pastille du nuancier (ronde ; le filet rouge marque la teinte actuelle). */
@Composable
private fun Nuance(hex: String, actuelle: String?, onClick: () -> Unit) {
    val choisie = actuelle?.equals(hex, ignoreCase = true) == true
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(coul(hex))
            .border(if (choisie) 2.dp else 1.dp, if (choisie) Couleurs.texte else Couleurs.trait, CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Teinte $hex" },
    )
}

/** Un curseur de taille : la piste, la part remplie, le bouton ; un toucher pose la taille à cet endroit (par demi-pixel). */
@Composable
private fun Curseur(valeur: Double, min: Double, max: Double, surValeur: (Double) -> Unit) {
    val part = ((valeur - min) / (max - min)).coerceIn(0.0, 1.0).toFloat()
    Canvas(
        Modifier.fillMaxWidth().height(36.dp)
            .pointerInput(min, max) {
                detectTapGestures { o ->
                    val k = ((o.x - 10f) / (size.width - 20f)).coerceIn(0f, 1f)
                    surValeur(Math.round((min + (max - min) * k) * 2) / 2.0)
                }
            }
            .semantics { contentDescription = "Taille ${valeur.toInt()}" },
    ) {
        val y = size.height / 2
        drawLine(Couleurs.trait, Offset(10f, y), Offset(size.width - 10f, y), strokeWidth = 6f)
        val x = 10f + (size.width - 20f) * part
        drawLine(Couleurs.rouge, Offset(10f, y), Offset(x, y), strokeWidth = 6f)
        drawCircle(Couleurs.rouge, radius = 13f, center = Offset(x, y))
    }
}
