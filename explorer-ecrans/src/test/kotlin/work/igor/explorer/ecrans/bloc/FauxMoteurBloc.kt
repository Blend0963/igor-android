package work.igor.explorer.ecrans.bloc

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.bloc.CameraBloc
import work.igor.commun.explorer.bloc.HautBloc
import work.igor.commun.explorer.bloc.MargesVue
import work.igor.commun.explorer.bloc.NomCarte
import work.igor.commun.explorer.bloc.VueBloc

/** Un moteur de carte en mémoire : la vue est exactement ce qu'on lui pose. */
class FauxMoteurBloc(
    depart: VueBloc = VueBloc(PointGeo(48.8568, 2.3480), 14.85, CameraBloc.CAP, 52.0, 411.0, 914.0),
    var tousLieux: List<Lieu> = emptyList(), var tousNoms: List<NomCarte> = emptyList(), private val faitMini: (Context) -> MiniBloc? = { null },
) : MoteurBloc {
    override val etat = mutableStateOf(EtatMaquette.PRETE)
    override val vue = mutableStateOf<VueBloc?>(depart)
    val aspects = ArrayList<AspectBloc>()
    var poses = 0
    var enRoute: MargesVue? = null
    var ecoute: EcouteurBloc? = null
    val v get() = vue.value!!
    override val mene get() = ecoute != null
    override fun lis() = vue.value
    override fun aspect(a: AspectBloc) { aspects += a }
    override fun pose(centre: PointGeo?, zoom: Double?, cap: Double?, pente: Double?, marges: MargesVue?) {
        poses++
        vue.value = v.copy(centre = centre ?: v.centre, zoom = zoom ?: v.zoom, cap = cap ?: v.cap, pente = pente ?: v.pente, marges = marges ?: v.marges)
    }
    override fun margesEnRoute(m: MargesVue?) { enRoute = m }
    override fun ecouteur(e: EcouteurBloc?) { ecoute = e }
    override suspend fun lieux() = tousLieux
    override suspend fun noms() = tousNoms
    var tousHauts: List<HautBloc> = emptyList()
    override suspend fun hauts() = tousHauts
    override fun mini(contexte: Context) = faitMini(contexte)
}
