package work.igor.explorer.ecrans.sport.appli

import work.igor.theme.placeDeChoix
import work.igor.theme.PlacesChoix
import work.igor.theme.MatiereGlissante
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.ClientCarteSport
import work.igor.commun.explorer.MargesCadre
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.sport.OngletSport
import work.igor.commun.sport.montagne.SourceMontagne
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.sport.*
import work.igor.explorer.ecrans.sport.montagne.EtatMontagne
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.EcranExplorer

/**
 * Igor Sport, l'application (croquis 207, « la montagne ») : un seul relief, dessiné d'après les vraies altitudes, porte toutes
 * les pages ; il vole d'un parcours à l'autre. Le volet tiré vers le bas donne tout l'écran, à la vraie carte sur Carte et sur
 * une séance, à la montagne ailleurs. La carte reste composée dessous : elle ne se recharge pas d'un onglet à l'autre.
 *
 * [vueCarte] : le MapView de Mapbox dans l'application, un fond factice dans les captures.
 */
@Composable
fun AppliIgorSport(
    explorer: ExplorerEtat, appli: EtatAppliSport, ctx: ContexteExplorer, margeCoins: Dp = 12.dp, positionPermise: Boolean = true,
    regard: RegardSport = remember { RegardSport() }, vueCarte: @Composable () -> Unit,
) {
    val moteur = remember(appli, ctx) { MoteurAppliSport(appli, ctx.igor?.appliSport, ctx.carte) }
    LaunchedEffect(moteur) { moteur.charge() }
    // La carte des écrans sépare la ville du sport (CarteSportive), comme dans Explorer : Igor Sport s'ouvre en Sport.
    LaunchedEffect(ctx) { explorer.carte.mode.collect { ctx.carte.sport(it == ModeCarte.SPORT) } }
    // Une de mes séances touchée sur la carte : sa fiche (croquis 156).
    LaunchedEffect(moteur) {
        explorer.sport.seanceDemandee.collect { id -> if (id != null) { explorer.sport.seanceDemandee.value = null; regard.change(); moteur.ouvreId(id) } }
    }
    val portee = rememberCoroutineScope()
    val dossier = LocalContext.current.cacheDir
    val source = remember(ctx) { SourceMontagne(ctx.geo, java.io.File(dossier, "relief")) }
    val montagne = remember(source) { EtatMontagne(source) }
    val figee = work.igor.explorer.ecrans.sport.montagne.LocalMontagneFigee.current
    val pays = remember(source) { PaysSport(source, ctx.geo?.let { ClientCarteSport(it) }, figee?.departs) }
    val k = remember(explorer, appli, moteur, ctx, regard, montagne, positionPermise) { OutilsSport(explorer, appli, moteur, ctx, regard, montagne, portee, positionPermise) }

    val onglet by appli.onglet.collectAsState(); val ouverte by appli.ouverte.collectAsState(); val vue by appli.vueSeance.collectAsState()
    val sorties by appli.sortiesOuvertes.collectAsState(); val bilan by appli.bilanOuvert.collectAsState(); val resultat by explorer.course.resultat.collectAsState()
    val parcours by appli.parcours.vue.collectAsState()
    val seance = onglet == OngletSport.SEANCES && ouverte != null
    // La lueur du fond (croquis 177) : la couleur de la séance ouverte ou de la discipline choisie ; rien sinon.
    val filtreLueur by appli.filtre.collectAsState()
    work.igor.theme.LueursDuFond(couleurLueurSport(ouverte?.resume, filtreLueur)?.let { work.igor.theme.lueurDe(it, work.igor.commun.theme.LueursFond.SPORT) }, null)
    LaunchedEffect(seance) { explorer.sport.epure.value = seance }
    // Quitter la carte ferme ce qui y était choisi (croquis 178).
    LaunchedEffect(onglet) { if (onglet != OngletSport.CARTE) explorer.sport.ferme() }
    // Une fois la séance ouverte ou refermée, la relecture et le point promené s'arrêtent.
    LaunchedEffect(ouverte?.resume?.id) { regard.arrete() }
    // La séance sur la vraie carte (croquis 164, planche C) : bornes, portion choisie, relecture.
    val carteSeance by appli.carteSeance.collectAsState()
    val cs = carteSeance.takeIf { seance }
    if (cs != null) SuiviSeanceSurCarte(explorer, moteur, cs)
    // Le volet qui revient cache la carte : sa relecture s'arrête avec elle.
    LaunchedEffect(regard.place) { if (regard.place != PlaceVolet.RABATTU && !montagne.impossible && appli.carteSeance.value?.survolActif == true) moteur.arreteRelecture() }
    val moteurSorties = moteurDesSorties(appli, ctx, explorer); val moteurParcours = moteurDesParcours(appli, ctx, explorer)

    // Le flou de la carte derrière ce qui flotte dessus : le même reflet, placé sur la boîte de la carte.
    val pose = remember(ctx.carte) { work.igor.explorer.ecrans.ui.PoseReflet(ctx.carte.reflet) }
    val reglages by explorer.carte.reglages.collectAsState(); val en3d by explorer.carte.en3d.collectAsState()
    val fin = resultat; val o = ouverte
    CompositionLocalProvider(work.igor.explorer.ecrans.ui.LocalRefletCarte provides pose) {
        val page = when {
            fin != null -> pageFin(k, fin)
            onglet == OngletSport.CARTE -> pageCarte(k, pays)
            onglet == OngletSport.SEANCES -> if (o != null) pageSeance(k, o) else pageSeances(k)
            onglet == OngletSport.CASIER -> pageCasier(k)
            onglet == OngletSport.COLLECTION -> pageCollection(k)
            sorties -> pageSorties(k, moteurSorties, pays)
            bilan -> pageBilan(k)
            parcours == VueParcours.CREER -> pageCreer(k, moteurParcours)
            parcours == VueParcours.BOUCLES -> pageBoucles(k, moteurParcours)
            else -> pageAccueil(k, pays)
        }
        CadreSport(page, montagne, regard.place, { regard.place = it }, plat = !en3d, niveaux = reglages.courbesSport, bas = {
            BarreOnglets(onglet) { n ->
                regard.change(); explorer.course.resultat.value = null
                appli.sortiesOuvertes.value = false; appli.sortieVue.value = null; appli.bilanOuvert.value = false
                moteurParcours.abandonne(); appli.parcours.vue.value = VueParcours.FERMEE
                if (appli.ouverte.value != null) moteur.efface()
                appli.onglet.value = n
            }
        }, dessus = { c ->
            val laCarte = page.surLaCarte(regard.place, montagne.impossible)
            val hautVolet = if (c.deplie) c.hauteur - c.nav else c.place(regard.place, page)
            LaunchedEffect(c, laCarte) {
                // La place libre pour cadrer un tracé sur la carte : sous l'en-tête, au-dessus du volet rabattu.
                val bas = (c.hauteur - if (c.deplie) c.hauteur - c.nav else c.volet(690f)).toInt()
                explorer.sport.hauteurFeuille.value = bas
                val marges = MargesCadre(120, 76, bas + 24, 40)
                if (marges != appli.margesSeance.value) appli.margesSeance.value = marges
                if (laCarte && appli.ouverte.value != null && appli.carteSeance.value?.survolActif != true) moteur.recadre()
            }
            // Les sentiers, les pistes et les départs viennent d'OpenStreetMap : l'attribution reste visible sur la carte.
            if (laCarte && page.pleine == null && regard.place != PlaceVolet.MONTE) AttributionOsm(Modifier.align(Alignment.TopEnd).padding(top = (hautVolet - 20f).coerceAtLeast(0f).dp, end = 8.dp))
            DessusDeSport(k, c, moteurSorties, cs)
        }) {
            Box(Modifier.fillMaxSize().onGloballyPositioned { pose.origine = it.positionInRoot() }) { EcranExplorer(explorer, ctx, margeCoins, positionPermise, vueCarte) }
        }
    }

    // Le retour défait une chose à la fois ; le dernier posé passe devant.
    val casOuvert = onglet != OngletSport.ACCUEIL || ouverte != null || bilan || sorties || parcours != VueParcours.FERMEE || fin != null
    BackHandler(enabled = casOuvert) {
        when {
            fin != null -> explorer.course.resultat.value = null
            ouverte != null -> { regard.change(); moteur.efface() }
            bilan -> { regard.change(); appli.bilanOuvert.value = false }
            // Sur la carte, la page Sorties attend derrière : quitter la carte y ramène.
            sorties && onglet == OngletSport.ACCUEIL -> { regard.change(); appli.sortiesOuvertes.value = false }
            parcours != VueParcours.FERMEE && onglet == OngletSport.ACCUEIL -> { regard.change(); moteurParcours.abandonne(); appli.parcours.recule() }
            else -> k.va(OngletSport.ACCUEIL)
        }
    }
    val choix by explorer.sport.choix.collectAsState(); val station by explorer.sport.ski.choisie.collectAsState()
    val depart by explorer.sport.ski.depart.collectAsState(); val pistes by explorer.sport.ski.listeOuverte.collectAsState()
    BackHandler(enabled = fin == null && onglet == OngletSport.CARTE && (choix != null || station != null)) { explorer.retour() }
    // Une sortie (ou une station) ouverte depuis la liste : la fermer y ramène, à la même place.
    val sortieVue by appli.sortieVue.collectAsState()
    val surLaSortie = sortieVue != null && if (choix != null) choix?.id == sortieVue else station?.id == sortieVue && depart == null && !pistes
    BackHandler(enabled = fin == null && onglet == OngletSport.CARTE && (sorties || parcours != VueParcours.FERMEE) && surLaSortie) {
        appli.sortieVue.value = null; explorer.sport.fermeTout(); k.va(OngletSport.ACCUEIL)
    }
    // La liste des départs se referme sur la carte ; le tracé montré sur la carte revient à sa fiche, la séance à sa montagne.
    BackHandler(enabled = fin == null && onglet == OngletSport.CARTE && choix == null && regard.place != PlaceVolet.RABATTU) { regard.place = PlaceVolet.RABATTU }
    BackHandler(enabled = regard.place == PlaceVolet.RABATTU && (seance || onglet == OngletSport.CARTE && choix != null)) { regard.place = PlaceVolet.POSE }
    BackHandler(enabled = regard.jeu) { regard.arrete() }
    BackHandler(enabled = cs?.portionChoisie != null) { moteur.choisisPortion(null) }
    BackHandler(enabled = cs?.survolActif == true) { moteur.arreteRelecture() }
    BackHandler(enabled = seance && vue != VueSeance.FICHE) { appli.vueSeance.value = VueSeance.FICHE }
    BackHandler(enabled = regard.dessus != DessusSport.RIEN) { regard.dessus = DessusSport.RIEN }
}

/** Les cinq onglets du bas (croquis 207) : une plaque de nuit ; l'onglet choisi en orange, sous son trait qui luit. */
@Composable
fun BarreOnglets(choisi: OngletSport, onOnglet: (OngletSport) -> Unit) {
    val places = remember { PlacesChoix() }
    Box(Modifier.fillMaxWidth().drawBehind { ombreBoite(Color(0x99080C16), 0f, -8.dp.toPx(), 22.dp.toPx(), 0f, 0f) }
        .background(Brush.verticalGradient(listOf(Color(0xFF1C273D), Color(0xFF131A2A)))).windowInsetsPadding(WindowInsets.navigationBars).height(70.dp)) {
        // Le trait qui luit glisse d'un onglet à l'autre.
        MatiereGlissante(places, choisi.ordinal, OngletSport.entries.size) {
            Box(Modifier.align(Alignment.TopCenter).size(28.dp, 3.dp).drawBehind { ombreBoite(TenueSport.orange, 0f, 0f, 12.dp.toPx(), 0f, 2.dp.toPx()) }.clip(RoundedCornerShape(2.dp)).background(TenueSport.orange))
        }
        Row(Modifier.fillMaxWidth()) {
        for (o in OngletSport.entries) {
            val oui = o == choisi
            val c by animateColorAsState(if (oui) TenueSport.orange else TenueSport.sourd, tween(250), label = "onglet")
            Box(Modifier.weight(1f).placeDeChoix(places, o.ordinal).fillMaxHeight().clickable(role = Role.Tab) { onOnglet(o) }.semantics { selected = oui }, contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    PictoSport(when (o) { OngletSport.ACCUEIL -> "maison"; OngletSport.SEANCES -> "recents"; else -> o.picto }, c, 20.dp)
                    TitreSport(o.titre, c, 12.5.sp, lignes = 1, espace = 0.01.em)
                }
            }
        }
        }
    }
}

/** Le titre d'une page entière (ajouter, un objet, un set) : grand, italique. */
@Composable
fun TitrePage(t: String, modifier: Modifier = Modifier, droite: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 19.dp, bottom = 17.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        TitreSport(t, TenueSport.texte, 34.sp, Modifier.weight(1f), lignes = 1, espace = 0.012.em)
        droite()
    }
}
