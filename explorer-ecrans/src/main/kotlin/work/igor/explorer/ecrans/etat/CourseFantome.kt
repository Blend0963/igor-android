package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Course
import work.igor.commun.montre.FantomeSport
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.LigneCarte
import work.igor.explorer.ecrans.carte.PointCarte

/**
 * La course contre le fantôme (Igor Sport, croquis 148) : le meilleur passage déjà enregistré sur un tracé (le cœur
 * d'Igor le cherche dans les séances de la montre) repart au moment où l'on touche « Course » ; chaque seconde
 * ([tic]), son point avance sur la carte et l'écart s'écrit. Le fantôme part quand on lance : à soi d'être au départ.
 */
class CourseFantome(private val maintenant: () -> Long = System::currentTimeMillis) {
    val active = MutableStateFlow(false)
    /** « Fantôme : 10 s devant », « Vous menez de 1 min 05 », « Au coude à coude » ou « Loin du tracé du fantôme ». */
    val ecart = MutableStateFlow<String?>(null)
    /** Pourquoi la course n'a pas pu partir. */
    val mot = MutableStateFlow<String?>(null)
    /** Le fantôme est arrivé : son temps. */
    val fin = MutableStateFlow<String?>(null)
    val cherche = MutableStateFlow(false)
    private var fantome: FantomeSport? = null
    private var debut = 0L

    suspend fun lance(trace: List<PointGeo>, carte: Carte, demande: suspend (List<PointGeo>) -> FantomeSport?) {
        arrete(carte)
        cherche.value = true
        val f = try { demande(trace) } catch (x: CancellationException) { throw x } catch (_: Exception) {
            cherche.value = false; mot.value = "Igor n'a pas pu chercher le fantôme."; return
        }
        cherche.value = false
        if (f == null || f.points.size < 2) { mot.value = "Pas encore de passage enregistré sur ce tracé."; return }
        fantome = f; debut = maintenant(); active.value = true
        carte.lignes(Couche.FANTOME, listOf(LigneCarte("fantome", f.points.map { PointGeo(it.lat, it.lon) }, COULEUR, 4f, pointillee = true)))
        dessine(carte, 0.0)
    }

    fun tic(ici: PointGeo?, carte: Carte) {
        val f = fantome ?: return
        val s = (maintenant() - debut) / 1000.0
        dessine(carte, s)
        if (s >= f.points.last().s && fin.value == null) fin.value = "Le fantôme est arrivé en ${duree(f.points.last().s - f.points.first().s)}"
        if (ici != null) ecart.value = Course.ecart(f, ici, s)?.let(Course::texte) ?: "Loin du tracé du fantôme"
    }

    fun arrete(carte: Carte) {
        fantome = null; active.value = false; ecart.value = null; mot.value = null; fin.value = null
        carte.lignes(Couche.FANTOME, emptyList()); carte.points(Couche.FANTOME, emptyList())
    }

    private fun dessine(carte: Carte, s: Double) {
        val f = fantome ?: return
        carte.points(Couche.FANTOME, listOf(PointCarte("fantome", Course.ou(f, s), COULEUR, "fantome", "Fantôme", grand = true)))
    }

    private fun duree(s: Double): String {
        val d = s.toInt()
        return if (d < 60) "$d s" else if (d < 3600) "${d / 60} min %02d".format(d % 60) else "${d / 3600} h %02d".format((d % 3600) / 60)
    }

    companion object { const val COULEUR = "#8FD3FF" }
}
