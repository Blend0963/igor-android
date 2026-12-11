package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.explorer.Lieu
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
class ExplorerEtat(reglages: ReglagesCarte = ReglagesCarte(), garde: (ReglagesCarte) -> Unit = {}) {
    val carte = EtatCarte(reglages, garde)
    val panneaux = EtatPanneaux()

    val recherche = EtatRecherche()
    val lieu = EtatLieu()
    val lieuxIgor = EtatLieuxIgor()
    val stations = EtatStations()
    /** Le reste de chercher : couche des lieux, alertes, maison, autour de moi, lieux gardés (EtatsChercher.kt). */
    val chercher = EtatChercher()
    val itineraires = EtatItineraires()
    val guidage = EtatGuidage()
    val voix = EtatVoix()
    val transports = EtatTransports()
    val sentiers = EtatSentiers()
    val souvenirs = EtatSouvenirs()
    val trajets = EtatTrajets()
    val trajetEnCours = EtatTrajetEnCours()
    /** Mes thèmes de carte (croquis 75) : lus du site, choisis, supprimés ; le choix est gardé par [carte]. */
    val themes = EtatThemes()
    /**
     * Le thème Randonnée est-il actif ? (le thème choisi porte l'usage « randonnee ») : la carte y allume les sentiers de
     * Waymarked Trails et les courbes de niveau ; le relief automatique s'y branche (conception GPS, § 5 et 6).
     */
    val themeRandonnee: kotlinx.coroutines.flow.Flow<Boolean> get() = themes.randonnee(carte.reglages.map { it.perso })
    /** La même chose, lue à l'instant. */
    fun themeRandonneeActif(): Boolean =
        work.igor.commun.explorer.ThemesUsage.randonnee(themes.vue.value.theme(carte.reglages.value.perso))
    /** Une séance de la montre ouverte par le téléphone (demande 10) : EtatSeance.kt. */
    val seance = EtatSeance()

    private val _mode = MutableStateFlow(ModeExplorer.EXPLORATION)
    val mode: StateFlow<ModeExplorer> = _mode.asStateFlow()

    private val _touches = MutableSharedFlow<Touche>(extraBufferCapacity = 16)
    val touches: SharedFlow<Touche> = _touches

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
        if (p == Panneau.ITINERAIRES && !guidage.actif.value) { itineraires.annuler(); panneaux.retour(); return true }
        if (p != null) return panneaux.retour()
        if (guidage.actif.value) { guidage.confirmeArret.value = true; return true }
        if (seance.vue.value != null) { seance.ferme(); return true }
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
        if (panneaux.ouvert.value == Panneau.ITINERAIRES && !guidage.actif.value) itineraires.annuler()
        panneaux.fermeTout()
    }

    /** Un onglet de la barre du bas : pendant le choix, le choix est abandonné (on ne pourrait plus y revenir). */
    fun onglet(p: Panneau) {
        if (panneaux.ouvert.value == Panneau.ITINERAIRES && !guidage.actif.value) itineraires.annuler()
        panneaux.bascule(p)
    }

    internal fun touche(t: Touche) { _touches.tryEmit(t) }
}
