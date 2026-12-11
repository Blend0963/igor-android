package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.montre.TraceSeance
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.LigneCarte

/**
 * Une séance de la montre ouverte dans Explorer (demande 10 du 10 décembre 2026) : le téléphone la pose
 * (work.igor.commun.montre.SeanceExplorer) et ouvre Explorer, qui la montre jusqu'à ce qu'on la ferme (croix du
 * bandeau, Retour). Pendant qu'elle est là, le relief est allumé (LiaisonCarte), sans changer les réglages gardés.
 */
class EtatSeance {
    private val _vue = MutableStateFlow<TraceSeance?>(null)
    val vue: StateFlow<TraceSeance?> = _vue.asStateFlow()

    fun montre(t: TraceSeance) { _vue.value = t }
    fun ferme() { _vue.value = null }
}

/**
 * La séance sur la carte : la ligne en dégradé (couche SEANCE, line-gradient comme l'itinéraire), cadrée sur tout le
 * tracé sous les panneaux ([MARGES]), la carte penchée en 3D pour voir le relief. [suis] tourne tant que l'écran est là.
 */
class LiaisonSeance(private val etat: ExplorerEtat, private val carte: Carte) {
    suspend fun suis() {
        etat.seance.vue.collect { t ->
            if (t == null || t.points.size < 2) { carte.lignes(Couche.SEANCE, emptyList()); return@collect }
            carte.lignes(Couche.SEANCE, listOf(LigneCarte("seance-${t.id}", t.points, PaletteExplorer.TRACE, largeurDp = 6f, halo = true, degrade = t.degrade)))
            // Le suivi de la position est arrêté dans l'état d'abord : la carte peut ne pas être encore liée (ordre des
            // LaunchedEffect), et LiaisonCarte la renverrait sinon suivre la position, loin du tracé (défaut du 11 décembre).
            etat.carte.arreteSuivi()
            carte.cadreTrace(t.points, MARGES, en3d = true)
        }
    }

    companion object {
        /**
         * La place que l'interface prend sur la carte pendant une séance (dp) : en haut la barre de recherche (et la
         * barre d'état), à droite les boutons ronds, en bas le bandeau de la séance et la barre du bas.
         */
        val MARGES = work.igor.commun.explorer.MargesCadre(haut = 120, droite = 72, bas = 230, gauche = 24)
    }
}
