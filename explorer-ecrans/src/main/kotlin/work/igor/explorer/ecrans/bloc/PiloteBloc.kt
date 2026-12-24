package work.igor.explorer.ecrans.bloc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.FiltreTransports
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.ModeTransport
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.bloc.CameraBloc
import work.igor.commun.explorer.bloc.FamilleBloc
import work.igor.commun.explorer.bloc.FormeBloc
import work.igor.commun.explorer.bloc.FormeTelephone
import work.igor.commun.explorer.bloc.MargesVue
import work.igor.commun.explorer.bloc.OuRegarde
import work.igor.commun.explorer.bloc.ReperesBloc
import work.igor.commun.explorer.bloc.SceneBloc
import work.igor.commun.explorer.bloc.VolBloc

/** Un nom posé sur la carte : un lieu ([lieu]), ou un quartier, une ville où descendre ([descend] : le zoom) ; [but] : la destination, cerclée. */
data class NomPose(val nom: String, val position: PointGeo, val lieu: Lieu? = null, val descend: Double? = null, val but: Boolean = false)

/**
 * Le bloc de ville en marche (croquis 200) : il avance [CameraBloc] image par image tant que quelque chose bouge, vole où
 * on le lui demande, et choisit au repos les lieux et les noms à montrer. Rien ne bouge : aucune image n'est demandée.
 *
 * [vis] tourne tant que l'écran est là, avec les images de Compose ; les essais appellent [image] eux-mêmes.
 */
class PiloteBloc(private val moteur: MoteurBloc, private val animer: () -> Boolean = { true }) : EcouteurBloc {
    val camera = CameraBloc(animer)

    // --- ce que l'écran lit ---
    /** De 0 (volet sorti) à 1 (rangé), en marche. */
    var part by mutableDoubleStateOf(0.0); private set
    var forme by mutableStateOf(FormeBloc(0.0, 0.0)); private set
    var voile by mutableDoubleStateOf(0.0); private set
    /** Le volet est rangé (ou s'y rend). */
    var ville by mutableStateOf(false); private set
    var deuxD by mutableStateOf(false); private set
    /** Le volet est monté : plus de lieux d'un coup, sous les boutons de la carte (croquis 211). */
    var monte by mutableStateOf(false); private set
    /** Le doigt tient le volet entre posé et monté : de combien (dp, vers le bas) ; null : il ne le tient pas. */
    var leve by mutableStateOf<Double?>(null); private set
    var scene by mutableStateOf(SceneBloc.EXPLORER); private set
    var famille by mutableStateOf(FamilleBloc.A_VOIR); private set
    var choisi by mutableStateOf<Lieu?>(null); private set
    var noms by mutableStateOf<List<NomPose>>(emptyList()); private set
    /** Faux pendant qu'on change nettement de hauteur : les noms s'effacent avant de changer. */
    var nomsVisibles by mutableStateOf(true); private set
    var ou by mutableStateOf<OuRegarde?>(null); private set
    var proches by mutableStateOf<List<Lieu>>(emptyList()); private set
    /** On regarde de trop haut pour montrer des lieux. */
    var deHaut by mutableStateOf(false); private set
    val vue get() = moteur.vue

    /** Le bloc range ou sort son volet de lui-même (le doigt, un pincement) : l'écran ferme alors ce qu'il montre. */
    var surRange: (Boolean) -> Unit = {}
    /** Le lieu ou le nom touché emmène la carte : elle ne suit plus la position. */
    var surDepart: () -> Unit = {}
    /** Un nom posé sur la carte est touché. */
    var surNom: (NomPose) -> Unit = {}
    /** Les familles qui ont quelque chose à montrer (les cases de « Lieux »). */
    var familles by mutableStateOf(FamilleBloc.entries.toList()); private set

    private var arrivee: NomPose? = null
    private var position: PointGeo? = null
    private var suivi = false
    private var cadreVoulu: List<PointGeo>? = null
    /** Où la carte vole, et à quel zoom : une fiche qui s'ouvre sur ce même point garde ce zoom (celui d'une ville, d'une rue). */
    private var visee: Pair<PointGeo, Double>? = null
    private var bouts: List<NomPose> = emptyList()

    private class Vol(val v: VolBloc) { var debut = -1L }
    private var vol: Vol? = null
    /** Reculer au-delà du seuil : le bloc s'ouvre d'abord, puis la carte part. */
    private var attend: Pair<Long, () -> Unit>? = null
    private var doigts = false
    private var autreA = -1000L
    private var maintenant = 0L
    private var zoomNoms = 0.0
    private var place = false
    private var dernier: AspectBloc? = null
    private var eclaires: List<PointGeo> = emptyList()
    private var couleur = Triple(0, 0, 0)
    private var toutLieux: List<Lieu> = emptyList()
    private var deLaCarte: List<Lieu> = emptyList()
    private var deGeo: List<Lieu> = emptyList()
    private var eteintes: Set<Famille> = emptySet()
    private var modes: Set<ModeTransport> = FiltreTransports.TOUT
    /** Où sont les noms à l'écran (dp : gauche, haut, droite, bas), notés quand ils se placent. */
    private val boites = HashMap<NomPose, DoubleArray>()

    private val reveils = Channel<Unit>(Channel.CONFLATED)
    private var portee: CoroutineScope? = null
    private var repos: Job? = null
    private fun reveille() { reveils.trySend(Unit) }

    /** Tourne tant que l'écran est là. [prochaine] attend l'image suivante et donne son heure (ms). */
    suspend fun vis(prochaine: suspend () -> Long) = coroutineScope {
        portee = this
        moteur.ecouteur(this@PiloteBloc)
        try {
            reveille()
            for (u in reveils) { while (image(prochaine())) { /* une image de plus */ }; repos() }
        } finally { moteur.ecouteur(null); portee = null }
    }

    /** Une image à l'heure [t]. Vrai : une autre est utile. */
    fun image(t: Long): Boolean {
        maintenant = t
        val v = moteur.lis() ?: return false
        if (!place) { place = true; camera.pose(v.zoom); if (!enRoute) moteur.pose(pente = camera.pente, marges = camera.marges()) }
        camera.largeur = v.largeur; camera.hauteur = v.hauteur
        attend?.let { (a, f) -> if (t >= a) { attend = null; f() } }
        var encore: Boolean
        val enVol = vol
        if (enVol != null) {
            if (enVol.debut < 0) enVol.debut = t
            val p = enVol.v.a(if (animer()) t - enVol.debut else enVol.v.dureeMs)
            val r = camera.corrige(p.zoom, p.cap, t)
            moteur.pose(p.centre, r.zoom ?: p.zoom, r.cap ?: p.cap, r.pente, p.marges)
            encore = true
            if (!animer() || t - enVol.debut >= enVol.v.dureeMs) { vol = null; visee = null }
        } else if (enRoute) {
            encore = camera.pas(v.zoom, t, false).encore
        } else if (doigts || t - autreA < 120) {
            val r = camera.corrige(v.zoom, v.cap, t)
            if (abs(r.pente - v.pente) > 0.02 || r.zoom != null || r.cap != null) moteur.pose(zoom = r.zoom, cap = r.cap, pente = r.pente)
            encore = true
        } else {
            val avant = camera.part
            val p = camera.pas(v.zoom, t, true)
            val bouge = abs(camera.part - avant) > 1e-4
            if (bouge || p.plusZoom != 0.0 || abs(p.pente - v.pente) > 0.02) moteur.pose(zoom = if (p.plusZoom != 0.0) v.zoom + p.plusZoom else null, pente = p.pente, marges = if (bouge) p.marges else null)
            encore = p.encore
        }
        if (abs(part - camera.part) > 1e-5) part = camera.part
        if (abs(voile - camera.voile) > 1e-4) voile = camera.voile
        forme = camera.formeBloc()
        if (scene == SceneBloc.EXPLORER && nomsVisibles && abs(v.zoom - zoomNoms) > 0.9) { nomsVisibles = false; eclaires = emptyList() }
        eclaire()
        return encore || attend != null
    }

    private val enRoute get() = scene == SceneBloc.GUIDAGE

    private fun eclaire() {
        val a = AspectBloc(forme, eclaires, couleur.first, couleur.second, couleur.third)
        if (a != dernier) { dernier = a; moteur.aspect(a) }
    }

    // --- les ordres de l'écran ---

    fun telephone(f: FormeTelephone) { if (camera.forme != f) { camera.forme = f; recadre(); reveille() } }
    fun basItineraire(dp: Double) { if (abs(camera.basItineraire - dp) > 1) { camera.basItineraire = dp; cadreVoulu?.let { cadre(it) } } }

    private var recadrageDu = false
    /** Le volet s'est ajusté à ce qu'il porte ([dp], barre comprise) : le bloc se recentre dans la place, une fois la carte tranquille. */
    fun basVolet(dp: Double) {
        val avant = camera.basVolet; camera.basVolet = dp
        if (abs(camera.basVolet - avant) < 4) { camera.basVolet = avant; return }
        if (scene != SceneBloc.EXPLORER || ville || camera.forme != FormeTelephone.PLIE) return
        if (vol != null || attend != null || doigts || camera.tirage != null) recadrageDu = true else recadre()
    }

    fun scene(s: SceneBloc) {
        if (s == scene) return
        val avant = scene
        scene = s; camera.scene = s; vol = null; attend = null
        // Le guidage part en 3D, comme toujours ; son bouton 2D est celui de la carte (l'inclinaison du suivi).
        if (s == SceneBloc.GUIDAGE) { deuxD = false; camera.mode2D(false) }
        eclaires = emptyList(); noms = emptyList(); nomsVisibles = true
        moteur.margesEnRoute(if (s == SceneBloc.GUIDAGE) margesGuidage() else null)
        if (s == SceneBloc.EXPLORER) {
            cadreVoulu = null; bouts = emptyList()
            // Retour au bloc : la carte se redresse autour du lieu choisi, ou de vous.
            val f = arrivee
            if (f != null) vole(f.position, CameraBloc.ZOOMS[0] + 0.3, if (deuxD) 0.0 else CameraBloc.CAP, 2200)
            else (choisi?.position ?: position ?: moteur.lis()?.centre)?.let { vole(it, CameraBloc.ZOOMS[0] + rab, if (deuxD) 0.0 else CameraBloc.CAP, 1800) }
        } else if (avant == SceneBloc.EXPLORER && s == SceneBloc.ITINERAIRE) cadreVoulu?.let { cadre(it) }
        reveille()
    }

    /** Arrivé : le bloc se referme autour de la destination, seule nommée ; null : la carte libre. */
    fun arrive(n: NomPose?) {
        if (n == arrivee) return
        arrivee = n
        if (scene == SceneBloc.EXPLORER) { if (n != null) vole(n.position, CameraBloc.ZOOMS[0] + 0.3, if (deuxD) 0.0 else CameraBloc.CAP, 2200) else nomme(); reveille() }
    }

    /** Ce que le système prend en haut et en bas de plus que sur le croquis (dp). */
    fun encarts(haut: Double, bas: Double) {
        if (haut == camera.encartHaut && bas == camera.encartBas) return
        camera.encartHaut = haut; camera.encartBas = bas; recadre(); reveille()
    }

    private fun margesGuidage() = (if (camera.forme == FormeTelephone.DEPLIE) MargesVue(300.0, 0.0, 0.0, CameraBloc.COLONNE) else MargesVue(330.0, 40.0, 0.0, 0.0))
        .let { it.copy(haut = it.haut + camera.encartHaut, bas = it.bas + camera.encartBas) }
    private val rab get() = if (ville) CameraBloc.PLUS_PRES else 0.0

    /** Le volet se range ([oui]) ou se sort ; le bloc s'ouvre et se referme avec lui. */
    fun range(oui: Boolean) {
        camera.tirage = null; monte = false; leve = null
        if (ville != oui) { ville = oui; camera.ville = oui; surRange(oui) }
        reveille()
    }

    /** Le volet monte ([oui]) ou se repose ; le bloc, derrière, ne bouge pas. */
    fun monte(oui: Boolean) { monte = oui; leve = null }
    /** Le doigt mène le volet entre ses deux hauteurs, [dp] depuis là où il l'a pris. */
    fun leve(dp: Double) { leve = dp }
    /** Il le lâche : monté dès qu'on l'a nettement tiré, reposé de même. */
    fun leveFini(dp: Double) = monte(if (monte) dp < 46 else dp < -23)

    /** Le doigt tient le volet, [p] de 0 (sorti) à 1 (rangé). */
    fun tire(p: Double) { vol = null; camera.tirage = p.coerceIn(0.0, 1.0); reveille() }
    /** Le doigt le lâche, à [vitesse] part par milliseconde. */
    fun lache(vitesse: Double) { val p = camera.tirage ?: return; range(CameraBloc.lache(p, vitesse)) }

    /** Les lieux d'igor-geo autour de la vue : ils complètent ceux de la carte, sans doublon. */
    fun complete(l: List<Lieu>) { if (l != deGeo) { deGeo = l; relit() } }

    /** Les cases de « Lieux » : une famille éteinte n'a plus ni puce, ni nom, ni lumière, ni ligne. */
    fun allume(eteintes: Set<Famille>, modes: Set<ModeTransport>) {
        if (eteintes == this.eteintes && modes == this.modes) return
        this.eteintes = eteintes; this.modes = modes
        familles = FamilleBloc.entries.filter { it.allumee(eteintes) }
        if (famille !in familles) familles.firstOrNull()?.let { famille = it }
        relit()
    }

    private fun relit() {
        reunis()
        // Pendant un vol ou un geste, le repos les nommera.
        if (scene == SceneBloc.EXPLORER && vol == null && !doigts) { nomme(); reveille() }
    }
    private fun reunis() { toutLieux = ReperesBloc.reunis(deLaCarte, deGeo).filter { ReperesBloc.allume(it, eteintes, modes) } }

    fun boite(n: NomPose, gauche: Double, haut: Double, droite: Double, bas: Double) { boites[n] = doubleArrayOf(gauche, haut, droite, bas) }

    /** Le nom touché, celui de devant s'ils se chevauchent. La carte garde le doigt : on peut la glisser depuis un nom. */
    override fun touche(x: Double, y: Double): Boolean {
        val n = noms.filter { n -> montre(n) && boites[n]?.let { b -> x >= b[0] - MARGE_NOM && x <= b[2] + MARGE_NOM && y >= b[1] - MARGE_NOM && y <= b[3] + MARGE_NOM } == true }.maxByOrNull { boites[it]!![3] } ?: return false
        surNom(n); return true
    }

    fun famille(f: FamilleBloc) { famille = f; nomme(); reveille() }

    /** Le lieu dont la fiche est ouverte ; null : fermée. */
    fun choisit(l: Lieu?) {
        if (l == choisi) return
        val avant = choisi
        choisi = l; camera.fiche = l != null
        if (scene != SceneBloc.EXPLORER) return
        if (l != null) {
            FamilleBloc.de(l)?.let { famille = it }
            surDepart()
            val deja = visee?.takeIf { Distance.metres(it.first, l.position) < 60 }?.second
            vole(l.position, deja ?: maxOf(CameraBloc.ZOOM_LIEU + rab, moteur.lis()?.zoom ?: 0.0), null, 1300)
        } else if (avant != null) { nomme(); recadre() }
    }

    fun position(p: PointGeo?) {
        val avant = position
        position = p
        if (p == null || scene != SceneBloc.EXPLORER) return
        if (suivi && avant == null) { vol = null; moteur.pose(centre = p, zoom = CameraBloc.ZOOMS[0] + rab, cap = CameraBloc.CAP); reveille() }
        else if (suivi && vol == null && !doigts && moteur.lis()?.let { Distance.metres(it.centre, p) > 12 } == true) vole(p, moteur.lis()!!.zoom, null, 900, saute = false)
    }

    /** « Quartier », « Ville », « Pays », « La Terre ». */
    fun echelle(i: Int) {
        val v = moteur.lis() ?: return
        val p = position
        val centre = if (i == 0 && p != null && Distance.metres(v.centre, p) > 2300 && v.zoom < ReperesBloc.ZOOM_LIEUX) p else v.centre
        surDepart()
        vole(centre, CameraBloc.ZOOMS[i], if (deuxD || i > 1) 0.0 else CameraBloc.CAP, if (i > 2) 3800 else 2400)
    }

    fun touche(n: NomPose) {
        surDepart()
        n.descend?.let { vole(n.position, it, null, 2400) }
    }

    /** Le départ et l'arrivée de l'itinéraire, nommés sur la carte. */
    fun bouts(l: List<NomPose>) { bouts = l; if (scene == SceneBloc.ITINERAIRE) { nomme(); reveille() } }

    /** En route : la flèche et la prochaine manœuvre éclairent un peu la rue. */
    fun eclaireRoute(ici: PointGeo?, prochaine: PointGeo?) { if (enRoute) { couleur = Triple(10, 48, 64); eclaires = listOfNotNull(ici, prochaine); eclaire() } }

    /** Ce nom se montre-t-il maintenant ? Son point est sur le bloc et dans la place libre. */
    fun montre(n: NomPose): Boolean = moteur.vue.value?.let { v -> nomsVisibles && camera.montre(v, n.position, if (n.lieu != null && n.lieu == choisi) 1.0 else .97) } == true
    fun surLeCarre(p: PointGeo): Boolean = moteur.vue.value?.let { camera.surLeCarre(it, p) } == true

    fun bascule2D() = vue3d(deuxD)

    fun recadre(ms: Long = 500) {
        if (scene == SceneBloc.ITINERAIRE) { cadreVoulu?.let { cadre(it) }; return }
        if (enRoute) { moteur.margesEnRoute(margesGuidage()); return }
        val v = moteur.lis() ?: return
        if (vol == null && camera.tirage == null && v.marges != but()) vole(v.centre, v.zoom, v.cap, ms, saute = false)
    }

    private fun but() = camera.marges(if (ville) 1.0 else 0.0)

    private fun vole(centre: PointGeo, zoom: Double, cap: Double?, ms: Long, saute: Boolean = true) {
        val v = moteur.lis() ?: return
        visee = centre to zoom
        val dirige = cap ?: if (deuxD || zoom < 6) 0.0 else v.cap.takeIf { abs(it) > 0.01 } ?: CameraBloc.CAP
        // Un vol arrive déjà à la bonne échelle quand les hauteurs de là-bas sont connues ; sinon le repos s'en charge.
        val juste = if (saute && !ville) zoom + kotlin.math.log2(camera.mesure(v.copy(centre = centre, zoom = zoom, cap = dirige, pente = if (deuxD) 0.0 else CameraBloc.PENTE, marges = but()), hauts, nue = true)) else zoom
        fun part() { moteur.lis()?.let { vol = Vol(VolBloc(it, centre, juste, dirige, but(), ms, saute)) } }
        if (camera.part(zoom, v.zoom)) {
            camera.mode2D(true)
            attend = maintenant + CameraBloc.OUVRE_MS + 30 to { camera.mode2D(deuxD); camera.part(zoom, v.zoom); part() }
        } else part()
        reveille()
    }

    // --- ce que la carte raconte ---

    override fun cameraBougee() { if (vol == null) { autreA = maintenant; reveille() } }

    override fun doigt(d: DoigtBloc) {
        when (d) {
            DoigtBloc.GLISSE -> { doigts = true; vol = null; camera.glisse() }
            DoigtBloc.PINCE -> { doigts = true; vol = null; camera.pince() }
            // La carte ne touche jamais au volet : lui seul mène du bloc au plein écran, et retour (24 décembre 2026).
            DoigtBloc.LACHE -> { doigts = false; autreA = maintenant; }
        }
        if (attend != null) { attend = null; camera.mode2D(deuxD) }
        reveille()
    }

    override fun suis() {
        suivi = true
        val p = position ?: return
        if (scene == SceneBloc.EXPLORER) vole(p, CameraBloc.ZOOMS[0] + rab, if (deuxD) 0.0 else CameraBloc.CAP, 1600)
        else if (scene == SceneBloc.ITINERAIRE) cadreVoulu?.let { cadre(it) }
    }
    /** La carte ne suit plus la position. */
    fun lacheSuivi() { suivi = false }

    override fun nord() { val v = moteur.lis() ?: return; if (!enRoute) vole(v.centre, v.zoom, 0.0, 500, saute = false) }

    override fun vue3d(oui: Boolean) {
        deuxD = !oui; camera.mode2D(!oui)
        val v = moteur.lis()
        if (scene == SceneBloc.EXPLORER && v != null && v.zoom > 6.2) vole(v.centre, v.zoom, if (oui) CameraBloc.CAP else 0.0, 800, saute = false)
        reveille()
    }

    override fun va(point: PointGeo, zoom: Double?) { if (!enRoute) { suivi = false; vole(point, zoom ?: maxOf(CameraBloc.ZOOM_LIEU + rab, moteur.lis()?.zoom ?: 0.0), null, 1300) } }

    override fun cadre(points: List<PointGeo>) {
        cadreVoulu = points
        if (enRoute) return
        val (c, z) = CameraBloc.cadre(points, camera.zone()) ?: return
        suivi = false
        vole(c, z, 0.0, 1300, saute = false)
    }

    override fun repos() {
        repos?.cancel()
        repos = portee?.launch {
            delay(60)
            if (vol != null || doigts || scene == SceneBloc.GUIDAGE) return@launch
            if (recadrageDu) { recadrageDu = false; if (scene == SceneBloc.EXPLORER && !ville) recadre() }
            deLaCarte = moteur.lieux(); reunis()
            nomme(moteur.noms())
            // Un monument plus haut que la place libre : la ville recule juste assez, une fois la carte posée.
            if (scene == SceneBloc.EXPLORER && !ville) {
                hauts = moteur.hauts()
                if (vol == null && !doigts && !ville && scene == SceneBloc.EXPLORER) moteur.lis()?.let { val avant = camera.reculVoulu; if (camera.mesure(it, hauts) != avant) reveille() }
            }
        }
    }

    private var hauts: List<work.igor.commun.explorer.bloc.HautBloc> = emptyList()
    private var nomsCarte: List<work.igor.commun.explorer.bloc.NomCarte> = emptyList()

    private fun nomme(lus: List<work.igor.commun.explorer.bloc.NomCarte> = nomsCarte) {
        val v = moteur.lis() ?: return
        nomsCarte = lus; zoomNoms = v.zoom; nomsVisibles = true
        if (scene == SceneBloc.ITINERAIRE) { noms = bouts; couleur = CYAN; eclaires = bouts.map { it.position }; eclaire(); return }
        if (scene != SceneBloc.EXPLORER) return
        arrivee?.let { noms = listOf(it); couleur = CYAN; eclaires = listOf(it.position); eclaire(); return }
        ou = ReperesBloc.ou(v.zoom, v.centre, lus)
        deHaut = v.zoom < ReperesBloc.ZOOM_LIEUX
        if (deHaut) {
            val z = if (v.zoom > 10) CameraBloc.ZOOMS[0] else CameraBloc.ZOOMS[1]
            noms = ReperesBloc.deHaut(lus, v) { camera.montre(v, it, .9) }.map { NomPose(it.nom, it.position, descend = z) }
            // La liste reste celle du quartier que l'on quitte (croquis 200, déplié) ; aucune : rien.
            couleur = DE_HAUT
        } else {
            val c = choisi
            noms = ReperesBloc.lieux(toutLieux, famille, c, v) { camera.montre(v, it, if (it == c?.position) 1.0 else .94) }.map { NomPose(it.nom, it.position, it) }
            couleur = Triple(famille.rouge, famille.vert, famille.bleu)
            // Ceux d'où l'on regarde, rangés comme la distance écrite à côté : depuis soi.
            proches = ReperesBloc.proches(toutLieux, famille, v.centre, 10, c).let { l -> position?.let { p -> l.sortedBy { Distance.metres(it.position, p) } } ?: l }
        }
        eclaires = noms.map { it.position }
        boites.keys.retainAll(noms.toSet())
        eclaire()
    }

    companion object {
        val CYAN = Triple(37, 169, 220)
        val DE_HAUT = Triple(255, 190, 110)
        /** Un doigt est moins précis qu'un nom de 30 dp de haut. */
        private const val MARGE_NOM = 6.0
    }
}
