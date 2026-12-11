package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.PointGeo
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.frise.DemandePrix
import work.igor.commun.guidage.frise.Frise
import work.igor.commun.guidage.frise.StationPrix
import work.igor.commun.guidage.frise.Vignettes
import work.igor.commun.guidage.frise.VueFrise
import work.igor.commun.guidage.frise.VueVignette
import java.time.ZoneId

/*
 * Les vignettes des points de la barre du trajet d'Explorer (demande 18, croquis 93) : les mêmes que sur la frise de
 * l'autoradio (`Vignettes`, dans commun), sur le trajet entier en voiture. Une seule à la fois, fermée seule après 6 s,
 * gardée 6 s de plus par un toucher dessus, fermée par son propre point, un toucher sur la carte, Retour, un panneau
 * ouvert ou la fin du guidage. Rien ici ne touche la carte : elle continue de suivre la voiture.
 */
class VignettesTrajet(var horloge: () -> Long = System::currentTimeMillis) {
    /** La trame du trajet entier ([ConversionGuidage.trameTrajet]) et l'heure où le moteur l'a faite. */
    data class Trajet(val trame: TrameGuidage, val recueA: Long)

    /** Posé par Navigation en guidage en voiture (null sinon : ni pastille ni vignette). */
    val trajet = MutableStateFlow<Trajet?>(null)

    /** Change à chaque geste : l'écran se redessine. */
    val version = MutableStateFlow(0)

    /** Les prix d'une station (`car_fuel` autour d'elle) ; posé par Navigation. Null ou un échec : « prix indisponibles ». */
    var prix: (suspend (DemandePrix) -> List<StationPrix>?)? = null

    private val vignettes = Vignettes()

    private fun change() { version.value++ }

    /** La frise du trajet entier sur une piste de [pisteDp] (la largeur de la barre), ou null hors guidage en voiture. */
    fun frise(maintenant: Long, vitesseKmh: Double?, pisteDp: Double, fuseau: ZoneId = ZoneId.systemDefault()): VueFrise? {
        val t = trajet.value ?: return null
        return Frise.vue(t.trame, t.recueA, maintenant, vitesseKmh, fuseau, pisteDp = pisteDp, porteeMax = Double.MAX_VALUE)
    }

    /** Le point dont la vignette est ouverte, ou null. */
    fun ouverte(maintenant: Long = horloge()): String? = vignettes.ouverte(maintenant)

    /** Un toucher sur la pastille [id] : sa vignette s'ouvre (ou se ferme, si c'était la sienne). Rend les prix à demander. */
    fun touche(id: String, frise: VueFrise?, maintenant: Long = horloge()): DemandePrix? = vignettes.touchePoint(id, frise, maintenant).also { change() }

    /** Un toucher sur la vignette : 6 s de plus. */
    fun garde(maintenant: Long = horloge()) { vignettes.toucheVignette(maintenant); change() }

    fun ferme() { if (vignettes.ouverte(horloge()) != null) { vignettes.ferme(); change() } }

    /** La vignette à montrer, ou null. */
    fun vue(frise: VueFrise?, vitesseKmh: Double?, maintenant: Long = horloge(), fuseau: ZoneId = ZoneId.systemDefault()): VueVignette? =
        vignettes.vue(frise, trajet.value?.trame, vitesseKmh, maintenant, fuseau)

    /** Demande les prix de la station de [d], puis les montre (« prix indisponibles » sans réponse). */
    suspend fun demandePrix(d: DemandePrix) {
        val r = try { prix?.invoke(d) } catch (x: CancellationException) { throw x } catch (_: Exception) { null }
        vignettes.prixRecus(d, r)
        change()
    }

    /** « Ajouter en étape » : le geste pour la station [id], ou null (le bouton ne se montre pas). */
    fun etape(frise: VueFrise?, id: String): GesteTrajet.Etape? = Vignettes.etape(frise, id)

    /** La station devient une étape (trois au plus, comme l'autoradio) ; la vignette se ferme. */
    fun ajouteEtape(etat: ExplorerEtat, e: GesteTrajet.Etape) {
        etat.itineraires.ajouteEtape(PointGeo(e.lat, e.lon), e.nom)
        ferme()
    }
}
