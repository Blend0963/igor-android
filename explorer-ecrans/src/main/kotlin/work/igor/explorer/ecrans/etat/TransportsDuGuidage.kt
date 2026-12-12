package work.igor.explorer.ecrans.etat

import work.igor.commun.explorer.DetailTransports
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Annonce
import work.igor.commun.explorer.guidage.EnRouteTransports
import work.igor.commun.explorer.guidage.ItineraireTransports
import work.igor.commun.explorer.guidage.SuiviTransports
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.LigneCarte
import work.igor.explorer.ecrans.carte.PointCarte

/**
 * Un trajet en transports pour le moteur du guidage (Navigation ; croquis 122) : il le dessine (chaque étape dans la
 * couleur de sa ligne sur un liseré, la marche en pointillé, les stations en épingles du mode) et, une fois parti, le
 * suit (SuiviTransports, dans commun). Le guidage en voiture (Guide, le bandeau) ne sert pas pendant ce temps.
 * [sombre] : la carte est sombre (la nuit, le crépuscule, les photos satellite) ; le liseré et la marche s'y accordent.
 */
internal class TransportsDuGuidage(private val carte: Carte, private val sombre: () -> Boolean) {
    var suivi: SuiviTransports? = null
        private set
    private var dessine: DetailTransports? = null
    private var vus: Pair<List<LigneCarte>, List<PointCarte>>? = null

    val actif: Boolean get() = suivi != null

    /** Ce trajet sur la carte (null : rien). Rien n'est renvoyé à la carte s'il n'a pas changé. */
    fun dessine(d: DetailTransports?) {
        dessine = d
        val lignes = d?.let { ItineraireTransports.traits(it, sombre()) }.orEmpty().map { t ->
            LigneCarte(t.id, t.points, t.couleur, t.largeur, pointillee = t.pointille, lisere = t.lisere)
        }
        // Où l'on monte, descend ou change : l'épingle du mode, nommée, devant (couche triée) ; les arrêts traversés : une
        // petite pastille ronde de la couleur du mode, sans épingle ni nom, dessous.
        val points = d?.let { ItineraireTransports.arrets(it) }.orEmpty().map { a ->
            if (a.principal) PointCarte(a.id, a.position, Gares.couleurEpingle(a.mode), Gares.picto(a.mode), titre = a.titre, forme = Famille.TRANSPORT, priorite = 1.0)
            else PointCarte(a.id, a.position, Gares.couleurEpingle(a.mode), rayonDp = RAYON_TRAVERSE_DP, priorite = 0.0)
        }
        if (vus == lignes to points) return
        vus = lignes to points
        carte.lignes(Couche.ITINERAIRE_TRANSPORTS, lignes)
        carte.points(Couche.ARRETS_TRAJET, points)
    }

    fun efface() { if (dessine != null || vus?.let { it.first.isNotEmpty() || it.second.isNotEmpty() } == true) dessine(null) }

    /** La lumière de la carte a changé : le même trajet, aux teintes du moment. */
    fun redessine() { vus = null; dessine(dessine) }

    /** Parti : le trajet reste dessiné, et chaque position le fait avancer. */
    fun demarre(d: DetailTransports, destination: String) {
        suivi = SuiviTransports(d, destination)
        dessine(d)
    }

    /** Une position ([precisionM] : sa précision) : ce que l'écran montre et ce qu'Igor dit ; null hors trajet en transports. */
    fun recoit(p: PointGeo, maintenantMs: Long, precisionM: Double?): Pair<EnRouteTransports, List<Annonce>>? = suivi?.avance(p, maintenantMs, precisionM)

    /** Chaque seconde : sous terre, sans bon relevé, le trajet avance d'après les horaires ; null : rien de nouveau. */
    fun tic(maintenantMs: Long): Pair<EnRouteTransports, List<Annonce>>? = suivi?.tic(maintenantMs)

    fun arrete() {
        suivi = null
        efface()
    }

    companion object {
        /** Le rayon de la pastille d'un arrêt traversé (celui d'une station de la carte : 6). */
        const val RAYON_TRAVERSE_DP = 4f
    }
}
