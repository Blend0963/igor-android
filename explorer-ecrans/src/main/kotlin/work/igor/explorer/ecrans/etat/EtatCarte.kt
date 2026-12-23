package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Inclinaison
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.ReglagesCarte
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.carte.PositionCarte

/** La carte elle-même : réglages gardés, suivi, orientation, dernière position et caméra. */
class EtatCarte(initial: ReglagesCarte, private val garde: (ReglagesCarte) -> Unit) {
    private val _reglages = MutableStateFlow(initial)
    val reglages: StateFlow<ReglagesCarte> = _reglages.asStateFlow()

    private val _suivi = MutableStateFlow(true)
    val suivi: StateFlow<Boolean> = _suivi.asStateFlow()

    /** Nord en haut, bloquée, à chaque ouverture (demande du 23 décembre) ; le sens de la route : le guidage, le socle, ou le bouton. */
    private val _orientation = MutableStateFlow(Orientation.NORD)
    val orientation: StateFlow<Orientation> = _orientation.asStateFlow()

    private val _position = MutableStateFlow<PositionCarte?>(null)
    val position: StateFlow<PositionCarte?> = _position.asStateFlow()

    private val _camera = MutableStateFlow<CameraCarte?>(null)
    val camera: StateFlow<CameraCarte?> = _camera.asStateFlow()

    /**
     * La lumière que la carte montre (aube, jour, crépuscule, nuit ; selon le soleil, déjà résolue) : les teintes du
     * tracé en dépendent (croquis 120). null avant la première résolution.
     */
    private val _lumiere = MutableStateFlow<Eclairage?>(null)
    val lumiere: StateFlow<Eclairage?> = _lumiere.asStateFlow()
    internal fun lumiereMontree(resolue: Eclairage) {
        _lumiere.value = resolue.takeIf { it != Eclairage.AUTO }
    }

    /** Ville ou Sport (croquis 148), gardé ; et les calques que la carte montre dans ce mode (ModeSport). */
    private val _mode = MutableStateFlow(initial.mode)
    val mode: StateFlow<ModeCarte> = _mode.asStateFlow()
    fun basculeMode(m: ModeCarte) = change { it.copy(mode = m) }

    /** Un calque allumé ou éteint ; le relief compris (un interrupteur, jamais gardé : ReglagesCarte). */
    fun bascule(c: Calque, allume: Boolean) = change { it.avec(c, allume) }

    /** Explorer s'ouvre (pas une rotation) : le relief repart coupé, même si l'état a survécu (MoteurDeFond). */
    fun ouverture() = change { it.aLOuverture() }

    /**
     * Ce que la carte montre : penchée (3D) ou à plat. Elle se penche seule selon le zoom (Inclinaison) : c'est la
     * caméra qui le dit ; avant la première caméra, le dernier choix gardé.
     */
    private val _en3d = MutableStateFlow(initial.vue3d)
    val en3d: StateFlow<Boolean> = _en3d.asStateFlow()

    /** Chaque appui sur le bouton 3D / 2D (son rang, ce qu'il demande) : la carte l'applique même s'il répète le précédent. */
    private val _demande3d = MutableStateFlow(0 to initial.vue3d)
    val demande3d: StateFlow<Pair<Int, Boolean>> = _demande3d.asStateFlow()

    /** Le bouton : l'inverse de ce que la carte montre (2D : tenue à plat jusqu'au dézoom ; 3D : toujours obéi). */
    fun basculeVue3d() {
        val veut = !_en3d.value
        _en3d.value = veut
        _demande3d.value = (_demande3d.value.first + 1) to veut
        change { it.copy(vue3d = veut) }
    }

    /** Chaque demande de suivi (son rang) : la carte la reprend même si l'état croyait déjà la suivre. */
    private val _demandeSuivi = MutableStateFlow(0)
    val demandeSuivi: StateFlow<Int> = _demandeSuivi.asStateFlow()

    fun suivre() { _suivi.value = true; _demandeSuivi.value++ }
    fun arreteSuivi() { _suivi.value = false }

    /**
     * La vue du guidage, au départ et quand on revient à la voiture après un geste : la flèche suivie de derrière, dans
     * le sens de la route, en 3D. La 3D demandée ici n'est pas gardée dans les réglages (choix du guidage seulement).
     */
    fun vueGuidage() {
        _orientation.value = Orientation.ROUTE
        _en3d.value = true
        _demande3d.value = (_demande3d.value.first + 1) to true
        suivre()
    }
    /** Le bouton « Nord » : nord en haut, puis de nouveau le sens de la route. */
    fun basculeOrientation() { _orientation.value = if (_orientation.value == Orientation.ROUTE) Orientation.NORD else Orientation.ROUTE }
    fun orienteVers(o: Orientation) { _orientation.value = o }

    internal fun recoitPosition(p: PositionCarte) { _position.value = p }
    internal fun cameraBougee(c: CameraCarte, parLeDoigt: Boolean) {
        _camera.value = c
        _en3d.value = Inclinaison.en3d(c.inclinaison)
        if (parLeDoigt) { gestes++; arreteSuivi() }
    }

    /** Le nombre de fois où le doigt a déplacé la carte : qui l'a posée quelque part sait si l'on y a touché depuis. */
    @Volatile var gestes: Int = 0; private set

    // --- le zoom de jonction (croquis 86 et 88), posé par le moteur (ZoomCarrefour.kt) ---
    private val _zoomJonction = MutableStateFlow<work.igor.explorer.ecrans.carte.ZoomJonction?>(null)
    /** La carte posée à plat sur la jonction qui vient, ou null. Gardé avec l'état : il survit au pli du Fold. */
    val zoomJonction: StateFlow<work.igor.explorer.ecrans.carte.ZoomJonction?> = _zoomJonction.asStateFlow()
    /** Ce qui masque la carte (bandeau, vitesse, boutons, panneaux), mesuré par l'interface : le zoom de jonction cadre dans le reste. */
    val obstacles = work.igor.explorer.ecrans.carte.ObstaclesCarte()
    /** La jonction dont la puce « 2D carrefour » a été touchée : la 3D pour elle seule. */
    @Volatile var jonctionRefusee: Double? = null; private set
    internal fun poseZoomJonction(z: work.igor.explorer.ecrans.carte.ZoomJonction?) { _zoomJonction.value = z }
    /** La puce « 2D carrefour » touchée : retour à la 3D pour cette jonction. */
    fun refuseZoomJonction() { _zoomJonction.value?.let { jonctionRefusee = it.cle }; _zoomJonction.value = null }
    /** La vue satellite (Calques) : gardée d'une ouverture à l'autre. */
    /** Les courbes de niveau en mode Sport (croquis 178), gardé. */
    fun courbesSport(oui: Boolean) = change { it.copy(courbesSport = oui) }

    fun satellite(oui: Boolean) = change { it.copy(satellite = oui) }

    /** Le réglage : la carte se pose sur les ronds-points et sorties, ou jamais. */
    fun zoomCarrefour(oui: Boolean) { change { it.copy(zoomCarrefour = oui) }; if (!oui) _zoomJonction.value = null }

    /** Croquis 157 : le genre et le carburant de « Sur le trajet », gardés. */
    fun leLong(genre: String, carburant: String?) = change { it.copy(genreLeLong = genre, carburantLeLong = carburant) }

    private fun change(f: (ReglagesCarte) -> ReglagesCarte) {
        val r = f(_reglages.value)
        if (r == _reglages.value) return
        _reglages.value = r
        _mode.value = r.mode
        garde(r)
    }
}
