package work.igor.explorer.ecrans.sport.appli

import work.igor.theme.defileSansCouper
import androidx.compose.foundation.layout.offset
import work.igor.theme.Matiere
import work.igor.theme.verre

import work.igor.explorer.ecrans.sport.*
import androidx.compose.ui.unit.em
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import work.igor.commun.explorer.TraceGpx
import work.igor.commun.montre.SeanceResume
import work.igor.commun.montre.titre
import work.igor.commun.sport.Debloque
import work.igor.commun.sport.FiltreSeance
import work.igor.commun.sport.LigneSeance
import work.igor.commun.sport.MaterielSeance
import work.igor.commun.sport.OngletSport
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/* ----- Les séances (planche C) ----- */

@Composable
internal fun PageSeances(appli: EtatAppliSport, moteur: MoteurAppliSport, ctx: ContexteExplorer? = null) {
    val seances by appli.seances.collectAsState()
    val suite by appli.suite.collectAsState()
    val detections by appli.detections.collectAsState()
    var lecture by remember { mutableStateOf(false) }
    val filtre by appli.filtre.collectAsState()
    val avis by appli.avis.collectAsState()
    val portee = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TitrePage("Séances") {
            seances?.firstOrNull()?.let { r ->
                val mois = Instant.ofEpochMilli(r.debut).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMMM", Locale.FRANCE))
                val n = seances!!.count { Instant.ofEpochMilli(it.debut).atZone(ZoneId.systemDefault()).month == Instant.ofEpochMilli(r.debut).atZone(ZoneId.systemDefault()).month }
                Box(Modifier.reliefSport(14.dp, doux = true).padding(horizontal = 12.dp, vertical = 5.dp)) {
                    TexteSport("${mois.replaceFirstChar { it.uppercase() }} · $n", TeintesAppli.texte, 15.sp)
                }
            }
        }
        Row(Modifier.coupe().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp)) {
            for (f in FiltreSeance.entries) PuceSport(f.titre, f == filtre) { appli.filtre.value = f }
        }
        val l = remember(seances, filtre) { seances?.let(filtre::de) }
        // Une liste paresseuse : l'historique importé compte des centaines de séances, seules celles de l'écran se dessinent.
        work.igor.theme.ListeSansCouper(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          item(key = "tete") { Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                l == null -> TexteCourant(avis ?: "Les séances de la montre se lisent au cœur d'Igor…")
                l.isEmpty() -> TexteCourant("Aucune séance ${if (filtre == FiltreSeance.TOUT) "de sport" else "de ce sport"} reçue de la montre.")
                else -> {
                    // La semaine en cours, toutes séances confondues (l'ancien onglet Sport).
                    val zone = ZoneId.systemDefault()
                    val maintenant = remember(seances) { System.currentTimeMillis() }
                    val semaine = remember(seances) { work.igor.commun.sport.ChiffresSeance.semaine(seances.orEmpty(), maintenant, zone) }
                    PanneauSemaine(semaine, Instant.ofEpochMilli(maintenant).atZone(zone).dayOfWeek.value - 1)
                }
            }
          } }
          items(l?.size ?: 0) { i -> val r = l!![i]; LigneDeSeance(r, i == 0) { portee.launch { moteur.ouvre(r) } } }
          item(key = "pied") { Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!l.isNullOrEmpty()) TexteCourant("Touchez une séance : la carte va droit à elle ; « Voir sur la carte » la rejoue en 3D.", TeintesAppli.pale, 13.sp, Modifier.padding(top = 4.dp))
            if (suite != null && seances != null) {
                if (lecture) TexteCourant("Lecture des séances plus anciennes…", TeintesAppli.pale, 13.sp)
                else PlusAnciennes { lecture = true; portee.launch { moteur.plus(); lecture = false } }
            }
            if (filtre == FiltreSeance.TOUT) DetecteParLaMontre(detections, ZoneId.systemDefault())
            // Envoyer un GPX à la montre : l'écran d'envoi de l'application Igor (Igor Connect).
            if (ctx != null && ctx.actions.montrePossible()) BoutonSport("Envoyer un GPX à la montre", Modifier.fillMaxWidth().padding(top = 8.dp)) { ctx.actions.envoieGpx() }
          } }
        }
    }
}

/** Une ligne de séance : la mini-trace, « TRAIL · LES CRÊTES », la date et les chiffres, le Training Effect de la montre. */
@Composable
internal fun LigneDeSeance(r: SeanceResume, enAvant: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = couleurSeance(r.sport, r.activite)
    Panneau(modifier.fillMaxWidth(), bord = if (enAvant) TenueSport.orange.copy(alpha = 0.42f) else TeintesAppli.trait, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniTraceSport(r.apercu, c, Modifier.size(56.dp))
            Column(Modifier.weight(1f).padding(horizontal = 14.dp).offset(y = (-1.5).dp)) {
                TitreSport(nomSport(r.sport, r.activite) + (r.nom?.let { " · $it" } ?: ""), TenueSport.texte, 19.sp, lignes = 1)
                Courant(LigneSeance.sous(r, ZoneId.systemDefault()), TenueSport.pale, 13.sp, Modifier.padding(top = 3.dp), lignes = 1)
            }
            val te = LigneSeance.te(r.teAerobie)
            if (te != null) Column(horizontalAlignment = Alignment.End) {
                Chiffre(te, 21.sp, TenueSport.texte)
                Etiquette("TE", taille = 10.sp, espace = 0.14.em)
            } else PictoSport("chevron-right", TenueSport.sourd, 18.dp)
        }
    }
}

/** Par-dessus la carte pendant le survol (planche C) : le nom, la distance, et « Passer › ». */
@Composable
internal fun EnTeteSeance(appli: EtatAppliSport, moteur: MoteurAppliSport, o: SeanceOuverte, modifier: Modifier) {
    val survol by appli.survol.collectAsState()
    Box(modifier.fillMaxWidth().padding(top = 36.dp, start = 14.dp, end = 14.dp)) {
        Column(Modifier.flottant(14.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)) {
            TexteSport((o.resume.titre() + (o.resume.distanceM?.let { " · " + LigneSeance.km(it) } ?: "")).uppercase(), TeintesAppli.texte, 18.sp, lignes = 1)
            TexteCourant(if (survol) "Le survol du tracé, jusqu'au départ" else "Toute la séance, départ compris", TeintesAppli.pale, 13.sp)
        }
    }
    if (survol) Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.BottomEnd) {
        // Une fois le survol fini (environ 7 s), la caméra est au départ : « Passer » n'a plus lieu d'être.
        LaunchedEffect(o.resume.id) { kotlinx.coroutines.delay(7_500); appli.survol.value = false }
        Box(Modifier.flottant(16.dp).clickable(role = Role.Button) { moteur.passe() }
            .padding(horizontal = 16.dp, vertical = 9.dp)) { TexteSport("Passer ›", TeintesAppli.texte, 17.sp) }
    }
}

/* ----- Une séance de la montre (planche D) ----- */

@Composable
internal fun FicheSeance(appli: EtatAppliSport, moteur: MoteurAppliSport, explorer: ExplorerEtat, ctx: ContexteExplorer, o: SeanceOuverte) {
    val r = o.resume
    val d = o.detail
    val collection by appli.collection.collectAsState()
    val materiel by appli.materiel.collectAsState()
    val portee = rememberCoroutineScope()
    // L'écart avec le meilleur passage sur ce tracé (le fantôme) : lu au cœur, jamais estimé.
    var ecart by remember(r.id) { mutableStateOf<Int?>(null) }
    var record by remember(r.id) { mutableStateOf(false) }
    // Le mot d'Igor (d'après la montre seulement) et le territoire découvert : lus au cœur, rien d'estimé ici.
    val mot = o.mot
    val gain = o.gain
    LaunchedEffect(r.id, o.points.size) {
        if (o.points.size < 2) return@LaunchedEffect
        val f = try { ctx.igor?.fantome(o.points) } catch (x: CancellationException) { throw x } catch (_: Exception) { null } ?: return@LaunchedEffect
        if (f.seance == r.id) record = true else ecart = r.dureeS - f.dureeS
    }
    // Sous le cran haut, la fiche montre toujours son début : le nom, la date, les chiffres.
    val cran by appli.cranSeance.collectAsState()
    val defilement = rememberScrollState()
    LaunchedEffect(cran) { if (cran != CranFiche.HAUTE) defilement.scrollTo(0) }
    Column(Modifier.fillMaxSize().defileSansCouper(defilement).padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 14.dp)) {
        TexteSport(r.titre().uppercase(), TeintesAppli.texte, 32.sp, lignes = if (cran == CranFiche.HAUTE) 2 else 1)
        TexteCourant(LigneSeance.sous(r, ZoneId.systemDefault()), TeintesAppli.pale, 13.sp)
        // Les chiffres de la montre ; un chiffre absent n'est pas affiché.
        val tuiles = listOfNotNull(
            Triple("Durée", LigneSeance.duree(r.dureeS), TeintesAppli.texte),
            r.distanceM?.takeIf { it > 0 }?.let { Triple("Distance", LigneSeance.km(it), TeintesAppli.texte) },
            r.dPlus?.takeIf { it >= 1 }?.let { Triple("D+", "${LigneSeance.milliers(it.toInt())} m", TeintesAppli.texte) },
            r.poulsMoy?.let { Triple("Cardio moy.", "$it", TeintesAppli.texte) },
            LigneSeance.te(r.teAerobie ?: d?.seance?.teAerobie)?.let { Triple("TE aérobie", it, TeintesAppli.menthe) },
            LigneSeance.te(d?.seance?.teAnaerobie)?.let { Triple("TE anaérobie", it, TeintesAppli.texte) },
            d?.seance?.recuperationH?.let { Triple("Récup.", "$it h", TeintesAppli.texte) },
            when {
                record -> Triple("Fantôme", "Record", TeintesAppli.menthe)
                ecart != null -> Triple("Fantôme", (if (ecart!! > 0) "+" else "−") + LigneSeance.duree(kotlin.math.abs(ecart!!)), if (ecart!! > 0) TeintesAppli.rose else TeintesAppli.menthe)
                else -> null
            },
        )
        // Quatre tuiles par ligne au téléphone (le cran bas montre quatre chiffres), trois sur une moitié de pliant (les durées ne se coupent pas).
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val n = if (maxWidth >= 330.dp) 4 else 3
            Column {
                for (ligne in tuiles.chunked(n)) Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((t, v, c) in ligne) TuileChiffre(t, v, Modifier.weight(1f).fillMaxHeight(), c, marge = 8.dp)
                    repeat(n - ligne.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        Row(Modifier.padding(top = 12.dp)) {
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(TeintesAppli.orange).padding(horizontal = 10.dp, vertical = 4.dp)) {
                TexteSport(nomSport(r.sport, r.activite).uppercase(), TeintesAppli.texte, 15.sp)
            }
            (d?.seance?.nomProfil ?: r.nomProfil)?.let { p ->
                Box(Modifier.padding(start = 8.dp).reliefSport(10.dp, doux = true).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    TexteSport(p.uppercase(), TeintesAppli.texte, 15.sp, lignes = 1)
                }
            }
        }
        // Les portions sur la même carte (croquis 164, planche C) ; avant le détail lu, le profil d'altitude seul.
        val carteSeance by appli.carteSeance.collectAsState()
        val cs = carteSeance
        if (cs != null) PortionsSeance(cs, moteur)
        else if (o.profil.count { it != null } >= 2) ProfilSeance(o.profil, Modifier.fillMaxWidth().height(70.dp).padding(top = 12.dp))
        mot?.let { m -> MotDIgor(m, Modifier.fillMaxWidth().padding(top = 14.dp)) }
        val sommets = Debloque.sommets(collection, r.id)
        val decouvert = gain?.takeIf { it.nouvelles > 0 }
        if (sommets.isNotEmpty() || decouvert != null) Section("Débloqué")
        decouvert?.let { g ->
            Panneau(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(TeintesAppli.menthe.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        work.igor.explorer.ecrans.ui.Picto("map-marker", TeintesAppli.menthe, 18.dp)
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        TexteSport("TERRITOIRE +${LigneSeance.nombre(g.pct)} %", TeintesAppli.menthe, 17.sp, lignes = 1)
                        TexteCourant(if (g.nouvelles == 1) "1 bout de sentier découvert" else "${g.nouvelles} bouts de sentier découverts", TeintesAppli.pale, 13.sp)
                    }
                }
            }
        }
        if (sommets.isNotEmpty()) {
            for (s in sommets) Panneau(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Piece(30.dp, true)
                    Column(Modifier.padding(start = 12.dp)) {
                        TexteSport(s.nom.uppercase(), TeintesAppli.texte, 17.sp, lignes = 1)
                        TexteCourant("sommet ${LigneSeance.milliers(s.alt)} m", TeintesAppli.pale, 13.sp)
                    }
                }
            }
        }
        val porte = MaterielSeance.pour(materiel, r)
        if (porte.isNotEmpty()) {
            Section("Matériel")
            for (m in porte) Panneau(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LogoMarque(ctx, m.marque, Modifier.size(width = 64.dp, height = 32.dp))
                    Column(Modifier.padding(start = 12.dp)) {
                        TexteSport((m.marque ?: m.nom).uppercase(), TeintesAppli.texte, 16.sp, lignes = 1)
                        if (m.marque != null) TexteCourant(m.nom, TeintesAppli.pale, 13.sp, lignes = 1)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (o.points.size >= 2) BoutonSport("Contre ce fantôme", Modifier.weight(1.3f), principal = true) {
                // La course contre votre meilleur passage sur ce tracé, sur la carte Sport.
                val pts = o.points
                moteur.efface()
                appli.onglet.value = OngletSport.CARTE
                portee.launch { explorer.course.lance(pts, ctx.carte) { ctx.igor?.fantome(it) } }
            }
            if (o.points.size >= 2 && ctx.actions.montrePossible()) BoutonSport("→ Montre", Modifier.weight(1f)) {
                ctx.actions.envoieMontre(TraceGpx(r.titre(), listOf(o.points), emptyList(), (r.distanceM ?: 0.0) / 1000, r.dPlus ?: 0.0))
            }
        }
        SuiteFiche(appli, moteur, ctx, o)
        Box(Modifier.height(12.dp))
    }
}

/** Le profil d'altitude (planche D) : la ligne orange, rempli dessous d'un dégradé. */
@Composable
private fun ProfilSeance(p: List<Double?>, modifier: Modifier) {
    Canvas(modifier) {
        val v = p.filterNotNull(); val min = v.min(); val h = (v.max() - min).coerceAtLeast(1.0)
        val pts = p.mapIndexedNotNull { i, a -> a?.let { Offset(size.width * i / (p.size - 1).coerceAtLeast(1), (size.height * (1 - (it - min) / h)).toFloat()) } }
        if (pts.size < 2) return@Canvas
        val ligne = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        val plein = Path().apply { addPath(ligne); lineTo(pts.last().x, size.height); lineTo(pts[0].x, size.height); close() }
        drawPath(plein, Brush.verticalGradient(listOf(TeintesAppli.orange.copy(alpha = 0.55f), Color.Transparent)))
        drawPath(ligne, TeintesAppli.orange, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Le mot d'Igor sur la séance (croquis 149, planche D) : l'œil, le texte, d'où il le tient. */
@Composable
internal fun MotDIgor(m: work.igor.commun.montre.MotIgor, modifier: Modifier = Modifier) {
    Row(modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min).reliefSport(14.dp, doux = true)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(TeintesAppli.menthe))
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                work.igor.explorer.ecrans.ui.Oeil(18.dp)
                TexteSport("LE MOT D'IGOR", TeintesAppli.menthe, 14.sp, Modifier.padding(start = 8.dp))
            }
            TexteCourant(m.texte, TeintesAppli.texte, 15.sp, Modifier.padding(top = 6.dp), lignes = 6)
            if ("montre" in m.sources) TexteCourant("D'après les mesures de votre montre", TeintesAppli.pale, 12.sp, Modifier.padding(top = 4.dp))
        }
    }
}
