package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.LieuxEnRoute
import work.igor.commun.explorer.SentiersWaymarked
import work.igor.commun.explorer.ThemeApplique
import work.igor.commun.explorer.VueRandonnee
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Relief
import work.igor.commun.explorer.UsageCarte
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.EcouteurCarte
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.carte.PositionCarte

/**
 * Le lien entre l'état du socle et la carte : réglages (thème, éclairage résolu, calques, vue), suivi et orientation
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
        launch {
            val minute = kotlinx.coroutines.flow.flow { while (true) { emit(horloge()); delay(60_000) } }
            val ici = ec.position.map { it?.point?.arrondi() }.distinctUntilChanged()
            combine(ec.reglages, ici, minute) { r, p, t -> r.theme to r.eclairageVoulu.resolu(t, p, heureLocale()) }
                .distinctUntilChanged()
                .collect { (th, e) -> carte.theme(th, e) }
        }
        // La teinte de l'interface (croquis 104) : la lumière résolue du thème Mapbox, rien sur le thème Igor ni un de mes thèmes.
        launch {
            val minute = kotlinx.coroutines.flow.flow { while (true) { emit(horloge()); delay(60_000) } }
            val ici = ec.position.map { it?.point?.arrondi() }.distinctUntilChanged()
            combine(ec.reglages, ici, minute) { r, p, t -> r to r.eclairageVoulu.resolu(t, p, heureLocale()) }
                .distinctUntilChanged()
                .collect { (r, e) -> ec.lumiereMontree(r, e) }
        }
        // Le relief selon l'usage (Relief.allume) : tracé GPX affiché, trajet à pied ou à vélo,
        // guidage voiture… sans toucher aux réglages gardés.
        launch {
            combine(ec.reglages, usageCarte()) { r, u -> r.calques - Calque.RELIEF + listOfNotNull(Calque.RELIEF.takeIf { Relief.allume(r.relief, u) }) }
                .distinctUntilChanged().collect { carte.calques(it) }
        }
        // Un de mes thèmes (croquis 75) : sa variante suit l'heure (« Auto selon l'heure »), comme l'éclairage AUTO.
        launch {
            val minute = kotlinx.coroutines.flow.flow { while (true) { emit(horloge()); delay(60_000) } }
            val ici = ec.position.map { it?.point?.arrondi() }.distinctUntilChanged()
            combine(ec.reglages.map { it.perso }.distinctUntilChanged(), etat.themes.vue, ici, minute) { id, v, p, t ->
                ThemeApplique.de(id, v.theme(id), clair = Eclairage.AUTO.resolu(t, p, heureLocale()).clair)
            }.distinctUntilChanged().collect { carte.themePerso(it) }
        }
        // La randonnée : les sentiers de Waymarked Trails (calque Sentiers ou thème Randonnée), les courbes (thème Randonnée).
        launch {
            combine(ec.reglages.map { Calque.SENTIERS in it.calques }, etat.themeRandonnee) { s, r ->
                VueRandonnee(SentiersWaymarked.visible(s, r), SentiersWaymarked.courbes(r))
            }.distinctUntilChanged().collect { carte.randonnee(it) }
        }
        // Le bouton 3D / 2D : chaque appui va à la carte (sans appui, elle se penche seule selon le zoom).
        launch { ec.demande3d.collect { (rang, oui) -> if (rang > 0) carte.vue3d(oui) } }
        // Les lieux du fond : les familles allumées, plus gros pour la voiture en trajet, les arrêts sous les insignes.
        launch {
            val enVoiture = combine(etat.guidage.actif, etat.itineraires.mode) { g, m -> g && m == work.igor.commun.explorer.guidage.ModeTrajet.VOITURE }
            // En route (le trajet en voiture suivi par la caméra) : les lieux de la voiture à tout zoom (LieuxEnRoute).
            combine(etat.chercher.couche.eteintes, enVoiture, etat.transports.insignes, ec.suivi) { e, v, i, s -> FondVu(e, v, i, LieuxEnRoute.actif(v, s)) }
                .distinctUntilChanged().collect { f -> carte.lieuxDuFond(f.eteintes, f.enVoiture, f.insignes, f.enRoute) }
        }
        // Un trajet en cours : le point du véhicule descend, pour voir la route à venir.
        launch {
            combine(etat.guidage.actif, etat.mode) { g, m -> g || m == ModeExplorer.TRAJET }.distinctUntilChanged().collect { carte.pointBas(it) }
        }
        // Le zoom de jonction (croquis 86) : la carte s'y pose tant qu'elle suit ; une carte recréée (pli du Fold) le reprend.
        launch { ec.zoomJonction.collect { carte.zoomJonction(it) } }
        launch {
            var avant: Pair<Boolean, Orientation>? = null
            // Le rang de la demande : « suivre » est toujours appliqué, même si l'état croyait la carte déjà suivie.
            combine(ec.suivi, ec.orientation, ec.demandeSuivi) { s, o, r -> Triple(s, o, r) }.distinctUntilChanged().collect { (s, o, _) ->
                if (s || avant?.first == true) carte.suivi(s, o)
                if (!s && o == Orientation.NORD) carte.nord()
                avant = s to o
            }
        }
    }

    override fun pointTouche(couche: Couche, id: String) = etat.touche(Touche.Point(couche, id))
    override fun lieuTouche(lieu: Lieu) = etat.touche(Touche.Poi(lieu))
    override fun carteTouchee(point: PointGeo) = etat.touche(Touche.Carte(point))
    override fun appuiLong(point: PointGeo) = etat.touche(Touche.Long(point))
    override fun cameraBougee(camera: CameraCarte, parLeDoigt: Boolean) = etat.carte.cameraBougee(camera, parLeDoigt)
    override fun position(p: PositionCarte) = etat.carte.recoitPosition(p)
    override fun suiviCoupe() = etat.carte.arreteSuivi()

    /**
     * Ce que la carte fait en ce moment, pour le relief. le thème Randonnée choisi compte
     * ([ExplorerEtat.themeRandonnee]).
     */
    private fun usageCarte(): kotlinx.coroutines.flow.Flow<UsageCarte> {
        val trajet = combine(etat.guidage.actif, etat.itineraires.mode) { g, m -> if (g) m else null }
        val trace = etat.sentiers.gardees.map { l -> l.any { it.visible } }
        return combine(trace, trajet, etat.mode, etat.themeRandonnee) { t, m, mode, rando ->
            UsageCarte(traceAffiche = t, trajet = m, trajetVoiture = mode == ModeExplorer.TRAJET, themeRandonnee = rando)
        }.distinctUntilChanged()
    }

    /** Au centième de degré (≈ 1 km) : l'éclairage ne se recalcule pas à chaque pas. */
    private fun PointGeo.arrondi() = PointGeo(Math.round(lat * 100) / 100.0, Math.round(lon * 100) / 100.0)
}

/** Ce que le fond montre de ses lieux (Carte.lieuxDuFond). */
private data class FondVu(val eteintes: Set<Famille>, val enVoiture: Boolean, val insignes: Boolean, val enRoute: Boolean)
