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
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.guidage.LigneVignette
import work.igor.voiture.guidage.SorteFrise
import work.igor.voiture.guidage.TeinteFrise
import work.igor.voiture.guidage.Ton
import work.igor.voiture.guidage.VueVignette

/*
 * La vignette d'un point de la frise (croquis 68, écran 2 ; igor-drive-card openPop de l'original) : radar (limite,
 * votre vitesse), station (tous les prix, « rupture », et le bouton « Ajouter en étape », ajout du 5 décembre),
 * bouchon (longueur, retard), péage, météo (« Forte pluie · pendant 12 km · vers 18:05 », le conseil), étape, arrivée.
 * Elle prend la sortie de `Vignettes.vue` et rend deux gestes : le toucher qui la garde 6 s de plus, et l'étape.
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
fun Vignette(vue: VueVignette, modifier: Modifier = Modifier, flecheX: Float = 0.5f, onToucher: () -> Unit, onAjouterEtape: (() -> Unit)? = null) {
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
                PictoRoute(pictoFrise(vue.sorte, vue.symbole), k, 26.dp)
                Texte(vue.titre, 19, poids = FontWeight.Medium, lignes = 2, modifier = Modifier.weight(1f).padding(start = 8.dp))
                Texte(if (vue.distance == "ici") "ici" else "dans ${vue.distance}", 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
            }
            when (vue.sorte) {
                SorteFrise.Meteo -> Meteo(vue, k)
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

/** Les teintes de la frise, dans la palette d'Igor (radar ambre, station verte, bouchon rouge, ralenti orange, péage violet…). */
fun teinteIgor(t: TeinteFrise): Color = when (t) {
    TeinteFrise.Route -> Couleurs.cyan
    TeinteFrise.Radar -> Couleurs.ambre
    TeinteFrise.Station -> Couleurs.vert
    TeinteFrise.Ralenti, TeinteFrise.TronconRalenti -> ORANGE
    TeinteFrise.Bouchon -> Couleurs.rouge
    TeinteFrise.Peage, TeinteFrise.Orage, TeinteFrise.Etape -> Couleurs.violet
    TeinteFrise.Pluie -> Couleurs.bleu
    TeinteFrise.Neige, TeinteFrise.Arrivee -> Couleurs.texte
    TeinteFrise.Verglas -> Couleurs.cyan
    TeinteFrise.Brouillard, TeinteFrise.Suite -> Couleurs.pale
    TeinteFrise.Vent -> Couleurs.ambre
}

/** L'orange du ralenti (croquis 68). */
val ORANGE = Color(0xFFF08C1A)

/** Le pictogramme d'un point de la frise (à la place des émojis de l'original). */
fun pictoFrise(sorte: SorteFrise, symbole: String): String = when (sorte) {
    SorteFrise.Radar -> "cctv"
    SorteFrise.Station -> "gas-station"
    SorteFrise.Bouchon -> "alert"
    SorteFrise.Peage -> "boom-gate"
    SorteFrise.Etape -> "flag-variant"
    SorteFrise.Arrivee -> "flag-checkered"
    SorteFrise.Suite -> "chevron-right"
    SorteFrise.Meteo -> when (symbole) {
        "❄" -> "snowflake"
        "≋" -> "weather-fog"
        "⚡" -> "weather-lightning"
        "≈" -> "weather-windy"
        else -> "weather-pouring"
    }
}
