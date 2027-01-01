package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.Orientation

/** Explorer en exploration (la carte libre) ou en trajet (le téléphone sur le socle, croquis 59, image 8). */
enum class ModeExplorer { EXPLORATION, TRAJET }

/** Ce que l'on a touché sur la carte : chaque écran écoute [ExplorerEtat.touches] et prend ce qui le regarde. */
sealed interface Touche {
    data class Point(val couche: Couche, val id: String) : Touche
    data class Carte(val point: PointGeo) : Touche
    /** Un lieu du fond de carte (un point d'intérêt de Mapbox), lu comme un lieu d'Igor. */
    data class Poi(val lieu: Lieu) : Touche
    data class Long(val point: PointGeo) : Touche
    /**
     * Un départ de la carte Igor Sport (croquis 156), lu dans les tuiles ou dans mes séances (`seance-<id>`) : de quoi
     * poser la course choisie sans relire la tuile ; sa fiche vient d'igor-geo.
     */
    /** Une station de ski touchée (croquis 188). */
    data class Station(val id: String) : Touche
    /** Le départ d'une ou de plusieurs pistes (croquis 189). */
    data class DepartPistes(val id: String) : Touche
    data class DepartSport(
        val id: String, val famille: work.igor.commun.explorer.FamilleSport, val nom: String, val km: Double,
        val boucle: Boolean, val point: PointGeo, val balise: String? = null,
    ) : Touche
    /**
     * Un groupe de départs de la carte Igor Sport, touché au [zoom] de la carte ; [expansion] : le zoom où il se sépare,
     * si la carte le connaît (sinon deux crans de plus, TransitionsSport.zoomGroupe).
     */
    data class GroupeSport(val point: PointGeo, val zoom: Double, val expansion: Double? = null) : Touche
}

/**
 * L'état d'Explorer, sans Android : observable (StateFlow), découpé par sujet pour que chaque équipe ait le sien.
 *
 * - [carte], [panneaux], [mode], [touches] : le socle (ce fichier, EtatCarte.kt, EtatPanneaux.kt) ;
 * - [recherche], [lieu], [lieuxIgor], [stations] : chercher, un lieu, les lieux d'Igor ;
 * - [itineraires], [guidage], [voix] : itinéraires et guidage ;
 * - [transports], [sentiers], [souvenirs], [trajets] : transports, sentiers, souvenirs, trajets ;
 * - [trajetEnCours] : le mode trajet (socle).
 *
 * [garde] reçoit les réglages à chaque changement (les préférences de l'appareil, côté Android).
 */
class ExplorerEtat(reglages: ReglagesCarte = ReglagesCarte(), garde: (ReglagesCarte) -> Unit = {}, horloge: () -> Long = System::currentTimeMillis) {
    val carte = EtatCarte(reglages, garde)
    val panneaux = EtatPanneaux()

    val recherche = EtatRecherche()
    val lieu = EtatLieu()
    val lieuxIgor = EtatLieuxIgor()
    val stations = EtatStations()
    /** Croquis 157 : « Sur le trajet », les lieux le long de la route suivie. */
    val surLeTrajet = EtatSurLeTrajet(horloge)
    /** Le reste de chercher : couche des lieux, alertes, maison, autour de moi, lieux gardés (EtatsChercher.kt). */
    val chercher = EtatChercher()
    val itineraires = EtatItineraires().also { i -> i.ici = { carte.position.value?.point } }
    val guidage = EtatGuidage()
    val voix = EtatVoix()
    val transports = EtatTransports()
    val sentiers = EtatSentiers()
    /** La course contre le fantôme sur un sentier ou un tracé (Igor Sport). */
    val course = CourseFantome()
    /** La carte Igor Sport : départs, sommets, course choisie et sa fiche (croquis 148). */
    val sport = EtatIgorSport(horloge)
    val souvenirs = EtatSouvenirs()
    val trajets = EtatTrajets()
    val trajetEnCours = EtatTrajetEnCours()
    private val _mode = MutableStateFlow(ModeExplorer.EXPLORATION)
    val mode: StateFlow<ModeExplorer> = _mode.asStateFlow()

    /**
     * Le téléphone sert d'écran à l'autoradio : relié à la voiture (un trajet s'enregistre, voir EcranDeporte.kt). La carte
     * ne montre alors que la route. Jamais dans Igor Sport.
     */
    val deporte: Flow<Boolean> = combine(trajetEnCours.debut, carte.mode) { t, m -> t != null && m != ModeCarte.SPORT }.distinctUntilChanged()

    /** La batterie baisse ou le téléphone chauffe pendant qu'il sert d'écran (ChargeTelephone) : la carte dessine moins. */
    val sobre = MutableStateFlow(false)

    private val _touches = MutableSharedFlow<Touche>(extraBufferCapacity = 16)
    val touches: SharedFlow<Touche> = _touches

    /** Explorer ou Igor Sport s'ouvre (pas une rotation d'écran) : le relief coupé, la carte au nord sauf en route. */
    fun ouverture() {
        carte.ouverture()
        if (!guidage.actif.value && mode.value != ModeExplorer.TRAJET) carte.orienteVers(Orientation.NORD)
    }

    /** Le socle : en trajet, les panneaux se ferment et la carte suit la route. */
    fun passeEnMode(m: ModeExplorer) {
        _mode.value = m
        if (m == ModeExplorer.TRAJET) {
            panneaux.fermeTout()
            carte.orienteVers(Orientation.ROUTE)
            carte.suivre()
        }
    }

    /**
     * Le Retour d'Android et la flèche de l'écran : défait l'étape en cours. Le choix de l'itinéraire est abandonné
     * (retour à la fiche de la destination s'il y en avait une, sinon la carte libre) ; un panneau ouvert se ferme ;
     * pendant le guidage, « Arrêter le guidage ? » est demandé au lieu de quitter. false : rien à défaire (Android
     * fait son retour : Explorer se ferme).
     */
    fun retour(): Boolean {
        if (guidage.confirmeArret.value) { guidage.continueLeGuidage(); return true }
        if (guidage.vignettes.ouverte() != null) { guidage.vignettes.ferme(); return true }
        val p = panneaux.ouvert.value
        // Le détail d'une option en transports : retour à la liste.
        if (p == Panneau.ITINERAIRES && !guidage.actif.value && itineraires.detail.value != null) { itineraires.detail.value = null; return true }
        // Un bout qui se choisissait, ou le trajet regardé : retour à la liste des itinéraires.
        if (p == Panneau.BOUT) { fermeBout(); return true }
        if (p == Panneau.ITINERAIRES && !guidage.actif.value && itineraires.regarde.value) { itineraires.regarde.value = false; return true }
        if (p == Panneau.ITINERAIRES && !guidage.actif.value) { itineraires.annuler(); panneaux.retour(); return true }
        if (p != null) return panneaux.retour()
        if (carte.mode.value == work.igor.commun.explorer.ModeCarte.SPORT && sport.retour()) return true
        if (guidage.actif.value) { guidage.confirmeArret.value = true; return true }
        return false
    }

    /** « Arrêter » de la question : comme le bouton Arrêter (le moteur, la notification, la trame de fin de l'autoradio). */
    fun arreteLeGuidage() {
        guidage.confirmeArret.value = false
        panneaux.fermeTout()
        itineraires.arreter()
    }

    /** La feuille fermée (glissée, croix) : pendant le choix, le choix est abandonné avec elle. */
    fun fermePanneaux() {
        if (panneaux.ouvert.value == Panneau.BOUT) { fermeBout(); return }
        if (panneaux.contient(Panneau.ITINERAIRES) && !guidage.actif.value) itineraires.annuler()
        panneaux.fermeTout()
    }

    /** Un onglet de la barre du bas : pendant le choix, le choix est abandonné (on ne pourrait plus y revenir). */
    fun onglet(p: Panneau) {
        if (panneaux.contient(Panneau.ITINERAIRES) && !guidage.actif.value) itineraires.annuler()
        panneaux.bascule(p)
    }

    internal fun touche(t: Touche) { _touches.tryEmit(t) }
}
