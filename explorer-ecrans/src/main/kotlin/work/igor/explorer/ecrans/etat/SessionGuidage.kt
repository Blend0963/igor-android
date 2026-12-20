package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import work.igor.commun.guidage.GuidageEnCours
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.CarteRelais

/**
 * Le moteur du guidage d'Explorer, tenu par le processus et non plus par l'écran (décision du 6 décembre 2026) : si
 * l'on quitte Explorer en roulant (une autre application, Explorer balayé des récents ou fermé par Android), le
 * guidage continue — la voix, la trame de l'autoradio, la notification « Guidage en cours » — tant que le service
 * permanent d'Igor tient l'application.
 *
 * Une session par processus (MoteurGuidage.kt la crée et la garde) : l'écran s'y attache ([attache], sa carte),
 * dit s'il est visible ([visible]) et s'en va ([detache]). [moteur] (la Navigation) dessine sur [relais], qui passe à
 * la carte de l'écran quand elle est là. Sans écran visible pendant un guidage, la position vient du téléphone
 * ([positionDeFond] : la carte de Mapbox ne la donne plus, activité arrêtée). Sans écran et sans guidage, la session
 * se termine (comme avant, l'écran fermé) ; écran rouvert, le même état et le même moteur : rien ne recommence.
 *
 * Pur (sans Android) : le moteur, la position de fond et ce qu'il faut fermer à la fin sont donnés.
 */
class SessionGuidage(
    val etat: ExplorerEtat,
    portee: CoroutineScope,
    private val moteur: suspend (Carte) -> Unit,
    private val positionDeFond: (Boolean) -> Unit = {},
    private val surFin: () -> Unit = {},
    /**
     * Faux pour Igor Sport : il ne guide pas de voiture, et ne doit ni publier « pas de guidage » ni prendre l'arrêt
     * de la notification par-dessus celui d'Explorer (retour du 20 décembre 2026).
     */
    private val publieGuidage: Boolean = true,
) {
    private val job = SupervisorJob(portee.coroutineContext[Job])
    private val ici = CoroutineScope(portee.coroutineContext + job)
    val relais = CarteRelais()

    private val vue = MutableStateFlow<Carte?>(null)
    private val vueVisible = MutableStateFlow(false)
    private var demarree = false
    private var fondAllume = false
    private val arret: () -> Unit = { etat.itineraires.arreter() }

    var finie = false
        private set

    /** L'écran et sa carte arrivent : la carte reçoit ce que le guidage a déjà dessiné. */
    fun attache(carte: Carte) {
        if (finie) return
        relais.attache(carte)
        vue.value = carte
    }

    /** L'écran s'en va (sa carte seulement : une autre déjà attachée reste). */
    fun detache(carte: Carte) {
        relais.detache(carte)
        if (vue.value === carte) { vue.value = null; vueVisible.value = false }
    }

    /** L'écran visible (activité démarrée) ou non : sa carte donne la position seulement quand il l'est. */
    fun visible(oui: Boolean) { vueVisible.value = oui }

    /** Lance le moteur, la position de fond et la publication du guidage ; une fois, après la première [attache]. */
    fun demarre() {
        if (demarree || finie) return
        demarree = true
        ici.launch { moteur(relais) }
        ici.launch {
            // En pause hors de la voiture (croquis 144) : plus de GPS de fond, pour la batterie.
            combine(vue, vueVisible, etat.guidage.actif, etat.guidage.horsVoiture) { v, vis, actif, hors -> listOf(v != null, v != null && vis, actif, hors) }
                .distinctUntilChanged()
                .collect { (present, voit, actif, hors) ->
                    allumeFond(actif && !voit && !hors)
                    if (!present && !actif) termine()
                }
        }
        if (publieGuidage) GuidageEnCours.arrete = arret
        if (publieGuidage) ici.launch {
            // La distance qui reste sert au plafond du guidage à pied (VeilleVoiture) : arrondie à 10 m, pour ne pas
            // republier à chaque pas.
            combine(etat.guidage.actif, etat.guidage.nomDestination, etat.guidage.bandeau, etat.guidage.restant) { actif, nom, b, r ->
                if (actif) GuidageEnCours.resume(nom, b, r?.metres?.let { Math.round(it / 10.0) * 10.0 }) else null
            }.distinctUntilChanged().collect { GuidageEnCours.publie(it) }
        }
    }

    private fun allumeFond(oui: Boolean) {
        if (oui == fondAllume) return
        fondAllume = oui
        positionDeFond(oui)
    }

    /** Arrête tout (moteur, position de fond, publication) ; sans effet la deuxième fois. */
    fun termine() {
        if (finie) return
        finie = true
        allumeFond(false)
        vue.value?.let { relais.detache(it) }
        if (GuidageEnCours.arrete === arret) {
            GuidageEnCours.arrete = null
            GuidageEnCours.publie(null)
        }
        ici.cancel()
        surFin()
    }
}
