package work.igor.explorer.ecrans.sport.appli

import work.igor.theme.couleurVivante
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import work.igor.commun.explorer.*
import work.igor.commun.montre.*
import work.igor.commun.sport.*
import work.igor.commun.sport.montagne.*
import work.igor.explorer.ecrans.sport.*
import work.igor.explorer.ecrans.sport.montagne.PlacesMontagne
import work.igor.explorer.ecrans.etat.MoteurIgorSport
import java.time.Year
import java.time.ZoneId
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CancellationException
import work.igor.explorer.ecrans.etat.ChoixSport
import work.igor.explorer.ecrans.etat.ResultatCourse
import work.igor.explorer.ecrans.ui.BandeauCourse
import work.igor.explorer.ecrans.ui.BarreStation
import work.igor.explorer.ecrans.ui.CorpsDuChoix
import work.igor.explorer.ecrans.ui.GestesDuChoix
import work.igor.explorer.ecrans.ui.ResumeChoix
import work.igor.explorer.ecrans.ui.resumeDuChoix
import work.igor.explorer.ecrans.ui.ListeLieux
import work.igor.explorer.ecrans.ui.PucesCouleurs
import work.igor.explorer.ecrans.ui.PucesStations

/* ----- La carte et la course terminée (croquis 207) ----- */

/** Les lignes de départs montrées dans le volet ; les autres restent sur la montagne et la carte. */
private const val LIGNES_MAX = 25
/** La liste suit la carte quand elle s'est posée, d'assez près, à cette distance de la précédente. */
private const val ZOOM_LISTE = 9.0
private const val ECART_LISTE_M = 2000.0
private const val REPOS_CARTE_MS = 600L
/** Le temps que met le point à parcourir une montée touchée. */
private const val MONTEE_MS = 1800f

private fun teintePisteOsm(p: Piste) = work.igor.explorer.ecrans.ui.teinteDe(Pistes.couleur(p.sorte, p.niveau)).let { if (p.niveau == Piste.Niveau.NOIR) TenueSport.texte else it }

@Composable
internal fun pageCarte(k: OutilsSport, pays: PaysSport): PageSport {
    val e = k.explorer; val s = e.sport; val g = k.regard
    val choix by s.choix.collectAsState(); val filtre by s.filtre.collectAsState(); val fiche by s.fiche.collectAsState(); val lue by s.seanceLue.collectAsState()
    val donnees by s.donnees.collectAsState(); val collection by k.appli.collection.collectAsState(); val seances by k.appli.seances.collectAsState()
    val position by e.carte.position.collectAsState(); val en3d by e.carte.en3d.collectAsState(); val camera by e.carte.camera.collectAsState()
    val stations by s.ski.liste.collectAsState(); val station by s.ski.choisie.collectAsState(); val domaine by s.ski.domaine.collectAsState(); val couleurs by s.ski.couleurs.collectAsState()
    val altitudes by s.ski.altitudes.collectAsState(); val attend by s.ski.attend.collectAsState(); val charge by s.charge.collectAsState(); val avis by s.avis.collectAsState()
    val resultats by s.recherche.collectAsState(); val courseMot by e.course.mot.collectAsState()
    val enStations = filtre == FamilleSport.SKI && stations.isNotEmpty()
    val rabattu = g.place == PlaceVolet.RABATTU
    // Une course cherchée sans fantôme : le mot passe en bas, une fois.
    LaunchedEffect(courseMot) { courseMot?.let { g.note = it } }

    // Le pays montré : le lieu cherché, ce que la carte montrait, vous, sinon là où vous avez couru.
    LaunchedEffect(position != null, seances != null, camera != null) { if (g.centre == null) g.centre = s.centreDemande.value ?: position?.point ?: seances?.firstNotNullOfOrNull { it.apercu.firstOrNull() } ?: camera?.takeIf { it.zoom >= 9.0 }?.centre }
    LaunchedEffect(s) { s.centreDemande.collect { if (it != null) g.centre = it } }
    // La liste suit la carte : une fois posée assez loin, ce sont les départs de là-bas.
    LaunchedEffect(e) { e.carte.camera.collectLatest { cam ->
        delay(REPOS_CARTE_MS)
        val la = cam?.takeIf { it.zoom >= ZOOM_LISTE }?.centre ?: return@collectLatest
        if (s.choix.value == null && s.ski.choisie.value == null && (g.centre?.let { Sentiers.distanceM(it, la) > ECART_LISTE_M } != false)) g.centre = la
    } }
    LaunchedEffect(choix?.id, g.entree) { g.suisLeChoix(choix?.id) }
    // Rangé, le tracé se cadre au-dessus de sa carte ; la fiche le rend à la montagne.
    LaunchedEffect(choix?.id, rabattu) { if (choix != null && rabattu) s.reduis() else if (s.reduite.value) s.ouvreFiche() }
    val centre = station?.point ?: g.centre
    LaunchedEffect(centre) { centre?.let { pays.regarde(Paysages.autourDe(it, 11.0, k.montagne.image?.terrain?.emprise), position?.point) } }

    val c = choix
    val scene = remember(c, fiche, lue) {
        when (c) {
            is ChoixSport.Depart -> fiche?.takeIf { it.id == c.d.id }?.let { traceVue(c.id, it.points, teinteDe(c.famille)) }?.let { SceneSport(it) } ?: SceneSport(centre = c.depart)
            is ChoixSport.Seance -> (lue?.let { TraceSeance.de(it.seance.flux).first }?.takeIf { it.size >= 2 } ?: c.seance.trace).let { traceVue(c.id, it, TenueSport.ambre) }?.let { SceneSport(it) } ?: SceneSport(centre = c.depart)
            is ChoixSport.UnePiste -> c.piste.traces.maxByOrNull { it.size }?.let { traceVue(c.id, it, teintePisteOsm(c.piste)) }?.let { SceneSport(it) } ?: SceneSport(centre = c.depart)
            null -> null
        }
    }
    val departs = remember(pays.departs, filtre, enStations) { if (enStations) emptyList() else pays.departs.orEmpty().filter { filtre == null || FamilleSport.de(it.sport) == filtre } }
    val vues = remember(stations, centre, enStations) { if (enStations && centre != null) StationsSki.autourDe(stations, centre, false, false) else emptyList() }
    LaunchedEffect(departs) { departs.take(6).forEach { pays.fiche(it.id) } }

    val reperes = if (c == null) emptyList() else listOf(Repere(c.id, scene?.parcours?.points?.firstOrNull() ?: c.depart, 50.dp, HAUT_EPINGLE * 1.16f) {
        Epingle(c.famille.picto, if (c is ChoixSport.Seance) TenueSport.ambre else if (c is ChoixSport.UnePiste) teintePisteOsm(c.piste) else teinteDe(c.famille), "Ce qui est choisi", true) { g.place = PlaceVolet.POSE } })
    val km = when (c) { is ChoixSport.Depart -> c.d.distanceKm * 1000; is ChoixSport.Seance -> lue?.resume?.distanceM; is ChoixSport.UnePiste -> scene?.parcours?.points?.zipWithNext { a, b -> Sentiers.distanceM(a, b) }?.sum(); null -> null }
    val maintenant = remember(donnees) { s.horloge() }
    val fenetre = remember(donnees) { donnees?.let { CarteSport.fenetre(it.heures, maintenant, FUSEAU) } }
    val portee = k.portee
    val resume = c?.let { resumeDuChoix(e, it) }
    val enFiche = c != null && !rabattu
    val reduit = work.igor.theme.animationsReduites()
    if (enFiche) RelectureMontagne(k, bulleDe(km, k))
    // Une montée touchée : le point la parcourt, du bas en haut.
    val montee = remember { arrayOfNulls<Job>(1) }
    fun promene(u: Float) { montee[0]?.cancel(); if (g.jeu) g.arrete(); g.point = u; g.bulle = bulleDe(km, k)(u) }
    fun parcours(de: Float, a: Float) {
        promene(if (reduit) a else de); g.place = PlaceVolet.POSE
        if (!reduit) montee[0] = portee.launch { var debut = 0L; var u = 0f; while (u < 1f && !g.jeu && c != null) withFrameMillis { t -> if (debut == 0L) debut = t; u = ((t - debut) / MONTEE_MS).coerceIn(0f, 1f); val x = de + (a - de) * u; g.point = x; g.bulle = bulleDe(km, k)(x) } }
    }
    DisposableEffect(c?.id) { onDispose { montee[0]?.cancel() } }
    /** Le doigt rabat la fiche : plus rien n'est choisi, la carte entière revient. */
    fun revient() { montee[0]?.cancel(); s.ferme(); g.arrete(); g.place = PlaceVolet.RABATTU }
    val combien = when {
        enStations -> if (vues.isEmpty()) "Aucune station ici" else "${vues.size} station${if (vues.size > 1) "s" else ""} ici"
        camera?.let { it.zoom < ZOOM_LISTE } == true -> "Approchez la carte"
        centre == null && pays.departs == null -> "Où courir ?"; pays.muet -> "Départs illisibles"; pays.departs == null -> "Igor lit les départs…"
        departs.isEmpty() -> "Aucun départ ici"; else -> "${departs.size} départ${if (departs.size > 1) "s" else ""} ici"
    }
    val plusProche = when {
        enStations -> if (centre == null) null else vues.firstOrNull()?.let { "la plus proche à ${LigneSeance.nombre(Sentiers.distanceM(centre, it.point) / 1000)} km" }
        else -> departs.mapNotNull { it.eloignementKm }.minOrNull()?.let { "le plus proche ≈ ${CarteSport.duree(accesMin(it))}" }
    }
    return PageSport("carte/${c?.id ?: station?.id ?: ""}${if (c != null && rabattu) "/range" else ""}", if (c != null) 535f else 340f, scene, tete = if (enFiche) 70f else 150f,
        rabattu = if (c != null) 600f else if (station != null) 672f else if (enStations) 706f else 760f, surCarte = true, toujoursCarte = c == null, coupe = if (c != null) g.coupe else null, auRabat = if (c != null) ::revient else null,
        replie = {
            if (resume != null) Box(Modifier.width(392.dp).leveSurMontagne(26.dp).padding(18.dp)) { ChoixSurLaCarte(resume, { revient() }) { g.place = PlaceVolet.POSE } }
            else Row(Modifier.height(46.dp).leveSurMontagne(18.dp).clickable(role = Role.Button) { g.place = PlaceVolet.POSE }.padding(horizontal = 17.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { TitreSport(station?.nom ?: combien, TenueSport.texte, 16.sp, lignes = 1); PictoSport("chevron-right", TenueSport.texte, 18.dp) }
        }, haut = {
        if (enFiche && resume != null) Column {
            TitreAvecRetour(resume.nom, taille = if (resume.nom.length > 24) 21 else 30, sous = resume.sous, lignes = if (resume.nom.length > 24) 2 else 1) { revient() }
            BandeauCourse(e, k.ctx.carte, Modifier.padding(top = 10.dp).fillMaxWidth())
        } else Column {
            (collection ?: donnees?.collection)?.let { col -> Row(Modifier.align(Alignment.End).height(36.dp).reliefSport(18.dp, doux = true).clickable(role = Role.Button) { k.appli.ongletCollection.value = OngletCollection.SOMMETS; k.va(OngletSport.COLLECTION) }.padding(horizontal = 15.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                PictoSport("medaille", TenueSport.orange, 20.dp)
                TitreSport("Saison ${Year.now().value} ·", TenueSport.texte, 15.sp, lignes = 1)
                Chiffre(col.objectif?.let { "${col.saison} / $it" } ?: "${col.saison}", 15.sp, poids = androidx.compose.ui.text.font.FontWeight.SemiBold)
            } }
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                var q by remember { mutableStateOf("") }
                val foyer = androidx.compose.ui.platform.LocalFocusManager.current
                ChampLieu(q, "Où courir ? Un village…", Modifier.weight(1f), { q = it }, onCherche = { foyer.clearFocus(); portee.launch { s.chercheur?.invoke(q) } }, leve = true)
                fenetre?.let { f -> Row(Modifier.height(46.dp).leveSurMontagne(18.dp).clickable(role = Role.Button) { g.note = "Sans pluie de ${f.debut} h à ${f.fin} h : la meilleure fenêtre du jour" }.padding(horizontal = 13.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                    PictoSport("soleil", TenueSport.ambre, 20.dp)
                    Column { Chiffre(f.texte(), 14.sp, poids = androidx.compose.ui.text.font.FontWeight.Medium, interligne = 1.3f); Etiquette("Fenêtre idéale", taille = 9.sp, espace = 0.1.em) }
                } }
            }
            if (resultats.isNotEmpty()) ListeLieux(resultats.map { it.first }, Modifier.padding(top = 6.dp)) { i -> resultats.getOrNull(i)?.let { (_, p) ->
                val st = if (enStations) stations.firstOrNull { it.point == p } else null
                if (st != null) { s.recherche.value = emptyList(); s.ski.choisis(st) } else { s.ferme(); s.vaA(p); k.ctx.carte.recentre(p, 12.0) }
            } }
            BandeauCourse(e, k.ctx.carte, Modifier.padding(top = 10.dp).fillMaxWidth())
        }
    }, cote = {
        val orientation by e.carte.orientation.collectAsState()
        if (enFiche) { if ((scene?.parcours?.points?.size ?: 0) >= 2 && !k.montagne.impossible) BoutonMontagne(if (g.jeu) "Arrêter la relecture" else "Rejouer le parcours", if (g.jeu) "x" else "jouer", actif = g.jeu) { montee[0]?.cancel(); g.relis() } }
        else BoutonMontagne("Suivre ma position", "cible") {
            if (!k.positionPermise) k.ctx.actions.demandePosition() else { e.carte.suivre(); position?.point?.let { p -> if (c == null && station == null) g.centre = p } }
        }
        BoutonMontagne(if (en3d) "Passer en 2D" else "Passer en 3D", mot = if (en3d) "3D" else "2D", onClick = e.carte::basculeVue3d)
        if (!enFiche) BoutonMontagne("Légende de la carte", mot = "?") { g.dessus = DessusSport.LEGENDE }
        val nord = orientation == work.igor.explorer.ecrans.carte.Orientation.NORD
        BoutonMontagne(if (!enFiche && nord) "Carte dans le sens de la route" else "Carte orientée au nord", "compass-outline") { if (!enFiche) e.carte.basculeOrientation() else k.montagne.auNord() }
    }, reperes = reperes, point = g.point, bulle = g.bulle, rail = { RailDesSports(filtre, s::filtre) }, corps = {
        if (c != null && rabattu) resume?.let { ChoixSurLaCarte(it, { revient() }) { g.place = PlaceVolet.POSE } }
        else if (c != null) CorpsDuChoix(e, k.ctx, c, GestesDuChoix(::promene, ::parcours, onDemarre = { g.arrete(); g.place = PlaceVolet.RABATTU }, onCarte = { g.arrete(); g.place = PlaceVolet.RABATTU },
            onCoupe = { if (g.coupe != it) g.coupe = it }, point = { g.point }, dessine = { k.montagne.image?.let { i -> if (i.trace != null) i.prog else null } ?: 1f }))
        else {
            val sports: @Composable () -> Unit = { Row(Modifier.debordeDuVolet().defilePilules(), Arrangement.spacedBy(9.dp)) {
                Pilule("Tout", choisie = filtre == null, onClick = { s.filtre(null) })
                for (f in FamilleSport.entries) Pilule(f.nom, choisie = filtre == f, picto = f.picto, teintePicto = teinteDe(f), onClick = { s.filtre(f) })
            } }
            // Le volet rabattu ne montre que sa première rangée : le rail dit déjà les sports, les stations y ont leurs filtres.
            val filtresSki: @Composable () -> Unit = { if (enStations) { if (station == null) PucesStations(s.ski, position != null) else PucesCouleurs(s.ski) } }
            if (station == null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { TitreSport(combien, TenueSport.texte, 20.sp, Modifier.weight(1f), lignes = 1); plusProche?.let { Courant(it, TenueSport.pale, 13.5.sp, lignes = 1) } }
            if (enStations) filtresSki()
            station?.let { BarreStation(it, s.ski) }
            sports()
            val mot = when { attend && filtre == FamilleSport.SKI -> StationsSki.CHARGEMENT; charge -> "Igor cherche des départs…"; else -> avis }
            mot?.let { Courant(it, TenueSport.pale, 13.5.sp) }
            if (station != null) Unit
            else if (enStations) {
                for (x in vues.take(LIGNES_MAX)) CarteParcours(emptyList(), teinteDe(FamilleSport.SKI), x.nom, listOfNotNull(x.alpin.takeIf { it > 0 }?.let { "$it piste${if (it > 1) "s" else ""}" }, x.fond.takeIf { it > 0 }?.let { "$it de fond" }).joinToString(" · "), picto = FamilleSport.SKI.picto,
                    apres = { centre?.let { Courant("à ${LigneSeance.nombre(Sentiers.distanceM(it, x.point) / 1000)} km", TenueSport.pale, 13.5.sp, lignes = 1) } }) { s.ski.choisis(x) }
            } else {
                for (d in departs.take(LIGNES_MAX)) { val f = FamilleSport.de(d.sport); val x = pays.fiches[d.id]
                    CarteParcours(x?.points.orEmpty(), teinteDe(f), d.nom, listOf(f.nom, chiffresDe(d, x)).filter { it.isNotEmpty() }.joinToString(" · "), picto = f.picto,
                        apres = { d.eloignementKm?.let { Courant("≈ ${CarteSport.duree(accesMin(it))}", TenueSport.pale, 13.5.sp, lignes = 1) } }) { s.choisis(ChoixSport.Depart(d, precis = false)) }
                }
                if (departs.size > LIGNES_MAX) Courant("Et ${departs.size - LIGNES_MAX} autres sur la carte.", TenueSport.sourd, 13.5.sp)
            }
        }
    })
}

/** Ce qui est choisi, montré sur la carte : son nom, ses chiffres, la croix, et sa fiche. */
@Composable
private fun ChoixSurLaCarte(r: ResumeChoix, onFerme: () -> Unit, onFiche: () -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        VignetteTrace(r.points, r.teinte, picto = r.picto)
        Column(Modifier.weight(1f)) { TitreSport(r.nom, TenueSport.texte, 20.sp, lignes = 1); Courant(r.chiffres.ifEmpty { r.sous }, TenueSport.pale, 13.5.sp, lignes = 1) }
        BoutonMontagne("Ne plus rien choisir", "x", onClick = onFerme)
    }
    BoutonTenue("Voir la fiche", Modifier.fillMaxWidth(), principal = true, onClick = onFiche)
}

/** Les sports à gauche de la carte en plein écran ; le choisi plein, « Tout » en clair. */
@Composable
private fun RailDesSports(choisi: FamilleSport?, onSport: (FamilleSport?) -> Unit) = Column(Modifier.width(50.dp).leveSurMontagne(25.dp).padding(5.dp), Arrangement.spacedBy(4.dp)) {
    @Composable fun Rond(nom: String, oui: Boolean, f: FamilleSport?, contenu: @Composable () -> Unit) = Box(Modifier.size(40.dp).clip(CircleShape).background(couleurVivante(if (oui) Color(0xFFECE7DE) else Color(0x00ECE7DE)))
        .clickable(role = Role.Tab) { onSport(f) }.semantics { contentDescription = nom; selected = oui }, contentAlignment = Alignment.Center) { contenu() }
    Rond("Toutes les disciplines", choisi == null, null) { TitreSport("Tout", couleurVivante(if (choisi == null) Color(0xFF1B0C04) else TenueSport.pale), 12.sp, lignes = 1) }
    for (f in FamilleSport.entries) Rond(f.nom, f == choisi, f) { PictoSport(f.picto, couleurVivante(if (f == choisi) Color(0xFF1B0C04) else teinteDe(f)), 20.dp) }
}

/* ----- La course terminée ----- */

@Composable
internal fun pageFin(k: OutilsSport, r: ResultatCourse): PageSport {
    val donnees by k.explorer.sport.donnees.collectAsState(); val collection by k.appli.collection.collectAsState(); val territoire by k.appli.territoire.collectAsState()
    // Le Training Effect est celui que la montre a calculé : lu dans sa séance une fois envoyée, jamais estimé ici.
    var te by remember(r) { mutableStateOf<Double?>(null) }; var lu by remember(r) { mutableIntStateOf(0) }
    LaunchedEffect(r, lu) {
        te = try { k.ctx.igor?.effetEntrainement(r.debutMs) } catch (x: CancellationException) { throw x } catch (_: Exception) { null }
        if (lu > 0 && te == null) k.regard.note = "La montre n'a pas encore envoyé la séance."
    }
    fun ferme() { k.explorer.course.resultat.value = null }
    val scene = remember(r) { traceVue("fin/${r.debutMs}", r.trace, TenueSport.orange)?.let { SceneSport(it, cap = .9f, dessin = VolMontagne.DESSIN_FIN) } }
    return PageSport("fin", 470f, scene, haut = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TitreSport("Course terminée", TenueSport.orange, 20.sp) } }, corps = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Chiffre(r.chrono(), 58.sp, poids = androidx.compose.ui.text.font.FontWeight.Light, interligne = 1f, aligne = true)
            Row(Modifier.padding(top = 12.dp).height(32.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF131A2A)).then(if (r.record) Modifier.border(1.2.dp, Color(0x88E2A94A), RoundedCornerShape(16.dp)) else Modifier).padding(horizontal = 11.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                if (r.record) PictoSport("star", TenueSport.ambre, 20.dp)
                TitreSport((if (r.record) "Nouveau record · " else "") + r.ecart(), if (r.record) TenueSport.ambre else TenueSport.pale, 16.sp, lignes = 1)
            }
        }
        val pct = territoire?.pct ?: donnees?.territoire?.pct; val saison = collection?.saison ?: donnees?.collection?.saison
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(11.dp)) {
            CaseMesure("Territoire", pct?.let { LigneSeance.nombre(it, 0) } ?: "—", Modifier.weight(1f).fillMaxHeight(), "%".takeIf { pct != null })
            CaseMesure("Saison", saison?.toString() ?: "—", Modifier.weight(1f).fillMaxHeight())
            CaseMesure("Training Effect", te?.let { LigneSeance.nombre(it) } ?: "montre", Modifier.weight(1f).fillMaxHeight(), couleur = if (te != null) TenueSport.texte else TenueSport.pale)
        }
        if (te == null) Courant("Le Training Effect et les sommets s'ajoutent quand la montre a envoyé la séance.", TenueSport.sourd, 13.5.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (te == null) BoutonTenue("Relire la montre", Modifier.weight(1f), principal = true) { lu++ }
            BoutonTenue("Fermer", Modifier.weight(1f), principal = te != null) { ferme() }
        }
    })
}
