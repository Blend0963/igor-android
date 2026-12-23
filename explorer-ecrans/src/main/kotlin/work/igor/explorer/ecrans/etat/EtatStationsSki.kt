package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import work.igor.commun.explorer.ClientCarteSport
import work.igor.commun.explorer.DepartPistes
import work.igor.commun.explorer.DepartsPistes
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.MouvementCarte
import work.igor.commun.explorer.Piste
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Sentiers
import work.igor.commun.explorer.StationSki
import work.igor.commun.explorer.StationsSki
import work.igor.commun.explorer.SurvolTrace
import work.igor.commun.explorer.TransitionsSport
import work.igor.commun.explorer.TriPistes
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.MemoireCamera

/**
 * Les stations de ski de la carte Igor Sport (croquis 188) : la liste, celle que l'on regarde (une seule à la fois), son
 * domaine et les couleurs montrées. Tant qu'igor-geo n'a pas de liste ([liste] vide), la carte fait comme avant.
 */
class EtatStationsSki {
    val liste = MutableStateFlow<List<StationSki>>(emptyList())
    /** igor-geo prépare la liste ou le domaine (la première fois seulement). */
    val attend = MutableStateFlow(false)
    private val _choisie = MutableStateFlow<StationSki?>(null)
    val choisie: StateFlow<StationSki?> = _choisie.asStateFlow()
    /** Les pistes et remontées de la station choisie ; null : pas encore lues. */
    val domaine = MutableStateFlow<List<Piste>?>(null)
    val muet = MutableStateFlow(false)
    /** Les couleurs montrées ; vide : toutes. */
    val couleurs = MutableStateFlow<Set<Piste.Niveau>>(emptySet())
    val fond = MutableStateFlow(false)
    val proche = MutableStateFlow(false)
    /** « Ma station » : celle que l'étoile de sa barre désigne, gardée sur le téléphone ; null : aucune. */
    val mienne = MutableStateFlow<String?>(null)
    /** L'altitude aux deux bouts de chaque piste (IGN) ; vide tant qu'elles ne sont pas lues (croquis 189). */
    val altitudes = MutableStateFlow<Map<String, Pair<Double, Double>>>(emptyMap())
    /** Le départ touché, à plusieurs pistes ; ou la liste de toutes les pistes : l'un, l'autre, ou aucun. */
    private val _depart = MutableStateFlow<DepartPistes?>(null)
    val depart: StateFlow<DepartPistes?> = _depart.asStateFlow()
    private val _listeOuverte = MutableStateFlow(false)
    val listeOuverte: StateFlow<Boolean> = _listeOuverte.asStateFlow()
    val tri = MutableStateFlow(TriPistes.LONGUE)

    fun choisis(s: StationSki?) {
        if (s?.id == _choisie.value?.id) return
        domaine.value = null; muet.value = false; couleurs.value = emptySet(); altitudes.value = emptyMap(); tri.value = TriPistes.LONGUE
        fermeFeuille()
        _choisie.value = s
    }
    fun bascule(n: Piste.Niveau) { couleurs.value = couleurs.value.let { if (n in it) it - n else it + n } }
    /** L'étoile : la station regardée devient « Ma station », ou ne l'est plus. */
    fun etoile() { val id = _choisie.value?.id ?: return; mienne.value = if (mienne.value == id) null else id }
    fun ouvreDepart(d: DepartPistes) { _listeOuverte.value = false; _depart.value = d }
    fun ouvreListe() { _depart.value = null; _listeOuverte.value = true }
    /** Le départ ou la liste se ferme ; vrai s'il y avait quelque chose. */
    fun fermeFeuille(): Boolean { val oui = _depart.value != null || _listeOuverte.value; _depart.value = null; _listeOuverte.value = false; return oui }
    /** Les départs montrés, dans les couleurs montrées. */
    fun departs(): List<DepartPistes> = DepartsPistes.de(domaine.value.orEmpty(), couleurs.value, altitudes.value)
    fun choix(p: Piste) = ChoixSport.UnePiste(p, DepartsPistes.haut(p, altitudes.value[p.id]))
    fun maStation(): StationSki? = liste.value.firstOrNull { it.id == mienne.value }
}

/** Lit la liste et le domaine, cadre la carte sur la station, et rend la vue d'avant quand on la quitte. */
internal class MoteurStationsSki(
    private val etat: ExplorerEtat, private val client: ClientCarteSport?, private val carte: Carte,
    private val memoire: MemoireChercher?, private val taille: () -> Pair<Int, Int>,
) {
    private val s get() = etat.sport.ski
    private val vue = MemoireCamera()

    suspend fun suis(enSport: Flow<Boolean>) = coroutineScope {
        launch { suisDepart() }
        if (s.mienne.value == null) s.mienne.value = memoire?.lis(MemoireChercher.STATION_SKI)?.takeIf { it.isNotBlank() }
        launch { s.mienne.collect { id -> runCatching { memoire?.ecris(MemoireChercher.STATION_SKI, id.orEmpty()) } } }
        launch {
            // La liste gardée d'abord, puis la fraîche dès qu'Igor Sport s'ouvre : elle est là avant qu'on touche « Ski ».
            if (s.liste.value.isEmpty()) memoire?.lis(MemoireChercher.STATIONS_SKI)?.let { t ->
                runCatching { StationsSki.lis(Json.parseToJsonElement(t)) }.getOrNull()
            }?.let { l -> if (s.liste.value.isEmpty()) s.liste.value = l.stations }
            enSport.distinctUntilChanged().collectLatest { oui ->
                if (!oui) { s.attend.value = false; return@collectLatest }
                if (client == null || lue) return@collectLatest
                while (true) {
                    val l = ou { client.stations() }
                    if (l != null && l.stations.isNotEmpty()) {
                        s.liste.value = l.stations
                        runCatching { memoire?.ecris(MemoireChercher.STATIONS_SKI, StationsSki.ecris(l.stations)) }
                    }
                    lue = l != null && !l.enAttente
                    s.attend.value = l?.enAttente == true && s.liste.value.isEmpty()
                    // Un igor-geo d'avant ne connaît pas les stations : les départs restent, rien n'est redemandé.
                    if (l == null || !l.enAttente) break
                    delay(StationsSki.REESSAI_MS)
                }
            }
        }
        launch {
            s.choisie.collectLatest { st ->
                if (st == null) {
                    vue.rends()?.let { (c, m) -> if (etat.carte.mode.value == ModeCarte.SPORT) carte.rends(c, TransitionsSport.de(m, carte.animationsReduites)) }
                    return@collectLatest
                }
                vue.garde(carte.cameraActuelle() ?: etat.carte.camera.value, MouvementCarte.EPINGLE)
                cadre(st.boite, MouvementCarte.EPINGLE)
                while (client != null) {
                    val t = ou { client.domaine(st.id) }
                    if (t != null && (t.pistes.isNotEmpty() || !t.enAttente)) {
                        val premier = s.domaine.value == null
                        s.domaine.value = t.pistes
                        // Au plus juste : le contour d'une station est souvent bien plus large que ses pistes.
                        if (premier && etat.sport.choix.value == null) t.pistes.flatMap { it.traces.flatten() }.takeIf { it.size >= 2 }?.let { cadre(it, MouvementCarte.PORTION) }
                    }
                    s.muet.value = t == null
                    if (t?.enAttente != true) break
                    delay(StationsSki.REESSAI_MS)
                }
                // Le haut et le bas de chaque piste (IGN) : son dénivelé, sa pente, et le vrai haut d'une piste tracée à l'envers.
                for (l in DepartsPistes.pistes(s.domaine.value.orEmpty()).chunked(DepartsPistes.PISTES_PAR_LECTURE)) {
                    val z = client?.let { k -> ou { k.altitudes(DepartsPistes.bouts(l)) } } ?: break
                    s.altitudes.value += DepartsPistes.altitudes(l, z)
                }
            }
        }
    }
    private var lue = false

    /** Un départ à plusieurs s'ouvre : ses pistes en entier, au-dessus de sa feuille. */
    suspend fun suisDepart(): Nothing = s.depart.collectLatest { d ->
        if (d == null || etat.sport.choix.value != null) return@collectLatest
        val pts = d.pistes.flatMap { DepartsPistes.trace(it) }
        if (pts.size >= 2) carte.glisseVers(pts, taille().let { (l, h) -> SurvolTrace.marges(l, h, 124 + 73 * d.pistes.size) }, TransitionsSport.de(MouvementCarte.PORTION, carte.animationsReduites).dureeMs)
    }

    private fun cadre(points: List<PointGeo>, m: MouvementCarte) =
        carte.glisseVers(points, taille().let { (l, h) -> SurvolTrace.marges(l, h, BARRE_DP) }, TransitionsSport.de(m, carte.animationsReduites).dureeMs)

    private suspend fun <T> ou(f: suspend () -> T): T? = try { f() } catch (x: CancellationException) { throw x } catch (_: Exception) { null }

    companion object {
        private const val BARRE_DP = 84

        /** Les stations montrées dans la vue, d'après la caméra : la place qu'elle couvre, un peu plus large. */
        fun enVue(l: List<StationSki>, cam: CameraCarte?, taille: Pair<Int, Int>): List<StationSki> {
            if (cam == null) return StationsSki.enVue(l, -90.0, -180.0, 90.0, 180.0)
            val m = work.igor.commun.explorer.Carreaux.metresParDp(cam.zoom, cam.centre.lat)
            val (w, h) = taille.let { (a, b) -> (if (a > 0) a else 412) to (if (b > 0) b else 892) }
            // Penchée ou tournée, la carte voit plus loin : le plus grand côté dans les deux sens.
            val demi = maxOf(w, h) * 0.6 * m
            val dLat = demi / 111_320; val dLon = dLat / kotlin.math.cos(Math.toRadians(cam.centre.lat)).coerceAtLeast(0.1)
            return StationsSki.enVue(l, cam.centre.lat - dLat, cam.centre.lon - dLon, cam.centre.lat + dLat, cam.centre.lon + dLon)
        }

        /** La piste sous le doigt, parmi celles que l'on montre. */
        fun touchee(l: List<Piste>, couleurs: Set<Piste.Niveau>, p: PointGeo, zoom: Double): Piste? {
            val montrees = l.filter { StationsSki.garde(it, couleurs) }
            return Sentiers.touche(p, montrees.map(work.igor.commun.explorer.Pistes::commeSentier), Sentiers.tolerance(zoom, p.lat))?.let { t -> montrees.firstOrNull { it.id == t.id } }
        }
    }
}
