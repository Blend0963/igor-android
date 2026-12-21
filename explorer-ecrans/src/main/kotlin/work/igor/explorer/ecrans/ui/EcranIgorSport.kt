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

/** Les couleurs de la carte Sport (croquis 148) : l'orange de l'aube, l'or des sommets, le rose de ce qui manque. */
private object TeintesSport {
    val orange = Color(0xFFFF6A2B)
    val or = Color(0xFFFFC83D)
    val rose = Color(0xFFFF4F9A)
    val nuit = Color(0xFF0E1726)
    val voile = Color(0xE60E1726)
}

private fun couleur(hex: String) = Color(android.graphics.Color.parseColor(hex))

/** Un texte du mode Sport : Barlow Condensed italique, en capitales si demandé. */
@Composable
private fun TexteSport(t: String, couleur: Color = Couleurs.texte, taille: TextUnit = 15.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE) =
    Text(t, modifier, style = TextStyle(fontFamily = BarlowSport, fontWeight = FontWeight.SemiBold, fontSize = taille, color = couleur, letterSpacing = 0.4.sp), maxLines = lignes)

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

    Column(haut.fillMaxWidth()) {
        Row(Modifier.widthIn(max = largeurMax).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Écran large et bas (tablette couchée) : les sports en ligne, en haut.
            if (large) FiltresSport(s.filtre.collectAsState().value, s::filtre, Modifier, enLigne = true)
            Spacer(Modifier.weight(1f))
            donnees?.collection?.let { c -> PastilleSaison(c, court = large) }
        }
        Row(Modifier.padding(top = 8.dp).widthIn(max = largeurMax).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ChercheSport(s.recherche.collectAsState().value.isNotEmpty(), Modifier.weight(1f)) { q -> portee.launch { moteur.cherche(q) } }
            fenetre?.let { f -> TuileFenetre(f.texte(), Modifier.padding(start = 8.dp)) }
        }
        val resultats by s.recherche.collectAsState()
        if (resultats.isNotEmpty()) ListeLieux(resultats.map { it.first }, Modifier.padding(top = 6.dp).widthIn(max = largeurMax)) { i -> resultats.getOrNull(i)?.let { (_, p) -> s.vaA(p); ctx.carte.recentre(p, 12.0) } }
        if (!ficheOuverte && choisi == null) invitation?.let { t -> Invitation(t, Modifier.padding(top = 10.dp).widthIn(max = largeurMax)) { departs.firstOrNull()?.let(s::choisis) } }
        BandeauCourse(etat, ctx.carte, Modifier.padding(top = 10.dp).widthIn(max = largeurMax))
        boutons(Modifier.align(Alignment.End).padding(top = 8.dp))
    }
    if (!large) FiltresSport(s.filtre.collectAsState().value, s::filtre, Modifier.align(Alignment.CenterStart).padding(start = 10.dp))

    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
        val avis by s.avis.collectAsState()
        val charge by s.charge.collectAsState()
        if (!ficheOuverte && etat.sentiers.piste.collectAsState().value == null) Row(Modifier.padding(start = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            donnees?.territoire?.let { t -> BadgeTerritoire(t.pct) }
            (if (charge) "Igor cherche des départs…" else avis)?.let { a -> Texte(a, Couleurs.pale, 13.sp, Modifier.padding(start = 10.dp)) }
        }
        val fiche by s.fiche.collectAsState()
        val c = choisi
        val piste by etat.sentiers.piste.collectAsState()
        val p = piste
        if (ficheOuverte && c != null) {
            Feuille(onFerme = { s.ficheOuverte.value = false }, hauteurMax = hauteurPanneau, modifier = Modifier.widthIn(max = largeurPanneau)) {
                FicheCourseSport(etat, ctx, c, fiche)
            }
        } else if (p != null) {
            Feuille(onFerme = { etat.sentiers.piste.value = null }, hauteurMax = hauteurPanneau, modifier = Modifier.widthIn(max = largeurPanneau)) {
                FichePisteSport(etat, p)
            }
        } else if (departs.isNotEmpty()) {
            Carrousel(departs, choisi, s.fantomeS.collectAsState().value, s.anime) { d -> if (d.id == choisi?.id) s.ouvreFiche() else s.choisis(d) }
        }
        Spacer(Modifier.height(12.dp))
    }
    resultat?.let { r ->
        // Le Training Effect est celui que la montre a calculé : lu dans sa séance une fois envoyée, jamais estimé ici.
        var te by remember(r) { mutableStateOf<Double?>(null) }
        var lu by remember(r) { mutableStateOf(0) }
        LaunchedEffect(r, lu) { te = try { ctx.igor?.effetEntrainement(r.debutMs) } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (_: Exception) { null } }
        CourseTerminee(r, donnees?.territoire?.pct, donnees?.collection?.saison, te, { lu++ }, Modifier.align(Alignment.Center)) { etat.course.resultat.value = null }
    }
}

/** La bascule animée (planche A) : « IGOR SPORT » en grand pendant que la caméra se penche, et une vibration légère. */
@Composable
fun TitreBascule(etat: ExplorerEtat, modifier: Modifier = Modifier) {
    val mode by etat.carte.mode.collectAsState()
    var montre by remember { mutableStateOf(false) }
    var premier by remember { mutableStateOf(true) }
    val vibreur = LocalHapticFeedback.current
    LaunchedEffect(mode) {
        if (premier) { premier = false; return@LaunchedEffect }
        if (mode != ModeCarte.SPORT) return@LaunchedEffect
        vibreur.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        montre = true; delay(work.igor.commun.explorer.ModeSport.DUREE_BASCULE_MS); montre = false
    }
    AnimatedVisibility(montre, modifier, enter = fadeIn(tween(250)), exit = fadeOut(tween(400))) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TexteSport("IGOR SPORT", Color.White, 54.sp)
            Box(Modifier.width(120.dp).height(4.dp).background(Brush.horizontalGradient(listOf(TeintesSport.orange, TeintesSport.or))))
        }
    }
}

@Composable
private fun PastilleSaison(c: CollectionSommets, court: Boolean) {
    val forme = RoundedCornerShape(12.dp)
    val saison = c.saison
    Column(Modifier.clip(forme).background(Couleurs.carteVoile).border(1.dp, Couleurs.trait, forme).padding(horizontal = 12.dp, vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picto("medaille", TeintesSport.or, 16.dp)
            val compte = c.objectif?.let { "$saison / $it SOMMETS" } ?: "$saison SOMMET${if (saison > 1) "S" else ""}"
            TexteSport((if (court) "" else "SAISON ${java.time.Year.now().value} · ") + compte, Couleurs.texte, 14.sp, Modifier.padding(start = 6.dp), lignes = 1)
        }
        // L'objectif de la saison (réglé dans l'application, page Sommets) : une barre d'or.
        c.objectif?.let { o ->
            val part = (saison.toFloat() / o).coerceIn(0f, 1f)
            Box(Modifier.padding(top = 5.dp).width(if (court) 110.dp else 170.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.trait)) {
                Box(Modifier.fillMaxWidth(part).height(4.dp).background(Brush.horizontalGradient(listOf(TeintesSport.orange, TeintesSport.or))))
            }
        }
    }
}

@Composable
private fun TuileFenetre(texte: String, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(14.dp)
    Column(modifier.clip(forme).background(Couleurs.carteVoile).border(1.dp, TeintesSport.or.copy(alpha = 0.5f), forme).padding(horizontal = 10.dp, vertical = 6.dp)) {
        TexteSport("☀ $texte", TeintesSport.or, 16.sp)
        Texte("FENÊTRE IDÉALE", Couleurs.pale, 10.sp, poids = FontWeight.Medium, espacement = 0.8.sp)
    }
}

/** « Où courir ? » : chercher un lieu (igor-geo, sorties/lieux) ; les départs viennent autour de lui. */
@Composable
private fun ChercheSport(ouvert: Boolean, modifier: Modifier, onCherche: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val forme = RoundedCornerShape(16.dp)
    Row(modifier.height(48.dp).clip(forme).background(Couleurs.carteVoile).border(1.dp, if (ouvert) TeintesSport.orange else Couleurs.trait, forme).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Picto("magnify", Couleurs.pale, 20.dp)
        Box(Modifier.padding(start = 8.dp).weight(1f)) {
            if (q.isEmpty()) Texte("Où courir ? Un village, un massif…", Couleurs.pale, 15.sp, lignes = 1)
            BasicTextField(q, { q = it.take(80) }, singleLine = true, cursorBrush = SolidColor(TeintesSport.orange),
                textStyle = TextStyle(fontFamily = Barlow, fontSize = 15.sp, color = Couleurs.texte),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onCherche(q) }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Chercher un lieu de sport" })
        }
    }
}

@Composable
private fun ListeLieux(noms: List<String>, modifier: Modifier, onLieu: (Int) -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth().clip(forme).background(Couleurs.carteVoile).border(1.dp, Couleurs.trait, forme)) {
        noms.forEachIndexed { i, n ->
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onLieu(i) }.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Picto("terrain", Couleurs.pale, 18.dp); Texte(n, Couleurs.texte, 15.sp, Modifier.padding(start = 10.dp), lignes = 1)
            }
        }
    }
}

/** « IGOR · ON Y VA ? » : le ciel, la Body Battery et l'agenda le permettent ; jamais un reproche. */
@Composable
private fun Invitation(texte: String, modifier: Modifier, onVoir: () -> Unit) {
    val forme = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxWidth().clip(forme).background(TeintesSport.voile).border(1.dp, TeintesSport.orange.copy(alpha = 0.6f), forme)
        .clickable(role = Role.Button, onClick = onVoir).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(TeintesSport.orange))
            TexteSport("IGOR · ON Y VA ?", TeintesSport.orange, 15.sp, Modifier.padding(start = 8.dp))
        }
        Texte(texte, Color.White, 15.sp, Modifier.padding(top = 6.dp))
    }
}

/** Les disciplines, en colonne à gauche (planche B, croquis 156) : « TOUT » en tête, la choisie dans sa couleur. */
@Composable
private fun FiltresSport(choisi: FamilleSport?, onSport: (FamilleSport?) -> Unit, modifier: Modifier, enLigne: Boolean = false) {
    val forme = RoundedCornerShape(22.dp)
    val fond = modifier.clip(forme).background(Couleurs.carteVoile).border(1.dp, Couleurs.trait, forme).padding(if (enLigne) 2.dp else 5.dp)
    if (enLigne) Row(fond, horizontalArrangement = Arrangement.spacedBy(2.dp)) { BoutonsSports(choisi, onSport, 32.dp) }
    else Column(fond, verticalArrangement = Arrangement.spacedBy(4.dp)) { BoutonsSports(choisi, onSport, 40.dp) }
}

@Composable
private fun BoutonsSports(choisi: FamilleSport?, onSport: (FamilleSport?) -> Unit, taille: Dp) {
        val tout = choisi == null
        Box(Modifier.size(taille).clip(CircleShape).background(if (tout) TeintesSport.or else Color.Transparent)
            .clickable(role = Role.Tab) { onSport(null) }.semantics { contentDescription = "Toutes les disciplines"; selected = tout },
            contentAlignment = Alignment.Center) {
            Texte("TOUT", if (tout) TeintesSport.nuit else Couleurs.pale, (taille.value * 0.26f).sp, poids = FontWeight.Bold)
        }
        for (f in FamilleSport.entries) {
            val oui = f == choisi
            Box(Modifier.size(taille).clip(CircleShape).background(if (oui) couleur(f.couleur) else Color.Transparent)
                .clickable(role = Role.Tab) { onSport(f) }.semantics { contentDescription = f.nom; selected = oui },
                contentAlignment = Alignment.Center) {
                Picto(f.picto, if (oui) TeintesSport.nuit else Couleurs.pale, taille * 0.55f)
            }
        }
}

@Composable
private fun BadgeTerritoire(pct: Double) {
    val forme = RoundedCornerShape(12.dp)
    Row(Modifier.clip(forme).background(TeintesSport.voile).border(1.dp, Couleurs.trait, forme).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Bottom) {
        TexteSport("${pct.toInt()} %", TeintesSport.or, 20.sp)
        Texte("TERRITOIRE DÉCOUVERT", Couleurs.pale, 10.sp, Modifier.padding(start = 6.dp, bottom = 3.dp), poids = FontWeight.Medium, espacement = 0.8.sp)
    }
}

/** Le carrousel des courses (planche B) : elles arrivent une à une, la plus proche d'abord, avec un petit rebond. */
@Composable
private fun Carrousel(departs: List<DepartCourse>, choisi: DepartCourse?, fantomeS: Int?, anime: Boolean, onCourse: (DepartCourse) -> Unit) {
    val inspection = !anime
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
    val forme = RoundedCornerShape(16.dp)
    val teinte = couleur(d.sport.couleur)
    Column(modifier.width(230.dp).clip(forme).background(TeintesSport.voile).border(if (choisie) 2.dp else 1.dp, if (choisie) teinte else Couleurs.trait, forme)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Course ${d.nom}" }.padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TexteSport(d.sport.nom.uppercase() + (d.eloignementKm?.let { " · À ≈ ${accesMin(it)} MIN" } ?: ""), teinte, 13.sp)
            Spacer(Modifier.weight(1f))
            fantomeS?.let { TexteSport("★" + duree(it), Color(0xFF8FD3FF), 13.sp) }
        }
        TexteSport(d.nom.uppercase(), Color.White, 20.sp, Modifier.padding(top = 2.dp), lignes = 1)
        Texte(listOfNotNull("${DessinSport.km1(d.distanceKm)} km", d.monteeM?.let { "D+ ${milliers(it.toInt())} m" }, d.tempsMin?.let(CarteSport::duree)).joinToString(" · "),
            Couleurs.pale, 13.sp, lignes = 1)
        if (choisie) Texte("Touchez encore pour la fiche", teinte, 12.sp, Modifier.padding(top = 4.dp))
    }
}

/** La fiche d'une course (planche C) : puces, titre, tuiles, profil, à débloquer, équipement, « Démarrer → montre ». */
@Composable
private fun FicheCourseSport(etat: ExplorerEtat, ctx: ContexteExplorer, d: DepartCourse, f: FicheCourse?) {
    val s = etat.sport
    val teinte = couleur(d.sport.couleur)
    val donnees by s.donnees.collectAsState()
    val lieux by s.lieux.collectAsState()
    val fantomeS by s.fantomeS.collectAsState()
    val complete by s.ficheComplete.collectAsState()
    val portee = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Puce(d.sport.nom.uppercase(), teinte, plein = true)
            val diff = Difficulte.de(d.distanceKm, d.monteeM)
            Puce("»".repeat(diff.chevrons) + " " + diff.nom.uppercase(), if (diff == Difficulte.DIFFICILE) TeintesSport.rose else Couleurs.pale)
            d.eloignementKm?.let { Puce("À ≈ ${accesMin(it)} MIN · ${DessinSport.km1(it)} KM", Couleurs.pale) }
        }
        TexteSport(d.nom.uppercase(), Color.White, 30.sp, Modifier.padding(top = 8.dp))
        Texte(listOfNotNull(if (d.boucle) "Boucle" else "Départ", d.reseau, d.source.uppercase()).joinToString(" · "), Couleurs.pale, 13.sp)
        Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tuile("DISTANCE", "${DessinSport.km1(d.distanceKm)} km", Modifier.weight(1f))
            Tuile("D+", (f?.monteeM ?: d.monteeM)?.let { "${milliers(it.toInt())} m" } ?: "—", Modifier.weight(1f))
            Tuile("ESTIMÉ", d.tempsMin?.let(CarteSport::duree) ?: "—", Modifier.weight(1f))
            Tuile("FANTÔME", fantomeS?.let(::duree) ?: "—", Modifier.weight(1f), Color(0xFF8FD3FF))
        }
        f?.profil?.let { p -> if (p.count { it != null } >= 2) Profil(p, Modifier.padding(top = 12.dp).fillMaxWidth().height(70.dp)) }
        val debloque = remember(f, lieux, donnees) { f?.let { CarteSport.aDebloquer(it.points, lieux, donnees?.collection, donnees?.territoire) } }
        if (debloque != null && (debloque.sommets.isNotEmpty() || debloque.territoirePct != null)) {
            Titre("À DÉBLOQUER")
            // Les médailles (planche C) : un sommet nouveau de la saison, la part de territoire découverte.
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                debloque.sommets.forEach { x -> Medaille("medaille", (x.nom?.takeIf { it.isNotBlank() } ?: "Un sommet").uppercase(), x.alt?.let { "sommet ${milliers(it.toInt())} m" } ?: "sommet") }
                debloque.territoirePct?.let { Medaille("terrain", "TERRITOIRE", "+${"%.1f".format(java.util.Locale.FRANCE, it)} % découvert") }
            }
        }
        val conseils = remember(d.sport, donnees) { CarteSport.conseils(d.sport, donnees?.casier ?: emptyList()) }
        if (donnees != null) {
            Titre("ÉQUIPEMENT CONSEILLÉ")
            // Une puce par place (planche C) : la marque et une coche, ou un « ! » rose quand rien ne convient au casier.
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                conseils.forEach { k ->
                    val o = k.objet
                    if (o != null) PuceMateriel((o.marque ?: o.nom).uppercase(), o.nom.takeIf { o.marque != null }, "✓", Color(0xFF2FD69B))
                    else PuceMateriel(k.place.name.replace('_', ' '), "manque au casier", "!", TeintesSport.rose)
                }
            }
        }
        if (complete && f != null) {
            if (f.abris.isNotEmpty()) {
                Titre("ABRIS ET POINTS D'EAU")
                f.abris.forEach { a -> Ligne("refuge", Couleurs.pale, "${a.nom} · ${a.sorte} · à ${a.distanceM} m du tracé") }
            }
            f.pointHautM?.let { Ligne("terrain", Couleurs.pale, "Point haut : $it m") }
            if (f.credits.isNotEmpty()) Texte(f.credits.joinToString(" · "), Couleurs.sourd, 11.sp, Modifier.padding(top = 10.dp))
        }
        Row(Modifier.padding(top = 16.dp, bottom = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val montre = ctx.actions.montrePossible()
            Bouton(if (montre) "DÉMARRER → MONTRE" else "DÉMARRER", TeintesSport.orange, TeintesSport.nuit, Modifier.weight(1.3f), actif = f != null) {
                val ff = f ?: return@Bouton
                if (montre) ctx.actions.envoieMontre(TraceGpx(ff.nom, listOf(ff.points), emptyList(), d.distanceKm, ff.monteeM ?: 0.0))
                s.ficheOuverte.value = false
                portee.launch { etat.course.lance(ff.points, ctx.carte) { ctx.igor?.fantome(it) } }
            }
            Bouton(if (complete) "Y ALLER" else "FICHE COMPLÈTE", Couleurs.carte2, Couleurs.texte, Modifier.weight(1f)) {
                if (!complete) s.ficheComplete.value = true else yAller(etat, ctx, d)
            }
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

/** La course terminée (planche F) : le chrono, le record contre le fantôme, ce que l'on sait déjà de la saison. */
@Composable
private fun CourseTerminee(r: ResultatCourse, territoire: Double?, saison: Int?, te: Double?, onRelis: () -> Unit, modifier: Modifier, onFerme: () -> Unit) {
    val forme = RoundedCornerShape(22.dp)
    Column(modifier.padding(20.dp).widthIn(max = 420.dp).fillMaxWidth().clip(forme).background(TeintesSport.nuit).border(1.dp, TeintesSport.orange.copy(alpha = 0.6f), forme).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        TexteSport("COURSE TERMINÉE", TeintesSport.orange, 16.sp)
        TexteSport(r.chrono(), Color.White, 56.sp)
        TexteSport((if (r.record) "★ NOUVEAU RECORD · " else "") + r.ecart(), if (r.record) TeintesSport.or else Couleurs.pale, 15.sp)
        Row(Modifier.padding(top = 14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tuile("TERRITOIRE", territoire?.let { "${it.toInt()} %" } ?: "—", Modifier.weight(1f), TeintesSport.or)
            Tuile("SAISON", saison?.let { "$it" } ?: "—", Modifier.weight(1f), TeintesSport.or)
            Tuile("TRAINING EFFECT", te?.let { "%.1f".format(java.util.Locale.FRANCE, it) } ?: "montre", Modifier.weight(1f), if (te != null) Color(0xFF2FD69B) else Color.White)
        }
        if (te == null) {
            Texte("Le Training Effect et les sommets s'ajoutent quand la montre a envoyé la séance.", Couleurs.pale, 12.sp, Modifier.padding(top = 10.dp))
            Bouton("RELIRE LA MONTRE", Couleurs.carte2, Couleurs.texte, Modifier.padding(top = 10.dp).fillMaxWidth(), onClick = onRelis)
        }
        Bouton("FERMER", Couleurs.carte2, Couleurs.texte, Modifier.padding(top = 14.dp).fillMaxWidth(), onClick = onFerme)
    }
}

/** La fiche d'une piste touchée (planche C) : couleur, nom, longueur, la collection de la station, « Y aller ». */
@Composable
private fun FichePisteSport(etat: ExplorerEtat, p: Piste) {
    val teinte = teintePiste(p.sorte, p.niveau)
    val pistes by etat.sentiers.pistes.collectAsState()
    val longueurM = remember(p) { p.traces.sumOf { t -> t.zipWithNext { a, b -> Sentiers.distanceM(a, b) }.sum() } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (p.sorte == Piste.Sorte.REMONTEE) Puce("REMONTÉE", teinte, plein = true)
            else Puce(("PISTE " + p.niveau.mot).trim().uppercase(), teinte, plein = true)
            Puce(p.sorte.mot.uppercase(), Couleurs.pale)
            Puce("OSM", Couleurs.pale)
        }
        TexteSport(Pistes.titre(p).uppercase(), Color.White, 30.sp, Modifier.padding(top = 8.dp))
        Texte(Pistes.sousTitre(p), Couleurs.pale, 13.sp)
        Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tuile("LONGUEUR", if (longueurM >= 1000) "${DessinSport.km1(longueurM / 1000)} km" else "${longueurM.toInt()} m", Modifier.weight(1f))
            Tuile("VOS DESCENTES", "—", Modifier.weight(1f))
            Tuile("VIT. MAX", "—", Modifier.weight(1f))
        }
        Texte("Vos descentes et la vitesse max viendront des séances de ski de la montre ; elles ne sont pas encore reliées aux pistes.",
            Couleurs.sourd, 11.sp, Modifier.padding(top = 6.dp))
        // La collection de la station : les pistes chargées autour, par couleur.
        val parNiveau = remember(pistes) { pistes.filter { it.sorte == Piste.Sorte.ALPIN }.groupingBy { it.niveau }.eachCount() }
        if (parNiveau.isNotEmpty()) {
            Titre("COLLECTION DE LA STATION")
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(Piste.Niveau.VERT, Piste.Niveau.BLEU, Piste.Niveau.ROUGE, Piste.Niveau.NOIR).forEach { n ->
                    val k = parNiveau[n] ?: 0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(teintePiste(Piste.Sorte.ALPIN, n)).border(1.dp, Couleurs.trait, CircleShape))
                        TexteSport("$k", Couleurs.texte, 16.sp, Modifier.padding(start = 5.dp))
                    }
                }
            }
        }
        Titre("LÉGENDE")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Piste.Niveau.VERT, Piste.Niveau.BLEU, Piste.Niveau.ROUGE, Piste.Niveau.NOIR).forEach { n ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(16.dp).height(4.dp).background(teintePiste(Piste.Sorte.ALPIN, n)))
                    Texte(n.mot, Couleurs.pale, 12.sp, Modifier.padding(start = 4.dp))
                }
            }
        }
        val bas = p.traces.maxByOrNull { it.size }?.lastOrNull()
        Bouton("Y ALLER → GUIDAGE", TeintesSport.orange, TeintesSport.nuit, Modifier.padding(top = 16.dp, bottom = 8.dp).fillMaxWidth(), actif = bas != null) {
            val b = bas ?: return@Bouton
            etat.sentiers.piste.value = null
            etat.carte.basculeMode(ModeCarte.VILLE)
            etat.itineraires.allerVers(b, Pistes.titre(p))
            etat.panneaux.ouvre(Panneau.ITINERAIRES)
        }
    }
}

/** La couleur d'une piste sur fond sombre : la noire s'éclaircit pour rester lisible. */
private fun teintePiste(s: Piste.Sorte, n: Piste.Niveau) = if (n == Piste.Niveau.NOIR) Color(0xFFE6E8EC) else couleur(Pistes.couleur(s, n))

/** Une médaille à débloquer (planche C). */
@Composable
private fun Medaille(picto: String, titre: String, sous: String) {
    val forme = RoundedCornerShape(14.dp)
    Row(Modifier.clip(forme).background(Brush.linearGradient(listOf(Color(0x33FFC83D), Color(0x14FF6A2B)))).border(1.dp, TeintesSport.or.copy(alpha = 0.7f), forme)
        .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(TeintesSport.or.copy(alpha = 0.18f)).border(1.5.dp, TeintesSport.or, CircleShape), contentAlignment = Alignment.Center) {
            Picto(picto, TeintesSport.or, 18.dp)
        }
        Column(Modifier.padding(start = 10.dp)) {
            TexteSport(titre, Color.White, 16.sp, lignes = 1)
            Texte(sous, TeintesSport.or, 12.sp, lignes = 1)
        }
    }
}

/** Une puce d'équipement (planche C) : la marque, le modèle, et une coche ou un « ! ». */
@Composable
private fun PuceMateriel(titre: String, sous: String?, signe: String, c: Color) {
    val forme = RoundedCornerShape(12.dp)
    Row(Modifier.clip(forme).background(Couleurs.carte2).border(1.dp, c.copy(alpha = 0.6f), forme).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column {
            TexteSport(titre, Couleurs.texte, 14.sp, lignes = 1)
            sous?.let { Texte(it, Couleurs.pale, 11.sp, lignes = 1) }
        }
        Box(Modifier.padding(start = 8.dp).size(20.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
            TexteSport(signe, TeintesSport.nuit, 13.sp)
        }
    }
}

@Composable
private fun Puce(t: String, c: Color, plein: Boolean = false) {
    val forme = RoundedCornerShape(8.dp)
    Box(Modifier.clip(forme).background(if (plein) c else Color.Transparent).border(1.dp, c, forme).padding(horizontal = 8.dp, vertical = 3.dp)) {
        TexteSport(t, if (plein) TeintesSport.nuit else c, 12.sp)
    }
}

@Composable
private fun Tuile(titre: String, valeur: String, modifier: Modifier, c: Color = Color.White) {
    val forme = RoundedCornerShape(12.dp)
    Column(modifier.clip(forme).background(Couleurs.carte2).padding(horizontal = 8.dp, vertical = 8.dp)) {
        Texte(titre, Couleurs.pale, 10.sp, poids = FontWeight.Medium, espacement = 0.6.sp, lignes = 2)
        TexteSport(valeur, c, 19.sp, lignes = 1)
    }
}

@Composable
private fun Titre(t: String) = Texte(t, Couleurs.pale, 11.sp, Modifier.padding(top = 14.dp, bottom = 4.dp), poids = FontWeight.Medium, espacement = 1.sp)

@Composable
private fun Ligne(picto: String, c: Color, t: String) =
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Picto(picto, c, 18.dp); Texte(t, Couleurs.texte, 14.sp, Modifier.padding(start = 8.dp))
    }

@Composable
private fun Bouton(t: String, fond: Color, encre: Color, modifier: Modifier, actif: Boolean = true, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Box(modifier.height(48.dp).clip(forme).background(if (actif) fond else fond.copy(alpha = 0.4f)).clickable(enabled = actif, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) { TexteSport(t, encre, 16.sp) }
}

/** Le profil de la course (altitudes de l'IGN) en orange, les trous (null) sautés. */
@Composable
private fun Profil(p: List<Double?>, modifier: Modifier) {
    Canvas(modifier) {
        val v = p.filterNotNull(); val min = v.min(); val max = v.max(); val h = (max - min).coerceAtLeast(1.0)
        val chemin = Path(); var leve = true
        p.forEachIndexed { i, a ->
            if (a == null) { leve = true; return@forEachIndexed }
            val o = Offset(size.width * i / (p.size - 1).coerceAtLeast(1), (size.height * (1 - (a - min) / h)).toFloat())
            if (leve) chemin.moveTo(o.x, o.y) else chemin.lineTo(o.x, o.y); leve = false
        }
        drawPath(chemin, TeintesSport.orange, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
    }
}

private fun duree(s: Int) = if (s >= 3600) "%d:%02d".format(s / 3600, (s % 3600) / 60) else "%d:%02d".format(s / 60, s % 60)
private fun milliers(n: Int) = if (n >= 1000) "${n / 1000}\u202F%03d".format(n % 1000) else "$n"
