package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.AireRoute
import work.igor.commun.explorer.guidage.AlerteRoute
import work.igor.commun.explorer.guidage.AlertesRoute
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.Parcours
import work.igor.commun.explorer.guidage.PrixPeages
import work.igor.commun.guidage.frise.Frise
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.explorer.ecrans.carte.JetonRoute
import work.igor.explorer.ecrans.carte.PointCarte
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Croquis 247 : les alertes et les aires du guidage en voiture. Les alertes sont relues toutes les 2 min, les aires
 * tous les 40 km ; une alerte se dit une fois ; un détour se propose à l'autoradio quand il fait gagner assez. Tout
 * tourne dans la portée de Navigation (un seul fil).
 */
internal class AlertesDuGuidage(private val geo: Geo?, private val horloge: () -> Long) {
    var alertes: List<AlerteRoute> = emptyList(); private set
    var aires: List<AireRoute> = emptyList(); private set
    /** Les minutes de plus de l'autre route, par alerte : un détour est proposé. */
    val autres: Map<String, Int> get() = propositions
    private val propositions = mutableMapOf<String, Int>()

    private var parcours: Parcours? = null
    private var luesA = LOIN
    private var airesA = LOIN
    private var airesDe = 0.0
    private var alertesEnVol = false
    private var airesEnVol = false
    private var detourEnVol = false
    private val dites = mutableListOf<AlerteRoute>()
    private val cherchees = mutableMapOf<String, Long>()
    /** Depuis quand chaque détour est proposé. */
    private val proposeesA = mutableMapOf<String, Long>()
    /** « Continuer » : la route reste malgré ces alertes. */
    private val gardees = mutableListOf<AlerteRoute>()
    private var iciAvant = 0.0
    /** Les boîtes que la personne a choisi d'éviter, et quand. */
    private val evitees = ArrayDeque<Pair<Long, List<Double>>>()
    private var jetons: Pair<List<Any?>, List<Place>>? = null

    private class Place(val fin: Double, val point: PointCarte)

    fun oublie() {
        parcours = null; alertes = emptyList(); aires = emptyList(); propositions.clear(); luesA = LOIN; airesA = LOIN
        dites.clear(); cherchees.clear(); proposeesA.clear(); gardees.clear(); evitees.clear(); jetons = null; iciAvant = 0.0; airesDe = 0.0
    }

    /** Une nouvelle arrivée ne garde pas les détours choisis pour l'ancienne. */
    fun nouvelleArrivee() { evitees.clear(); gardees.clear() }

    /** Les boîtes à éviter à chaque calcul : 30 min, 10 au plus (ce qu'accepte igor-geo). */
    fun boites(): List<List<Double>> {
        val t = horloge()
        while (evitees.isNotEmpty() && t - evitees.first().first > EVITE_MS) evitees.removeFirst()
        return evitees.takeLast(MAX_BOITES).map { it.second }
    }

    /** Aucune route ne les évite toutes : elles sont abandonnées plutôt que le guidage. */
    fun sansBoites() = evitees.clear()

    /** La relecture due, le détour à chercher. [calcule] : une route d'ici qui évite la boîte, null sans réponse. */
    fun suis(p: Parcours, ici: Double, portee: CoroutineScope, propose: Boolean, calcule: suspend (List<Double>) -> Itineraire?) {
        val t = horloge()
        if (p !== parcours) {
            // Un autre tracé : ce qui n'y est plus disparaît, le reste est replacé en attendant la relecture.
            val meme = parcours?.let { memeRoute(it, iciAvant, p, ici) } ?: false
            parcours = p
            alertes = alertes.mapNotNull { x -> p.aLongDe(x.position, MEME_ROUTE_M, ici)?.let { x.copy(a = it) } }.sortedBy { it.a }
            aires = aires.mapNotNull { x -> p.aLongDe(x.position, MEME_AIRE_M, ici)?.let { x.copy(a = it) } }.sortedBy { it.a }
            luesA = minOf(luesA, t - LECTURE_MS + PAUSE_MS)
            // Le même chemin recalculé (toutes les 3 min) : ni les aires ni les détours ne sont redemandés.
            if (meme) airesDe += ici - iciAvant else { propositions.clear(); cherchees.clear(); airesA = LOIN }
        }
        iciAvant = ici
        if (!propose) propositions.clear()
        propositions.keys.removeAll { id -> alertes.none { it.id == id && it.a - ici > AlertesRoute.DETOUR_MIN_M / 3 } }
        if (!alertesEnVol && t - luesA >= LECTURE_MS) {
            val corps = AlertesRoute.corps(p, ici, AlertesRoute.PORTEE_ALERTES_M)
            luesA = t
            if (corps != null) {
                alertesEnVol = true
                portee.launch {
                    try { demande("route_alertes", corps)?.let { r -> if (parcours === p) AlertesRoute.alertes(r, p, ici)?.let { alertes = it } } } finally { alertesEnVol = false }
                }
            } else alertes = emptyList()
        }
        if (!airesEnVol && (ici - airesDe > AIRES_TOUS_M || airesA == LOIN) && t - airesA >= AIRES_PAUSE_MS) {
            val corps = AlertesRoute.corps(p, ici, AlertesRoute.PORTEE_AIRES_M)
            airesA = t
            if (corps != null) {
                airesEnVol = true
                portee.launch {
                    try {
                        val l = demande("route_aires", corps)?.let { AlertesRoute.aires(it, p, ici) }
                        // Sans réponse : redemandé dans 5 min, pas dans 40 km.
                        if (parcours === p) { if (l != null) { aires = l; airesDe = ici } else airesDe = ici - AIRES_TOUS_M - 1 } else airesA = LOIN
                    } finally { airesEnVol = false }
                }
            }
        }
        if (propose && !detourEnVol) alertes.firstOrNull { AlertesRoute.contournable(it, ici) && !garde(it) && t - (cherchees[it.id] ?: LOIN) >= DETOUR_MS }?.let { x ->
            cherchees[x.id] = t
            detourEnVol = true
            portee.launch {
                try {
                    val r = calcule(x.boite)
                    // Le tracé a changé pendant la demande : à refaire sur le nouveau.
                    if (parcours === p) pese(p, ici, x, r) else cherchees.remove(x.id)
                } finally { detourEnVol = false }
            }
        }
    }

    private fun pese(p: Parcours, ici: Double, x: AlerteRoute, r: Itineraire?) {
        val plus = r?.takeIf { it.trace.size > 1 }?.let(::Parcours)?.takeIf { AlertesRoute.evite(it, x) }?.let { AlertesRoute.autreMin(p, ici, x, it.duree) }
        if (plus != null) { propositions[x.id] = plus; proposeesA.getOrPut(x.id, horloge) } else propositions.remove(x.id)
    }

    private fun garde(x: AlerteRoute) = x.sorte != "ferme" && gardees.any { memeAlerte(it, x) }
    private fun memeAlerte(x: AlerteRoute, y: AlerteRoute) = x.id == y.id || (x.sorte == y.sorte && Geodesie.distance(x.position, y.position) < MEME_M)

    private fun memeRoute(avant: Parcours, iciAvant: Double, p: Parcours, ici: Double): Boolean = JALONS_M.all { m ->
        val a = iciAvant + m
        a >= avant.total || p.aLongDe(Geodesie.pointA(avant.trace, avant.cumuls, a), MEME_ROUTE_M, ici) != null
    }

    /**
     * Le recalcul discret vient de trouver [r] : s'il contourne une alerte dont le détour est proposé, c'est à la
     * personne de choisir ; la proposition est mise à jour et la route reste. Sans réponse en 90 s, la meilleure route
     * s'applique, comme avant les alertes ; après « Continuer », la route reste.
     */
    fun retient(r: Itineraire, ici: Double): Boolean {
        val p = parcours ?: return false
        val q = Parcours(r)
        if (alertes.any { it.a > ici && garde(it) && AlertesRoute.evite(q, it) }) return true
        val x = alertes.firstOrNull { it.id in propositions } ?: return false
        if (horloge() - (proposeesA[x.id] ?: LOIN) >= REPONSE_MS || !AlertesRoute.evite(q, x)) return false
        pese(p, ici, x, r)
        return x.id in propositions
    }

    /** « Contourner » : vrai si l'alerte est encore là. */
    fun contourne(id: String): Boolean {
        val x = alertes.firstOrNull { it.id == id && it.boite.size == 4 } ?: return false
        evitees.addLast(horloge() to x.boite)
        propositions.clear()
        return true
    }

    /** « Continuer » sur un détour proposé. */
    fun gardeRoute(id: String) {
        alertes.firstOrNull { it.id == id }?.let { gardees += it }
        propositions.remove(id)
    }

    /** La phrase due, une fois par alerte (la même peut revenir sous un autre identifiant). */
    fun aDire(ici: Double, vitesse: Double): String? {
        val x = AlertesRoute.aDire(alertes.filter { a -> dites.none { memeAlerte(it, a) } }, ici, vitesse, emptySet()) ?: return null
        dites += x
        return AlertesRoute.phrase(x, ici)
    }

    /** Où sont les alertes montrées : les incidents de la carte ne les doublent pas. */
    fun positions(): List<PointGeo> = alertes.map { it.position }

    /** Les pastilles de la carte, devant la voiture : alertes, bouchons avec leur retard, péages et aires avec leur prix. */
    fun points(p: Parcours, ici: Double): List<PointCarte> {
        val sources = listOf(p, alertes, aires)
        val places = jetons?.takeIf { (k, _) -> k.size == sources.size && k.indices.all { k[it] === sources[it] } }?.second
            ?: places(p).also { jetons = sources to it }
        return places.filter { it.fin > ici }.map { it.point }
    }

    private fun places(p: Parcours): List<Place> {
        val l = mutableListOf<Triple<Double, Double, PointCarte>>()
        fun pose(id: String, a: Double, fin: Double, ou: PointGeo, i: IconeFrise, mot: String, titre: String) {
            l += Triple(a, fin, PointCarte(id, ou, i.teinte.hex, titre = titre, jeton = JetonRoute(i, mot)))
        }
        if (parcours === p) {
            alertes.forEach { pose("i|${it.id}", it.a, it.a + it.long, it.position, IconeFrise.alerte(it.sorte), Frise.retard((it.retardS / 60.0).roundToInt()), it.texte) }
            aires.forEach { pose("a|${it.nom}|${it.a.toInt()}", it.a, it.a, it.position, IconeFrise.Aire, PrixPeages.litre(it.gazole), it.nom) }
        }
        p.itineraire.bouchons.forEachIndexed { k, b ->
            val de = p.aIndice(b.debut); val a = p.aIndice(b.fin)
            if (b.niveau < 2 || b.retardS < BOUCHON_S || alertes.any { it.a + it.long >= de - 500 && it.a <= a + 500 }) return@forEachIndexed
            pose("c|$k", de, a, Geodesie.pointA(p.trace, p.cumuls, (de + a) / 2), IconeFrise.Bouchon, Frise.retard((b.retardS / 60.0).roundToInt()), "Bouchon")
        }
        PrixPeages.peages(p).forEachIndexed { k, g ->
            pose("p|$k", g.a, g.a, Geodesie.pointA(p.trace, p.cumuls, g.a), IconeFrise.Peage, PrixPeages.etiquette(g.prix, g.estime), g.nom)
        }
        val tries = l.sortedBy { it.first }
        // Le plus proche devant passe par-dessus ses voisins.
        return tries.mapIndexed { i, (_, fin, q) -> Place(max(0.0, fin), q.copy(priorite = (tries.size - i).toDouble())) }
    }

    private suspend fun demande(service: String, corps: JsonObject): JsonObject? =
        try { geo?.appel(service, corps) } catch (x: CancellationException) { throw x } catch (_: Exception) { null }

    private companion object {
        const val LOIN = Long.MIN_VALUE / 2
        const val LECTURE_MS = 120_000L
        /** Après un recalcul : pas deux lectures à moins de 15 s (igor-geo en accepte 6 par minute). */
        const val PAUSE_MS = 15_000L
        const val AIRES_TOUS_M = 40_000.0
        const val AIRES_PAUSE_MS = 300_000L
        const val DETOUR_MS = 300_000L
        const val EVITE_MS = 1_800_000L
        const val MAX_BOITES = 10
        const val REPONSE_MS = 90_000L
        val JALONS_M = doubleArrayOf(500.0, 2_000.0, 5_000.0, 10_000.0, 20_000.0, 40_000.0)
        const val MEME_ROUTE_M = 60.0
        const val MEME_AIRE_M = 600.0
        const val MEME_M = 400.0
        const val BOUCHON_S = 120
    }
}
