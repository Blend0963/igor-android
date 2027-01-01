package work.igor.explorer.ecrans.etat

import work.igor.commun.guidage.PontGuidage
import work.igor.commun.guidage.HorsVoiture
import work.igor.commun.guidage.ItineraireGarde
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import work.igor.commun.explorer.guidage.AlertesRoute
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.RaisonGeo
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.DepartTrajet
import work.igor.commun.explorer.guidage.DistanceVive
import work.igor.commun.explorer.guidage.PlaceAuDepart
import work.igor.commun.explorer.guidage.Annonce
import work.igor.commun.explorer.guidage.Carburant
import work.igor.commun.explorer.guidage.Choix
import work.igor.commun.explorer.guidage.CouleursTrajet
import work.igor.commun.explorer.guidage.DegradeTrafic
import work.igor.commun.explorer.guidage.DestinationTexte
import work.igor.commun.explorer.guidage.EstimeTunnel
import work.igor.commun.explorer.guidage.Evenement
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.Guide
import work.igor.commun.explorer.guidage.ItineraireTransports
import work.igor.commun.explorer.guidage.LeLong
import work.igor.commun.explorer.guidage.LectureGuidage
import work.igor.commun.guidage.frise.DemandePrix
import work.igor.commun.guidage.frise.StationPrix
import work.igor.commun.explorer.guidage.Limiteur
import work.igor.commun.explorer.guidage.LimitesRadars
import work.igor.commun.explorer.guidage.MeteoDuTrajet
import work.igor.commun.explorer.guidage.MeteoTrajet
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.Option
import work.igor.commun.explorer.guidage.Parcours
import work.igor.commun.explorer.guidage.TraceSuperpose
import work.igor.commun.explorer.guidage.ProchainDepart
import work.igor.commun.explorer.guidage.Radar
import work.igor.commun.explorer.guidage.Radars
import work.igor.commun.explorer.guidage.Releve
import work.igor.commun.explorer.guidage.SorteAnnonce
import work.igor.commun.explorer.guidage.SorteGarde
import work.igor.commun.explorer.guidage.SourceGuidage
import work.igor.commun.explorer.guidage.StationService
import work.igor.commun.explorer.guidage.StationTrajet
import work.igor.commun.explorer.guidage.Stations
import work.igor.commun.explorer.guidage.TriStations
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.LigneCarte
import work.igor.explorer.ecrans.carte.PointCarte
import work.igor.explorer.ecrans.carte.PositionCarte
import kotlin.math.max
import kotlin.math.min

/** Ce qui parle : la voix d'Igor et celle du téléphone dans l'application (ParleurIgor), une liste dans les essais. */
fun interface Parleur {
    fun dis(texte: String)

    /** Le bip discret d'un radar, la voix coupée ([work.igor.commun.explorer.guidage.BipRadar]) ; la musique baisse le temps du son. */
    fun bip() {}

    /**
     * « Essayer la voix » : dit [texte] et rapporte ce qui se passe par [suite], autant de fois qu'il le faut (la voix se
     * prépare, parle, a fini, ou ne peut pas parler et pourquoi). Par défaut : dit, et c'est fini.
     */
    fun essaie(texte: String, suite: (EssaiVoix) -> Unit) { dis(texte); suite(EssaiVoix.Dit) }
}

/** Où en est « Essayer la voix ». */
sealed interface EssaiVoix {
    /** Le moteur de voix d'Android démarre : la phrase sera dite dès qu'il est prêt. */
    data object Prepare : EssaiVoix
    /** La phrase est en train d'être dite. */
    data object Parle : EssaiVoix
    /** La phrase a été dite jusqu'au bout. */
    data object Dit : EssaiVoix
    /** La voix ne peut pas parler : [raison], à montrer à l'écran. */
    data class Echec(val raison: String) : EssaiVoix
}

/** Ce qui garde les choix de l'utilisateur (voix, carburant, mode, évitements) : les préférences de l'appareil. */
interface Memoire {
    fun lis(cle: String): String?
    fun ecris(cle: String, valeur: String)
}

/**
 * Le moteur des itinéraires et du guidage : il reçoit les ordres des écrans (EtatItineraires, EtatStations, EtatVoix)
 * et les positions de la carte, appelle igor-geo, fait avancer le Guide (commun) et dessine sur la carte. Il tourne
 * tant que l'écran d'Explorer est là ([suis], lancé par MoteurGuidage).
 *
 * Appels d'igor-geo (inventaire § 5, 6, 7, 13, 17) : route, route_along, route_weather, car_set (destination),
 * car_limit, car_cameras, car_nearby, car_fuel, car_pois, here_parking ; GET car/parked.
 */
class Navigation(
    private val etat: ExplorerEtat,
    private val geo: Geo?,
    private val carte: Carte,
    private val parleur: Parleur,
    private val memoire: Memoire,
    private val horloge: () -> Long = System::currentTimeMillis,
    private val heure: (Long) -> String = { Formats.heure(it) },
    private val prochainDepart: (suspend () -> ProchainDepart?)? = SourceGuidage.prochainDepart,
    /**
     * Le moteur d'Explorer (vrai) ou celui d'Igor Sport (faux) : seul celui d'Explorer parle à l'autoradio, reçoit ses
     * gestes, garde l'itinéraire en voiture et répond à « Fin de trajet » (retour du 20 décembre 2026).
     */
    private val principal: Boolean = true,
    /** Le guidage publié à l'autoradio (PublicationGuidage.kt) : il ne fait rien tant que le téléphone n'est pas dans la voiture. */
    private val publication: PublicationGuidage = PublicationGuidage(etat, horloge = horloge, autoradio = principal),
    /** La vitesse réelle (m/s) lue sur la prise OBD, pour l'estime dans un tunnel ; null si inconnue. */
    private val vitesseReelle: () -> Double? = { SourceGuidage.vitesseReelle?.invoke() },
    /** Le téléphone est dans la voiture (Bluetooth ou socle) : la pause et la reprise du guidage (croquis 144). */
    private val enVoiture: () -> Boolean = { PontGuidage.enVoiture() },
    /** Rouvrir la carte au premier plan quand le guidage reprend. */
    private val ouvreCarte: () -> Unit = { PontGuidage.ouvreCarte() },
) {
    /** Croquis 144, n° 3 et 4 : la pause hors de la voiture, la reprise au retour. */
    private val horsVoiture = HorsVoiture()
    private var repriseAuProchain = false
    /** Croquis 154 : l'itinéraire gardé (écrit à [gardeeA]) ; la reprise tentée une fois par montée dans la voiture. */
    private var gardee: Destination? = null
    private var gardeeA = 0L
    private var repriseTentee = false
    private val it_ = etat.itineraires
    /** Le calage sur la route (CalageRoute), qui nourrit le repère et dit au guidage sur quelle route l'on roule. */
    private val caleur = Caleur(carte)
    private val gu = etat.guidage
    private val st = etat.stations

    private var guide: Guide? = null
    private var option: Option? = null
    private var options: List<Option> = emptyList()
    private val dits = mutableMapOf<String, Int>()
    private var debutTrajet = 0L
    private var long: LeLong? = null
    /** Ce qui longe chaque chemin proposé (route_along), par indice : le choisi part avec les siens. */
    private var longsChoix: Map<Int, LeLong> = emptyMap()
    /** Les radars du parcours placés le long de la trace (RadarsCarte.places), refaits quand le parcours ou une source change. */
    private var radarsPlaces: Pair<List<Any?>, List<RadarPlace>>? = null
    private var radarsVus: List<PointCarte>? = null
    private var meteo: MeteoTrajet? = null
    /** Quand relire la météo du trajet (croquis 79) : nouvel itinéraire, 15 min, 20 km ; 12 lectures par heure au plus. */
    private val relecture = work.igor.commun.explorer.guidage.RelectureMeteo()
    private var radarsOfficiels: List<Radar> = emptyList()
    private var limitesRadars = LimitesRadars()
    private var radarsCentre: PointGeo? = null
    private var radarsDemandes = Long.MIN_VALUE / 2
    private var radarDit: String? = null
    private val bipRadar = work.igor.commun.explorer.guidage.BipRadar()
    private val limiteur = Limiteur()
    private var limiteEnCours = false
    private var prixLocal: Double? = null
    /** Autour d'où [prixLocal] a été lu : un départ ailleurs (croquis 180) a ses prix à lui. */
    private var prixLocalDe: PointGeo? = null
    /** Quand les itinéraires montrés ont été calculés. */
    private var calculeA = Long.MIN_VALUE / 2
    private var dernier: PositionCarte? = null
    /** Le GPS se tait (un tunnel) : la position estimée le long de l'itinéraire (conception « GPS fluide »). */
    private val estime = EstimeTunnel()
    private var estimeeMontree = false
    private var vitesse = 0.0
    private var bandeauGardeJusqua = 0L
    private var messageJusqua = 0L
    private var parkingsJusqua = 0L
    private var dessineA = Long.MIN_VALUE / 2
    private var dessineDe = -1e9
    /** Le parcours dont la route est dessinée entière, et l'abscisse (m) où son bleu est rogné ; null : à redessiner. */
    private var routeDessinee: Parcours? = null
    private var avancee: Double? = null
    private var reperesA = Long.MIN_VALUE / 2
    private var trajetA = Long.MIN_VALUE / 2
    private var doigtA: Long? = null
    private var zoom: Double? = null
    private var etage = 0
    private var calcul: Job? = null
    private var minuteur: Job? = null
    private var recalcul = false
    private var numeroRecalcul = 0
    private var stationsRecues: Triple<List<StationService>, List<StationService>?, PointGeo>? = null
    /** Pendant le guidage, la seule source de la couche STATIONS : celles du trajet, gardées tant que la réponse suivante n'est pas là. */
    private var stationsTrajet: List<StationTrajet> = emptyList()
    private var stationsVues: List<PointCarte>? = null
    /** Les jonctions du guidage : la fenêtre (trame et caméra) et le zoom de la carte (ZoomCarrefour.kt). */
    /** Les alertes et les aires de la route (croquis 247). */
    private val alertes = AlertesDuGuidage(geo, horloge)
    private var alertesVues: List<PointCarte> = emptyList()
    private val jonctions = JonctionsDuGuidage { etat.carte.obstacles.zone() }
    /** Un trajet en transports (croquis 122) : dessiné aux couleurs de ses lignes, suivi arrêt par arrêt, sans bandeau. */
    private val transports = TransportsDuGuidage(carte) {
        val l = etat.carte.lumiere.value
        etat.carte.reglages.value.satellite || l == work.igor.commun.explorer.Eclairage.NUIT || l == work.igor.commun.explorer.Eclairage.CREPUSCULE
    }

    suspend fun suis() = coroutineScope {
        reprendsLesReglages()
        // L'autoradio : ce qu'il lit du guidage en voiture, la voix qui lui est laissée tant qu'il écoute, ses gestes.
        publication.source = {
            val g = guide; val p = dernier; val pl = g?.derniere
            if (g == null || p == null || pl == null || option?.route?.mode != "car") null
            else GuidageVu(g.parcours, pl.a, p.point, vitesse, g.destination, gu.restant.value, gu.limitation.value?.kmh, gu.radar.value,
                (long?.radars.orEmpty() + radarsOfficiels).distinctBy { "%.4f,%.4f".format(it.position.lat, it.position.lon) }, long?.stations.orEmpty(), g.meteo,
                gu.jonction.value, limitesRadars, alertes.alertes, alertes.aires, alertes.autres)
        }
        publication.auTelephone = ::disIci
        publication.contourne = { id ->
            val p = etat.carte.position.value
            (p != null && alertes.contourne(id)).also { if (it) recalcule(this, p!!.point, quiet = false, nouvelle = it_.destination.value) }
        }
        publication.continueRoute = alertes::gardeRoute
        // La barre du trajet et ses vignettes (croquis 93) : même horloge que le moteur, les prix par car_fuel (1 km).
        gu.vignettes.horloge = horloge
        gu.vignettes.prix = geo?.let { g -> { d -> prixStations(g, d) } }
        launch { etat.touches.collect { if (it is Touche.Carte) gu.vignettes.ferme() } }
        publication.pret = { geo != null }
        launch { publication.suis() }
        launch { etat.voix.mode.drop(1).collect { memoire.ecris(VOIX, it.cle) } }
        launch { etat.voix.choix.drop(1).collect { memoire.ecris(QUI_PARLE, it.cle) } }
        launch { st.carburant.drop(1).collect { memoire.ecris(CARBURANT, it.cle) } }
        // Seul le mode choisi est gardé (croquis 122), pas celui qu'impose un trajet (à pied vers la voiture garée).
        launch { it_.prefere.drop(1).collect { memoire.ecris(MODE, it.cle) } }
        launch { it_.evites.drop(1).collect { memoire.ecris(EVITES, it.joinToString(",")) } }
        launch {
            etat.voix.essais.collect {
                if (etat.voix.mode.value == ModeVoix.MUET) etat.voix.essai.value = EssaiVoix.Echec(EtatVoix.EN_MUET)
                else parleur.essaie(EtatVoix.PHRASE) { etat.voix.essai.value = it }
            }
        }
        launch { st.demandes.collect { launch { chercheStations() } } }
        launch { combine(st.tri, st.carburant) { _, _ -> }.collect { relignes() } }
        launch { it_.choisi.collect { if (!gu.actif.value) dessineChoix() } }
        // Le détail d'une option en transports ouvert : la caméra cadre ce trajet ; refermé, toutes les options.
        launch { it_.detail.drop(1).collect { if (!gu.actif.value && options.isNotEmpty()) dessineChoix(cadre = true) } }
        launch { etat.carte.lumiere.drop(1).collect { reteinte() } }
        launch { etat.carte.reglages.map { it.satellite }.distinctUntilChanged().drop(1).collect { reteinte() } }
        launch {
            it_.ordres.collect { o ->
                arreteDepart()
                when (o) {
                    OrdreGuidage.Calcule -> {
                        val d = it_.destination.value
                        val g = guide
                        // Pendant le guidage, une étape ajoutée ou retirée vers la même arrivée : on recalcule sur le même choix.
                        if (g != null && d != null && Geodesie.distance(d.position, g.destination.position) < 1) {
                            etat.carte.position.value?.let { p -> recalcule(this, p.point, quiet = false, nouvelle = d) }
                        } else {
                            // Une autre arrivée : l'itinéraire d'avant n'a plus à revenir.
                            if (g != null) oublieItineraire()
                            if (g != null || transports.actif) arrete(silencieux = true)
                            calcul?.cancel(); calcul = launch { calcule() }
                        }
                    }
                    is OrdreGuidage.Partir -> pars(o.indice)
                    OrdreGuidage.Arreter -> arrete()
                    is OrdreGuidage.VersParking -> versLeParking(o.indice)
                    OrdreGuidage.YAller -> yAller()
                    is OrdreGuidage.VersStation -> versLaStation(o.ligne)
                    OrdreGuidage.Choisi -> if (options.isNotEmpty() && !gu.actif.value && it_.mode.value != ModeTrajet.TRANSPORTS) lanceDepart(this)
                    OrdreGuidage.Attendre -> {}
                    OrdreGuidage.Regarder -> if (!gu.actif.value) dessineChoix(cadre = true)
                    OrdreGuidage.Annuler -> if (!gu.actif.value) { calcul?.cancel(); options = emptyList(); videChoix(); oublieItineraire() }
                }
            }
        }
        launch { etat.carte.position.filterNotNull().collect { p -> recoit(p, this@coroutineScope) } }
        // Le dernier geste sur la carte qui ne suit plus : le suivi coupé, puis chaque mouvement de la caméra (seul le doigt
        // la bouge quand elle ne suit pas pendant le guidage).
        launch { combine(etat.carte.suivi, etat.carte.camera) { s, _ -> s }.collect { s -> if (!s) doigtA = horloge() } }
        // La feuille des itinéraires quittée (hors écran déporté) : plus de départ automatique.
        // Sur le socle, tant qu'un autoradio écoute (l'écran déporté) : la flèche toujours, même sans trajet (demande du 18 décembre).
        // Relié à la voiture (demande du 20 décembre 2026) : la flèche, même sans trajet ni autoradio qui écoute.
        launch { etat.trajetEnCours.debut.map { it != null }.distinctUntilChanged().collect { surLeSocle = it; majRepere() } }
        launch { etat.panneaux.ouvert.collect { if (it != Panneau.ITINERAIRES && !publication.deporte) arreteDepart() } }
        launch {
            etat.touches.collect { t ->
                if (t is Touche.Point && t.couche == Couche.VOITURE) versLaVoiture()
                // Un appui long pendant le choix de l'itinéraire : une étape (3 au plus).
                // Sur l'écran déporté, c'est la vignette qui le fait (PublicationGuidage.appuiLong).
                // Un bout du trajet se choisit (croquis 180) : l'appui long le pose.
                if (t is Touche.Long && etat.boutAttendu()) { etat.poseBout(t.point, DepartTrajet.POINT_CARTE); return@collect }
                if (t is Touche.Long && etat.panneaux.ouvert.value == Panneau.ITINERAIRES && !publication.deporte) it_.ajouteEtape(t.point, "Étape ${(it_.destination.value?.etapes?.size ?: 0) + 1}")
            }
        }
        // Arrivé au départ choisi (croquis 180) : le bouton redevient « Partir » tout seul ; un calcul vieux de plus de
        // 5 min est refait, les bouchons ont changé. Rien ne part sans le doigt.
        launch {
            combine(etat.carte.position, it_.depart) { _, _ -> it_.place() }.distinctUntilChanged().collect { p ->
                if (p == PlaceAuDepart.PRES && options.isNotEmpty() && !gu.actif.value && etat.panneaux.ouvert.value == Panneau.ITINERAIRES &&
                    it_.detail.value == null && !it_.regarde.value && horloge() - calculeA > VIEUX_CALCUL_MS) { calcul?.cancel(); calcul = launch { calcule() } }
            }
        }
        // Un trajet proposé de dehors (la notification « Itinéraire vers … ») : pris dès que le moteur tourne, une fois.
        // Pendant un guidage, elle est laissée de côté : le guidage en cours n'est jamais coupé par une notification.
        launch {
            it_.demandeExterieure.collect {
                if (it != null) { if (gu.actif.value) it_.demandeExterieure.value = null else it_.prendsDemandeExterieure() }
            }
        }
        // « Fin de trajet » ou « Terminer » (le téléphone) : le guidage s'arrête et l'itinéraire gardé est oublié.
        if (principal) {
            val finDeTrajet: () -> Unit = { memoire.ecris(ItineraireGarde.CLE, ""); it_.arreter() }
            SourceGuidage.arreteGuidage = finDeTrajet
            launch { try { awaitCancellation() } finally { if (SourceGuidage.arreteGuidage === finDeTrajet) SourceGuidage.arreteGuidage = null } }
        }
        launch { while (true) { chaqueSeconde(); delay(1000) } }
        launch { while (true) { delay(1000); estimeSansGps(this) } }
        launch { while (true) { if (!gu.actif.value) regardeLeDepart(); delay(30_000) } }
        launch { while (true) { regardeLaVoiture(); delay(60_000) } }
    }

    /** La flèche du guidage en voiture (sinon le point) ; et l'écran déporté, où c'est toujours la flèche. */
    private var flecheGuidage = false
    private var surLeSocle = false
    private fun majRepere() = carte.repere(flecheGuidage || surLeSocle)

    private fun reprendsLesReglages() {
        if (principal) it_.dernier.value = ItineraireGarde.lis(memoire.lis(ItineraireGarde.CLE_DERNIER), horloge(), gardeMs = DERNIER_MS)?.let { d ->
            d to (ModeTrajet.entries.firstOrNull { it.cle == memoire.lis(ItineraireGarde.CLE_DERNIER + "_mode") } ?: ModeTrajet.VOITURE) }
        etat.voix.choisis(ModeVoix.lis(memoire.lis(VOIX)))
        etat.voix.choix.value = work.igor.commun.explorer.guidage.ChoixVoix.lis(memoire.lis(QUI_PARLE))
        st.carburant.value = Carburant.lis(memoire.lis(CARBURANT))
        val mode = ModeTrajet.entries.firstOrNull { it.cle == memoire.lis(MODE) } ?: ModeTrajet.VOITURE
        it_.prefere.value = mode
        it_.mode.value = mode
        it_.evites.value = memoire.lis(EVITES)?.split(',')?.filter { c -> c.isNotBlank() && work.igor.commun.explorer.guidage.Evitement.entries.any { it.cle == c } }.orEmpty()
    }

    // --- les itinéraires (chooseRoute) ---
    private suspend fun ici(): PointGeo? = etat.carte.position.value?.point
        ?: withTimeoutOrNull(20_000) { etat.carte.position.filterNotNull().first() }?.point

    private suspend fun calcule() = coroutineScope {
        val d = it_.destination.value ?: return@coroutineScope
        val g = geo ?: run { it_.erreur.value = "La carte n'est pas reliée au site d'Igor."; return@coroutineScope }
        it_.enCours.value = true; it_.erreur.value = null
        etat.panneaux.ouvre(Panneau.ITINERAIRES)
        // Le départ choisi (croquis 180), sinon la position : sans GPS, un trajet depuis ailleurs se calcule quand même.
        val de = it_.depart.value?.position ?: ici() ?: run { it_.enCours.value = false; it_.erreur.value = "Position inconnue : la carte attend le GPS du téléphone."; return@coroutineScope }
        if (DepartTrajet.memeEndroit(de, d)) {
            it_.enCours.value = false; videChoix()
            it_.erreur.value = DepartTrajet.MEME_ENDROIT
            return@coroutineScope
        }
        val mode = it_.mode.value
        val voiture = mode == ModeTrajet.VOITURE
        if (prixLocalDe?.let { Geodesie.distance(it, de) > PRIX_AILLEURS_M } == true) prixLocal = null
        if (voiture && prixLocal == null) { prixLocalDe = de; launch { prixAutour(g, de).let { p -> if (prixLocalDe == de) prixLocal = p } } }
        val opts: List<Option>
        var erreur: String? = null
        if (voiture) {
            val demandes = Choix.demandes(it_.evites.value)
            val reponses = demandes.map { q -> async { demande(g, d, de, mode, q.evite, q.plusCourt, 0) } }.awaitAll()
            erreur = reponses.firstNotNullOfOrNull { it.raison }
            opts = Choix.options(demandes, reponses.map { r -> r.json?.let { Lecture.itineraires(it) }?.takeIf { it.ok }?.routes?.firstOrNull() })
        } else {
            val r = demande(g, d, de, mode, emptyList(), false, 2)
            erreur = r.raison
            opts = Choix.optionsSansVoiture(mode, r.json?.let { Lecture.itineraires(it) }?.takeIf { it.ok }?.routes.orEmpty())
        }
        it_.enCours.value = false
        options = opts; calculeA = horloge()
        longsChoix = emptyMap()
        if (opts.isEmpty()) {
            it_.choix.value = emptyList()
            it_.erreur.value = erreur ?: if (mode == ModeTrajet.TRANSPORTS) "Transports en commun indisponibles" else "Pas d'itinéraire vers ${d.nom}"
            return@coroutineScope
        }
        it_.choisi.value = 0
        montreChoix()
        dessineChoix(cadre = true)
        // Sans geste, le premier part au bout de 10 s, compté à l'écran ; un choix touché relance le compte pour lui.
        // En transports, rien ne part seul (croquis 122) : on regarde les options, on ouvre la sienne, on démarre.
        // Un trajet proposé par Igor (l'ordre « destination ») non plus : la personne choisit et part elle-même.
        if (mode != ModeTrajet.TRANSPORTS && !it_.sansDepartAuto) lanceDepart(this@coroutineScope)
        // Les radars et le gazole sur chaque chemin, la météo de chacun : quand ils arrivent.
        opts.forEachIndexed { i, o ->
            launch {
                val l = long(g, o.route) ?: return@launch
                if (options !== opts) return@launch
                longsChoix = longsChoix + (i to l)
                majChoix(i) { it.copy(radars = l.radars.size, gazoleMin = l.stations.minOfOrNull { s -> s.gazole }) }
                if (!gu.actif.value) { if (i == it_.choisi.value) dessineChoix() }
                // Parti sur ce chemin avant sa réponse : ses radars et ses stations tout de suite.
                else if (option === o && long == null) { long = l; dessineGuidage(guide?.derniere?.a ?: 0.0, force = true) }
            }
            launch {
                val m = meteoDe(g, Parcours(o.route), 0.0, 5) ?: return@launch
                val t = MeteoDuTrajet.texte(m, heure)
                majChoix(i) { it.copy(meteo = t.ifEmpty { null }, meteoMauvaise = m.pire() != null) }
            }
        }
    }

    private fun montreChoix() {
        val couts = options.map { Choix.cout(it.route, prixLocal) }
        it_.choix.value = options.mapIndexed { i, o -> ChoixVu(o, couts[i], couts[i]?.let { c -> Choix.texteCout(c, couts.firstOrNull()) }) }
    }

    private fun majChoix(i: Int, f: (ChoixVu) -> ChoixVu) {
        val l = it_.choix.value
        if (i !in l.indices) return
        it_.choix.value = l.toMutableList().also { it[i] = f(it[i]) }
    }

    /** La réponse du service route, ou pourquoi il n'y en a pas (le mot d'igor-geo, du site, ou l'absence de clé). */
    private class ReponseRoute(val json: JsonObject?, val raison: String?)

    private suspend fun demande(g: Geo, d: Destination, de: PointGeo, mode: ModeTrajet, evite: List<String>, plusCourt: Boolean, variantes: Int, boites: List<List<Double>> = emptyList(), peages: Boolean = true): ReponseRoute {
        val voiture = mode == ModeTrajet.VOITURE
        val cap = dernier?.cap?.takeIf { voiture && vitesse > 2.8 && it_.depart.value == null }
        val corps = buildJsonObject {
            put("from", JsonArray(listOf(JsonPrimitive(de.lat), JsonPrimitive(de.lon))))
            put("to", JsonArray(listOf(JsonPrimitive(d.position.lat), JsonPrimitive(d.position.lon))))
            put("via", JsonArray(if (voiture) d.etapes.take(3).map { JsonArray(listOf(JsonPrimitive(it.position.lat), JsonPrimitive(it.position.lon))) } else emptyList()))
            put("avoid_types", JsonArray(if (voiture) evite.take(6).map(::JsonPrimitive) else emptyList()))
            put("route_type", if (plusCourt) "shortest" else "fastest")
            put("mode", mode.cle)
            if (variantes > 0) put("alternatives", variantes)
            if (!peages) put("tolls", false)
            if (voiture && boites.isNotEmpty()) put("avoid", JsonArray(boites.map { b -> JsonArray(b.map(::JsonPrimitive)) }))
            if (cap != null) put("heading", (cap % 360 + 360) % 360)
        }
        return try {
            val r = g.appel("route", corps)
            ReponseRoute(r, LectureGuidage.raisonItineraire(r))
        } catch (x: CancellationException) { throw x } catch (x: Exception) {
            // Le site ou igor-geo a refusé (rôle sans carte, igor-geo absent, Igor trop ancien…) : on le dit.
            ReponseRoute(null, RaisonGeo.de(x))
        }
    }

    private suspend fun long(g: Geo, r: Itineraire): LeLong? {
        val k = max(1, (r.trace.size + 379) / 380)
        val pts = r.trace.filterIndexed { i, _ -> i % k == 0 || i == r.trace.size - 1 }.take(400)
        val corps = buildJsonObject {
            put("points", JsonArray(pts.map { JsonArray(listOf(JsonPrimitive(Math.round(it.lon * 1e5) / 1e5), JsonPrimitive(Math.round(it.lat * 1e5) / 1e5))) }))
            put("fuel", r.mode == "car")
        }
        return runCatching { LectureGuidage.leLong(g.appel("route_along", corps)) }.getOrNull()
    }

    private suspend fun meteoDe(g: Geo, p: Parcours, depuis: Double, n: Int, serre: Boolean = false): MeteoTrajet? {
        val (pts, ds) = if (serre) MeteoDuTrajet.pointsSerres(p, depuis, horloge() / 1000.0) else MeteoDuTrajet.points(p, depuis, horloge() / 1000.0, n)
        val corps = buildJsonObject { put("points", JsonArray(pts.map { q -> JsonArray(q.map { JsonPrimitive(it) }) })) }
        val r = runCatching { LectureGuidage.meteo(g.appel("route_weather", corps)) }.getOrNull() ?: return null
        return MeteoDuTrajet.zones(p, depuis, ds, r)
    }

    /** Les prix de la station d'une vignette (croquis 93), comme l'autoradio : car_fuel autour d'elle ; null si refusé. */
    private suspend fun prixStations(g: Geo, d: DemandePrix): List<StationPrix>? {
        val r = runCatching { g.appel("car_fuel", buildJsonObject { put("latitude", d.lat); put("longitude", d.lon); put("radius_km", d.rayonKm) }) }.getOrNull() ?: return null
        return LectureGuidage.stationsPrix(r)?.map { StationPrix(it.position.lat, it.position.lon, it.adresse, it.ville, it.prix, it.ruptures.keys) }
    }

    private suspend fun prixAutour(g: Geo, p: PointGeo): Double? {
        val r = runCatching { g.appel("car_fuel", buildJsonObject { put("latitude", p.lat); put("longitude", p.lon); put("radius_km", 10) }) }.getOrNull() ?: return null
        val prix = Choix.prixMoyen(LectureGuidage.stationsPrix(r).orEmpty().mapNotNull { it.prix["gazole"] })
        if (prix != null && !gu.actif.value && options.isNotEmpty()) montreChoix()
        return prix
    }

    /** Le choix en bleu, les autres en gris chaud, la destination et ses étapes ; tout dans le cadre. */
    private fun dessineChoix(cadre: Boolean = false) {
        val opts = options
        if (opts.isEmpty()) return
        val i = it_.choisi.value.coerceIn(opts.indices)
        val autres = opts.filterIndexed { k, _ -> k != i }.mapIndexed { k, o -> LigneCarte("autre$k", o.route.trace, PaletteExplorer.AUTRES_ITINERAIRES, 6f, echelle = true) }
        carte.lignes(Couche.ITINERAIRES_AUTRES, autres)
        // En transports (igor-geo 0.85) : le choisi aux couleurs de ses lignes, ses stations en épingles (croquis 122).
        // Sans aucun tracé d'étape (HERE sans polyline), le trajet de l'option, comme avant.
        val tr = opts[i].route.transports?.takeIf(ItineraireTransports::dessinable)
        if (tr != null) {
            carte.lignes(Couche.ITINERAIRE, emptyList())
            transports.dessine(tr)
            dessineDestination()
            radarsVus = null
            carte.points(Couche.RADARS, emptyList()); carte.points(Couche.STATIONS, emptyList())
            if (cadre) carte.cadre(if (it_.detail.value != null) ItineraireTransports.cadre(tr)
                else opts.flatMap { o -> o.route.transports?.let(ItineraireTransports::cadre) ?: o.route.trace }, 64)
            return
        }
        transports.efface()
        val (suite, ligne) = tracePar(opts[i].route, etapeSur(Parcours(opts[i].route), it_.destination.value), "choisi")
        if (suite.isNotEmpty()) carte.lignes(Couche.ITINERAIRES_AUTRES, autres + suite)
        carte.lignes(Couche.ITINERAIRE, listOf(ligne))
        dessineDestination()
        val l = longsChoix[i]
        // Tous les radars du chemin choisi, dans leur couche (jamais celle des incidents), le premier sur la route par-dessus.
        radarsVus = null
        carte.points(Couche.RADARS, RadarsCarte.points(RadarsCarte.places(Parcours(opts[i].route), l?.radars.orEmpty(), emptyList()), 0.0))
        carte.points(Couche.STATIONS, l?.stations.orEmpty().sortedBy { it.gazole }.take(2).mapIndexed { k, s ->
            PointCarte("gazole$k", s.position, PaletteExplorer.VERT, "gas-station", etiquette = Choix.euros(s.gazole).replace(" €", "").let { "%s €".format(it) }, forme = work.igor.commun.explorer.Famille.VOITURE)
        })
        if (cadre) carte.cadre(opts.flatMap { o -> o.route.trace.filterIndexed { k, _ -> k % max(1, o.route.trace.size / 60) == 0 } + o.route.trace.last() }, 64)
    }

    private fun dessineDestination() {
        val d = it_.destination.value
        carte.points(Couche.DESTINATION, if (d == null) emptyList() else
            teintes().let { t ->
                // Les drapeaux dans les couleurs du trajet (croquis 116) : l'arrivée en turquoise, les étapes en violet.
                listOfNotNull(it_.depart.value?.let { PointCarte("depart", it.position, "#F3EFE7", titre = it.nom) }) +
                listOf(PointCarte("destination", d.position, t.arrivee, "flag-checkered", d.nom, grand = true, priorite = 1.0)) +
                    d.etapes.mapIndexed { k, e -> PointCarte("etape$k", e.position, t.etape, "flag-variant", e.nom, priorite = 10.0 - k) }
            })
    }

    // --- le départ automatique (compté à l'écran : EtatItineraires.departDans) ---
    /**
     * Le compte à rebours du choisi : 10 s (25 s quand un autoradio écoute et peut choisir aussi), puis le départ, si la
     * feuille est toujours ouverte (ou l'écran déporté, où elle n'est pas montrée) et qu'aucun guidage n'est parti.
     */
    private fun lanceDepart(portee: CoroutineScope) {
        arreteDepart()
        // Depuis un autre départ, rien ne part tout seul (croquis 180).
        if (!DepartTrajet.departAuto(it_.place())) return
        val delai = if (publication.ecoute) PublicationGuidage.DELAI_CHOIX_MS else Choix.DELAI_CHOIX_MS
        minuteur = portee.launch {
            var reste = delai
            while (reste > 0) {
                it_.departDans.value = ((reste + 999) / 1000).toInt()
                val pas = (reste - 1) % 1000 + 1
                delay(pas)
                reste -= pas
            }
            it_.departDans.value = null
            if ((etat.panneaux.ouvert.value == Panneau.ITINERAIRES || publication.deporte) && !gu.actif.value) pars(it_.choisi.value)
        }
    }

    /** Plus de compte à rebours (tout de suite à l'écran : jamais par un « finally » qui viendrait après le suivant). */
    private fun arreteDepart() {
        minuteur?.cancel(); minuteur = null
        it_.departDans.value = null
    }

    // --- partir, arrêter ---
    private fun pars(indice: Int) {
        val o = options.getOrNull(indice) ?: return
        val d = it_.destination.value ?: return
        // Loin du départ choisi, aucun guidage, d'où que vienne la demande (l'écran, l'autoradio, un tracé touché).
        if (!DepartTrajet.peutPartir(it_.place())) return
        it_.depart.value = null; it_.regarde.value = false
        gu.arrivee.value = null; parcouruM = 0.0
        if (principal) {
            // « Reprendre le dernier guidage » (croquis 200) : gardé sur l'appareil, comme l'historique des recherches.
            it_.dernier.value = d to it_.mode.value
            memoire.ecris(ItineraireGarde.CLE_DERNIER, ItineraireGarde.ecris(d, horloge()))
            memoire.ecris(ItineraireGarde.CLE_DERNIER + "_mode", it_.mode.value.cle)
        }
        o.route.transports?.let { tr -> parsEnTransports(o, d, tr); return }
        arreteDepart()
        option = o
        debutTrajet = horloge()
        dits.clear(); radarDit = null
        limiteur.nouveauTrajet(); limitesRadars = LimitesRadars()
        val voiture = o.route.mode == "car"
        guide = Guide(Parcours(o.route), d, debutTrajet, voiture, dits)
        gu.trace.value = o.route.trace.takeIf { voiture }
        // La part du téléphone pour le carnet des trajets : en voiture seulement ; un nouveau départ ferme la précédente.
        finitPart(arrive = false)
        val nomPart = d.nom.takeIf { it.isNotBlank() && it != "destination" }
        // Le suivi des trajets du téléphone tient le trajet quand le téléphone est dans la voiture ; sinon, la part du guidage.
        suiviTenu = voiture && runCatching { SourceGuidage.suivi?.guidage(nomPart, o.route.peageEur, o.route.garesPeage) }.getOrNull() == true
        partTelephone = if (voiture && !suiviTenu) work.igor.commun.voiture.PartGuidee(nomPart, o.route.peageEur, o.route.garesPeage) else null
        arriveeVue = false
        estime.oublie()
        alertes.oublie()
        long = longsChoix[indice]
        meteo = null
        relecture.nouveauParcours()
        gu.actif.value = true
        gu.nomDestination.value = d.nom
        gu.depart.value = null
        gu.bandeau.value = null; gu.distance.value = null
        etat.panneaux.fermeTout()
        carte.lignes(Couche.ITINERAIRES_AUTRES, emptyList())
        flecheGuidage = voiture; majRepere()
        // Le mode guidage tout de suite : la flèche suivie de derrière, dans le sens de la route, en 3D.
        etat.carte.vueGuidage()
        if (o.route.zfe.isNotEmpty()) montre("Zone à faibles émissions · vignette requise", 9000)
        // La destination écrite côté site (car_set, au format de gpsFormatDest) et ce qui longe le trajet : par la boucle.
        aEcrire = DestinationTexte.ecris(d.copy(eviter = o.evite.filter { it in setOf("motorways", "tollRoads", "ferries") }))
        destinationEcrite = true
        aChercher = true
        dessineGuidage(0.0, force = true)
    }

    /**
     * Partir en transports (croquis 122, écran 5) : ni bandeau ni Guide (ni recalcul : sous terre, le GPS se trompe
     * trop) ; le trajet reste dessiné en couleurs, le point bleu suivi à plat, et chaque position dit où l'on en est.
     */
    private fun parsEnTransports(o: Option, d: Destination, tr: work.igor.commun.explorer.DetailTransports) {
        arreteDepart()
        option = o
        guide = null
        gu.trace.value = null
        debutTrajet = horloge()
        dits.clear()
        gu.actif.value = true
        gu.nomDestination.value = d.nom
        gu.depart.value = null
        gu.bandeau.value = null; gu.distance.value = null
        it_.detail.value = null
        etat.panneaux.fermeTout()
        carte.lignes(Couche.ITINERAIRES_AUTRES, emptyList())
        if (ItineraireTransports.dessinable(tr)) carte.lignes(Couche.ITINERAIRE, emptyList())
        carte.points(Couche.RADARS, emptyList()); carte.points(Couche.STATIONS, emptyList())
        flecheGuidage = false; majRepere()
        transports.demarre(tr, d.nom)
        gu.detailTransports.value = tr
        gu.transports.value = dernier?.let { p -> transports.recoit(p.point, horloge(), p.precision)?.also { (_, a) -> a.forEach(::dis) }?.first }
        etat.carte.suivre()
    }

    /** Une position pendant un trajet en transports : la consigne, les phrases, et la fin 4 s après l'arrivée. */
    private fun enTransports(p: PositionCarte, portee: CoroutineScope) {
        montreTransports(transports.recoit(p.point, horloge(), p.precision) ?: return, portee)
    }

    /** Ce que le suivi en transports montre et dit (une position, ou la minuterie sous terre) ; la fin 4 s après l'arrivée. */
    private fun montreTransports(r: Pair<work.igor.commun.explorer.guidage.EnRouteTransports, List<work.igor.commun.explorer.guidage.Annonce>>, portee: CoroutineScope) {
        val (vu, annonces) = r
        val avant = gu.transports.value
        gu.transports.value = vu
        annonces.forEach(::dis)
        if (vu.arrive && avant?.arrive != true) {
            val s = transports.suivi
            portee.launch { delay(4000); if (transports.suivi === s) arrete() }
        }
    }

    /** Écrits par la boucle (qui a une portée de coroutines), pas depuis pars(). */
    private var aEcrire: String? = null
    /** Une destination de guidage a été écrite côté site (car_set) : à effacer à la fin. */
    private var destinationEcrite = false
    private var aChercher = false

    /** La part du téléphone du trajet guidé en cours (carnet des trajets) ; null : pas en voiture. */
    private var partTelephone: work.igor.commun.voiture.PartGuidee? = null
    private var arriveeVue = false
    /** Ce qui a été parcouru depuis le départ du guidage (m), pour l'arrivée. */
    private var parcouruM = 0.0
    /** Le suivi des trajets du téléphone tient ce trajet guidé. */
    private var suiviTenu = false

    /** La part du trajet guidé part au carnet (par l'application), une seule fois. */
    private fun finitPart(arrive: Boolean) {
        if (suiviTenu) { suiviTenu = false; runCatching { SourceGuidage.suivi?.fini(arrive) } }
        val p = partTelephone ?: return
        partTelephone = null
        p.termine(horloge(), arrive)?.let { part -> runCatching { SourceGuidage.finDeTrajet?.invoke(part) } }
    }

    private fun arrete(silencieux: Boolean = false) {
        finitPart(arriveeVue)
        // Arrivé, ou arrêté par la personne : le trajet est fini, l'itinéraire ne reviendra pas (croquis 154).
        if (!silencieux) oublieItineraire()
        gu.confirmeArret.value = false
        if (guide == null && !gu.actif.value) { videChoix(); return }
        // La destination de la voiture n'est effacée côté site que si un guidage l'y avait écrite.
        val effaceDestination = !silencieux && destinationEcrite
        if (!silencieux) {
            // Un mode imposé (à pied vers la voiture) ne valait que pour ce trajet ; le détail d'une option se referme.
            it_.mode.value = it_.prefere.value; it_.detail.value = null
        }
        guide = null; option = null; options = emptyList(); gu.trace.value = null
        transports.arrete(); gu.transports.value = null; gu.detailTransports.value = null
        estime.oublie()
        gu.actif.value = false
        alertes.oublie(); dessineAlertes(emptyList())
        jonctions.oublie(); gu.jonction.value = null; etat.carte.poseZoomJonction(null)
        gu.bandeau.value = null; gu.distance.value = null; gu.restant.value = null; gu.radar.value = null; gu.reperes.value = emptyList(); gu.rue.value = ""; gu.manoeuvre.value = null
        gu.vignettes.trajet.value = null; gu.vignettes.ferme(); trajetA = Long.MIN_VALUE / 2
        gu.limitation.value = null; gu.vitesseKmh.value = null; gu.parkings.value = emptyList(); gu.pause.value = null
        if (!silencieux) it_.destination.value = null
        videChoix()
        flecheGuidage = false; majRepere()
        carte.zoomSuivi(null)
        if (effaceDestination) { aEcrire = ""; destinationEcrite = false }
    }

    private fun videChoix() {
        it_.choix.value = emptyList(); options = emptyList()
        if (!transports.actif) transports.efface()
        carte.lignes(Couche.ITINERAIRE, emptyList()); carte.lignes(Couche.ITINERAIRES_AUTRES, emptyList())
        routeDessinee = null; avancee = null
        // Les radars seulement : la couche des incidents est à MoteurChercher.
        carte.points(Couche.RADARS, emptyList()); carte.points(Couche.STATIONS, emptyList())
        stationsTrajet = emptyList(); stationsVues = null; radarsVus = null; radarsPlaces = null
        dessineDestination()
    }

    // --- le guidage, à chaque position (navTick) ---
    private fun recoit(p: PositionCarte, portee: CoroutineScope, estimee: Boolean = false) {
        // En pause hors de la voiture : rien n'avance, rien n'est dit.
        if (horsVoiture.enPause) return
        // Le guidage reprend : recalculé d'où l'on est, au premier vrai relevé.
        if (repriseAuProchain && !estimee && guide != null) {
            repriseAuProchain = false
            val nom = guide?.destination?.nom?.takeIf { it.isNotBlank() && it != "destination" }
            dis(Annonce("Je reprends le guidage" + (nom?.let { " vers $it" } ?: "") + ".", SorteAnnonce.ALERTE))
            recalcule(portee, p.point, quiet = true)
        }
        // Dans le tunnel, une position grossière (le réseau) ne ramène pas la flèche en arrière : seul le GPS met fin à l'estime.
        if (!estimee && (p.precision ?: 0.0) > PRECISION_TUNNEL_M && estime.actif(horloge())) return
        val avant = dernier
        dernier = p
        vitesse = p.vitesse ?: avant?.let { a ->
            val dt = (p.instant - a.instant) / 1000.0
            if (dt in 0.3..10.0) Geodesie.distance(a.point, p.point) / dt else null
        } ?: if (avant != null && p.instant - avant.instant > 10_000) 0.0 else vitesse
        // En voiture (guidage, ou trajet en voiture suivi) : la position calée sur la route (conception GPS, § 3).
        val enVoiture = (guide != null && option?.route?.mode == "car") || (guide == null && etat.mode.value == ModeExplorer.TRAJET)
        val cale = if (estimee) null else caleur.cale(p, vitesse, guide?.parcours?.trace, Geodesie.confiance(p.precision, 25.0, 120.0, 45.0), enVoiture, portee, vitesseReelle())
        // En voiture, le Caleur donne toujours la position gardée au repère ; à pied, l'estime laisse la place à la brute.
        if (cale != null && estimeeMontree) { if (!cale.cale && !enVoiture) carte.positionCalee(null); estimeeMontree = false }
        // Un relevé impossible pour une voiture (GardeVoiture) : la flèche ne le suit pas (Caleur), le tracé pâli non plus.
        val jete = cale?.sorte == SorteGarde.JETEE
        // Le tracé du carnet : les vrais relevés seulement, pas ceux que la garde de la voiture a jetés.
        if (!estimee && !jete) partTelephone?.position(p.point, p.instant)
        if (transports.actif) { if (!estimee) enTransports(p, portee); return }
        val g = guide ?: return
        if (!jete && avant != null && vitesse > 0.4) parcouruM += Geodesie.distance(avant.point, p.point)
        val maintenant = horloge()
        // Arrêtée, le guidage (et le tracé pâli sous la flèche) part de la position tenue, pas du bruit du GPS.
        val ou = if (cale?.sorte == SorteGarde.TENUE) Releve(cale.point, cale.cap ?: p.cap, vitesse, p.precision, maintenant)
        else Releve(p.point, p.cap, vitesse, p.precision, maintenant)
        val tour = g.avance(ou, routeCalee = cale?.route)
        if (!estimee) estime.gps(tour.place?.a?.takeIf { tour.surLaRoute && option?.route?.mode == "car" }, vitesse, p.instant)
        val a = tour.place?.a ?: 0.0
        gu.vitesseKmh.value = Math.round(vitesse * 3.6).toInt()
        if (tour.bandeau != null && (maintenant >= bandeauGardeJusqua || Evenement.RECALCUL in tour.evenements)) gu.bandeau.value = tour.bandeau
        // Le décompte au mètre du bandeau : la distance exacte de la manœuvre qu'il montre, et la vitesse.
        gu.distance.value = tour.bandeau?.takeIf { it.distance.isNotEmpty() && it.cle.isNotEmpty() }?.let { b -> tour.metresBandeau?.let { DistanceVive(b.cle, it, vitesse) } }
        tour.restant?.let { gu.restant.value = it }
        gu.rue.value = tour.rue
        gu.manoeuvre.value = tour.manoeuvre
        // Les jonctions (croquis 86 et 88) : une seule fenêtre, pour la trame de l'autoradio et le zoom de la carte.
        val j = jonctions.avance(g.parcours, a, vitesse, tour.place != null && tour.surLaRoute && option?.route?.mode == "car",
            g.parcours.voies(a, vitesse)?.let(ConversionGuidage::codeVoies), p.point, etat.carte.reglages.value.zoomCarrefour, etat.carte.jonctionRefusee, maintenant)
        gu.jonction.value = j.jonction
        etat.carte.poseZoomJonction(j.zoom)
        // « Se garer près de l'arrivée » se replie pendant le zoom (EcranGuidage) : il revient ensuite, 30 s au moins.
        if (j.zoom != null && gu.parkings.value.isNotEmpty()) parkingsJusqua = max(parkingsJusqua, maintenant + PARKINGS_APRES_JONCTION_MS)
        // Sans vitesse réelle, l'estime peut être en avance : ses annonces se taisent (le vrai virage les dira).
        if (!estimee || vitesseReelle() != null) tour.annonces.forEach(::dis)
        tour.messages.lastOrNull()?.let { montre(it, 6000) }
        // La limitation : celle de la route, sinon celle de TomTom (car_limit), bornée.
        val voiture = option?.route?.mode == "car"
        if (voiture) {
            if (tour.limiteRoute == null && geo != null && !limiteEnCours && limiteur.doitDemander(maintenant, p.point, vitesse)) {
                limiteEnCours = true
                portee.launch {
                    val v = runCatching { LectureGuidage.limite(geo.appel("car_limit", buildJsonObject {
                        put("latitude", p.point.lat); put("longitude", p.point.lon); p.cap?.let { put("heading", ((it % 360) + 360) % 360) }
                    })) }.getOrNull()
                    limiteur.recois(v, p.point)
                    limiteEnCours = false
                }
            }
            val lim = limiteur.limitation(tour.limiteRoute, tour.surLaRoute, p.point, vitesse)
            gu.limitation.value = lim
            // Les radars : ceux du trajet (route_along) et les officiels autour (car_cameras, tous les 6 km).
            val radars = (long?.radars.orEmpty() + radarsOfficiels).distinctBy { "%.4f,%.4f".format(it.position.lat, it.position.lon) }
            val alerte = Radars.devant(g.parcours, a, radars, vitesse, limitesRadars)
            if (geo != null) limitesRadars.aDemander(g.parcours, a, radars, maintenant)?.let { (ou, cap) ->
                val l = limitesRadars
                portee.launch {
                    runCatching { geo.appel("car_limit", buildJsonObject {
                        put("latitude", ou.lat); put("longitude", ou.lon); put("heading", ((cap % 360) + 360) % 360)
                    }) }.getOrNull()?.takeIf(LectureGuidage::limiteRepondue)?.let { l.recois(LectureGuidage.limite(it), ou) }
                }
            }
            gu.radar.value = alerte
            alertes.suis(g.parcours, a, portee, publication.ecoute && publication.proposeDetour) { boite -> detour(p.point, boite) }
            if (!estimee) alertes.aDire(a, vitesse)?.let { dis(Annonce(it, SorteAnnonce.ALERTE)) }
            dessineAlertes(alertes.points(g.parcours, a))
            if (alerte != null && radarDit != alerte.radar.id) { radarDit = alerte.radar.id; dis(Annonce(alerte.voix, SorteAnnonce.ALERTE)) }
            // La voix coupée : un bip en excès de vitesse. Quand l'autoradio parle, c'est lui qui sonne (PiloteRoute), selon son réglage.
            if (!publication.parleAilleurs && bipRadar.avance(alerte?.distance, alerte?.limite, alerte?.radar?.sansVitesse == true, vitesse * 3.6, etat.voix.mode.value, maintenant)) parleur.bip()
            if (geo != null && (radarsCentre == null || Geodesie.distance(radarsCentre!!, p.point) > 6000) && maintenant - radarsDemandes > 10_000) {
                radarsDemandes = maintenant
                portee.launch {
                    val r = runCatching { geo.appel("car_cameras", buildJsonObject { put("latitude", p.point.lat); put("longitude", p.point.lon); put("radius_km", 15) }) }.getOrNull()
                    if (r != null) { radarsOfficiels = LectureGuidage.radars(r); radarsCentre = p.point }
                }
            }
        }
        // Zoom selon la vitesse (par paliers, plus près avant un virage) et le trajet pâli derrière la voiture : à chaque
        // position, la carte rogne le bleu jusqu'à la flèche (Carte.avance), puis le suit image par image ; hors de
        // l'itinéraire, il reste où il était. Les radars et les stations, eux, au plus chaque seconde et tous les 15 m.
        zoomPourVitesse(tour.bandeau?.distance?.let { g.parcours.prochain(a)?.a?.minus(a) })
        if (tour.surLaRoute && !jete) tour.place?.a?.let(::avance)
        if (maintenant - dessineA > 1000 && kotlin.math.abs(a - dessineDe) > 15) dessineGuidage(a)
        if (maintenant - reperesA > 5000) { reperesA = maintenant; gu.reperes.value = g.reperes(a, long?.radars.orEmpty() + radarsOfficiels, long?.stations.orEmpty()) }
        if (maintenant - trajetA > 2000) { trajetA = maintenant; gu.vignettes.trajet.value = publication.source()?.let { VignettesTrajet.Trajet(ConversionGuidage.trameTrajet(it), maintenant) } }
        // Une position estimée ne décide rien : ni recalcul, ni étape, ni arrivée (seul le vrai GPS les dit).
        for (e in tour.evenements) if (!estimee || e == Evenement.PAUSE || e == Evenement.PARKINGS) when (e) {
            Evenement.RECALCUL -> { bandeauGardeJusqua = maintenant + 10_000; recalcule(portee, p.point, quiet = false) }
            Evenement.RAFRAICHIR -> recalcule(portee, p.point, quiet = true, discret = true)
            Evenement.ETAPE_ATTEINTE -> {
                it_.destination.value = it_.destination.value?.let { d -> d.copy(etapes = d.etapes.drop(1)) }
                aEcrire = it_.destination.value?.let { d -> DestinationTexte.ecris(d.copy(eviter = option?.evite.orEmpty().filter { it in setOf("motorways", "tollRoads", "ferries") })) }
                recalcule(portee, p.point, quiet = true)
            }
            Evenement.ARRIVEE -> { arriveeVue = true; gu.arrivee.value = ArriveeVue(g.destination.nom, g.destination.position, parcouruM); if (suiviTenu) runCatching { SourceGuidage.suivi?.arrivee() }; portee.launch { delay(4000); if (guide === g) arrete() } }
            Evenement.PARKINGS -> portee.launch { parkings(g.destination) }
            Evenement.PAUSE -> {
                gu.pause.value = "Vous roulez depuis près de 2 heures · une pause ?"
                dis(Annonce("Vous roulez depuis près de deux heures. Pensez à faire une pause.", SorteAnnonce.ALERTE))
            }
        }
    }

    /**
     * Le GPS se tait depuis 3 s alors que la voiture était sur l'itinéraire (un tunnel) : chaque seconde, la flèche avance
     * sur l'itinéraire à la vitesse réelle (OBD) ou, faute de mieux, à la dernière vitesse du GPS, et le guidage suit.
     */
    private fun estimeSansGps(portee: CoroutineScope) {
        val g = guide ?: return
        if (option?.route?.mode != "car") return
        val maintenant = horloge()
        val reelle = vitesseReelle()
        val a = estime.pas(maintenant, reelle, g.parcours.total) ?: return
        val e = EstimeTunnel.sur(g.parcours, a)
        val p = PositionCarte(e.point, e.cap, reelle ?: vitesse, PRECISION_ESTIMEE_M, maintenant, e.ligne)
        carte.positionCalee(p)
        caleur.estimee(p)
        estimeeMontree = true
        recoit(p, portee, estimee = true)
    }

    /** Une route d'ici qui évite aussi [boite] : ce que « Contourner » ferait ; rien ne change encore. */
    private suspend fun detour(de: PointGeo, boite: List<Double>): Itineraire? {
        val g = geo ?: return null; val o = option ?: return null; val d = it_.destination.value ?: return null
        return demande(g, d, de, ModeTrajet.VOITURE, o.evite, o.plusCourt, 0, (alertes.boites() + listOf(boite)).takeLast(10), peages = false)
            .json?.let { Lecture.itineraires(it) }?.takeIf { it.ok }?.routes?.firstOrNull()
    }

    /** Les pastilles de la route, redessinées seulement si elles changent. */
    private fun dessineAlertes(l: List<PointCarte>) {
        if (l == alertesVues) return
        alertesVues = l
        gu.alertesVues = if (l.isEmpty()) emptyList() else alertes.positions()
        carte.points(Couche.ALERTES_TRAJET, l)
    }

    /**
     * Un nouvel itinéraire d'ici, avec ce que le trajet évitait (routeTo) ; [quiet] : sans changer le bandeau ;
     * [discret] : le rafraîchissement de toutes les 3 min, qui laisse à la personne un détour proposé à l'autoradio.
     */
    private fun recalcule(portee: CoroutineScope, de: PointGeo, quiet: Boolean, nouvelle: Destination? = null, discret: Boolean = false) {
        val g = geo ?: return
        val o = option ?: return
        val d = nouvelle ?: it_.destination.value ?: return
        if (recalcul && nouvelle == null) return
        recalcul = true
        // Un choix de la personne passe devant le calcul déjà parti : la réponse de celui-ci ne comptera plus.
        val numero = ++numeroRecalcul
        guide?.calculeA = horloge()
        portee.launch {
            try {
                val mode = ModeTrajet.entries.firstOrNull { it.cle == o.route.mode } ?: ModeTrajet.VOITURE
                fun lis(r: ReponseRoute) = r.json?.let { Lecture.itineraires(it) }?.takeIf { it.ok }?.routes?.firstOrNull()
                if (nouvelle != null && Geodesie.distance(nouvelle.position, guide?.destination?.position ?: nouvelle.position) > 1) alertes.nouvelleArrivee()
                val boites = alertes.boites()
                val reponse = demande(g, d, de, mode, o.evite, o.plusCourt, 0, boites)
                if (numero != numeroRecalcul) return@launch
                var lue = lis(reponse)
                // Aucune route ne contourne tout (refus, ou un autre service qui les ignore) : le guidage passe avant. Une
                // coupure du réseau, elle, garde le choix : le calcul suivant l'appliquera.
                if (boites.isNotEmpty() && reponse.json != null && (lue == null || AlertesRoute.traverse(lue.trace, boites))) { alertes.sansBoites(); lue = lis(demande(g, d, de, mode, o.evite, o.plusCourt, 0)) }
                if (numero != numeroRecalcul) return@launch
                // Sans le site (ou sans réponse) : le guidage continue sur l'ancien tracé ; une ligne courte le dit.
                val route = lue ?: return@launch run { if (!quiet) montre("Itinéraire non recalculé : pas de réponse", 4000) }
                val ancien = guide ?: return@launch
                // Une étape atteinte pendant la demande : ce tracé y ramènerait. Redemandé avec ce qui reste.
                if (nouvelle == null && it_.destination.value.let { it != null && it.position == d.position && it.etapes != d.etapes }) {
                    recalcul = false
                    recalcule(portee, etat.carte.position.value?.point ?: de, quiet)
                    return@launch
                }
                if (discret && alertes.retient(route, ancien.derniere?.a ?: 0.0)) return@launch
                option = o.copy(route = route)
                if (nouvelle != null) aEcrire = DestinationTexte.ecris(d.copy(eviter = o.evite.filter { it in setOf("motorways", "tollRoads", "ferries") }))
                estime.oublie()
                guide = Guide(Parcours(route), d, debutTrajet, route.mode == "car", dits).also {
                    it.calculeA = horloge(); it.pauseDite = ancien.pauseDite; it.parkingsDemandes = ancien.parkingsDemandes
                }
                gu.trace.value = route.trace.takeIf { route.mode == "car" }
                long = null
                // Les anciennes zones de météo étaient mesurées le long de l'ancien tracé : vidées, relues pour celui-ci.
                meteo = null; relecture.nouveauParcours()
                aChercher = true
                dessineGuidage(0.0, force = true)
                if (!quiet) montre("Nouvel itinéraire", 4000)
            } finally { if (numero == numeroRecalcul) recalcul = false }
        }
    }

    private fun dessineGuidage(a: Double, force: Boolean = false) {
        val g = guide ?: return
        dessineA = horloge(); dessineDe = a
        val p = g.parcours
        if (force || routeDessinee !== p) {
            // Le même parcours redessiné (ce qui le longe est arrivé) : rogné où il l'était ; un nouveau : depuis [a].
            val garde = avancee.takeIf { routeDessinee === p }
            dessineRoute(p)
            avance(garde ?: a)
        }
        if (force) dessineDestination()
        dessineRadars(p, a)
        dessineStations(p, a)
    }

    /**
     * La route entière, une fois par itinéraire (défaut du 11 décembre 2026 : redécoupée chaque seconde et tous les
     * 15 m, le bleu restait derrière la flèche et s'effaçait par blocs). Dessous, le tracé pâli (liveCut « pâle » : la
     * couleur de la route, éteinte) ; dessus, le bleu fluide, ambre ralenti, rouge en bouchon, en dégradé (DegradeTrafic)
     * sur la ligne entière. Le bleu est ensuite rogné jusqu'à la flèche ([avance]) : le pâle apparaît derrière elle.
     */
    private fun dessineRoute(p: Parcours) {
        routeDessinee = p; avancee = null
        val etape = etapeSur(p, guide?.destination)
        val (suite, ligne) = tracePar(p.itineraire, etape, "route")
        carte.lignes(Couche.ITINERAIRES_AUTRES, listOf(LigneCarte("parcouru", p.trace, BLEU_PALI, 6f, echelle = true)) + suite)
        carte.lignes(Couche.ITINERAIRE, listOf(ligne))
    }

    /** Où la prochaine étape de [d] tombe le long de [p] ; null : aucune étape. */
    private fun etapeSur(p: Parcours, d: Destination?): Double? =
        d?.etapes?.takeIf { it.isNotEmpty() }?.let { l -> p.etapesALong(l.map { it.position }).first() }

    /**
     * Le tracé, et ce qui se dessine dessous : quand la suite reprend la route de l'étape ([TraceSuperpose]), le chemin
     * vers l'étape seul en haut (violet), la suite en turquoise dessous, avec ses ralentis ; sinon la ligne entière, et rien dessous.
     */
    private fun tracePar(r: Itineraire, etapeM: Double?, id: String): Pair<List<LigneCarte>, LigneCarte> {
        val c = etapeM?.let { TraceSuperpose.coupe(r, it) } ?: return emptyList<LigneCarte>() to ligneTrajet(id, r, etapeM)
        val t = teintes()
        val s = c.suite
        val suite = listOf(LigneCarte("$id-suite", s.trace, t.arrivee, 7f, halo = true, echelle = true, couleurHalo = t.lueur)) +
            s.bouchons.filter { it.niveau > 0 && it.fin > it.debut }.mapIndexed { k, b ->
                LigneCarte("$id-suite-trafic$k", s.trace.subList(b.debut, (b.fin + 1).coerceAtMost(s.trace.size)), if (b.niveau >= 2) PaletteExplorer.ROUGE else PaletteExplorer.AMBRE, 7f, echelle = true)
            }
        // Vers l'étape de bout en bout : tout violet.
        return suite to ligneTrajet(id, c.versEtape, Geodesie.cumuls(c.versEtape.trace).last())
    }

    /**
     * Le tracé dans les couleurs du trajet (croquis 116) : violet jusqu'à la prochaine étape ([etapeM] le long de
     * l'itinéraire), turquoise ensuite, les ralentis et bouchons par-dessus ; en halo, et aussi large que la route selon
     * le zoom (12 décembre).
     */
    private fun ligneTrajet(id: String, r: Itineraire, etapeM: Double?): LigneCarte {
        val t = teintes()
        return LigneCarte(id, r.trace, if (etapeM != null) t.etape else t.arrivee, 7f, halo = true, degrade = CouleursTrajet.ligne(r, etapeM, t), echelle = true,
            couleurHalo = if (etapeM != null) t.etape else t.lueur, degradeHalo = CouleursTrajet.ligne(r, etapeM, t, halo = true))
    }

    /** Les teintes du tracé et des drapeaux : selon la lumière de la carte (croquis 120), pâles sur les photos satellite. */
    private fun teintes(): CouleursTrajet.Teintes = CouleursTrajet.Teintes.de(etat.carte.lumiere.value, etat.carte.reglages.value.satellite)

    /** La lumière de la carte (ou la vue satellite) a changé : le tracé et les drapeaux reprennent leurs teintes. */
    private fun reteinte() {
        if (transports.actif) transports.redessine()
        else if (gu.actif.value) dessineGuidage(dessineDe, force = true) else if (options.isNotEmpty()) dessineChoix() else dessineDestination()
    }

    /** Le bleu rogné jusqu'à [a] mètres le long du parcours (la flèche) : une seule propriété de la carte, rien n'est redessiné. */
    private fun avance(a: Double) {
        if (routeDessinee == null || avancee == a) return
        avancee = a
        carte.avance(Couche.ITINERAIRE, a)
    }

    /**
     * Tous les radars du parcours (route_along, et ceux d'autour qui sont dessus), redessinés avec la position : les
     * officiels qui arrivent en route y entrent, et le plus proche devant reste par-dessus. Rien n'est renvoyé s'il n'a pas changé.
     */
    private fun dessineRadars(p: Parcours, a: Double) {
        val sources = listOf(p, long, radarsOfficiels)
        val gardees = radarsPlaces?.takeIf { (k, _) -> k.size == sources.size && k.indices.all { k[it] === sources[it] } }?.second
        val places = gardees ?: RadarsCarte.places(p, long?.radars.orEmpty(), radarsOfficiels).also { radarsPlaces = sources to it }
        val vus = RadarsCarte.points(places, a)
        if (vus == radarsVus) return
        radarsVus = vus
        carte.points(Couche.RADARS, vus)
    }

    /**
     * La couche STATIONS pendant le guidage, d'une seule source : les stations le long du trajet (route_along), les deux
     * moins chères encore devant, redessinées avec la position. Un nouvel itinéraire attend sa réponse : les dernières restent.
     */
    private fun dessineStations(p: Parcours, a: Double) {
        long?.stations?.let { stationsTrajet = it }
        val devant = stationsTrajet.filter { s -> p.aLongDe(s.position, STATION_PRES_M, a - STATION_PASSEE_M)?.let { it >= a - STATION_PASSEE_M } ?: true }
        val vues = devant.sortedBy { it.gazole }.take(2).mapIndexed { k, s -> PointCarte("gazole$k", s.position, PaletteExplorer.VERT, "gas-station", etiquette = Choix.euros(s.gazole), forme = work.igor.commun.explorer.Famille.VOITURE) }
        if (vues == stationsVues) return
        stationsVues = vues
        carte.points(Couche.STATIONS, vues)
    }

    /** Par paliers (30, 55, 85, 115 km/h, 4 km/h d'hystérésis), plus près à 20 s d'un virage (le site, tick()). */
    private fun zoomPourVitesse(prochainVirage: Double?) {
        val kmh = vitesse * 3.6
        val bords = doubleArrayOf(30.0, 55.0, 85.0, 115.0)
        while (etage < 4 && kmh > bords[etage] + 4) etage++
        while (etage > 0 && kmh < bords[etage - 1] - 4) etage--
        var z = 16 + doubleArrayOf(0.3, 0.0, -0.8, -1.6, -2.3)[etage]
        val pres = max(250.0, min(1000.0, vitesse * 20))
        if (prochainVirage != null && prochainVirage < pres) z = max(z, min(16.6, z + 1.4))
        val avant = zoom
        if (avant == null || kotlin.math.abs(avant - z) >= 0.25) { zoom = z; carte.zoomSuivi(z) }
    }

    private suspend fun parkings(d: Destination) {
        val g = geo ?: return
        val r = runCatching { g.appel("here_parking", buildJsonObject { put("latitude", d.position.lat); put("longitude", d.position.lon); put("limit", 5) }) }.getOrNull()
        val l = r?.let(LectureGuidage::parkings).orEmpty().map { it to Geodesie.distance(d.position, it.position) }.filter { it.second < 900 }.sortedBy { it.second }.take(3)
        if (l.isEmpty() || guide?.destination != d) return
        gu.parkings.value = l
        parkingsJusqua = horloge() + 90_000
    }

    /** Un parking touché : on y va à la place, l'arrivée reste à quelques minutes à pied. */
    private fun versLeParking(i: Int) {
        val (pk, dist) = gu.parkings.value.getOrNull(i) ?: return
        val d = it_.destination.value ?: return
        gu.parkings.value = emptyList()
        montre("Direction le parking · ${d.nom} à ${work.igor.commun.explorer.guidage.Manoeuvres.metres(dist)} à pied", 5000)
        it_.allerVers(pk.position, pk.nom)
    }

    // --- chaque seconde : la reprise du suivi, les mots et barres qui s'effacent, ce qui attend d'être écrit ---
    private suspend fun chaqueSeconde() = coroutineScope {
        val t = horloge()
        val enAuto = gu.actif.value && guide != null && option?.route?.mode == "car"
        when (horsVoiture.tic(t, enAuto, runCatching(enVoiture).getOrDefault(false), dernier?.vitesse ?: vitesse)) {
            HorsVoiture.Suite.PAUSE -> { gu.horsVoiture.value = true; montre("Guidage en pause · il reprendra dans la voiture", 10_000) }
            HorsVoiture.Suite.REPRISE -> { gu.horsVoiture.value = false; repriseAuProchain = true; runCatching(ouvreCarte) }
            HorsVoiture.Suite.ABANDON -> { gu.horsVoiture.value = false; oublieItineraire(); arrete(silencieux = true) }
            HorsVoiture.Suite.RIEN -> if (!enAuto && gu.horsVoiture.value) gu.horsVoiture.value = false
        }
        gardeItineraire(t, enAuto)
        // En guidage, la carte revient derrière la voiture 8 s après le dernier geste ; hors guidage, jamais (bouton de position).
        if (gu.actif.value && !etat.carte.suivi.value && (doigtA ?: t) + REPRISE_MS <= t) { if (transports.actif) etat.carte.suivre() else etat.carte.vueGuidage() }
        // Sous terre, sans bon relevé depuis un moment : le trajet en transports avance d'après les horaires.
        if (transports.actif) transports.tic(t)?.let { montreTransports(it, this) }
        if (gu.message.value != null && t >= messageJusqua) gu.message.value = null
        if (gu.parkings.value.isNotEmpty() && t >= parkingsJusqua) gu.parkings.value = emptyList()
        val g = geo
        aEcrire?.let { v ->
            aEcrire = null
            if (g != null) launch { runCatching { g.appel("car_set", buildJsonObject { put("what", "destination"); put("value", v) }) } }
        }
        if (aChercher && g != null) {
            aChercher = false
            val gd = guide ?: return@coroutineScope
            val route = gd.parcours.itineraire
            launch {
                if (long == null) long(g, route)?.let { l -> if (guide === gd) { long = l; dessineGuidage(gd.derniere?.a ?: 0.0, force = true) } }
            }
        }
        // La météo du trajet, relevée serrée et relue en route (croquis 79).
        val gm = guide
        if (g != null && gm != null && relecture.doitLire(t, gm.derniere?.a ?: 0.0)) launch {
            val m = meteoDe(g, gm.parcours, gm.derniere?.a ?: 0.0, MeteoDuTrajet.MAX_POINTS, serre = true)
            if (m == null) relecture.echec() else if (guide === gm) { meteo = m; gm.meteo = m }
        }
    }

    /**
     * Croquis 154 : en guidage en voiture, l'itinéraire (destination, étapes) est gardé, réécrit à chaque changement et
     * toutes les 5 min ; sans guidage, de retour dans la voiture, il revient (une fois par montée), recalculé d'ici.
     */
    private fun gardeItineraire(t: Long, enAuto: Boolean) {
        if (!principal) return
        if (enAuto) {
            val d = it_.destination.value ?: return
            if (d != gardee || t - gardeeA >= GARDE_REECRIT_MS || t < gardeeA) { gardee = d; gardeeA = t; memoire.ecris(ItineraireGarde.CLE, ItineraireGarde.ecris(d, t)) }
            return
        }
        if (!runCatching(enVoiture).getOrDefault(false)) { repriseTentee = false; return }
        if (repriseTentee || gu.actif.value || guide != null || transports.actif || it_.destination.value != null || it_.enCours.value) return
        repriseTentee = true
        val d = ItineraireGarde.lis(memoire.lis(ItineraireGarde.CLE), t) ?: return
        montre("Itinéraire repris vers ${d.nom}", 8000)
        it_.reprends(d)
        runCatching(ouvreCarte)
    }

    private fun oublieItineraire() { if (!principal) return; gardee = null; gardeeA = 0L; memoire.ecris(ItineraireGarde.CLE, "") }

    private fun montre(texte: String, ms: Long) { gu.message.value = texte; messageJusqua = horloge() + ms }

    /** Tant qu'un autoradio écoute, c'est lui qui parle (la phrase part dans la trame) ; sinon le téléphone. */
    private fun dis(a: Annonce) { if (!publication.dis(a)) disIci(a) }

    private fun disIci(a: Annonce) { if (etat.voix.mode.value.dit(a.sorte)) parleur.dis(a.texte) }

    // --- partir à l'heure, la voiture garée ---
    private suspend fun regardeLeDepart() {
        val lis = prochainDepart ?: return
        val d = runCatching { lis() }.getOrNull()
        val t = horloge()
        gu.depart.value = d?.takeIf { it.visible(t) && gu.departFerme.value != it.partirA && it_.destination.value == null }
    }

    /** « Y aller » de la pastille : à pied si le rendez-vous le dit. */
    private fun yAller() {
        val d = gu.depart.value ?: return
        gu.depart.value = null
        if (d.aPied) it_.mode.value = ModeTrajet.A_PIED
        it_.allerVers(d.destination, d.nom)
    }

    private suspend fun regardeLaVoiture() {
        val g = geo ?: return
        val v = runCatching { Lecture.voitureGaree(g.get("car/parked")) }.getOrNull()
        val moi = etat.carte.position.value?.point
        val montre = v?.takeIf { !it.roule && (moi == null || Geodesie.distance(moi, it.position) > 60) }
        gu.voitureGaree.value = montre
        carte.points(Couche.VOITURE, listOfNotNull(montre?.let { PointCarte("voiture", it.position, PaletteExplorer.BLEU, "car", "Voiture", grand = true) }))
    }

    private fun versLaVoiture() {
        val v = gu.voitureGaree.value ?: return
        it_.mode.value = ModeTrajet.A_PIED
        it_.allerVers(v.position, "Votre voiture")
    }

    /** Un appel d'igor-geo : sa réponse, ou son échec gardé pour le dire (jamais l'annulation). */
    private suspend fun <T> essaie(f: suspend () -> T): Result<T> =
        try { Result.success(f()) } catch (x: CancellationException) { throw x } catch (x: Exception) { Result.failure(x) }

    // --- les stations-service ---
    private suspend fun chercheStations() = coroutineScope {
        val g = geo ?: run { st.note.value = "La carte n'est pas reliée au site d'Igor."; return@coroutineScope }
        st.enCours.value = true
        if (st.lignes.value.isEmpty()) st.note.value = "Recherche des stations…"
        val ici = ici() ?: run { st.enCours.value = false; st.note.value = "Position inconnue."; return@coroutineScope }
        if (gu.actif.value) st.tri.value = TriStations.TRAJET else if (st.tri.value == TriStations.TRAJET) st.tri.value = TriStations.PROCHES
        // Chaque appel garde sa réponse ou la raison de son échec (RaisonGeo) : rien n'est avalé.
        val proches = async { essaie { g.appel("car_nearby", buildJsonObject { put("kind", "fuel"); put("count", 15); put("latitude", ici.lat); put("longitude", ici.lon) }) } }
        val prix = async { essaie { g.appel("car_fuel", buildJsonObject { put("latitude", ici.lat); put("longitude", ici.lon); put("radius_km", 15) }) } }
        val ep = proches.await(); val ef = prix.await()
        val rp = ep.getOrNull(); val rf = ef.getOrNull()
        val lp = rp?.let(LectureGuidage::stationsProches)
        val lf = rf?.let(LectureGuidage::stationsPrix)
        var liste = Stations.liste(lp, lf, ici, ::surLeTrajet)
        // La raison à dire si la liste reste vide : le mot d'igor-geo (ou la clé absente), sinon l'échec de l'appel.
        var erreur = rp?.let { RaisonGeo.reponse("car_nearby", it) } ?: rf?.let { RaisonGeo.reponse("car_fuel", it) }
            ?: (ep.exceptionOrNull() ?: ef.exceptionOrNull())?.let(RaisonGeo::de)
        if (liste.isEmpty()) {
            val et = essaie { g.appel("car_pois", buildJsonObject { put("latitude", ici.lat); put("longitude", ici.lon); put("radius_km", 5); put("kinds", "fuel") }) }
            liste = et.getOrNull()?.let(LectureGuidage::stationsTomTom).orEmpty().sortedBy { Geodesie.distance(ici, it.position) }
            if (liste.isNotEmpty()) erreur = null
        }
        st.enCours.value = false
        if (liste.isEmpty()) {
            stationsRecues = null; st.lignes.value = emptyList()
            st.note.value = erreur?.let { if (rp == null && rf == null) "Stations indisponibles : $it" else it } ?: "Aucune station trouvée autour."
            // Pendant le guidage, la carte garde les stations du trajet (une seule source).
            if (!gu.actif.value) carte.points(Couche.STATIONS, emptyList())
            return@coroutineScope
        }
        stationsRecues = Triple(liste, lf, ici)
        relignes()
        st.note.value = if (lf != null) "prix du ministère · ${liste.size} stations" else "prix indisponibles pour l'instant"
    }

    private fun relignes() {
        val (liste, prix, ici) = stationsRecues ?: return
        val l = Stations.lignes(liste, prix, ici, st.carburant.value, st.tri.value, ::surLeTrajet)
        st.lignes.value = l
        // Pendant le guidage, la liste seulement : la carte garde les stations du trajet (une seule source).
        if (!gu.actif.value)
            carte.points(Couche.STATIONS, l.mapIndexed { k, s -> PointCarte("station$k", s.station.position, if (s.moinsChere) PaletteExplorer.VERT else PaletteExplorer.BLEU, "gas-station", etiquette = s.prix?.let { s.prixTexte }, forme = work.igor.commun.explorer.Famille.VOITURE) })
    }

    /** Où une station tombe devant sur le trajet guidé (400 m de part et d'autre), en mètres d'ici, ou null. */
    private fun surLeTrajet(p: PointGeo): Double? {
        val g = guide ?: return null
        val a = g.derniere?.a ?: 0.0
        return g.parcours.aLongDe(p, 400.0, a)?.minus(a)?.takeIf { it > 0 }
    }

    /** Une station touchée : y aller, ou l'ajouter comme étape pendant un guidage. */
    private fun versLaStation(l: work.igor.commun.explorer.guidage.LigneStation) {
        val s = l.station
        etat.panneaux.fermeTout()
        if (gu.actif.value) it_.ajouteEtape(s.position, s.nom) else it_.allerVers(s.position, s.nom)
    }

    private companion object {
        /** Au-delà, un départ choisi a ses prix de carburant à lui ; et l'âge d'un calcul que l'arrivée au départ refait. */
        const val PRIX_AILLEURS_M = 10_000.0
        const val VIEUX_CALCUL_MS = 5 * 60_000L
        const val VOIX = "voix"
        /** Pendant l'estime, une position moins précise que cela (le réseau) est ignorée. */
        const val PRECISION_TUNNEL_M = 60.0
        const val PRECISION_ESTIMEE_M = 10.0
        /** En guidage, la carte revient d'elle-même derrière la voiture ce temps après le dernier geste du doigt. */
        const val REPRISE_MS = 8_000L
        /** « Se garer près de l'arrivée », replié pendant un zoom de jonction, reste encore ce temps après. */
        const val PARKINGS_APRES_JONCTION_MS = 30_000L
        /** Une station du trajet est « dessus » à moins de 1 km de la trace ; passée de plus de 50 m, elle s'efface. */
        const val STATION_PRES_M = 1000.0
        const val STATION_PASSEE_M = 50.0
        const val QUI_PARLE = "voix_qui"
        const val CARBURANT = "carburant"
        const val MODE = "mode"
        const val EVITES = "evites"
        const val GARDE_REECRIT_MS = 5 * 60_000L
        /** Le dernier guidage se propose pendant 30 jours. */
        const val DERNIER_MS = 30L * 24 * 3_600_000
        /** Le tracé parcouru : le turquoise de la route, éteint (croquis 116). */
        const val BLEU_PALI = "#3A7298"
    }
}
