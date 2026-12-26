package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.LieuMontagne
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.SorteMontagne
import work.igor.commun.explorer.SportCourse
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.ListeSeances
import work.igor.commun.montre.Materiel
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.Palier
import work.igor.commun.montre.PisteDescendue
import work.igor.explorer.ecrans.sport.appli.OngletCollection
import work.igor.commun.montre.PlaceCasier
import work.igor.commun.montre.SeanceResume
import work.igor.commun.montre.SommetAtteint
import work.igor.commun.montre.Territoire
import work.igor.commun.sport.MarqueProposee
import work.igor.commun.sport.OngletSport
import work.igor.commun.sport.ProduitTrouve
import work.igor.commun.sport.SportPourAppli
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.sport.appli.AppliIgorSport
import work.igor.explorer.ecrans.sport.appli.DessusSport
import work.igor.explorer.ecrans.sport.appli.EtatAppliSport
import work.igor.explorer.ecrans.sport.appli.PlaceVolet
import work.igor.explorer.ecrans.sport.appli.RegardSport
import work.igor.explorer.ecrans.sport.appli.EtatSorties
import work.igor.commun.sorties.AbriSortie
import work.igor.commun.sorties.EtapeSortie
import work.igor.commun.sorties.FicheSortie
import work.igor.commun.sorties.Filtres
import work.igor.commun.sorties.LieuSortie
import work.igor.commun.sorties.ListeSorties
import work.igor.commun.sorties.Sortie
import work.igor.commun.sorties.SportSortie
import work.igor.explorer.ecrans.sport.appli.EtatParcours
import work.igor.explorer.ecrans.sport.appli.SeanceOuverte
import work.igor.explorer.ecrans.sport.appli.VueParcours
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.FondFactice

private object RienAppli : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
    override fun montrePossible() = true
}

private val jour = java.time.ZonedDateTime.of(2026, 12, 19, 11, 0, 0, 0, java.time.ZoneId.of("Europe/Paris")).toInstant().toEpochMilli()

private fun boucle(lat: Double, lon: Double, n: Int = 60) = (0..n).map { i ->
    val a = 2 * Math.PI * i / n
    PointGeo(lat + 0.01 * kotlin.math.sin(a), lon + 0.015 * kotlin.math.cos(a) + 0.004 * kotlin.math.sin(3 * a))
}

private val seances = listOf(
    SeanceResume("s1", "trail", jour - 86_400_000L, 6723, 14_200.0, 1120.0, 1110.0, 980, 148, 176, apercu = boucle(45.1, 5.8)),
    SeanceResume("s2", "randonnee", jour - 3 * 86_400_000L, 14_400, 18_600.0, 1340.0, 1330.0, 1450, 112, 151, apercu = (0..40).map { PointGeo(45.2 + it * 0.002, 5.9 + it * 0.001) }),
    SeanceResume("s3", "autre", jour - 6 * 86_400_000L, 10_800, 32_000.0, 4200.0, 4210.0, 1200, 120, 168, apercu = boucle(45.3, 6.1), activite = "ski"),
    SeanceResume("s4", "course", jour - 8 * 86_400_000L, 2980, 10_020.0, 85.0, 85.0, 640, 156, 181, apercu = boucle(48.85, 2.35)),
)

/** Le cœur d'Igor pour les captures : des données fixes, rien ne part. */
private class SportFactice : SportPourAppli {
    override suspend fun seances(avant: Long?, n: Int) = ListeSeances(seances)
    override suspend fun seance(id: String) = throw IllegalStateException("capture")
    override suspend fun casier() = listOf(
        ObjetCasier("o1", "Speedgoat 5", "Hoka", PlaceCasier.PIEDS, Categorie.Course, false, 612.0, 0.0, 48, 82.0, Palier.EPIQUE),
        ObjetCasier("o2", "Instinct 2", "Garmin", PlaceCasier.MONTRE, Categorie.Course, false, 1840.0, 310.0, 160, null, Palier.LEGENDAIRE),
        ObjetCasier("o3", "Ultra Vest 6", "Salomon", PlaceCasier.SAC, Categorie.Course, false, 230.0, 0.0, 15, 23.0, Palier.RARE),
        ObjetCasier("o4", "Rando Pro", "Black Diamond", PlaceCasier.BATONS, Categorie.Marche, false, 96.0, 0.0, 8, null, Palier.COMMUN),
    )
    override suspend fun materiel(): List<Materiel> = emptyList()
    override suspend fun ecrisMateriel(l: List<Materiel>) {}
    override suspend fun collection() = CollectionSommets(
        listOf(
            SommetAtteint("n1", "Pic Saint-Michel", 1966, PointGeo(45.12, 5.82), "s1", jour - 86_400_000L),
            SommetAtteint("n2", "Moucherotte", 1901, PointGeo(45.15, 5.65), "s2", jour - 3 * 86_400_000L),
            SommetAtteint("n3", "Chamechaude", 2082, PointGeo(45.29, 5.79), "s2", jour - 20 * 86_400_000L),
        ), 41, 23, 0, false, objectif = 50,
        pistes = listOf(
            PisteDescendue("w1", "Les Crêtes", "alpin", "rouge", "#D7372F", "s3", jour - 6 * 86_400_000L, 3),
            PisteDescendue("w2", "Le Lac", "alpin", "bleu", "#2E6FD8", "s3", jour - 6 * 86_400_000L, 1),
            PisteDescendue("w3", "La Combe", "alpin", "noir", "#1B1B1F", "s3", jour - 30 * 86_400_000L, 2),
            PisteDescendue("w4", "", "alpin", "vert", "#2E9B4E", "s3", jour - 30 * 86_400_000L, 1),
        ),
    )
    override suspend fun territoire() = Territoire(15, 250, 0.002, 0.003, 1000, 340, 34.0, emptyList(), false)
    override suspend fun ecrisObjectif(n: Int?) {}
    override suspend fun logo(marque: String): ByteArray? = null
    override suspend fun marques(debut: String): List<MarqueProposee> = emptyList()
    override suspend fun produit(code: String): ProduitTrouve? = null
    override suspend fun mot(seance: String) = work.igor.commun.montre.MotIgor(
        "Belle montée régulière : votre cardio est resté sous 160 dans la côte, mieux que le mois dernier. Récupération conseillée par la montre : 18 h.",
        listOf("montre"), "2026-12-18")
    override suspend fun gain(seance: String) = work.igor.commun.montre.GainTerritoire(14, 1.4)
}

private class IgorAppli : work.igor.commun.explorer.IgorPourExplorer by IgorFactice() {
    override val appliSport: SportPourAppli = SportFactice()
}

private fun explorer(): ExplorerEtat {
    val e = ExplorerEtat(ReglagesCarte(mode = ModeCarte.SPORT), horloge = { jour })
    e.carte.lumiereMontree(Eclairage.CREPUSCULE)
    e.sport.departs.value = listOf(
        DepartCourse("osm-r12", "Les Crêtes", SportCourse.TRAIL, 14.2, 1120.0, false, true, PointGeo(45.1, 5.8), 4.2, 125, "Balisage jaune", "osm"),
        DepartCourse("osm-r13", "Tour du Lac", SportCourse.TRAIL, 9.4, 320.0, true, true, PointGeo(45.12, 5.81), 6.0, 70, null, "osm"),
    )
    e.sport.lieux.value = listOf(
        LieuMontagne("n1", SorteMontagne.SOMMET, "Pic Saint-Michel", 1966, PointGeo(45.12, 5.82)),
        LieuMontagne("n9", SorteMontagne.SOMMET, "Grand Veymont", 2341, PointGeo(44.87, 5.52)),
    )
    return e
}

@Composable
private fun Appli(onglet: OngletSport, regard: RegardSport = RegardSport(), ouverte: Boolean = false, pistes: Boolean = false, portions: Boolean = false, filtre: work.igor.commun.sport.FiltreSeance? = null, sorties: (EtatSorties.() -> Unit)? = null) {
    val a = EtatAppliSport { jour }
    filtre?.let { a.filtre.value = it }
    a.onglet.value = onglet
    sorties?.let { a.sortiesOuvertes.value = true; a.sortiesEtat.it() }
    if (pistes) { a.ongletCollection.value = OngletCollection.PISTES; a.collection.value = kotlinx.coroutines.runBlocking { SportFactice().collection() } }
    if (ouverte) a.ouverte.value = SeanceOuverte(seances[0], null, seances[0].apercu, (0..60).map { 900.0 + 600 * kotlin.math.sin(it / 9.0) },
        mot = kotlinx.coroutines.runBlocking { SportFactice().mot("s1") }, gain = kotlinx.coroutines.runBlocking { SportFactice().gain("s1") })
    if (portions) {
        // La séance lue (planche C) : son tracé de 14 km, son pouls, ses portions ; le volet tiré, le 3e kilomètre allumé.
        val pts = boucle(45.1, 5.8, 400)
        val flux = work.igor.connect.contrat.Flux(t = pts.indices.map { it * 17 }, lat = pts.map { it.lat }, lon = pts.map { it.lon },
            alt = pts.indices.map { 900.0 + 600 * kotlin.math.sin(it / 60.0) }, bpm = pts.indices.map { 130 + (it % 40) })
        val d = work.igor.commun.montre.SeanceDetail(work.igor.connect.contrat.Seance(id = "s1", sport = "trail", debut = seances[0].debut, dureeS = 400 * 17, flux = flux), seances[0])
        a.ouverte.value = a.ouverte.value!!.copy(detail = d, points = pts)
        val e = work.igor.explorer.ecrans.sport.EtatCarteSport(work.igor.commun.sport.SortieSport(d, null), work.igor.commun.sport.OptionsCarteSport())
        e.choisisPortion(e.kilometreDeBorne(3))
        a.carteSeance.value = e
    }
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) { MontagneDEssai.Avec {
        AppliIgorSport(explorer().also { e ->
            fun st(id: String, nom: String, lat: Double, alpin: Int, fond: Int) = work.igor.commun.explorer.StationSki(id, nom, PointGeo(lat, 5.56), alpin, fond, listOf(PointGeo(lat, 5.5), PointGeo(lat + 0.1, 5.6)))
            if (sorties != null) { e.sport.ski.liste.value = listOf(st("w1", "Val des Crêtes", 45.2, 82, 0), st("w2", "Les Trois Combes", 45.0, 31, 6), st("w3", "Plateau Blanc", 44.95, 0, 6)); e.sport.ski.mienne.value = "w1" }
        }, a, ContexteExplorer(null, CarteFactice(), RienAppli, igor = IgorAppli()), regard = regard) { FondFactice(Eclairage.CREPUSCULE) }
    } }
}

/** La taille de la planche du croquis 207 : 412 × 893. */
internal val PLANCHE_207 = DeviceConfig.PIXEL_5.copy(screenWidth = 824, screenHeight = 1786, xdpi = 320, ydpi = 320, density = com.android.resources.Density.XHIGH, softButtons = false)

/** Croquis 149 au téléphone : l'accueil, les séances, une séance ouverte, le casier, la collection. */
class CapturesAppliSport {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = PLANCHE_207)
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun accueil() = paparazzi.snapshot { Appli(OngletSport.ACCUEIL) }

    // — Les lueurs du fond (croquis 177, planche C) : la couleur de la discipline choisie ou de la séance ouverte, rien sinon —
    @Composable private fun Lueur(filtre: work.igor.commun.sport.FiltreSeance, ouverte: Boolean = false) =
        androidx.compose.runtime.CompositionLocalProvider(work.igor.theme.LocalLueursFigees provides true) {
            work.igor.theme.SocleIgor { Appli(OngletSport.SEANCES, ouverte = ouverte, filtre = filtre) }
        }
    @Test fun lueurAucune() = paparazzi.snapshot { Lueur(work.igor.commun.sport.FiltreSeance.TOUT) }
    @Test fun lueurTrail() = paparazzi.snapshot { Lueur(work.igor.commun.sport.FiltreSeance.TRAIL) }
    @Test fun lueurSki() = paparazzi.snapshot { Lueur(work.igor.commun.sport.FiltreSeance.SKI) }
    @Test fun lueurSeanceOuverte() = paparazzi.snapshot { Lueur(work.igor.commun.sport.FiltreSeance.TOUT, ouverte = true) }
    @Test fun seances() = paparazzi.snapshot { Appli(OngletSport.SEANCES) }
    @Test fun seanceOuverte() = paparazzi.snapshot { Appli(OngletSport.SEANCES, ouverte = true) }
    /** Croquis 164, planche C : les portions dans la fiche, la 3e allumée ; les boutons de la carte à droite. */
    @Test fun seancePortions() = paparazzi.snapshot { Appli(OngletSport.SEANCES, ouverte = true, portions = true) }
    /** Le volet tiré vers le bas sur une séance : la vraie carte. */
    @Test fun seanceSurLaCarte() = paparazzi.snapshot { Appli(OngletSport.SEANCES, RegardSport().apply { place = PlaceVolet.RABATTU }, ouverte = true, portions = true) }
    @Test fun seanceOptions() = paparazzi.snapshot { Appli(OngletSport.SEANCES, RegardSport().apply { dessus = DessusSport.OPTIONS }, ouverte = true, portions = true) }
    @Test fun casier() = paparazzi.snapshot { Appli(OngletSport.CASIER) }
    @Test fun collection() = paparazzi.snapshot { Appli(OngletSport.COLLECTION) }
    @Test fun pistes() = paparazzi.snapshot { Appli(OngletSport.COLLECTION, pistes = true) }
}

/** L'autoradio 1024 × 600 : les pages longues défilent sous la barre d'onglets, qui reste en bas. */
class CapturesAppliSportAutoradio {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = com.android.resources.Density.MEDIUM,
        orientation = com.android.resources.ScreenOrientation.LANDSCAPE,
    ))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun accueil() = paparazzi.snapshot { Appli(OngletSport.ACCUEIL) }
    @Test fun casier() = paparazzi.snapshot { Appli(OngletSport.CASIER) }
    @Test fun collection() = paparazzi.snapshot { Appli(OngletSport.COLLECTION) }
}

/** Croquis 149 sur le pliant ouvert : la séance à droite de la carte (planche D). */
class CapturesAppliSportPliant {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(
        screenWidth = 1700, screenHeight = 1764, xdpi = 320, ydpi = 320, density = com.android.resources.Density.XHIGH,
    ))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun seanceOuverte() = paparazzi.snapshot { Appli(OngletSport.SEANCES, ouverte = true) }
    @Test fun casier() = paparazzi.snapshot { Appli(OngletSport.CASIER) }
    @Test fun accueil() = paparazzi.snapshot { Appli(OngletSport.ACCUEIL) }

    // — La carte toujours en grand (croquis 213), dépliée : seule, sa liste à droite, une course et son bloc, le tracé rendu à la carte —
    @Test fun carteSeule() = paparazzi.snapshot { Carte(PlaceVolet.RABATTU) }
    @Test fun carteListe() = paparazzi.snapshot { Carte(PlaceVolet.POSE) }
    @Test fun carteFiche() = paparazzi.snapshot { Carte(PlaceVolet.POSE, true) }
    @Test fun carteTrace() = paparazzi.snapshot { Carte(PlaceVolet.RABATTU, true) }
    @Composable private fun Carte(place: PlaceVolet, choisi: Boolean = false) = CarteSportEnCadre(explorer().also { if (choisi) it.choisitLesCretes() }, RegardSport(place)) { FondFactice(Eclairage.CREPUSCULE) }
}

/** « Les Crêtes », choisie et lue ; données inventées. */
private fun ExplorerEtat.choisitLesCretes() {
    val pts = boucle(45.1, 5.8); val d = sport.departs.value.first()
    sport.choisis(d)
    sport.fiche.value = work.igor.commun.explorer.FicheCourse(d.id, d.nom, pts, (0..60).map { 1200.0 + 560 * kotlin.math.sin(it / 9.0) + 240 * kotlin.math.sin(it / 21.0) }, 1120.0, 1110.0, 1904, emptyList(), true, true, listOf("© OpenStreetMap", "IGN"), "jaune")
    sport.fantomeS.value = 6720; sport.ouvreFiche()
}

/** Les sorties du croquis 189, et de quoi en écarter ; tout est inventé. */
private val sortiesVercors = listOf(
    Sortie("osm-r101", "Tour du Mont Aiguille", "lwn", 13.4, true, true, PointGeo(44.84, 5.55), 2.1, 290, 820, "osm", "pr"),
    Sortie("gt-1-55", "Les Crêtes par le Grand Veymont", "nwn", 21.0, true, true, PointGeo(44.87, 5.52), 6.4, 410, 1250, "geotrek", "gr"),
    Sortie("osm-r103", "Tour des hauts plateaux", "rwn", 38.2, true, true, PointGeo(44.8, 5.5), 8.2, 720, 1640, "osm", "grp"),
    Sortie("osm-r104", "Boucle des Bergers", "lwn", 11.8, true, true, PointGeo(44.88, 5.6), 4.7, 235, 540, "osm", "pr"),
    Sortie("osm-r102", "Sentier des Pas", "", 7.2, true, false, PointGeo(44.9, 5.6), 9.8, 140, null, "osm"),
    Sortie("osm-r105", "La Traversée des Balcons", "lwn", 16.0, false, true, PointGeo(44.9, 5.6), 3.0, 320, 700, "osm"),
)

private fun EtatSorties.liste(filtree: Boolean = true) {
    lieu.value = LieuSortie("Gresse-en-Vercors", "Isère, France", 44.9, 5.56); texte.value = "Gresse-en-Vercors"
    recents.value = listOf(lieu.value!!, LieuSortie("Chamrousse", "Isère, France", 45.1, 5.9))
    allure.value = 11.5
    if (filtree) filtres.value = Filtres(work.igor.commun.sorties.TriSorties.LONGUE, work.igor.commun.sorties.LongueurSortie.LONGUE, boucle = true)
    liste.value = ListeSorties(sortiesVercors, listOf("© OpenStreetMap", "Geotrek"))
}

/** Croquis 145 D dans Igor Sport : la liste triée, la feuille des réglages (croquis 189), le lieu à choisir, les stations de ski. */
class CapturesSortiesSport {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = PLANCHE_207)

    @Test fun sortiesListe() = paparazzi.snapshot { Appli(OngletSport.ACCUEIL) { liste() } }
    @Test fun sortiesChoixDuLieu() = paparazzi.snapshot { Appli(OngletSport.ACCUEIL) {
        texte.value = "Saint-Pierre"
        choix.value = listOf(LieuSortie("Saint-Pierre-de-Chartreuse", "Isère, France", 45.34, 5.81), LieuSortie("Saint-Pierre", "La Réunion, France", -21.34, 55.48))
    } }
    @Test fun sortiesSansFiltre() = paparazzi.snapshot { Appli(OngletSport.ACCUEIL) { liste(filtree = false) } }
    @Test fun sortiesReglages() = paparazzi.snapshot { Appli(OngletSport.ACCUEIL, RegardSport().apply { dessus = DessusSport.FILTRES }) { liste() } }
    @Test fun sortiesStations() = paparazzi.snapshot { Appli(OngletSport.ACCUEIL) { liste(); sport.value = SportSortie.SKI_STATION } }
}

/** La carte d'Igor Sport dans son cadre, pour les captures : [vue] tient lieu de Mapbox. */
@Composable
internal fun CarteSportEnCadre(e: ExplorerEtat, regard: RegardSport = RegardSport(), actions: ActionsExplorer = RienAppli, vue: @Composable () -> Unit) = MontagneDEssai.Avec {
    AppliIgorSport(e, EtatAppliSport { jour }.apply { onglet.value = OngletSport.CARTE }, ContexteExplorer(null, CarteFactice(), actions, igor = null), regard = regard, vueCarte = vue)
}
internal fun enGrand(d: DessusSport = DessusSport.RIEN) = RegardSport(PlaceVolet.RABATTU).apply { dessus = d }

/** Trois boucles inventées autour du départ des captures, avec leurs sols. */
private fun boucles(): List<work.igor.commun.sorties.Boucle> {
    val d = PointGeo(45.1, 5.8); val n = 120
    fun b(id: Int, nom: String, km: Double, montee: Int, min: Int, sols: Triple<Int, Int, Int>, connu: Int, versLat: Double, versLon: Double): work.igor.commun.sorties.Boucle {
        val pts = (0..n).map { i -> val a = 2 * Math.PI * i / n; val r = 1 + .12 * kotlin.math.sin(5 * a)
            PointGeo(d.lat + versLat * (1 - kotlin.math.cos(a)) * r + versLon * .6 * kotlin.math.sin(a), d.lon + versLon * (1 - kotlin.math.cos(a)) * r - versLat * .9 * kotlin.math.sin(a)) }
        val s = String(CharArray(n + 1) { i -> val u = i / n.toDouble(); val g = sols.first / 200.0; if (u < g || u > 1 - g) 'g' else if ((u * 5.3) % 1 < sols.second / 100.0) 'c' else 's' })
        return work.igor.commun.sorties.Boucle("bo-00000000000$id", nom, km, montee, min, sols.first, sols.second, sols.third, connu, pts, s,
            (0..80).map { 900.0 + 300 * kotlin.math.sin(it / 9.0 + id) + 150 * kotlin.math.sin(it / 4.0) }, work.igor.commun.sorties.ReglagesParcours())
    }
    return listOf(b(1, "Par le sud", 20.0, 1720, 185, Triple(9, 58, 33), 91, -.012, .004), b(2, "Par l'est", 20.0, 1680, 180, Triple(14, 41, 45), 88, .002, .018), b(3, "Par l'ouest", 19.7, 1540, 170, Triple(4, 37, 59), 84, .006, -.016))
}

/** « Créer un parcours » (croquis 212) : les réglages, la montagne en grand ; les boucles, colorées par leur sol. */
@Composable
private fun Parcours(vue: VueParcours, regard: RegardSport = RegardSport(), prepare: EtatParcours.() -> Unit = {}) {
    val a = EtatAppliSport { jour }.apply { parcours.vue.value = vue; parcours.boucles.value = work.igor.explorer.ecrans.boucles(); parcours.choisie.value = "bo-000000000001"; parcours.prepare() }
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) { MontagneDEssai.Avec {
        AppliIgorSport(explorer().also { it.carte.recoitPosition(work.igor.explorer.ecrans.carte.PositionCarte(PointGeo(45.1, 5.8), null, null, 8.0, 0L)) }, a, ContexteExplorer(null, CarteFactice(), RienAppli, igor = IgorAppli()), regard = regard) { FondFactice(Eclairage.CREPUSCULE) }
    } }
}

class CapturesParcours {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = PLANCHE_207)
    @Test fun creer() = paparazzi.snapshot { Parcours(VueParcours.CREER) }
    @Test fun creerRegle() = paparazzi.snapshot { Parcours(VueParcours.CREER, RegardSport(PlaceVolet.MONTE)) { reglages.value = work.igor.commun.sorties.ReglagesParcours(SportSortie.COURSE, 10, 250, work.igor.commun.sorties.TerrainVoulu.GOUDRON); gardees.value = work.igor.explorer.ecrans.boucles().take(2) } }
    @Test fun creerEnCours() = paparazzi.snapshot { Parcours(VueParcours.CREER) { enCours.value = true } }
    @Test fun boucles() = paparazzi.snapshot { Parcours(VueParcours.BOUCLES) }
    @Test fun boucleParLEst() = paparazzi.snapshot { Parcours(VueParcours.BOUCLES) { choisie.value = "bo-000000000002" } }
    /** Le relief et les sols ne sont pas connus : rien n'est inventé. */
    @Test fun boucleSansMesure() = paparazzi.snapshot { Parcours(VueParcours.BOUCLES) { boucles.value = work.igor.explorer.ecrans.boucles().take(1).map { it.copy(monteeM = null, goudron = 0, chemin = 0, sentier = 0, connu = 0, sols = "", profil = emptyList()) } } }
}

class CapturesParcoursPliant {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1700, screenHeight = 1764, xdpi = 320, ydpi = 320, density = com.android.resources.Density.XHIGH))
    @Test fun creer() = paparazzi.snapshot { Parcours(VueParcours.CREER) }
    @Test fun boucles() = paparazzi.snapshot { Parcours(VueParcours.BOUCLES) }
}
