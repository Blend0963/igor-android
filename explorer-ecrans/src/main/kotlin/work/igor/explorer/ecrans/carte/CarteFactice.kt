package work.igor.explorer.ecrans.carte

import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo

/**
 * Une carte en mémoire : elle garde ce qu'on lui a demandé (pour les essais) et peut jouer l'utilisateur
 * ([touche], [glisse], [recoit]). Sert aussi de carte aux captures (FondFactice la dessine).
 */
class CarteFactice : Carte {
    /** La maquette de la ville (croquis 200), si un essai en donne une ; sinon l'écran sans elle. */
    override var bloc: work.igor.explorer.ecrans.bloc.MoteurBloc? = null
    var eclairage: Eclairage? = null; private set
    var calques: Set<Calque> = emptySet(); private set
    var vue3d: Boolean? = null; private set
    var suivi: Boolean = false; private set
    var orientation: Orientation = Orientation.ROUTE; private set
    var centre: PointGeo? = null; private set
    var cadre: List<PointGeo> = emptyList(); private set
    var marges: Pair<Int, Int> = 0 to 0; private set
    val points = mutableMapOf<Couche, List<PointCarte>>()
    val lignes = mutableMapOf<Couche, List<LigneCarte>>()
    val zones = mutableMapOf<Couche, ZoneCarte?>()
    /** Chaque appel, dans l'ordre (« lumiere JOUR », « suivi true ROUTE »…). */
    val journal = mutableListOf<String>()
    private var ecouteur: EcouteurCarte? = null

    private val monReflet = androidx.compose.runtime.mutableStateOf<RefletCarte?>(null)
    override val reflet: androidx.compose.runtime.State<RefletCarte?> get() = monReflet
    /** Le reflet du dessin de la carte factice (FondFactice le calcule une fois, pour les captures). */
    fun montreReflet(r: RefletCarte?) { monReflet.value = r }

    override fun lumiere(eclairage: Eclairage) {
        require(eclairage != Eclairage.AUTO) { "un éclairage résolu, jamais AUTO" }
        this.eclairage = eclairage; journal += "lumiere $eclairage"
    }
    var noire: Boolean = false; private set
    override fun carteNoire(oui: Boolean) { noire = oui; journal += "noire $oui" }
    var randonnee: work.igor.commun.explorer.VueRandonnee? = null; private set
    override fun randonnee(vue: work.igor.commun.explorer.VueRandonnee) { randonnee = vue; journal += "randonnee $vue" }
    override fun calques(actifs: Set<Calque>) { calques = actifs; journal += "calques ${actifs.sorted()}" }
    var satellite: Boolean = false; private set
    override fun vueSatellite(oui: Boolean) { satellite = oui; journal += "satellite $oui" }
    var sport: Boolean? = null; private set
    override fun modeSport(oui: Boolean) { sport = oui; journal += "sport $oui" }
    var pied: work.igor.commun.explorer.CameraPied? = null; private set
    var survols = 0; private set
    override fun survol(etapes: List<work.igor.commun.explorer.EtapeSurvol>) { survols++; journal += "survol ${etapes.size}"; super.survol(etapes) }
    override fun vueDuPied(c: work.igor.commun.explorer.CameraPied) { pied = c; centre = c.centre; journal += "pied ${c.cap.toInt()}" }
    override fun vue3d(oui: Boolean) { vue3d = oui; journal += "vue3d $oui" }
    override fun suivi(actif: Boolean, orientation: Orientation) { suivi = actif; this.orientation = orientation; journal += "suivi $actif $orientation" }
    var rotation: Boolean = true; private set
    override fun rotationPermise(oui: Boolean) { rotation = oui }
    override fun nord() { journal += "nord" }
    var departsSport: VueDepartsSport? = null; private set
    override fun departsSport(vue: VueDepartsSport?) { departsSport = vue; journal += "departsSport ${vue?.filtre}" }
    var zoomRecentre: Double? = null; private set
    override fun recentre(point: PointGeo, zoom: Double?) { zoomRecentre = zoom; centre = point; suivi = false; journal += "recentre"; ecouteur?.suiviCoupe() }
    override fun cadre(points: List<PointGeo>, margeDp: Int) { cadre = points; suivi = false; journal += "cadre ${points.size}"; ecouteur?.suiviCoupe() }
    var margesCadre: work.igor.commun.explorer.MargesCadre? = null; private set
    var cadreEn3d: Boolean? = null; private set
    override fun cadreTrace(points: List<PointGeo>, marges: work.igor.commun.explorer.MargesCadre, en3d: Boolean) {
        cadre = points; margesCadre = marges; cadreEn3d = en3d; suivi = false
        if (en3d) vue3d = true
        journal += "cadreTrace ${points.size}"; ecouteur?.suiviCoupe()
    }
    /** Le dernier glissement de caméra (Carte.glisseVers) : ses points et sa durée. */
    var glisse: List<PointGeo> = emptyList(); private set
    var dureeGlisse: Long? = null; private set
    override fun glisseVers(points: List<PointGeo>, marges: work.igor.commun.explorer.MargesCadre, dureeMs: Long) {
        glisse = points; dureeGlisse = dureeMs; margesCadre = marges; suivi = false
        journal += "glisseVers ${points.size} $dureeMs"; ecouteur?.suiviCoupe()
    }
    /** La dernière caméra posée d'un coup (la relecture). */
    var cameraPosee: work.igor.commun.explorer.CameraPied? = null; private set
    override fun cameraImmediate(c: work.igor.commun.explorer.CameraPied) { cameraPosee = c; centre = c.centre; suivi = false }
    /** Le réglage « animations réduites » joué par les essais. */
    var reduites = false
    override val animationsReduites: Boolean get() = reduites
    /** La caméra que la carte dit avoir (Carte.cameraActuelle), posée par les essais. */
    var camera: CameraCarte? = null
    override fun cameraActuelle(): CameraCarte? = camera
    /** Le dernier vol ou glissement vers un point (Carte.vaVers) : le point, le zoom, l'animation. */
    var vol: Triple<PointGeo, Double?, work.igor.commun.explorer.AnimationCarte>? = null; private set
    override fun vaVers(point: PointGeo, zoom: Double?, a: work.igor.commun.explorer.AnimationCarte) {
        vol = Triple(point, zoom, a); centre = point; zoomRecentre = zoom; suivi = false
        journal += "vaVers ${a.dureeMs} ${a.vol}"; ecouteur?.suiviCoupe()
    }
    /** La dernière vue rendue (Carte.rends) et son animation. */
    var rendue: Pair<CameraCarte, work.igor.commun.explorer.AnimationCarte>? = null; private set
    override fun rends(c: CameraCarte, a: work.igor.commun.explorer.AnimationCarte) {
        rendue = c to a; centre = c.centre; suivi = false; journal += "rends ${a.dureeMs}"; ecouteur?.suiviCoupe()
    }
    fun oublieRendue() { rendue = null }
    override fun marges(hautDp: Int, basDp: Int) { marges = hautDp to basDp }
    override fun points(couche: Couche, points: List<PointCarte>) { this.points[couche] = points; journal += "points $couche ${points.size}" }
    override fun lignes(couche: Couche, lignes: List<LigneCarte>) {
        this.lignes[couche] = lignes; journal += "lignes $couche ${lignes.size}"
        avancees.remove(couche)
    }

    /** Où chaque couche est rognée (Carte.avance, en mètres) ; et chaque appel, à part du [journal] (un par position). */
    val avancees = mutableMapOf<Couche, Double>()
    val journalAvance = mutableListOf<Pair<Couche, Double?>>()
    override fun avance(couche: Couche, metres: Double?) {
        if (!couche.degradee) return
        journalAvance += couche to metres
        if (metres == null) avancees.remove(couche) else avancees[couche] = metres
    }

    /** La fraction « line-progress » rognée de la ligne de [couche], comme le moteur la poserait ; 0 : entière. */
    fun fraction(couche: Couche): Double {
        val m = avancees[couche] ?: return 0.0
        val l = lignes[couche]?.firstOrNull() ?: return 0.0
        return work.igor.commun.explorer.guidage.RognageTrace(l.points).fraction(m)
    }
    override fun zone(couche: Couche, zone: ZoneCarte?) { zones[couche] = zone; journal += "zone $couche" }
    override fun ecouteur(e: EcouteurCarte?) { ecouteur = e }
    var fleche: Boolean = false; private set
    var zoomSuivi: Double? = null; private set
    override fun repere(voiture: Boolean) { fleche = voiture; journal += "repere ${if (voiture) "fleche" else "point"}" }
    override fun zoomSuivi(zoom: Double?) { zoomSuivi = zoom }
    var zoomJonction: ZoomJonction? = null; private set
    override fun zoomJonction(zoom: ZoomJonction?) { if (zoom?.cle != zoomJonction?.cle) journal += "zoomJonction ${zoom?.cle}"; zoomJonction = zoom }

    /** Ce que le fond montre de ses lieux : les familles éteintes, « en voiture », les carrés couverts par igor-geo. */
    var lieuxDuFond: Triple<Set<Famille>, Boolean, Set<String>>? = null; private set
    /** Les lieux du fond en route (trajet en voiture suivi par la caméra). */
    var enRoute: Boolean = false; private set
    override fun lieuxDuFond(eteintes: Set<Famille>, enVoiture: Boolean, couverts: Set<String>, enRoute: Boolean) {
        lieuxDuFond = Triple(eteintes, enVoiture, couverts)
        this.enRoute = enRoute
        journal += "lieuxDuFond ${eteintes.map { it.cle }.sorted()} voiture=$enVoiture couverts=${couverts.size}"
    }

    /**
     * Les lieux que le fond « connaît » (à poser dans un essai) ; [lieuxAutour] rend ceux qui sont dans le rayon et
     * passent le filtre, 150 au plus, comme Mapbox (CarteMapbox).
     */
    var lieuxDuMoteur: List<Lieu> = emptyList()
    val demandesAutour = mutableListOf<Pair<PointGeo, Int>>()
    override suspend fun lieuxAutour(centre: PointGeo, rayonM: Int, filtre: (Lieu) -> Boolean): List<Lieu> {
        demandesAutour += centre to rayonM
        return lieuxDuMoteur.filter { work.igor.commun.explorer.Distance.metres(centre, it.position) <= rayonM && filtre(it) }.take(150)
    }

    /** Les routes que le fond « connaît » (à poser dans un essai) ; et la dernière position calée donnée au repère. */
    var routesDuMoteur: List<work.igor.commun.explorer.guidage.RouteProche> = emptyList()
    var positionCalee: PositionCarte? = null; private set
    override suspend fun routesAutour(centre: PointGeo, rayonM: Int) = routesDuMoteur
    override fun positionCalee(p: PositionCarte?) { positionCalee = p }

    // L'utilisateur, joué.
    fun touche(couche: Couche, id: String) = ecouteur?.pointTouche(couche, id)
    fun toucheCarte(p: PointGeo) = ecouteur?.carteTouchee(p)
    fun toucheLieu(l: Lieu) = ecouteur?.lieuTouche(l)
    fun appuieLongtemps(p: PointGeo) = ecouteur?.appuiLong(p)
    fun glisse(camera: CameraCarte = CameraCarte(PointGeo(48.85, 2.35), 15.0, 0.0, 0.0)) { suivi = false; ecouteur?.cameraBougee(camera, true) }
    fun recoit(p: PositionCarte) = ecouteur?.position(p)
}
