package work.igor.explorer.ecrans.sport.appli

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
import work.igor.explorer.ecrans.ui.ListeLieux
import work.igor.explorer.ecrans.ui.PucesCouleurs
import work.igor.explorer.ecrans.ui.PucesStations

/* ----- La carte et la course terminée (croquis 207) ----- */

/** Les lignes de départs montrées dans le volet ; les autres restent sur la montagne et la carte. */
private const val LIGNES_MAX = 25
/** Sur le bloc, deux épingles ne se touchent pas : en dessous, la première garde la place (la liste les dit toutes). */
private const val ECART_EPINGLES_M = 650.0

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
    var fut by remember { mutableStateOf(rabattu) }
    LaunchedEffect(rabattu) { if (fut && !rabattu && s.choix.value == null) e.carte.camera.value?.let { if (it.zoom >= 9.0) g.centre = it.centre }; fut = rabattu }
    val centre = station?.point ?: g.centre
    LaunchedEffect(centre) { centre?.let { pays.regarde(Paysages.autourDe(it, 11.0, k.montagne.image?.terrain?.emprise), position?.point) } }

    val c = choix
    val scene = remember(c, fiche, lue, centre, station, domaine, couleurs) {
        when (c) {
            is ChoixSport.Depart -> fiche?.takeIf { it.id == c.d.id }?.let { traceVue(c.id, it.points, teinteDe(c.famille)) }?.let { SceneSport(it) } ?: SceneSport(centre = c.depart)
            is ChoixSport.Seance -> (lue?.let { TraceSeance.de(it.seance.flux).first }?.takeIf { it.size >= 2 } ?: c.seance.trace).let { traceVue(c.id, it, TenueSport.ambre) }?.let { SceneSport(it) } ?: SceneSport(centre = c.depart)
            is ChoixSport.UnePiste -> c.piste.traces.maxByOrNull { it.size }?.let { traceVue(c.id, it, teintePisteOsm(c.piste)) }?.let { SceneSport(it) } ?: SceneSport(centre = c.depart)
            null -> {
                // Une station ouverte : son domaine sur la montagne, dans ses couleurs.
                val pistes = if (station == null) emptyList() else domaine.orEmpty().filter { it.sorte != Piste.Sorte.REMONTEE && (couleurs.isEmpty() || it.niveau in couleurs) }
                    .flatMap { p -> p.traces.map { p to it } }.sortedByDescending { it.second.size }.take(40)
                centre?.let { SceneSport(centre = it, cap = 2.45f, part = 4.8f / 11f, autres = pistes.mapIndexedNotNull { i, (p, t) -> traceVue("${p.id}/$i", t, teintePisteOsm(p)) }) }
            }
        }
    }
    val departs = remember(pays.departs, filtre, enStations) { if (enStations) emptyList() else pays.departs.orEmpty().filter { filtre == null || FamilleSport.de(it.sport) == filtre } }
    val vues = remember(stations, centre, enStations) { if (enStations && centre != null) StationsSki.autourDe(stations, centre, false, false) else emptyList() }
    LaunchedEffect(departs) { departs.take(6).forEach { pays.fiche(it.id) } }

    fun epingle(id: String, p: PointGeo, picto: String, t: Color, nom: String, choisie: Boolean, f: () -> Unit) = Repere(id, p, 50.dp, HAUT_EPINGLE * if (choisie) 1.16f else 1f) { Epingle(picto, t, nom, choisie, f) }
    val reperes = when {
        c != null -> listOf(epingle(c.id, scene?.parcours?.points?.firstOrNull() ?: c.depart, c.famille.picto, if (c is ChoixSport.Seance) TenueSport.ambre else if (c is ChoixSport.UnePiste) teintePisteOsm(c.piste) else teinteDe(c.famille), "Ce qui est choisi", true) { g.place = PlaceVolet.POSE })
        station != null -> remember(domaine, couleurs, altitudes) { ecartees(s.ski.departs(), 250.0) { it.point }.take(18) }.map { d ->
            epingle(d.id, d.point, FamilleSport.SKI.picto, teintePisteOsm(d.pistes.first()), if (d.pistes.size > 1) "${d.pistes.size} pistes" else Pistes.titre(d.pistes.first()), false) { s.touche(); if (d.pistes.size == 1) s.choisis(s.ski.choix(d.pistes.first())) else s.ski.ouvreDepart(d) } }
        enStations -> vues.take(12).map { st -> epingle(st.id, st.point, FamilleSport.SKI.picto, teinteDe(FamilleSport.SKI), st.nom, false) { s.touche(); s.ski.choisis(st) } }
        else -> remember(departs) { ecartees(departs, ECART_EPINGLES_M) { it.depart }.take(14) }.map { d -> val f = FamilleSport.de(d.sport); epingle(d.id, d.depart, f.picto, teinteDe(f), d.nom, false) { s.choisisSurLaCarte(ChoixSport.Depart(d, precis = false)) } }
    }
    val km = when (c) { is ChoixSport.Depart -> c.d.distanceKm * 1000; is ChoixSport.Seance -> lue?.resume?.distanceM; else -> null }
    val maintenant = remember(donnees) { s.horloge() }
    val fenetre = remember(donnees) { donnees?.let { CarteSport.fenetre(it.heures, maintenant, FUSEAU) } }
    val portee = k.portee
    return PageSport("carte/${c?.id ?: station?.id ?: ""}", 452f, scene, tete = 150f, rabattu = if (c != null) 690f else 760f, surCarte = true, haut = {
        Column {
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
        BoutonMontagne("Suivre ma position", "cible") {
            if (!k.positionPermise) k.ctx.actions.demandePosition() else { e.carte.suivre(); position?.point?.let { p -> if (c == null && station == null) g.centre = p; portee.launch { k.montagne.revient(false) } } }
        }
        BoutonMontagne(if (en3d) "Passer en 2D" else "Passer en 3D", mot = if (en3d) "3D" else "2D", onClick = e.carte::basculeVue3d)
        BoutonMontagne("Légende de la carte", mot = "?") { g.dessus = DessusSport.LEGENDE }
        val nord = orientation == work.igor.explorer.ecrans.carte.Orientation.NORD
        BoutonMontagne(if (rabattu && nord) "Carte dans le sens de la route" else "Carte orientée au nord", "compass-outline") { if (rabattu) e.carte.basculeOrientation() else k.montagne.auNord() }
    }, reperes = reperes, point = g.point, bulle = g.bulle, rail = { RailDesSports(filtre, s::filtre) }, corps = {
        if (c != null) CorpsDuChoix(e, k.ctx, c, { u -> g.point = u; g.bulle = bulleDe(km, k)(u) }) { g.arrete(); g.place = PlaceVolet.RABATTU }
        else {
            val sports: @Composable () -> Unit = { Row(Modifier.debordeDuVolet().defilePilules(), Arrangement.spacedBy(9.dp)) {
                Pilule("Tout", choisie = filtre == null, onClick = { s.filtre(null) })
                for (f in FamilleSport.entries) Pilule(f.nom, choisie = filtre == f, picto = f.picto, teintePicto = teinteDe(f), onClick = { s.filtre(f) })
            } }
            // Le volet rabattu ne montre que sa première rangée : le rail dit déjà les sports, les stations y ont leurs filtres.
            val filtresSki: @Composable () -> Unit = { if (enStations) { if (station == null) PucesStations(s.ski, position != null) else PucesCouleurs(s.ski) } }
            if (rabattu && enStations) { filtresSki(); sports() } else { sports(); filtresSki() }
            val mot = when { attend && filtre == FamilleSport.SKI -> StationsSki.CHARGEMENT; charge -> "Igor cherche des départs…"; else -> avis }
            mot?.let { Courant(it, TenueSport.pale, 13.5.sp) }
            val st = station
            if (st != null) BarreStation(st, s.ski)
            else if (enStations) {
                Surtitre(if (vues.isEmpty()) "Aucune station par ici" else "Les stations, de la plus proche à la plus lointaine")
                for (x in vues.take(LIGNES_MAX)) CarteParcours(emptyList(), teinteDe(FamilleSport.SKI), x.nom, listOfNotNull(x.alpin.takeIf { it > 0 }?.let { "$it piste${if (it > 1) "s" else ""}" }, x.fond.takeIf { it > 0 }?.let { "$it de fond" }).joinToString(" · "), picto = FamilleSport.SKI.picto,
                    apres = { centre?.let { Courant("à ${LigneSeance.nombre(Sentiers.distanceM(it, x.point) / 1000)} km", TenueSport.pale, 13.5.sp, lignes = 1) } }) { s.ski.choisis(x) }
            } else {
                Surtitre(when { centre == null -> "Cherchez un lieu, ou touchez la cible"; pays.muet -> "Les départs ne se lisent pas pour l'instant"; pays.departs == null -> "Igor lit les départs…"; departs.isEmpty() -> "Aucun départ de ce sport par ici"; else -> "${departs.size} départ${if (departs.size > 1) "s" else ""} sur ce bloc" })
                for (d in departs.take(LIGNES_MAX)) { val f = FamilleSport.de(d.sport); val x = pays.fiches[d.id]
                    CarteParcours(x?.points.orEmpty(), teinteDe(f), d.nom, listOf(f.nom, chiffresDe(d, x)).filter { it.isNotEmpty() }.joinToString(" · "), picto = f.picto,
                        apres = { d.eloignementKm?.let { Courant("≈ ${CarteSport.duree(accesMin(it))}", TenueSport.pale, 13.5.sp, lignes = 1) } }) { s.choisis(ChoixSport.Depart(d, precis = false)) }
                }
                if (departs.size > LIGNES_MAX) Courant("Et ${departs.size - LIGNES_MAX} autres sur la carte : tirez le volet vers le bas.", TenueSport.sourd, 13.5.sp)
            }
        }
    })
}

/** Garde les lieux qui ne se marchent pas dessus, les premiers d'abord. */
internal fun <T> ecartees(l: List<T>, ecartM: Double, ou: (T) -> PointGeo): List<T> {
    val r = ArrayList<T>()
    for (x in l) if (r.none { Sentiers.distanceM(ou(it), ou(x)) < ecartM }) r += x
    return r
}

/** Les sports à gauche de la carte en plein écran ; le choisi plein, « Tout » en clair. */
@Composable
private fun RailDesSports(choisi: FamilleSport?, onSport: (FamilleSport?) -> Unit) = Column(Modifier.width(50.dp).leveSurMontagne(25.dp).padding(5.dp), Arrangement.spacedBy(4.dp)) {
    @Composable fun Rond(nom: String, oui: Boolean, f: FamilleSport?, contenu: @Composable () -> Unit) = Box(Modifier.size(40.dp).clip(CircleShape).background(if (oui) Color(0xFFECE7DE) else Color.Transparent)
        .clickable(role = Role.Tab) { onSport(f) }.semantics { contentDescription = nom; selected = oui }, contentAlignment = Alignment.Center) { contenu() }
    Rond("Toutes les disciplines", choisi == null, null) { TitreSport("Tout", if (choisi == null) Color(0xFF1B0C04) else TenueSport.pale, 12.sp, lignes = 1) }
    for (f in FamilleSport.entries) Rond(f.nom, f == choisi, f) { PictoSport(f.picto, if (f == choisi) Color(0xFF1B0C04) else teinteDe(f), 20.dp) }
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
