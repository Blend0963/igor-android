package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import work.igor.commun.explorer.CarteSport
import work.igor.commun.explorer.ClientCarteSport
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.Difficulte
import work.igor.commun.explorer.DonneesSport
import work.igor.commun.explorer.FicheCourse
import work.igor.commun.explorer.IgorPourExplorer
import work.igor.commun.explorer.LieuMontagne
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.MouvementCarte
import work.igor.commun.explorer.SurvolTrace
import work.igor.commun.explorer.TransitionsSport
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Sentiers
import work.igor.commun.explorer.SorteMontagne
import work.igor.commun.explorer.CourseFaite
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.MesDepartsSport
import work.igor.commun.explorer.SeanceCarte
import work.igor.explorer.ecrans.carte.VueDepartsSport
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.SeanceDetail
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.PointCarte
import java.time.ZoneId

/**
 * La carte Igor Sport (croquis 148, planches B et C) : un monde à part de la ville. Ses départs de course autour de
 * ce que l'on regarde (les Sorties d'igor-geo, comme une application de randonnée : chercher un lieu, la liste, la
 * fiche), ses sommets, cols et refuges, la course choisie et sa fiche ; ni recherche de la ville, ni itinéraire.
 */
class EtatIgorSport(
    /** L'heure (la fenêtre idéale, l'invitation) ; fixée dans les captures. */
    val horloge: () -> Long = System::currentTimeMillis,
) {
    /** La carte seule, sans les commandes de la carte Sport : une séance ouverte dans Igor Sport (croquis 149, C et D). */
    val epure = MutableStateFlow(false)
    /** La discipline montrée (croquis 156) ; null : « TOUT ». */
    private val _filtre = MutableStateFlow<FamilleSport?>(null)
    val filtre: StateFlow<FamilleSport?> = _filtre.asStateFlow()
    fun filtre(f: FamilleSport?) { if (f != _filtre.value) { _filtre.value = f; ferme(); ski.choisis(null) } }

    /** Les stations de ski (croquis 188) : avec elles, le ski ne montre qu'une station à la fois. */
    val ski = EtatStationsSki()
    val enStations: kotlinx.coroutines.flow.Flow<Boolean> = combine(_filtre, ski.liste) { f, l -> f == FamilleSport.SKI && l.isNotEmpty() }.distinctUntilChanged()
    /** La légende du sport affiché (le bouton « ? »). */
    val legende = MutableStateFlow(false)
    /** Ce qui est choisi et sa pente (IGN) : les altitudes le long de la piste. */
    val altitudesPiste = MutableStateFlow<List<Double>?>(null)

    /** Mes séances posées sur la carte et les courses des tuiles déjà faites (croquis 156). */
    val mesSeances = MutableStateFlow<List<SeanceCarte>>(emptyList())
    val faites = MutableStateFlow<List<CourseFaite>>(emptyList())
    /** Une de mes séances touchée sur la carte : l'écran ouvre sa fiche (l'application Igor Sport), puis remet null. */
    val seanceDemandee = MutableStateFlow<String?>(null)

    val departs = MutableStateFlow<List<DepartCourse>>(emptyList())
    val lieux = MutableStateFlow<List<LieuMontagne>>(emptyList())
    val donnees = MutableStateFlow<DonneesSport?>(null)
    /** Un mot passager : « Igor cherche des départs… », « Aucun départ de trail à 15 km. »… */
    val avis = MutableStateFlow<String?>(null)
    val charge = MutableStateFlow(false)

    /** Ce qui est choisi sur la carte, un seul à la fois (croquis 178) : un départ, une de mes séances, une piste. */
    private val _choix = MutableStateFlow<ChoixSport?>(null)
    val choix: StateFlow<ChoixSport?> = _choix.asStateFlow()
    /** Ce qui est montré l'est seul (un départ choisi, ou le ski et ses stations) : ni sentiers ni mes tracés. */
    val seul: kotlinx.coroutines.flow.Flow<Boolean> = combine(_choix, enStations) { c, k -> c != null || k }.distinctUntilChanged()
    val fiche = MutableStateFlow<FicheCourse?>(null)
    /** Une fiche que le téléphone a déjà (un parcours créé, croquis 212) : igor-geo ne la connaît pas, elle ne se demande pas. */
    internal var connue: FicheCourse? = null
        private set
    fun connue(f: FicheCourse) { connue = f }
    /** La fiche du départ choisi n'a pas pu être lue : la feuille le dit. */
    val ficheMuette = MutableStateFlow(false)
    /** Ma séance choisie, lue en entier (ses mesures, son profil). */
    val seanceLue = MutableStateFlow<SeanceDetail?>(null)
    /** Le meilleur passage déjà fait sur la course choisie (secondes) ; null : aucun. */
    val fantomeS = MutableStateFlow<Int?>(null)
    /** La feuille ouverte. */
    val ficheOuverte = MutableStateFlow(false)
    /** La hauteur de la feuille (dp), pour cadrer le tracé au-dessus d'elle ; null : pas mesurée. */
    val hauteurFeuille = MutableStateFlow<Int?>(null)

    /** Chercher un lieu (« Où courir ? ») : les réponses d'igor-geo. */
    val recherche = MutableStateFlow<List<Pair<String, PointGeo>>>(emptyList())
    /** Chercher un lieu de sport : posé par l'écran de la carte, qui tient le moteur ; null : pas encore là. */
    internal var chercheur: (suspend (String) -> Unit)? = null
    /** Le centre demandé à la main (un lieu cherché) ; sinon le centre de la caméra. */
    internal val centreDemande = MutableStateFlow<PointGeo?>(null)
    /** La vue reste où elle est quand le choix se ferme (la séance s'ouvre : c'est elle qui prend la caméra). */
    internal var gardeLaVue = false

    /** Choisit [c] (le même : sa feuille se rouvre) ; null : tout revient comme avant (les tracés, les épingles, la vue). */
    fun choisis(c: ChoixSport?) {
        if (c != null && c.id == _choix.value?.id) { ouvreFiche(); return }
        if (c != null) legende.value = false
        altitudesPiste.value = null
        fiche.value = null; ficheMuette.value = false; seanceLue.value = null; fantomeS.value = null
        ficheOuverte.value = false; reduite.value = false; hauteurFeuille.value = null
        _choix.value = c
    }
    fun choisis(d: DepartCourse) = choisis(ChoixSport.Depart(d))
    /** L'allure (min/km) des Sorties : les étapes d'un trek la reprennent ; null : l'allure par défaut. */
    val allure = MutableStateFlow<Double?>(null)
    /** Une sortie de la page Sorties : la carte montre sa discipline si elle en montrait une autre, puis la choisit. */
    fun montre(c: ChoixSport.Depart) {
        // En ski, les stations prennent la place des départs : « Tout » la laisse voir.
        if (c.famille == FamilleSport.SKI) filtre(null) else if (_filtre.value != null && _filtre.value != c.famille) filtre(c.famille)
        ski.choisis(null); choisis(c)
    }
    /** Combien d'épingles ont été touchées SUR LA CARTE : elle seule n'a pas le coup des boutons (une carte de la liste l'a déjà donné). */
    val epingles: StateFlow<Int> get() = _epingles
    private val _epingles = MutableStateFlow(0)
    fun choisisSurLaCarte(c: ChoixSport) { touche(); choisis(c) }
    internal fun touche() { _epingles.value++ }
    fun ouvreFiche() { if (_choix.value != null) { reduite.value = false; ficheOuverte.value = true } }
    /** La feuille tirée vers le bas : elle se range en une barre ; le tracé reste, recadré dans la place rendue. */
    fun reduis() { if (_choix.value != null) { ficheOuverte.value = false; reduite.value = true } }
    val reduite = MutableStateFlow(false)
    fun ferme() = choisis(null as ChoixSport?)
    /** « Ouvrir la séance » : sa fiche dans Igor Sport, qui reprend la carte. */
    fun ouvreSeance(id: String) { gardeLaVue = true; ferme(); seanceDemandee.value = id }
    /** Retour à la page Sorties : ce qui est choisi et la station se ferment. */
    fun fermeTout() { ferme(); ski.choisis(null) }
    fun vaA(p: PointGeo) { centreDemande.value = p; recherche.value = emptyList() }

    /** Le retour d'Android : la feuille se ferme et tout revient. */
    fun retour(): Boolean = when {
        legende.value -> { legende.value = false; true }
        _choix.value != null -> { ferme(); true }
        ski.fermeFeuille() -> true
        ski.choisie.value != null -> { ski.choisis(null); true }
        recherche.value.isNotEmpty() -> { recherche.value = emptyList(); true }
        else -> false
    }

    fun saison(): Int? = donnees.value?.collection?.saison
}

/** Ce que la carte Sport dessine (couches DEPARTS, SOMMETS), sans état : essayé seul. */
object DessinSport {
    const val OR = "#FFC83D"
    const val GRIS = "#5A6270"
    const val ORANGE = "#FF6A2B"

    /** « LES CRÊTES 14,2 km · D+ 1120 m » : le nom, la distance, le dénivelé (s'il est connu). */
    fun etiquette(d: DepartCourse): String =
        d.nom.uppercase() + " " + km1(d.distanceKm) + " km" + (d.monteeM?.let { " · D+ ${it.toInt()} m" } ?: "")

    /** Une distance au dixième (« 14,2 »), comme sur les cartes du croquis. */
    fun km1(v: Double): String = "%.1f".format(java.util.Locale.FRANCE, v).removeSuffix(",0")

    /** Les chevrons de difficulté (› › ›), écrits sous la balise. */
    fun chevrons(d: DepartCourse): String = "›".repeat(Difficulte.de(d.distanceKm, d.monteeM).chevrons)

    fun departs(l: List<DepartCourse>, choisi: DepartCourse?): List<PointCarte> = l.map { d ->
        val c = d.id == choisi?.id
        PointCarte(
            "depart:${d.id}", d.depart, d.sport.couleur, d.sport.picto, titre = chevrons(d), grand = c,
            etiquette = etiquette(d),
            // Le plus proche devant ; le choisi par-dessus tout.
            priorite = if (c) 1e6 else -(d.eloignementKm ?: 99.0),
            hexagone = true,
        )
    }

    /** Les sommets : médaille d'or s'ils sont atteints, grise sinon ; nom et altitude dessous. Cols et refuges à part. */
    fun lieux(l: List<LieuMontagne>, c: CollectionSommets?): List<PointCarte> = l.map { x ->
        val titre = listOfNotNull(x.nom, x.alt?.let { "$it m" }).joinToString(" · ").ifEmpty { null }
        when (x.sorte) {
            SorteMontagne.SOMMET -> PointCarte("lieu:${x.id}", x.point, if (CarteSport.atteint(x, c)) OR else GRIS, "medaille", titre)
            SorteMontagne.COL -> PointCarte("lieu:${x.id}", x.point, GRIS, "col", titre)
            SorteMontagne.REFUGE -> PointCarte("lieu:${x.id}", x.point, "#8B6A4A", "refuge", titre)
        }
    }

    /** Le voile du territoire autour de [centre] : sombre, hachuré, percé des cellules parcourues. */
    fun voile(t: work.igor.commun.montre.Territoire, centre: PointGeo) = work.igor.explorer.ecrans.carte.ZoneCarte(
        "territoire", work.igor.commun.explorer.VoileTerritoire.contour(centre), "#0E1726", 0.38f,
        trous = work.igor.commun.explorer.VoileTerritoire.trous(t, centre), hachures = true,
    )
}

/**
 * Le moteur de la carte Sport : tant qu'elle est montrée, il cherche les départs et les lieux autour de ce que l'on
 * regarde (à plus de 3 km du dernier centre, ou un autre sport), lit les données du cœur, et dessine. [client] null
 * (pas appairé, les captures) : rien n'est cherché.
 */
class MoteurIgorSport(
    private val etat: ExplorerEtat,
    private val client: ClientCarteSport?,
    private val igor: IgorPourExplorer?,
    private val carte: Carte,
    /** La taille de la carte (dp), pour cadrer le tracé au-dessus de la feuille ; 0 : inconnue. */
    private val taille: () -> Pair<Int, Int> = { 0 to 0 },
    /** « Ma station », gardée sur le téléphone. */
    private val garde: MemoireChercher? = null,
) {
    private val s get() = etat.sport
    /** La vue d'avant le vol vers un départ, rendue quand plus aucune course n'est choisie. */
    private val memoire = work.igor.explorer.ecrans.carte.MemoireCamera()

    suspend fun suis() = coroutineScope {
        val enSport = etat.carte.mode.map { it == ModeCarte.SPORT }.distinctUntilChanged()
        // Entrer en Sport : la ville se range (panneaux, choix d'itinéraire), les données du cœur sont relues.
        launch {
            enSport.collectLatest { oui ->
                if (!oui) { efface(); return@collectLatest }
                etat.fermePanneaux()
                if (client != null) {
                    val t = ou { client.etatTuiles() }
                    s.avis.value = when { t == null -> "Igor n'a pas pu lire les départs."; !t.tuiles -> "Les départs arrivent cette nuit."; else -> null }
                }
                if (igor != null) {
                    ou { igor.seancesCarte() }?.let { s.mesSeances.value = it }
                    ou { igor.coursesFaites() }?.let { s.faites.value = it.faites }
                    s.donnees.value = ou { igor.sport(etat.carte.position.value?.point ?: etat.carte.camera.value?.centre) }
                }
            }
        }
        // Les départs viennent des tuiles d'igor-geo (croquis 156) : plus de recherche par rayon. Autour du centre (la
        // caméra ou le lieu cherché), seulement les sommets, cols et refuges.
        launch {
            val centre = combine(etat.carte.camera.map { it?.centre }, s.centreDemande) { c, d -> d ?: c }
                .filter { it != null }.map { it!! }
                .distinctUntilChanged { a, b -> Sentiers.distanceM(a, b) < 3000 }
            combine(enSport, centre) { o, c -> o to c }.collectLatest { (o, c) ->
                if (!o || client == null) return@collectLatest
                ou { client.lieux(c) }?.let { s.lieux.value = it }
            }
        }
        launch { MoteurStationsSki(etat, client, carte, garde, taille).suis(enSport) }
        // Les tuiles, mes séances, le filtre, les courses faites et ce qui est choisi : une seule vue, retirée hors du Sport.
        launch {
            val mien = combine(s.mesSeances, s.faites) { m, d -> d to MesDepartsSport.geojson(m, d) }
            val choisi = combine(s.choix, s.fiche, s.faites) { c, f, d -> c?.surLaCarte(f, d) }
            combine(enSport, s.filtre, mien, choisi, vueSki()) { o, f, (d, departs), c, k ->
                if (!o) null else VueDepartsSport(f, d.mapTo(mutableSetOf()) { it.id }, departs, c, k)
            }.distinctUntilChanged().collect { carte.departsSport(it) }
        }
        // Ce qui est choisi (croquis 178, planche B) : la caméra vole jusqu'à lui, la feuille s'ouvre avec ce que l'on sait
        // déjà, puis la fiche est lue et la caméra recule jusqu'à montrer tout le tracé (23 décembre : plus de survol). Plus rien de choisi : la caméra revient à la vue d'avant.
        launch {
            s.choix.collectLatest { c ->
                if (c == null) {
                    val r = memoire.rends()
                    if (s.gardeLaVue) s.gardeLaVue = false
                    else if (r != null && etat.carte.mode.value == ModeCarte.SPORT) carte.rends(r.first, TransitionsSport.de(r.second, carte.animationsReduites))
                    return@collectLatest
                }
                val ici = carte.cameraActuelle() ?: etat.carte.camera.value
                memoire.garde(ici, MouvementCarte.EPINGLE)
                when (c) {
                    is ChoixSport.Depart -> {
                        val f = coroutineScope {
                            val pose = async { vole(c, ici) }
                            (s.connue?.takeIf { it.id == c.id } ?: client?.let { ou { it.fiche(c.id) } }).also { pose.await() }
                        }
                        if (f == null) { s.ficheMuette.value = client != null; return@collectLatest }
                        s.fiche.value = f
                        delay(POSE_FEUILLE_MS)
                        cadre(f.points)
                        s.fantomeS.value = igor?.let { i -> ou { i.fantome(f.points) } }?.dureeS
                    }
                    is ChoixSport.Seance -> {
                        s.ouvreFiche()
                        delay(POSE_FEUILLE_MS)
                        val a = TransitionsSport.de(MouvementCarte.SEANCE, carte.animationsReduites)
                        if (c.seance.trace.size >= 2) carte.glisseVers(c.seance.trace, marges(), a.dureeMs) else carte.vaVers(c.depart, null, a)
                        s.seanceLue.value = igor?.appliSport?.let { i -> ou { i.seance(c.seance.id) } }
                    }
                    is ChoixSport.UnePiste -> {
                        vole(c, ici)
                        delay(POSE_FEUILLE_MS)
                        c.piste.traces.maxByOrNull { it.size }?.let { cadre(it) }
                        if (c.piste.sorte != work.igor.commun.explorer.Piste.Sorte.REMONTEE)
                            s.altitudesPiste.value = client?.let { k -> ou { k.altitudes(Sentiers.echantillons(c.piste.traces)) } }
                    }
                }
            }
        }
        // La feuille rangée : le tracé prend la place qu'elle rend.
        launch {
            s.reduite.collect { r ->
                if (r) (s.choix.value?.surLaCarte(s.fiche.value, s.faites.value))?.trace?.lignes?.flatten()?.let { cadre(it, MouvementCarte.PORTION) }
            }
        }
        // Le dessin, seulement en Sport.
        launch {
            combine(enSport, s.departs, s.choix) { o, l, c -> if (o) DessinSport.departs(l, (c as? ChoixSport.Depart)?.d) else emptyList() }
                .distinctUntilChanged().collect { carte.points(Couche.DEPARTS, it) }
        }
        launch {
            // (Les stations se choisissent sans rien d'autre sur la carte ; ses sommets reviennent avec son domaine.)
            val libre = combine(s.choix, s.enStations, s.ski.choisie) { c, k, st -> c == null && (!k || st != null) }
            combine(enSport, s.lieux, s.donnees, libre) { o, l, d, c -> if (o && c) DessinSport.lieux(l, d?.collection) else emptyList() }
                .distinctUntilChanged().collect { carte.points(Couche.SOMMETS, it) }
        }
        // Le voile du territoire (planche B) : sombre et hachuré, percé de ce que l'on a déjà parcouru.
        launch {
            val centre = etat.carte.camera.map { it?.centre }.filter { it != null }.map { it!! }
                .distinctUntilChanged { a, b -> Sentiers.distanceM(a, b) < 8000 }
            combine(combine(enSport, s.enStations) { o, k -> o && !k }, s.donnees.map { it?.territoire }.distinctUntilChanged(), centre) { o, t, c -> Triple(o, t, c) }.collectLatest { (o, t, c) ->
                carte.zone(Couche.TERRITOIRE, if (o && t != null && t.cellules.isNotEmpty()) DessinSport.voile(t, c) else null)
            }
        }
        // Toucher un départ, une de mes séances ou une piste : il est choisi. Toucher la carte vide : tout revient. Toucher un
        // groupe : la caméra vole jusqu'au zoom où il se sépare (croquis 164, planche D).
        launch {
            etat.touches.collect { t ->
                if (etat.carte.mode.value != ModeCarte.SPORT) return@collect
                when {
                    t is Touche.Station -> s.ski.liste.value.firstOrNull { it.id == t.id }?.let { s.touche(); s.ski.choisis(it) }
                    t is Touche.DepartPistes -> s.ski.departs().firstOrNull { it.id == t.id }?.let { d ->
                        // Seule, la piste s'ouvre ; à plusieurs, la feuille les donne une par ligne.
                        if (d.pistes.size == 1) { s.ski.fermeFeuille(); s.choisisSurLaCarte(s.ski.choix(d.pistes[0])) } else { s.touche(); s.ferme(); s.ski.ouvreDepart(d) }
                    }
                    t is Touche.GroupeSport -> {
                        // Ce qui était choisi se ferme, sans rendre la vue d'avant : on va voir le groupe.
                        if (s.choix.value != null) { s.gardeLaVue = true; s.ferme() }
                        carte.vaVers(t.point, TransitionsSport.zoomGroupe(t.zoom, t.expansion, ZOOM_DEGROUPE), TransitionsSport.de(MouvementCarte.GROUPE, carte.animationsReduites))
                    }
                    // Seulement une séance que le téléphone a lue lui-même (jamais un identifiant venu des tuiles).
                    t is Touche.DepartSport && t.id.startsWith(PREFIXE_SEANCE) ->
                        s.mesSeances.value.firstOrNull { PREFIXE_SEANCE + it.id == t.id }?.let { s.choisisSurLaCarte(ChoixSport.Seance(it)) }
                    // L'épingle d'une piste choisie, retouchée : sa feuille.
                    t is Touche.DepartSport && t.id == s.choix.value?.id -> s.ouvreFiche()
                    t is Touche.DepartSport -> s.choisisSurLaCarte(ChoixSport.Depart(depart(t), precis = false))
                    // (Une séance ouverte dans l'application a la carte pour elle seule.)
                    t is Touche.Carte && !s.epure.value -> carteTouchee(t.point)
                    t is Touche.Point && t.couche == Couche.DEPARTS ->
                        t.id.removePrefix("depart:").let { id -> s.departs.value.firstOrNull { it.id == id }?.let { d -> s.choisisSurLaCarte(ChoixSport.Depart(d)) } }
                }
            }
        }
    }

    /** Le vol jusqu'à l'épingle choisie ; posée, sa feuille s'ouvre. */
    private suspend fun vole(c: ChoixSport, ici: work.igor.explorer.ecrans.carte.CameraCarte?) {
        val a = TransitionsSport.de(MouvementCarte.EPINGLE, carte.animationsReduites)
        carte.vaVers(c.depart, TransitionsSport.zoomDepart(ici?.zoom ?: 0.0), a)
        delay(a.dureeMs)
        s.ouvreFiche()
    }

    /** Tout le tracé, dans ce que la feuille laisse voir : un seul glissement, carte au nord. */
    private fun cadre(points: List<PointGeo>, m: MouvementCarte = MouvementCarte.SEANCE) {
        if (points.size >= 2) carte.glisseVers(points, marges(), TransitionsSport.de(m, carte.animationsReduites).dureeMs)
    }

    private fun marges() = taille().let { (l, h) -> SurvolTrace.marges(l, h, if (s.reduite.value) BARRE_DP else s.hauteurFeuille.value) }

    /**
     * La carte touchée hors d'une épingle : la piste sous le doigt ; sinon ce qui est choisi se ferme ; sinon un sentier
     * ou un de mes tracés se souligne, comme avant. Jamais la fiche d'Explorer : tout reste dans le Sport.
     */
    private fun carteTouchee(p: PointGeo) {
        // Le ski et ses stations : une piste du domaine, sinon ce qui est choisi se ferme ; la station reste.
        if (s.filtre.value == FamilleSport.SKI && s.ski.liste.value.isNotEmpty()) {
            val zoom = etat.carte.camera.value?.zoom ?: return
            val piste = if (s.choix.value == null) MoteurStationsSki.touchee(s.ski.domaine.value.orEmpty(), s.ski.couleurs.value, p, zoom) else null
            if (piste != null) { s.ski.fermeFeuille(); s.choisisSurLaCarte(s.ski.choix(piste)) }
            else if (s.choix.value != null) s.ferme() else s.ski.fermeFeuille()
            return
        }
        val sous = etat.sentierSous(p)
        when {
            sous is SentierSous.Piste -> s.choisisSurLaCarte(ChoixSport.UnePiste(sous.piste))
            s.choix.value != null -> s.ferme()
            sous is SentierSous.Trace -> etat.sentiers.choisisTrace(sous.trace)
            sous is SentierSous.Balise -> etat.sentiers.choisisSentier(sous.sentier)
            else -> etat.sentiers.oublie()
        }
    }

    /** « Où courir ? » : un lieu cherché par son nom (igor-geo, sorties/lieux). */
    suspend fun cherche(q: String) {
        // En ski, une station se cherche par son nom ; les lieux seulement si aucune ne le porte.
        if (s.filtre.value == FamilleSport.SKI) {
            val l = work.igor.commun.explorer.StationsSki.cherche(s.ski.liste.value, q)
            if (l.isNotEmpty()) { s.recherche.value = l.map { "${it.nom} · ${work.igor.commun.explorer.StationsSki.sousTitre(it)}" to it.point }; return }
        }
        if (client == null || q.isBlank()) { s.recherche.value = emptyList(); return }
        s.recherche.value = ou { client.ou(q.trim()) } ?: emptyList()
        if (s.recherche.value.isEmpty()) s.avis.value = "Aucun lieu trouvé pour « ${q.trim()} »."
    }

    /** Le ski et ses stations : les épingles que l'on regarde, ou le domaine de la choisie ; null : les départs, comme avant. */
    private fun vueSki(): kotlinx.coroutines.flow.Flow<work.igor.explorer.ecrans.carte.VueSki?> {
        val ski = s.ski
        val tri = combine(ski.fond, ski.proche, etat.carte.position.map { it?.point }.distinctUntilChanged { a, b -> a != null && b != null && Sentiers.distanceM(a, b) < 2000 }) { f, p, ici -> Triple(f, p, ici) }
        val vues = combine(ski.liste, tri, etat.carte.camera) { l, (f, p, ici), cam ->
            MoteurStationsSki.enVue(work.igor.commun.explorer.StationsSki.montrees(l, f, p, ici), cam, taille())
        }.distinctUntilChanged()
        val epingles = combine(vues, ski.choisie) { l, c -> work.igor.commun.explorer.StationsSki.epingles(if (c == null) l else emptyList()) }.distinctUntilChanged()
        val domaine = combine(ski.domaine, ski.couleurs, s.choix, ski.depart) { l, n, c, d ->
            work.igor.commun.explorer.StationsSki.domaine(l.orEmpty(), n, (c as? ChoixSport.UnePiste)?.piste?.id, d?.pistes?.mapTo(mutableSetOf()) { it.id })
        }.distinctUntilChanged()
        // Une piste choisie est seule : les départs des autres s'en vont avec elles.
        val departs = combine(ski.domaine, ski.couleurs, ski.altitudes, s.choix, ski.depart) { l, n, z, c, d ->
            work.igor.commun.explorer.DepartsPistes.geojson(if (c == null) work.igor.commun.explorer.DepartsPistes.de(l.orEmpty(), n, z) else emptyList(), d?.id)
        }.distinctUntilChanged()
        return combine(s.enStations, epingles, domaine, departs) { k, e, d, p -> if (k) work.igor.explorer.ecrans.carte.VueSki(e, d, p) else null }
    }

    private fun efface() {
        s.ferme()
        s.ski.choisis(null); s.legende.value = false
        carte.points(Couche.DEPARTS, emptyList()); carte.points(Couche.SOMMETS, emptyList());
        carte.zone(Couche.TERRITOIRE, null)
        carte.departsSport(null)
    }

    private suspend fun <T> ou(f: suspend () -> T): T? =
        try { f() } catch (x: CancellationException) { throw x } catch (_: Exception) { null }

    companion object {
        /** Le zoom où les groupes de départs se défont (FamilleSport.ZOOM_GROUPES_MAX + 1). */
        const val ZOOM_DEGROUPE = 12.0
        const val PREFIXE_SEANCE = "seance-"
        /** La hauteur prise par la carte du choix, en bas de la carte, et par les onglets (dp). */
        private const val BARRE_DP = 220
        /** La feuille vient de s'ouvrir : le temps de la mesurer, pour cadrer au-dessus d'elle. */
        private const val POSE_FEUILLE_MS = 80L

        /** Un départ des tuiles, touché : la course choisie, sans attendre sa fiche. */
        fun depart(t: Touche.DepartSport) = DepartCourse(
            t.id, t.nom.ifBlank { "Course" }, t.famille.sportCourse, t.km, null, t.boucle, true, t.point, null, null, null, "osm", t.balise,
        )

        /** L'invitation d'Igor (planche B), d'après le ciel, la Body Battery et l'agenda ; null : pas d'invitation. */
        fun invitation(d: DonneesSport?, depart: DepartCourse?, maintenant: Long, zone: ZoneId = ZoneId.systemDefault()): String? =
            d?.let { CarteSport.invitation(CarteSport.fenetre(it.heures, maintenant, zone), it.energie, it.occupe, depart) }
    }
}
