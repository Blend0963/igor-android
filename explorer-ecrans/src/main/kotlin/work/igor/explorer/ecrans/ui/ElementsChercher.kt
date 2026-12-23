package work.igor.explorer.ecrans.ui

import work.igor.theme.creux
import work.igor.theme.verre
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import work.igor.theme.Teintes
import java.time.LocalDateTime

// Les morceaux des panneaux de chercher (croquis 59, images 3 et 4) : puces, tuiles teintées, boutons d'action,
// la phrase d'Igor marquée de l'œil, les lignes de résultats.

/** L'heure des panneaux de chercher (horaires « Ouvert · ferme à… ») : fixée par les captures, sinon l'heure du téléphone. */
val HeureChercher = staticCompositionLocalOf<LocalDateTime?> { null }

/** Une puce (croquis 172, « e-p ») : neutre, ou dans la couleur d'un état (Ouvert en vert, Fermé en rouge). */
@Composable
fun PuceChercher(texte: String, couleur: Color? = null, picto: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    // La couleur reçue (celle des fiches, PaletteExplorer) ne dit plus que l'état : vert, rouge, bleu ou ambre.
    val ton = when {
        couleur == null -> TonPuce.NEUTRE
        couleur.green > couleur.red && couleur.green >= couleur.blue -> TonPuce.VERT
        couleur.blue > couleur.red -> TonPuce.BLEU
        couleur.red > 0.8f && couleur.green < 0.5f -> TonPuce.ROUGE
        else -> TonPuce.AMBRE
    }
    PuceEtat(texte, ton, modifier, picto, onClick = onClick)
}

/**
 * Une tuile « Autour de vous » (croquis 172, « e-cats ») : une seule teinte pour les douze catégories ; celle qui est
 * choisie s'éclaire. [couleur] (la famille) ne sert plus à l'écran : elle reste la couleur des épingles de la carte.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun TuileTeintee(nom: String, picto: String, couleur: Color, modifier: Modifier = Modifier, choisie: Boolean = false, hauteur: Dp = 70.dp, onClick: () -> Unit) =
    Tuile(nom, picto, modifier, choisie, hauteur, onClick)

/**
 * Une action d'une fiche en tuile (croquis 172 : la même tuile que les modes de trajet, 58 dp). [actif] : la tuile
 * s'éclaire (« Gardé »). [principal] : l'action de l'écran, en ambre.
 */
@Composable
fun BoutonTuile(nom: String, picto: String, modifier: Modifier = Modifier, principal: Boolean = false, actif: Boolean = false, onClick: () -> Unit) {
    if (!principal) return Tuile(nom, picto, modifier, actif, 58.dp, onClick)
    val encre = Color(0xFF1A1408)
    Column(
        modifier.height(58.dp).plein(16.dp)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom },
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Picto(picto, encre, 23.dp)
        Texte(nom, encre, 12.5.sp, Modifier.padding(top = 4.dp), FontWeight.Medium, lignes = 1)
    }
}

/** La phrase d'Igor, marquée de l'œil (croquis 175, « e-mot ») : un creux, l'œil rouge au trait. */
@Composable
fun BulleIgor(texte: String, couleur: Color = Couleurs.texte, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().creux(16.dp, Couleurs.matiere).padding(horizontal = 14.dp, vertical = 12.dp)) {
        OeilTrait(20.dp, Modifier.padding(top = 1.dp), trait = 2.dp, pupille = 7.dp)
        Spacer(Modifier.width(12.dp))
        Texte(texte, couleur, 14.5.sp, hauteurLigne = 20.sp)
    }
}

/**
 * Une ligne d'une liste (croquis 172, « e-l » : résultats, lieux gardés, lieux d'Igor) : pictogramme, nom, sous-titre,
 * et la valeur à droite, en Rubik. [couleur] : celle du pictogramme (pâle par défaut dans le croquis).
 */
@Composable
fun LigneLieu(
    nom: String, sousTitre: String?, valeur: String?, picto: String, couleur: Color, sousCouleur: Color = Couleurs.pale, derniere: Boolean = false,
    /** Le début du sous-titre à écrire en clair (« devant »). */
    enClair: String? = null, onClick: () -> Unit,
) {
    val filet = Teintes.lisere
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick)
            .drawBehind { if (!derniere) drawLine(filet, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picto(picto, couleur, 21.dp)
        Spacer(Modifier.width(13.dp))
        NomEtDetail(nom, sousTitre, Modifier.weight(1f).padding(vertical = 9.dp), couleurDetail = sousCouleur, enClair = enClair)
        if (valeur != null) { Spacer(Modifier.width(13.dp)); Chiffres(valeur, Couleurs.pale, 14.sp) }
    }
}

/** Un bloc de lignes (croquis 172, « e-g » : du verre, coins de 20). */
@Composable
fun Bloc(modifier: Modifier = Modifier, contenu: @Composable () -> Unit) = Groupe(modifier, contenu)

/** Un mot discret (« Recherche… », « Rien trouvé. »). */
@Composable
fun Mot(t: String, modifier: Modifier = Modifier) = Texte(t, Couleurs.pale, 14.sp, modifier.padding(vertical = 8.dp))

/** Une case « Mes lieux » (croquis 172, « e-ml ») : le pictogramme et le nom sur une ligne, le détail dessous, en Rubik. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun CaseMesLieux(
    nom: String, detail: String, picto: String, modifier: Modifier = Modifier, actif: Boolean = false,
    onLongClick: (() -> Unit)? = null, onClick: () -> Unit,
) {
    Column(
        modifier.height(70.dp).tuile(actif)
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick).padding(horizontal = 12.dp)
            .semantics { contentDescription = "$nom, $detail" },
        // Croquis 172 (« e-ml ») : le pictogramme et le nom au milieu ; la seconde ligne calée à gauche, à 40 dp du bord
        // de la tuile (12 de marge, 28 de retrait), pas au milieu.
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.Start,
    ) {
        Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Picto(picto, Couleurs.pale, 19.dp)
            Spacer(Modifier.width(9.dp))
            Texte(nom, Couleurs.texte, 15.sp, poids = FontWeight.Medium, lignes = 1)
        }
        Chiffres(detail, Couleurs.pale, 12.5.sp, Modifier.padding(start = 28.dp, top = 1.dp))
    }
}

/** Un petit lien texte (« Maison », « Travail », « Retour ») : en clair et en demi-gras, sans couleur. */
@Composable
fun LienTexte(t: String, couleur: Color = Couleurs.texte, onClick: () -> Unit) =
    Texte(t, couleur, 13.sp, Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp), FontWeight.Medium)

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
