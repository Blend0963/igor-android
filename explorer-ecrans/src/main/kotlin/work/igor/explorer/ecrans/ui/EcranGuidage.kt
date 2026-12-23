package work.igor.explorer.ecrans.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.ColumnScope
import work.igor.fleches.Manoeuvre
import work.igor.theme.melange
import work.igor.theme.verre
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.VoiesTroncon
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.explorer.guidage.Manoeuvres
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.ProchainDepart
import work.igor.commun.explorer.guidage.Repere
import work.igor.commun.explorer.guidage.Restant
import work.igor.explorer.ecrans.etat.ConversionGuidage
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.commun.guidage.CodeVoies
import work.igor.fleches.BarreDeVoies
import work.igor.theme.Lettres
import work.igor.theme.Teintes
import work.igor.fleches.ManoeuvreAnimee
import work.igor.fleches.EnchaineManoeuvres
import work.igor.fleches.PAS_AUTORADIO_MS
import work.igor.fleches.DistanceQuiDecompte
import work.igor.commun.explorer.guidage.DistanceVive
import work.igor.fleches.couleurDe
import work.igor.commun.explorer.guidage.CouleursTrajet
import work.igor.explorer.ecrans.etat.Panneau

/*
 * Le guidage à l'écran (croquis 59, image 2 ; l'autoradio, image 12) : le virage en grand en haut, la limitation et
 * la vitesse à gauche, en bas l'heure d'arrivée, la durée, la distance, la voix, Arrêter et la barre du trajet.
 * Et, hors guidage : l'en-tête des itinéraires (image 6) et la pastille « Partir à l'heure ».
 */

/** Tout le guidage par-dessus la carte ; [large] : l'autoradio (le virage à gauche, l'arrivée à droite). */
@Composable
fun EcranGuidage(etat: ExplorerEtat, large: Boolean, haut: Modifier, bas: Modifier, margeColonne: Dp = 12.dp, boutons: @Composable (Modifier) -> Unit) {
    // En transports (croquis 122, écran 5) : leur écran, sans bandeau voiture ni vitesse.
    val enTransports by etat.guidage.transports.collectAsState()
    val trajetTransports by etat.guidage.detailTransports.collectAsState()
    if (trajetTransports != null || enTransports != null) { EcranTransports(etat, enTransports, large, haut, bas, boutons); return }
    val g = etat.guidage
    val bandeau by g.bandeau.collectAsState()
    val vive by g.distance.collectAsState()
    val restant by g.restant.collectAsState()
    val message by g.message.collectAsState()
    val radar by g.radar.collectAsState()
    val parkings by g.parkings.collectAsState()
    val pause by g.pause.collectAsState()
    // Le zoom de jonction : la carte cadre dans ce que l'interface laisse voir (ZoneCarte.kt) ; les parkings se replient.
    val zoomJonction by etat.carte.zoomJonction.collectAsState()
    val o = etat.carte.obstacles
    // La barre du trajet en voiture et ses vignettes (croquis 93, BarreVignettes.kt) ; à pied et à vélo, l'ancienne barre.
    val trajet by g.vignettes.trajet.collectAsState()
    val reperes by g.reperes.collectAsState()
    // La couleur du tronçon (croquis 116) : violet tant qu'une étape reste, turquoise ensuite, en fondu au passage.
    val destination by etat.itineraires.destination.collectAsState()
    val chemin = couleurTroncon(destination?.etapes.orEmpty().isNotEmpty())
    val barreNav = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    // Où sont, dans la fenêtre (px), le haut de l'écran, celui de la carte des parkings et celui du bandeau du bas.
    var hautEcran by remember { mutableFloatStateOf(0f) }
    var hautParkings by remember { mutableFloatStateOf(Float.NaN) }
    var hautBas by remember { mutableFloatStateOf(Float.MAX_VALUE / 4) }
    BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight()) {
        // Où est la barre (les marges et les boutons ci-dessous) : la frise et la vignette s'y règlent dès la première image.
        val geo = if (large) GeometrieBarre(54.dp, maxWidth - 172.dp, 28.dp) else GeometrieBarre(18.dp, maxWidth - 36.dp, barreNav + 11.dp + 24.dp)
        val frise = rememberFriseTrajet(etat, geo)
        val onPoint = touchePoint(etat, frise)
        Column(haut.widthIn(max = if (large) 330.dp else 520.dp)) {
            // Dessiné après ses voisins (croquis 175, F5) : son ombre passe sur le panneau de la limitation, juste dessous.
            BandeauVirage(bandeau ?: Bandeau("timer-sand", "", "Calcul de l'itinéraire…", sorte = "attente"), Modifier.zIndex(1f).masqueLaCarte(o, "bandeau"), chemin, compact = large, vive = vive)
            Spacer(Modifier.height(if (large) 6.dp else 10.dp))
            // Les alertes (radar, message, pause, parkings), empilées ; la puce « 2D carrefour » se range à droite.
            val cartons: @Composable ColumnScope.() -> Unit = {
                // Croquis 86 : la carte posée à plat sur la jonction ; la toucher rend la 3D.
                PuceCarrefour(etat, Modifier.align(Alignment.End))
                radar?.let { r ->
                    val k = if (r.respecte) Couleurs.ambre else Couleurs.rouge
                    Carton(k, barre = r.barre.toFloat().coerceIn(0f, 1f)) {
                        Picto("cctv", k, 22.dp)
                        Spacer(Modifier.width(12.dp))
                        Texte(r.titre, Couleurs.texte, 16.5.sp, Modifier.weight(1f), FontWeight.Medium, lignes = 1)
                    }
                }
                message?.let { m ->
                    // Croquis 175 (« f-al », le péage) : son jeton au trait, ambre, et le liseré ambre ; un autre mot reste neutre.
                    val peage = m.startsWith("Péage")
                    Carton(if (peage) Couleurs.ambre else null) {
                        if (peage) { Picto("boom-gate", Couleurs.ambre, 22.dp); Spacer(Modifier.width(12.dp)) }
                        Texte(m, Couleurs.texte, if (peage) 16.5.sp else 15.sp, Modifier.weight(1f), FontWeight.Medium, lignes = if (peage) 1 else Int.MAX_VALUE)
                    }
                }
                pause?.let { p ->
                    Carton(Couleurs.ambre, onClick = g::fermePause) {
                        Picto("coffee", Couleurs.ambre, 22.dp); Spacer(Modifier.width(12.dp)); Texte(p, Couleurs.texte, 15.sp, Modifier.weight(1f), FontWeight.Medium)
                    }
                }
                // Montrés d'eux-mêmes près de l'arrivée : repliés pendant le zoom de jonction (ils masquaient le carrefour).
                if (parkings.isNotEmpty() && zoomJonction == null) Column(Modifier.fillMaxWidth().onGloballyPositioned { hautParkings = it.boundsInWindow().top }.verreCarte(RoundedCornerShape(22.dp)).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
                    Row(Modifier.padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Texte("SE GARER PRÈS DE L'ARRIVÉE", Couleurs.pale, 11.sp, Modifier.weight(1f), FontWeight.Medium, espacement = 1.98.sp, lignes = 1)
                        // La croix (17 dp sur le croquis) : sa zone de 48 dp déborde de la ligne sans l'agrandir, jusqu'au coin de la carte.
                        Box(Modifier.layout { m, _ ->
                            val p = m.measure(Constraints.fixed(48.dp.roundToPx(), 48.dp.roundToPx()))
                            layout(17.dp.roundToPx(), 17.dp.roundToPx()) { p.place(-15.dp.roundToPx(), -12.dp.roundToPx()) }
                        }.clickable(role = Role.Button, onClick = g::fermeParkings).semantics { contentDescription = "Fermer" }) {
                            Picto("close", Couleurs.pale, 17.dp, Modifier.padding(start = 15.dp, top = 12.dp))
                        }
                    }
                    parkings.forEachIndexed { i, (pk, d) ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.filetVerre))
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { etat.itineraires.versParking(i) },
                            verticalAlignment = Alignment.CenterVertically) {
                            Picto("parking", Couleurs.bleu, 24.dp)
                            Spacer(Modifier.width(13.dp))
                            Column {
                                Texte(pk.nom, Couleurs.texte, 15.sp, poids = FontWeight.Medium, lignes = 1)
                                Texte("${Manoeuvres.metres(d)} de l'arrivée · ${Math.round(d / 75.0).coerceAtLeast(1)} min à pied", Couleurs.pale, 12.5.sp, lignes = 1)
                            }
                        }
                    }
                }
            }
            // Sur l'autoradio, les alertes restent à droite du panneau (la hauteur manque).
            if (large) Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.masqueLaCarte(o, "vitesse")) { VitesseEtLimite(etat) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).masqueLaCarte(o, "cartons"), verticalArrangement = Arrangement.spacedBy(8.dp), content = cartons)
            } else {
                // Croquis 175, planche F (« f-sig ») : le panneau et la vitesse, puis, 4 dp dessous (bord à bord), les alertes sur toute
                // la largeur ; la puce « 2D carrefour » s'y range à droite, sous la vitesse.
                Box(Modifier.masqueLaCarte(o, "vitesse")) { VitesseEtLimite(etat) }
                // Les alertes s'arrêtent avant la colonne des boutons de la carte (Nord, 3D, position) : jamais dessous.
                Column(Modifier.padding(top = 4.dp, end = work.igor.explorer.ecrans.etat.PlaceAlertes.retrait(margeColonne.value.toDouble()).dp).fillMaxWidth().masqueLaCarte(o, "cartons"), verticalArrangement = Arrangement.spacedBy(8.dp), content = cartons)
            }
        }
        if (large) {
            Column(Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(end = 12.dp, top = 8.dp).width(250.dp).masqueLaCarte(o, "arrivee"), horizontalAlignment = Alignment.End) {
                Column(Modifier.fillMaxWidth().verreCarte(RoundedCornerShape(22.dp)).clickable(role = Role.Button) { etat.panneaux.ouvre(Panneau.GUIDAGE) }.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Arrivee(restant, enLigne = false)
                }
                boutons(Modifier.padding(top = 18.dp))
            }
            Row(bas.fillMaxWidth().height(56.dp).masqueLaCarte(o, "bas").verreCarte(RectangleShape, ombre = false).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Oeil(26.dp)
                Spacer(Modifier.width(14.dp))
                if (trajet != null) BarreTrajetVoiture(frise, reperes, onPoint, Modifier.width(geo.largeur), chemin) else BarreDuTrajet(reperes, Modifier.weight(1f), chemin)
                Spacer(Modifier.width(14.dp))
                BoutonsDuGuidage(etat, 40.dp)
            }
        } else {
            // Les boutons de la carte (croquis 175, planche F : « f-out ») : à 384 sur 892 de haut, à proportion ; à 470
            // quand les parkings sont montrés, et toujours sous leur croix, sans jamais passer sur le bandeau du bas.
            val montres = parkings.isNotEmpty() && zoomJonction == null
            boutons(Modifier.align(Alignment.TopEnd).onGloballyPositioned { hautEcran = it.boundsInWindow().top }.layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0))
                val plancher = (hautBas - hautEcran).roundToInt() - 8.dp.roundToPx() - p.height
                val y = (if (!montres || hautParkings.isNaN()) minOf(c.maxHeight * 384 / 892, plancher)
                else minOf(maxOf(c.maxHeight * 470 / 892, (hautParkings - hautEcran).roundToInt() + 36.dp.roundToPx()), plancher)).coerceAtLeast(0)
                layout(p.width, c.maxHeight) { p.place(0, y) }
            }.padding(end = 12.dp).masqueLaCarte(o, "boutons"))
            // Le bas (croquis 172, « f-bas ») : le verre, 28 dp de rayon en haut ; la frise à 16 dp sous les chiffres.
            val formeBas = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(bas.fillMaxWidth().onGloballyPositioned { hautBas = it.boundsInWindow().top }.masqueLaCarte(o, "bas").verreCarte(formeBas, ombre = false)
                .clickable(role = Role.Button) { etat.panneaux.ouvre(Panneau.GUIDAGE) }
                .windowInsetsPadding(WindowInsets.navigationBars).padding(start = 18.dp, end = 18.dp, top = 17.dp, bottom = 11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Arrivee(restant) }
                    BoutonsDuGuidage(etat, 52.dp)
                }
                if (trajet != null) {
                    Spacer(Modifier.height(7.dp))
                    BarreTrajetVoiture(frise, reperes, onPoint, Modifier.fillMaxWidth(), chemin)
                } else {
                    Spacer(Modifier.height(16.dp))
                    BarreDuTrajet(reperes, Modifier.fillMaxWidth(), chemin)
                    Spacer(Modifier.height(9.dp))
                }
            }
        }
        frise?.let { VignetteDuTrajet(etat, it, geo, large, onPoint) }
    }
}

/** « 18:42 arrivée », puis « 2 h 05 · 214 km » et les bouchons (croquis 172, « f-bas ») : les chiffres en Rubik. */
@Composable
private fun Arrivee(r: Restant?, enLigne: Boolean = true) {
    Row {
        // Croquis 175 (« f-bas .l1 ») : l'heure tient dans une ligne de 42 dp, la deuxième ligne 6 dp dessous ; l'autoradio garde les siennes.
        Chiffres(r?.let { Formats.heure(it.arriveeMs) } ?: "–", Couleurs.texte, 42.sp, Modifier.alignByBaseline().then(if (enLigne) Modifier.ligneDe(42.dp) else Modifier), FontWeight.Light)
        Texte("arrivée", Couleurs.pale, 13.5.sp, Modifier.alignByBaseline().padding(start = 8.dp), lignes = 1)
    }
    Row(Modifier.padding(top = if (enLigne) 6.dp else 2.dp)) {
        Chiffres(r?.let { Formats.duree(it.secondes) } ?: "", Couleurs.texte, 19.sp, Modifier.alignByBaseline())
        Chiffres(r?.let { Formats.distance(it.metres) } ?: "", Couleurs.pale, 14.sp, Modifier.alignByBaseline().padding(start = if (enLigne) 7.dp else 9.dp))
        // Mesuré contre le croquis 175 (« f-bas .l2 ») : les chiffres tabulaires portent déjà leur blanc.
        if (enLigne && (r?.bouchonsMin ?: 0) > 0) Bouchons(r!!.bouchonsMin, Modifier.alignByBaseline().padding(start = if (Couleurs.carteClaire) 12.dp else 10.dp))
    }
    // Sur l'autoradio (la carte étroite de l'arrivée), les bouchons ont leur ligne.
    if (!enLigne && (r?.bouchonsMin ?: 0) > 0) Bouchons(r!!.bouchonsMin)
    r?.etape?.let { (nom, a) -> Texte("étape ${nom.ifBlank { "" }} · ${Formats.heure(a)}", Couleurs.pale, 12.5.sp, lignes = 1) }
}

/**
 * « +6 min de bouchons » (croquis 175, « f-bas .l2 em ») : de nuit, en rouge clair ; sur une carte de jour, où ce rouge
 * se perd sur le verre fumé, une pastille rouge pleine (#D9202A, rayon 7, marges 2 × 8) à écriture blanche.
 * Jamais coupé par des points de suspension : si le texte entier ne tient pas dans la place qui reste sur la ligne
 * (écran étroit), c'est la forme courte « +6 min » qui s'affiche (le rouge suffit à dire « bouchons »).
 */
@Composable
private fun Bouchons(minutes: Int, modifier: Modifier = Modifier) {
    val jour = Couleurs.carteClaire
    val etiquette: @Composable (String, Dp) -> Unit = { t, marge ->
        Texte(t, if (jour) Color.White else Teintes.rougeClair, 13.sp,
            if (jour) Modifier.background(Color(0xFFD9202A), RoundedCornerShape(7.dp)).padding(horizontal = marge, vertical = 2.dp) else Modifier, FontWeight.Medium, lignes = 1)
    }
    // Trois variantes, la première qui tient : la phrase, la forme courte, puis la forme courte dans une pastille aux
    // marges serrées (de jour, sur un écran très étroit). Une seule est mesurée et posée. La lecture d'écran dit toujours la phrase entière.
    Layout({ etiquette("+$minutes min de bouchons", 8.dp); etiquette("+$minutes min", 8.dp); etiquette("+$minutes min", 4.dp) },
        modifier.clearAndSetSemantics { contentDescription = "+$minutes min de bouchons" }) { m, c ->
        val choix = if (!c.hasBoundedWidth) m[0] else m.firstOrNull { it.maxIntrinsicWidth(c.maxHeight) <= c.maxWidth } ?: m.last()
        val p = choix.measure(c.copy(minWidth = 0, minHeight = 0))
        layout(p.width, p.height, mapOf(FirstBaseline to p[FirstBaseline], LastBaseline to p[LastBaseline])) { p.place(0, 0) }
    }
}

/** La voix (Tout, Alertes, Muet : un appui passe au suivant) et Arrêter. */
@Composable
internal fun BoutonsDuGuidage(etat: ExplorerEtat, taille: Dp) {
    val voix by etat.voix.mode.collectAsState()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Rond(when (voix) { ModeVoix.TOUT -> "volume-high"; ModeVoix.ALERTES -> "volume-medium"; ModeVoix.MUET -> "volume-off" },
            "Voix : ${voix.nom}", if (voix == ModeVoix.MUET) Couleurs.sourd else Couleurs.texte, taille, etat.voix::suivant)
        Rond("close", "Arrêter le guidage", Color.White, taille, etat.itineraires::arreter, rouge = true)
    }
}

/** Un bouton rond du guidage (« f-rd ») : en relief sur le verre du bandeau ; neutre, ou rouge plein (sans relief) pour Arrêter. */
@Composable
private fun Rond(picto: String, nom: String, c: Color, taille: Dp, onClick: () -> Unit, rouge: Boolean = false) =
    Box(Modifier.size(taille).then(if (rouge) Modifier.rougePlein(CircleShape) else Modifier.verre(taille / 2))
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom }, contentAlignment = Alignment.Center) {
        Picto(picto, c, taille * 0.44f)
    }

/**
 * Une alerte posée sur la carte (« f-al » : radar, message, pause) : une pilule de verre, liserée de sa couleur [c]
 * (rien : neutre) ; [barre] : la part déjà parcourue de l'approche, en filet au pied.
 */
@Composable
private fun Carton(c: Color?, onClick: (() -> Unit)? = null, barre: Float? = null, contenu: @Composable RowScope.() -> Unit) {
    val forme = RoundedCornerShape(26.dp)
    Box(Modifier.fillMaxWidth().verreCarte(forme).then(if (c != null) Modifier.border(1.dp, c.copy(alpha = .5f), forme) else Modifier)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 21.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { contenu() }
        if (barre != null && c != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(barre).height(3.dp).background(c, RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)))
    }
}

/** La manœuvre est-elle à 50 m ou moins ? Lu dans la distance affichée (« 40 m ») ; en kilomètres, non. */
internal fun procheDe(distance: String): Boolean {
    val t = distance.trim()
    if (!t.endsWith(" m")) return false
    return t.dropLast(2).trim().toIntOrNull()?.let { it <= 50 } ?: false
}

/** La case de la manœuvre (« f-fx ») : un relief sur le verre ; sa couleur moyenne, pour le liseré du dessin. */
private val FondCase = melange(Teintes.verreHaut, Teintes.verreBas, 0.5f)

/**
 * Le virage en grand (croquis 175, planche F : « f-ban ») : la plaque de verre, la case en relief et la manœuvre au trait, ivoire ; la
 * distance en Rubik fin, la rue, les panneaux et la direction ; sous un filet, « puis … » et les voies. La couleur est
 * réservée à l'état : seul le calcul (le sablier) est ambre. [chemin] (la couleur du tronçon, croquis 116) reste sur la
 * carte et n'habille plus le bandeau. [compact] : l'autoradio (600 dp de haut), les mêmes éléments en plus petit, pour
 * laisser la carte au zoom de carrefour.
 */
@Composable
fun BandeauVirage(
    b: Bandeau, modifier: Modifier = Modifier, @Suppress("UNUSED_PARAMETER") chemin: Color = Couleurs.trajetArrivee, compact: Boolean = false,
    /** La distance exacte et la vitesse (croquis 176) : la distance décompte au mètre. Nulle : la distance du bandeau, telle quelle. */
    vive: DistanceVive? = null,
) {
    val c = if (b.sorte == "attente") Couleurs.ambre else Couleurs.texte
    // Le verre découpe ce qu'il porte : une consigne qui sort ou qui entre (croquis 176) ne dépasse pas de la plaque.
    Column(modifier.fillMaxWidth().verreCarte(RoundedCornerShape(26.dp)).clip(RoundedCornerShape(26.dp)).padding(start = if (compact) 12.dp else 15.dp, end = if (compact) 16.dp else 17.dp, top = if (compact) 10.dp else 15.dp, bottom = if (compact) 10.dp else 15.dp)) {
        // Croquis 176 : à chaque nouvelle manœuvre, l'ancienne consigne sort à gauche et la suivante entre par la droite
        // (220 ms) ; sur l'autoradio, un fondu de 160 ms, sans glissement.
        EnchaineManoeuvres(b, { it.cle.ifEmpty { it.picto + "|" + it.texte + "|" + it.rang + "|" + it.angle } }, glisse = !compact) { b ->
            val attente = b.sorte == "attente"
            val c = if (attente) Couleurs.ambre else Couleurs.texte
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Le relief est une couche sous le dessin, qui n'est pas découpé : la pastille du rond-point déborde du coin de la case.
                Box(Modifier.size(if (compact) 62.dp else 76.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.matchParentSize().verre(if (compact) 18.dp else 22.dp))
                    if (attente) Picto(b.picto, c, 40.dp)
                    // Comme sur l'autoradio (croquis 78) : à chaque nouvelle manœuvre le trait se trace du pied vers la
                    // pointe, et il luit une fois à 50 m. Rien en boucle, rien si Android demande des animations réduites.
                    else ManoeuvreAnimee(
                        b.picto, c, if (compact) 47.dp else 58.dp, cle = b.cle.ifEmpty { b.picto + "|" + b.texte + "|" + b.rang + "|" + b.angle }, proche = procheDe(b.distance),
                        fond = FondCase, rang = b.rang, angle = b.angle, police = Lettres.rubik, etape = c, arrivee = c,
                    )
                }
                Spacer(Modifier.width(15.dp))
                Column(Modifier.weight(1f)) {
                    // Croquis 175 (« f-ban b ») : la distance tient dans une ligne de 44 dp (« line-height:1 »), les chiffres
                    // centrés dedans ; la rue 5 dp dessous. L'autoradio garde sa ligne naturelle.
                    // La distance décompte au mètre (croquis 176) ; la consigne qui sort garde son dernier mètre. Seul ce
                    // texte est redessiné à chaque mètre.
                    if (b.distance.isNotEmpty()) DistanceQuiDecompte(vive?.takeIf { it.cle == b.cle }, b.distance, if (compact) PAS_AUTORADIO_MS else 0L) { distance ->
                        Mesure(distance, if (compact) 32.sp else 44.sp, if (compact) Modifier else Modifier.layout { m, c ->
                            val p = m.measure(c)
                            val h = minOf(44.dp.roundToPx(), p.height)
                            layout(p.width, h) { p.place(0, (h - p.height) / 2) }
                        }, unite = if (compact) 16.sp else 20.sp)
                    }
                    Texte(b.texte, Couleurs.texte, if (compact) 16.5.sp else 17.5.sp, Modifier.padding(top = if (b.distance.isEmpty()) 0.dp else if (compact) 1.dp else 5.dp), FontWeight.Medium, lignes = if (compact) 2 else 3, hauteurLigne = if (compact) 20.sp else 21.5.sp)
                    if (b.numeros.isNotEmpty() || b.direction.isNotEmpty()) Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        b.numeros.take(3).forEach { n -> Ecusson(n); Spacer(Modifier.width(8.dp)) }
                        if (b.direction.isNotEmpty()) Texte(b.direction, Couleurs.pale, 13.5.sp, lignes = 1)
                    }
                }
            }
        }
        if (b.puis.isNotEmpty() || b.voies != null) {
            Box(Modifier.padding(top = if (compact) 9.dp else 12.dp).fillMaxWidth().height(1.dp).background(Couleurs.filetVerre))
            val hautPuis = Modifier.padding(top = if (compact) 8.dp else 11.dp)
            // Croquis 175 (« p ») : « puis », la flèche de la manœuvre d'après au trait (19 dp, en clair), puis ses mots.
            if (b.puisPicto.isNotEmpty() && b.puis.startsWith("puis ")) Row(hautPuis, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Texte("puis", Couleurs.pale, 13.5.sp, lignes = 1)
                Manoeuvre(b.puisPicto, Couleurs.texte, 19.dp, etape = Couleurs.texte, arrivee = Couleurs.texte)
                Texte(b.puis.removePrefix("puis "), Couleurs.pale, 13.5.sp, Modifier.weight(1f), lignes = 1)
            } else if (b.puis.isNotEmpty()) Texte(b.puis, Couleurs.pale, 13.5.sp, hautPuis, lignes = 1)
            b.voies?.let { Voies(it, c, haut = if (b.puis.isNotEmpty()) 9.dp else 11.dp) }
        }
    }
}

/** Un numéro de route (« f-pl ») : rouge pour l'autoroute (A), jaune pour la départementale (D), vert pour l'européenne (E). */
@Composable
private fun Ecusson(n: String) {
    val (fond, texte) = when (n.trim().firstOrNull()?.uppercaseChar()) {
        'A' -> Color(0xFFD9202A) to Color.White
        'E' -> Color(0xFF2F9E5B) to Color.White
        'D' -> Color(0xFFF2C230) to Color(0xFF141516)
        else -> Color.White to Color(0xFF141516)
    }
    Box(Modifier.height(19.dp).background(fond, RoundedCornerShape(5.dp)).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Chiffres(n, texte, 12.sp, poids = FontWeight.Medium)
    }
}

/** Les voies (« f-voies ») : une tuile en creux par voie, toutes leurs flèches ; la voie à prendre est une tuile claire et liserée, sans trait dessous. */
@Composable
private fun Voies(v: VoiesTroncon, k: Color, haut: Dp) {
    val voies = CodeVoies.lire(ConversionGuidage.codeVoies(v))
    if (voies.isEmpty()) return
    // Les tuiles débordent de 2 dp de chaque côté de leur case : la première s'aligne sur le texte.
    // Sur une carte de jour, les flèches des voies non prises passent au clair, comme le reste de l'écriture secondaire.
    val teintes = work.igor.fleches.TeintesVoies.SOMBRE.let { if (Couleurs.carteClaire) it.copy(gris = Couleurs.pale) else it }
    BoxWithConstraints(Modifier.padding(top = haut).fillMaxWidth()) {
        BarreDeVoies(voies, maxWidth, k, Modifier.offset(x = (-2).dp), police = Barlow, teintes = teintes, tuiles = true)
    }
}

/** La limitation (le panneau rond, « f-lim ») et la vitesse (« f-vit ») ; au-delà, la case de la vitesse passe au rouge plein et clignote. */
@Composable
private fun VitesseEtLimite(etat: ExplorerEtat) {
    val lim by etat.guidage.limitation.collectAsState()
    val v by etat.guidage.vitesseKmh.collectAsState()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lim?.kmh?.let { k ->
            // Le panneau (60 dp dans la mise en page) : blanc, cerclé de rouge, un fin bord blanc autour (2 dp, qui déborde) ; son ombre (« 0 10px 20px -8px », sous le rond de 60), sans flou.
            Box(Modifier.size(60.dp).requiredSize(64.dp).drawBehind { ombreEnDegrades(Color.Black.copy(alpha = 0.7f), 10.dp.toPx(), 20.dp.toPx(), -10.dp.toPx(), size.minDimension / 2) }.clip(CircleShape).background(Color.White).padding(2.dp).border(7.dp, Color(0xFFD9202A), CircleShape).semantics { contentDescription = "Limitée à $k" },
                contentAlignment = Alignment.Center) { Chiffres("$k", Color(0xFF111111), if (k >= 100) 20.sp else 23.sp, poids = FontWeight.Medium) }
        }
        val trop = lim?.depassee == true
        val clignote = if (trop) rememberInfiniteTransition(label = "vitesse").animateFloat(1f, 0.35f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "a").value else 1f
        val forme = RoundedCornerShape(20.dp)
        Column(Modifier.size(60.dp).then(if (trop) Modifier.rougePlein(forme, ombre = true) else Modifier.verreCarte(forme)),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Chiffres(v?.toString() ?: "–", if (trop) Color.White else Couleurs.texte, 25.sp, Modifier.alpha(clignote))
            Texte("km/h", if (trop) Color.White.copy(alpha = .8f) else Couleurs.pale, 10.5.sp, lignes = 1)
        }
    }
}

/**
 * La barre du trajet : ici à gauche, l'arrivée à droite, les repères entre (radars, péages, carburant, pluie…). Sa
 * couleur est un échantillon du tracé (croquis 116) : [debut] (la couleur du tronçon) jusqu'à l'étape, puis turquoise,
 * les ralentis et les bouchons sur leur longueur ; l'étape cerclée de violet, l'arrivée de turquoise.
 */
@Composable
fun BarreDuTrajet(reperes: List<Repere>, modifier: Modifier = Modifier, debut: Color = Couleurs.trajetArrivee) {
    val arrivee = Couleurs.trajetArrivee
    val etape = Couleurs.trajetEtape
    // Croquis 172 (« f-fr ») : un filet neutre ; seuls les ralentis et les bouchons le colorent, sur leur longueur.
    val arrets = remember(reperes) { CouleursTrajet.barre(reperes, FILET_FRISE, FILET_FRISE).map { (f, c) -> f.toFloat() to couleurFrise(c) } }
    BoxWithConstraints(modifier.height(30.dp)) {
        val l = maxWidth
        Canvas(Modifier.fillMaxWidth().height(30.dp)) {
            val y = size.height / 2
            val x0 = 15.dp.toPx(); val x1 = size.width - 15.dp.toPx()
            drawLine(Brush.horizontalGradient(*arrets.toTypedArray(), startX = x0, endX = x1), Offset(x0, y), Offset(x1, y), 2.dp.toPx())
        }
        Marque("car", Couleurs.texte, Modifier.offset(x = 0.dp), plein = true)
        var dernier = -1f
        reperes.forEach { r ->
            val x = (r.part.toFloat() * (l.value - 30) ).coerceIn(0f, l.value - 30)
            if (x - dernier < 26 || x > l.value - 58) return@forEach
            dernier = x
            val (p, c) = pictoRepere(r.sorte)
            Marque(p, c, Modifier.offset(x = x.dp))
        }
        Marque("flag-checkered", Couleurs.texte, Modifier.offset(x = l - 30.dp))
    }
}

/** Le filet de la frise, tel que le nomment les dégradés du trafic ; à l'écran c'est du blanc à 14 %, translucide ([couleurFrise]). */
internal const val FILET_FRISE = "#3b3b3b"

/** La couleur d'un arrêt du dégradé de la frise : le filet neutre est translucide (croquis 172, « f-fr »), le trafic opaque. */
internal fun couleurFrise(c: String): Color = if (c == FILET_FRISE) Color(0x24FFFFFF) else hex(c)

/**
 * Une pastille de la frise (« f-fr i ») : 30 dp, sombre, cerclée et dessinée de sa couleur [c] (le gris pour ce qui
 * n'est pas un état) ; [plein] : « ici », pleine et ivoire, le dessin sombre.
 */
@Composable
internal fun Marque(picto: String, c: Color, modifier: Modifier, plein: Boolean = false) {
    // Les cernes du croquis : le gris neutre, le rouge du bouchon (« r »), l'ivoire de l'arrivée (« fin »), sinon la couleur à 60 %.
    val cerne = when (c) {
        Teintes.pale -> Color.White.copy(alpha = .2f); Teintes.rougeClair -> Color(0xB3E5323B); Couleurs.texte -> c.copy(alpha = .5f)
        else -> c.copy(alpha = .6f)
    }
    Box(modifier.size(30.dp).clip(CircleShape).background(if (plein) Couleurs.texte else work.igor.theme.Teintes.jeton)
        .then(if (plein) Modifier else Modifier.border(1.5.dp, cerne, CircleShape)), contentAlignment = Alignment.Center) {
        Picto(picto, if (plein) Color(0xFF141516) else c, 16.dp)
    }
}

internal fun pictoRepere(sorte: String): Pair<String, Color> = when (sorte) {
    // La couleur dit l'état (croquis 172) : l'ambre prévient, le rouge alerte, le bleu pour la pluie ; le reste est neutre.
    "radar" -> "cctv" to Teintes.ambre
    "bouchon" -> "alert-outline" to Teintes.rougeClair
    "ralenti" -> "alert-outline" to Teintes.ambre
    "carburant" -> "gas-station" to Teintes.pale
    "peage" -> "boom-gate" to Teintes.pale
    "meteo" -> "weather-pouring" to Teintes.bleu
    "ferry" -> "ferry" to Teintes.pale
    "zfe" -> "alert" to Teintes.ambre
    "etape" -> "flag-variant" to Teintes.texte
    else -> "map-marker" to Teintes.pale
}

/** L'en-tête des itinéraires (croquis 59, image 6) : « De votre position → Pontoise, place du Grand Martroy ». */
@Composable
fun EnTeteItineraires(etat: ExplorerEtat, modifier: Modifier = Modifier) {
    val d by etat.itineraires.destination.collectAsState()
    // Croquis 172, « e-ou it » : une pilule de verre fumé de 60 dp, la croix, « De votre position » puis la destination.
    Row(modifier.fillMaxWidth().height(60.dp).verreCarte(RoundedCornerShape(24.dp)).padding(start = 6.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { etat.retour() }.semantics { contentDescription = "Retour" },
            contentAlignment = Alignment.Center) { Picto("close", Couleurs.texte, 22.dp) }
        Column(Modifier.weight(1f)) {
            Texte("De votre position", Couleurs.pale, 12.5.sp, lignes = 1, hauteurLigne = 15.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picto("arrow-right", Couleurs.pale, 14.dp)
                Spacer(Modifier.width(6.dp))
                Texte(d?.nom ?: "", Couleurs.texte, 16.5.sp, poids = FontWeight.Medium, lignes = 1, hauteurLigne = 20.6.sp)
            }
        }
    }
}

/** La pastille « Partir à l'heure » (gps-leave-on-time.js) : le rendez-vous, quand partir, Y aller. */
@Composable
fun PastilleDepart(d: ProchainDepart, maintenant: Long, onYAller: () -> Unit, onFerme: () -> Unit, modifier: Modifier = Modifier) {
    val urgent = d.urgent(maintenant)
    val c = if (urgent) Couleurs.rouge else Couleurs.ambre
    val forme = RoundedCornerShape(26.dp)
    Row(modifier.fillMaxWidth().verreCarte(forme).border(1.dp, c.copy(alpha = .5f), forme).padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Picto("calendar-clock", c, 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Texte(d.titre { Formats.heure(it) }, Couleurs.texte, 15.sp, lignes = 1)
            Texte(d.detail(maintenant) { Formats.heure(it) }, c, 13.sp, lignes = 2)
        }
        Texte("Y aller", Couleurs.fond, 14.sp, Modifier.clip(RoundedCornerShape(12.dp)).background(c).clickable(role = Role.Button, onClick = onYAller)
            .padding(horizontal = 12.dp, vertical = 7.dp), FontWeight.Medium)
        Box(Modifier.size(36.dp).clickable(role = Role.Button, onClick = onFerme).semantics { contentDescription = "Fermer" }, contentAlignment = Alignment.Center) {
            Picto("close", Couleurs.sourd, 18.dp)
        }
    }
}
