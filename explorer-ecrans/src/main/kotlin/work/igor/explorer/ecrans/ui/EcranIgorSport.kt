package work.igor.explorer.ecrans.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.explorer.CarteSport
import work.igor.commun.explorer.ClientCarteSport
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.montre.CollectionSommets
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.MoteurIgorSport
import work.igor.explorer.ecrans.etat.ResultatCourse
import work.igor.explorer.ecrans.sport.*
import androidx.compose.ui.unit.em
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset

/** Les couleurs de la carte Sport dans la tenue du croquis 172 (planche G) : les noms d'avant, les valeurs de [TenueSport]. */
private object TeintesSport {
    val orange = TenueSport.orange
    val or = TenueSport.ambre
    val nuit = TenueSport.nuit
}

private fun couleur(hex: String) = Color(android.graphics.Color.parseColor(hex))

/** Un texte du mode Sport : Barlow Condensed italique. */
@Composable
private fun TexteSport(t: String, couleur: Color = Couleurs.texte, taille: TextUnit = 15.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE) =
    TitreSport(t, couleur, taille, modifier, lignes)

/**
 * L'écran de la carte Igor Sport (planches B, C et F du croquis 148), par-dessus la carte : un monde à part de la ville,
 * sans recherche de lieux de la ville ni itinéraires (demande du 19 décembre). En haut : la bascule, la saison, la
 * fenêtre idéale, « Où courir ? » ; à gauche : les sports, à leurs couleurs ; en bas, seulement quand quelque chose est
 * choisi sur la carte : sa feuille (croquis 178, FeuilleDepartSport) ; la course terminée par-dessus tout.
 */
@Composable
fun BoxScope.EcranIgorSport(
    etat: ExplorerEtat, ctx: ContexteExplorer, haut: Modifier, largeurMax: Dp, largeurPanneau: Dp, hauteurPanneau: Dp,
    large: Boolean, largeurCarte: Dp = largeurMax, boutons: @Composable (Modifier) -> Unit,
) {
    val s = etat.sport
    val client = remember(ctx.geo) { ctx.geo?.let { ClientCarteSport(it) } }
    // La taille de la carte (dp), pour cadrer le tracé choisi au-dessus de sa feuille.
    val taille by androidx.compose.runtime.rememberUpdatedState(largeurCarte.value.toInt() to (hauteurPanneau.value / 0.8f).toInt())
    val contexte = androidx.compose.ui.platform.LocalContext.current
    // Le nom d'une station est dessiné dans l'image de son épingle : il lui faut l'écriture d'Igor Sport.
    remember(contexte) { EpinglesSport.polices(contexte) }
    val moteur = remember(ctx, client) { MoteurIgorSport(etat, client, ctx.igor, ctx.carte, { taille }, work.igor.explorer.ecrans.etat.MemoirePreferences(contexte)) }
    LaunchedEffect(moteur) { moteur.suis() }
    // Une séance ouverte dans Igor Sport : la carte seule (le moteur continue de lire et de dessiner).
    if (s.epure.collectAsState().value) return
    val portee = rememberCoroutineScope()
    val donnees by s.donnees.collectAsState()
    val choix by s.choix.collectAsState()
    // Le ski et ses stations (croquis 188) ; la légende ouverte par « ? ».
    val sportMontre by s.filtre.collectAsState()
    val stations by s.ski.liste.collectAsState()
    val enStations = sportMontre == FamilleSport.SKI && stations.isNotEmpty()
    val station by s.ski.choisie.collectAsState()
    val legende by s.legende.collectAsState()
    val departPistes by s.ski.depart.collectAsState()
    val listePistes by s.ski.listeOuverte.collectAsState()
    val feuillePistes = departPistes != null || listePistes
    val position by etat.carte.position.collectAsState()
    val ficheOuverte by s.ficheOuverte.collectAsState()
    // Retour : la fiche complète se réduit, puis la feuille se ferme et tout revient (croquis 178, planche B).
    androidx.activity.compose.BackHandler(enabled = choix != null || station != null || legende) { etat.retour() }
    // Une épingle touchée sur la carte se sent sous le doigt, une fois ; une carte de la liste a déjà donné son coup de bouton.
    val retourHaptique = work.igor.theme.retour()
    val dejaTouchees = remember(s) { s.epingles.value }
    val epingles by s.epingles.collectAsState()
    LaunchedEffect(epingles) { if (epingles != dejaTouchees) retourHaptique.appui() }
    val resultat by etat.course.resultat.collectAsState()
    val maintenant = remember(donnees) { s.horloge() }
    val fenetre = remember(donnees) { donnees?.let { CarteSport.fenetre(it.heures, maintenant, java.time.ZoneId.systemDefault()) } }

    // Les panneaux partagés avec Explorer (boutons de la carte, feuille) prennent les neutres bleu nuit d'Igor Sport.
    androidx.compose.runtime.CompositionLocalProvider(LocalTeinte provides TenueSport.teinte) {
    Column(haut.fillMaxWidth()) {
        Row(Modifier.widthIn(max = largeurMax).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Écran large et bas (tablette couchée) : les sports en ligne, en haut.
            if (large) FiltresSport(s.filtre.collectAsState().value, s::filtre, Modifier, enLigne = true)
            Spacer(Modifier.weight(1f))
            donnees?.collection?.let { c -> PastilleSaison(c, court = large) }
        }
        Row(Modifier.padding(top = 10.dp).widthIn(max = largeurMax).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ChercheSport(s.recherche.collectAsState().value.isNotEmpty(), Modifier.weight(1f)) { q -> portee.launch { moteur.cherche(q) } }
            fenetre?.let { f -> TuileFenetre(f.texte(), Modifier.padding(start = 10.dp)) }
        }
        val resultats by s.recherche.collectAsState()
        if (resultats.isNotEmpty()) ListeLieux(resultats.map { it.first }, Modifier.padding(top = 6.dp).widthIn(max = largeurMax)) { i -> resultats.getOrNull(i)?.let { (_, p) ->
            val st = if (enStations) s.ski.liste.value.firstOrNull { it.point == p } else null
            if (st != null) { s.recherche.value = emptyList(); s.ski.choisis(st) } else { s.vaA(p); ctx.carte.recentre(p, 12.0) }
        } }
        BandeauCourse(etat, ctx.carte, Modifier.padding(top = 10.dp).widthIn(max = largeurMax))
        val puces = enStations && choix == null && !legende && !feuillePistes && resultats.isEmpty()
        if (puces) (Modifier.padding(top = 12.dp).widthIn(max = largeurMax).fillMaxWidth()).let { m -> if (station == null) PucesStations(s.ski, position != null, m) else PucesCouleurs(s.ski, m) }
        // 68 dp sous la recherche (planche A) ; moins sur un écran bas, où la place manque.
        boutons(Modifier.align(Alignment.End).padding(top = if (large) 9.5.dp else if (puces) 22.dp else 68.dp))
    }
    // Un départ choisi : la barre des sports se range (planche B).
    val reduit = work.igor.theme.animationsReduites()
    val part by work.igor.theme.partGlissante(if (choix == null && station == null) 1f else 0f, work.igor.commun.theme.Mouvement.ETAT_MS)
    // La légende ouverte : les sports montent d'un cran et restent touchables (un autre sport, sa légende).
    val biais by androidx.compose.animation.core.animateFloatAsState(if (legende) -0.145f else 0.316f, tween(work.igor.commun.theme.Mouvement.duree(work.igor.commun.theme.Mouvement.FEUILLE_MS, reduit), easing = work.igor.theme.CourbeIgor), label = "sports")
    if (!large && part > 0.01f) FiltresSport(s.filtre.collectAsState().value, s::filtre, Modifier.align(androidx.compose.ui.BiasAlignment(-1f, biais)).padding(start = 16.dp)
        .graphicsLayer { alpha = part; translationX = (part - 1f) * 40.dp.toPx() })

    val avis by s.avis.collectAsState()
    val charge by s.charge.collectAsState()
    val prepare by s.ski.attend.collectAsState()
    if (choix == null && station == null && !legende) (if (prepare && sportMontre == FamilleSport.SKI) work.igor.commun.explorer.StationsSki.CHARGEMENT else if (charge) "Igor cherche des départs…" else avis)?.let { a ->
        Box(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 22.dp).flottant(20.dp).padding(horizontal = 16.dp, vertical = 11.dp)) { Texte(a, Couleurs.pale, 13.sp) }
    }
    // La feuille monte du bas et redescend ; pendant qu'elle s'en va, elle garde ce qu'elle montrait.
    val montree = choix.takeIf { ficheOuverte && !legende }
    var derniere by remember { mutableStateOf(montree) }
    if (montree != null) derniere = montree
    val dureeFeuille = work.igor.commun.theme.Mouvement.duree(work.igor.commun.theme.Mouvement.FEUILLE_MS, reduit)
    AnimatedVisibility(montree != null, Modifier.align(Alignment.BottomStart),
        enter = if (reduit) fadeIn(tween(dureeFeuille)) else androidx.compose.animation.slideInVertically(tween(dureeFeuille, easing = work.igor.theme.CourbeIgor)) { it },
        exit = if (reduit) fadeOut(tween(dureeFeuille)) else androidx.compose.animation.slideOutVertically(tween(dureeFeuille, easing = work.igor.theme.CourbeIgor)) { it }) {
        derniere?.let { c -> FeuilleDepartSport(etat, ctx, c, hauteurPanneau, Modifier.widthIn(max = largeurPanneau)) { s.ferme() } }
    }
    val rangee by s.reduite.collectAsState()
    AnimatedVisibility(rangee && choix != null && !legende, Modifier.align(Alignment.BottomStart), enter = fadeIn(tween(dureeFeuille)), exit = fadeOut(tween(dureeFeuille / 2))) {
        // Elle s'en va en gardant ce qu'elle montrait.
        var gardee by remember { mutableStateOf(choix) }
        choix?.let { gardee = it }
        gardee?.let { c -> BarreDepartSport(c, Modifier.widthIn(max = largeurPanneau), s::ouvreFiche) { s.ferme() } }
    }
    AnimatedVisibility(station != null && choix == null && !legende && !feuillePistes, Modifier.align(Alignment.BottomStart), enter = fadeIn(tween(dureeFeuille)), exit = fadeOut(tween(dureeFeuille / 2))) {
        var gardee by remember { mutableStateOf(station) }
        station?.let { gardee = it }
        gardee?.let { BarreStation(it, s.ski, Modifier.widthIn(max = largeurPanneau)) }
    }
    val versLeHaut = if (reduit) fadeIn(tween(dureeFeuille)) else androidx.compose.animation.slideInVertically(tween(dureeFeuille, easing = work.igor.theme.CourbeIgor)) { it }
    val versLeBas = if (reduit) fadeOut(tween(dureeFeuille)) else androidx.compose.animation.slideOutVertically(tween(dureeFeuille, easing = work.igor.theme.CourbeIgor)) { it }
    // Les pistes d'un départ, ou toutes (croquis 189) ; une piste ouverte passe devant, la refermer y ramène.
    AnimatedVisibility(departPistes != null && choix == null && !legende, Modifier.align(Alignment.BottomStart), enter = versLeHaut, exit = versLeBas) {
        var garde by remember { mutableStateOf(departPistes) }
        departPistes?.let { garde = it }
        garde?.let { d -> FeuilleDepartPistes(d, s.ski, hauteurPanneau, Modifier.widthIn(max = largeurPanneau)) { s.choisis(s.ski.choix(it)) } }
    }
    AnimatedVisibility(listePistes && station != null && choix == null && !legende, Modifier.align(Alignment.BottomStart), enter = versLeHaut, exit = versLeBas) {
        var garde by remember { mutableStateOf(station) }
        station?.let { garde = it }
        // Plus haute que les autres (croquis 189 : 89 % de l'écran), pour en lire assez d'un coup.
        garde?.let { st -> FeuilleListePistes(st, s.ski, hauteurPanneau / 0.8f * 0.89f, Modifier.widthIn(max = largeurPanneau)) { s.choisis(s.ski.choix(it)) } }
    }
    AnimatedVisibility(legende, Modifier.align(Alignment.BottomStart),
        enter = if (reduit) fadeIn(tween(dureeFeuille)) else androidx.compose.animation.slideInVertically(tween(dureeFeuille, easing = work.igor.theme.CourbeIgor)) { it },
        exit = if (reduit) fadeOut(tween(dureeFeuille)) else androidx.compose.animation.slideOutVertically(tween(dureeFeuille, easing = work.igor.theme.CourbeIgor)) { it }) {
        FeuilleLegende(sportMontre, hauteurPanneau, Modifier.widthIn(max = largeurPanneau)) { s.legende.value = false }
    }
    resultat?.let { r ->
        // Un voile isole le résultat de la carte (planche G) ; il ne prend aucun geste.
        Box(Modifier.matchParentSize().background(Color(0xA805080F)))
        // Le Training Effect est celui que la montre a calculé : lu dans sa séance une fois envoyée, jamais estimé ici.
        var te by remember(r) { mutableStateOf<Double?>(null) }
        var lu by remember(r) { mutableStateOf(0) }
        LaunchedEffect(r, lu) { te = try { ctx.igor?.effetEntrainement(r.debutMs) } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (_: Exception) { null } }
        CourseTerminee(r, donnees?.territoire?.pct, donnees?.collection?.saison, te, { lu++ }, Modifier.align(Alignment.Center)) { etat.course.resultat.value = null }
    }
    }
}

/** La bascule animée (planche A) : « IGOR SPORT » en grand pendant que la caméra se penche (le bouton touché a déjà vibré). */
@Composable
fun TitreBascule(etat: ExplorerEtat, modifier: Modifier = Modifier) {
    val mode by etat.carte.mode.collectAsState()
    var montre by remember { mutableStateOf(false) }
    var premier by remember { mutableStateOf(true) }
    LaunchedEffect(mode) {
        if (premier) { premier = false; return@LaunchedEffect }
        if (mode != ModeCarte.SPORT) return@LaunchedEffect
        montre = true; delay(work.igor.commun.explorer.ModeSport.DUREE_BASCULE_MS); montre = false
    }
    AnimatedVisibility(montre, modifier, enter = fadeIn(tween(250)), exit = fadeOut(tween(400))) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TexteSport("IGOR SPORT", TenueSport.texte, 54.sp)
            Box(Modifier.width(120.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(TeintesSport.orange))
        }
    }
}

@Composable
private fun PastilleSaison(c: CollectionSommets, court: Boolean) {
    val saison = c.saison
    // La pilule de la saison (38 dp) ; l'objectif réglé dans l'application suit le nombre (croquis 178 : sans jauge).
    Box(Modifier.height(38.dp).flottant(19.dp)) {
        Row(Modifier.align(Alignment.Center).padding(start = 12.dp, end = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            PictoSport("medaille", TenueSport.orange, 17.dp, Modifier.offset(x = (-1).dp))
            if (!court) TitreSport("Saison ${java.time.Year.now().value} · ", TenueSport.texte, 13.sp, Modifier.padding(start = 8.dp), lignes = 1, espace = 0.06.em)
            Chiffre(c.objectif?.let { "$saison / $it" } ?: "$saison", 13.sp, TenueSport.texte, Modifier.padding(start = if (court) 8.dp else 3.dp), poids = FontWeight.Medium)
            TitreSport(if (c.objectif != null || saison > 1) " sommets" else " sommet", TenueSport.texte, 13.sp, Modifier.padding(start = 5.dp), lignes = 1, espace = 0.06.em)
        }
    }
}

@Composable
private fun TuileFenetre(texte: String, modifier: Modifier = Modifier) {
    // 50 de haut (planche G), 116 de large au moins : la case suit son texte, avec la même marge des deux côtés, même quand la
    // police du téléphone est agrandie (retour du 23 décembre : l'intitulé touchait le bord).
    Row(modifier.height(50.dp).widthIn(min = 116.dp).flottant(18.dp).padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        PictoSport("crosshairs-gps", TenueSport.ambre, 21.dp)
        Column(Modifier.padding(start = 8.dp)) {
            Chiffre(texte, 15.sp, TenueSport.texte, poids = FontWeight.Medium)
            Text("FENÊTRE IDÉALE", Modifier.padding(top = 2.dp), style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 8.sp, color = TenueSport.pale, letterSpacing = 0.09.em, lineHeight = 10.sp),
                maxLines = 1, softWrap = false)
        }
    }
}

/** « Où courir ? » : chercher un lieu (igor-geo, sorties/lieux) ; les départs viennent autour de lui. */
@Composable
private fun ChercheSport(ouvert: Boolean, modifier: Modifier, onCherche: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    Row(modifier.height(50.dp).flottant(25.dp, if (ouvert) TenueSport.orange.copy(alpha = 0.6f) else null).padding(horizontal = 17.dp),
        verticalAlignment = Alignment.CenterVertically) {
        PictoSport("magnify", TenueSport.sourd, 19.dp)
        Box(Modifier.padding(start = 10.dp).weight(1f)) {
            if (q.isEmpty()) Courant("Où courir ? Un village, un massif…", TenueSport.pale, 15.sp, lignes = 1)
            BasicTextField(q, { q = it.take(80) }, singleLine = true, cursorBrush = SolidColor(TeintesSport.orange),
                textStyle = TextStyle(fontFamily = Barlow, fontSize = 15.sp, color = TenueSport.texte),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onCherche(q) }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Chercher un lieu de sport" })
        }
    }
}

@Composable
private fun ListeLieux(noms: List<String>, modifier: Modifier, onLieu: (Int) -> Unit) {
    Column(modifier.fillMaxWidth().flottant(20.dp)) {
        noms.forEachIndexed { i, n ->
            if (i > 0) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(TenueSport.filet))
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { onLieu(i) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                PictoSport("terrain", TenueSport.sourd, 18.dp); Courant(n, TenueSport.texte, 15.sp, Modifier.padding(start = 10.dp), lignes = 1)
            }
        }
    }
}

/** Les disciplines, en colonne à gauche (croquis 178, planche A), chacune à sa couleur ; la choisie pleine, « Tout » en clair. */
@Composable
private fun FiltresSport(choisi: FamilleSport?, onSport: (FamilleSport?) -> Unit, modifier: Modifier, enLigne: Boolean = false) {
    val fond = modifier.flottant(if (enLigne) 21.dp else 27.dp).padding(if (enLigne) 2.dp else 6.dp)
    if (enLigne) Row(fond, horizontalArrangement = Arrangement.spacedBy(2.dp)) { BoutonsSports(choisi, onSport, 32.dp) }
    else Column(fond, verticalArrangement = Arrangement.spacedBy(4.dp)) { BoutonsSports(choisi, onSport, 42.dp) }
}

@Composable
private fun BoutonsSports(choisi: FamilleSport?, onSport: (FamilleSport?) -> Unit, taille: Dp) {
    @Composable fun Rond(nom: String, oui: Boolean, teinte: Color, f: FamilleSport?, contenu: @Composable () -> Unit) =
        Box(Modifier.size(taille).then(if (oui) Modifier.drawBehind { if (f != null) ombreBoite(teinte, 0f, 8.dp.toPx(), 18.dp.toPx(), -6.dp.toPx(), size.minDimension / 2) } else Modifier)
            .clip(CircleShape).then(if (oui) Modifier.background(teinte) else Modifier)
            .clickable(role = Role.Tab) { onSport(f) }.semantics { contentDescription = nom; selected = oui }, contentAlignment = Alignment.Center) { contenu() }
    Rond("Toutes les disciplines", choisi == null, TenueSport.texte, null) {
        TitreSport("Tout", if (choisi == null) Color(0xFF141516) else TenueSport.pale, (taille.value * 0.3f).sp, lignes = 1)
    }
    for (f in FamilleSport.entries) {
        val oui = f == choisi
        Rond(f.nom, oui, teinteSport(f), f) { PictoSport(f.picto, if (oui) Color(0xFF0B1020) else teinteSport(f), taille * 0.5f) }
    }
}

/** La course terminée (planche G) : le temps en héros, le record contre le fantôme, ce que l'on sait déjà de la saison. */
@Composable
private fun CourseTerminee(r: ResultatCourse, territoire: Double?, saison: Int?, te: Double?, onRelis: () -> Unit, modifier: Modifier, onFerme: () -> Unit) {
    val forme = RoundedCornerShape(28.dp)
    // Un peu sous le milieu, comme sur la planche G (son haut à 252 sur 892).
    Column(modifier.padding(top = 54.dp).padding(20.dp).widthIn(max = 420.dp).fillMaxWidth()
        .drawBehind { ombreBoite(Color.Black, 0f, 40.dp.toPx(), 80.dp.toPx(), -20.dp.toPx(), 28.dp.toPx()) }
        .clip(forme).background(Brush.verticalGradient(listOf(Color(0xFF182339), Color(0xFF0D1423))))
        .drawBehind {
            // Un seul halo orange, en haut du panneau.
            val c = Offset(size.width / 2, 0f)
            scale(1.2f * size.width / (0.6f * size.height * 2f).coerceAtLeast(1f), 1f, c) {
                drawCircle(Brush.radialGradient(0f to TenueSport.orange.copy(alpha = 0.16f), 0.6f to Color.Transparent, center = c, radius = size.height), size.height, c)
            }
            // Le reflet d'un pixel, qui suit le haut du contour.
            refletHaut(Color(0x14FFFFFF), 28.dp.toPx(), 1.dp.toPx())
        }
        .border(1.dp, TenueSport.orange.copy(alpha = 0.38f), forme).padding(start = 21.dp, end = 21.dp, top = 27.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        TitreSport("Course terminée", TenueSport.orange, 15.sp, espace = 0.14.em)
        Chiffre(r.chrono(), 68.sp, TenueSport.texte, Modifier.padding(top = 4.5.dp, bottom = 6.5.dp).offset(x = 1.5.dp), poids = FontWeight.Light, aligne = true, espace = (-0.033).em)
        if (r.record) Row(Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(TenueSport.ambre.copy(alpha = 0.10f))
            .border(1.dp, TenueSport.ambre.copy(alpha = 0.4f), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            PictoSport("star", TenueSport.ambre, 15.dp)
            TitreSport("Nouveau record · " + r.ecart(), TenueSport.ambre, 14.sp, Modifier.padding(start = 8.dp), lignes = 1, espace = 0.06.em)
        } else TitreSport(r.ecart(), TenueSport.pale, 14.sp, espace = 0.06.em)
        Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CaseMesure("Territoire", territoire?.let { "${it.toInt()}" } ?: "—", Modifier.weight(1f), "%".takeIf { territoire != null })
            CaseMesure("Saison", saison?.let { "$it" } ?: "—", Modifier.weight(1f))
            CaseMesure("Training Effect", te?.let { "%.1f".format(java.util.Locale.FRANCE, it) } ?: "montre", Modifier.weight(1.45f),
                couleur = if (te != null) TenueSport.texte else TenueSport.pale, sport = te == null)
        }
        if (te == null) {
            Text("Le Training Effect et les sommets s'ajoutent quand la montre a envoyé la séance.", Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 13.dp, bottom = 1.dp),
                style = TextStyle(fontFamily = Barlow, fontSize = 12.sp, color = TenueSport.sourd, lineHeight = 16.8.sp))
            BoutonTenue("Relire la montre", Modifier.padding(top = 16.dp).fillMaxWidth(), onClick = onRelis)
        }
        BoutonTenue("Fermer", Modifier.padding(top = if (te == null) 10.dp else 16.dp).fillMaxWidth(), onClick = onFerme)
    }
}

/** Un médaillon à débloquer (planche G) : un filet et un halo ambre, l'anneau au trait. */
@Composable
internal fun Medaille(picto: String, titre: String, sous: String) {
    val forme = RoundedCornerShape(16.dp)
    Row(Modifier.widthIn(min = 196.dp).clip(forme).background(Color(0x08FFFFFF))
        .drawBehind { drawRect(Brush.radialGradient(0f to TenueSport.ambre.copy(alpha = 0.15f), 0.6f to Color.Transparent, center = Offset.Zero, radius = size.maxDimension * 1.2f)) }
        .border(1.dp, TenueSport.ambre.copy(alpha = 0.38f), forme)
        .padding(start = 11.dp, end = 15.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).border(1.5.dp, TenueSport.ambre.copy(alpha = 0.75f), CircleShape), contentAlignment = Alignment.Center) {
            PictoSport(picto, TenueSport.ambre, 18.dp)
        }
        Column(Modifier.padding(start = 11.dp)) {
            TitreSport(titre, TenueSport.texte, 16.sp, Modifier.offset(y = (-1).dp), lignes = 1)
            Courant(sous, TenueSport.pale, 12.sp, Modifier.offset(y = (-0.5).dp), lignes = 1)
        }
    }
}

/** Une case d'équipement (planche G) : la marque, le modèle, et une coche verte (au casier) ou une alerte ambre (manque). */
@Composable
internal fun PuceMateriel(titre: String, sous: String?, picto: String, c: Color) {
    val forme = RoundedCornerShape(14.dp)
    Row(Modifier.widthIn(min = 150.dp).ombresDouces(14.dp).clip(forme).background(Color(0x08FFFFFF)).border(1.dp, c.copy(alpha = 0.4f), forme).padding(start = 13.dp, end = 11.dp, top = 9.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f, fill = false).widthIn(min = 100.dp).offset(y = (-1).dp)) {
            TitreSport(titre, TenueSport.texte, 15.sp, lignes = 1)
            sous?.let { Courant(it, TenueSport.pale, 12.sp, lignes = 1) }
        }
        PictoSport(picto, c, 20.dp, Modifier.padding(start = 8.dp))
    }
}

@Composable
internal fun Titre(t: String, haut: Dp = 11.dp) = Etiquette(t, Modifier.padding(top = haut, bottom = 10.dp))

@Composable
internal fun Ligne(picto: String, c: Color, t: String) =
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        PictoSport(picto, c, 16.dp); Courant(t, TenueSport.texte, 14.5.sp, Modifier.padding(start = 9.dp))
    }
