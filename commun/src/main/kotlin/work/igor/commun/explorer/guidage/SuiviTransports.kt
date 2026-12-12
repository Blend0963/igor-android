package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.DetailTransports
import work.igor.commun.explorer.EtapeTransport
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Pastille
import work.igor.commun.explorer.PointGeo
import java.time.OffsetDateTime
import kotlin.math.max
import kotlin.math.min

/**
 * Ce que l'écran montre en route en transports (croquis 122, écran 5) : l'étape en cours ([etape], son indice), la
 * consigne en grand (« Descendez à Gare de l'Est »), son détail (« dans 2 arrêts · 4 min »), la pastille de la ligne,
 * l'avancée dans l'étape (0 à 1), ce qui vient ensuite ; en bas, l'heure d'arrivée, ce qui reste et les correspondances.
 */
data class EnRouteTransports(
    val etape: Int,
    val aPied: Boolean,
    val consigne: String,
    val detail: String,
    val pastille: Pastille?,
    val couleur: String?,
    val progression: Double,
    val ensuite: String,
    val arretsRestants: Int?,
    val arrivee: String,
    val restantS: Double,
    val correspondancesRestantes: Int,
    val arrive: Boolean = false,
)

/**
 * Le suivi d'un trajet en transports, au plus simple : à chaque position, l'étape en cours est celle dont le tracé
 * passe le plus près (jamais en arrière, aussi loin qu'il le faut ; à égalité près d'une station, la suivante),
 * et, dans une ligne, les arrêts qui restent sont ceux qui sont encore devant le long de son tracé (un arrêt sans
 * position est placé entre ses voisins). Pas de recalcul : sous terre, le GPS se trompe trop pour en décider.
 * Chaque phrase n'est dite qu'une fois.
 */
class SuiviTransports(val detail: DetailTransports, private val destination: String) {
    private class Troncon(val trace: List<PointGeo>, val cumuls: DoubleArray, val arrets: DoubleArray) {
        val longueur: Double get() = cumuls.lastOrNull() ?: 0.0
    }

    private val etapes = detail.etapes
    private val troncons = etapes.map(::troncon)
    private var etape = 0
    private var arrive = false
    private val dits = mutableSetOf<String>()
    private val arriveeMs: Long? = runCatching { OffsetDateTime.parse(detail.arrInstant).toInstant().toEpochMilli() }.getOrNull()

    val etapeEnCours: Int get() = etape

    private fun troncon(e: EtapeTransport): Troncon {
        val t = e.trace.ifEmpty { listOfNotNull(e.depart.position, e.arrivee.position) }
        val c = Geodesie.cumuls(t)
        fun aLong(p: PointGeo): Double? = Geodesie.surLigne(p, t)?.let { s -> c[s.segment - 1] + Geodesie.distance(t[s.segment - 1], s.point) }
        // Les arrêts traversés puis l'arrivée, le long du tracé ; un arrêt sans position entre ses voisins connus.
        val connus: List<Double?> = e.intermediaires.map { a -> a.position?.let(::aLong) } + (c.lastOrNull() ?: 0.0)
        val a = DoubleArray(connus.size)
        var avant = -1; var valeurAvant = 0.0
        for (k in connus.indices) {
            val v = connus[k] ?: continue
            for (j in avant + 1 until k) a[j] = valeurAvant + (v - valeurAvant) * (j - avant) / (k - avant)
            a[k] = max(v, valeurAvant)
            avant = k; valeurAvant = a[k]
        }
        return Troncon(t, c, a)
    }

    /** La position du moment : ce qu'il faut montrer, et ce qu'il faut dire (une fois). */
    fun avance(p: PointGeo, maintenantMs: Long): Pair<EnRouteTransports, List<Annonce>> {
        val dit = mutableListOf<Annonce>()
        if (!arrive) choisisEtape(p)
        val i = etape
        val e = etapes[i]
        val t = troncons[i]
        val a = aLong(t, p)
        val prog = if (t.longueur > 0) (a / t.longueur).coerceIn(0.0, 1.0) else 0.0
        val restantS = arriveeMs?.let { max(0.0, (it - maintenantMs) / 1000.0) }
            ?: (e.dureeS * (1 - prog) + etapes.drop(i + 1).sumOf { it.dureeS })
        val arrivee = detail.arr.ifBlank { Formats.heure(maintenantMs + (restantS * 1000).toLong()) }
        val avant = etapes.take(i).any { !it.aPied }
        val apres = etapes.drop(i + 1).count { !it.aPied }
        val correspondances = (if (e.aPied && !avant) apres - 1 else apres).coerceAtLeast(0)
        val suivante = etapes.getOrNull(i + 1)
        val ensuite = ensuite(i)

        if (i == etapes.lastIndex && (arrive || t.longueur - a < ARRIVEE_M || (t.trace.isNotEmpty() && Geodesie.distance(p, t.trace.last()) < ARRIVEE_M))) {
            arrive = true
            if (dits.add("a")) dit += Annonce("Vous êtes arrivé, $destination.", SorteAnnonce.VIRAGE)
            return EnRouteTransports(i, e.aPied, "Vous êtes arrivé", destination, null, null, 1.0, "", null, arrivee, 0.0, 0, arrive = true) to dit
        }

        val vu = if (e.aPied) {
            val m = ItineraireTransports.minutes(e.dureeS)
            val reste = "${ItineraireTransports.minutes(e.dureeS * (1 - prog))} min · ${Formats.distance(t.longueur - a)}"
            val precedente = etapes.getOrNull(i - 1)
            when {
                precedente != null && !precedente.aPied && suivante != null && !suivante.aPied -> {
                    if (dits.add("c$i")) dit += Annonce("Correspondance : marchez ${minutesDites(m)} vers le ${ItineraireTransports.nomLigne(suivante)}, à ${suivante.depart.nom}.", SorteAnnonce.VIRAGE)
                    EnRouteTransports(i, true, "Correspondance : marchez $m min vers le ${ItineraireTransports.nomLigne(suivante)}", "jusqu'à ${suivante.depart.nom}",
                        null, null, prog, ensuite, null, arrivee, restantS, correspondances)
                }
                else -> {
                    val vers = if (suivante == null) destination else if (!suivante.aPied) suivante.depart.nom else e.arrivee.nom
                    if (dits.add("w$i")) dit += Annonce("Marchez jusqu'à $vers, ${minutesDites(m)}.", SorteAnnonce.VIRAGE)
                    EnRouteTransports(i, true, "Marchez jusqu'à $vers", reste, null, null, prog, ensuite, null, arrivee, restantS, correspondances)
                }
            }
        } else {
            val passes = t.arrets.count { it < a - PASSE_M }
            val restants = (e.arrets - passes).coerceAtLeast(0)
            val montez = passes == 0 && a < DEPART_M
            val k = ItineraireTransports.couleur(e)
            val pastille = ItineraireTransports.pastille(e)
            if (montez) {
                if (dits.add("m$i")) dit += Annonce("Montez dans ${ItineraireTransports.ditLigne(e)}" +
                    (e.direction.takeIf { it.isNotBlank() }?.let { ", direction $it" } ?: "") + ".", SorteAnnonce.VIRAGE)
                val d = listOf(e.direction.takeIf { it.isNotBlank() }?.let { "direction $it" }, ItineraireTransports.quai(e.depart.quai).ifBlank { null }).filterNotNull().joinToString(" · ")
                EnRouteTransports(i, false, "Montez dans ${ItineraireTransports.ditLigne(e)}", d, pastille, k, prog, ensuite, restants, arrivee, restantS, correspondances)
            } else {
                val nom = e.arrivee.nom
                if (restants == 2 && dits.add("d2-$i")) dit += Annonce("Descendez à $nom dans 2 arrêts.", SorteAnnonce.VIRAGE)
                if (restants == 1 && dits.add("d1-$i")) dit += Annonce("Descendez au prochain arrêt : $nom.", SorteAnnonce.VIRAGE)
                val min = "${ItineraireTransports.minutes(e.dureeS * (1 - prog))} min"
                val d = when {
                    restants >= 2 -> "dans $restants arrêts · $min"
                    restants == 1 -> "au prochain arrêt · $min"
                    else -> "maintenant"
                }
                EnRouteTransports(i, false, "Descendez à $nom", d, pastille, k, prog, ensuite, restants, arrivee, restantS, correspondances)
            }
        }
        return vu to dit
    }

    /**
     * L'étape dont le tracé passe le plus près, de l'étape en cours jusqu'au bout (sans GPS dans le métro, on peut
     * ressortir bien plus loin) ; à 20 m près, la suivante (au bout de l'une, au début de l'autre : la station).
     */
    private fun choisisEtape(p: PointGeo) {
        val ecarts = (etape..etapes.lastIndex).map { i -> troncons[i].trace.takeIf { it.size >= 2 }?.let { Geodesie.surLigne(p, it)?.distance }
            ?: troncons[i].trace.firstOrNull()?.let { Geodesie.distance(p, it) } ?: Double.MAX_VALUE }
        val k = ecarts.indices.minByOrNull { ecarts[it] } ?: return
        if (ecarts[k] > TROP_LOIN_M) return
        etape += if (k + 1 < ecarts.size && ecarts[k + 1] <= ecarts[k] + EGALITE_M) k + 1 else k
    }

    private fun aLong(t: Troncon, p: PointGeo): Double {
        if (t.trace.size < 2) return 0.0
        val s = Geodesie.surLigne(p, t.trace) ?: return 0.0
        return t.cumuls[s.segment - 1] + Geodesie.distance(t.trace[s.segment - 1], s.point)
    }

    /** « Ensuite : la ligne 7 direction Mairie d'Ivry », « Ensuite : 3 min à pied vers le RER E (Magenta) ». */
    private fun ensuite(i: Int): String {
        val n = etapes.getOrNull(i + 1) ?: return ""
        if (!n.aPied) return "Ensuite : ${ItineraireTransports.ditLigne(n)}" + (n.direction.takeIf { it.isNotBlank() }?.let { " direction $it" } ?: "")
        val apres = etapes.getOrNull(i + 2)
        val m = ItineraireTransports.minutes(n.dureeS)
        return if (apres != null && !apres.aPied) "Ensuite : $m min à pied vers le ${ItineraireTransports.nomLigne(apres)} (${apres.depart.nom})"
        else "Ensuite : $m min à pied jusqu'à ${if (apres == null) destination else n.arrivee.nom}"
    }

    private fun minutesDites(m: Int) = if (m == 1) "1 minute" else "$m minutes"

    private companion object {
        /** Un arrêt est passé quand on l'a dépassé de cette distance le long du tracé. */
        const val PASSE_M = 40.0
        /** Encore à la station de départ d'une ligne (« Montez ») tant qu'on n'en est pas parti de plus. */
        const val DEPART_M = 80.0
        /** Arrivé à moins de cela du bout du trajet. */
        const val ARRIVEE_M = 30.0
        /** Deux étapes à égalité (le bout de l'une, le début de l'autre) : la plus avancée. */
        const val EGALITE_M = 20.0
        /** Plus loin que cela de tout tracé : la position ne change pas d'étape (un relevé faux). */
        const val TROP_LOIN_M = 400.0
    }
}
