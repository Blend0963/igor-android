package work.igor.explorer.ecrans.ui

import androidx.compose.runtime.remember
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import work.igor.explorer.ecrans.etat.MemoirePreferences
import work.igor.explorer.ecrans.etat.MoteurChercher
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import work.igor.explorer.ecrans.bloc.EcranBloc
import work.igor.explorer.ecrans.bloc.PlaceBloc
import work.igor.commun.explorer.bloc.FormeTelephone
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.ModeExplorer
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.panneaux.BarreTrajet
import work.igor.explorer.ecrans.panneaux.ContenuPanneau
import work.igor.explorer.ecrans.panneaux.piedPanneau
import work.igor.explorer.ecrans.panneaux.EnTeteTrajet

/**
 * L'écran d'Explorer (croquis 59, image 1) par-dessus la carte : la recherche (maison, « Où allez-vous ? », l'œil),
 * les boutons ronds (Nord, 3D, position), la barre du bas et ses panneaux. En mode trajet (socle), l'en-tête et la
 * barre du trajet à la place ; et quand un autoradio reçoit le guidage, la carte seule (EcranDeporte.kt).
 *
 * [vueCarte] dessine la carte (le MapView de Mapbox dans l'application, FondFactice dans les captures).
 * [margeCoins] : la marge qui garde les boutons hors des coins arrondis (margeDesCoins() dans l'application).
 */
@Composable
fun EcranExplorer(etat: ExplorerEtat, ctx: ContexteExplorer, margeCoins: Dp = 12.dp, positionPermise: Boolean = true, vueCarte: @Composable () -> Unit) {
    // L'interface garde le noir d'Igor à toute heure ; la carte reste nette jusqu'aux bords (le fondu du croquis 119 est retiré, croquis 120).
    CorpsExplorer(etat, ctx, margeCoins, positionPermise, vueCarte)
}

@Composable
private fun CorpsExplorer(etat: ExplorerEtat, ctx: ContexteExplorer, margeCoins: Dp, positionPermise: Boolean, vueCarte: @Composable () -> Unit) {
    val mode by etat.mode.collectAsState()
    val ouvert by etat.panneaux.ouvert.collectAsState()
    val guidage by etat.guidage.actif.collectAsState()
    val depart by etat.guidage.depart.collectAsState()
    // Sur le socle, tant qu'un autoradio reçoit le guidage : la carte seule (EcranDeporte.kt).
    val deporte = ecranDeporte(etat)
    MoteurGuidage(etat, ctx)
    // Retour défait l'étape en cours (ExplorerEtat.retour) ; pendant le guidage, il demande avant d'arrêter.
    val confirme by etat.guidage.confirmeArret.collectAsState()
    BackHandler(enabled = if (deporte) guidage || confirme else ouvert != null || guidage || confirme) {
        if (deporte && !confirme) etat.guidage.confirmeArret.value = true else etat.retour()
    }
    // Chercher, la fiche des lieux, les lieux d'Igor, la maison et les avertissements (sans igor-geo : rien).
    val contexte = LocalContext.current
    // La taille de l'écran (dp) : la zone regardée, pour chercher un genre de lieu là où l'on regarde.
    val ecran = androidx.compose.ui.platform.LocalConfiguration.current
    // Relue à chaque recherche (pliage, rotation sans recréer l'activité), pas figée au lancement du moteur.
    val taille by androidx.compose.runtime.rememberUpdatedState(ecran.screenWidthDp to ecran.screenHeightDp)
    // Ville ou Sport : en Sport, la carte ne montre que les lieux du sport (CarteSportive).
    LaunchedEffect(ctx) { etat.carte.mode.collect { ctx.carte.sport(it == work.igor.commun.explorer.ModeCarte.SPORT) } }
    // L'écran de l'autoradio : la route seule, rien de ce qui est choisi dans Explorer.
    LaunchedEffect(ctx) { etat.deporte.collect { ctx.carte.deporte(it) } }
    LaunchedEffect(ctx) { ctx.geo?.let { MoteurChercher(etat, it, ctx.carte, ctx.igor, MemoirePreferences(contexte), taille = { taille }).suis() } }
    Box(Modifier.fillMaxSize()) {
    // La carte est-elle claire (le jour ou l'aube du fond, hors satellite) ? Ce qui flotte dessus y passe son écriture
    // secondaire au clair (croquis 175, « e-jour ») ; la boîte opaque garde la sienne (ConfirmeArret).
    val lumiereCarte by etat.carte.lumiere.collectAsState()
    val reglagesCarte by etat.carte.reglages.collectAsState()
    val fondCarte = FondDeCarte.de(lumiereCarte, reglagesCarte.satellite)
    val carteClaire = fondCarte == FondDeCarte.JOUR
    // Les volets et la barre du bas : un verre fumé qui suit le fond de carte (croquis 179). (Igor Sport a sa matière et ses icônes.)
    val teinte = LocalTeinte.current.copy(verre = verreDuFond(fondCarte))
    if (etat.carte.mode.collectAsState().value != work.igor.commun.explorer.ModeCarte.SPORT) IconesDuSysteme(carteClaire)
    val sport = etat.carte.mode.collectAsState().value == work.igor.commun.explorer.ModeCarte.SPORT
    val etatMaquette = ctx.carte.bloc?.etat?.value
    // L'écran du croquis 200 demande lui-même, à la place de ses boutons, avant d'arrêter.
    var parBloc by remember { androidx.compose.runtime.mutableStateOf(false) }
    // Le reflet de la carte (le flou derrière le verre, croquis 175) : posé une fois ici pour tout ce qui flotte.
    val pose = remember(ctx.carte) { PoseReflet(ctx.carte.reflet) }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalTeinte provides if (carteClaire) teinte.surCarteClaire(autoradio = ecran.screenWidthDp > 600 && ecran.screenHeightDp < 800) else teinte.opaque(), LocalRefletCarte provides pose, LocalCarteExplorer provides ctx.carte,
    ) {
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { pose.origine = it.positionInRoot() }.carteIci(etat.carte.obstacles)) {
        vueCarte()
        // Sur un écran large (autoradio, tablette), la recherche et les panneaux gardent une largeur de téléphone.
        val large = maxWidth > 600.dp
        val largeurMax = if (large) 480.dp else maxWidth
        val largeurPanneau = if (large) 560.dp else maxWidth
        val hauteurEcran = maxHeight
        val hauteurPanneau = maxHeight * 0.8f
        val hauteurRepliee = maxHeight * work.igor.commun.explorer.RechercheSurCarte.PART_REPLIEE.toFloat()
        val aCote = work.igor.commun.explorer.RechercheSurCarte.feuilleACote(maxWidth.value.toInt())
        val haut = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.statusBars).padding(start = margeCoins, end = margeCoins, top = 14.dp)
        if (deporte) {
            EcranDeporte(etat, margeCoins)
            return@BoxWithConstraints
        }
        if (mode == ModeExplorer.TRAJET) {
            EnTeteTrajet(etat, haut.widthIn(max = largeurMax))
            BarreTrajet(etat, ctx, Modifier.align(Alignment.BottomStart).widthIn(max = largeurPanneau))
            return@BoxWithConstraints
        }
        // Le téléphone (croquis 200) : la maquette de la ville, si la carte sait la dessiner et que l'écran s'y prête. Sinon, ou
        // si elle a refusé, l'écran plein d'aujourd'hui, juste dessous.
        val moteur = ctx.carte.bloc
        if (moteur != null && !sport && etatMaquette != work.igor.explorer.ecrans.bloc.EtatMaquette.REFUSEE) placeBloc(maxWidth, maxHeight)?.let { p ->
            androidx.compose.runtime.DisposableEffect(Unit) { parBloc = true; onDispose { parBloc = false } }
            EcranBloc(etat, ctx, moteur, p, positionPermise)
            return@BoxWithConstraints
        }
        // Le guidage (équipe itinéraires, guidage : EcranGuidage.kt) ; un panneau ouvert passe par-dessus.
        if (guidage) {
            // Croquis 175, planche F : sur le téléphone, le bandeau de manœuvre est à 12 dp du haut.
            EcranGuidage(etat, large, if (large) haut else Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.statusBars).padding(start = margeCoins, end = margeCoins, top = 12.dp), Modifier.align(Alignment.BottomStart), margeCoins) { BoutonsDeCarte(etat, positionPermise, ctx.actions, it) }
            // Un panneau ouvert à la main pendant le guidage reste ouvert : le zoom de jonction cadre à côté (ZoneCarte.kt).
            ouvert?.let { p -> Feuille(onFerme = etat.panneaux::fermeTout, hauteurMax = hauteurPanneau, modifier = Modifier.align(Alignment.BottomStart).widthIn(max = largeurPanneau).masqueLaCarte(etat.carte.obstacles, "feuille"), pied = piedPanneau(p, etat)) { ContenuPanneau(p, etat, ctx) } }
            return@BoxWithConstraints
        }
        // Igor Sport (croquis 148, puis 149 : une application à part, qui ouvre la carte en Sport ; Explorer reste en Ville).
        val modeCarte by etat.carte.mode.collectAsState()
        if (modeCarte == work.igor.commun.explorer.ModeCarte.SPORT) {
            // Les marges de la planche G (16) et les boutons de la carte dans la matière d'Igor Sport ; Explorer garde les siens.
            val hautSport = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.statusBars).padding(start = maxOf(margeCoins, 16.dp), end = maxOf(margeCoins, 16.dp), top = 12.dp)
            EcranIgorSport(etat, ctx, hautSport, largeurMax, largeurPanneau, hauteurPanneau, large && maxHeight < 800.dp, largeurCarte = maxWidth) { work.igor.explorer.ecrans.sport.BoutonsDeCarteSport(etat, positionPermise, ctx.actions, it) }
            return@BoxWithConstraints
        }
        Column(haut.fillMaxWidth()) {
            if (ouvert == Panneau.ITINERAIRES || ouvert == Panneau.BOUT) EnTeteItineraires(etat, Modifier.widthIn(max = largeurMax))
            // Sur un écran large, la feuille de la recherche monte jusque sur cette barre : deux champs l'un sur l'autre.
            // La barre garde alors sa place (les boutons de carte ne bougent pas) mais ne se voit plus et ne se lit plus.
            else BarreRecherche("Où allez-vous ?", onMaison = ctx.actions::maison, onChercher = { etat.panneaux.ouvre(Panneau.RECHERCHE) },
                onIgor = ctx.actions::parlerAIgor, modifier = Modifier.widthIn(max = largeurMax).let { if (large && ouvert == Panneau.RECHERCHE) it.alpha(0f).clearAndSetSemantics { } else it })
            depart?.let { d -> if (ouvert == null) PastilleDepart(d, System.currentTimeMillis(), etat.itineraires::yAller, etat.guidage::fermeDepart, Modifier.padding(top = 10.dp).widthIn(max = largeurMax)) }
            BandeauCourse(etat, ctx.carte, Modifier.padding(top = 10.dp).widthIn(max = largeurMax))
            BoutonsDeCarte(etat, positionPermise, ctx.actions, Modifier.align(Alignment.End).padding(top = 14.dp))
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().then(if (ouvert == Panneau.BOUT) Modifier.imePadding() else Modifier)) {
            val p = ouvert
            // La recherche repliée sur ses résultats (Entrée sur un genre de lieu) laisse voir la carte et ses épingles ;
            val repliee by etat.recherche.repliee.collectAsState()
            // sur un écran assez large pour cela (l'autoradio) la feuille est à gauche et ne les cache pas.
            // Sous les deux lignes du trajet (croquis 180) : la feuille ne monte pas dessus, on y écrit et on les touche.
            // Le clavier ouvert pour choisir un bout : la feuille se tient au-dessus.
            val clavier = if (p == Panneau.BOUT) WindowInsets.ime.asPaddingValues().calculateBottomPadding() else 0.dp
            val placeTrajet = hauteurEcran - PLACE_EN_TETE_TRAJET - 76.dp - WindowInsets.statusBars.asPaddingValues().calculateTopPadding() - WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val hauteurFeuille = if (p == Panneau.ITINERAIRES || p == Panneau.BOUT) minOf(hauteurPanneau, placeTrajet - clavier).coerceAtLeast(96.dp) else if (p == Panneau.RECHERCHE && repliee && !aCote) hauteurRepliee else hauteurPanneau
            // La hauteur réelle de la feuille va au moteur : un lieu montré au-dessus d'une fiche longue s'y replace.
            val densite = androidx.compose.ui.platform.LocalDensity.current.density
            androidx.compose.runtime.DisposableEffect(p != null) { onDispose { etat.panneaux.hauteurFeuille.value = null } }
            // Tirée vers le bas, la feuille passe SOUS le bord de la barre : le verre est translucide, elle y est coupée.
            if (p != null) Box(Modifier.drawWithContent { clipRect(left = -size.width, top = -size.height, right = 2 * size.width, bottom = size.height) { this@drawWithContent.drawContent() } }) { Feuille(surBarre = true, onFerme = etat::fermePanneaux, hauteurMax = hauteurFeuille, modifier = Modifier.widthIn(max = largeurPanneau).onSizeChanged { etat.panneaux.hauteurFeuille.value = Math.round(it.height / densite) }, pied = piedPanneau(p, etat)) {
                ContenuPanneau(p, etat, ctx)
            } }
            BarreDuBas(ouvert, onOnglet = etat::onglet, volet = if (p == null) 0.dp else largeurPanneau)
        }
    }
    // « Reprendre le trajet ? » de l'autoradio, quand Explorer y est ouvert (rien sur un téléphone).
    RepriseSurLaCarte()
    }
    // « Arrêter le guidage ? » (Retour pendant le guidage), par-dessus tout, écran déporté compris.
    if (confirme && guidage && !parBloc) androidx.compose.runtime.CompositionLocalProvider(LocalTeinte provides teinte.opaque()) {
        ConfirmeArret(onContinuer = etat.guidage::continueLeGuidage, onArreter = etat::arreteLeGuidage)
    }
    }
}

/** La place du croquis 200 dans cet écran : ses mesures commencent sous la barre d'état et finissent sur celle de navigation. */
@Composable
private fun placeBloc(largeur: Dp, hauteur: Dp): PlaceBloc? {
    val forme = FormeTelephone.pour(largeur.value.toDouble(), hauteur.value.toDouble()) ?: return null
    val etatSysteme = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bas = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return PlaceBloc(forme, largeur, hauteur - bas, (etatSysteme - if (forme == FormeTelephone.DEPLIE) 20.dp else 34.dp).coerceAtLeast(0.dp), bas)
}

/** Les boutons ronds à droite (croquis 59) : Nord (boussole), 3D / 2D, position. */
@Composable
fun BoutonsDeCarte(etat: ExplorerEtat, positionPermise: Boolean, actions: ActionsExplorer, modifier: Modifier = Modifier) {
    val en3d by etat.carte.en3d.collectAsState()
    val orientation by etat.carte.orientation.collectAsState()
    val suivi by etat.carte.suivi.collectAsState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val nord = orientation == Orientation.NORD
        BoutonCarte(if (nord) "Carte dans le sens de la route" else "Carte orientée au nord", actif = nord, onClick = etat.carte::basculeOrientation) {
            Picto("compass-outline", Couleurs.texte, 21.dp)
            Texte("Nord", Couleurs.pale, 10.5.sp, poids = FontWeight.Medium, hauteurLigne = 11.5.sp)
        }
        BoutonCarte(if (en3d) "Passer en 2D" else "Passer en 3D", actif = en3d, onClick = etat.carte::basculeVue3d) {
            Chiffres(if (en3d) "3D" else "2D", Couleurs.texte, 15.sp, poids = FontWeight.Medium)
            Texte("vue", Couleurs.pale, 10.5.sp, poids = FontWeight.Medium, hauteurLigne = 11.5.sp)
        }
        BoutonCarte("Suivre ma position", actif = suivi && positionPermise, onClick = { if (positionPermise) etat.carte.suivre() else actions.demandePosition() }) {
            Picto("crosshairs-gps", if (suivi && positionPermise) Couleurs.texte else Couleurs.pale, 23.dp)
        }
    }
}

