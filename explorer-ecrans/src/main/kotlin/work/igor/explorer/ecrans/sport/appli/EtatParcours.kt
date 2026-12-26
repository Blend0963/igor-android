package work.igor.explorer.ecrans.sport.appli

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.FicheCourse
import work.igor.commun.explorer.MagasinTexte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.RaisonGeo
import work.igor.commun.explorer.SportCourse
import work.igor.commun.montre.SeanceResume
import work.igor.commun.sorties.Allure
import work.igor.commun.sorties.Boucle
import work.igor.commun.sorties.ClientSorties
import work.igor.commun.sorties.LecturesParcours
import work.igor.commun.sorties.ReglagesParcours
import work.igor.commun.sorties.SportSortie

/** « Créer un parcours » (croquis 212) : fermé, les réglages, ou les boucles dessinées. */
enum class VueParcours { FERMEE, CREER, BOUCLES }

/** L'état de « Créer un parcours » : ce que l'on demande, les boucles dessinées, celles que l'on garde. */
class EtatParcours {
    val vue = MutableStateFlow(VueParcours.FERMEE)
    val reglages = MutableStateFlow(ReglagesParcours())
    val boucles = MutableStateFlow<List<Boucle>>(emptyList())
    val choisie = MutableStateFlow<String?>(null)
    val enCours = MutableStateFlow(false)
    val avis = MutableStateFlow<String?>(null)
    val gardees = MutableStateFlow<List<Boucle>>(emptyList())
    /** La boucle montrée vient des gardées : pas d'autres à demander. */
    val dejaGardee = MutableStateFlow(false)

    /** Une page en arrière : les boucles rendent les réglages, les réglages rendent l'accueil. */
    fun recule() { avis.value = null; vue.value = if (vue.value == VueParcours.BOUCLES) VueParcours.CREER else VueParcours.FERMEE }
}

/** Ce qui dessine (BRouter par igor-geo, à la maison) ; [client] null : pas appairé, l'avis le dit. */
class MoteurParcours(
    private val etat: EtatParcours, private val client: ClientSorties?, private val seances: () -> List<SeanceResume>?,
    private val memoire: MagasinTexte?, private val ici: () -> PointGeo?,
) {
    /** Le numéro de la dernière demande : une réponse arrivée après une plus récente (ou la page quittée) est jetée. */
    private var rang = 0
    /** Les directions déjà vues : « d'autres boucles » en demande de nouvelles. */
    private var tour = 0
    private var depart: PointGeo? = null

    fun init() { memoire?.lis()?.let { etat.gardees.value = LecturesParcours.lis(it) } }

    /** De nouvelles boucles, d'où l'on est. */
    suspend fun dessine() {
        val p = ici() ?: run { etat.avis.value = SANS_POSITION; return }
        demande(p, 0, etat.reglages.value, AUCUNE)
    }

    /** Trois autres boucles, dans d'autres directions, du même départ ; celles à l'écran restent tant que rien n'est venu. */
    suspend fun autres() {
        val p = depart ?: return; val r = etat.boucles.value.firstOrNull()?.voulu ?: return
        if (!etat.enCours.value) demande(p, (tour + 1) % TOURS, r, AUCUNE_AUTRE)
    }

    private suspend fun demande(p: PointGeo, t: Int, r: ReglagesParcours, rien: String) {
        val c = client ?: run { etat.avis.value = PAS_APPAIRE; return }
        val n = ++rang
        etat.enCours.value = true; etat.avis.value = null
        try {
            val l = c.boucles(p, r, seances()?.let { Allure.mediane(it, r.sport.cle) }, t)
            if (n != rang) return
            tour = t
            if (l.isEmpty()) etat.avis.value = rien
            else { depart = p; etat.boucles.value = l; etat.choisie.value = l[0].id; etat.dejaGardee.value = false; etat.vue.value = VueParcours.BOUCLES }
        } catch (x: CancellationException) { throw x } catch (x: Exception) { if (n == rang) etat.avis.value = RaisonGeo.de(x) } finally { if (n == rang) etat.enCours.value = false }
    }

    /** La page se quitte : ce qui arrive encore ne la rouvre pas. */
    fun abandonne() { rang++; etat.enCours.value = false; etat.avis.value = null }

    fun garde(b: Boucle) = ecris((listOf(b) + etat.gardees.value.filter { it.id != b.id }).take(LecturesParcours.GARDES_MAX))
    fun retire(b: Boucle) = ecris(etat.gardees.value.filter { it.id != b.id })
    private fun ecris(l: List<Boucle>) { etat.gardees.value = l; memoire?.ecris(LecturesParcours.ecris(l)) }

    /** Une boucle gardée, rouverte seule. */
    fun ouvre(b: Boucle) { abandonne(); etat.boucles.value = listOf(b); etat.choisie.value = b.id; etat.dejaGardee.value = true; etat.vue.value = VueParcours.BOUCLES }

    companion object {
        const val TOURS = 21
        const val SANS_POSITION = "Votre position n'est pas encore connue."
        const val AUCUNE = "Aucune boucle ne convient ici : essayez une autre distance ou un autre terrain."
        const val AUCUNE_AUTRE = "Pas d'autre boucle par ici avec ces réglages."
        const val PAS_APPAIRE = "Ouvrez d'abord Igor pour appairer ce téléphone."
    }
}

/** « 20 km · Chemins ». */
internal val Boucle.titre: String get() = "${voulu.km} km · ${voulu.terrain.nom}"

/** La boucle comme un départ de la carte, et sa fiche : déjà connue, elle ne se redemande pas à igor-geo. */
internal fun Boucle.enDepart(): Pair<DepartCourse, FicheCourse> {
    val s = when (voulu.sport) { SportSortie.COURSE -> SportCourse.COURSE; SportSortie.RANDONNEE -> SportCourse.RANDONNEE; else -> SportCourse.TRAIL }
    val n = "$titre, ${nom.replaceFirstChar(Char::lowercase)}"
    return DepartCourse(id, n, s, distanceKm, monteeM?.toDouble(), true, true, points.first(), null, tempsMin, null, "igor") to
        FicheCourse(id, n, points, profil, monteeM?.toDouble(), null, profil.filterNotNull().maxOrNull()?.toInt(), emptyList(), false, true, listOf("© OpenStreetMap"), null)
}
