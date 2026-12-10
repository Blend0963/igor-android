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
 * La séance sur la carte : la ligne en dégradé (couche SEANCE, line-gradient comme l'itinéraire), cadrée, la carte
 * penchée en 3D pour voir le relief. [suis] tourne tant que l'écran est là.
 */
class LiaisonSeance(private val etat: ExplorerEtat, private val carte: Carte) {
    suspend fun suis() {
        etat.seance.vue.collect { t ->
            if (t == null || t.points.size < 2) { carte.lignes(Couche.SEANCE, emptyList()); return@collect }
            carte.lignes(Couche.SEANCE, listOf(LigneCarte("seance-${t.id}", t.points, PaletteExplorer.TRACE, largeurDp = 6f, halo = true, degrade = t.degrade)))
            carte.cadre(t.points, 72)
            carte.vue3d(true)
        }
    }
}
