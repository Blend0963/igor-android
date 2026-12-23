package work.igor.explorer.ecrans.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.Difficulte
import work.igor.commun.explorer.FicheCourse
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.TraceGpx
import work.igor.commun.explorer.accesMin
import work.igor.commun.explorer.Piste
import work.igor.commun.explorer.Pistes
import work.igor.commun.explorer.Sentiers
import work.igor.commun.montre.CollectionSommets
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import work.igor.explorer.ecrans.etat.DessinSport
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.MoteurIgorSport
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.ResultatCourse
import work.igor.explorer.ecrans.sport.*
import androidx.compose.ui.unit.em
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight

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
 * fenêtre idéale, « Où courir ? » ; à gauche : les sports ; l'invitation d'Igor ; en bas : le territoire et le carrousel
 * des courses, ou la fiche de la course choisie ; la course terminée par-dessus tout.
 */
@Composable
fun BoxScope.EcranIgorSport(
    etat: ExplorerEtat, ctx: ContexteExplorer, haut: Modifier, largeurMax: Dp, largeurPanneau: Dp, hauteurPanneau: Dp,
    large: Boolean, boutons: @Composable (Modifier) -> Unit,
) {
    val s = etat.sport
    val client = remember(ctx.geo) { ctx.geo?.let { ClientCarteSport(it) } }
    val moteur = remember(ctx, client) { MoteurIgorSport(etat, client, ctx.igor, ctx.carte) }
    LaunchedEffect(moteur) { moteur.suis() }
    // Une séance ouverte dans Igor Sport : la carte seule (le moteur continue de lire et de dessiner).
    if (s.epure.collectAsState().value) return
    val portee = rememberCoroutineScope()
    val donnees by s.donnees.collectAsState()
    val departs by s.departs.collectAsState()
    val choisi by s.choisi.collectAsState()
    val ficheOuverte by s.ficheOuverte.collectAsState()
    val resultat by etat.course.resultat.collectAsState()
    val maintenant = remember(donnees) { s.horloge() }
    val fenetre = remember(donnees) { donnees?.let { CarteSport.fenetre(it.heures, maintenant, java.time.ZoneId.systemDefault()) } }
    val invitation = remember(donnees, departs) { MoteurIgorSport.invitation(donnees, departs.firstOrNull(), maintenant) }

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
        if (resultats.isNotEmpty()) ListeLieux(resultats.map { it.first }, Modifier.padding(top = 6.dp).widthIn(max = largeurMax)) { i -> resultats.getOrNull(i)?.let { (_, p) -> s.vaA(p); ctx.carte.recentre(p, 12.0) } }
        if (!ficheOuverte && choisi == null) invitation?.let { t -> Invitation(t, Modifier.padding(top = 12.dp).widthIn(max = largeurMax)) { departs.firstOrNull()?.let(s::choisis) } }
        BandeauCourse(etat, ctx.carte, Modifier.padding(top = 10.dp).widthIn(max = largeurMax))
        // Sous l'invitation : 13 dp sur la planche ; sans elle (fiche ouverte, course choisie) : 11.
        val invite = !ficheOuverte && choisi == null && invitation != null
        boutons(Modifier.align(Alignment.End).padding(top = if (invite) 11.dp else 9.5.dp))
    }
    if (!large) FiltresSport(s.filtre.collectAsState().value, s::filtre, Modifier.align(Alignment.CenterStart).padding(start = 16.dp, bottom = 4.dp))

    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
        val avis by s.avis.collectAsState()
        val charge by s.charge.collectAsState()
        if (!ficheOuverte && etat.sentiers.piste.collectAsState().value == null) Row(Modifier.padding(start = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            donnees?.territoire?.let { t -> BadgeTerritoire(t.pct) }
            (if (charge) "Igor cherche des départs…" else avis)?.let { a -> Texte(a, Couleurs.pale, 13.sp, Modifier.padding(start = 10.dp)) }
        }
        val fiche by s.fiche.collectAsState()
        val c = choisi
        val piste by etat.sentiers.piste.collectAsState()
        val p = piste
        if (ficheOuverte && c != null) {
            Feuille(onFerme = { s.ficheOuverte.value = false }, hauteurMax = hauteurPanneau, modifier = Modifier.widthIn(max = largeurPanneau), pied = { BoutonsFicheCourse(etat, ctx, c, fiche) }, fond = TenueSport.feuille, filet = TenueSport.filetFeuille,
                // La fiche monte toujours à la même hauteur (planche G : son haut à 326 sur 892), et s'étire jusqu'en bas.
                hauteurMin = hauteurPanneau * 0.794f, marge = 18.dp, sousPoignee = 14.dp, rayon = 30.dp, surPoignee = 11.dp, ombre = 0.55f, ombreHaut = 30.dp, ombreFlou = 60.dp) {
                FicheCourseSport(etat, ctx, c, fiche)
            }
        } else if (p != null) {
            Feuille(onFerme = { etat.sentiers.piste.value = null }, hauteurMax = hauteurPanneau, modifier = Modifier.widthIn(max = largeurPanneau), fond = TenueSport.feuille, filet = TenueSport.filetFeuille,
                marge = 18.dp, sousPoignee = 15.dp, rayon = 30.dp, surPoignee = 11.dp, ombre = 0.55f, ombreHaut = 30.dp, ombreFlou = 60.dp) {
                FichePisteSport(etat, p)
            }
        } else if (departs.isNotEmpty()) {
            Carrousel(departs, choisi, s.fantomeS.collectAsState().value, s.anime) { d -> if (d.id == choisi?.id) s.ouvreFiche() else s.choisis(d) }
        }
        if (!ficheOuverte && p == null) Spacer(Modifier.height(22.dp))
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

/** La bascule animée (planche A) : « IGOR SPORT » en grand pendant que la caméra se penche, et une vibration légère. */
@Composable
fun TitreBascule(etat: ExplorerEtat, modifier: Modifier = Modifier) {
    val mode by etat.carte.mode.collectAsState()
    var montre by remember { mutableStateOf(false) }
    var premier by remember { mutableStateOf(true) }
    // Par le point d'entrée unique du socle (croquis 176) : le même motif léger, le réglage d'Android respecté.
    val vibreur = work.igor.theme.retour()
    LaunchedEffect(mode) {
        if (premier) { premier = false; return@LaunchedEffect }
        if (mode != ModeCarte.SPORT) return@LaunchedEffect
        vibreur.cran()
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
    // La pilule de la saison (38 dp) ; l'objectif réglé dans l'application : une jauge fine au bas de la pilule.
    Box(Modifier.height(38.dp).flottant(19.dp)) {
        Row(Modifier.align(Alignment.Center).padding(start = 12.dp, end = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            PictoSport("medaille", TenueSport.orange, 17.dp, Modifier.offset(x = (-1).dp))
            if (!court) TitreSport("Saison ${java.time.Year.now().value} · ", TenueSport.texte, 13.sp, Modifier.padding(start = 8.dp), lignes = 1, espace = 0.06.em)
            Chiffre(c.objectif?.let { "$saison / $it" } ?: "$saison", 13.sp, TenueSport.texte, Modifier.padding(start = if (court) 8.dp else 3.dp), poids = FontWeight.Medium)
            TitreSport(if (c.objectif != null || saison > 1) " sommets" else " sommet", TenueSport.texte, 13.sp, Modifier.padding(start = 5.dp), lignes = 1, espace = 0.06.em)
        }
        c.objectif?.let { o ->
            JaugeFine((saison.toFloat() / o).coerceIn(0f, 1f), Modifier.matchParentSize().padding(start = 15.dp, end = 15.dp, bottom = 1.dp).wrapContentHeight(Alignment.Bottom), hauteur = 2.5.dp)
        }
    }
}

@Composable
private fun TuileFenetre(texte: String, modifier: Modifier = Modifier) {
    // 116 × 50 (planche G) ; l'intitulé, tout petit, nettement sous l'heure.
    Row(modifier.size(116.dp, 50.dp).flottant(18.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        PictoSport("soleil", TenueSport.ambre, 21.dp)
        Column(Modifier.padding(start = 8.dp)) {
            Chiffre(texte, 15.sp, TenueSport.texte, Modifier.offset(y = (-1.5).dp), poids = FontWeight.Medium)
            Text("FENÊTRE IDÉALE", Modifier.padding(top = 5.dp), style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 8.sp, color = TenueSport.pale, letterSpacing = 0.09.em, lineHeight = 10.sp),
                maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)
        }
    }
}

/** « Où courir ? » : chercher un lieu (igor-geo, sorties/lieux) ; les départs viennent autour de lui. */
@Composable
private fun ChercheSport(ouvert: Boolean, modifier: Modifier, onCherche: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    Row(modifier.height(50.dp).flottant(25.dp, if (ouvert) TenueSport.orange.copy(alpha = 0.6f) else TenueSport.filet).padding(horizontal = 17.dp),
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

/** « IGOR · ON Y VA ? » : le ciel, la Body Battery et l'agenda le permettent ; jamais un reproche. Signé par l'œil. */
@Composable
private fun Invitation(texte: String, modifier: Modifier, onVoir: () -> Unit) {
    Row(modifier.fillMaxWidth().flottant(20.dp).clickable(role = Role.Button, onClick = onVoir).padding(start = 17.dp, end = 17.dp, top = 14.dp, bottom = 16.dp)) {
        OeilSport(22.dp, Modifier.padding(top = 1.dp))
        Column(Modifier.padding(start = 12.dp)) {
            TitreSport("Igor · on y va ?", TenueSport.pale, 13.sp, espace = 0.1.em)
            Courant(texte, TenueSport.texte, 14.5.sp, Modifier.padding(top = 5.5.dp))
        }
    }
}

/** Les disciplines, en colonne à gauche (planche G) : « TOUT » en tête, la choisie en orange. */
@Composable
private fun FiltresSport(choisi: FamilleSport?, onSport: (FamilleSport?) -> Unit, modifier: Modifier, enLigne: Boolean = false) {
    val fond = modifier.flottant(if (enLigne) 21.dp else 26.dp).padding(if (enLigne) 2.dp else 6.dp)
    if (enLigne) Row(fond, horizontalArrangement = Arrangement.spacedBy(2.dp)) { BoutonsSports(choisi, onSport, 32.dp) }
    else Column(fond, verticalArrangement = Arrangement.spacedBy(4.dp)) { BoutonsSports(choisi, onSport, 42.dp) }
}

@Composable
private fun BoutonsSports(choisi: FamilleSport?, onSport: (FamilleSport?) -> Unit, taille: Dp) {
        val tout = choisi == null
        Box(Modifier.size(taille).then(if (tout) Modifier.rondActif() else Modifier.clip(CircleShape))
            .clickable(role = Role.Tab) { onSport(null) }.semantics { contentDescription = "Toutes les disciplines"; selected = tout },
            contentAlignment = Alignment.Center) {
            TitreSport("Tout", if (tout) TenueSport.encre else TenueSport.pale, (taille.value * 0.29f).sp, lignes = 1)
        }
        for (f in FamilleSport.entries) {
            val oui = f == choisi
            Box(Modifier.size(taille).then(if (oui) Modifier.rondActif() else Modifier.clip(CircleShape))
                .clickable(role = Role.Tab) { onSport(f) }.semantics { contentDescription = f.nom; selected = oui },
                contentAlignment = Alignment.Center) {
                PictoSport(f.picto, if (oui) TenueSport.encre else TenueSport.pale, taille * 0.5f)
            }
        }
}

@Composable
private fun BadgeTerritoire(pct: Double) {
    Row(Modifier.height(40.dp).flottant(20.dp).padding(start = 15.dp, end = 17.dp), verticalAlignment = Alignment.CenterVertically) {
        Chiffre("${pct.toInt()} %", 19.sp, TenueSport.sarcelle)
        Etiquette("Territoire découvert", Modifier.padding(start = 9.5.dp), taille = 10.5.sp, espace = 0.14.em)
    }
}

/** Le carrousel des courses (planche G) : elles arrivent une à une, la plus proche d'abord, avec un petit rebond. */
@Composable
private fun Carrousel(departs: List<DepartCourse>, choisi: DepartCourse?, fantomeS: Int?, anime: Boolean, onCourse: (DepartCourse) -> Unit) {
    val inspection = !anime
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(departs, key = { _, d -> d.id }) { i, d ->
            // Sans animation (les captures), la carte est déjà là.
            val monte = remember(d.id) { Animatable(if (inspection) 1f else 0f) }
            LaunchedEffect(d.id) { delay(40L * i.coerceAtMost(12)); monte.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
            CarteCourse(d, d.id == choisi?.id, if (d.id == choisi?.id) fantomeS else null,
                Modifier.graphicsLayer { alpha = monte.value; translationY = (1f - monte.value) * 40f }) { onCourse(d) }
        }
    }
}

@Composable
private fun CarteCourse(d: DepartCourse, choisie: Boolean, fantomeS: Int?, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.width(262.dp).flottant(20.dp, if (choisie) TenueSport.orange.copy(alpha = 0.55f) else TenueSport.filet)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Course ${d.nom}" }.padding(start = 17.dp, end = 17.dp, top = 14.dp, bottom = 17.5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Etiquette(d.sport.nom + (d.eloignementKm?.let { " · à ≈ ${accesMin(it)} min" } ?: ""), Modifier.weight(1f), TenueSport.orangeClair)
            fantomeS?.let { PictoSport("star", TenueSport.bleu, 13.dp); Chiffre(duree(it), 13.sp, TenueSport.bleu, Modifier.padding(start = 3.dp)) }
        }
        TitreSport(d.nom, TenueSport.texte, 21.sp, Modifier.padding(top = 6.dp), lignes = 1)
        Courant(listOfNotNull("${DessinSport.km1(d.distanceKm)} km", d.monteeM?.let { "D+ ${milliers(it.toInt())} m" }, d.tempsMin?.let(CarteSport::duree)).joinToString(" · "),
            TenueSport.pale, 13.sp, Modifier.padding(top = 2.5.dp), lignes = 1)
        if (choisie) Courant("Touchez encore pour la fiche", TenueSport.orangeClair, 12.sp, Modifier.padding(top = 4.dp))
    }
}

/** La fiche d'une course (planche G) : étiquettes, titre, mesures, profil, à débloquer, équipement, « Démarrer → montre ». */
@Composable
private fun FicheCourseSport(etat: ExplorerEtat, ctx: ContexteExplorer, d: DepartCourse, f: FicheCourse?) {
    val s = etat.sport
    val donnees by s.donnees.collectAsState()
    val lieux by s.lieux.collectAsState()
    val fantomeS by s.fantomeS.collectAsState()
    val complete by s.ficheComplete.collectAsState()
    val portee = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
        Row(Modifier.debordeDroite(20.dp).coupe().horizontalScroll(rememberScrollState()).padding(end = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pilule(d.sport.nom, petite = true, plein = TenueSport.orange)
            val diff = Difficulte.de(d.distanceKm, d.monteeM)
            Pilule(diff.nom, petite = true, avant = {
                // Les chevrons de la difficulté, espacés (planche G).
                Box(Modifier.padding(end = 6.dp).width((12 + 9 * (diff.chevrons - 1)).dp)) { repeat(diff.chevrons) { i -> PictoSport("chevron-right", TenueSport.pale, 12.dp, Modifier.offset(x = (9 * i).dp)) } }
            })
            d.eloignementKm?.let { Pilule("À ≈ ${accesMin(it)} min · ${DessinSport.km1(it)} km", petite = true) }
        }
        TitreSport(d.nom, TenueSport.texte, 32.sp, Modifier.padding(top = 8.dp), espace = 0.012.em)
        Courant(listOfNotNull(if (d.boucle) "Boucle" else "Départ", d.reseau, d.source.uppercase()).joinToString(" · "), TenueSport.pale, 13.sp, Modifier.padding(top = 2.dp))
        Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CaseMesure("Distance", DessinSport.km1(d.distanceKm), Modifier.weight(1f), "km")
            (f?.monteeM ?: d.monteeM).let { m -> CaseMesure("D+", m?.let { milliers(it.toInt()) } ?: "—", Modifier.weight(1f), "m".takeIf { m != null }, if (m != null) TenueSport.texte else TenueSport.sourd) }
            CaseMesure("Estimé", d.tempsMin?.let(CarteSport::duree) ?: "—", Modifier.weight(1f), couleur = if (d.tempsMin != null) TenueSport.texte else TenueSport.sourd)
            CaseMesure("Fantôme", fantomeS?.let(::duree) ?: "—", Modifier.weight(1f), couleur = if (fantomeS != null) TenueSport.bleu else TenueSport.sourd)
        }
        f?.profil?.let { p -> if (p.count { it != null } >= 2) Profil(p, Modifier.padding(top = 10.dp).fillMaxWidth().height(74.dp)) }
        val debloque = remember(f, lieux, donnees) { f?.let { CarteSport.aDebloquer(it.points, lieux, donnees?.collection, donnees?.territoire) } }
        if (debloque != null && (debloque.sommets.isNotEmpty() || debloque.territoirePct != null)) {
            Titre("À débloquer")
            // Les médaillons (planche G) : un sommet nouveau de la saison, la part de territoire découverte.
            Row(Modifier.debordeDroite(20.dp).coupe().horizontalScroll(rememberScrollState()).padding(end = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                debloque.sommets.forEach { x -> Medaille("medaille", x.nom?.takeIf { it.isNotBlank() } ?: "Un sommet", x.alt?.let { "sommet ${milliers(it.toInt())} m" } ?: "sommet") }
                debloque.territoirePct?.let { Medaille("terrain", "Territoire", "+${"%.1f".format(java.util.Locale.FRANCE, it)} % découvert") }
            }
        }
        val conseils = remember(d.sport, donnees) { CarteSport.conseils(d.sport, donnees?.casier ?: emptyList()) }
        if (donnees != null) {
            Titre("Équipement conseillé", 10.dp)
            // Une case par place (planche G) : la marque et une coche verte, ou une alerte ambre quand rien ne convient au casier.
            Row(Modifier.debordeDroite(20.dp).coupe().horizontalScroll(rememberScrollState()).padding(end = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                conseils.forEach { k ->
                    val o = k.objet
                    if (o != null) PuceMateriel(o.marque ?: o.nom, o.nom.takeIf { o.marque != null }, "check", TenueSport.vert)
                    else PuceMateriel(k.place.name.replace('_', ' '), "manque au casier", "alerte", TenueSport.ambre)
                }
            }
        }
        if (complete && f != null) {
            if (f.abris.isNotEmpty()) {
                Titre("Abris et points d'eau")
                f.abris.forEach { a -> Ligne("refuge", TenueSport.sourd, "${a.nom} · ${a.sorte} · à ${a.distanceM} m du tracé") }
            }
            f.pointHautM?.let { Ligne("terrain", TenueSport.sourd, "Point haut : $it m") }
            if (f.credits.isNotEmpty()) Courant(f.credits.joinToString(" · "), TenueSport.sourd, 12.sp, Modifier.padding(top = 10.dp))
        }
    }
}

/**
 * Les deux boutons de la fiche de course, au pied de la feuille : ils ne défilent pas avec elle, donc restent sous le
 * doigt sur un écran bas (autoradio 1024×600), et la lueur de « Démarrer » n'est pas rognée par le défilement.
 */
@Composable
private fun BoutonsFicheCourse(etat: ExplorerEtat, ctx: ContexteExplorer, d: DepartCourse, f: FicheCourse?) {
    val s = etat.sport
    val complete by s.ficheComplete.collectAsState()
    val portee = rememberCoroutineScope()
    // 10 dp sous le contenu (la feuille) + 2 ici : les 12 de la planche.
    Row(Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val montre = ctx.actions.montrePossible()
        BoutonTenue(if (montre) "Démarrer → montre" else "Démarrer", Modifier.weight(196f), principal = true, actif = f != null) {
            val ff = f ?: return@BoutonTenue
            if (montre) ctx.actions.envoieMontre(TraceGpx(ff.nom, listOf(ff.points), emptyList(), d.distanceKm, ff.monteeM ?: 0.0))
            s.ficheOuverte.value = false
            portee.launch { etat.course.lance(ff.points, ctx.carte) { ctx.igor?.fantome(it) } }
        }
        BoutonTenue(if (complete) "Y aller" else "Fiche complète", Modifier.weight(165f)) {
            if (!complete) s.ficheComplete.value = true else yAller(etat, ctx, d)
        }
    }
}

/** « Y aller » : la course se prépare dans Explorer (Igor Sport ne calcule pas de trajet, croquis 149). */
private fun yAller(etat: ExplorerEtat, ctx: ContexteExplorer, d: DepartCourse) {
    if (ctx.actions.yAller(d.depart, d.nom)) return
    etat.carte.basculeMode(ModeCarte.VILLE)
    etat.itineraires.allerVers(d.depart, d.nom)
    etat.panneaux.ouvre(Panneau.ITINERAIRES)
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

/** La fiche d'une piste touchée (planche G) : couleur, nom, longueur, la collection de la station, « Y aller ». */
@Composable
private fun FichePisteSport(etat: ExplorerEtat, p: Piste) {
    val teinte = teintePiste(p.sorte, p.niveau)
    val pistes by etat.sentiers.pistes.collectAsState()
    val longueurM = remember(p) { p.traces.sumOf { t -> t.zipWithNext { a, b -> Sentiers.distanceM(a, b) }.sum() } }
    val niveaux = listOf(Piste.Niveau.VERT, Piste.Niveau.BLEU, Piste.Niveau.ROUGE, Piste.Niveau.NOIR)
    Column(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 7.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pilule(if (p.sorte == Piste.Sorte.REMONTEE) "Remontée" else ("Piste " + p.niveau.mot).trim(), petite = true, plein = teinte)
            Pilule(p.sorte.mot, petite = true)
            Pilule("OSM", petite = true)
        }
        TitreSport(Pistes.titre(p), TenueSport.texte, 32.sp, Modifier.padding(top = 9.5.dp), espace = 0.012.em)
        Courant(Pistes.sousTitre(p), TenueSport.pale, 13.sp, Modifier.padding(top = 2.dp))
        Row(Modifier.padding(top = 15.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (longueurM >= 1000) CaseMesure("Longueur", DessinSport.km1(longueurM / 1000), Modifier.weight(1f), "km")
            else CaseMesure("Longueur", "${longueurM.toInt()}", Modifier.weight(1f), "m")
            CaseMesure("Vos descentes", "—", Modifier.weight(1f), couleur = TenueSport.sourd)
            CaseMesure("Vit. max", "—", Modifier.weight(1f), couleur = TenueSport.sourd)
        }
        Text("Vos descentes et la vitesse max viendront des séances de ski de la montre ; elles ne sont pas encore reliées aux pistes.",
            Modifier.padding(top = 13.dp), style = TextStyle(fontFamily = Barlow, fontSize = 12.sp, color = TenueSport.sourd, lineHeight = 16.8.sp))
        // La collection de la station : les pistes chargées autour, par couleur.
        val parNiveau = remember(pistes) { pistes.filter { it.sorte == Piste.Sorte.ALPIN }.groupingBy { it.niveau }.eachCount() }
        if (parNiveau.isNotEmpty()) {
            Titre("Collection de la station", 13.dp)
            Spacer(Modifier.height(2.5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                niveaux.forEach { n ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // La pastille noire garde ses 14 dp ; son cerne est autour (17 hors tout, planche G).
                        val teinteNiveau = if (n == Piste.Niveau.NOIR) Color(0xFF0A0C10) else teintePiste(Piste.Sorte.ALPIN, n)
                        Box(Modifier.size(14.dp).drawBehind {
                            if (n == Piste.Niveau.NOIR) drawCircle(TenueSport.texte.copy(alpha = 0.6f), size.minDimension / 2 + 0.75.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                            drawCircle(teinteNiveau)
                        })
                        Chiffre("${parNiveau[n] ?: 0}", 15.sp, TenueSport.texte, Modifier.padding(start = 7.dp))
                    }
                }
            }
        }
        Titre("Légende", 12.dp)
        Spacer(Modifier.height(2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            niveaux.forEach { n ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(18.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(teintePiste(Piste.Sorte.ALPIN, n)))
                    Courant(n.mot, TenueSport.pale, 13.sp, Modifier.padding(start = 6.dp))
                }
            }
        }
        val bas = p.traces.maxByOrNull { it.size }?.lastOrNull()
        BoutonTenue("Y aller → guidage", Modifier.padding(top = 16.dp).fillMaxWidth(), principal = true, actif = bas != null) {
            val b = bas ?: return@BoutonTenue
            etat.sentiers.piste.value = null
            etat.carte.basculeMode(ModeCarte.VILLE)
            etat.itineraires.allerVers(b, Pistes.titre(p))
            etat.panneaux.ouvre(Panneau.ITINERAIRES)
        }
    }
}

/** La couleur d'une piste dans les teintes du thème : celles du balisage ; la noire s'éclaircit pour rester lisible sur la nuit. */
private fun teintePiste(s: Piste.Sorte, n: Piste.Niveau) = when {
    s != Piste.Sorte.ALPIN && s != Piste.Sorte.REMONTEE && n !in listOf(Piste.Niveau.VERT, Piste.Niveau.BLEU, Piste.Niveau.ROUGE, Piste.Niveau.NOIR) -> couleur(Pistes.couleur(s, n))
    n == Piste.Niveau.NOIR -> TenueSport.texte
    n == Piste.Niveau.VERT -> TenueSport.vert
    n == Piste.Niveau.BLEU -> TenueSport.bleu
    n == Piste.Niveau.ROUGE -> TenueSport.pisteRouge
    else -> couleur(Pistes.couleur(s, n))
}

/** Un médaillon à débloquer (planche G) : un filet et un halo ambre, l'anneau au trait. */
@Composable
private fun Medaille(picto: String, titre: String, sous: String) {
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
private fun PuceMateriel(titre: String, sous: String?, picto: String, c: Color) {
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
private fun Titre(t: String, haut: Dp = 11.dp) = Etiquette(t, Modifier.padding(top = haut, bottom = 10.dp))

@Composable
private fun Ligne(picto: String, c: Color, t: String) =
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        PictoSport(picto, c, 16.dp); Courant(t, TenueSport.texte, 14.5.sp, Modifier.padding(start = 9.dp))
    }

/** Le profil de la course (altitudes de l'IGN) en orange, un fondu sous la courbe ; les trous (null) sont sautés. */
@Composable
private fun Profil(p: List<Double?>, modifier: Modifier) {
    Canvas(modifier) {
        val v = p.filterNotNull(); val min = v.min(); val max = v.max(); val h = (max - min).coerceAtLeast(1.0)
        val haut = size.height - 14.dp.toPx()
        val chemin = Path(); var leve = true
        var debut: Offset? = null; var dernier: Offset? = null
        val plein = Path()
        fun ferme() { val a = debut; val b = dernier; if (a != null && b != null) { plein.lineTo(b.x, size.height); plein.lineTo(a.x, size.height); plein.close() }; debut = null }
        p.forEachIndexed { i, a ->
            if (a == null) { ferme(); leve = true; return@forEachIndexed }
            val o = Offset(size.width * i / (p.size - 1).coerceAtLeast(1), 2.dp.toPx() + (haut * (1 - (a - min) / h)).toFloat())
            if (leve) { chemin.moveTo(o.x, o.y); plein.moveTo(o.x, o.y); debut = o } else { chemin.lineTo(o.x, o.y); plein.lineTo(o.x, o.y) }
            leve = false; dernier = o
        }
        ferme()
        drawPath(plein, Brush.verticalGradient(listOf(TenueSport.orange.copy(alpha = 0.28f), Color.Transparent)))
        drawPath(chemin, TeintesSport.orange, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

private fun duree(s: Int) = if (s >= 3600) "%d:%02d".format(s / 3600, (s % 3600) / 60) else "%d:%02d".format(s / 60, s % 60)
private fun milliers(n: Int) = if (n >= 1000) "${n / 1000}\u202F%03d".format(n % 1000) else "$n"
