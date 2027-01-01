package work.igor.explorer.ecrans.ui

import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.explorer.guidage.CouleursTrajet
import work.igor.commun.explorer.guidage.Repere
import work.igor.commun.guidage.frise.Frise
import work.igor.commun.guidage.frise.SorteFrise
import work.igor.commun.guidage.frise.VueFrise
import work.igor.commun.guidage.frise.VueVignette
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.frise.FriseCouleurs
import work.igor.frise.HabillageFrise
import work.igor.frise.IconesFrise.dessine
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.commun.guidage.frise.TeinteFrise
import androidx.compose.ui.graphics.drawscope.DrawScope
import work.igor.theme.Teintes
import work.igor.frise.LARGEUR_VIGNETTE
import work.igor.frise.Vignette
import work.igor.frise.badge
import work.igor.frise.cibleFrise

/*
 * La barre du trajet en voiture et ses vignettes (demande 18, croquis 93). Les pastilles, les groupes et les vignettes
 * sont ceux de la frise de l'autoradio (`frise-ecrans`, modèle dans `commun`), sur tout le trajet restant. Toucher une
 * pastille ouvre sa vignette au-dessus de la barre, la pointe sur elle ; la carte ne bouge pas. À pied et à vélo, et sur
 * le socle avec l'autoradio (EcranDeporte.kt), rien ne change. Le ferry et la ZFE gardent leur ancienne marque, sans vignette.
 */

/** Explorer dans la frise partagée : Barlow, cibles de 48 dp, une barre simple qui se vide. */
internal val HABILLAGE_EXPLORER = HabillageFrise(Barlow, 48.dp, null) { part, k, m ->
    Box(m.clip(RoundedCornerShape(2.dp)).background(Couleurs.trait)) {
        Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(k))
    }
}

/** La hauteur de la barre (une cible de 48 dp), le rayon d'une pastille, la marge de la piste (le centre des marques des bouts). */
private val HAUT = 48.dp
private val RAYON = 15.dp
private val MARGE = 15.dp
/** La largeur de la vignette sur un écran large (Fold déplié). */
private val LARGEUR_LARGE = 280.dp

/**
 * Où est la barre dans l'écran du guidage, tirée de sa mise en page (EcranGuidage.kt), sans mesure : la frise et la
 * vignette sont justes dès la première image. [gauche] et [largeur] : la barre ; [centreBas] : son milieu depuis le bas.
 */
data class GeometrieBarre(val gauche: Dp, val largeur: Dp, val centreBas: Dp) {
    /** La piste (entre les centres des marques des deux bouts), sur laquelle les points proches se regroupent. */
    val piste: Dp get() = largeur - MARGE * 2
}

/** La frise du trajet à l'instant, la vignette ouverte, et l'instant (relu toutes les 100 ms tant qu'une vignette est ouverte). */
class FriseTrajet(val frise: VueFrise, val vue: VueVignette?, val maintenant: Long)

@Composable
fun rememberFriseTrajet(etat: ExplorerEtat, geo: GeometrieBarre): FriseTrajet? {
    val vt = etat.guidage.vignettes
    val trajet by vt.trajet.collectAsState()
    val version by vt.version.collectAsState()
    val kmh by etat.guidage.vitesseKmh.collectAsState()
    val panneau by etat.panneaux.ouvert.collectAsState()
    // Un panneau ouvert par-dessus : la vignette se ferme.
    LaunchedEffect(panneau) { if (panneau != null) vt.ferme() }
    val ouverte = remember(version) { vt.ouverte() != null }
    val maintenant by produceState(vt.horloge(), ouverte) { while (true) { value = vt.horloge(); delay(if (ouverte) 100 else 1000) } }
    if (trajet == null || geo.piste <= 0.dp) return null
    val frise = remember(trajet, maintenant, geo.piste, kmh) { vt.frise(maintenant, kmh?.toDouble(), geo.piste.value.toDouble()) } ?: return null
    return FriseTrajet(frise, vt.vue(frise, kmh?.toDouble(), maintenant), maintenant)
}

/** Un toucher sur une pastille (ou une ligne d'un groupe) : sa vignette, et les prix d'une station. */
@Composable
fun touchePoint(etat: ExplorerEtat, f: FriseTrajet?): (String) -> Unit {
    val scope = rememberCoroutineScope()
    val vt = etat.guidage.vignettes
    return { id -> vt.touche(id, f?.frise)?.let { d -> scope.launch { vt.demandePrix(d) } } }
}

/**
 * La barre : « vous » à gauche, la route dans les couleurs du trajet (croquis 106 : [debut], la couleur du tronçon,
 * jusqu'à l'étape, puis turquoise, les ralentis et les bouchons sur leur longueur), les pastilles (groupes, météo)
 * jusqu'à l'arrivée ; chacune se touche.
 */
@Composable
fun BarreTrajetVoiture(f: FriseTrajet?, reperes: List<Repere>, onPoint: (String) -> Unit, modifier: Modifier = Modifier, debut: Color = Couleurs.trajetArrivee,
    /** Croquis 200 : un filet plus clair, les pastilles cerclées de leur couleur entière. */
    franche: Boolean = false,
) {
    val filet = if (franche) "#77736b" else FILET_FRISE
    val t = LocalTeinte.current
    val mesure = rememberTextMeasurer()
    val arrivee = Couleurs.trajetArrivee
    val vueFrise = f?.frise
    val arrets = remember(vueFrise, debut, arrivee, filet) {
        // Croquis 172 (« f-fr ») : un filet neutre ; seuls les ralentis et les bouchons le colorent, sur leur longueur.
        (if (vueFrise != null) CouleursTrajet.frise(vueFrise, filet, filet, avecTrafic = true)
        else listOf(0.0 to filet, 1.0 to filet)).map { (x, c) -> x.toFloat() to couleurFrise(c) }
    }
    BoxWithConstraints(modifier.height(HAUT)) {
        val l = maxWidth
        fun px(x: Double): Dp = MARGE + (l - MARGE * 2) * ((x - Frise.ICI) / (Frise.BOUT - Frise.ICI)).toFloat().coerceIn(0f, 1f)
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height / 2
            val x0 = MARGE.toPx(); val x1 = size.width - MARGE.toPx()
            drawLine(Brush.horizontalGradient(*arrets.toTypedArray(), startX = x0, endX = x1), Offset(x0, y), Offset(x1, y), 2.dp.toPx())
        }
        // Le ferry et la ZFE : pas de point dans la frise, leur ancienne marque reste (sans vignette).
        for (r in reperes) if (r.sorte == "ferry" || r.sorte == "zfe") {
            val (p, c) = pictoRepere(r.sorte)
            Marque(p, c, Modifier.align(Alignment.CenterStart).offset(x = MARGE + (l - MARGE * 2) * r.part.toFloat().coerceIn(0f, 1f) - 15.dp))
        }
        Marque("car", Couleurs.texte, Modifier.align(Alignment.CenterStart), plein = true)
        val v = f?.frise ?: return@BoxWithConstraints
        val choisi = f.vue?.id
        val meteos = v.points.filter { it.sorte == SorteFrise.Meteo && !it.passe }
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height / 2
            val r = RAYON.toPx()
            // La météo (carrés arrondis) derrière, puis les petites pastilles de la deuxième sorte, puis les groupes du plus loin au plus proche.
            for (p in meteos.asReversed()) {
                val c = Offset(px(p.x).toPx(), y)
                if (p.id == choisi) drawCircle(t.texte, r + 4.5.dp.toPx(), c, style = Stroke(2.5.dp.toPx()))
                pastilleAuTrait(p.icone, c, r, franche = franche)
            }
            for (g in v.groupes.asReversed()) {
                val s = g.second ?: continue
                val c = Offset(px(g.x).toPx() + 12.dp.toPx(), y + 10.dp.toPx())
                pastilleAuTrait(s, c, 8.dp.toPx(), if (g.passe) 0.4f else 1f, franche = franche)
            }
            for (g in v.groupes.asReversed()) {
                val c = Offset(px(g.x).toPx(), y)
                if (g.id == choisi) drawCircle(t.texte, r + 4.5.dp.toPx(), c, style = Stroke(2.5.dp.toPx()))
                pastilleAuTrait(g.principal, c, r, if (g.passe) 0.4f else 1f, bat = g.bat, franche = franche)
                if (g.compte > 1) badge(mesure, g.compte, c + Offset(r * 0.78f, -r * 0.78f), 8.dp.toPx(), 11.5f, Barlow)
            }
        }
        for (p in meteos) Box(Modifier.offset(x = px(p.x) - 24.dp).size(48.dp).cibleFrise(HABILLAGE_EXPLORER, p.source?.nom ?: "météo") { onPoint(p.id) })
        for (g in v.groupes.asReversed()) Box(Modifier.offset(x = px(g.x) - 24.dp).size(48.dp).cibleFrise(HABILLAGE_EXPLORER, FriseCouleurs.nom(g)) { onPoint(g.id) })
    }
}

/**
 * Une pastille de la frise au trait (croquis 172, « f-fr i ») : sombre, cerclée de 1,5 dp et dessinée de sa couleur.
 * La couleur dit l'état : l'ambre prévient (radar, ralenti, vent), le rouge alerte (bouchon), le bleu pour la pluie et
 * le verglas, l'ivoire pour l'étape et l'arrivée ; le reste (station, péage…) est neutre. [bat] : un cercle plus épais.
 */
private fun DrawScope.pastilleAuTrait(i: IconeFrise, centre: Offset, rayon: Float, alpha: Float = 1f, bat: Boolean = false, franche: Boolean = false) {
    val (k, cercle) = when (i.teinte) {
        TeinteFrise.Radar, TeinteFrise.Vent, TeinteFrise.Ralenti, TeinteFrise.TronconRalenti -> Teintes.ambre to Teintes.ambre.copy(alpha = .6f)
        TeinteFrise.Alerte, TeinteFrise.Bouchon -> Teintes.rougeClair to Teintes.rouge.copy(alpha = .7f)
        TeinteFrise.Pluie, TeinteFrise.Verglas, TeinteFrise.Orage, TeinteFrise.Peage -> Teintes.bleu to Teintes.bleu.copy(alpha = .6f)
        TeinteFrise.Aire -> Teintes.vert to Teintes.vert.copy(alpha = .6f)
        TeinteFrise.Etape, TeinteFrise.Arrivee, TeinteFrise.Neige -> Teintes.texte to Teintes.texte.copy(alpha = .5f)
        else -> Teintes.pale to Color.White.copy(alpha = .2f)
    }
    val fond = work.igor.theme.Teintes.jeton
    val trait = (if (bat) 3f else 1.5f) * density
    drawCircle(fond, rayon, centre, alpha = alpha)
    drawCircle(if (franche && cercle.alpha > .3f) k else cercle, rayon - trait / 2, centre, alpha = alpha, style = Stroke(trait))
    // Le dessin au trait du croquis 172 quand il existe (16 dp dans 30) ; sinon celui de la frise.
    val trace = TRACES_FRISE[i]
    if (trace == null) {
        val t = rayon * 1.1f
        dessine(i, k.copy(alpha = alpha), fond.copy(alpha = alpha), Offset(centre.x - t / 2, centre.y - t / 2), t)
    } else {
        val t = rayon * 16f / 15f
        translate(centre.x - t / 2, centre.y - t / 2) {
            scale(t / 24f, pivot = Offset.Zero) {
                drawPath(trace.first, k, alpha = alpha, style = Stroke(PictosTrait.LARGEUR, cap = StrokeCap.Round, join = StrokeJoin.Round))
                trace.second?.let { drawPath(it, k, alpha = alpha) }
            }
        }
    }
}

/** Le même dessin au trait, seul, dans une ligne (croquis 200, « SUR LE TRAJET ») ; sans dessin au trait, celui de la frise. */
@Composable
internal fun IconeAuTrait(i: IconeFrise, taille: Dp) {
    val k = when (i.teinte) {
        TeinteFrise.Radar, TeinteFrise.Vent, TeinteFrise.Ralenti, TeinteFrise.TronconRalenti -> Teintes.ambre
        TeinteFrise.Alerte, TeinteFrise.Bouchon -> Teintes.rougeClair
        TeinteFrise.Aire -> Teintes.vert
        TeinteFrise.Pluie, TeinteFrise.Verglas, TeinteFrise.Orage, TeinteFrise.Peage -> Teintes.bleu
        else -> Teintes.texte
    }
    val trace = TRACES_FRISE[i] ?: return work.igor.frise.IconeDessinee(i, k, taille)
    Canvas(Modifier.size(taille)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            drawPath(trace.first, k, style = Stroke(PictosTrait.LARGEUR, cap = StrokeCap.Round, join = StrokeJoin.Round))
            trace.second?.let { drawPath(it, k) }
        }
    }
}

/** Les icônes de la frise qui ont leur dessin au trait (PictosTrait), lues une fois. */
private val TRACES_FRISE: Map<IconeFrise, Pair<Path, Path?>> by lazy {
    mapOf(
        IconeFrise.Radar to "cctv", IconeFrise.Bouchon to "alert-outline", IconeFrise.Ralenti to "alert-outline", IconeFrise.Peage to "boom-gate",
        IconeFrise.Station to "gas-station", IconeFrise.Etape to "flag-variant", IconeFrise.Arrivee to "flag-checkered", IconeFrise.Pluie to "weather-pouring",
    ).mapNotNull { (i, nom) ->
        PictosTrait.TRACES[nom]?.let { t ->
            i to (PathParser().parsePathString(t.trait.ifEmpty { "M0 0" }).toPath() to t.plein.takeIf { it.isNotEmpty() }?.let { PathParser().parsePathString(it).toPath() })
        }
    }.toMap()
}

/**
 * La vignette ouverte, au-dessus de sa pastille : poussée contre les bords (12 dp), la pointe sur la pastille. Posée
 * dans l'écran du guidage tout entier (la feuille du bas la couperait). [large] : le Fold déplié (280 dp).
 */
@Composable
fun VignetteDuTrajet(etat: ExplorerEtat, f: FriseTrajet, geo: GeometrieBarre, large: Boolean, onPoint: (String) -> Unit) {
    val vue = f.vue ?: return
    val x = f.frise.place(vue.id) ?: return
    val vt = etat.guidage.vignettes
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val largeur = if (large) LARGEUR_LARGE else LARGEUR_VIGNETTE
        val pointe = geo.gauche + MARGE + geo.piste * ((x - Frise.ICI) / (Frise.BOUT - Frise.ICI)).toFloat().coerceIn(0f, 1f)
        val gauche = (pointe - largeur / 2).coerceIn(12.dp, (maxWidth - largeur - 12.dp).coerceAtLeast(12.dp))
        val fleche = ((pointe - gauche) / largeur).coerceIn(0.08f, 0.92f)
        // Le bas de la pointe juste au-dessus de la pastille.
        val bas = maxHeight - geo.centreBas - RAYON - 3.dp
        val etape = vt.etape(f.frise, vue.id)
        val d = LocalDensity.current
        Vignette(
            vue, HABILLAGE_EXPLORER, flecheX = fleche, largeur = largeur,
            modifier = with(d) { Modifier.offsetPx(gauche.toPx(), bas.toPx()) },
            onToucher = vt::garde, onAjouterEtape = etape?.let { e -> { vt.ajouteEtape(etat, e) } }, onLigne = onPoint,
        )
    }
}

/** Pose le coin haut-gauche en x et le BAS en [bas] (px du parent). */
private fun Modifier.offsetPx(x: Float, bas: Float): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
    layout(c.maxWidth, c.maxHeight) { p.place(x.toInt(), (bas - p.height).toInt()) }
}
