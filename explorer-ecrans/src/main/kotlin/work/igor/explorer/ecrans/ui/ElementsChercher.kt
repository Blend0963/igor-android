package work.igor.explorer.ecrans.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime

// Les morceaux des panneaux de chercher (croquis 59, images 3 et 4) : puces, tuiles teintées, boutons d'action,
// la phrase d'Igor marquée de l'œil, les lignes de résultats.

/** L'heure des panneaux de chercher (horaires « Ouvert · ferme à… ») : fixée par les captures, sinon l'heure du téléphone. */
val HeureChercher = staticCompositionLocalOf<LocalDateTime?> { null }

/** Une puce (« chip ») : neutre, ou teintée d'une couleur (Ouvert en vert). */
@Composable
fun PuceChercher(texte: String, couleur: Color? = null, picto: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val forme = RoundedCornerShape(10.dp)
    var m = modifier.clip(forme).background(if (couleur != null) Couleurs.teinte(couleur) else Couleurs.carte2)
    if (couleur != null) m = m.border(1.dp, couleur.copy(alpha = 0.45f), forme)
    if (onClick != null) m = m.clickable(role = Role.Button, onClick = onClick)
    Row(m.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (picto != null) { Picto(picto, couleur ?: if (picto == "star") Couleurs.ambre else Couleurs.pale, 14.dp); Spacer(Modifier.width(6.dp)) }
        Texte(texte, couleur ?: Couleurs.pale, 13.sp, lignes = 1)
    }
}

/**
 * Une tuile « Autour de vous » (croquis 107) : neutre, seul le pictogramme porte la couleur de la famille ; choisie,
 * elle prend la teinte de l'action (violet).
 */
@Composable
fun TuileTeintee(nom: String, picto: String, couleur: Color, modifier: Modifier = Modifier, choisie: Boolean = false, hauteur: Dp = 78.dp, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    val accent = Couleurs.accent
    Column(
        modifier.height(hauteur).clip(forme).background(if (choisie) Couleurs.teinte(accent, 0.14f) else Couleurs.carte2)
            .border(if (choisie) 1.5.dp else 1.dp, if (choisie) accent.copy(alpha = 0.6f) else Couleurs.trait, forme)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom },
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Picto(picto, couleur, 24.dp)
        Spacer(Modifier.height(6.dp))
        Texte(nom, Couleurs.texte, 12.5.sp, lignes = 1)
    }
}

/** Un bouton d'action en tuile (croquis : « btn », 62 dp) ; [principal] prend la couleur (Y aller, en violet). */
@Composable
fun BoutonTuile(nom: String, picto: String, modifier: Modifier = Modifier, principal: Boolean = false, actif: Boolean = false, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    // Croquis 107 : l'action principale est pleine (violet, encre blanche le jour, sombre la nuit) ; « actif » reste teinté.
    val k = if (actif) Couleurs.ambre else Couleurs.accent
    val fond = if (principal) k else if (actif) Couleurs.teinte(k, 0.22f) else Couleurs.carte2
    val filet = if (principal) k else if (actif) k.copy(alpha = 0.65f) else Couleurs.trait
    val encre = if (principal) Couleurs.encreSur(k) else if (actif) k else Couleurs.texte
    Column(
        modifier.height(62.dp).clip(forme).background(fond).border(1.dp, filet, forme)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom },
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Picto(picto, if (principal || actif) encre else Couleurs.pale, 21.dp)
        Spacer(Modifier.height(5.dp))
        Texte(nom, encre, 13.sp, lignes = 1)
    }
}

/** La phrase d'Igor, marquée de l'œil (croquis : « igor »). */
@Composable
fun BulleIgor(texte: String, couleur: Color = Couleurs.texte, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Couleurs.carte2).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Oeil(20.dp, Modifier.padding(top = 1.dp))
        Spacer(Modifier.width(10.dp))
        Texte(texte, couleur, 14.5.sp)
    }
}

/** Une ligne d'une liste (résultats, lieux gardés, lieux d'Igor) : pictogramme, nom, sous-titre, valeur à droite. */
@Composable
fun LigneLieu(nom: String, sousTitre: String?, valeur: String?, picto: String, couleur: Color, sousCouleur: Color = Couleurs.sourd, derniere: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Picto(picto, couleur, 20.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Texte(nom, Couleurs.texte, 15.5.sp, lignes = 1)
                if (!sousTitre.isNullOrBlank()) Texte(sousTitre, sousCouleur, 12.5.sp, lignes = 1)
            }
            if (valeur != null) { Spacer(Modifier.width(12.dp)); Texte(valeur, Couleurs.pale, 14.sp, lignes = 1) }
        }
        if (!derniere) Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
    }
}

/** Un bloc de lignes (fond « carte », coins de 16). */
@Composable
fun Bloc(modifier: Modifier = Modifier, contenu: @Composable () -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Couleurs.carte2).padding(horizontal = 14.dp, vertical = 2.dp)) { contenu() }

/** Un mot discret (« Recherche… », « Rien trouvé. »). */
@Composable
fun Mot(t: String, modifier: Modifier = Modifier) = Texte(t, Couleurs.pale, 14.sp, modifier.padding(vertical = 8.dp))

/** Une case « Mes lieux » : pictogramme, nom, détail. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun CaseMesLieux(
    nom: String, detail: String, picto: String, modifier: Modifier = Modifier, actif: Boolean = false,
    onLongClick: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val forme = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(forme).background(Couleurs.carte2).let { if (actif) it.border(1.dp, Couleurs.accent.copy(alpha = 0.55f), forme) else it }
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics { contentDescription = "$nom, $detail" },
    ) {
        Picto(picto, Couleurs.pale, 20.dp)
        Spacer(Modifier.height(6.dp))
        Texte(nom, Couleurs.texte, 15.sp, lignes = 1)
        Texte(detail, Couleurs.sourd, 12.sp, lignes = 1)
    }
}

/** Un petit lien texte (« Maison · Travail »). */
@Composable
fun LienTexte(t: String, couleur: Color = Couleurs.accent, onClick: () -> Unit) =
    Texte(t, couleur, 13.sp, Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp))

/** Partager, ouvrir un lien, appeler : par l'hôte s'il le fait, sinon par Android directement. */
object Sorties {
    fun partage(c: Context, a: ActionsExplorer, titre: String, texte: String) {
        if (a.partage(titre, texte)) return
        val envoi = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, titre).putExtra(Intent.EXTRA_TEXT, texte)
        runCatching { c.startActivity(Intent.createChooser(envoi, "Partager").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Seulement http(s) : rien d'autre ne part de la fiche. */
    fun ouvre(c: Context, a: ActionsExplorer, url: String) {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return
        if (a.ouvreLien(url)) return
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Le composeur, le numéro écrit : rien n'appelle tout seul. */
    fun appelle(c: Context, a: ActionsExplorer, numero: String) {
        if (numero.isBlank() || a.appelle(numero)) return
        runCatching { c.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$numero")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
