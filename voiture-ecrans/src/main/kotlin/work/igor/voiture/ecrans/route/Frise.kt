package work.igor.voiture.ecrans.route

import work.igor.voiture.ecrans.relief
import work.igor.frise.*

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
import androidx.compose.ui.graphics.drawscope.translate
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
import work.igor.theme.Lettres
import work.igor.theme.Teintes
import work.igor.theme.verre
import work.igor.voiture.ecrans.RAYON_CARTE
import work.igor.voiture.ecrans.styleEtiquette
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import work.igor.voiture.ecrans.Barlow
import androidx.compose.ui.layout.layout
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Carte
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.commun.guidage.frise.EtiquetteFrise
import work.igor.commun.guidage.frise.Frise
import work.igor.commun.guidage.frise.GroupeFrise
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.commun.guidage.frise.SorteEtiquette
import work.igor.commun.guidage.frise.SorteFrise
import work.igor.commun.guidage.frise.TeinteFrise
import work.igor.commun.guidage.frise.VueFrise
import work.igor.commun.explorer.guidage.CouleursTrajet
import work.igor.frise.IconesFrise.pastille
import work.igor.frise.PastilleFrise
import work.igor.frise.badge
import work.igor.frise.teinteIgor

/*
 * La frise « devant vous » (croquis 68, écran 2 ; croquis 79, variante A), sous le milieu ET la colonne de droite :
 * les 30 prochains km, « vous » (un rond blanc cerclé) à gauche, la route dans les couleurs du trajet (croquis 106), les ralentis et les bouchons sur leur
 * longueur, la météo en voile doux autour de la route (fondu aux deux bouts : sa limite est une estimation), et les
 * groupes de points : pastilles pleines cerclées de sombre (3 dp), une icône dessinée par sorte, le nombre de la sorte
 * la plus importante et une petite pastille pour la deuxième. Dessous, la rangée de la météo (sa pastille carrée, son
 * nom, sa longueur) et des prix. Les places viennent toutes de [Frise.vue] (parts de la piste) ; ici on les pose.
 * Chaque groupe et chaque étiquette se touchent (60 sur la planche, 48 dp au moins à l'écran), le plus proche
 * au-dessus : `onPoint` reçoit l'id (vignette du point, ou liste du groupe). « ? » dans l'en-tête : la légende.
 */

private fun enHex(c: Color) = "#%02x%02x%02x".format((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
private fun couleur(h: String) = Color(0xFF000000 or h.removePrefix("#").toLong(16))

/** La hauteur de la frise sur la planche (en-tête et piste). */
val HAUTEUR_FRISE = 106.dp

@Composable
internal fun FriseRoute(vue: VueFrise, modifier: Modifier = Modifier, choisi: String? = null, legendeOuverte: Boolean = false, versEtape: Boolean = true, onPoint: (String) -> Unit = {}) {
    var legende by remember { mutableStateOf(legendeOuverte) }
    if (legende && !legendeOuverte) LaunchedEffect(Unit) { delay(LEGENDE_MS); legende = false }
    Box(modifier) {
        // « ? » : sa cible (60 sur la planche) sous la carte, en haut à droite ; la carte ne prend pas les touchers.
        Box(Modifier.align(Alignment.TopEnd).size(CIBLE).cible(if (legende) "Fermer la légende" else "Légende des icônes") { legende = !legende })
        // « .c-fr » du croquis 172 : du verre, 11 en haut, 16 sur les côtés, 10 en bas ; l'en-tête fait 22 de haut.
        Column(Modifier.fillMaxSize().relief(RAYON_CARTE).padding(start = 17.dp, end = 17.dp, top = 12.dp, bottom = 11.dp)) {
            Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("DEVANT VOUS", maxLines = 1, softWrap = false, style = styleEtiquette(Couleurs.texte))
                Text(
                    work.igor.voiture.ecrans.habilleMesuresFrise(vue.enTete),
                    Modifier.weight(1f).padding(start = 7.dp), maxLines = 1, style = TextStyle(color = Couleurs.pale, fontSize = 13.5.sp, fontFamily = Barlow, letterSpacing = 0.135.sp), overflow = TextOverflow.Ellipsis,
                )
                Text(if (legende) "légende" else "touchez un point", Modifier.padding(start = 10.dp), maxLines = 1, softWrap = false, style = TextStyle(color = Couleurs.pale, fontSize = 13.5.sp, fontFamily = Barlow, letterSpacing = 0.135.sp))
                Box(
                    Modifier.padding(start = 6.dp).size(22.dp).clip(CircleShape).background(if (legende) Couleurs.texte else Color.Transparent).border(1.dp, Teintes.lisere, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Texte("?", 12, if (legende) Couleurs.fond else Couleurs.pale, FontWeight.Medium, lignes = 1) }
            }
            if (legende) Legende(Modifier.fillMaxWidth().weight(1f).clickable(onClickLabel = "Fermer la légende", role = Role.Button) { legende = false })
            else Piste(vue, choisi, couleurTronconRoute(versEtape), onPoint, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/** La légende fermée d'elle-même au bout de 10 s. */
private const val LEGENDE_MS = 10_000L

/** Le centre de la route et celui de la rangée du dessous, depuis le haut de la piste. */
private val AXE = 26.dp
private val RANGEE = 52.dp
private val RETRAIT_ROUTE = 15.dp

@Composable
private fun Piste(vue: VueFrise, choisi: String?, trait: Color, onPoint: (String) -> Unit, modifier: Modifier) {
    val mesure = rememberTextMeasurer()
    // « .c-li » : la route va de 15 à 15 des bords du contenu, « vous » et l'arrivée posés sur ses deux bouts. Les parts
    // de [Frise] (ICI et BOUT) gardent leur sens : c'est la piste qui déborde un peu de chaque côté pour les y amener.
    BoxWithConstraints(modifier.layout { m, c ->
        val l = ((c.maxWidth - 2 * RETRAIT_ROUTE.roundToPx()) / (Frise.BOUT - Frise.ICI)).toInt()
        val p = m.measure(c.copy(minWidth = l, maxWidth = l))
        layout(c.maxWidth, p.height) { p.place(RETRAIT_ROUTE.roundToPx() - (Frise.ICI * l).toInt(), 0) }
    }) {
        val largeur = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val y = AXE.toPx()
            val e = 6.dp.toPx()
            fun px(part: Double) = (part * w).toFloat()
            val debut = px(Frise.ICI)
            val bout = px(Frise.BOUT)
            // « .c-li » du croquis 175 : la route est un trait de 6, violet tant qu'une étape reste, sarcelle sinon
            // (croquis 182, comme la flèche de la colonne) ; les ralentis et
            // bouchons se peignent par-dessus, aux bouts ronds.
            drawRoundRect(trait, Offset(debut, y - e / 2), Size(bout - debut, e), CornerRadius(e / 2))
            for (t in vue.troncons) {
                val x0 = px(t.de); val x1 = px(t.a)
                drawRoundRect(couleurJeton(t.teinte), Offset(x0, y - e / 2), Size((x1 - x0).coerceAtLeast(e), e), CornerRadius(e / 2))
            }
            // La météo (« s.p ») : une capsule nette de 16 de haut posée sur le tronçon, le trait passe dedans ; aucun fondu.
            for (b in vue.bandes) {
                val x0 = px(b.de); val x1 = maxOf(px(b.de + b.largeur), x0 + 16.dp.toPx())
                val k = couleurJeton(b.meteo.teinte)
                val h = 16.dp.toPx(); val f = 1.dp.toPx()
                drawRoundRect(k.copy(alpha = 0.30f), Offset(x0, y - h / 2), Size(x1 - x0, h), CornerRadius(h / 2))
                drawRoundRect(k.copy(alpha = 0.55f), Offset(x0 + f / 2, y - h / 2 + f / 2), Size(x1 - x0 - f, h - f), CornerRadius(h / 2), style = Stroke(f))
            }
            // « vous » : un rond blanc cerclé, sans mot.
            val ici = Offset(debut, y)
            drawCircle(Couleurs.texte, 10.dp.toPx(), ici); drawCircle(Color(0xFF141516), 5.dp.toPx(), ici)

            val r = Frise.RAYON_DP.dp.toPx()
            // Les petites pastilles de la deuxième sorte d'abord (derrière tout), puis les groupes du plus loin au plus proche.
            for (g in vue.groupes.asReversed()) {
                val s = g.second ?: continue
                val c = Offset(px(g.x) + Frise.SECOND_DX_DP.dp.toPx(), y + Frise.SECOND_DY_DP.dp.toPx())
                jeton(s, c, Frise.RAYON_SECOND_DP.dp.toPx(), 1.5.dp.toPx(), if (g.passe) 0.4f else 1f)
                if (g.compteSecond > 1) badge(mesure, g.compteSecond, c + Offset(7.dp.toPx(), 6.dp.toPx()), 6.5.dp.toPx(), 9.5f, Barlow)
            }
            for (g in vue.groupes.asReversed()) {
                val c = Offset(px(g.x), y)
                val a = if (g.passe) 0.4f else 1f
                if (g.id == choisi) drawCircle(Couleurs.texte, r + 4.5.dp.toPx(), c, style = Stroke(2.5.dp.toPx()))
                // Proche (un radar à moins de 1,5 km…) : le contour s'épaissit, sans halo.
                jeton(g.principal, c, r, (if (g.bat) 3.5f else 2f).dp.toPx(), a)
                if (g.compte > 1) badge(mesure, g.compte, c + Offset(r * 0.78f, -r * 0.78f), 8.5.dp.toPx(), 12f, Barlow)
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
                // « .c-so span.pl » : le pictogramme au trait (15) et le mot, dans la couleur du phénomène.
                val icone = e.icone ?: IconeFrise.Pluie
                val kk = couleurJeton(icone.teinte)
                Canvas(Modifier.size(15.dp)) { dessinJeton(icone, kk, Color.Transparent, Offset.Zero, size.minDimension, 1.9f) }
                Text(e.texte, Modifier.padding(start = 5.dp), maxLines = 1, softWrap = false,
                    style = TextStyle(color = kk, fontSize = 12.5.sp, fontFamily = Barlow))
            }
            SorteEtiquette.Prix -> Text(e.texte, Modifier.width(l), maxLines = 1, softWrap = false,
                style = TextStyle(color = Couleurs.pale, fontSize = 12.5.sp, fontFamily = Lettres.rubik, textAlign = TextAlign.Center))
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
                    Canvas(Modifier.size(24.dp)) { jeton(i, center, 11.dp.toPx(), 1.5.dp.toPx(), 1f) }
                    Texte(i.nom, 14, Couleurs.texte, lignes = 1, modifier = Modifier.padding(start = 6.dp))
                }
                repeat(7 - rangee.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** Le fond d'un jeton au trait et l'encre d'un jeton plein (« .c-li i » du croquis 175). */
private val FOND_JETON = Color(0xFF252525)
private val ENCRE_JETON = Color(0xFF141516)
private val GRIS_JETON = Color(0xFF8D877E)

/** La couleur d'état d'une teinte de la frise, dans la palette du thème (la sarcelle pour l'arrivée, le violet pour l'étape). */
private fun couleurJeton(t: TeinteFrise): Color = when (t) {
    TeinteFrise.Radar, TeinteFrise.Vent, TeinteFrise.Ralenti, TeinteFrise.TronconRalenti -> Couleurs.ambre
    TeinteFrise.Station -> Couleurs.vert
    TeinteFrise.Bouchon -> Couleurs.rouge
    TeinteFrise.Pluie, TeinteFrise.Verglas -> Couleurs.bleu
    TeinteFrise.Etape, TeinteFrise.Orage -> Couleurs.violet
    TeinteFrise.Arrivee, TeinteFrise.Route -> Couleurs.cyan
    TeinteFrise.Neige -> Couleurs.texte
    TeinteFrise.Peage, TeinteFrise.Brouillard, TeinteFrise.Suite -> GRIS_JETON
}

/** Les dessins au trait des jetons (croquis 172, planche C : « c-radar », « c-pompe », « c-voiture », « c-euro », « c-drapeau », « c-damier », « pluie »). */
private val TRAITS_JETON: Map<IconeFrise, androidx.compose.ui.graphics.Path> by lazy {
    val voiture = "M5 17v-4l1.5-4h11L19 13v4M5 17h14M6.5 17v2M17.5 17v2M8 13.5h.01M16 13.5h.01"
    mapOf(
        IconeFrise.Radar to "M5 8h8a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2zM15 11l5-2.5v8L15 14",
        IconeFrise.Station to "M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M3.5 20h12M7.5 8h4v3h-4zM14 11h1.5a1.5 1.5 0 0 1 1.5 1.5V16a1.5 1.5 0 0 0 3 0V8.5L18 6",
        IconeFrise.Bouchon to voiture, IconeFrise.Ralenti to voiture,
        IconeFrise.Peage to "M17 7a6 6 0 1 0 0 10M5 10.5h8M5 13.5h8",
        IconeFrise.Etape to "M6 21V4M6 5h11l-2.5 4 2.5 4H6",
        IconeFrise.Arrivee to "M6 21V4M6 5h12v8H6M12 5v8M6 9h12",
        IconeFrise.Pluie to "M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8zM8.5 18.5l-1 2.5M12.5 18.5l-1 2.5M16.5 18.5l-1 2.5",
    ).mapValues { androidx.compose.ui.graphics.vector.PathParser().parsePathString(it.value).toPath() }
}

/** Le pictogramme d'un jeton dans un carré de [taille] px posé en [coin] : au trait ([epais] sur 24) quand le croquis le donne, sinon le dessin de la frise. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.dessinJeton(i: IconeFrise, k: Color, fond: Color, coin: Offset, taille: Float, epais: Float) {
    val trait = TRAITS_JETON[i]
    if (trait == null) { with(IconesFrise) { dessine(i, k, fond, coin, taille) }; return }
    translate(coin.x, coin.y) {
        scale(taille / 24f, pivot = Offset.Zero) { drawPath(trait, k, style = Stroke(epais, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
    }
}

/**
 * Un jeton de la frise (« .c-li i » du croquis 175) : au trait (fond sombre, anneau de [anneau] et pictogramme de la couleur
 * de l'état ; le péage en gris, son « € » clair) ; seuls le bouchon (rouge, pictogramme blanc) et l'arrivée (sarcelle,
 * pictogramme sombre) sont pleins. Le pictogramme fait 17 dans un jeton de 30.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.jeton(i: IconeFrise, centre: Offset, rayon: Float, anneau: Float, alpha: Float) {
    val k = couleurJeton(i.teinte)
    val plein = i == IconeFrise.Bouchon || i == IconeFrise.Arrivee
    drawCircle(FOND_JETON, rayon, centre)
    if (plein) drawCircle(k, rayon, centre, alpha = alpha)
    else drawCircle(k, rayon - anneau / 2, centre, alpha = alpha, style = Stroke(anneau))
    val encre = when {
        i == IconeFrise.Bouchon -> Color.White
        plein -> ENCRE_JETON
        k == GRIS_JETON -> Couleurs.texte
        else -> k
    }
    val t = rayon * 17f / 15f
    dessinJeton(i, encre.copy(alpha = alpha), if (plein) k else FOND_JETON, Offset(centre.x - t / 2, centre.y - t / 2), t, 2.1f)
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
    work.igor.voiture.ecrans.PictoDeTrace(trace, couleur, taille.dp, modifier)
}
