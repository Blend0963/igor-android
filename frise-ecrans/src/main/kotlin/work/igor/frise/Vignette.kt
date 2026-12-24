package work.igor.frise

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
import work.igor.fleches.DistanceQuiReste
import work.igor.fleches.PAS_AUTORADIO_MS
import androidx.compose.ui.unit.sp
import work.igor.commun.guidage.frise.LigneVignette
import work.igor.commun.guidage.frise.MembreGroupe
import work.igor.commun.guidage.frise.SorteFrise
import work.igor.commun.guidage.frise.Ton
import work.igor.commun.guidage.frise.VueVignette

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

/** La largeur d'une vignette sur la planche de l'autoradio (et sur le téléphone ; 280 dp sur un écran large). */
val LARGEUR_VIGNETTE: Dp = 262.dp

/**
 * La vignette. [onToucher] : un toucher dessus (`Vignettes.toucheVignette`). [onAjouterEtape] : non nul, le bouton
 * « Ajouter en étape » se montre (station avec sa position : `Vignettes.etape(frise, vue.id)` non nul).
 */
@Composable
fun Vignette(
    vue: VueVignette, h: HabillageFrise, modifier: Modifier = Modifier, flecheX: Float = 0.5f, largeur: Dp = h.peau?.largeur ?: LARGEUR_VIGNETTE,
    onToucher: () -> Unit, onAjouterEtape: (() -> Unit)? = null, onLigne: (String) -> Unit = {},
    /** La plaque qui la porte (croquis 200 : le verre d'Explorer, sur toute la largeur) ; nulle : la carte cerclée et sa pointe. */
    plaque: (@Composable (@Composable () -> Unit) -> Unit)? = null,
) {
    val k = teinteIgor(vue.teinte)
    h.peau?.let { return VignettePeau(vue, h, it, k, modifier.width(largeur), onToucher, onAjouterEtape, onLigne) }
    val forme = RoundedCornerShape(14.dp)
    val corps: @Composable () -> Unit = {
            // Un nom long (une station) passe sur deux lignes plutôt que d'être coupé.
            Row(verticalAlignment = Alignment.Top) {
                IconeDessinee(vue.icone, k, 26.dp)
                TexteFrise(vue.titre, 19, CouleursFrise.texte, poids = FontWeight.Medium, lignes = 2, modifier = Modifier.weight(1f).padding(start = 8.dp), police = h.police)
                // Un groupe dit ses distances dessous (« entre 2,6 et 3,3 km ») : le titre garde la place.
                if (vue.membres.isEmpty()) Loin(vue) { TexteFrise(it, 14, CouleursFrise.pale, lignes = 1, modifier = Modifier.padding(start = 6.dp, top = 4.dp), police = h.police) }
            }
            when {
                vue.membres.isNotEmpty() -> Groupe(vue, h, onLigne)
                vue.sorte == SorteFrise.Meteo -> Meteo(vue, k, h)
                else -> {
                    if (vue.sousTitre.isNotEmpty()) TexteFrise(vue.sousTitre, 14, CouleursFrise.pale, lignes = 2, police = h.police)
                    if (vue.quand.isNotEmpty()) TexteFrise(vue.quand, 14, CouleursFrise.pale, lignes = 1, police = h.police)
                    vue.attente?.let { TexteFrise(it, 14, CouleursFrise.sourd, lignes = 1, police = h.police) }
                    for (l in vue.lignes) Ligne(l, h)
                }
            }
            if (onAjouterEtape != null) {
                val f = RoundedCornerShape(12.dp)
                Row(
                    Modifier.padding(top = 6.dp).fillMaxWidth().clip(f).background(CouleursFrise.teinte(CouleursFrise.violet, 0.2f))
                        .border(1.dp, CouleursFrise.violet.copy(alpha = 0.55f), f).cibleFrise(h, "Ajouter en étape", onClick = onAjouterEtape),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    PictoRoute("map-marker-plus", CouleursFrise.violet, 22.dp)
                    TexteFrise("Ajouter en étape", 16, CouleursFrise.violet, poids = FontWeight.Medium, lignes = 1, modifier = Modifier.padding(start = 8.dp), police = h.police)
                }
            }
            h.barre(vue.barre.toFloat(), k, Modifier.padding(top = 8.dp).fillMaxWidth().height(3.dp))
    }
    if (plaque != null) {
        plaque { Column(Modifier.fillMaxWidth().cibleFrise(h, "Garder la vignette", onClick = onToucher), verticalArrangement = Arrangement.spacedBy(2.dp)) { corps() } }
        return
    }
    Column(modifier.width(largeur)) {
        Column(
            Modifier.fillMaxWidth().clip(forme).background(CouleursFrise.carte2).border(1.dp, k.copy(alpha = 0.53f), forme)
                .cibleFrise(h, "Garder la vignette", onClick = onToucher).padding(start = 13.dp, end = 13.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) { corps() }
        // La pointe, vers le point de la frise.
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val x = size.width * flecheX.coerceIn(0.1f, 0.9f)
            val p = Path().apply { moveTo(x - 8.dp.toPx(), 0f); lineTo(x + 8.dp.toPx(), 0f); lineTo(x, size.height); close() }
            drawPath(p, CouleursFrise.carte2)
            drawLine(k.copy(alpha = 0.53f), Offset(x - 8.dp.toPx(), 0f), Offset(x, size.height), 1.dp.toPx())
            drawLine(k.copy(alpha = 0.53f), Offset(x + 8.dp.toPx(), 0f), Offset(x, size.height), 1.dp.toPx())
        }
    }
}

/**
 * La même vignette dans la matière de l'autoradio (croquis 201) : le nom, puis « gazole 1,689 € · dans 4,8 km » ; dessous,
 * tout ce que la vignette disait déjà ; le bouton plein ; la barre qui se vide.
 */
@Composable
private fun VignettePeau(vue: VueVignette, h: HabillageFrise, peau: PeauVignette, k: Color, modifier: Modifier, onToucher: () -> Unit, onAjouterEtape: (() -> Unit)?, onLigne: (String) -> Unit) {
    Column(peau.carte(modifier).cibleFrise(h, "Garder la vignette", onClick = onToucher).then(peau.marges), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconeDessinee(vue.icone, k, 24.dp)
            TexteFrise(vue.titre, 19, CouleursFrise.texte, poids = FontWeight.Medium, lignes = 2, modifier = Modifier.weight(1f).padding(start = 12.dp), police = h.police)
        }
        if (vue.membres.isNotEmpty()) Groupe(vue, h, onLigne) else {
            // Le prix de votre carburant, le premier de la liste, monte à côté de la distance.
            val prix = vue.lignes.firstOrNull()?.takeIf { vue.sorte == SorteFrise.Station }
            val meteo = vue.sorte == SorteFrise.Meteo
            Loin(vue) { loin -> TexteFrise(
                listOfNotNull(prix?.let { "${it.nom.lowercase()} ${it.valeur}" }, loin, vue.quand.takeIf { it.isNotEmpty() && !meteo && prix == null }).joinToString(" · "),
                16, CouleursFrise.pale, lignes = 1, modifier = Modifier.padding(top = 4.dp), police = h.police,
            ) }
            if (meteo) Meteo(vue, k, h) else {
                val lieu = listOf(vue.sousTitre, vue.quand.takeIf { prix != null }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
                if (lieu.isNotEmpty()) TexteFrise(lieu, 14, CouleursFrise.sourd, lignes = 2, police = h.police)
                vue.attente?.let { TexteFrise(it, 14, CouleursFrise.sourd, lignes = 1, police = h.police) }
                for (l in vue.lignes) if (l !== prix) Ligne(l, h)
            }
        }
        if (onAjouterEtape != null) Box(Modifier.padding(top = 10.dp)) { peau.bouton("Ajouter en étape", onAjouterEtape) }
        h.barre(vue.barre.toFloat(), k, Modifier.padding(top = 10.dp).fillMaxWidth().height(3.dp))
    }
}

/** La météo : « pendant 12 km · vers 18:05 », « à l'heure où vous y passerez », le conseil dans sa teinte. */
@Composable
private fun Meteo(vue: VueVignette, k: Color, h: HabillageFrise) {
    val sur = vue.lignes.firstOrNull { it.nom == "Sur" }?.valeur
    val conseil = vue.lignes.firstOrNull { it.nom == "Conseil" }?.valeur
    if (sur != null || vue.quand.isNotEmpty()) {
        Text(
            buildAnnotatedString {
                if (sur != null) { append("pendant "); withStyle(SpanStyle(color = CouleursFrise.texte)) { append(sur) } }
                if (sur != null && vue.quand.isNotEmpty()) append(" · ")
                if (vue.quand.isNotEmpty()) withStyle(SpanStyle(color = CouleursFrise.texte)) { append(vue.quand) }
            },
            maxLines = 1, softWrap = false, style = TextStyle(color = CouleursFrise.pale, fontSize = 16.sp, fontFamily = h.police),
        )
    }
    if (vue.sousTitre.isNotEmpty()) TexteFrise(vue.sousTitre, 14, CouleursFrise.pale, lignes = 1, police = h.police)
    if (!conseil.isNullOrEmpty()) TexteFrise(conseil, 14, k, lignes = 2, modifier = Modifier.padding(top = 2.dp), police = h.police)
}

/** Une ligne : pictogramme, nom, valeur dans la couleur de son ton. */
@Composable
private fun Ligne(l: LigneVignette, h: HabillageFrise) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PictoRoute(l.picto, CouleursFrise.sourd, 16.dp)
        TexteFrise(l.nom, 14, CouleursFrise.pale, lignes = 1, modifier = Modifier.weight(1f).padding(start = 6.dp), police = h.police)
        TexteFrise(l.valeur, 15, couleurTon(l.ton), lignes = 1, modifier = Modifier.padding(start = 6.dp), police = h.police)
    }
}

/** La couleur d'un ton de ligne. */
fun couleurTon(t: Ton): Color = when (t) {
    Ton.Normal -> CouleursFrise.texte
    Ton.Bon -> CouleursFrise.vert
    Ton.Alerte -> CouleursFrise.ambre
    Ton.Mauvais -> CouleursFrise.rouge
    Ton.Discret -> CouleursFrise.sourd
}

/** Les lignes d'un groupe montrées (60 de haut chacune : une cible) ; au-delà, « et 3 autres ». */
private const val LIGNES_GROUPE = 4

/** Un groupe : « entre 2,6 et 3,3 km · vers 17:03 », puis ses points, chacun touchable (sa vignette). */
@Composable
private fun Groupe(vue: VueVignette, h: HabillageFrise, onLigne: (String) -> Unit) {
    TexteFrise(listOf(vue.sousTitre, vue.quand).filter { it.isNotEmpty() }.joinToString(" · "), 14, CouleursFrise.pale, lignes = 1, police = h.police)
    for (m in vue.membres.take(LIGNES_GROUPE)) LigneGroupe(m, h, onLigne)
    val reste = vue.membres.size - LIGNES_GROUPE
    if (reste > 0) TexteFrise("et $reste autre" + (if (reste > 1) "s" else "") + " plus loin", 13, CouleursFrise.sourd, lignes = 1, police = h.police)
    TexteFrise("touchez une ligne : sa vignette", 13, CouleursFrise.sourd, lignes = 1, modifier = Modifier.padding(top = 2.dp), police = h.police)
}

@Composable
private fun LigneGroupe(m: MembreGroupe, h: HabillageFrise, onLigne: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(h.cible).cibleFrise(h, m.nom) { onLigne(m.id) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconeDessinee(m.icone, teinteIgor(m.icone.teinte), 20.dp)
        TexteFrise(m.nom, 15, CouleursFrise.texte, lignes = 1, modifier = Modifier.weight(1f).padding(start = 8.dp), police = h.police)
        TexteFrise(m.distance, 15, CouleursFrise.texte, lignes = 1, modifier = Modifier.padding(start = 6.dp), police = h.police)
    }
}

/** « dans 2,3 km », puis « dans 640 m », « dans 639 m »… comme la manœuvre ; ou « ici ». */
@Composable
private fun Loin(vue: VueVignette, contenu: @Composable (String) -> Unit) {
    val m = vue.metres
    if (vue.distance == "ici") contenu("ici") else if (m == null) contenu("dans ${vue.distance}")
    else DistanceQuiReste(vue.id, m, vue.vitesse, vue.distance, PAS_AUTORADIO_MS) { contenu("dans $it") }
}
