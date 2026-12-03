package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.ThemeCarte
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.carte.PositionCarte

/** La carte elle-même : réglages gardés, suivi, orientation, dernière position et caméra. */
class EtatCarte(initial: ReglagesCarte, private val garde: (ReglagesCarte) -> Unit) {
    private val _reglages = MutableStateFlow(initial)
    val reglages: StateFlow<ReglagesCarte> = _reglages.asStateFlow()

    private val _suivi = MutableStateFlow(true)
    val suivi: StateFlow<Boolean> = _suivi.asStateFlow()

    private val _orientation = MutableStateFlow(Orientation.ROUTE)
    val orientation: StateFlow<Orientation> = _orientation.asStateFlow()

    private val _position = MutableStateFlow<PositionCarte?>(null)
    val position: StateFlow<PositionCarte?> = _position.asStateFlow()

    private val _camera = MutableStateFlow<CameraCarte?>(null)
    val camera: StateFlow<CameraCarte?> = _camera.asStateFlow()

    fun choisisTheme(t: ThemeCarte) = change { it.copy(theme = t) }
    /** L'éclairage du thème Mapbox (le thème Igor reste noir : choisir un éclairage passe au thème Mapbox). */
    fun choisisEclairage(e: Eclairage) = change { it.copy(theme = ThemeCarte.MAPBOX, eclairage = e) }
    fun bascule(c: Calque, allume: Boolean) = change { it.avec(c, allume) }
    fun basculeVue3d() = change { it.copy(vue3d = !it.vue3d) }

    fun suivre() { _suivi.value = true }
    fun arreteSuivi() { _suivi.value = false }
    /** Le bouton « Nord » : nord en haut, puis de nouveau le sens de la route. */
    fun basculeOrientation() { _orientation.value = if (_orientation.value == Orientation.ROUTE) Orientation.NORD else Orientation.ROUTE }
    fun orienteVers(o: Orientation) { _orientation.value = o }

    internal fun recoitPosition(p: PositionCarte) { _position.value = p }
    internal fun cameraBougee(c: CameraCarte, parLeDoigt: Boolean) {
        _camera.value = c
        if (parLeDoigt) arreteSuivi()
    }

    private fun change(f: (ReglagesCarte) -> ReglagesCarte) {
        val r = f(_reglages.value)
        if (r == _reglages.value) return
        _reglages.value = r
        garde(r)
    }
}
