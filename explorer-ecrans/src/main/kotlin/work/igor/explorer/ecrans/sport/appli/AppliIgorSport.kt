package work.igor.explorer.ecrans.sport.appli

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
    val sorties by appli.sortiesOuvertes.collectAsState()
    val vue by appli.vueSeance.collectAsState()
    val bilan by appli.bilanOuvert.collectAsState()
    LaunchedEffect(seance) { explorer.sport.epure.value = seance }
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
            sorties -> appli.sortiesOuvertes.value = false
            else -> appli.onglet.value = OngletSport.ACCUEIL
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(TeintesAppli.fond)) {
        val large = maxWidth > 600.dp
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
                Box(Modifier.fillMaxHeight().fillMaxWidth(if (seance && large) 0.5f else 1f)) {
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
                            Box(Modifier.fillMaxSize().background(TeintesAppli.fond).windowInsetsPadding(WindowInsets.statusBars)) {
                                if (e.vue == VueSeance.COURBES) PageCourbes(appli, o) else PageRenommer(appli, moteur, o)
                            }
                        }
                        SorteEcran.SEANCE_LARGE -> ouverte?.let { o ->
                            Box(Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.5f).fillMaxHeight().background(TeintesAppli.fond).windowInsetsPadding(WindowInsets.statusBars)) {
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
                        SorteEcran.PAGE -> Box(Modifier.fillMaxSize().background(TeintesAppli.fond).windowInsetsPadding(WindowInsets.statusBars)) {
                            when (e.onglet) {
                                OngletSport.ACCUEIL -> when {
                                    e.sorties -> PageSorties(appli, ctx, { explorer.carte.position.value?.point }) { appli.sortiesOuvertes.value = false }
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
            BarreOnglets(onglet) { o -> appli.sortiesOuvertes.value = false; appli.bilanOuvert.value = false; if (o != OngletSport.SEANCES && appli.ouverte.value != null) moteur.efface(); appli.onglet.value = o }
        }
    }
}

/** Les cinq onglets du bas (planche B) : l'onglet choisi en orange. */
@Composable
fun BarreOnglets(choisi: OngletSport, onOnglet: (OngletSport) -> Unit) {
    Row(Modifier.fillMaxWidth().background(TeintesAppli.nuit).windowInsetsPadding(WindowInsets.navigationBars).padding(top = 8.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly) {
        for (o in OngletSport.entries) {
            val c = if (o == choisi) TeintesAppli.orange else TeintesAppli.pale
            Column(Modifier.weight(1f).clickable(role = Role.Tab) { onOnglet(o) }.padding(vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Picto(o.picto, c, 24.dp)
                TexteSport(o.titre.uppercase(), c, 13.sp, Modifier.padding(top = 2.dp), lignes = 1)
            }
        }
    }
}

/** Le titre d'une page : « IGOR SPORT », « SÉANCES »… en grand italique. */
@Composable
fun TitrePage(t: String, modifier: Modifier = Modifier, droite: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        TexteSport(t.uppercase(), Color.White, 36.sp, Modifier.weight(1f), lignes = 1)
        droite()
    }
}

/* ----- Accueil (planche B) ----- */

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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TexteSport("IGOR ", Color.White, 38.sp)
            TexteSport("SPORT", TeintesAppli.orange, 38.sp, Modifier.weight(1f))
            Box(Modifier.size(42.dp).border(3.dp, TeintesAppli.menthe, CircleShape), contentAlignment = Alignment.Center) { work.igor.explorer.ecrans.ui.Oeil(24.dp) }
        }
        val col = Modifier.padding(horizontal = 20.dp)
        invitation?.let { t ->
            Row(col.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.horizontalGradient(listOf(TeintesAppli.feu, TeintesAppli.rose)))
                .clickable(role = Role.Button) { departs.firstOrNull()?.let { d -> s.choisis(d); appli.onglet.value = OngletSport.CARTE } }
                .padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(TeintesAppli.nuit), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(16.dp).clip(CircleShape).background(TeintesAppli.menthe))
                }
                Column(Modifier.padding(start = 14.dp)) {
                    TexteSport("IGOR · ON Y VA ?", Color.White, 19.sp)
                    TexteCourant(t, Color.White, 15.sp)
                }
            }
        }
        avis?.let { a -> TexteCourant(a, TeintesAppli.pale, 14.sp, col.padding(top = 10.dp)) }
        if (appaire) EntreeSorties(col.fillMaxWidth().padding(top = 12.dp)) { appli.sortiesOuvertes.value = true }
        // Les tuiles côte à côte ont la même hauteur (retour du 20 décembre).
        Row(col.padding(top = 12.dp).fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (collection ?: donnees?.collection)?.let { c -> TuileSaison(c, Modifier.weight(1f).fillMaxHeight()) { appli.onglet.value = OngletSport.COLLECTION } }
            (territoire ?: donnees?.territoire)?.let { t ->
                Panneau(Modifier.weight(1f).fillMaxHeight(), onClick = { appli.ongletCollection.value = OngletCollection.TERRITOIRE; appli.onglet.value = OngletSport.COLLECTION }) {
                    Column {
                        TexteSport("TERRITOIRE", TeintesAppli.pale, 14.sp)
                        TexteSport("${LigneSeance.nombre(t.pct, 0)} %", TeintesAppli.menthe, 34.sp)
                        // Les sentiers se lisent en fond chez igor-geo (OpenStreetMap, carré par carré) : on le dit au lieu de « 0 / 0 ».
                        TexteSport(if (t.enCours && t.sentiers == 0) "SENTIERS EN LECTURE…" else "${t.parcourues} / ${t.sentiers} CASES" + if (t.enCours) " · SUITE EN LECTURE" else "", TeintesAppli.pale, 13.sp, lignes = 2)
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
                    TexteSport("BILAN ${java.time.Year.now().value}", Color.White, 19.sp)
                    TexteCourant("Distance, montée, séances, records et défis de l'année", TeintesAppli.pale, 13.sp)
                }
                TexteSport("›", TeintesAppli.or, 26.sp)
            }
        }
        if (departs.isNotEmpty()) {
            Section("Près de vous", col)
            Row(col.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (d in departs.take(2)) CarteProche(d, Modifier.weight(1f).fillMaxHeight()) { s.choisis(d); appli.onglet.value = OngletSport.CARTE }
                if (departs.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (!appaire) TexteCourant("Ouvrez d'abord Igor pour appairer ce téléphone.", TeintesAppli.pale, 14.sp, col.padding(top = 16.dp))
    }
}

@Composable
private fun TuileSaison(c: CollectionSommets, modifier: Modifier, onClick: () -> Unit) {
    Panneau(modifier, onClick = onClick) {
        Column {
            TexteSport("SAISON ${java.time.Year.now().value}", TeintesAppli.pale, 14.sp)
            Row(verticalAlignment = Alignment.Bottom) {
                TexteSport("${c.saison}", TeintesAppli.or, 34.sp)
                TexteSport(c.objectif?.let { " / $it sommets" } ?: " sommets", TeintesAppli.texte, 17.sp, Modifier.padding(bottom = 5.dp))
            }
            c.objectif?.let { o -> BarreSport(c.saison.toFloat() / o.coerceAtLeast(1), Modifier.padding(top = 6.dp)) }
        }
    }
}

@Composable
private fun CarteProche(d: DepartCourse, modifier: Modifier, onClick: () -> Unit) {
    Panneau(modifier, onClick = onClick) {
        Column {
            val c = Color(android.graphics.Color.parseColor(d.sport.couleur))
            TexteSport(d.sport.nom.uppercase() + (d.eloignementKm?.let { " · ≈ ${accesMin(it)} MIN" } ?: ""), c, 14.sp, lignes = 1)
            TexteSport(d.nom.uppercase(), Color.White, 20.sp, lignes = 2)
            TexteCourant(listOfNotNull("${LigneSeance.nombre(d.distanceKm)} km", d.monteeM?.takeIf { it >= 1 }?.let { "D+ ${LigneSeance.milliers(it.toInt())} m" },
                if (d.boucle) "boucle" else null).joinToString(" · "), TeintesAppli.pale, 13.sp)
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
        Row(Modifier.padding(horizontal = 20.dp).horizontalScroll(rememberScrollState())) {
            for (o in OngletCollection.entries) PuceSport(o.titre, o == onglet) { appli.ongletCollection.value = o }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
            when (onglet) {
                OngletCollection.SOMMETS -> {
                    val c = collection
                    if (c == null) TexteCourant("La collection se lit au cœur d'Igor…")
                    else {
                        Panneau(Modifier.fillMaxWidth()) {
                            Column {
                                TexteSport("SAISON ${java.time.Year.now().value}" + (c.objectif?.let { " · OBJECTIF $it" } ?: ""), TeintesAppli.pale, 14.sp)
                                Row(verticalAlignment = Alignment.Bottom) {
                                    TexteSport("${c.saison}", TeintesAppli.or, 34.sp)
                                    TexteSport(" sommets · ${c.total} en tout", TeintesAppli.texte, 17.sp, Modifier.padding(bottom = 5.dp))
                                }
                                c.objectif?.let { o -> BarreSport(c.saison.toFloat() / o.coerceAtLeast(1), Modifier.padding(top = 6.dp)) }
                                // L'objectif se règle ici (planche F) : par 5, de 5 à 1 000 ; « − » à 5 le retire.
                                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    TexteSport("OBJECTIF", TeintesAppli.pale, 14.sp, Modifier.weight(1f))
                                    PuceSport("−", false) { portee.launch { moteur.objectif(c.objectif?.let { if (it <= 5) null else it - 5 }) } }
                                    TexteSport(c.objectif?.toString() ?: "aucun", Color.White, 18.sp, Modifier.padding(end = 8.dp))
                                    PuceSport("+", false) { portee.launch { moteur.objectif(((c.objectif ?: 0) + 5).coerceAtMost(1000)) } }
                                }
                            }
                        }
                        // Les sommets atteints en or ; ceux d'alentour (OSM, carte Sport) éteints, à débloquer.
                        val atteints = c.sommets.sortedByDescending { it.debut }
                        val ids = atteints.map { it.id }.toSet()
                        val autour = lieux.filter { it.sorte == SorteMontagne.SOMMET && it.id !in ids && !it.nom.isNullOrBlank() }.take(9)
                        val cases = atteints.map { Triple(it.nom, it.alt, true) } + autour.map { Triple(it.nom!!, it.alt, false) }
                        if (cases.isEmpty()) TexteCourant("Aucun sommet pour l'instant : une séance qui passe à moins de 60 m d'un sommet le gagne.", modifier = Modifier.padding(top = 12.dp))
                        for (ligne in cases.chunked(3)) Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                            for ((nom, alt, gagne) in ligne) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Piece(52.dp, gagne)
                                TexteSport(nom.uppercase(), if (gagne) Color.White else TeintesAppli.sourd, 15.sp, Modifier.padding(top = 4.dp), lignes = 1)
                                alt?.let { TexteCourant("${LigneSeance.milliers(it)} m", if (gagne) TeintesAppli.pale else TeintesAppli.sourd, 13.sp) }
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
                            TexteSport("TERRITOIRE · ${t.rayonKm} KM AUTOUR DE LA MAISON", TeintesAppli.pale, 14.sp)
                            TexteSport("${LigneSeance.nombre(t.pct, 0)} %", TeintesAppli.menthe, 44.sp)
                            TexteCourant("${t.parcourues} cases de ${t.celluleM} m parcourues sur ${t.sentiers} qui ont un sentier.", TeintesAppli.texte, 14.sp)
                            BarreSport((t.pct / 100).toFloat(), Modifier.padding(top = 10.dp))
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
    Panneau(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Column {
            TexteSport(nomSport(r.sport, null).uppercase(), couleurSeance(r.sport, null), 18.sp)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
