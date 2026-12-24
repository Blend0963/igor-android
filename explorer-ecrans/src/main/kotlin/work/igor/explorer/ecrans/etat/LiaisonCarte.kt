package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.ModeSport
import work.igor.commun.explorer.Eclairage
import work.igor.commun.guidage.PontGuidage
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.LieuxEnRoute
import work.igor.commun.explorer.SentiersWaymarked
import work.igor.commun.explorer.VueRandonnee
import work.igor.commun.explorer.PointGeo
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.EcouteurCarte
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.carte.PositionCarte

/**
 * Le lien entre l'état du socle et la carte : réglages (éclairage résolu, calques, vue), suivi et orientation
 * vont à la carte ; ce qu'elle raconte (doigt, position, touches) revient à l'état. L'éclairage AUTO est recalculé
 * chaque minute et à la première position. Les équipes dessinent leurs points et lignes elles-mêmes (Carte.points…).
 *
 * [suis] tourne tant que l'écran est là (LaunchedEffect côté Compose).
 */
class LiaisonCarte(
    private val etat: ExplorerEtat,
    private val carte: Carte,
    private val horloge: () -> Long = System::currentTimeMillis,
    private val heureLocale: () -> Int = { java.time.LocalTime.now().hour },
) : EcouteurCarte {
    suspend fun suis() = coroutineScope {
        carte.ecouteur(this@LiaisonCarte)
        val ec = etat.carte
        // La vue satellite (gardée) : avant la lumière, pour que le premier style chargé soit déjà le bon.
        launch { ec.reglages.map { it.satellite }.distinctUntilChanged().collect { carte.vueSatellite(it) } }
        // La lumière selon le soleil (croquis 119 : Mapbox seul, sans choix) : à la carte, et aux teintes du tracé. Sur
        // l'écran déporté, l'autoradio peut demander « Igor noir » (PontGuidage.carteNoire) : la nuit, tout noir.
        launch {
            val minute = kotlinx.coroutines.flow.flow { while (true) { emit(horloge()); delay(60_000) } }
            val ici = ec.position.map { it?.point?.arrondi() }.distinctUntilChanged()
            val soleil = combine(ici, minute) { p, t -> Eclairage.AUTO.resolu(t, p, heureLocale()) }
            val deporte = etat.trajetEnCours.debut.map { it != null }
            val noire = combine(PontGuidage.carteNoire, deporte) { n, d -> n && d }
            // Croquis 200 : sur le téléphone, Explorer est à la nuit, à toute heure (la carte Sport garde le soleil).
            val nuitSeule = combine(androidx.compose.runtime.snapshotFlow { carte.bloc != null }, ec.mode) { b, m -> b && m != ModeCarte.SPORT }
            combine(soleil, noire, nuitSeule) { e, n, b -> (if (n || b) Eclairage.NUIT else e) to n }
                .distinctUntilChanged()
                .collect { (e, n) -> carte.carteNoire(n); carte.lumiere(e); ec.lumiereMontree(e) }
        }
        // Les calques, le relief compris (un interrupteur, coupé à chaque ouverture).
        // Ville ou Sport (croquis 148) : avant les calques, pour que la carte règle son style d'abord.
        launch { ec.mode.collect { m -> carte.modeSport(m == ModeCarte.SPORT) } }
        launch { ec.reglages.map { ModeSport.calquesMontres(it) }.distinctUntilChanged().collect { carte.calques(it) } }
        // Les sentiers de Waymarked Trails (calque Sentiers) ; les courbes de niveau avec le relief (« relief 3D, ombrage, courbes »).
        launch {
            // En Sport (croquis 178, planche C) : éteintes ; le réglage les remet, discrètes.
            combine(ec.reglages, etat.deporte) { r, d ->
                // L'écran de l'autoradio : ni sentiers ni courbes de niveau.
                if (d) VueRandonnee(sentiers = false, courbes = false) else
                VueRandonnee(SentiersWaymarked.visible(Calque.SENTIERS in ModeSport.calquesMontres(r), false), ModeSport.courbes(r), discretes = r.mode == ModeCarte.SPORT && r.courbesSport)
            }
                .distinctUntilChanged().collect { carte.randonnee(it) }
        }
        // Le bouton 3D / 2D : chaque appui va à la carte (sans appui, elle se penche seule selon le zoom).
        launch { ec.demande3d.collect { (rang, oui) -> if (rang > 0) carte.vue3d(oui) } }
        // Les lieux du fond : les familles allumées, plus gros pour la voiture en trajet, les arrêts hors des carrés d'igor-geo.
        launch {
            val enVoiture = combine(etat.guidage.actif, etat.itineraires.mode) { g, m -> g && m == work.igor.commun.explorer.guidage.ModeTrajet.VOITURE }
            // En route (le trajet en voiture suivi par la caméra) : les lieux de la voiture à tout zoom (LieuxEnRoute).
            // En Sport, aucun lieu de la ville (demande du 19 décembre) : toutes les familles éteintes.
            val vus = combine(etat.chercher.couche.eteintes, enVoiture, etat.transports.couverts, ec.suivi) { e, v, i, s -> FondVu(e, v, i, LieuxEnRoute.actif(v, s)) }
            // Sur l'écran de l'autoradio : les lieux de la voiture seuls, avec ou sans guidage, même la carte déplacée au doigt.
            combine(vus, ec.mode, etat.deporte) { f, m, d ->
                if (m == ModeCarte.SPORT) FondVu(Famille.entries.toSet(), false, emptySet(), false)
                else if (d) FondVu(LieuxEnRoute.ETEINTES_DEPORTE, true, emptySet(), true) else f
            }
                .distinctUntilChanged().collect { f -> carte.lieuxDuFond(f.eteintes, f.enVoiture, f.couverts, f.enRoute) }
        }
        // Au nord, la carte ne tourne pas, même à deux doigts ; le bouton « Nord » la libère.
        launch { ec.orientation.collect { carte.rotationPermise(it != Orientation.NORD) } }
        // Un trajet en cours : le point du véhicule descend, pour voir la route à venir.
        launch {
            var etaitEnRoute = false
            combine(etat.guidage.actif, etat.mode) { g, m -> g || m == ModeExplorer.TRAJET }.distinctUntilChanged().collect { enRoute ->
                // Arrivé, arrêté : la carte revient au nord (le guidage et le socle l'avaient mise dans le sens de la route).
                if (!enRoute && etaitEnRoute) ec.orienteVers(Orientation.NORD)
                etaitEnRoute = enRoute
                carte.pointBas(enRoute)
            }
        }
        // Le zoom de jonction (croquis 86) : la carte s'y pose tant qu'elle suit ; une carte recréée (pli du Fold) le reprend.
        launch { ec.zoomJonction.collect { carte.zoomJonction(it) } }
        launch {
            var avant: Pair<Boolean, Orientation>? = null
            // Le rang de la demande : « suivre » est toujours appliqué, même si l'état croyait la carte déjà suivie.
            combine(ec.suivi, ec.orientation, ec.demandeSuivi) { s, o, r -> Triple(s, o, r) }.distinctUntilChanged().collect { (s, o, _) ->
                if (s || avant?.first == true) carte.suivi(s, o)
                // Seulement quand on vient de la mettre au nord : le doigt qui glisse une carte déjà au nord n'est pas dérangé.
                if (!s && o == Orientation.NORD && avant?.second == Orientation.ROUTE) carte.nord()
                avant = s to o
            }
        }
    }

    override fun pointTouche(couche: Couche, id: String) = etat.touche(Touche.Point(couche, id))
    override fun lieuTouche(lieu: Lieu) = etat.touche(Touche.Poi(lieu))
    override fun stationTouchee(id: String) = etat.touche(Touche.Station(id))
    override fun departPistesTouche(id: String) = etat.touche(Touche.DepartPistes(id))
    override fun departSportTouche(id: String, famille: work.igor.commun.explorer.FamilleSport, nom: String, km: Double, boucle: Boolean, point: PointGeo, balise: String?) =
        etat.touche(Touche.DepartSport(id, famille, nom, km, boucle, point, balise))
    override fun groupeSportTouche(point: PointGeo, zoom: Double) = etat.touche(Touche.GroupeSport(point, zoom))
    override fun carteTouchee(point: PointGeo) = etat.touche(Touche.Carte(point))
    override fun appuiLong(point: PointGeo) = etat.touche(Touche.Long(point))
    override fun cameraBougee(camera: CameraCarte, parLeDoigt: Boolean) = etat.carte.cameraBougee(camera, parLeDoigt)
    override fun position(p: PositionCarte) = etat.carte.recoitPosition(p)
    override fun suiviCoupe() = etat.carte.arreteSuivi()

    /** Au centième de degré (≈ 1 km) : l'éclairage ne se recalcule pas à chaque pas. */
    private fun PointGeo.arrondi() = PointGeo(Math.round(lat * 100) / 100.0, Math.round(lon * 100) / 100.0)
}

/** Ce que le fond montre de ses lieux (Carte.lieuxDuFond). */
private data class FondVu(val eteintes: Set<Famille>, val enVoiture: Boolean, val couverts: Set<String>, val enRoute: Boolean)
