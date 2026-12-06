package work.igor.voiture.ecrans.route

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Carte
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.guidage.EtiquetteFrise
import work.igor.voiture.guidage.Frise
import work.igor.voiture.guidage.GroupeFrise
import work.igor.voiture.guidage.IconeFrise
import work.igor.voiture.guidage.SorteEtiquette
import work.igor.voiture.guidage.SorteFrise
import work.igor.voiture.guidage.TeinteFrise
import work.igor.voiture.guidage.VueFrise
import work.igor.voiture.ecrans.route.IconesFrise.pastille

/*
 * La frise « devant vous » (croquis 68, écran 2 ; croquis 79, variante A), sous le milieu ET la colonne de droite :
 * les 30 prochains km, « vous » (un rond blanc cerclé) à gauche, la route cyan, les ralentis et les bouchons sur leur
 * longueur, la météo en voile doux autour de la route (fondu aux deux bouts : sa limite est une estimation), et les
 * groupes de points : pastilles pleines cerclées de sombre (3 dp), une icône dessinée par sorte, le nombre de la sorte
 * la plus importante et une petite pastille pour la deuxième. Dessous, la rangée de la météo (sa pastille carrée, son
 * nom, sa longueur) et des prix. Les places viennent toutes de [Frise.vue] (parts de la piste) ; ici on les pose.
 * Chaque groupe et chaque étiquette se touchent (60 sur la planche, 48 dp au moins à l'écran), le plus proche
 * au-dessus : `onPoint` reçoit l'id (vignette du point, ou liste du groupe). « ? » dans l'en-tête : la légende.
 */

/** La hauteur de la frise sur la planche (en-tête et piste). */
val HAUTEUR_FRISE = 118.dp

@Composable
internal fun FriseRoute(vue: VueFrise, modifier: Modifier = Modifier, choisi: String? = null, legendeOuverte: Boolean = false, onPoint: (String) -> Unit = {}) {
    var legende by remember { mutableStateOf(legendeOuverte) }
    if (legende && !legendeOuverte) LaunchedEffect(Unit) { delay(LEGENDE_MS); legende = false }
    Box(modifier) {
        // « ? » : sa cible (60 sur la planche) sous la carte, en haut à droite ; la carte ne prend pas les touchers.
        Box(Modifier.align(Alignment.TopEnd).size(CIBLE).cible(if (legende) "Fermer la légende" else "Légende des icônes") { legende = !legende })
        Carte(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Couleurs.texte, fontWeight = FontWeight.Medium)) { append("devant vous") }
                        if (vue.enTete.isNotEmpty()) withStyle(SpanStyle(color = Couleurs.pale)) { append(" · " + vue.enTete) }
                    },
                    Modifier.weight(1f), maxLines = 1, style = TextStyle(fontSize = 14.sp, fontFamily = Barlow), overflow = TextOverflow.Ellipsis,
                )
                Texte(if (legende) "légende" else "touchez un point", 13, Couleurs.sourd, lignes = 1, modifier = Modifier.padding(start = 10.dp))
                Box(
                    Modifier.padding(start = 8.dp).size(20.dp).clip(CircleShape).background(if (legende) Couleurs.texte else Couleurs.trait),
                    contentAlignment = Alignment.Center,
                ) { Texte("?", 13, if (legende) Couleurs.fond else Couleurs.pale, FontWeight.Medium, lignes = 1) }
            }
            if (legende) Legende(Modifier.fillMaxWidth().weight(1f).clickable(onClickLabel = "Fermer la légende", role = Role.Button) { legende = false })
            else Piste(vue, choisi, onPoint, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/** La légende fermée d'elle-même au bout de 10 s. */
private const val LEGENDE_MS = 10_000L

/** Le centre de la route et celui de la rangée du dessous, depuis le haut de la piste. */
private val AXE = 27.dp
private val RANGEE = 58.dp

@Composable
private fun Piste(vue: VueFrise, choisi: String?, onPoint: (String) -> Unit, modifier: Modifier) {
    val mesure = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val largeur = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val y = AXE.toPx()
            val e = 7.dp.toPx()
            fun px(part: Double) = (part * w).toFloat()
            // La météo : un voile doux (24 %) autour de la route, fondu aux deux bouts, sous elle.
            for (b in vue.bandes) {
                val x0 = px(b.de) - 6.dp.toPx(); val x1 = px(b.de + b.largeur) + 6.dp.toPx()
                val k = teinteIgor(b.meteo.teinte)
                val f = minOf(0.18f, 14.dp.toPx() / (x1 - x0).coerceAtLeast(1f))
                val h = 22.dp.toPx()
                drawRoundRect(
                    Brush.horizontalGradient(0f to k.copy(alpha = 0f), f to k.copy(alpha = 0.24f), (1 - f) to k.copy(alpha = 0.24f), 1f to k.copy(alpha = 0f), startX = x0, endX = x1),
                    Offset(x0, y - h / 2), Size(x1 - x0, h), CornerRadius(h / 2),
                )
            }
            val debut = px(Frise.ICI)
            val bout = px(Frise.BOUT)
            drawRoundRect(Couleurs.cyan, Offset(debut, y - e / 2), Size(bout - debut, e), CornerRadius(e / 2))
            for (t in vue.troncons) {
                val x0 = px(t.de); val x1 = px(t.a)
                drawRect(teinteIgor(t.teinte), Offset(x0, y - e / 2), Size((x1 - x0).coerceAtLeast(2f), e))
            }
            // « vous » : un rond blanc cerclé, sans mot.
            val ici = Offset(debut, y)
            drawCircle(Couleurs.fond, 11.5.dp.toPx(), ici); drawCircle(Couleurs.texte, 8.5.dp.toPx(), ici); drawCircle(Couleurs.fond, 4.5.dp.toPx(), ici)

            val r = Frise.RAYON_DP.dp.toPx()
            val contour = 3.dp.toPx()
            // Les petites pastilles de la deuxième sorte d'abord (derrière tout), puis les groupes du plus loin au plus proche.
            for (g in vue.groupes.asReversed()) {
                val s = g.second ?: continue
                val c = Offset(px(g.x) + Frise.SECOND_DX_DP.dp.toPx(), y + Frise.SECOND_DY_DP.dp.toPx())
                pastille(s, c, Frise.RAYON_SECOND_DP.dp.toPx(), 2.5.dp.toPx(), if (g.passe) 0.4f else 1f)
                if (g.compteSecond > 1) badge(mesure, g.compteSecond, c + Offset(7.dp.toPx(), 6.dp.toPx()), 6.5.dp.toPx(), 9.5f)
            }
            for (g in vue.groupes.asReversed()) {
                val c = Offset(px(g.x), y)
                val a = if (g.passe) 0.4f else 1f
                if (g.id == choisi) drawCircle(Couleurs.texte, r + 4.5.dp.toPx(), c, style = Stroke(2.5.dp.toPx()))
                // Proche (un radar à moins de 1,5 km…) : le contour s'épaissit, sans halo.
                pastille(g.principal, c, r, if (g.bat) 4.5.dp.toPx() else contour, a)
                if (g.compte > 1) badge(mesure, g.compte, c + Offset(r * 0.78f, -r * 0.78f), 8.5.dp.toPx(), 12f)
            }
        }
        // Les étiquettes d'abord (les groupes, posés ensuite, gardent le dessus là où les cibles se croisent).
        for (e in vue.etiquettes) Etiquette(e, largeur.value, onPoint)
        for (g in vue.groupes.asReversed()) {
            val x = largeur * g.x.toFloat()
            Box(Modifier.offset(x = x - CIBLE / 2, y = AXE - CIBLE / 2).size(CIBLE).cible(FriseCouleurs.nom(g)) { onPoint(g.id) })
        }
    }
}

/** Le nombre d'un groupe : un petit rond clair cerclé de sombre. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.badge(mesure: androidx.compose.ui.text.TextMeasurer, n: Int, c: Offset, r: Float, taille: Float) {
    drawCircle(Couleurs.fond, r + 1.25.dp.toPx(), c)
    drawCircle(Couleurs.texte, r - 1.dp.toPx(), c)
    val t = mesure.measure(if (n > 9) "9+" else "$n", TextStyle(color = Couleurs.fond, fontSize = taille.sp, fontFamily = Barlow, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
    drawText(t, topLeft = Offset(c.x - t.size.width / 2f, c.y - t.size.height / 2f))
}

/** Une étiquette de la rangée du dessous : la météo (pastille carrée, nom et longueur), ou un prix. */
@Composable
private fun Etiquette(e: EtiquetteFrise, largeurDp: Float, onPoint: (String) -> Unit) {
    val x = (e.de * largeurDp).toFloat().dp
    val l = (e.largeur * largeurDp).toFloat().dp
    val k = teinteIgor(e.teinte)
    Box(
        Modifier.offset(x = x, y = RANGEE - CIBLE / 2).width(maxOf(l, CIBLE)).cible(e.texte) { onPoint(e.id) },
        contentAlignment = Alignment.CenterStart,
    ) {
        when (e.sorte) {
            SorteEtiquette.Meteo -> Row(verticalAlignment = Alignment.CenterVertically) {
                PastilleFrise(e.icone ?: IconeFrise.Pluie, Frise.PASTILLE_METEO_DP.dp)
                Text(e.texte, Modifier.padding(start = 5.dp), maxLines = 1, softWrap = false,
                    style = TextStyle(color = k, fontSize = Frise.TAILLE_ETIQUETTE.sp, fontFamily = Barlow, fontWeight = FontWeight.Medium))
            }
            SorteEtiquette.Prix -> Text(e.texte, Modifier.width(l), maxLines = 1, softWrap = false,
                style = TextStyle(color = k, fontSize = 13.sp, fontFamily = Barlow, textAlign = TextAlign.Center))
        }
    }
}

/** La légende (« ? ») : les treize icônes et leur nom, sur deux rangées. */
@Composable
private fun Legende(modifier: Modifier) {
    val l = IconeFrise.LEGENDE
    Column(modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (rangee in listOf(l.take(7), l.drop(7))) {
            Row(Modifier.fillMaxWidth()) {
                for (i in rangee) Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    PastilleFrise(i, 24.dp)
                    Texte(i.nom, 14, Couleurs.texte, lignes = 1, modifier = Modifier.padding(start = 6.dp))
                }
                repeat(7 - rangee.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** Les teintes de la frise dans la palette d'Igor, et les noms dits par TalkBack. */
object FriseCouleurs {
    fun de(t: TeinteFrise): Color = teinteIgor(t)

    /** « radar, dans 3 min », « station 1,689 €, vers 18:05 », « 3 radars, 1 station, dans 2 min ». */
    fun nom(g: GroupeFrise): String {
        val p = g.points.first()
        val quoi = if (!g.seul) g.libelle else when (p.sorte) {
            SorteFrise.Station -> "station" + if (p.etiquette.isNotEmpty()) " " + p.etiquette else ""
            SorteFrise.Meteo -> p.source?.nom?.lowercase() ?: "météo"
            SorteFrise.Suite -> "la suite du trajet"
            else -> p.icone.nom
        }
        return listOf(quoi, p.quand).filter { it.isNotEmpty() }.joinToString(", ")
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
