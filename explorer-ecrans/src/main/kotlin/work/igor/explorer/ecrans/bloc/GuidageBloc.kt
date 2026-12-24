package work.igor.explorer.ecrans.bloc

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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.explorer.guidage.Manoeuvres
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.Restant
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.etat.ConversionGuidage
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.panneaux.ContenuPanneau
import work.igor.explorer.ecrans.panneaux.piedPanneau
import work.igor.explorer.ecrans.ui.*
import work.igor.fleches.BarreDeVoies
import work.igor.commun.guidage.CodeVoies
import work.igor.commun.guidage.frise.SorteFrise
import work.igor.fleches.DistanceQuiDecompte
import work.igor.fleches.DistanceQuiReste
import work.igor.commun.explorer.guidage.DistanceVive
import work.igor.fleches.EnchaineManoeuvres
import work.igor.fleches.Manoeuvre
import work.igor.fleches.ManoeuvreAnimee
import work.igor.fleches.TeintesVoies
import work.igor.frise.FriseCouleurs
import work.igor.frise.Vignette
import work.igor.theme.Lettres

/*
 * Le guidage dans le croquis 200 : la consigne en haut, la vitesse et les alertes à gauche, la rue, puis l'arrivée, la voix,
 * l'arrêt et la frise. Les données, le décompte au mètre, les animations des flèches, les voies, les groupes et la météo de la
 * frise sont ceux d'Explorer.
 */
@Composable
internal fun BoxScope.GuidageBloc(etat: ExplorerEtat, ctx: ContexteExplorer, pilote: PiloteBloc, pl: PlaceBloc, permise: Boolean) {
    val g = etat.guidage
    val o = etat.carte.obstacles
    val ouvert by etat.panneaux.ouvert.collectAsState()
    val enTransports by g.transports.collectAsState(); val detail by g.detailTransports.collectAsState()
    val parTransports = enTransports != null || detail != null
    val bandeau by g.bandeau.collectAsState(); val vive by g.distance.collectAsState(); val rue by g.rue.collectAsState()
    val destination by etat.itineraires.destination.collectAsState()
    val chemin = couleurTroncon(destination?.etapes.orEmpty().isNotEmpty())
    val densite = LocalDensity.current
    var hautConsigne by remember { mutableIntStateOf(0) }
    val x = pl.w - 382.dp
    Box((if (pl.d) Modifier.offset(x, pl.haut + 24.dp).width(366.dp) else Modifier.offset(10.dp, pl.haut + 34.dp).width(pl.w - 20.dp)).apparait(true).onSizeChanged { hautConsigne = it.height }.masqueLaCarte(o, "bandeau")) {
        if (parTransports) BandeauTransports(enTransports)
        else Consigne(bandeau ?: Bandeau("timer-sand", "", "Calcul de l'itinéraire…", sorte = "attente"), vive, chemin)
    }
    // La consigne grandit quand elle a plus à dire (numéros, direction) : ce qui est dessous descend d'autant.
    val bas = if (pl.d) 0.dp else (with(densite) { hautConsigne.toDp() } + 44.dp - 186.dp).coerceAtLeast(0.dp)
    if (!parTransports) {
        Box((if (pl.d) Modifier.offset(18.dp, pl.haut + 30.dp) else Modifier.offset(12.dp, pl.haut + 186.dp + bas)).masqueLaCarte(o, "vitesse")) { Vitesse(etat) }
        Box((if (pl.d) Modifier.offset(88.dp, pl.haut + 38.dp).width(pl.w - 395.dp - 100.dp) else Modifier.offset(82.dp, pl.haut + 194.dp + bas).width(pl.w - 156.dp)).masqueLaCarte(o, "cartons")) { Alertes(etat, pl.d) }
        if (!pl.d) PuceDeuxD(etat, Modifier.align(Alignment.TopEnd).offset(-12.dp, pl.haut + 194.dp + bas))
    }
    val en3d by etat.carte.en3d.collectAsState(); val orientation by etat.carte.orientation.collectAsState()
    BoutonsCarte((if (pl.d) Modifier.offset(18.dp, pl.haut + 172.dp) else Modifier.offset(pl.w - 62.dp, pl.haut + 236.dp + bas)).masqueLaCarte(o, "boutons"),
        { pilote.vue.value?.cap ?: 0.0 }, !en3d, etat.carte::basculeOrientation, etat.carte::basculeVue3d, permise,
        { if (permise) etat.carte.suivre() else ctx.actions.demandePosition() },
        ouvert == Panneau.CALQUES, { etat.panneaux.bascule(Panneau.CALQUES) }, if (orientation == Orientation.NORD) "Carte dans le sens de la route" else "Carte orientée au nord")
    if (rue.isNotBlank() && !parTransports && ouvert == null) Box((if (pl.d) Modifier.align(Alignment.BottomStart).offset(0.dp, -60.dp - pl.bas).width(pl.w - 395.dp) else Modifier.offset(0.dp, pl.h - 222.dp).width(pl.w)), Alignment.TopCenter) {
        Texte(rue, CLAIR, 14.5.sp, Modifier.widthIn(max = 300.dp).verreBloc(17.dp).padding(horizontal = 15.dp, vertical = 7.dp), FontWeight.Medium, lignes = 1, hauteurLigne = 17.4.sp)
    }
    // Où est la frise dans le panneau du bas : ses points s'y groupent dès la première image.
    val large = if (pl.d) 366.dp else pl.w - 16.dp; val marge = if (pl.d) 16.dp else 15.dp
    val geo = GeometrieBarre((if (pl.d) x else 8.dp) + marge + 45.dp, large - marge * 2 - 45.dp, 36.dp + pl.bas)
    val frise = rememberFriseTrajet(etat, geo)
    val onPoint = touchePoint(etat, frise)
    Column((if (pl.d) Modifier.align(Alignment.BottomStart).offset(x, -16.dp - pl.bas) else Modifier.align(Alignment.BottomStart).offset(8.dp, -8.dp - pl.bas)).width(large).masqueLaCarte(o, "bas")) {
        if (pl.d && !parTransports) { val nom by g.nomDestination.collectAsState(); SurLeTrajet(frise, nom.orEmpty(), vive?.vitesse, onPoint) }
        frise?.let { VignetteBloc(etat, it, onPoint) }
        Column(Modifier.fillMaxWidth().verreBloc(30.dp).clickable(role = Role.Button, onClickLabel = "Le détail du guidage") { etat.panneaux.ouvre(Panneau.GUIDAGE) }
            .padding(start = marge, end = marge, top = if (pl.d) 14.dp else 13.dp, bottom = if (pl.d) 9.dp else 8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (parTransports) Arrivee(enTransports?.arrivee?.ifBlank { null } ?: "–", enTransports?.let { restant(it) }.orEmpty(), "", null, null)
                    else { val r by g.restant.collectAsState(); Arrivee(r, vive?.vitesse) }
                }
                Commandes(etat)
            }
            if (!parTransports) Row(Modifier.fillMaxWidth().padding(top = 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clickable(role = Role.Button, onClick = ctx.actions::parlerAIgor).semantics { contentDescription = "Parler à Igor" }) { OeilBloc(36.dp) }
                val reperes by g.reperes.collectAsState(); val trajet by g.vignettes.trajet.collectAsState()
                if (trajet != null) BarreTrajetVoiture(frise, reperes, onPoint, Modifier.weight(1f).serre(4.dp), chemin, franche = true)
                else BarreDuTrajet(reperes, Modifier.weight(1f).padding(vertical = 5.dp), chemin)
            }
        }
    }
    // Un panneau ouvert à la main pendant le guidage, par-dessus.
    ouvert?.let { p ->
        Feuille(onFerme = etat.panneaux::fermeTout, hauteurMax = pl.h * .8f, modifier = (if (pl.d) Modifier.align(Alignment.BottomEnd).width(390.dp) else Modifier.align(Alignment.BottomStart).fillMaxWidth()).masqueLaCarte(o, "feuille"), pied = piedPanneau(p, etat)) { ContenuPanneau(p, etat, ctx) }
    }
}

/** La barre de la frise fait 48 dp (la cible du doigt) dans les 40 du croquis : elle déborde en haut et en bas. */
private fun Modifier.serre(v: Dp) = layout { m, c -> val p = m.measure(c); val d = v.roundToPx(); layout(p.width, p.height - 2 * d) { p.place(0, -d) } }

/** La prochaine manœuvre : sa flèche (violette vers une étape, bleue vers l'arrivée), la distance au mètre, la rue, la suite et les voies. */
@Composable
internal fun Consigne(b: Bandeau, vive: DistanceVive?, chemin: Color) = Column(Modifier.fillMaxWidth().verreBloc().padding(horizontal = 15.dp, vertical = 13.dp)) {
    fun cle(b: Bandeau) = b.cle.ifEmpty { b.picto + "|" + b.texte + "|" + b.rang + "|" + b.angle }
    EnchaineManoeuvres(b, { cle(it) }) { b ->
        val attente = b.sorte == "attente"
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.matchParentSize().poseBloc(19.dp))
                if (attente) Picto(b.picto, AMBRE, 36.dp)
                else ManoeuvreAnimee(b.picto, chemin, 46.dp, cle = cle(b), proche = procheDe(b.distance), fond = Color(0xFF2F2F2F), rang = b.rang, angle = b.angle, police = Lettres.rubik, etape = chemin, arrivee = chemin)
            }
            Column(Modifier.weight(1f)) {
                if (b.distance.isNotEmpty()) DistanceQuiDecompte(vive?.takeIf { it.cle == b.cle }, b.distance) { d -> Grand(d, 34.sp, 17.sp, couleurUnite = DOUX) }
                Texte(b.texte, CLAIR, 17.sp, Modifier.padding(top = if (b.distance.isEmpty()) 0.dp else 3.dp), FontWeight.Medium, (-.06).sp, lignes = 3, hauteurLigne = 20.4.sp)
                if (b.numeros.isNotEmpty() || b.direction.isNotEmpty()) Row(Modifier.padding(top = 5.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    b.numeros.take(3).forEach { n -> Ecusson(n) }
                    if (b.direction.isNotEmpty()) Texte(b.direction, DOUX, 13.5.sp, lignes = 1)
                }
            }
        }
    }
    val voies = b.voies?.let { CodeVoies.lire(ConversionGuidage.codeVoies(it)) }.orEmpty()
    if (b.puis.isNotEmpty() || voies.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 9.dp).heightIn(min = 32.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            if (b.puisPicto.isNotEmpty() && b.puis.startsWith("puis ")) {
                Texte("puis", DOUX, 14.sp, lignes = 1)
                Manoeuvre(b.puisPicto, CLAIR, 18.dp, etape = CLAIR, arrivee = CLAIR)
                Texte(b.puis.removePrefix("puis "), DOUX, 14.sp, lignes = 1)
            } else if (b.puis.isNotEmpty()) Texte(b.puis, DOUX, 14.sp, lignes = 1)
        }
        if (voies.isNotEmpty()) BarreDeVoies(voies, (37 * voies.size + 2).coerceAtMost(220).dp, CLAIR, Modifier.offset(x = 1.5.dp), police = work.igor.explorer.ecrans.ui.Barlow, caseMax = 37.dp, tuiles = true, teintes = VOIES)
    }
}

/** Les voies du croquis 200 : des tuiles unies, la bonne plus claire. */
private val VOIES = TeintesVoies(fond = Color(0x8C171717), gris = Color(0xFF8E8A84), trait = Color.Transparent, pale = DOUX, prise = Color(0xFF565656))

/** La limitation et la vitesse ; au-delà, la case de la vitesse passe au rouge et clignote. */
@Composable
private fun Vitesse(etat: ExplorerEtat) {
    val lim by etat.guidage.limitation.collectAsState(); val v by etat.guidage.vitesseKmh.collectAsState()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lim?.kmh?.let { k ->
            Box(Modifier.size(58.dp).background(Color.White, CircleShape).border(7.dp, Color(0xFFD8232F), CircleShape).semantics { contentDescription = "Limitée à $k" }, contentAlignment = Alignment.Center) {
                Chiffres("$k", Color(0xFF161616), if (k >= 100) 17.sp else 20.sp, poids = FontWeight.SemiBold)
            }
        }
        val trop = lim?.depassee == true
        val clignote = if (trop) rememberInfiniteTransition(label = "vitesse").animateFloat(1f, 0.35f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "a").value else 1f
        Column(Modifier.size(54.dp).then(if (trop) Modifier.poseBloc(17.dp, Color(0xFFEE4A52), Color(0xFFC8242D)) else Modifier.verreBloc(17.dp)), Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Leger(v?.toString() ?: "–", 21.sp, Modifier.alpha(clignote), if (trop) Color.White else CLAIR, hauteur = 21.sp, poids = FontWeight.Medium)
            Texte("km/h", if (trop) Color.White.copy(alpha = .8f) else DOUX, 10.5.sp, lignes = 1, hauteurLigne = 12.6.sp)
        }
    }
}

/** Une alerte sur la carte : une pilule de verre ; [part] : l'approche déjà faite, en filet au pied. */
@Composable
private fun Alerte(k: Color, onClick: (() -> Unit)? = null, part: Float? = null, contenu: @Composable RowScope.() -> Unit) =
    Box(Modifier.verreBloc(21.dp).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)) {
        Row(Modifier.heightIn(min = 42.dp).padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { contenu() }
        if (part != null) Canvas(Modifier.matchParentSize().clip(RoundedCornerShape(21.dp))) { drawRect(k, androidx.compose.ui.geometry.Offset(0f, size.height - 2.dp.toPx()), androidx.compose.ui.geometry.Size(size.width * part, 2.dp.toPx())) }
    }

/** Le radar, le message (péage…), la pause, les parkings près de l'arrivée : l'un sous l'autre. */
@Composable
private fun Alertes(etat: ExplorerEtat, deplie: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val g = etat.guidage
    val radar by g.radar.collectAsState(); val message by g.message.collectAsState(); val pause by g.pause.collectAsState(); val parkings by g.parkings.collectAsState()
    val zoom by etat.carte.zoomJonction.collectAsState()
    radar?.let { r ->
        val k = if (r.respecte) AMBRE else ROUGE_PUCE
        Alerte(k, part = r.barre.toFloat().coerceIn(0f, 1f)) { Trait("radar", k, 21.dp); Texte(r.titre, CLAIR, 15.sp, poids = FontWeight.Medium, lignes = 2) }
    }
    message?.let { m -> Alerte(AMBRE) { if (m.startsWith("Péage")) Picto("boom-gate", AMBRE, 21.dp); Texte(m, CLAIR, 15.sp, poids = FontWeight.Medium, lignes = 4) } }
    pause?.let { p -> Alerte(AMBRE, g::fermePause) { Picto("coffee", AMBRE, 21.dp); Texte(p, CLAIR, 15.sp, poids = FontWeight.Medium, lignes = 4) } }
    if (deplie) PuceDeuxD(etat, Modifier)
    if (parkings.isNotEmpty() && zoom == null) Column(Modifier.fillMaxWidth().verreBloc(22.dp).padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Etiquette("SE GARER PRÈS DE L'ARRIVÉE", Modifier.weight(1f))
            Box(Modifier.size(36.dp).clickable(role = Role.Button, onClick = g::fermeParkings).semantics { contentDescription = "Fermer" }, contentAlignment = Alignment.CenterEnd) { Trait("croix", DOUX, 17.dp) }
        }
        parkings.forEachIndexed { i, (pk, d) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable(role = Role.Button) { etat.itineraires.versParking(i) }, Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                Trait("P", Color(110, 170, 235), 22.dp, lettre = 17.sp)
                Column { Texte(pk.nom, CLAIR, 15.sp, lignes = 1); Texte("${Manoeuvres.metres(d)} de l'arrivée · ${(d / 75.0).roundToInt().coerceAtLeast(1)} min à pied", DOUX, 12.5.sp, lignes = 2) }
            }
        }
    }
}

/** « 2D carrefour » : la carte s'est posée à plat ; la toucher rend la 3D. */
@Composable
private fun PuceDeuxD(etat: ExplorerEtat, modifier: Modifier) {
    val zoom by etat.carte.zoomJonction.collectAsState()
    if (zoom == null) return
    Row(modifier.height(32.dp).verreBloc(16.dp).clickable(role = Role.Button, onClick = etat.carte::refuseZoomJonction).semantics { contentDescription = "2D carrefour · revenir à la 3D" }.padding(horizontal = 13.dp),
        Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(AMBRE, CircleShape))
        Texte("2D carrefour", CLAIR, 13.5.sp, poids = FontWeight.Medium, lignes = 1)
    }
}

@Composable
private fun Arrivee(r: Restant?, vitesse: Double?) = Arrivee(r?.let { Formats.heure(it.arriveeMs) } ?: "–", r?.let { Formats.duree(it.secondes) }.orEmpty(), r?.let { Formats.distance(it.metres) }.orEmpty(),
    r?.bouchonsMin?.takeIf { it > 0 }, r?.etape?.let { (nom, a) -> "étape $nom · ${Formats.heure(a)}" }, r?.metres, vitesse)

@Composable
private fun Arrivee(heure: String, duree: String, distance: String, bouchons: Int?, etape: String?, metres: Double? = null, vitesse: Double? = null) = Column {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Leger(heure, 33.sp, Modifier.alignByBaseline(), hauteur = 33.sp)
        Texte("arrivée", DOUX, 13.sp, Modifier.alignByBaseline(), lignes = 1, hauteurLigne = 13.sp)
    }
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(9.dp)) {
        Leger(duree, 15.sp, Modifier.alignByBaseline(), hauteur = 18.sp, poids = FontWeight.Medium)
        // Sur le dernier kilomètre, elle décompte au mètre, comme la manœuvre.
        if (distance.isNotEmpty()) DistanceQuiReste("arrivée", metres ?: Double.NaN, vitesse, distance) { Leger(it, 15.sp, Modifier.alignByBaseline(), DOUX, hauteur = 18.sp, poids = FontWeight.Normal) }
        if (bouchons != null) Texte("+$bouchons min", ROUGE_PUCE, 13.sp, Modifier.alignByBaseline().semantics { contentDescription = "+$bouchons min de bouchons" }, FontWeight.Medium, lignes = 1)
    }
    if (etape != null) Texte(etape, DOUX, 12.5.sp, lignes = 1)
}

/** La voix (un appui passe au suivant) et l'arrêt, qui demande avant d'arrêter. */
@Composable
private fun Commandes(etat: ExplorerEtat) {
    val confirme by etat.guidage.confirmeArret.collectAsState(); val voix by etat.voix.mode.collectAsState()
    if (confirme) {
        BoutonGris("Continuer", hauteur = 46.dp, onClick = etat.guidage::continueLeGuidage)
        BoutonGris("Arrêter", hauteur = 46.dp, rouge = true, onClick = etat::arreteLeGuidage)
        return
    }
    Box(Modifier.size(46.dp).poseBloc(23.dp).clickable(role = Role.Button, onClick = etat.voix::suivant).semantics { contentDescription = "Voix : ${voix.nom}" }, contentAlignment = Alignment.Center) {
        Trait(when (voix) { ModeVoix.TOUT -> "son"; ModeVoix.ALERTES -> "alertes"; ModeVoix.MUET -> "muet" }, if (voix == ModeVoix.MUET) DOUX else CLAIR, 20.dp)
    }
    Box(Modifier.size(46.dp).poseBloc(23.dp, Color(0xFFEE4A52), Color(0xFFC8242D)).clickable(role = Role.Button) { etat.guidage.confirmeArret.value = true }.semantics { contentDescription = "Arrêter le guidage" }, contentAlignment = Alignment.Center) { Trait("croix", CLAIR, 20.dp) }
}

/** La vignette d'un point de la frise, sur la largeur du panneau, juste au-dessus. */
@Composable
private fun VignetteBloc(etat: ExplorerEtat, f: FriseTrajet, onPoint: (String) -> Unit) {
    val vue = f.vue ?: return
    val vt = etat.guidage.vignettes
    val etape = vt.etape(f.frise, vue.id)
    Vignette(vue, HABILLAGE_EXPLORER, onToucher = vt::garde, onAjouterEtape = etape?.let { e -> { vt.ajouteEtape(etat, e) } }, onLigne = onPoint) { corps ->
        Box(Modifier.padding(bottom = 9.dp).fillMaxWidth().apparait(vue.id).verreBloc().padding(horizontal = 15.dp, vertical = 12.dp)) { corps() }
    }
}

/** Déplié : les prochains points du trajet, en clair ; un toucher ouvre leur vignette. */
@Composable
private fun SurLeTrajet(f: FriseTrajet?, destination: String, vitesse: Double?, onPoint: (String) -> Unit) {
    val vus = f?.frise?.groupes?.filter { !it.passe }?.take(4).orEmpty()
    if (vus.isEmpty()) return
    Column(Modifier.padding(bottom = 10.dp).fillMaxWidth().verreBloc().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Etiquette("SUR LE TRAJET", Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 4.dp))
        vus.forEachIndexed { i, g ->
            val seul = g.points.singleOrNull()
            val arrive = seul?.sorte == SorteFrise.Arrivee
            val nom = if (arrive && destination.isNotBlank()) destination else seul?.source?.nom?.takeIf { it.isNotBlank() } ?: FriseCouleurs.nom(g).substringBeforeLast(", ").replaceFirstChar { it.uppercase() }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { onPoint(g.id) }.padding(horizontal = 2.dp, vertical = 6.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) { IconeAuTrait(g.principal, 22.dp) }
                Column(Modifier.weight(1f)) {
                    Texte(nom, CLAIR, 16.sp, lignes = 1, hauteurLigne = 19.sp)
                    DistanceQuiReste(g.id, g.m, vitesse, Formats.distance(g.m)) { loin -> Texte(listOf(if (arrive) "Arrivée" else "", "dans $loin", g.points.first().quand).filter { it.isNotEmpty() }.joinToString(" · "), DOUX, 13.sp, Modifier.padding(top = 1.dp), lignes = 1, hauteurLigne = 15.6.sp) }
                }
            }
        }
    }
}
