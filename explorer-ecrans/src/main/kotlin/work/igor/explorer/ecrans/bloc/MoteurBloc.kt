package work.igor.explorer.ecrans.bloc

import android.content.Context
import android.view.View
import androidx.compose.runtime.State
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.bloc.HautBloc
import work.igor.commun.explorer.bloc.MargesVue
import work.igor.commun.explorer.bloc.NomCarte
import work.igor.commun.explorer.bloc.VueBloc

/** Où en est la maquette : elle se prépare, elle est là, ou l'appareil la refuse (la carte plein écran d'avant reste). */
enum class EtatMaquette { ATTENTE, PRETE, REFUSEE }

/** Ce que les doigts font de la carte. */
enum class DoigtBloc { GLISSE, PINCE, LACHE }

/**
 * Ce que le bloc demande au moteur de carte, au plus juste : une vue à lire, une vue à poser, ce qu'il doit éclairer, et
 * les lieux de ses tuiles. Tout se décide dans [PiloteBloc], essayé sans carte ; Mapbox n'est derrière que pour l'exécuter.
 * Appelé sur le fil principal.
 */
interface MoteurBloc {
    val etat: State<EtatMaquette>
    /** Le bloc mène la caméra (un écran l'écoute) : hors guidage, les cadrages demandés lui sont confiés. */
    val mene: Boolean get() = false
    /** La vue de la dernière image dessinée : les noms et la position se posent dessus sans glisser. */
    val vue: State<VueBloc?>
    /** La vue de maintenant. */
    fun lis(): VueBloc?
    fun aspect(a: AspectBloc)
    fun pose(centre: PointGeo? = null, zoom: Double? = null, cap: Double? = null, pente: Double? = null, marges: MargesVue? = null)
    /** En route : la place de l'interface autour de la flèche (le suivi du guidage la prend) ; null : celle d'avant. */
    fun margesEnRoute(m: MargesVue?)
    fun ecouteur(e: EcouteurBloc?)
    /** Les lieux et les noms des tuiles chargées, autour de ce que l'on regarde. */
    suspend fun lieux(): List<Lieu>
    suspend fun noms(): List<NomCarte>
    /** Les tours et les monuments des tuiles chargées ([CameraBloc.mesure]). */
    suspend fun hauts(): List<HautBloc>
    /** Le petit bloc d'une fiche ; null : pas ici. */
    fun mini(contexte: Context): MiniBloc?
}

/** Ce que la carte raconte au bloc, ou lui confie (les cadrages demandés par les autres écrans). */
interface EcouteurBloc {
    fun cameraBougee()
    fun doigt(d: DoigtBloc)
    fun suis()
    fun nord()
    fun vue3d(oui: Boolean)
    fun va(point: PointGeo, zoom: Double?)
    /** Un doigt a touché la carte là (dp) ; vrai : c'était un nom, il a répondu. */
    fun touche(x: Double, y: Double): Boolean
    fun cadre(points: List<PointGeo>)
    /** Des tuiles sont arrivées, la carte est au repos. */
    fun repos()
}

/** Le petit bloc d'une fiche : un coin de ville autour d'un lieu, que le doigt fait tourner. */
interface MiniBloc {
    val vue: View
    fun montre(p: PointGeo, rouge: Int, vert: Int, bleu: Int)
    fun tourne(degres: Double)
    fun ferme()
}
