package work.igor.explorer.ecrans.carte

import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo

/**
 * La carte du moteur du guidage, qui vit plus longtemps que l'écran (SessionGuidage) : elle transmet tout à la carte
 * de l'écran quand il y en a une ([attache]) ; sans elle, elle garde ce que le guidage dessine (points, lignes, zones
 * de chaque couche, le repère, le zoom du suivi) et le redonne à la prochaine carte attachée. Les gestes de caméra
 * (cadre, recentre, nord…) faits sans carte sont perdus : la carte rouverte suit la voiture.
 *
 * Comme toute Carte : appelée sur le fil principal.
 */
class CarteRelais : Carte {
    private var vers: Carte? = null
    // La carte attachée, vue par Compose : le reflet suit celle de l'écran.
    private val versVue = androidx.compose.runtime.mutableStateOf<Carte?>(null)
    override val reflet: androidx.compose.runtime.State<RefletCarte?> = androidx.compose.runtime.derivedStateOf { versVue.value?.reflet?.value }
    override val bloc: work.igor.explorer.ecrans.bloc.MoteurBloc? get() = versVue.value?.bloc
    private val points = mutableMapOf<Couche, List<PointCarte>>()
    private val lignes = mutableMapOf<Couche, List<LigneCarte>>()
    private val zones = mutableMapOf<Couche, ZoneCarte?>()
    private var fleche: Boolean? = null
    private var zoom: Double? = null
    private var zoomDonne = false

    /** La carte de l'écran, si elle est là. */
    val attachee: Carte? get() = vers

    /** Une carte arrive (l'écran s'ouvre) : elle reçoit tout ce que le guidage a dessiné, puis la suite. */
    fun attache(c: Carte) {
        vers = c; versVue.value = c
        points.forEach { (k, v) -> if (v.isNotEmpty()) c.points(k, v) }
        lignes.forEach { (k, v) -> if (v.isNotEmpty()) c.lignes(k, v) }
        avancees.forEach { (k, m) -> c.avance(k, m) }
        zones.forEach { (k, v) -> if (v != null) c.zone(k, v) }
        fleche?.let { c.repere(it) }
        if (zoomDonne) c.zoomSuivi(zoom)
        if (pointBas) c.pointBas(true)
        if (!rotationPermise) c.rotationPermise(false)
    }

    /** La carte s'en va (l'écran se ferme) ; une autre déjà attachée reste. */
    fun detache(c: Carte) { if (vers === c) { vers = null; versVue.value = null } }

    override fun points(couche: Couche, points: List<PointCarte>) { this.points[couche] = points; vers?.points(couche, points) }
    override fun lignes(couche: Couche, lignes: List<LigneCarte>) { this.lignes[couche] = lignes; avancees.remove(couche); vers?.lignes(couche, lignes) }
    private val avancees = mutableMapOf<Couche, Double>()
    override fun avance(couche: Couche, metres: Double?) {
        if (metres == null) avancees.remove(couche) else avancees[couche] = metres
        vers?.avance(couche, metres)
    }
    override fun zone(couche: Couche, zone: ZoneCarte?) { zones[couche] = zone; vers?.zone(couche, zone) }
    override fun repere(voiture: Boolean) { fleche = voiture; vers?.repere(voiture) }
    override fun zoomSuivi(zoom: Double?) { this.zoom = zoom; zoomDonne = true; vers?.zoomSuivi(zoom) }

    override fun lumiere(eclairage: Eclairage) { vers?.lumiere(eclairage) }
    override fun carteNoire(oui: Boolean) { vers?.carteNoire(oui) }
    override fun calques(actifs: Set<Calque>) { vers?.calques(actifs) }
    override fun vueSatellite(oui: Boolean) { vers?.vueSatellite(oui) }
    override fun vue3d(oui: Boolean) { vers?.vue3d(oui) }
    override fun modeSport(oui: Boolean) { vers?.modeSport(oui) }
    override fun suivi(actif: Boolean, orientation: Orientation) { vers?.suivi(actif, orientation) }
    private var rotationPermise = true
    override fun rotationPermise(oui: Boolean) { rotationPermise = oui; vers?.rotationPermise(oui) }
    private var pointBas = false
    override fun pointBas(oui: Boolean) { pointBas = oui; vers?.pointBas(oui) }
    override fun nord() { vers?.nord() }
    override fun recentre(point: PointGeo, zoom: Double?) { vers?.recentre(point, zoom) }
    override fun cadre(points: List<PointGeo>, margeDp: Int) { vers?.cadre(points, margeDp) }
    override fun cadreTrace(points: List<PointGeo>, marges: work.igor.commun.explorer.MargesCadre, en3d: Boolean) { vers?.cadreTrace(points, marges, en3d) }
    override fun glisseVers(points: List<PointGeo>, marges: work.igor.commun.explorer.MargesCadre, dureeMs: Long) { vers?.glisseVers(points, marges, dureeMs) }
    override fun cameraImmediate(c: work.igor.commun.explorer.CameraPied) { vers?.cameraImmediate(c) }
    override val animationsReduites: Boolean get() = vers?.animationsReduites ?: false
    override fun cameraActuelle(): CameraCarte? = vers?.cameraActuelle()
    override fun vaVers(point: PointGeo, zoom: Double?, a: work.igor.commun.explorer.AnimationCarte) { vers?.vaVers(point, zoom, a) }
    override fun rends(c: CameraCarte, a: work.igor.commun.explorer.AnimationCarte) { vers?.rends(c, a) }
    override fun marges(hautDp: Int, basDp: Int) { vers?.marges(hautDp, basDp) }
    override fun ecouteur(e: EcouteurCarte?) { vers?.ecouteur(e) }
    override fun lieuxDuFond(eteintes: Set<Famille>, enVoiture: Boolean, couverts: Set<String>, enRoute: Boolean) { vers?.lieuxDuFond(eteintes, enVoiture, couverts, enRoute) }
    override suspend fun lieuxAutour(centre: PointGeo, rayonM: Int, filtre: (Lieu) -> Boolean): List<Lieu> = vers?.lieuxAutour(centre, rayonM, filtre).orEmpty()
    override suspend fun routesAutour(centre: PointGeo, rayonM: Int) = vers?.routesAutour(centre, rayonM).orEmpty()
    override fun positionCalee(p: PositionCarte?) { vers?.positionCalee(p) }
}
