package work.igor.voiture.ecrans

import androidx.compose.ui.graphics.graphicsLayer
import work.igor.theme.verreFlottant
import work.igor.theme.gardePourFlou
import work.igor.theme.rememberFondFlou
import work.igor.theme.LocalFondFlou
import work.igor.theme.LocalPalierDessin
import work.igor.theme.fondIgor
import work.igor.theme.verre
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.launch
import work.igor.voiture.ecrans.parler.SpecEcouteAutoradio
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.voiture.EtatLiaison
import work.igor.theme.Lettres
import work.igor.theme.Teintes
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.delay
import work.igor.voiture.EtatVoiture
import work.igor.voiture.ecrans.degrade.CoucheReprise
import work.igor.voiture.ecrans.igor.BandeauIgor
import work.igor.voiture.ecrans.igor.OeilIgor
import work.igor.voiture.ecrans.messages.EcranMessage
import work.igor.voiture.ecrans.igor.fondBandeauIgor
import work.igor.voiture.ecrans.igor.occupeBandeau
import work.igor.voiture.ecrans.route.CarteVitesseRegles
import work.igor.voiture.ecrans.route.Chercher
import work.igor.voiture.ecrans.route.Stations
import work.igor.voiture.igor.SortieIgor
import java.util.TimeZone

/** Ce qu'un écran reçoit : des copies d'états, l'heure, et où rendre ses gestes. Jamais le réseau. */
class Vue(
    val voiture: EtatVoiture, val lien: EtatLien, val carnet: CarnetVu?, val telephone: TelephoneVu?, val reglages: ReglagesAutoradio,
    val maintenant: Long, val zone: TimeZone, val etat: EtatEcrans,
    /** Un geste demandé : confirmé d'abord s'il le faut (voir [EtatEcrans.demande]). */
    val geste: (GesteAutoradio) -> Unit,
) {
    fun allume(i: Interrupteur): Boolean = i in reglages.allumes
    val ignores: Set<String> get() = reglages.ignores.map { it.code }.toSet()
}

/** La fenêtre de l'autoradio qui s'ouvre (croquis 176) : elle monte de 14 px en fondu, 220 ms ; [posee] : déjà là, sans mouvement. */
@Composable
private fun fenetreQuiSeLeve(posee: Boolean): Modifier {
    val part = remember { Animatable(if (posee) 1f else 0f) }
    LaunchedEffect(Unit) { if (part.value < 1f) part.animateTo(1f, work.igor.theme.mouvement(work.igor.commun.theme.Mouvement.ETAT_MS)) }
    return Modifier.graphicsLayer { val p = part.value; if (p < 1f) { alpha = p; translationY = work.igor.commun.theme.Mouvement.leveeFenetre(p, 14.dp.toPx()) } }
}

/**
 * Les écrans de l'autoradio : le bandeau et ses onglets, les réglages à deux colonnes, « Plus », « Parler à Igor ».
 * [etat], [horloge] et [zone] ont leurs valeurs d'usage ; les captures les fixent.
 */
@Composable
fun HoteAutoradio(
    portes: PortesAutoradio,
    etat: EtatEcrans = remember { EtatEcrans() },
    horloge: () -> Long = System::currentTimeMillis,
    zone: TimeZone = TimeZone.getDefault(),
) {
    // L'écran suit l'état de la voiture au plus quatre fois par seconde : l'OBD en donne une dizaine (KWP2000), et
    // chaque fois tout l'écran se recomposait sur l'Unisoc de l'autoradio. Les barres glissent entre deux ([Fluidite]).
    val voiture by remember(portes.voiture) { portes.voiture.auPlusToutesLes(Fluidite.ECRAN_MS) }.collectAsState(portes.voiture.value)
    val lien by portes.lien.collectAsState()
    val carnet by portes.carnet.collectAsState()
    val telephone by portes.telephone.collectAsState()
    val meteo by portes.meteo.collectAsState()
    val reglages by portes.reglages.etat.collectAsState()
    val route by portes.route.collectAsState()
    val message by portes.message.collectAsState()
    val trajets by portes.trajets.collectAsState()

    var maintenant by remember { mutableLongStateOf(horloge()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            maintenant = horloge()
        }
    }
    // Les courbes de la télémétrie gardent chaque relevé, même ceux que l'écran saute ; et l'heure fait encore avancer
    // l'effacement des défauts une fois par seconde.
    LaunchedEffect(portes.voiture) { portes.voiture.collect { etat.recoit(it, portes.reglages.etat.value.moteur, horloge()) } }
    LaunchedEffect(maintenant) { etat.recoit(portes.voiture.value, reglages.moteur, maintenant) }
    LaunchedEffect(etat.refus) {
        if (etat.refus != null) {
            delay(6_000)
            etat.refus = null
        }
    }
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(enabled = message != null) { portes.geste(GesteAutoradio.ArreterMessage) }
        BackHandler(enabled = message == null && (etat.parler || etat.chercher != null || etat.stations != null || etat.surLeTrajet != null || etat.etapes || etat.confirmation != null || etat.plus || etat.onglet != Onglet.Route)) { etat.retour() }
    }

    val vue = Vue(voiture, lien, carnet, telephone, reglages, maintenant, zone, etat) { g -> etat.demande(g, voiture)?.let(portes::geste) }
    // Croquis 170 (V1, V2b, VC) : « Parler à Igor » pose une vitre sur l'écran, sauf la vitesse et la manœuvre.
    val ctxAndroid = androidx.compose.ui.platform.LocalContext.current
    val reduits = remember { runCatching { android.provider.Settings.Global.getFloat(ctxAndroid.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
    val enGuidage = guide(route)
    // Un écran recomposé alors que la voix est déjà ouverte (une rotation, les captures) : la vitre est posée d'un coup.
    val vitre = remember { Animatable(if (etat.parler) 1f else 0f) }
    val lanceurs = remember { Animatable(if (etat.parler) 1f else 0f) }
    var motParler by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(etat.parler) {
        val S = SpecEcouteAutoradio
        if (etat.parler) {
            motParler = null
            launch { lanceurs.animateTo(1f, tween(S.duree(S.LANCEURS_MS, reduits))) }
            vitre.animateTo(1f, tween(S.duree(S.VITRE_MS, reduits)))
        } else {
            launch { lanceurs.animateTo(0f, tween(S.duree(S.RETOUR_MS, reduits))) }
            vitre.animateTo(0f, tween(S.duree(S.RETOUR_MS, reduits)))
        }
    }
    LaunchedEffect(motParler) { if (motParler != null) { delay(SpecEcouteAutoradio.LIBELLE_MS); motParler = null } }
    val palier = LocalPalierDessin.current
    // Croquis 183 : l'écran n'est gardé pour être flouté que lorsqu'un encart est posé dessus.
    val fondFlou = rememberFondFlou(voulu = etat.refus != null || route.encartReprise != null || message != null, palier = palier)
    val vitrePosee by remember { androidx.compose.runtime.derivedStateOf { vitre.value > 0f } }
    val laVitre = if (etat.parler || vitrePosee) {
        remember(palier, enGuidage) { Vitre(palier, SpecEcouteAutoradio.vitre(palier, enGuidage), { vitre.value }, { lanceurs.value }) }
    } else null
    val vitesseKmh = voiture.mesures[Pids.VITESSE]?.valeur
    val contexte = ContexteEcoute(
        enRoulant = SpecEcouteAutoradio.enRoulant(vitesseKmh),
        manoeuvreProche = enGuidage && SpecEcouteAutoradio.manoeuvreProche(route.guidage.virage?.distance),
        tuiles = 2 + (reglages.lanceurs ?: work.igor.voiture.ecrans.lanceurs.BarreLanceurs.parDefaut(reglages.applications)).visibles(reglages.applications)
            .take(work.igor.voiture.ecrans.lanceurs.BarreLanceurs.PLACES).size,
        mouvementsReduits = reduits,
        onFin = { mot -> if (mot != null) motParler = mot },
    )
    // Croquis 176 : une fenêtre se lève de 14 px en fondu (220 ms) ; rien d'autre ne bouge. Celles déjà ouvertes quand
    // l'écran se compose (une rotation, les captures) sont posées d'un coup : on retient LESQUELLES (chaque ouverture crée
    // son propre objet), pas « la première composition » : la page se compose plus tard que cet hôte.
    val auDepart = remember { etat.fenetresOuvertes() }
    val leve: @Composable (Any) -> Modifier = { f -> fenetreQuiSeLeve(posee = reduits || auDepart.any { it === f }) }
    Planche {
      val halo = remember { HaloParler() }
      CompositionLocalProvider(LocalVitre provides laVitre, LocalContexteEcoute provides contexte, LocalMotParler provides motParler, LocalHaloParler provides halo) {
        Box(Modifier.fillMaxSize().gardePourFlou(fondFlou)) {
        // La lueur de la zone d'écoute, sous les cartes de la page (croquis 175) : elle ne se voit qu'entre elles.
        Box(Modifier.fillMaxSize().haloParler(halo))
        // Croquis 172 : le bandeau fait 58 de haut, son liseré compris. Ses cibles gardent 60 (48 dp sur l'écran le plus
        // serré) : il est posé par-dessus la page, dont il recouvre deux points de marge vide.
        Box(Modifier.fillMaxSize().padding(top = HAUTEUR_BANDEAU)) {
            // Les onglets, d'une page à l'autre au doigt ([PagesOnglets]) ; « Plus » par-dessus.
            if (etat.plus) Box(Modifier.fillMaxSize().sousVitre()) { EcranPlus(vue) }
            else PagesOnglets(vue, route, chercheur = portes.geo, trajets = trajets, lisTrajets = portes::lisTrajets)
        }
        Box(Modifier.sousVitre()) { Bandeau(vue, meteo, route.igor) }
        // Chercher et Stations : des fenêtres plein écran ; le retour d'Android les ferme.
        etat.chercher?.let { c ->
            Box(Modifier.fillMaxSize().then(leve(c)).fondIgor(autoradio = true)) {
                Chercher(
                    c, voiture.mesures[Pids.VITESSE]?.valeur?.takeIf { Regles.enLecture(voiture) }, guide(route),
                    onGeste = { g -> etat.fermeFenetres(); vue.geste(GesteAutoradio.Trajet(g)) },
                    onVoix = { etat.fermeFenetres(); etat.parler = true }, onFerme = { etat.fermeFenetres() }, chercheur = portes.geo,
                    historique = route.recents, onEffacer = { vue.geste(GesteAutoradio.EffacerHistorique) },
                )
            }
        }
        etat.stations?.let { st ->
            Box(Modifier.fillMaxSize().then(leve(st)).fondIgor(autoradio = true)) {
                Stations(
                    st, guide(route), maintenant,
                    onGeste = { g -> etat.fermeFenetres(); vue.geste(GesteAutoradio.Trajet(g)) }, onFerme = { etat.fermeFenetres() },
                    chercheur = portes.geo, onCarburant = { vue.geste(GesteAutoradio.ChoisirCarburant(it)) },
                )
            }
        }
        etat.surLeTrajet?.let { s ->
            Box(Modifier.fillMaxSize().then(leve(s)).fondIgor(autoradio = true)) {
                work.igor.voiture.ecrans.route.FenetreSurLeTrajet(
                    s, onGeste = { g -> etat.fermeFenetres(); vue.geste(GesteAutoradio.Trajet(g)) }, onFerme = { etat.fermeFenetres() }, chercheur = portes.geo,
                )
            }
        }
        if (etat.etapes) {
            Box(Modifier.fillMaxSize().then(leve(etat.fenetreEtapes)).fondIgor(autoradio = true)) {
                work.igor.voiture.ecrans.route.FenetreEtapes(
                    route.etapes,
                    onGeste = { g -> vue.geste(GesteAutoradio.Trajet(g)) },
                    onAjouter = { etat.ouvreChercher(work.igor.voiture.guidage.SorteRecherche.Etape) }, onFerme = { etat.fermeFenetres() },
                )
            }
        }
        }
        CompositionLocalProvider(LocalFondFlou provides fondFlou) { etat.refus?.let { Refus(it) { etat.refus = null } } }
        etat.confirmation?.let { c ->
            Confirme(c, onNon = { etat.annule() }, onOui = { etat.confirme(voiture, horloge())?.let(portes::geste) })
        }
        // « Reprendre le trajet ? » et le bandeau « Trajet repris » : par-dessus tous les onglets et fenêtres, sous la voix.
        CompositionLocalProvider(LocalFondFlou provides fondFlou) { route.encartReprise?.let { e -> CoucheReprise(e) { portes.geste(GesteAutoradio.Reprise(it)) } } }
        // Parler à Igor : la zone du bas, l'écran sous sa vitre (croquis 170, V2b). Le doigt posé à côté ne touche rien
        // de ce qui est derrière.
        if (etat.parler) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = {})) { portes.Parler { etat.parler = false } }
        }
      }
        // Un message du téléphone lu à voix haute : par-dessus tout, de courtes indications seulement.
        message?.let { m ->
            CompositionLocalProvider(LocalFondFlou provides fondFlou) { EcranMessage(
                m, onOui = { portes.geste(GesteAutoradio.ReponseMessage(true)) }, onNon = { portes.geste(GesteAutoradio.ReponseMessage(false)) },
                onArreter = { portes.geste(GesteAutoradio.ArreterMessage) },
            ) }
        }
    }
}

/**
 * Le bandeau : l'œil, la voiture et son état, les onglets, ce qui attend, la météo, l'heure.
 *
 * La météo tient sur une ligne et se coupe proprement : de ses coupes ([Regles.coupesMeteo]) est montrée la plus longue
 * qui tient sans rien prendre à la gauche du bandeau (140 dp lui sont toujours laissés, comme avant). « · pluie vers
 * 15 h » n'apparaît donc que si la place le permet ; sinon « 12 °C · couvert » reste entier.
 */
@Composable
private fun Bandeau(v: Vue, meteo: String?, igor: SortieIgor) {
    val style = styleTexte(13, Couleurs.pale).copy(fontSize = 13.5.sp)
    val mesureur = rememberTextMeasurer()
    val densite = LocalDensity.current
    val (coupes, largeurs) = remember(meteo, densite) {
        val toutes = Regles.coupesMeteo(meteo).map { habilleMeteo(it) }
        val l = toutes.map { mesureur.measure(it, style, maxLines = 1, softWrap = false).size.width }
        // Une première coupe plus large que la place garantie : elle seule est montrée, finie par « … ».
        val une = l.isNotEmpty() && l.first() > with(densite) { METEO_MIN.roundToPx() }
        if (une) toutes.take(1) to l.take(1) else toutes to l
    }
    Layout(
        // « .c-haut » du croquis 172 : un reflet blanc de 4 % qui s'éteint vers le bas, 18 à gauche, 20 à droite.
        modifier = Modifier.fillMaxWidth().height(CIBLE).drawBehind {
            val h = HAUTEUR_BANDEAU.toPx()
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.04f), Color.Transparent), endY = h), size = Size(size.width, h))
            // « border-bottom: 1px solid var(--line) » : le reflet du fond se répète sous la bordure (4 % de blanc de plus), comme au croquis.
            drawRect(Color.White.copy(alpha = 0.112f), Offset(0f, h - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
        }.fondBandeauIgor(igor.bandeauRougi).padding(start = 18.dp, end = 20.dp),
        content = {
            // À gauche : l'œil, la voiture, les onglets ; l'état de la voiture prend la place qui reste, pas plus.
            Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                OeilIgor(igor, 28.dp) { v.geste(GesteAutoradio.OeilIgor) }
                Text("Igor", Modifier.padding(start = 10.dp), maxLines = 1, style = styleTexte(20, poids = FontWeight.Medium).copy(lineHeight = 24.sp))
                // Une bulle d'Igor, ou « Igor parle », prend la place de l'état de la voiture et des onglets le temps qu'il faut.
                if (igor.occupeBandeau()) {
                    BandeauIgor(igor, Modifier.weight(1f)) { v.geste(GesteAutoradio.BulleIgor) }
                } else {
                    val mot = listOf(v.reglages.vehicule, Regles.phraseBandeau(v.voiture), CarteVitesseRegles.motBandeau(v.voiture))
                        .filter { it.isNotEmpty() }.joinToString(Regles.SEPARATEUR)
                    // La pastille de la liaison : verte en lecture, ambre si elle est coupée, grise sinon.
                    val k = when (v.voiture.liaison) { EtatLiaison.Lecture -> Couleurs.vert; EtatLiaison.Coupee -> Couleurs.ambre; else -> Couleurs.sourd }
                    // « .c-et i » : une pastille de 7 à 14 de « Igor », son anneau de 3 autour ; le texte à 7 de la pastille.
                    Box(Modifier.padding(start = 11.dp).size(13.dp).drawBehind {
                        drawCircle(k.copy(alpha = 0.16f), radius = 6.5.dp.toPx())
                        drawCircle(k, radius = 3.5.dp.toPx())
                    })
                    Text(habilleMesures(mot), Modifier.padding(start = 4.dp).weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
                    Row(Modifier.padding(start = 12.dp).fillMaxHeight()) {
                        for (o in Onglet.entries) {
                            val choisi = v.etat.onglet == o && !v.etat.plus
                            val trait = Modifier.drawBehind {
                                // Le trait rouge sous l'onglet choisi.
                                if (choisi) drawRoundRect(
                                    Couleurs.rouge, Offset(10.dp.toPx(), HAUTEUR_BANDEAU.toPx() - 12.5.dp.toPx()), Size(size.width - 20.dp.toPx(), 2.5.dp.toPx()), CornerRadius(2.dp.toPx()),
                                )
                            }
                            Box(Modifier.fillMaxHeight().cible(o.nom) { v.etat.va(o) }.then(trait).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                Text(o.nom, maxLines = 1, style = styleTexte(15, if (choisi) Couleurs.texte else Couleurs.pale, FontWeight.Medium).copy(fontSize = 15.5.sp))
                            }
                        }
                    }
                }
            }
            // Hors ligne : dit, jamais bloquant. Ce qui attend part quand Igor répond.
            Row(verticalAlignment = Alignment.CenterVertically) {
                val horsLigne = v.lien != EtatLien.EnDirect || v.voiture.file.horsLigne
                if (horsLigne) {
                    Picto(Icone.HorsLigne, Couleurs.ambre, 18.dp)
                    Texte("hors ligne", 14, Couleurs.ambre, lignes = 1, modifier = Modifier.padding(start = 6.dp, end = 12.dp))
                } else if (v.voiture.file.enAttente > 0) {
                    Picto(Icone.Envoi, Couleurs.pale, 18.dp)
                    Texte("${v.voiture.file.enAttente}", 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 6.dp, end = 12.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (coupes.isNotEmpty()) {
                    Picto(Icone.Meteo, Couleurs.pale, METEO_PICTO)
                    if (coupes.size == 1) {
                        Text(coupes[0], Modifier.padding(start = METEO_ECART), maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
                    } else {
                        // Le texte entier, posé dans la largeur de la coupe choisie : ce qui dépasse n'est pas dessiné.
                        Box(Modifier.padding(start = METEO_ECART).clipToBounds()) {
                            Text(coupes.last(), Modifier.wrapContentWidth(Alignment.Start, unbounded = true), maxLines = 1, softWrap = false, style = style)
                        }
                    }
                }
            }
            Text(Textes.heure(v.maintenant, v.zone), Modifier.padding(start = 16.dp), maxLines = 1, style = styleChiffre(27).copy(letterSpacing = (-0.27f).sp))
        },
    ) { mesurables, c ->
        val (gauche, attente, bloc, heure) = mesurables
        val libre = c.copy(minWidth = 0, minHeight = 0)
        val pHeure = heure.measure(libre)
        val pAttente = attente.measure(libre)
        val reste = (c.maxWidth - pHeure.width - pAttente.width).coerceAtLeast(0)
        val marge = METEO_PICTO.roundToPx() + METEO_ECART.roundToPx()
        // Ce qui reste une fois la gauche servie en entier ; jamais moins que les 140 dp que la météo a toujours eus.
        val place = maxOf(reste - marge - gauche.maxIntrinsicWidth(c.maxHeight), METEO_MIN.roundToPx())
        val choix = Regles.coupeMeteo(largeurs, place)
        // Une seule coupe : la place, et « … » au bout s'il le faut. Plusieurs : la largeur exacte de celle qui est choisie.
        val texte = if (largeurs.size == 1) place else largeurs.getOrElse(choix) { 0 }
        val pBloc = bloc.measure(libre.copy(maxWidth = if (choix < 0) 0 else minOf(marge + texte, reste)))
        val pGauche = gauche.measure(libre.copy(minWidth = reste - pBloc.width, maxWidth = reste - pBloc.width))
        layout(c.maxWidth, c.maxHeight) {
            var x = 0
            for (p in listOf(pGauche, pAttente, pBloc, pHeure)) {
                // Centré dans les 57 du bandeau, au-dessus de son filet ; la gauche, haute de toute la cible (60), dépasse d'un rien en haut.
                p.placeRelative(x, Alignment.CenterVertically.align(p.height, HAUTEUR_BANDEAU.roundToPx() - 1.dp.roundToPx()))
                x += p.width
            }
        }
    }
}

/** Les mesures d'une phrase (« 88 °C », « 14,1 V ») en Rubik clair, le reste tel quel (« .c-et u » du croquis 172). */
internal fun habilleMesures(t: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    for (m in MESURE.findAll(t)) {
        append(t.substring(i, m.range.first))
        withStyle(SpanStyle(color = Couleurs.texte, fontFamily = Lettres.rubik)) { append(m.value) }
        i = m.range.last + 1
    }
    append(t.substring(i))
    // « .c-et » (gap de 7) : chaque mesure est détachée de ses voisins, l'espace qui la touche est élargi de 4.
    for (m in MESURE.findAll(t)) for (j in listOf(m.range.first - 1, m.range.last + 1)) {
        if (j in t.indices && t[j] == ' ') addStyle(SpanStyle(letterSpacing = 4.sp), j, j + 1)
    }
}

/** L'en-tête de la frise : tous ses nombres (« 27 », « 17:33 », « 9 °C ») en Rubik clair. */
internal fun habilleMesuresFrise(t: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    for (m in NOMBRE_FRISE.findAll(t)) {
        append(t.substring(i, m.range.first))
        withStyle(SpanStyle(color = Couleurs.texte, fontFamily = Lettres.rubik)) { append(m.value) }
        i = m.range.last + 1
    }
    append(t.substring(i))
}

private val NOMBRE_FRISE = Regex("""-?\d+(?:[,.:]\d+)?(?:\s?°C)?""")

private val MESURE = Regex("""-?\d+(?:[,.]\d+)?\u00A0?\s?(?:°C|V)(?![\p{L}])""")

/** La météo du bandeau : la température en Rubik clair (« 7° »), puis les mots en gris (« .c-me » du croquis 172). */
internal fun habilleMeteo(t: String): AnnotatedString {
    val m = TEMPERATURE.find(t) ?: return AnnotatedString(t)
    return buildAnnotatedString {
        withStyle(SpanStyle(color = Couleurs.texte, fontFamily = Lettres.rubik, fontSize = 16.sp)) { append(m.groupValues[1] + "°") }
        val suite = t.substring(m.range.last + 1)
        append(if (suite.startsWith(Regles.SEPARATEUR)) "  " + suite.removePrefix(Regles.SEPARATEUR) else suite)
    }
}

private val TEMPERATURE = Regex("""^(-?\d+)\s?°C""")

/** La hauteur visible du bandeau (croquis 172) ; ses cibles tactiles gardent [CIBLE]. */
internal val HAUTEUR_BANDEAU = 58.dp

private val METEO_PICTO = 20.dp
private val METEO_ECART = 7.dp
private val METEO_MIN = 140.dp

/** Le voile sous un panneau : le toucher ferme. */
@Composable
private fun Voile(nom: String, onFerme: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Couleurs.voile)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = nom, role = Role.Button, onClick = onFerme),
    )
}

@Composable
private fun Confirme(c: Confirmation, onNon: () -> Unit, onOui: () -> Unit) {
    Voile("Annuler", onNon)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.width(540.dp).relief(22.dp).padding(24.dp)) {
            Texte(c.titre, 26, poids = FontWeight.Light)
            Texte(c.detail, 16, Couleurs.pale, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bouton("Annuler", modifier = Modifier.weight(1f).height(CIBLE + 8.dp), onClick = onNon)
                val k: Color = if (c.geste is GesteAutoradio.Carnet || c.geste is GesteAutoradio.RecalerKm) Couleurs.vert else Couleurs.rouge
                Bouton(c.bouton, k = k, modifier = Modifier.weight(1f).height(CIBLE + 8.dp), onClick = onOui)
            }
        }
    }
}

/** Pourquoi un geste n'est pas parti : une bande en bas, qui s'en va seule. */
@Composable
private fun Refus(message: String, onFerme: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(bottom = 18.dp), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier.verreFlottant(16.dp, Couleurs.ambre)
                .cible("Fermer le message", onClick = onFerme).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Picto(Icone.Alerte, Couleurs.ambre, 22.dp)
            Texte(message, 18, modifier = Modifier.padding(start = 10.dp), lignes = 2)
        }
    }
}

/** Le contenu du panneau de la voix tel que le croquis le dessine : pour les captures, et pour une application qui n'a pas le sien. */
@Composable
fun PanneauParler(titre: String, sousTitre: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(work.igor.theme.Matiere.Autoradio.bosse).padding(start = 26.dp, end = 26.dp, top = 22.dp, bottom = 26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Oeil(64.dp)
        Column(Modifier.padding(start = 18.dp)) {
            Texte(titre, 24, poids = FontWeight.Light)
            if (sousTitre.isNotEmpty()) Texte(sousTitre, 16, Couleurs.pale)
        }
    }
}
