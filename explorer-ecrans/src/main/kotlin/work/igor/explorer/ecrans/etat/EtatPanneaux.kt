package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Les panneaux qui montent du bas (feuilles). Les cinq premiers sont la barre du bas (croquis 59) ; les autres
 * s'ouvrent depuis un écran (un lieu touché, une gare…). Chacun a son fichier dans `panneaux/` et son entrée dans
 * Panneaux.kt : une équipe ne touche que les siens.
 */
enum class Panneau(val nom: String, val picto: String) {
    STATIONS("Stations", "gas-station"),
    LIEUX("Lieux", "map-marker-outline"),
    CALQUES("Calques", "layers-outline"),
    TRAJETS("Trajets", "map-marker-path"),
    VOIX("Voix", "volume-high"),

    RECHERCHE("Chercher", "magnify"),
    LIEU("Lieu", "map-marker"),
    LIEUX_IGOR("Lieux d'Igor", "map-marker"),
    ITINERAIRES("Itinéraires", "directions"),
    /** Croquis 180 : choisir le départ ou l'arrivée du trajet, par-dessus les itinéraires. */
    BOUT("Départ et arrivée", "map-marker"),
    GUIDAGE("Guidage", "navigation-variant"),
    TRANSPORT("Gare et transports", "subway-variant"),
    SENTIER("Sentier", "hiking"),
    SOUVENIR("Souvenir", "image-multiple"),
    TRAJET("Trajet", "map-marker-path"),
    /** Croquis 157 : les lieux le long de la route suivie. */
    SUR_LE_TRAJET("Sur le trajet", "road-variant");

    companion object {
        val BARRE = listOf(STATIONS, LIEUX, CALQUES, TRAJETS, VOIX)
        /** Croquis 144 : ce qui s'ouvre sur l'écran verrouillé (le guidage et sa voix). */
        val SUR_VERROU = setOf(GUIDAGE, VOIX)
    }
}

class EtatPanneaux {
    private val pile = ArrayDeque<Panneau>()
    private val _ouvert = MutableStateFlow<Panneau?>(null)
    val ouvert: StateFlow<Panneau?> = _ouvert.asStateFlow()
    /**
     * La hauteur de la feuille ouverte (dp), mesurée par la mise en page ; null tant qu'il n'y en a pas. Ce que l'on
     * montre sur la carte au-dessus d'une fiche (RechercheSurCarte) se replace d'après elle : une fiche peut être longue.
     */
    val hauteurFeuille = MutableStateFlow<Int?>(null)

    /** L'écran est-il verrouillé (la carte montrée par-dessus pendant un guidage) ? Croquis 144. Posé par l'activité. */
    @Volatile var verrouille: () -> Boolean = { false }
    /** Demande de déverrouiller (l'activité appelle Android). */
    @Volatile var deverrouille: () -> Unit = {}

    /** Verrouillé, [p] n'est pas du guidage : on demande de déverrouiller, et rien ne s'ouvre. */
    private fun refuseVerrouille(p: Panneau): Boolean {
        if (p in Panneau.SUR_VERROU || !runCatching(verrouille).getOrDefault(false)) return false
        runCatching(deverrouille)
        return true
    }

    /** Ouvre un panneau par-dessus le précédent (le retour y revient). Un onglet de la barre repart de zéro. */
    fun ouvre(p: Panneau) {
        if (refuseVerrouille(p)) return
        if (p in Panneau.BARRE) pile.clear()
        if (pile.lastOrNull() != p) pile.addLast(p)
        _ouvert.value = p
    }

    /** Ouvre [p] sans rien quitter, même un onglet de la barre : le retour revient à ce qui était dessous (l'itinéraire, la recherche). */
    fun parDessus(p: Panneau) {
        if (refuseVerrouille(p)) return
        if (pile.lastOrNull() != p) pile.addLast(p)
        _ouvert.value = p
    }

    /** Un onglet de la barre : l'ouvre, ou le ferme s'il était déjà ouvert. */
    fun bascule(p: Panneau) = if (_ouvert.value == p) fermeTout() else ouvre(p)

    /** Le retour d'Android : le panneau d'avant, ou fermé ; false s'il n'y avait rien à fermer. */
    fun retour(): Boolean {
        if (pile.isEmpty()) return false
        pile.removeLast()
        _ouvert.value = pile.lastOrNull()
        return true
    }

    /** [p] est ouvert, ou sous ce qui est ouvert (le choix de l'itinéraire sous la recherche d'une étape). */
    fun contient(p: Panneau): Boolean = p in pile

    /** Revient à [p] s'il est dans la pile (ce qui était ouvert par-dessus s'en va), sinon l'ouvre. */
    fun revientA(p: Panneau) {
        if (refuseVerrouille(p)) return
        if (p in pile) while (pile.last() != p) pile.removeLast() else pile.addLast(p)
        _ouvert.value = p
    }

    fun fermeTout() { pile.clear(); _ouvert.value = null }
}
