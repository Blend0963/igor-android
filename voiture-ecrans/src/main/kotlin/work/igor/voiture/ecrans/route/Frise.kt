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
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import work.igor.commun.guidage.GenreManoeuvre.ARRIVEE
import work.igor.commun.guidage.frise.EtiquetteFrise
import work.igor.commun.guidage.frise.Frise
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.commun.guidage.frise.SorteEtiquette
import work.igor.commun.guidage.frise.TeinteFrise
import work.igor.commun.guidage.frise.VueFrise
import work.igor.frise.*
import work.igor.frise.FriseCouleurs
import work.igor.frise.IconesFrise
import work.igor.frise.badge
import work.igor.theme.Lettres
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.Cap
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.PictoDeTrace
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.dessineTrait
import work.igor.voiture.ecrans.gorge
import work.igor.voiture.ecrans.lettres
import work.igor.voiture.ecrans.touche

/*
 * La frise « devant vous » (croquis 79, variante A, dans la matière du croquis 201), sous le milieu :
 * les 30 prochains km, « vous » (la voiture) à gauche, la route dans les couleurs du trajet (croquis 106), les ralentis et les bouchons sur leur
 * longueur, la météo en voile doux autour de la route (fondu aux deux bouts : sa limite est une estimation), et les
 * groupes de points : pastilles pleines cerclées de sombre (3 dp), une icône dessinée par sorte, le nombre de la sorte
 * la plus importante et une petite pastille pour la deuxième. Dessous, la rangée de la météo (sa pastille carrée, son
 * nom, sa longueur) et des prix. Les places viennent toutes de [Frise.vue] (parts de la piste) ; ici on les pose.
 * Chaque groupe et chaque étiquette se touchent (60 sur la planche, 48 dp au moins à l'écran), le plus proche
 * au-dessus : `onPoint` reçoit l'id (vignette du point, ou liste du groupe). « ? » dans l'en-tête : la légende.
 */

private fun enHex(c: Color) = "#%02x%02x%02x".format((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
private fun couleur(h: String) = Color(0xFF000000 or h.removePrefix("#").toLong(16))

/** Les places de la frise (croquis 201), en points de la planche. */
object PlaceFrise {
    val HAUTEUR = 112.dp
    /** Le rayon d'une pastille, celui de la petite pastille de la deuxième sorte et sa place (à droite et en bas). */
    const val RAYON = 22.0
    const val RAYON_SECOND = 12.0
    const val SECOND_DX = 18.0
    const val SECOND_DY = 14.0
    /**
     * Deux points plus proches que cela se regroupent : la moitié d'une pastille, plus ce qui dépasse à droite de la
     * précédente (sa petite pastille), plus 2 d'air. Aucune pastille n'en touche une autre.
     */
    const val GROUPE_DP = RAYON + SECOND_DX + RAYON_SECOND + 2
    internal const val MARGE = 20.0
    /** La gorge commence à 4 du contenu ; « vous » à 2 % de la gorge, l'arrivée à 97 %. */
    private const val RETRAIT = 4.0
    /** Les colonnes et les bords autour du milieu de l'écran. */
    private const val AUTOUR = 40.0 + 612.0

    internal fun gorge(contenu: Double) = contenu - 2 * RETRAIT
    internal fun debut(contenu: Double) = RETRAIT + 0.02 * gorge(contenu)
    internal fun bout(contenu: Double) = RETRAIT + 0.97 * gorge(contenu)
    /** La longueur de la piste : les parts de [Frise] vont de ICI (vous) à BOUT (l'arrivée). */
    internal fun piste(contenu: Double) = (bout(contenu) - debut(contenu)) / (Frise.BOUT - Frise.ICI)
    /** La place d'une part de la piste, depuis la gauche du contenu. */
    internal fun x(contenu: Double, part: Double) = debut(contenu) + (part - Frise.ICI) * piste(contenu)

    /** La piste de l'écran large de [largeurPx] : c'est elle que le pilote donne au regroupement. */
    fun pisteDp(largeurPx: Int): Double = piste((if (largeurPx >= 1200) 1280.0 else 1190.0) - AUTOUR - 2 * MARGE)
}

@Composable
internal fun FriseRoute(vue: VueFrise, modifier: Modifier = Modifier, choisi: String? = null, legendeOuverte: Boolean = false, versEtape: Boolean = true, onPoint: (String) -> Unit = {}) {
    var legende by remember { mutableStateOf(legendeOuverte) }
    if (legende && !legendeOuverte) LaunchedEffect(Unit) { delay(LEGENDE_MS); legende = false }
    Column(modifier.height(PlaceFrise.HAUTEUR).bosse().padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Cap(if (legende) "Légende" else "Devant vous")
            // La distance en clair, le reste en gris ; l'heure d'arrivée est déjà dans la colonne de gauche.
            val t = phraseMeteoArrivee(vue.enTete.replace(ARRIVEE_EN_TETE, ""))
            Text(
                buildAnnotatedString {
                    append(t.substringBefore(" · "))
                    if (" · " in t) withStyle(SpanStyle(color = Tons.gris)) { append(" · " + t.substringAfter(" · ")) }
                },
                Modifier.weight(1f).padding(start = 14.dp, end = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = lettres(16f).copy(textAlign = TextAlign.End),
            )
            Box(
                Modifier.size(22.dp).clip(CircleShape).background(if (legende) Tons.texte else Color(0x14FFFFFF))
                    .touche(if (legende) "Fermer la légende" else "Légende des icônes") { legende = !legende },
                contentAlignment = Alignment.Center,
            ) { Mot("?", 14f, if (legende) Color(0xFF202020) else Tons.gris, FontWeight.Medium) }
        }
        if (legende) Legende(Modifier.fillMaxWidth().weight(1f).clickable(interactionSource = null, indication = null, onClickLabel = "Fermer la légende", role = Role.Button) { legende = false })
        else Piste(vue, choisi, couleurTronconRoute(versEtape), couleursTuile(versEtape, false), onPoint, Modifier.fillMaxWidth().weight(1f))
    }
}

/** La légende fermée d'elle-même au bout de 10 s. */
private const val LEGENDE_MS = 10_000L
/** « 9 °C averses » ou « averses à l'arrivée · 9 °C » se lit « averses à l'arrivée, 9° », comme au croquis ; autre chose reste tel quel. */
internal fun phraseMeteoArrivee(t: String): String =
    t.replace(Regex("""(-?\d+)[ \u00A0\u202F]?°C ([^·\d]+)$""")) { "${it.groupValues[2].trim()} à l'arrivée, ${it.groupValues[1]}°" }
        .replace(Regex("""à l'arrivée · (-?\d+)[ \u00A0\u202F]?°C$"""), "à l'arrivée, $1°")
private val ARRIVEE_EN_TETE = Regex("""arrivée \d+:\d+ · |( · )?arrivée \d+:\d+$""")

/** Le centre de la route et celui de la rangée du dessous, depuis le bas de l'en-tête. */
private val AXE = 33.dp
private val RANGEE = 66.dp

@Composable
private fun Piste(vue: VueFrise, choisi: String?, trait: Color, moi: Brush, onPoint: (String) -> Unit, modifier: Modifier) {
    val mesure = rememberTextMeasurer()
    val auto = Trait.Auto
    BoxWithConstraints(modifier) {
        val contenu = maxWidth.value.toDouble()
        val piste = PlaceFrise.piste(contenu)
        fun place(part: Double) = PlaceFrise.x(contenu, part).toFloat().dp
        // La gorge : un vrai creux ; la route y court.
        Box(Modifier.offset(y = AXE - 13.dp).padding(horizontal = 4.dp).fillMaxWidth().height(26.dp).gorge(13.dp))
        Canvas(Modifier.fillMaxSize()) {
            val y = AXE.toPx()
            val e = 8.dp.toPx()
            fun px(part: Double) = place(part).toPx()
            val debut = px(Frise.ICI)
            val bout = px(Frise.BOUT)
            // La route : violette tant qu'une étape reste, turquoise sinon, comme la flèche de la colonne ; les ralentis et
            // les bouchons se peignent par-dessus, aux bouts ronds.
            drawRoundRect(trait, Offset(debut, y - e / 2), Size(bout - debut, e), CornerRadius(e / 2))
            for (t in vue.troncons) {
                val x0 = px(t.de); val x1 = px(t.a)
                drawRoundRect(couleurJeton(t.teinte), Offset(x0, y - e / 2), Size((x1 - x0).coerceAtLeast(e), e), CornerRadius(e / 2))
            }
            // La météo : une capsule nette de 16 de haut posée sur le tronçon, le trait passe dedans ; aucun fondu.
            for (b in vue.bandes) {
                val x0 = px(b.de); val x1 = maxOf(px(b.de + b.largeur), x0 + 16.dp.toPx())
                val k = couleurJeton(b.meteo.teinte)
                val h = 16.dp.toPx(); val f = 1.dp.toPx()
                drawRoundRect(k.copy(alpha = 0.30f), Offset(x0, y - h / 2), Size(x1 - x0, h), CornerRadius(h / 2))
                drawRoundRect(k.copy(alpha = 0.55f), Offset(x0 + f / 2, y - h / 2 + f / 2), Size(x1 - x0 - f, h - f), CornerRadius(h / 2), style = Stroke(f))
            }
            // « vous » : la voiture sur un rond de la couleur du trajet, cerclé de blanc.
            val ici = Offset(debut, y)
            val rm = 16.dp.toPx()
            translate(ici.x - rm, y - rm) { inset(0f, 0f, size.width - 2 * rm, size.height - 2 * rm) { drawCircle(moi, rm); drawCircle(Color.White, rm - 1.dp.toPx(), style = Stroke(2.dp.toPx())) } }
            val tm = 21.dp.toPx()
            translate(ici.x - tm / 2, y - tm / 2) { dessineTrait(auto, Color.White, Offset.Zero, tm) }

            val r = PlaceFrise.RAYON.dp.toPx()
            // Les groupes, du plus loin au plus proche ; la petite pastille de la deuxième sorte, posée au bord de la première.
            for (g in vue.groupes.asReversed()) {
                val c = Offset(px(g.x), y)
                val a = if (g.passe) 0.4f else 1f
                if (g.id == choisi) drawCircle(Couleurs.texte, r + 3.dp.toPx(), c, style = Stroke(2.5.dp.toPx()))
                // Proche (un radar à moins de 1,5 km…) : le contour s'épaissit, sans halo.
                jeton(g.principal, c, r, (if (g.bat) 3.5f else 2f).dp.toPx(), a)
                if (g.compte > 1) badge(mesure, g.compte, c + Offset(r * 0.74f, -r * 0.74f), 10.dp.toPx(), 13f, Barlow)
                val s = g.second ?: continue
                val c2 = c + Offset(PlaceFrise.SECOND_DX.dp.toPx(), PlaceFrise.SECOND_DY.dp.toPx())
                jeton(s, c2, PlaceFrise.RAYON_SECOND.dp.toPx(), 1.5.dp.toPx(), a)
                if (g.compteSecond > 1) badge(mesure, g.compteSecond, c2 + Offset(5.dp.toPx(), 5.dp.toPx()), 7.dp.toPx(), 10f, Barlow)
            }
        }
        // Les étiquettes d'abord (les groupes, posés ensuite, gardent le dessus là où les cibles se croisent).
        for (e in vue.etiquettes) Etiquette(e, place(e.de), (e.largeur * piste).toFloat().dp, onPoint)
        for (g in vue.groupes.asReversed()) {
            Box(Modifier.offset(x = place(g.x) - COTE_POINT / 2, y = AXE - COTE_POINT / 2).size(COTE_POINT).clip(CircleShape).touche(FriseCouleurs.nom(g)) { onPoint(g.id) })
        }
    }
}

private val COTE_POINT = 52.dp

/** Une étiquette de la rangée du dessous : la météo (pictogramme, nom et longueur), ou un prix. */
@Composable
private fun Etiquette(e: EtiquetteFrise, x: Dp, l: Dp, onPoint: (String) -> Unit) {
    Box(Modifier.offset(x = x, y = RANGEE - 9.dp).height(18.dp).touche(e.texte) { onPoint(e.id) }, contentAlignment = Alignment.CenterStart) {
        when (e.sorte) {
            SorteEtiquette.Meteo -> Row(verticalAlignment = Alignment.CenterVertically) {
                val icone = e.icone ?: IconeFrise.Pluie
                val kk = couleurJeton(icone.teinte)
                Canvas(Modifier.size(15.dp)) { dessinJeton(icone, kk, Color.Transparent, Offset.Zero, size.minDimension, 1.9f) }
                Mot(e.texte, 13f, kk, modifier = Modifier.padding(start = 5.dp))
            }
            SorteEtiquette.Prix, SorteEtiquette.Distance -> Text(e.texte, Modifier.width(l), maxLines = 1, softWrap = false,
                style = TextStyle(color = Tons.gris, fontSize = 12.5.sp, fontFamily = Lettres.rubik, textAlign = TextAlign.Center))
        }
    }
}

/** La légende (« ? ») : les icônes et leur nom, sur quatre rangées. */
@Composable
private fun Legende(modifier: Modifier) {
    Column(modifier.padding(bottom = 4.dp), Arrangement.SpaceEvenly) {
        for (rangee in IconeFrise.LEGENDE.chunked(5)) Row(Modifier.fillMaxWidth()) {
            for (i in rangee) Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(17.dp)) { jeton(i, center, 8.dp.toPx(), 1.5.dp.toPx(), 1f, ombre = false) }
                Mot(i.nom, 12.5f, modifier = Modifier.padding(start = 5.dp))
            }
            repeat(5 - rangee.size) { Box(Modifier.weight(1f)) }
        }
    }
}

/** Le fond d'un jeton au trait et l'encre d'un jeton plein (« .c-li i » du croquis 175). */
private val FOND_JETON = Color(0xFF303030)
private val HAUT_JETON = Color(0xFF3D3D3D)
private val BAS_JETON = Color(0xFF292929)
private val ENCRE_JETON = Color(0xFF141516)
private val GRIS_JETON = Color(0xFF8D877E)

/** La couleur d'état d'une teinte de la frise, dans la palette du thème (la sarcelle pour l'arrivée, le violet pour l'étape). */
internal fun couleurJeton(t: TeinteFrise): Color = when (t) {
    TeinteFrise.Radar, TeinteFrise.Vent, TeinteFrise.Ralenti, TeinteFrise.TronconRalenti -> Couleurs.ambre
    TeinteFrise.Station, TeinteFrise.Aire -> Couleurs.vert
    TeinteFrise.Bouchon, TeinteFrise.Alerte -> Couleurs.rouge
    TeinteFrise.Pluie, TeinteFrise.Verglas, TeinteFrise.Peage -> Couleurs.bleu
    TeinteFrise.Etape, TeinteFrise.Orage -> Couleurs.violet
    TeinteFrise.Route -> Couleurs.cyan
    TeinteFrise.Arrivee -> Couleurs.texte
    TeinteFrise.Neige -> Couleurs.texte
    TeinteFrise.Brouillard, TeinteFrise.Suite -> GRIS_JETON
}

/** Les dessins au trait des jetons : ceux du croquis 201 ; une sorte qu'il ne montre pas garde son dessin de la frise. */
private val TRAITS_JETON = mapOf(
    IconeFrise.Radar to Trait.Radar, IconeFrise.Station to Trait.Pompe, IconeFrise.Bouchon to Trait.Alerte, IconeFrise.Ralenti to Trait.Alerte,
    IconeFrise.Peage to Trait.Peage, IconeFrise.Etape to Trait.Etape, IconeFrise.Arrivee to Trait.Drap,
    IconeFrise.Accident to Trait.Accident, IconeFrise.Danger to Trait.Alerte, IconeFrise.Panne to Trait.Panne, IconeFrise.Ferme to Trait.Ferme, IconeFrise.Voie to Trait.Ferme,
    IconeFrise.Travaux to Trait.Travaux, IconeFrise.Aire to Trait.Parking, IconeFrise.Pluie to Trait.Pluie,
)

/** Le pictogramme d'un jeton dans un carré de [taille] px posé en [coin] : au trait ([epais] sur 24) quand le croquis le donne, sinon le dessin de la frise. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.dessinJeton(i: IconeFrise, k: Color, fond: Color, coin: Offset, taille: Float, epais: Float) {
    val trait = TRAITS_JETON[i]
    if (trait == null) { with(IconesFrise) { dessine(i, k, fond, coin, taille) }; return }
    dessineTrait(trait, k, coin, taille, epais)
}

/** Un jeton de la frise (« .pt » du croquis 201) : le relief, l'anneau de [anneau] et le pictogramme de la couleur de l'état, 22 dans un jeton de 44. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.jeton(i: IconeFrise, centre: Offset, rayon: Float, anneau: Float, alpha: Float, ombre: Boolean = true, dessin: Trait? = null) {
    val k = couleurJeton(i.teinte)
    if (ombre) drawCircle(Brush.radialGradient(0.72f to Color(0x88000000), 1f to Color.Transparent, center = centre + Offset(rayon * 0.1f, rayon * 0.16f), radius = rayon * 1.24f), rayon * 1.24f, centre + Offset(rayon * 0.1f, rayon * 0.16f), alpha)
    drawCircle(Brush.linearGradient(listOf(HAUT_JETON, BAS_JETON), centre - Offset(rayon * 0.7f, rayon * 0.7f), centre + Offset(rayon * 0.7f, rayon * 0.7f)), rayon, centre)
    drawCircle(k, rayon - anneau / 2, centre, alpha = alpha, style = Stroke(anneau))
    val t = rayon
    val coin = Offset(centre.x - t / 2, centre.y - t / 2)
    if (dessin != null) dessineTrait(dessin, k.copy(alpha = alpha), coin, t, 1.8f)
    else dessinJeton(i, (if (k == GRIS_JETON) Couleurs.texte else k).copy(alpha = alpha), FOND_JETON, coin, t, 1.8f)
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
