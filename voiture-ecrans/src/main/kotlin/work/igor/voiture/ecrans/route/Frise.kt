package work.igor.voiture.ecrans.route

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Carte
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.guidage.Frise
import work.igor.voiture.guidage.MeteoRoute
import work.igor.voiture.guidage.MotifBande
import work.igor.voiture.guidage.PointFrise
import work.igor.voiture.guidage.SorteFrise
import work.igor.voiture.guidage.TeinteFrise
import work.igor.voiture.guidage.VueFrise

/*
 * La frise « devant vous » (croquis 68, écran 2), élargie sous le milieu ET la colonne de droite : les 30 prochains km,
 * « vous » à gauche, la route cyan, les tronçons ralentis et les bouchons sur leur longueur, les bandes de météo
 * dessous, et les points (radars, stations avec leur prix, bouchons, péages, météo, étape, arrivée). Les places
 * viennent toutes de [Frise.vue] (parts de la piste) ; ici on les pose. Chaque point se touche (60 sur la planche,
 * 48 dp au moins à l'écran) : `onPoint` ouvre sa vignette (lot du guidage). Pictogrammes dessinés, aucun émoji.
 */

/** La hauteur de la frise sur la planche (en-tête et piste). */
val HAUTEUR_FRISE = 118.dp

@Composable
internal fun FriseRoute(vue: VueFrise, modifier: Modifier = Modifier, choisi: String? = null, onPoint: (PointFrise) -> Unit = {}) {
    Carte(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Couleurs.texte, fontWeight = FontWeight.Medium)) { append("devant vous") }
                    if (vue.enTete.isNotEmpty()) withStyle(SpanStyle(color = Couleurs.pale)) { append(" · " + vue.enTete) }
                },
                Modifier.weight(1f), maxLines = 1, style = TextStyle(fontSize = 14.sp, fontFamily = Barlow),
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Texte("touchez un point", 13, Couleurs.sourd, lignes = 1, modifier = Modifier.padding(start = 10.dp))
        }
        Piste(vue, choisi, onPoint, Modifier.fillMaxWidth().weight(1f))
    }
}

/** Le centre de la route, depuis le haut de la piste. */
private val AXE = 30.dp
private val DISQUE = 32.dp

@Composable
private fun Piste(vue: VueFrise, choisi: String?, onPoint: (PointFrise) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val largeur = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val y = AXE.toPx()
            val e = 8.dp.toPx()
            fun px(part: Double) = (part * w).toFloat()
            val debut = px(Frise.ICI)
            val bout = px(Frise.BOUT)
            drawRoundRect(Couleurs.cyan, Offset(debut, y - e / 2), Size(bout - debut, e), CornerRadius(e / 2))
            for (t in vue.troncons) {
                val x0 = px(t.de); val x1 = px(t.a)
                drawRect(FriseCouleurs.de(t.teinte), Offset(x0, y - e / 2), Size((x1 - x0).coerceAtLeast(2f), e))
            }
            // Les bandes de météo, sous la route : pointillé (pluie), plein, ou deux teintes (verglas).
            val yb = y + e / 2 + 5.dp.toPx()
            val hb = 5.dp.toPx()
            for (b in vue.bandes) {
                val x0 = px(b.de); val x1 = px(b.de + b.largeur)
                val k = FriseCouleurs.de(b.meteo.teinte)
                when (b.meteo.motif) {
                    MotifBande.Plein -> drawRect(k, Offset(x0, yb), Size(x1 - x0, hb))
                    MotifBande.Pointille, MotifBande.Alterne -> {
                        val pas = 9.dp.toPx(); val trait = 5.dp.toPx()
                        val alterne = b.meteo.motif == MotifBande.Alterne
                        var x = x0; var i = 0
                        // Pointillé : un trait, un vide ; alterné : un trait de chaque teinte, sans vide.
                        while (x < x1) {
                            drawRect(if (alterne && i % 2 == 1) Couleurs.texte else k, Offset(x, yb), Size(minOf(trait, x1 - x), hb))
                            x += if (alterne) trait else pas
                            i++
                        }
                    }
                }
            }
        }
        // « vous », fixe à gauche.
        Box(Modifier.offset(x = largeur * Frise.ICI.toFloat() - 12.dp, y = AXE - 12.dp).size(24.dp).clip(CircleShape).background(Couleurs.texte).padding(2.dp).clip(CircleShape).background(Couleurs.fond).padding(3.dp).clip(CircleShape).background(Couleurs.texte))
        Texte("vous", 13, Couleurs.pale, lignes = 1, modifier = Modifier.offset(x = largeur * Frise.ICI.toFloat() - 12.dp, y = AXE + 18.dp))
        for (p in vue.points) Point(p, largeur, p.id == choisi, onPoint)
    }
}

@Composable
private fun Point(p: PointFrise, largeur: Dp, choisi: Boolean, onPoint: (PointFrise) -> Unit) {
    val x = largeur * p.x.toFloat()
    val k = FriseCouleurs.de(p.teinte)
    // La cible tactile (60 sur la planche) centrée sur le disque de 32.
    Box(
        Modifier.offset(x = x - CIBLE / 2, y = AXE - CIBLE / 2).size(CIBLE).alpha(if (p.passe) 0.4f else 1f)
            .cible(FriseCouleurs.nom(p)) { onPoint(p) },
        contentAlignment = Alignment.Center,
    ) {
        if (p.bat) Box(Modifier.size(DISQUE + 12.dp).clip(CircleShape).background(k.copy(alpha = 0.3f)))
        if (choisi) Box(Modifier.size(DISQUE + 8.dp).clip(CircleShape).border(2.5.dp, Couleurs.texte, CircleShape))
        Box(Modifier.size(DISQUE).clip(CircleShape).background(k), contentAlignment = Alignment.Center) {
            val trace = FriseCouleurs.trace(p)
            if (trace != null) Pictogramme(trace, Couleurs.fond, 19)
            else Text(p.symbole, maxLines = 1, style = TextStyle(color = Couleurs.fond, fontSize = 16.sp, fontFamily = Barlow, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
        }
    }
    if (p.etiquette.isNotEmpty() && !p.muette) {
        val l = 76.dp
        Text(
            p.etiquette, Modifier.offset(x = if (p.auBout) x - l + 16.dp else x - l / 2, y = AXE + 18.dp).width(l), maxLines = 1,
            style = TextStyle(color = if (p.sorte == SorteFrise.Station) Couleurs.vert else k, fontSize = 14.sp, fontFamily = Barlow, textAlign = if (p.auBout) TextAlign.End else TextAlign.Center),
        )
    }
}

/** Les teintes de la frise dans la palette d'Igor, les noms dits par TalkBack, les pictogrammes. */
object FriseCouleurs {
    fun de(t: TeinteFrise): Color = when (t) {
        TeinteFrise.Route -> Couleurs.cyan
        TeinteFrise.Radar, TeinteFrise.Vent -> Couleurs.ambre
        TeinteFrise.Station -> Couleurs.vert
        TeinteFrise.Bouchon -> Couleurs.rouge
        TeinteFrise.Ralenti, TeinteFrise.TronconRalenti -> Color(0xFFF08C1A)
        TeinteFrise.Peage, TeinteFrise.Orage, TeinteFrise.Etape -> Couleurs.violet
        TeinteFrise.Pluie -> Couleurs.bleu
        TeinteFrise.Neige, TeinteFrise.Arrivee -> Couleurs.texte
        TeinteFrise.Verglas -> Color(0xFF7FE0FF)
        TeinteFrise.Brouillard, TeinteFrise.Suite -> Couleurs.pale
    }

    /** « radar, dans 3 min », « station 1,689 €, vers 18:05 ». */
    fun nom(p: PointFrise): String {
        val quoi = when (p.sorte) {
            SorteFrise.Radar -> "radar"
            SorteFrise.Station -> "station" + if (p.etiquette.isNotEmpty()) " " + p.etiquette else ""
            SorteFrise.Bouchon -> "bouchon"
            SorteFrise.Peage -> "péage"
            SorteFrise.Meteo -> p.source?.nom?.lowercase() ?: "météo"
            SorteFrise.Etape -> "étape"
            SorteFrise.Arrivee -> "arrivée"
            SorteFrise.Suite -> "la suite du trajet"
        }
        return listOf(quoi, p.quand).filter { it.isNotEmpty() }.joinToString(", ")
    }

    /** Le tracé du pictogramme (24 × 24) ; null : le symbole de la frise, écrit (neige, brouillard, orage, vent, suite). */
    fun trace(p: PointFrise): String? = when (p.sorte) {
        SorteFrise.Radar -> Traces.RADAR
        SorteFrise.Station -> Icone.Plein.trace
        SorteFrise.Bouchon -> Traces.ALERTE
        SorteFrise.Peage -> Traces.PEAGE
        SorteFrise.Meteo -> if (p.source?.sorte == null || MeteoRoute.de(p.source?.sorte) == MeteoRoute.Pluie) Traces.PLUIE else null
        SorteFrise.Etape -> Traces.ETAPE
        SorteFrise.Arrivee -> Traces.ARRIVEE
        SorteFrise.Suite -> null
    }
}

/** Les pictogrammes de la route (tracés 24 × 24 du croquis 68). */
object Traces {
    val POMPE = Icone.Plein.trace
    const val MONTER = "M7.41,18.41L6,17L12,11L18,17L16.59,18.41L12,13.83L7.41,18.41M7.41,12.41L6,11L12,5L18,11L16.59,12.41L12,7.83L7.41,12.41Z"
    const val DESCENDRE = "M16.59,5.59L18,7L12,13L6,7L7.41,5.59L12,10.17L16.59,5.59M16.59,11.59L18,13L12,19L6,13L7.41,11.59L12,16.17L16.59,11.59Z"
    const val RADAR = "M6.03 12.03L8.03 15.5L5.5 18.68L2 12.62L6.03 12.03M17 18V15.29C17.88 14.9 18.5 14.03 18.5 13C18.5 12.43 18.3 11.9 17.97 11.5L19.94 10.35C20.95 9.76 21.3 8.47 20.71 7.46L19.33 5.06C18.74 4.05 17.45 3.7 16.44 4.28L8.31 9C7.36 9.53 7.03 10.75 7.58 11.71L9.08 14.31C9.63 15.26 10.86 15.59 11.81 15.04L13.69 13.96C13.94 14.55 14.41 15.03 15 15.29V18C15 19.1 15.9 20 17 20H22V18H17Z"
    const val ALERTE = "M13 14H11V9H13M13 18H11V16H13M1 21H23L12 2L1 21Z"
    const val PEAGE = "M20,9H8.22C7.11,7.77 5.21,7.68 4,8.8C3.36,9.36 3,10.16 3,11V20A1,1 0 0,0 2,21V22H10V21A1,1 0 0,0 9,20V13H20A2,2 0 0,0 22,11A2,2 0 0,0 20,9M6,12.5A1.5,1.5 0 0,1 4.5,11A1.5,1.5 0 0,1 6,9.5A1.5,1.5 0 0,1 7.5,11A1.5,1.5 0 0,1 6,12.5M10.5,12L9,10H10.5L12,12H10.5M14.5,12L13,10H14.5L16,12H14.5M18.5,12L17,10H18.5L20,12H18.5Z"
    const val PLUIE = "M9,12C9.53,12.14 9.85,12.69 9.71,13.22L8.41,18.05C8.27,18.59 7.72,18.9 7.19,18.76C6.65,18.62 6.34,18.07 6.5,17.54L7.78,12.71C7.92,12.17 8.47,11.86 9,12M13,12C13.53,12.14 13.85,12.69 13.71,13.22L11.64,20.95C11.5,21.5 10.95,21.8 10.41,21.66C9.88,21.5 9.56,20.97 9.7,20.43L11.78,12.71C11.92,12.17 12.47,11.86 13,12M17,12C17.53,12.14 17.85,12.69 17.71,13.22L16.41,18.05C16.27,18.59 15.72,18.9 15.19,18.76C14.65,18.62 14.34,18.07 14.5,17.54L15.78,12.71C15.92,12.17 16.47,11.86 17,12M17,10V9A5,5 0 0,0 12,4C9.5,4 7.45,5.82 7.06,8.19C6.73,8.07 6.37,8 6,8A3,3 0 0,0 3,11C3,12.11 3.6,13.08 4.5,13.6V13.59C5,13.87 5.14,14.5 4.87,14.96C4.59,15.43 4,15.6 3.5,15.32V15.33C2,14.47 1,12.85 1,11A5,5 0 0,1 6,6C7,3.65 9.3,2 12,2C15.43,2 18.24,4.66 18.5,8.03L19,8A4,4 0 0,1 23,12C23,13.5 22.2,14.77 21,15.46V15.46C20.5,15.73 19.91,15.57 19.63,15.09C19.36,14.61 19.5,14 20,13.72V13.73C20.6,13.39 21,12.74 21,12A2,2 0 0,0 19,10H17Z"
    const val ETAPE = "M6,3A1,1 0 0,1 7,4V4.88C8.06,4.44 9.5,4 11,4C14,4 14,6 16,6C19,6 20,4 20,4V12C20,12 19,14 16,14C13,14 13,12 11,12C8,12 7,14 7,14V21H5V4A1,1 0 0,1 6,3Z"
    const val ARRIVEE = "M14.4,6H20V16H13L12.6,14H7V21H5V4H14L14.4,6M14,14H16V12H18V10H16V8H14V10L13,8V6H11V8H9V6H7V8H9V10H7V12H9V10H11V12H13V10L14,12V14M11,10V8H13V10H11M14,10H16V12H14V10Z"
}

/** Un pictogramme d'un tracé 24 × 24 (comme [work.igor.voiture.ecrans.Picto], pour les tracés propres à la route). */
@Composable
internal fun Pictogramme(trace: String, couleur: Color, taille: Int, modifier: Modifier = Modifier) {
    val chemin = remember(trace) { PathParser().parsePathString(trace).toPath() }
    Canvas(modifier.size(taille.dp)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) { drawPath(chemin, couleur) }
    }
}
