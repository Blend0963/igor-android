package work.igor.explorer.ecrans.sport.appli

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.CoroutineScope
import work.igor.commun.explorer.PointGeo
import work.igor.commun.sport.OngletSport
import work.igor.commun.sport.montagne.TraceVue
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.sport.montagne.EtatMontagne
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.theme.animationsReduites

/** Ce qui passe devant tout : une feuille à la fois. */
enum class DessusSport { RIEN, LEGENDE, OPTIONS, FILTRES }

/** Ce que l'on regarde sur la montagne (croquis 207), page par page ; toucher une seconde fois ouvre. Rien n'est gardé. */
class RegardSport(placeDonnee: PlaceVolet? = null) {
    var place by mutableStateOf(placeDonnee ?: PlaceVolet.POSE)
    /** Ce que le volet de la carte a suivi en dernier ; [entree] change à chaque page ouverte. */
    private var suivi: String? = if (placeDonnee == null) JAMAIS else GARDE
    var entree by mutableIntStateOf(0)
        private set
    /** Jusqu'où va ce qui compte dans la fiche (dp) : le volet posé s'arrête là. */
    var coupe by mutableStateOf<Float?>(null)
    var dessus by mutableStateOf(DessusSport.RIEN)
    /** Ce qui est regardé : une séance de la liste, un départ « Près de vous », une sortie. */
    var seance by mutableStateOf<String?>(null)
    var proche by mutableStateOf<String?>(null)
    var sortie by mutableStateOf<String?>(null)
    /** Le pays montré par la carte sans choix. */
    var centre by mutableStateOf<PointGeo?>(null)
    /** Le point promené sur la trace, et sa bulle. */
    var point by mutableStateOf<Float?>(null)
    var bulle by mutableStateOf<String?>(null)
    /** La relecture sur la montagne ; [tour] change à chaque départ. */
    var jeu by mutableStateOf(false)
        private set
    var tour by mutableIntStateOf(0)
        private set
    /** Les photos de la sortie, sur la montagne et dans la fiche. */
    var photos by mutableStateOf(true)
    /** Un mot passager, en bas. */
    var note by mutableStateOf<String?>(null)

    fun relis() { if (jeu) arrete() else { point = 0f; bulle = null; jeu = true; tour++ } }
    fun arrete() { if (jeu || point != null) { jeu = false; point = null; bulle = null } }
    /** Une autre page : rien de ce qui était promené ou ouvert ne la suit. */
    fun change() { arrete(); place = PlaceVolet.POSE; dessus = DessusSport.RIEN; proche = null; suivi = JAMAIS; entree++ }

    /** La carte est toujours en grand (croquis 213) : ce qui est choisi ouvre sa fiche et son bloc ; plus rien : la carte. */
    fun suisLeChoix(id: String?) {
        if (id == suivi) return
        val garde = suivi == GARDE; suivi = id
        if (!garde) { arrete(); place = if (id != null) PlaceVolet.POSE else PlaceVolet.RABATTU }
    }
    /** La vraie carte en grand sur ce qui vient d'y être choisi, sans ouvrir sa fiche (« Démarrer » d'un parcours créé). */
    fun carteSur(id: String) { suivi = id; place = PlaceVolet.RABATTU }
    private companion object { const val JAMAIS = "\u0000jamais"; const val GARDE = "\u0000garde" }
}

/** Ce que chaque page d'Igor Sport reçoit. */
class OutilsSport(
    val explorer: ExplorerEtat, val appli: EtatAppliSport, val moteur: MoteurAppliSport, val ctx: ContexteExplorer, val regard: RegardSport,
    val montagne: EtatMontagne, val portee: CoroutineScope, val positionPermise: Boolean = true,
) {
    val appaire: Boolean get() = ctx.igor != null
    fun va(o: OngletSport) { regard.change(); appli.onglet.value = o }
}

/** Une trace pour la montagne, dans sa couleur ; null : pas de tracé. */
internal fun traceVue(id: String, points: List<PointGeo>, c: Color): TraceVue? = if (points.size < 2) null else TraceVue(id, points, "#%06X".format(c.toArgb() and 0xFFFFFF))

/** La relecture sur la montagne : neuf secondes du départ à l'arrivée, [bulle] dit où l'on en est. */
@Composable
internal fun RelectureMontagne(k: OutilsSport, bulle: (Float) -> String?) {
    val g = k.regard; val reduit = animationsReduites()
    LaunchedEffect(g.tour, g.jeu) {
        if (!g.jeu) return@LaunchedEffect
        val depart = k.montagne.cap; var debut = 0L
        while (g.jeu) withFrameMillis { t ->
            if (debut == 0L) debut = t
            val u = ((t - debut) / DUREE_RELECTURE).coerceIn(0f, 1f)
            g.point = u; g.bulle = bulle(u); k.montagne.relis(depart, u)
            if (u >= 1f) g.arrete()
        }
        k.montagne.revient(reduit)
    }
    // Arrêtée en route (le bouton, une autre page) : la trace entière revient.
    LaunchedEffect(g.jeu) { if (!g.jeu && g.tour > 0) k.montagne.revient(reduit) }
}
private const val DUREE_RELECTURE = 9000f
