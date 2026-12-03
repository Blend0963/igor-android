package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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

    internal fun touche(t: Touche) { _touches.tryEmit(t) }
}
