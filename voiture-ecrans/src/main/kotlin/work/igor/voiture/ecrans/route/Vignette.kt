package work.igor.voiture.ecrans.route

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.guidage.LigneVignette
import work.igor.voiture.guidage.MembreGroupe
import work.igor.voiture.guidage.SorteFrise
import work.igor.voiture.guidage.Ton
import work.igor.voiture.guidage.VueVignette

/*
 * La vignette d'un point de la frise (croquis 68, écran 2 ; igor-drive-card openPop de l'original) : radar (limite,
 * votre vitesse), station (tous les prix, « rupture », et le bouton « Ajouter en étape », ajout du 5 décembre),
 * bouchon (longueur, retard), péage, météo (« Forte pluie · pendant 12 km · vers 18:05 », le conseil), étape, arrivée.
 * Un groupe de points proches (croquis 79) : « 3 radars, 1 station », « entre 2,6 et 3,3 km », puis une ligne par
 * point, qui ouvre sa vignette. Elle prend la sortie de `Vignettes.vue` et rend ses gestes : le toucher qui la garde
 * 6 s de plus, l'étape, la ligne d'un groupe.
 *
 * Montage (assembleur) : au-dessus du point touché de la frise, sa pointe sur le point ([flecheX] : la place de la
 * pointe dans la largeur, quand la vignette est poussée contre un bord), par-dessus le milieu et la colonne de droite.
 */

/** La largeur d'une vignette sur la planche. */
val LARGEUR_VIGNETTE: Dp = 262.dp

/**
 * La vignette. [onToucher] : un toucher dessus (`Vignettes.toucheVignette`). [onAjouterEtape] : non nul, le bouton
 * « Ajouter en étape » se montre (station avec sa position : `Vignettes.etape(frise, vue.id)` non nul).
 */
@Composable
fun Vignette(
    vue: VueVignette, modifier: Modifier = Modifier, flecheX: Float = 0.5f, onToucher: () -> Unit, onAjouterEtape: (() -> Unit)? = null,
    onLigne: (String) -> Unit = {},
) {
    val k = teinteIgor(vue.teinte)
    val forme = RoundedCornerShape(14.dp)
    Column(modifier.width(LARGEUR_VIGNETTE)) {
        Column(
            Modifier.fillMaxWidth().clip(forme).background(Couleurs.carte2).border(1.dp, k.copy(alpha = 0.53f), forme)
                .cible("Garder la vignette", onClick = onToucher).padding(start = 13.dp, end = 13.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Un nom long (une station) passe sur deux lignes plutôt que d'être coupé.
            Row(verticalAlignment = Alignment.Top) {
                IconeDessinee(vue.icone, k, 26.dp)
                Texte(vue.titre, 19, poids = FontWeight.Medium, lignes = 2, modifier = Modifier.weight(1f).padding(start = 8.dp))
                // Un groupe dit ses distances dessous (« entre 2,6 et 3,3 km ») : le titre garde la place.
                if (vue.membres.isEmpty()) Texte(if (vue.distance == "ici") "ici" else "dans ${vue.distance}", 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
            }
            when {
                vue.membres.isNotEmpty() -> Groupe(vue, onLigne)
                vue.sorte == SorteFrise.Meteo -> Meteo(vue, k)
                else -> {
                    if (vue.sousTitre.isNotEmpty()) Texte(vue.sousTitre, 14, Couleurs.pale, lignes = 2)
                    if (vue.quand.isNotEmpty()) Texte(vue.quand, 14, Couleurs.pale, lignes = 1)
                    vue.attente?.let { Texte(it, 14, Couleurs.sourd, lignes = 1) }
                    for (l in vue.lignes) Ligne(l)
                }
            }
            if (onAjouterEtape != null) {
                val f = RoundedCornerShape(12.dp)
                Row(
                    Modifier.padding(top = 6.dp).fillMaxWidth().clip(f).background(Couleurs.teinte(Couleurs.violet, 0.2f))
                        .border(1.dp, Couleurs.violet.copy(alpha = 0.55f), f).cible("Ajouter en étape", onClick = onAjouterEtape),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    PictoRoute("map-marker-plus", Couleurs.violet, 22.dp)
                    Texte("Ajouter en étape", 16, Couleurs.violet, FontWeight.Medium, lignes = 1, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.trait)) {
                Box(Modifier.fillMaxWidth(vue.barre.toFloat().coerceIn(0f, 1f)).height(3.dp).clip(RoundedCornerShape(2.dp)).background(k))
            }
        }
        // La pointe, vers le point de la frise.
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val x = size.width * flecheX.coerceIn(0.1f, 0.9f)
            val p = Path().apply { moveTo(x - 8.dp.toPx(), 0f); lineTo(x + 8.dp.toPx(), 0f); lineTo(x, size.height); close() }
            drawPath(p, Couleurs.carte2)
            drawLine(k.copy(alpha = 0.53f), Offset(x - 8.dp.toPx(), 0f), Offset(x, size.height), 1.dp.toPx())
            drawLine(k.copy(alpha = 0.53f), Offset(x + 8.dp.toPx(), 0f), Offset(x, size.height), 1.dp.toPx())
        }
    }
}

/** La météo : « pendant 12 km · vers 18:05 », « à l'heure où vous y passerez », le conseil dans sa teinte. */
@Composable
private fun Meteo(vue: VueVignette, k: Color) {
    val sur = vue.lignes.firstOrNull { it.nom == "Sur" }?.valeur
    val conseil = vue.lignes.firstOrNull { it.nom == "Conseil" }?.valeur
    if (sur != null || vue.quand.isNotEmpty()) {
        Text(
            buildAnnotatedString {
                if (sur != null) { append("pendant "); withStyle(SpanStyle(color = Couleurs.texte)) { append(sur) } }
                if (sur != null && vue.quand.isNotEmpty()) append(" · ")
                if (vue.quand.isNotEmpty()) withStyle(SpanStyle(color = Couleurs.texte)) { append(vue.quand) }
            },
            maxLines = 1, softWrap = false, style = TextStyle(color = Couleurs.pale, fontSize = 16.sp, fontFamily = Barlow),
        )
    }
    if (vue.sousTitre.isNotEmpty()) Texte(vue.sousTitre, 14, Couleurs.pale, lignes = 1)
    if (!conseil.isNullOrEmpty()) Texte(conseil, 14, k, lignes = 2, modifier = Modifier.padding(top = 2.dp))
}

/** Une ligne : pictogramme, nom, valeur dans la couleur de son ton. */
@Composable
private fun Ligne(l: LigneVignette) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PictoRoute(l.picto, Couleurs.sourd, 16.dp)
        Texte(l.nom, 14, Couleurs.pale, lignes = 1, modifier = Modifier.weight(1f).padding(start = 6.dp))
        Texte(l.valeur, 15, couleurTon(l.ton), lignes = 1, modifier = Modifier.padding(start = 6.dp))
    }
}

/** La couleur d'un ton de ligne. */
fun couleurTon(t: Ton): Color = when (t) {
    Ton.Normal -> Couleurs.texte
    Ton.Bon -> Couleurs.vert
    Ton.Alerte -> Couleurs.ambre
    Ton.Mauvais -> Couleurs.rouge
    Ton.Discret -> Couleurs.sourd
}

/** Les lignes d'un groupe montrées (60 de haut chacune : une cible) ; au-delà, « et 3 autres ». */
private const val LIGNES_GROUPE = 4

/** Un groupe : « entre 2,6 et 3,3 km · vers 17:03 », puis ses points, chacun touchable (sa vignette). */
@Composable
private fun Groupe(vue: VueVignette, onLigne: (String) -> Unit) {
    Texte(listOf(vue.sousTitre, vue.quand).filter { it.isNotEmpty() }.joinToString(" · "), 14, Couleurs.pale, lignes = 1)
    for (m in vue.membres.take(LIGNES_GROUPE)) LigneGroupe(m, onLigne)
    val reste = vue.membres.size - LIGNES_GROUPE
    if (reste > 0) Texte("et $reste autre" + (if (reste > 1) "s" else "") + " plus loin", 13, Couleurs.sourd, lignes = 1)
    Texte("touchez une ligne : sa vignette", 13, Couleurs.sourd, lignes = 1, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun LigneGroupe(m: MembreGroupe, onLigne: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(CIBLE).cible(m.nom) { onLigne(m.id) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconeDessinee(m.icone, teinteIgor(m.icone.teinte), 20.dp)
        Texte(m.nom, 15, Couleurs.texte, lignes = 1, modifier = Modifier.weight(1f).padding(start = 8.dp))
        Texte(m.distance, 15, Couleurs.texte, lignes = 1, modifier = Modifier.padding(start = 6.dp))
    }
}
