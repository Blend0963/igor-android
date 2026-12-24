package work.igor.explorer.ecrans.sport.appli

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.igor.commun.explorer.ClientCarteSport
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.FicheCourse
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Sentiers
import work.igor.commun.sport.montagne.Emprise
import work.igor.commun.sport.montagne.SourceMontagne
import work.igor.commun.sport.montagne.TuileDeparts

/**
 * Les départs du pays montré par la montagne (croquis 207) : ceux des tuiles d'Igor Sport, les mêmes que sur la carte. Le
 * tracé et la montée d'un parcours viennent de sa fiche (igor-geo), une à la fois, et seulement pour ce que l'on regarde.
 */
class PaysSport(private val source: SourceMontagne, private val client: ClientCarteSport?, private val figes: List<DepartCourse>? = null) {
    /** null : pas encore lus. */
    var departs by mutableStateOf(figes)
        private set
    /** Les tuiles ne se lisent pas : on le dit au lieu d'annoncer « aucun départ ». */
    var muet by mutableStateOf(false)
        private set
    /** Près de la position, pour l'accueil. */
    var proches by mutableStateOf(figes.orEmpty().take(2))
        private set
    val fiches = mutableStateMapOf<String, FicheCourse>()
    private val une = Mutex()
    private val vaines = HashSet<String>()

    suspend fun regarde(e: Emprise, ici: PointGeo?) {
        if (figes != null) return
        val l = source.departs(e); muet = l == null
        departs = l?.let { de(it, ici ?: e.centre, loin = ici != null) }.orEmpty()
    }

    suspend fun autour(p: PointGeo) { if (figes == null) proches = source.departs(Emprise(p, 11.0))?.let { de(it, p, loin = true) }.orEmpty().filter { FamilleSport.de(it.sport) != FamilleSport.SKI }.take(2) }

    /** La fiche d'un parcours, gardée ; rien si elle ne se lit pas (le parcours reste, sans tracé ni montée). */
    suspend fun fiche(id: String) {
        if (client == null || id in fiches || id in vaines) return
        une.withLock {
            if (id in fiches) return
            val f = try { client.fiche(id) } catch (x: CancellationException) { throw x } catch (_: Exception) { null }
            if (f != null) fiches[id] = f else vaines += id
        }
    }

    companion object {
        /** Du plus proche au plus loin ; un départ sans nom porte celui de son sport. */
        fun de(l: List<TuileDeparts.Depart>, ici: PointGeo, loin: Boolean): List<DepartCourse> = l.mapNotNull { d ->
            val id = d.texte("id") ?: return@mapNotNull null
            val f = FamilleSport.deCle(d.texte("d")) ?: return@mapNotNull null
            val km = Sentiers.distanceM(ici, d.point) / 1000
            DepartCourse(id, d.texte("nom")?.ifBlank { null } ?: f.nom, f.sportCourse, d.reel("km") ?: 0.0, null, (d.reel("boucle") ?: 0.0) > 0, true, d.point,
                km.takeIf { loin }, null, null, "osm", d.texte("bal")) to km
        }.distinctBy { it.first.id }.sortedBy { it.second }.map { it.first }
    }
}
