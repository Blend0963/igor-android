package work.igor.explorer.ecrans.etat

// L'état de l'équipe « itinéraires, guidage » : les itinéraires à choisir (croquis 59, image 6), le guidage (image 2),
// la voix, les stations-service. Sans Android ni réseau : les écrans y lisent ; les ordres (calculer, partir, arrêter…)
// partent par [ordres] vers le moteur (Navigation.kt), qui tourne tant que l'écran d'Explorer est là.

import work.igor.commun.explorer.guidage.BoutTrajet
import work.igor.commun.explorer.guidage.BoutsTrajet
import work.igor.commun.explorer.guidage.DepartTrajet
import work.igor.commun.explorer.guidage.PlaceAuDepart
import work.igor.commun.explorer.guidage.OrdreEtapes
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.VoitureGaree
import work.igor.commun.explorer.guidage.AlerteRadar
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.explorer.guidage.Carburant
import work.igor.commun.explorer.guidage.ChoixVoix
import work.igor.commun.explorer.guidage.Cout
import work.igor.commun.explorer.guidage.Evitement
import work.igor.commun.explorer.guidage.LigneStation
import work.igor.commun.explorer.guidage.Limitation
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.Option
import work.igor.commun.explorer.guidage.Parking
import work.igor.commun.explorer.guidage.ProchainDepart
import work.igor.commun.explorer.guidage.RefusVoix
import work.igor.commun.explorer.guidage.Repere
import work.igor.commun.explorer.guidage.Restant
import work.igor.commun.explorer.guidage.TriStations

/** Ce que les écrans demandent au moteur du guidage. */
sealed interface OrdreGuidage {
    /** (Re)calculer les itinéraires vers la destination (nouvelle destination, mode, évitements, étapes). */
    data object Calcule : OrdreGuidage
    /** Partir avec l'option [indice]. */
    data class Partir(val indice: Int) : OrdreGuidage
    data object Arreter : OrdreGuidage
    /** Un itinéraire touché : le compte à rebours du départ repart pour lui. */
    data object Choisi : OrdreGuidage
    /** « Voir le trajet » (croquis 180) : la carte le cadre, rien ne démarre. */
    data object Regarder : OrdreGuidage
    /** « Attendre » : le compte à rebours s'arrête, la feuille reste ; « Partir » reste à toucher. */
    data object Attendre : OrdreGuidage
    /** « Annuler » (ou Retour) pendant le choix : les itinéraires et la destination s'effacent de la carte. */
    data object Annuler : OrdreGuidage
    /** Aller au parking [indice] de la liste « Se garer près de l'arrivée ». */
    data class VersParking(val indice: Int) : OrdreGuidage
    /** « Y aller » de la pastille « Partir à l'heure ». */
    data object YAller : OrdreGuidage
    /** Une station touchée : y aller, ou l'ajouter comme étape pendant le guidage. */
    data class VersStation(val ligne: LigneStation) : OrdreGuidage
}

/** Un choix tel que la feuille le montre : l'option, son coût, ses radars, le gazole le moins cher, sa météo. */
data class ChoixVu(
    val option: Option,
    val cout: Cout? = null,
    val texteCout: String? = null,
    val radars: Int? = null,
    val gazoleMin: Double? = null,
    val meteo: String? = null,
    val meteoMauvaise: Boolean = false,
) {
    val bouchonsMin: Int get() = if (option.route.retardS >= 60) Math.round(option.route.retardS / 60).toInt() else 0
}

/** Les itinéraires vers une destination (croquis 59, image 6). */
class EtatItineraires {
    val destination = MutableStateFlow<Destination?>(null)
    /** Le départ choisi (croquis 180) ; null : « Votre position », suivie. Il ne vaut que pour ce trajet. */
    val depart = MutableStateFlow<Destination?>(null)
    /** Le bout du trajet que l'on choisit (Panneau.BOUT), et si l'on attend un appui long sur la carte. */
    val bout = MutableStateFlow(BoutTrajet.DEPART)
    val boutSurCarte = MutableStateFlow(false)
    /** « Voir le trajet » : la feuille se réduit au choix retenu, la carte le montre en entier. */
    val regarde = MutableStateFlow(false)
    /** Où l'on est par rapport au départ, maintenant. */
    fun place(): PlaceAuDepart = DepartTrajet.place(depart.value?.position, runCatching(ici).getOrNull())
    /** Le mode du calcul en cours : [prefere], ou celui qu'impose qui demande (« À pied » vers la voiture garée). */
    val mode = MutableStateFlow(ModeTrajet.VOITURE)
    /**
     * Le mode retenu (croquis 122) : le dernier choisi (la fiche, la recherche, la feuille des itinéraires), gardé dans
     * les préférences ; « Y aller » part de lui. Un mode imposé ne le remplace pas.
     */
    val prefere = MutableStateFlow(ModeTrajet.VOITURE)
    /** En transports : l'option dont le détail est ouvert (la frise, le trajet cadré sur la carte) ; null : la liste. */
    val detail = MutableStateFlow<Int?>(null)
    /** Ce que la feuille évite (puces) : « motorways », « tollRoads », « ferries », « lowEmissionZones ». */
    val evites = MutableStateFlow<List<String>>(emptyList())
    val choix = MutableStateFlow<List<ChoixVu>>(emptyList())
    /** L'indice du choix en bleu. */
    val choisi = MutableStateFlow(0)
    val enCours = MutableStateFlow(false)
    val erreur = MutableStateFlow<String?>(null)
    /** Le départ automatique : les secondes qui restent (« Départ dans 8 s »), null quand rien ne compte ; écrit par le moteur. */
    val departDans = MutableStateFlow<Int?>(null)

    /** Le dernier guidage parti, gardé après l'arrivée ou un arrêt (« Reprendre le dernier guidage ») ; null : aucun. */
    val dernier = MutableStateFlow<Pair<Destination, ModeTrajet>?>(null)

    internal val _ordres = MutableSharedFlow<OrdreGuidage>(extraBufferCapacity = 16)
    val ordres: SharedFlow<OrdreGuidage> = _ordres

    /** Aller vers un lieu (la fiche d'un lieu, une station, un parking) : les itinéraires se calculent, la feuille s'ouvre. */
    fun allerVers(lieu: Lieu) = allerVers(lieu.position, lieu.nom.ifBlank { "Ce lieu" })

    /**
     * Un trajet proposé de dehors (l'ordre « destination » d'Igor, touché sur sa notification) : gardé ici jusqu'à ce que
     * le moteur (Navigation) tourne, qui le prend une fois. Le choix s'ouvre dans ce mode, sans départ automatique.
     */
    val demandeExterieure = MutableStateFlow<work.igor.commun.explorer.TrajetDemande?>(null)

    /** Le calcul en cours vient d'un trajet proposé de dehors : aucun compte à rebours ne part seul. */
    @Volatile internal var sansDepartAuto = false

    fun demandeDeDehors(t: work.igor.commun.explorer.TrajetDemande) { demandeExterieure.value = t }

    /** Pris par le moteur : le mode présélectionné (jamais retenu comme [prefere]), puis le calcul, sans départ seul. */
    internal fun prendsDemandeExterieure(): Boolean {
        val t = demandeExterieure.value ?: return false
        demandeExterieure.value = null
        allerVers(t.point, t.nom, t.mode, departAuto = false)
        return true
    }

    /**
     * [mode] : le mode imposé par qui demande (« À pied » depuis une gare) ; null, celui déjà choisi.
     * [departAuto] : faux pour un trajet proposé de dehors (rien ne part sans la personne).
     */
    fun allerVers(point: PointGeo, nom: String, mode: ModeTrajet? = null, departAuto: Boolean = true) {
        sansDepartAuto = !departAuto
        mode?.let { this.mode.value = it }
        depart.value = null; regarde.value = false
        destination.value = Destination(point, nom.take(80), emptyList(), emptyList())
        ordreManuel.value = false
        choix.value = emptyList(); choisi.value = 0; erreur.value = null; detail.value = null
        _ordres.tryEmit(OrdreGuidage.Calcule)
    }

    /**
     * L'itinéraire gardé revient (croquis 154) : la destination et ses étapes telles qu'elles étaient, en voiture,
     * recalculées d'ici avec le compte à rebours habituel ; l'ordre des étapes reste celui d'avant.
     */
    internal fun reprends(d: Destination, m: ModeTrajet = ModeTrajet.VOITURE) {
        sansDepartAuto = false
        mode.value = m
        depart.value = null; regarde.value = false
        destination.value = d
        ordreManuel.value = true
        choix.value = emptyList(); choisi.value = 0; erreur.value = null; detail.value = null
        _ordres.tryEmit(OrdreGuidage.Calcule)
    }

    /** « Reprendre le dernier guidage » : le même but, dans le même mode, recalculé d'ici. */
    fun reprendsDernier() { dernier.value?.let { (d, m) -> reprends(d, m) } }

    /** Un autre départ (null : « Votre position ») : tout se recalcule de là. */
    fun changeDepart(point: PointGeo?, nom: String) {
        val d = destination.value ?: return
        rejoue(BoutsTrajet(point?.let { Destination(it, nom.take(80), emptyList(), emptyList()) }, d))
    }

    /** Une autre arrivée, le même départ et les mêmes étapes. */
    fun changeArrivee(point: PointGeo, nom: String) {
        val d = destination.value ?: return
        rejoue(BoutsTrajet(depart.value, d.copy(position = point, nom = nom.take(80))))
    }

    /** Le trajet dans l'autre sens ; faux si la position n'est pas connue (il n'y aurait pas d'arrivée). */
    fun inverse(): Boolean {
        val d = destination.value ?: return false
        rejoue(DepartTrajet.inverse(BoutsTrajet(depart.value, d), runCatching(ici).getOrNull()) ?: return false)
        return true
    }

    private fun rejoue(b: BoutsTrajet) {
        depart.value = b.depart; destination.value = b.arrivee
        regarde.value = false
        choix.value = emptyList(); choisi.value = 0; erreur.value = null; detail.value = null
        _ordres.tryEmit(OrdreGuidage.Calcule)
    }

    /** « Voir le trajet » : la carte le montre, sans GPS. */
    fun regarder() { if (choix.value.isNotEmpty()) { regarde.value = true; _ordres.tryEmit(OrdreGuidage.Regarder) } }

    /** La position (le moteur la branche sur la carte) : l'ordre automatique des étapes part d'elle. */
    @Volatile var ici: () -> PointGeo? = { null }
    /**
     * Croquis 152 : faux, les étapes vont dans l'ordre du moins de chemin depuis la position (refait à chaque ajout) ;
     * vrai dès qu'une étape est déplacée à la main (le téléphone ou l'autoradio) : un ajout se met alors à la fin.
     */
    val ordreManuel = MutableStateFlow(false)

    /** Une étape sur le chemin (3 au plus, comme le service route). */
    fun ajouteEtape(point: PointGeo, nom: String) {
        val d = destination.value ?: return
        if (d.etapes.size >= 3) return
        val etapes = d.etapes + Destination(point, nom.take(80), emptyList(), emptyList())
        poseEtapes(d, if (ordreManuel.value) etapes else auto(d, etapes))
    }

    /** L'étape [i] monte ([sens] −1) ou descend (+1) : l'ordre devient celui de la personne. */
    fun deplaceEtape(i: Int, sens: Int) {
        val d = destination.value ?: return
        val etapes = OrdreEtapes.deplace(d.etapes, i, sens)
        if (etapes == d.etapes) return
        ordreManuel.value = true
        poseEtapes(d, etapes)
    }

    /** « Remettre l'ordre automatique ». */
    fun ordreAuto() {
        val d = destination.value ?: return
        ordreManuel.value = false
        val etapes = auto(d, d.etapes)
        if (etapes != d.etapes) poseEtapes(d, etapes)
    }

    /**
     * L'ordre choisi sur l'autoradio, sur la liste de [n] étapes qu'il voyait : [ordre] les rangs gardés dans l'ordre voulu.
     * Faux (rien ne bouge) si la liste a changé entre-temps ou si l'ordre est faux.
     */
    fun ordonne(n: Int, ordre: List<Int>): Boolean {
        val d = destination.value ?: return false
        if (d.etapes.size != n || ordre.any { it !in d.etapes.indices } || ordre.toSet().size != ordre.size) return false
        val etapes = ordre.map { d.etapes[it] }
        ordreManuel.value = true
        if (etapes != d.etapes) poseEtapes(d, etapes)
        return true
    }

    private fun auto(d: Destination, etapes: List<Destination>) = OrdreEtapes.auMoinsDeChemin(depart.value?.position ?: runCatching(ici).getOrNull(), etapes, d.position) { it.position }

    private fun poseEtapes(d: Destination, etapes: List<Destination>) {
        destination.value = d.copy(etapes = etapes)
        _ordres.tryEmit(OrdreGuidage.Calcule)
    }

    fun retireEtape(i: Int) {
        val d = destination.value ?: return
        if (i !in d.etapes.indices) return
        destination.value = d.copy(etapes = d.etapes.filterIndexed { k, _ -> k != i })
        _ordres.tryEmit(OrdreGuidage.Calcule)
    }

    fun evite(e: Evitement) {
        evites.value = if (e.cle in evites.value) evites.value - e.cle else evites.value + e.cle
        _ordres.tryEmit(OrdreGuidage.Calcule)
    }

    /** Un mode touché dans la feuille : il est retenu, et les itinéraires se recalculent dans ce mode. */
    fun changeMode(m: ModeTrajet) {
        prefere.value = m
        if (mode.value == m) return
        mode.value = m
        detail.value = null
        if (destination.value != null) _ordres.tryEmit(OrdreGuidage.Calcule)
    }

    /** Un mode choisi hors de la feuille (la fiche, la recherche) : retenu pour le prochain « Y aller ». */
    fun retiensMode(m: ModeTrajet) {
        prefere.value = m
        if (destination.value == null) mode.value = m
    }

    /** En transports : le détail d'une option (la frise, le trajet cadré sur la carte). */
    fun voirDetail(i: Int) {
        if (i !in choix.value.indices) return
        choisi.value = i
        detail.value = i
    }

    /** Un choix touché : il passe en bleu, et le départ automatique repart de zéro pour lui (Choix.DELAI_CHOIX_MS). */
    fun choisis(i: Int) { if (i in choix.value.indices) { choisi.value = i; _ordres.tryEmit(OrdreGuidage.Choisi) } }

    /** « Attendre » : plus de départ automatique pour ce choix. */
    fun attends() { departDans.value = null; _ordres.tryEmit(OrdreGuidage.Attendre) }

    /** « Annuler » : plus de destination ni d'itinéraires (l'état tout de suite, la carte par le moteur). */
    fun annuler() {
        destination.value = null
        depart.value = null; regarde.value = false
        // Un mode imposé ne valait que pour ce trajet.
        mode.value = prefere.value; detail.value = null
        choix.value = emptyList(); choisi.value = 0
        erreur.value = null; enCours.value = false; departDans.value = null
        _ordres.tryEmit(OrdreGuidage.Annuler)
    }

    fun partir() { _ordres.tryEmit(OrdreGuidage.Partir(choisi.value)) }

    fun arreter() { _ordres.tryEmit(OrdreGuidage.Arreter) }

    fun versParking(i: Int) { _ordres.tryEmit(OrdreGuidage.VersParking(i)) }
    fun yAller() { _ordres.tryEmit(OrdreGuidage.YAller) }
    fun versStation(l: LigneStation) { _ordres.tryEmit(OrdreGuidage.VersStation(l)) }
}

/** La vignette d'un appui long sur l'écran déporté : où, une étape (sinon un itinéraire), et la raison d'un refus. */
data class AppuiDeporte(val point: PointGeo, val etape: Boolean, val refus: String? = null)

/** L'arrivée (croquis 200) : où, et ce que l'on a parcouru (m). */
data class ArriveeVue(val nom: String, val position: PointGeo, val metres: Double)

/** Le guidage (croquis 59, image 2) : ce que le bandeau, les panneaux de vitesse et la barre du bas montrent. */
class EtatGuidage {
    /** Où sont les alertes que le guidage dessine lui-même (croquis 247) : les incidents de la carte ne les doublent pas. */
    @Volatile internal var alertesVues: List<PointGeo> = emptyList()
    val actif = MutableStateFlow(false)
    val bandeau = MutableStateFlow<Bandeau?>(null)
    /** La distance exacte de la manœuvre du bandeau et la vitesse, à chaque position : le bandeau décompte au mètre (croquis 176). */
    /** La rue où l'on roule (croquis 200) ; vide : inconnue, rien ne s'affiche. */
    val rue = MutableStateFlow("")
    /** Où est la prochaine manœuvre : sa rue s'éclaire un peu (croquis 200) ; null : inconnue. */
    val manoeuvre = MutableStateFlow<PointGeo?>(null)
    val distance = MutableStateFlow<work.igor.commun.explorer.guidage.DistanceVive?>(null)
    val restant = MutableStateFlow<Restant?>(null)
    val vitesseKmh = MutableStateFlow<Int?>(null)
    /** En route en transports (croquis 122, écran 5) : la consigne, les arrêts, l'arrivée ; null hors transports (le bandeau sert alors). */
    val transports = MutableStateFlow<work.igor.commun.explorer.guidage.EnRouteTransports?>(null)
    /** Le trajet en transports suivi (sa frise dans la feuille du guidage) ; null hors transports. */
    val detailTransports = MutableStateFlow<work.igor.commun.explorer.DetailTransports?>(null)
    val limitation = MutableStateFlow<Limitation?>(null)
    val radar = MutableStateFlow<AlerteRadar?>(null)
    val reperes = MutableStateFlow<List<Repere>>(emptyList())
    /** Les pastilles de la barre du trajet et leurs vignettes (croquis 93). */
    val vignettes = VignettesTrajet()
    /** Un mot montré quelques secondes (« Péage · dans 1,8 km »). */
    val message = MutableStateFlow<String?>(null)
    /** « Se garer près de l'arrivée » (90 s). */
    val parkings = MutableStateFlow<List<Pair<Parking, Double>>>(emptyList())
    /** La pastille de pause, après 1 h 50 de route. */
    val pause = MutableStateFlow<String?>(null)
    /** Le guidage en voiture mis en pause : le téléphone a quitté la voiture (croquis 144, n° 3) ; il reprendra au retour. */
    val horsVoiture = MutableStateFlow(false)
    val nomDestination = MutableStateFlow("")
    /** Arrivé à destination : montré jusqu'à « Terminer » ; null sinon. */
    val arrivee = MutableStateFlow<ArriveeVue?>(null)
    /** Croquis 157 : la route suivie en voiture (« Sur le trajet » cherche le long d'elle) ; null hors guidage en voiture. */
    val trace = MutableStateFlow<List<work.igor.commun.explorer.PointGeo>?>(null)
    /** Retour pendant le guidage : « Arrêter le guidage ? » est demandé (ExplorerEtat.retour). */
    val confirmeArret = MutableStateFlow(false)
    /** Un autoradio reçoit le guidage (PublicationGuidage) : il affiche et il parle ; sur le socle, le téléphone ne montre que la carte. */
    val autoradioEcoute = MutableStateFlow(false)
    /**
     * Un appui long sur l'écran déporté (PublicationGuidage.appuiLong) : la vignette « Itinéraire jusqu'ici », ou
     * « Ajouter une étape » quand un itinéraire existe ; null : pas de vignette.
     */
    val appuiDeporte = MutableStateFlow<AppuiDeporte?>(null)
    /** Le bouton de la vignette ; posé par PublicationGuidage. */
    internal var prendsAppuiDeporte: () -> Unit = {}
    /** La fenêtre de jonction ouverte (FenetreJonction) : la même pour la trame de l'autoradio et le zoom de la carte. */
    val jonction = MutableStateFlow<work.igor.commun.guidage.JonctionOuverte?>(null)

    /** « Partir à l'heure » (sensor.igor_prochain_depart), hors guidage ; [departFerme] : l'heure de départ refusée. */
    val depart = MutableStateFlow<ProchainDepart?>(null)
    val departFerme = MutableStateFlow<Long?>(null)
    /** Où est la voiture (car/parked), sur la carte du téléphone. */
    val voitureGaree = MutableStateFlow<VoitureGaree?>(null)

    /** « Itinéraire jusqu'ici » ou « Ajouter une étape », touché sur la vignette de l'écran déporté. */
    fun prendsAppui() = prendsAppuiDeporte()
    /** « Annuler » sur la vignette de l'écran déporté. */
    fun fermeAppui() { appuiDeporte.value = null }

    /** « Continuer » : la question s'en va, le guidage continue. */
    fun continueLeGuidage() { confirmeArret.value = false }

    fun fermeDepart() { departFerme.value = depart.value?.partirA; depart.value = null }
    fun fermeParkings() { parkings.value = emptyList() }
    fun fermePause() { pause.value = null }
}

/** La voix du guidage (onglet « Voix ») : tout, les alertes, muette, et qui parle (Igor ou le téléphone) ; gardés par le moteur. */
class EtatVoix {
    val mode = MutableStateFlow(ModeVoix.TOUT)
    /** Gardé pour la compatibilité du socle : vrai sauf en « Muet ». */
    val active = MutableStateFlow(true)

    internal val _essais = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val essais: SharedFlow<Unit> = _essais

    /** Où en est « Essayer la voix » (null : rien à dire) : l'onglet « Voix » le montre, surtout quand la voix ne peut pas parler. */
    val essai = MutableStateFlow<EssaiVoix?>(null)

    /** Qui doit parler : la voix d'Igor (le site) ou celle du téléphone ; gardé par le moteur. */
    val choix = MutableStateFlow(ChoixVoix.IGOR)
    /** Pourquoi le téléphone parle à la place d'Igor (null : la voix d'Igor est essayée) ; écrit par le parleur. */
    val refus = MutableStateFlow<RefusVoix?>(null)

    fun choisisVoix(c: ChoixVoix) { choix.value = c; essai.value = null }

    fun choisis(m: ModeVoix) { mode.value = m; active.value = m != ModeVoix.MUET; essai.value = null }
    fun suivant() = choisis(mode.value.suivant())
    /** « Essayer la voix » : une phrase dite ; en « Muet », on dit pourquoi rien ne s'entend. */
    fun essaie() {
        if (mode.value == ModeVoix.MUET) { essai.value = EssaiVoix.Echec(EN_MUET); return }
        // Personne n'écoute (le moteur du guidage n'est pas lancé : appareil non appairé) : on le dit au lieu de ne rien faire.
        if (_essais.subscriptionCount.value == 0) { essai.value = EssaiVoix.Echec(SANS_MOTEUR); return }
        essai.value = EssaiVoix.Prepare
        _essais.tryEmit(Unit)
    }

    companion object {
        const val PHRASE = "Dans 300 mètres, tournez à droite."
        const val EN_MUET = "La voix est sur « Muet » : choisissez « Tout » ou « Alertes » pour l'essayer."
        const val SANS_MOTEUR = "La voix n'est pas prête : la carte n'est pas reliée au site d'Igor."
    }
}

/** Les stations-service (onglet « Stations », croquis 59 ; inventaire § 13). */
class EtatStations {
    val carburant = MutableStateFlow(Carburant.GAZOLE)
    val tri = MutableStateFlow(TriStations.PROCHES)
    val lignes = MutableStateFlow<List<LigneStation>>(emptyList())
    val enCours = MutableStateFlow(false)
    /** Le pied de liste (« prix du ministère · 12 stations ») ou le message (« Aucune station trouvée autour. »). */
    val note = MutableStateFlow<String?>(null)
    /** La station dont on regarde les prix (le tableau « Prix »). */
    val prixDe = MutableStateFlow<LigneStation?>(null)
    internal val _demandes = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val demandes: SharedFlow<Unit> = _demandes

    /** Chercher (ou rechercher) les stations autour : à l'ouverture de l'onglet. */
    fun cherche() { _demandes.tryEmit(Unit) }
    /** Le tri et le carburant refont seulement les lignes (le moteur garde les stations reçues). */
    fun trie(t: TriStations) { tri.value = t }
    fun carburantSuivant() { carburant.value = carburant.value.suivant() }
}
