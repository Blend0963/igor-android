package work.igor.explorer.ecrans.sport.appli

import work.igor.theme.defileSansCouper
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.SorteMontagne
import work.igor.commun.explorer.accesMin
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.Record
import work.igor.commun.sport.LigneSeance
import work.igor.commun.sport.OngletSport
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.sport.PanneauSurvol
import work.igor.explorer.ecrans.etat.MoteurIgorSport
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.sport.*
import work.igor.theme.Matiere
import work.igor.theme.verre
import androidx.compose.ui.unit.em

/**
 * Igor Sport, l'application (croquis 149) : la carte Sport du croquis 148 et quatre pages autour, cinq onglets en bas.
 * La carte reste composée sous les pages (elle ne se recharge pas d'un onglet à l'autre). Une séance ouverte montre la
 * carte seule et sa fiche : en dessous sur un téléphone plié, à droite quand il est ouvert (planche D).
 *
 * [vueCarte] : le MapView de Mapbox dans l'application, un fond factice dans les captures.
 */
@Composable
fun AppliIgorSport(
    explorer: ExplorerEtat, appli: EtatAppliSport, ctx: ContexteExplorer, margeCoins: Dp = 12.dp, positionPermise: Boolean = true,
    vueCarte: @Composable () -> Unit,
) {
    val moteur = remember(appli, ctx) { MoteurAppliSport(appli, ctx.igor?.appliSport, ctx.carte) }
    LaunchedEffect(moteur) { moteur.charge() }
    // La carte des écrans sépare la ville du sport (CarteSportive), comme dans Explorer : Igor Sport s'ouvre en Sport.
    LaunchedEffect(ctx) { explorer.carte.mode.collect { ctx.carte.sport(it == work.igor.commun.explorer.ModeCarte.SPORT) } }
    // Une de mes séances touchée sur la carte : sa fiche (croquis 156).
    LaunchedEffect(moteur) {
        explorer.sport.seanceDemandee.collect { id -> if (id != null) { explorer.sport.seanceDemandee.value = null; moteur.ouvreId(id) } }
    }
    val onglet by appli.onglet.collectAsState()
    val ouverte by appli.ouverte.collectAsState()
    val seance = onglet == OngletSport.SEANCES && ouverte != null
    // La lueur du fond (croquis 177) : la couleur de la séance ouverte ou de la discipline choisie ; rien sinon.
    val filtreLueur by appli.filtre.collectAsState()
    work.igor.theme.LueursDuFond(couleurLueurSport(ouverte?.resume, filtreLueur)?.let { work.igor.theme.lueurDe(it, work.igor.commun.theme.LueursFond.SPORT) }, null)
    val sorties by appli.sortiesOuvertes.collectAsState()
    val vue by appli.vueSeance.collectAsState()
    val bilan by appli.bilanOuvert.collectAsState()
    LaunchedEffect(seance) { explorer.sport.epure.value = seance }
    // Quitter la carte ferme ce qui y était choisi (croquis 178).
    LaunchedEffect(onglet) { if (onglet != OngletSport.CARTE) explorer.sport.ferme() }
    // La séance sur la même carte (croquis 164, planche C) : bornes, portion choisie, relecture.
    val carteSeance by appli.carteSeance.collectAsState()
    val cs = carteSeance.takeIf { seance }
    if (cs != null) SuiviSeanceSurCarte(explorer, moteur, cs)
    val relecture = cs?.survolActif == true
    BackHandler(enabled = onglet != OngletSport.ACCUEIL || ouverte != null || bilan || sorties) {
        when {
            relecture -> moteur.arreteRelecture()
            cs?.portionChoisie != null -> moteur.choisisPortion(null)
            ouverte != null && vue != VueSeance.FICHE -> appli.vueSeance.value = VueSeance.FICHE
            ouverte != null -> moteur.efface()
            bilan -> appli.bilanOuvert.value = false
            // Sur la carte, la page Sorties attend derrière : quitter la carte y ramène.
            sorties && onglet == OngletSport.ACCUEIL -> appli.sortiesOuvertes.value = false
            else -> appli.onglet.value = OngletSport.ACCUEIL
        }
    }
    // Le flou de la carte derrière ce qui flotte dessus hors d'EcranExplorer (l'en-tête et les boutons d'une séance, la
    // relecture) : le même reflet, placé sur la boîte de la carte.
    val pose = remember(ctx.carte) { work.igor.explorer.ecrans.ui.PoseReflet(ctx.carte.reflet) }
    androidx.compose.runtime.CompositionLocalProvider(work.igor.explorer.ecrans.ui.LocalRefletCarte provides pose) {
    BoxWithConstraints(Modifier.fillMaxSize().fondSport()) {
        val large = maxWidth > 600.dp
        // Les pages ne couvrent que le haut de l'écran : leurs lueurs se placent sur l'écran entier, et passent sous la barre.
        val ecranPx = constraints.maxHeight
        Column(Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // La place libre pour cadrer une séance : sous l'en-tête, au-dessus du volet (à son cran) au téléphone.
                val hautDp = maxHeight.value.toInt()
                val cran by appli.cranSeance.collectAsState()
                LaunchedEffect(hautDp, large, cran) {
                    val marges = CransFiche.marges(cran, hautDp, large)
                    if (marges != appli.margesSeance.value) {
                        appli.margesSeance.value = marges
                        if (appli.ouverte.value != null) moteur.recadre()
                    }
                }
                // La carte : toute la largeur, sauf une séance ouverte sur un écran large (la moitié gauche, planche D).
                Box(Modifier.fillMaxHeight().fillMaxWidth(if (seance && large) 0.5f else 1f).onGloballyPositioned { pose.origine = it.positionInRoot() }) {
                    EcranExplorer(explorer, ctx, margeCoins, positionPermise, vueCarte)
                    if (seance) ouverte?.let { o -> EnTeteSeance(appli, moteur, o, Modifier.align(Alignment.TopStart)) }
                    if (seance && vue == VueSeance.FICHE) BoutonsSeance(explorer, moteur, cs, Modifier.align(Alignment.TopEnd).padding(top = 112.dp, end = 14.dp))
                    // Les sentiers, pistes et départs viennent d'OpenStreetMap : l'attribution reste visible sur la carte.
                    if (onglet == OngletSport.CARTE || (seance && large)) AttributionOsm(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 2.dp))
                    // La relecture sur un écran large : son panneau sous la carte, la fiche reste à droite.
                    if (relecture && large && vue == VueSeance.FICHE) cs?.let { e ->
                        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) { PanneauSurvol(e, basSysteme = false) { moteur.imageRelecture(e) } }
                    }
                }
                // Les changements d'écran glissent et se fondent (planche D) : ce qui est montré suit la clé de l'écran, pas
                // l'état du moment (l'écran qui s'en va reste lui-même pendant le fondu).
                val ecran = EcranSport(
                    when {
                        seance && vue != VueSeance.FICHE -> SorteEcran.SEANCE_PAGE
                        seance && large -> SorteEcran.SEANCE_LARGE
                        seance -> SorteEcran.SEANCE_VOLET
                        onglet == OngletSport.CARTE -> SorteEcran.CARTE
                        else -> SorteEcran.PAGE
                    },
                    onglet, vue, sorties, bilan,
                )
                val reduites = !android.animation.ValueAnimator.areAnimatorsEnabled()
                val disponible = maxHeight
                androidx.compose.animation.AnimatedContent(ecran, Modifier.fillMaxSize(), transitionSpec = { transitionEcran(reduites) }, label = "ecran") { e ->
                  Box(Modifier.fillMaxSize()) {
                    when (e.sorte) {
                        // Les courbes et le renommage d'une séance : en pleine page, par-dessus la carte.
                        SorteEcran.SEANCE_PAGE -> ouverte?.let { o ->
                            Box(Modifier.fillMaxSize().fondSport { ecranPx }.windowInsetsPadding(WindowInsets.statusBars)) {
                                if (e.vue == VueSeance.COURBES) PageCourbes(appli, o) else PageRenommer(appli, moteur, o)
                            }
                        }
                        SorteEcran.SEANCE_LARGE -> ouverte?.let { o ->
                            Box(Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.5f).fillMaxHeight().fondSport { ecranPx }.windowInsetsPadding(WindowInsets.statusBars)) {
                                FicheSeance(appli, moteur, explorer, ctx, o)
                            }
                        }
                        SorteEcran.SEANCE_VOLET -> ouverte?.let { o ->
                            val survol by appli.survol.collectAsState()
                            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                                AttributionOsm(Modifier.align(Alignment.End).padding(end = 8.dp, bottom = 2.dp))
                                when {
                                    // La relecture (▶) : pause, curseur et vitesses à la place du volet.
                                    relecture -> cs?.let { c -> PanneauSurvol(c, basSysteme = false) { moteur.imageRelecture(c) } }
                                    // Le volet s'ouvre bas et se tire par crans, ou monte en faisant défiler, jusque sous l'en-tête.
                                    !survol -> FicheQuiMonte(disponible, cran, { appli.cranSeance.value = it }) {
                                        FicheSeance(appli, moteur, explorer, ctx, o)
                                    }
                                }
                            }
                        }
                        SorteEcran.CARTE -> Unit
                        SorteEcran.PAGE -> Box(Modifier.fillMaxSize().fondSport { ecranPx }.windowInsetsPadding(WindowInsets.statusBars)) {
                            when (e.onglet) {
                                OngletSport.ACCUEIL -> when {
                                    e.sorties -> PageSorties(appli, ctx, explorer) { appli.sortiesOuvertes.value = false }
                                    e.bilan -> PageBilan(appli, moteur)
                                    else -> PageAccueil(appli, moteur, explorer, ctx.igor != null)
                                }
                                OngletSport.SEANCES -> PageSeances(appli, moteur, ctx)
                                OngletSport.CASIER -> PageCasier(appli, moteur, ctx)
                                OngletSport.COLLECTION -> PageCollection(appli, moteur, explorer)
                                OngletSport.CARTE -> Unit
                            }
                        }
                    }
                  }
                }
            }
            BarreOnglets(onglet) { o -> appli.sortiesOuvertes.value = false; appli.sortieVue.value = null; appli.bilanOuvert.value = false; if (o != OngletSport.SEANCES && appli.ouverte.value != null) moteur.efface(); appli.onglet.value = o }
        }
    }
    }
    // Une sortie (ou une station) ouverte depuis la liste : la fermer y ramène, à la même place. Posé en dernier, il passe
    // avant le retour de la carte.
    val sortieVue by appli.sortieVue.collectAsState()
    val choix by explorer.sport.choix.collectAsState()
    val station by explorer.sport.ski.choisie.collectAsState()
    val depart by explorer.sport.ski.depart.collectAsState()
    val pistes by explorer.sport.ski.listeOuverte.collectAsState()
    val legende by explorer.sport.legende.collectAsState()
    val surLaSortie = sortieVue != null && if (choix != null) choix?.id == sortieVue else station?.id == sortieVue && depart == null && !pistes
    BackHandler(enabled = onglet == OngletSport.CARTE && sorties && surLaSortie && !legende) {
        if (explorer.sport.ficheComplete.value) explorer.sport.ficheComplete.value = false
        else {
            appli.sortieVue.value = null
            explorer.sport.fermeTout()
            appli.onglet.value = OngletSport.ACCUEIL
        }
    }
}

/** Les cinq onglets du bas (planche G) : une plaque de verre opaque, son reflet en haut ; l'onglet choisi en orange, sous son trait. */
@Composable
fun BarreOnglets(choisi: OngletSport, onOnglet: (OngletSport) -> Unit) {
    Row(Modifier.fillMaxWidth().barreDeVerre()
        .windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 6.dp).padding(bottom = 6.dp).height(70.dp)) {
        for (o in OngletSport.entries) {
            val oui = o == choisi
            val c = if (oui) TenueSport.orange else TenueSport.sourd
            Box(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { onOnglet(o) }.semantics { selected = oui }, contentAlignment = Alignment.Center) {
                if (oui) Box(Modifier.align(Alignment.TopCenter).size(26.dp, 2.5.dp).clip(RoundedCornerShape(2.dp)).background(TenueSport.orange))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PictoSport(o.picto, c, 22.dp)
                    TitreSport(o.titre, c, 11.5.sp, Modifier.padding(top = 6.dp), lignes = 1, espace = 0.08.em)
                }
            }
        }
    }
}

/** Le titre d'une page : « IGOR SPORT », « SÉANCES »… en grand italique (34 sp, 44 dp de haut au moins). */
@Composable
fun TitrePage(t: String, modifier: Modifier = Modifier, droite: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 19.dp, bottom = 17.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        TitreSport(t, TenueSport.texte, 34.sp, Modifier.weight(1f), lignes = 1, espace = 0.012.em)
        droite()
    }
}

/* ----- Accueil (planche G) ----- */

@Composable
private fun PageAccueil(appli: EtatAppliSport, moteur: MoteurAppliSport, explorer: ExplorerEtat, appaire: Boolean) {
    val s = explorer.sport
    val donnees by s.donnees.collectAsState()
    val departs by s.departs.collectAsState()
    val seances by appli.seances.collectAsState()
    val collection by appli.collection.collectAsState()
    val territoire by appli.territoire.collectAsState()
    val avis by appli.avis.collectAsState()
    val portee = rememberCoroutineScope()
    val maintenant = remember(donnees) { s.horloge() }
    val invitation = remember(donnees, departs) { MoteurIgorSport.invitation(donnees, departs.firstOrNull(), maintenant) }
    Column(Modifier.fillMaxSize().defileSansCouper().padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 19.dp, bottom = 17.dp), verticalAlignment = Alignment.CenterVertically) {
            TitreSport("Igor ", TenueSport.texte, 34.sp, espace = 0.012.em)
            TitreSport("Sport", TenueSport.orange, 34.sp, Modifier.weight(1f), espace = 0.012.em)
            Box(Modifier.size(44.dp).reliefSport(22.dp, doux = true), contentAlignment = Alignment.Center) { OeilSport(24.dp) }
        }
        val col = Modifier.padding(horizontal = 20.dp)
        // Le mot d'Igor, signé par son œil ; l'orange reste à « Trouver une sortie ».
        invitation?.let { t ->
            Row(col.padding(bottom = 12.dp).fillMaxWidth().verreSport(20.dp)
                .clickable(role = Role.Button) { departs.firstOrNull()?.let { d -> s.choisis(d); appli.onglet.value = OngletSport.CARTE } }
                .padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 14.dp)) {
                OeilSport(22.dp, Modifier.padding(top = 1.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    TitreSport("Igor · on y va ?", TenueSport.pale, 13.sp, espace = 0.1.em)
                    Courant(t, TenueSport.texte, 14.5.sp, Modifier.padding(top = 3.dp))
                }
            }
        }
        avis?.let { a -> Courant(a, TenueSport.pale, 14.sp, col.padding(bottom = 12.dp)) }
        if (appaire) EntreeSorties(col.fillMaxWidth()) { appli.sortiesOuvertes.value = true }
        // Les tuiles côte à côte ont la même hauteur (retour du 20 décembre).
        Row(col.padding(top = 12.dp).fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            (collection ?: donnees?.collection)?.let { c -> TuileSaison(c, Modifier.weight(1f).fillMaxHeight()) { appli.onglet.value = OngletSport.COLLECTION } }
            (territoire ?: donnees?.territoire)?.let { t ->
                Panneau(Modifier.weight(1f).fillMaxHeight(), onClick = { appli.ongletCollection.value = OngletCollection.TERRITOIRE; appli.onglet.value = OngletSport.COLLECTION }) {
                    Column {
                        Etiquette("Territoire", picto = "terrain")
                        GrandChiffre(LigneSeance.nombre(t.pct, 0), "%")
                        JaugeFine((t.pct / 100).toFloat(), couleur = TenueSport.sarcelle)
                        // Les sentiers se lisent en fond chez igor-geo (OpenStreetMap, carré par carré) : on le dit au lieu de « 0 / 0 ».
                        Courant(if (t.enCours && t.sentiers == 0) "sentiers en lecture…" else "${t.parcourues} / ${t.sentiers} cases" + if (t.enCours) " · suite en lecture" else "",
                            TenueSport.sourd, 12.sp, Modifier.padding(top = 8.5.dp, bottom = 1.5.dp), lignes = 2)
                    }
                }
            }
        }
        seances?.firstOrNull()?.let { r ->
            Section("Dernière séance", col)
            LigneDeSeance(r, false, col) { appli.onglet.value = OngletSport.SEANCES; portee.launch { moteur.ouvre(r) } }
        }
        // Le bilan de l'année (repris de l'ancien onglet Sport).
        if (appaire) Panneau(col.fillMaxWidth().padding(top = 12.dp), onClick = { appli.bilanOuvert.value = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TitreSport("Bilan ${java.time.Year.now().value}", TenueSport.texte, 19.sp)
                    Courant("Distance, montée, séances, records et défis de l'année", TenueSport.pale, 13.sp, Modifier.padding(top = 4.dp))
                }
                PictoSport("chevron-right", TenueSport.sourd, 18.dp)
            }
        }
        if (departs.isNotEmpty()) {
            Section("Près de vous", col)
            Row(col.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (d in departs.take(2)) CarteProche(d, Modifier.weight(1f).fillMaxHeight()) { s.choisis(d); appli.onglet.value = OngletSport.CARTE }
                if (departs.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        // Les courbes de niveau de la carte Sport (croquis 178, planche C) : éteintes, l'ombrage suffit ; remises ici.
        val reglages by explorer.carte.reglages.collectAsState()
        Panneau(col.fillMaxWidth().padding(top = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TitreSport("Courbes de niveau", TenueSport.texte, 19.sp)
                    Courant("Sur la carte, une sur cinq, très pâles", TenueSport.pale, 13.sp, Modifier.padding(top = 4.dp))
                }
                InterrupteurSport(reglages.courbesSport, "Courbes de niveau", explorer.carte::courbesSport)
            }
        }
        if (!appaire) Courant("Ouvrez d'abord Igor pour appairer ce téléphone.", TenueSport.pale, 14.sp, col.padding(top = 16.dp))
    }
}

/** Le grand chiffre d'une carte (Rubik fin, 36 sp) et ce qui le suit, en petit. */
@Composable
internal fun GrandChiffre(valeur: String, suite: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 4.5.dp, bottom = 7.dp), verticalAlignment = Alignment.Bottom) {
        Chiffre(valeur, 36.sp, TenueSport.texte, poids = androidx.compose.ui.text.font.FontWeight.Light, serre = true, interligne = 1f, aligne = true)
        suite?.let { Courant(it, TenueSport.pale, 14.sp, Modifier.padding(start = 5.5.dp, bottom = 6.dp), lignes = 1) }
    }
}

@Composable
private fun TuileSaison(c: CollectionSommets, modifier: Modifier, onClick: () -> Unit) {
    Panneau(modifier, onClick = onClick) {
        Column {
            Etiquette("Saison ${java.time.Year.now().value}", picto = "medaille")
            GrandChiffre("${c.saison}", c.objectif?.let { "/ $it" })
            c.objectif?.let { o -> JaugeFine(c.saison.toFloat() / o.coerceAtLeast(1)) }
            Courant("sommets cette saison", TenueSport.sourd, 12.sp, Modifier.padding(top = 8.5.dp, bottom = 1.5.dp), lignes = 1)
        }
    }
}

@Composable
private fun CarteProche(d: DepartCourse, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.verreSport(22.dp).clickable(role = Role.Button, onClick = onClick).padding(start = 15.dp, end = 15.dp, top = 15.dp, bottom = 16.5.dp)) {
        Column {
            Etiquette(d.sport.nom + (d.eloignementKm?.let { " · ≈ ${accesMin(it)} min" } ?: ""), couleur = TenueSport.orangeClair, picto = d.sport.picto, teintePicto = TenueSport.orange)
            TitreSport(d.nom, TenueSport.texte, 19.sp, Modifier.padding(top = 6.dp), lignes = 2)
            Courant(listOfNotNull("${LigneSeance.nombre(d.distanceKm)} km", d.monteeM?.takeIf { it >= 1 }?.let { "D+ ${LigneSeance.milliers(it.toInt())} m" },
                if (d.boucle) "boucle" else null).joinToString(" · "), TenueSport.pale, 12.5.sp, Modifier.padding(top = 4.5.dp), lignes = 1)
        }
    }
}

/* ----- Collection (planche F) ----- */

@Composable
private fun PageCollection(appli: EtatAppliSport, moteur: MoteurAppliSport, explorer: ExplorerEtat) {
    val onglet by appli.ongletCollection.collectAsState()
    val collection by appli.collection.collectAsState()
    val territoire by appli.territoire.collectAsState()
    val records by appli.records.collectAsState()
    val lieux by explorer.sport.lieux.collectAsState()
    val portee = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TitrePage("Collection")
        Row(Modifier.coupe().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp)) {
            for (o in OngletCollection.entries) PuceSport(o.titre, o == onglet) { appli.ongletCollection.value = o }
        }
        Column(Modifier.fillMaxSize().defileSansCouper().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 12.dp)) {
            when (onglet) {
                OngletCollection.SOMMETS -> {
                    val c = collection
                    if (c == null) TexteCourant("La collection se lit au cœur d'Igor…")
                    else {
                        Panneau(Modifier.fillMaxWidth()) {
                            Column {
                                Etiquette("Saison ${java.time.Year.now().value}" + (c.objectif?.let { " · objectif $it" } ?: ""))
                                GrandChiffre("${c.saison}", "sommets · ${c.total} en tout")
                                c.objectif?.let { o -> JaugeFine(c.saison.toFloat() / o.coerceAtLeast(1)) }
                                // L'objectif se règle ici (planche G) : par 5, de 5 à 1 000 ; « − » à 5 le retire.
                                Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(1.dp).background(TenueSport.filet))
                                Row(Modifier.padding(top = 12.dp).cibleDebordante(40.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Etiquette("Objectif", Modifier.weight(1f))
                                    RondObjectif("minus", "Baisser l'objectif") { portee.launch { moteur.objectif(c.objectif?.let { if (it <= 5) null else it - 5 }) } }
                                    Box(Modifier.widthIn(min = 54.dp), contentAlignment = Alignment.Center) { Chiffre(c.objectif?.toString() ?: "aucun", 20.sp) }
                                    RondObjectif("plus", "Monter l'objectif") { portee.launch { moteur.objectif(((c.objectif ?: 0) + 5).coerceAtMost(1000)) } }
                                }
                            }
                        }
                        // Les sommets atteints : médaillon ambre ; ceux d'alentour (OSM, carte Sport) en pointillé, à gravir.
                        val atteints = c.sommets.sortedByDescending { it.debut }
                        val ids = atteints.map { it.id }.toSet()
                        val autour = lieux.filter { it.sorte == SorteMontagne.SOMMET && it.id !in ids && !it.nom.isNullOrBlank() }.take(9)
                        val cases = atteints.map { Triple(it.nom, it.alt, true) } + autour.map { Triple(it.nom!!, it.alt, false) }
                        if (cases.isEmpty()) Courant("Aucun sommet pour l'instant : une séance qui passe à moins de 60 m d'un sommet le gagne.", TenueSport.pale, 14.sp, Modifier.padding(top = 12.dp))
                        for ((rang, ligne) in cases.chunked(3).withIndex()) Row(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((nom, alt, gagne) in ligne) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Piece(66.dp, gagne)
                                TitreSport(nom, if (gagne) TenueSport.texte else TenueSport.sourd, 15.sp, Modifier.padding(top = 10.dp), lignes = 1)
                                alt?.let { Chiffre("${LigneSeance.milliers(it)} m", 12.5.sp, if (gagne) TenueSport.pale else TenueSport.sourd, Modifier.padding(top = 2.dp), interligne = 1.2f) }
                            }
                            repeat(3 - ligne.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                OngletCollection.TERRITOIRE -> {
                    val t = territoire
                    if (t == null) TexteCourant("Le territoire se compte autour de la maison : il faut sa position dans Igor.")
                    else Panneau(Modifier.fillMaxWidth()) {
                        Column {
                            Etiquette("Territoire · ${t.rayonKm} km autour de la maison")
                            GrandChiffre(LigneSeance.nombre(t.pct, 0), "%")
                            JaugeFine((t.pct / 100).toFloat(), couleur = TenueSport.sarcelle)
                            Courant("${t.parcourues} cases de ${t.celluleM} m parcourues sur ${t.sentiers} qui ont un sentier.", TenueSport.pale, 13.sp, Modifier.padding(top = 10.dp))
                            BoutonSport("Voir sur la carte", Modifier.fillMaxWidth().padding(top = 14.dp)) { appli.onglet.value = OngletSport.CARTE }
                        }
                    }
                }
                OngletCollection.RECORDS -> {
                    if (records.isEmpty()) TexteCourant("Les records sont ceux que la montre a enregistrés ; aucun pour l'instant.")
                    for (r in records) CarteRecord(r)
                }
                OngletCollection.PISTES -> OngletPistes(collection)
            }
        }
    }
}

@Composable
private fun CarteRecord(r: Record) {
    Panneau(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column {
            TitreSport(nomSport(r.sport, null), TenueSport.texte, 19.sp)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                r.distanceM?.let { TuileChiffre("Plus longue", LigneSeance.km(it.valeur), Modifier.weight(1f)) }
                r.dPlus?.let { TuileChiffre("Plus grand D+", "${LigneSeance.milliers(it.valeur.toInt())} m", Modifier.weight(1f)) }
                r.dureeS?.let { TuileChiffre("Durée max", LigneSeance.duree(it.valeur.toInt()), Modifier.weight(1f)) }
            }
            if (r.temps.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((m, v) in r.temps.toSortedMap()) TuileChiffre(if (m % 1000 == 0) "${m / 1000} km" else "$m m", LigneSeance.duree(v.valeur.toInt()), Modifier.weight(1f), TeintesAppli.menthe)
            }
        }
    }
}

/** « − » et « + » de l'objectif : un rond de verre de 40 dp, dans une cible de 48. */
@Composable
private fun RondObjectif(picto: String, nom: String, onClick: () -> Unit) {
    // Le rond fait 40 dans la rangée (planche G) ; sa zone tactile de 48 déborde, invisible.
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).reliefSport(20.dp, doux = true), contentAlignment = Alignment.Center) {
                PictoSport(picto, TenueSport.texte, 17.dp)
            }
        }
    }
}
