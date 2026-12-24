package work.igor.explorer.ecrans.etat

// Croquis 157, planche A : « Sur le trajet », le volet du téléphone pendant un guidage en voiture. Les lieux devant
// soi le long de la route suivie (service `route_le_long` d'igor-geo, commun/explorer/LeLong.kt), un genre à la fois,
// « Ouvert à mon passage », « Sans détour », le carburant choisi. Recalculé à l'ouverture, à chaque changement de
// filtre, à chaque nouvel itinéraire ou tous les 20 km, jamais plus d'une fois par minute sans geste.

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.DemandeLeLong
import work.igor.commun.explorer.GenreLeLong
import work.igor.commun.explorer.GeoException
import work.igor.commun.explorer.LieuLeLong
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReponseLeLong
import work.igor.commun.explorer.guidage.Geodesie

class EtatSurLeTrajet(
    private val horloge: () -> Long = System::currentTimeMillis,
    /** La recherche (ClientLeLong.cherche) ; null : la carte n'est pas reliée au site. Posée par le volet. */
    @Volatile var cherche: (suspend (DemandeLeLong) -> ReponseLeLong)? = null,
) {
    val genre = MutableStateFlow(GenreLeLong.CARBURANT)
    val ouvertAuPassage = MutableStateFlow(false)
    val sansDetour = MutableStateFlow(false)
    /** Le carburant (clé du ministère) ; null : aucun filtre. */
    val carburant = MutableStateFlow<String?>(null)
    val lieux = MutableStateFlow<List<LieuLeLong>>(emptyList())
    val enCours = MutableStateFlow(false)
    /** Le message du volet (« Recherche indisponible. », « Rien sur les 150 prochains km. ») ou le pied (sources). */
    val note = MutableStateFlow<String?>(null)
    /** La fiche ouverte. */
    val choisi = MutableStateFlow<LieuLeLong?>(null)

    private var traceVue: List<PointGeo>? = null
    private var positionVue: PointGeo? = null
    private var faitA: Long? = null
    private var geste = true

    /** Le genre, le carburant et les filtres repris des réglages gardés, sans relancer de recherche à part. */
    fun reprends(genre: GenreLeLong, carburant: String?) { this.genre.value = genre; this.carburant.value = carburant }

    fun choisisGenre(g: GenreLeLong) { if (genre.value != g) { genre.value = g; geste = true } }
    fun basculeOuvert() { ouvertAuPassage.value = !ouvertAuPassage.value; geste = true }
    fun basculeSansDetour() { sansDetour.value = !sansDetour.value; geste = true }
    fun choisisCarburant(c: String?) { if (carburant.value != c) { carburant.value = c; geste = true } }
    /** Le volet s'ouvre : une recherche tout de suite ; il se ferme : la fiche aussi. */
    fun ouvre() { geste = true }
    fun ferme() { choisi.value = null }

    private fun due(trace: List<PointGeo>, position: PointGeo?): Boolean {
        val f = faitA ?: return true
        val t = horloge()
        if (geste) return t - f >= GESTE_MS
        if (t - f < MINUTE_MS) return false
        if (trace !== traceVue) return true
        val p = position ?: return false
        val avant = positionVue ?: return true
        return Geodesie.distance(avant, p) >= PAS_M
    }

    /** À appeler régulièrement tant que le volet est ouvert : refait la recherche quand elle est due. */
    suspend fun tic(trace: List<PointGeo>?, position: PointGeo?, vitesseMs: Double) {
        if (trace == null || trace.size < 2) {
            lieux.value = emptyList(); note.value = "Pas de guidage en voiture."; traceVue = null
            return
        }
        val f = cherche ?: run { note.value = INDISPONIBLE; return }
        if (!due(trace, position)) return
        geste = false
        faitA = horloge(); traceVue = trace; positionVue = position
        val g = genre.value
        val d = DemandeLeLong(
            route = trace, position = position, vitesseMs = vitesseMs, departMs = horloge(), genres = listOf(g),
            carburant = carburant.value.takeIf { g == GenreLeLong.CARBURANT },
            ouvertAuPassage = ouvertAuPassage.value, sansDetour = sansDetour.value, max = 30,
        )
        enCours.value = true
        try {
            val r = f(d)
            lieux.value = r.lieux
            note.value = when {
                r.lieux.isEmpty() -> "Rien sur les 150 prochains km."
                else -> listOfNotNull(
                    if (r.maison) "OpenStreetMap (Overpass de la maison)" else "OpenStreetMap",
                    "prix du jour : data.economie.gouv.fr".takeIf { g == GenreLeLong.CARBURANT },
                    "au-delà de 150 km : rouvrez plus tard".takeIf { r.tronque },
                ).joinToString(" · ")
            }
        } catch (x: CancellationException) { throw x }
        catch (x: GeoException) {
            lieux.value = emptyList()
            note.value = if (x.status == 429) x.message else INDISPONIBLE
        } catch (_: Exception) {
            lieux.value = emptyList(); note.value = INDISPONIBLE
        } finally { enCours.value = false }
    }

    companion object {
        const val INDISPONIBLE = "Recherche indisponible."
        const val MINUTE_MS = 60_000L
        /** Un geste (filtre, genre) relance tout de suite, mais pas plus d'une fois toutes les 6 s (le quota d'igor-geo). */
        const val GESTE_MS = 6_000L
        const val PAS_M = 20_000.0
    }
}
