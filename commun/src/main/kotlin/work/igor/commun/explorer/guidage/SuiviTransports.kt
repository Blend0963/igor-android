package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.DetailTransports
import work.igor.commun.explorer.EtapeTransport
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Pastille
import work.igor.commun.explorer.PointGeo
import java.time.OffsetDateTime
import kotlin.math.floor
import kotlin.math.max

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
 * Le suivi d'un trajet en transports, au plus simple. À chaque bon relevé (précis à [PRECIS_M] près), l'étape en
 * cours est celle dont le tracé passe le plus près (jamais en arrière ; à égalité au bout de l'étape, la suivante ;
 * plus loin que la suivante, sur deux relevés concordants), et, dans une ligne, les arrêts qui restent sont ceux qui
 * sont encore devant le long de son tracé (un arrêt sans position est placé entre ses voisins). Sous terre, sans bon
 * relevé depuis [SANS_GPS_MS], [tic] (chaque seconde) fait avancer le trajet d'après les heures de passage ; le
 * premier bon relevé reprend la main. Pas de recalcul : sous terre, le GPS se trompe trop pour en décider. L'arrivée
 * ne se déclare que sur un bon relevé près du bout. Chaque phrase n'est dite qu'une fois.
 */
class SuiviTransports(val detail: DetailTransports, private val destination: String) {
    private class Troncon(val trace: List<PointGeo>, val cumuls: DoubleArray, val arrets: DoubleArray, val fin: PointGeo?) {
        val longueur: Double get() = cumuls.lastOrNull() ?: 0.0
    }

    /** Un passage prévu : à cette abscisse de cette étape, à cette heure ; [bout] : l'arrivée de l'étape. */
    private class Passage(val etape: Int, val a: Double, val ms: Long, val bout: Boolean)

    private val etapes = detail.etapes
    private val troncons = etapes.map(::troncon)
    private var etape = 0
    /** L'abscisse du dernier bon relevé dans l'étape en cours. */
    private var aGps = 0.0
    private var dernierBonMs: Long? = null
    /** Une étape plus loin que la suivante, vue par un relevé : elle attend un deuxième relevé qui la confirme. */
    private var candidate: Int? = null
    private var arrive = false
    private val dits = mutableSetOf<String>()
    private val arriveeMs: Long? = instant(detail.arrInstant)
    private val passages: List<Passage> = horaires()

    val etapeEnCours: Int get() = etape

    private fun instant(iso: String): Long? = iso.takeIf { it.isNotBlank() }?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }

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
        return Troncon(t, c, a, e.arrivee.position ?: t.lastOrNull())
    }

    /** Les heures de passage connues, dans l'ordre du trajet (une heure qui reculerait est laissée de côté). */
    private fun horaires(): List<Passage> {
        val out = mutableListOf<Passage>()
        etapes.forEachIndexed { i, e ->
            val t = troncons[i]
            val ici = listOf(Triple(0.0, e.depart, false)) +
                e.intermediaires.mapIndexed { k, a -> Triple(t.arrets.getOrElse(k) { 0.0 }, a, false) } + Triple(t.longueur, e.arrivee, true)
            for ((a, arret, bout) in ici) {
                val ms = instant(arret.instant) ?: continue
                if (out.isNotEmpty() && ms < out.last().ms) continue
                out += Passage(i, a, ms, bout)
            }
        }
        return out
    }

    /** Où l'on devrait être à [maintenantMs] d'après les horaires : l'étape et l'abscisse ; null avant le premier départ. */
    private fun selonHoraires(maintenantMs: Long): Pair<Int, Double>? {
        val k = passages.indexOfLast { it.ms <= maintenantMs }
        if (k < 0) return null
        val n = passages[k]
        val s = passages.getOrNull(k + 1) ?: return n.etape to n.a
        if (s.etape == n.etape) {
            val f = if (s.ms > n.ms) (maintenantMs - n.ms).toDouble() / (s.ms - n.ms) else 1.0
            return n.etape to (n.a + (s.a - n.a) * f.coerceIn(0.0, 1.0))
        }
        // Arrivé au bout d'une étape avant le départ de la suivante : on l'attend à son départ (« Montez »).
        return if (n.bout && n.etape < etapes.lastIndex) (n.etape + 1) to 0.0 else n.etape to n.a
    }

    /**
     * Chaque seconde : sans bon relevé depuis [SANS_GPS_MS] (sous terre), le trajet avance d'après les horaires
     * (jamais derrière le dernier bon relevé), avec les mêmes phrases, une fois. null : rien à changer à l'écran.
     */
    fun tic(maintenantMs: Long): Pair<EnRouteTransports, List<Annonce>>? {
        if (arrive || etapes.isEmpty()) return null
        val depuis = dernierBonMs ?: maintenantMs.also { dernierBonMs = it }
        if (maintenantMs - depuis < SANS_GPS_MS) return null
        val (ih, ah) = selonHoraires(maintenantMs) ?: return null
        if (ih < etape) return null
        return vue(ih, if (ih == etape) max(ah, aGps) else ah, maintenantMs, null)
    }

    /**
     * La position du moment ([precisionM] : sa précision, null si inconnue) : ce qu'il faut montrer, et ce qu'il faut
     * dire (une fois). Un relevé imprécis ne change rien : l'écran reste au dernier bon relevé, ou suit les horaires.
     */
    fun avance(p: PointGeo, maintenantMs: Long, precisionM: Double? = null): Pair<EnRouteTransports, List<Annonce>> {
        if (arrive) return vue(etape, aGps, maintenantMs, null)
        if (precisionM != null && precisionM > PRECIS_M) {
            if (dernierBonMs == null) dernierBonMs = maintenantMs
            return tic(maintenantMs) ?: vue(etape, aGps, maintenantMs, null)
        }
        dernierBonMs = maintenantMs
        choisisEtape(p)
        aGps = aLong(troncons[etape], p)
        return vue(etape, aGps, maintenantMs, p)
    }

    /** Ce que l'écran montre à l'abscisse [a] de l'étape [i] ; [p] : le bon relevé (null : selon les horaires, jamais l'arrivée). */
    private fun vue(i: Int, a: Double, maintenantMs: Long, p: PointGeo?): Pair<EnRouteTransports, List<Annonce>> {
        val dit = mutableListOf<Annonce>()
        val e = etapes[i]
        val t = troncons[i]
        val prog = if (t.longueur > 0) (a / t.longueur).coerceIn(0.0, 1.0) else 0.0
        val parDurees = e.dureeS * (1 - prog) + etapes.drop(i + 1).sumOf { it.dureeS }
        // L'heure prévue tant qu'elle n'est pas passée ; ensuite (parti plus tard, train manqué), ce qui reste à faire.
        val prevu = arriveeMs?.takeIf { it > maintenantMs }
        val restantS = prevu?.let { (it - maintenantMs) / 1000.0 } ?: parDurees
        val arrivee = if (prevu != null) detail.arr.ifBlank { Formats.heure(prevu) } else Formats.heure(maintenantMs + (restantS * 1000).toLong())
        val avant = etapes.take(i).any { !it.aPied }
        val apres = etapes.drop(i + 1).count { !it.aPied }
        val correspondances = (if (e.aPied && !avant) apres - 1 else apres).coerceAtLeast(0)
        val suivante = etapes.getOrNull(i + 1)
        val ensuite = ensuite(i)

        if (arrive || (p != null && i == etapes.lastIndex && estArrive(t, p, a))) {
            arrive = true
            if (dits.add("a")) dit += Annonce("Vous êtes arrivé, $destination.", SorteAnnonce.VIRAGE)
            return EnRouteTransports(i, e.aPied, "Vous êtes arrivé", destination, null, null, 1.0, "", null, arrivee, 0.0, 0, arrive = true) to dit
        }

        val vu = if (e.aPied) {
            val m = ItineraireTransports.minutes(e.dureeS)
            val reste = "${ItineraireTransports.minutes(e.dureeS * (1 - prog))} min · ${Formats.distance(max(0.0, t.longueur - a))}"
            val precedente = etapes.getOrNull(i - 1)
            when {
                precedente != null && !precedente.aPied && suivante != null && !suivante.aPied -> {
                    val station = suivante.depart.nom
                    if (dits.add("c$i")) dit += Annonce("Correspondance : marchez ${minutesDites(m)} vers le ${ItineraireTransports.nomLigne(suivante)}" +
                        (if (station.isBlank()) "." else ", à $station."), SorteAnnonce.VIRAGE)
                    EnRouteTransports(i, true, "Correspondance : marchez $m min vers le ${ItineraireTransports.nomLigne(suivante)}",
                        if (station.isBlank()) "" else "jusqu'à $station", null, null, prog, ensuite, null, arrivee, restantS, correspondances)
                }
                else -> {
                    val vers = (if (suivante == null) destination else if (!suivante.aPied) suivante.depart.nom else e.arrivee.nom)
                        .ifBlank { if (suivante != null && !suivante.aPied) "la station" else "l'étape suivante" }
                    if (dits.add("w$i")) dit += Annonce("Marchez jusqu'à $vers, ${minutesDites(m)}.", SorteAnnonce.VIRAGE)
                    EnRouteTransports(i, true, "Marchez jusqu'à $vers", reste, null, null, prog, ensuite, null, arrivee, restantS, correspondances)
                }
            }
        } else {
            val restants = (e.arrets - passes(e, t, a)).coerceAtLeast(0)
            val montez = restants == e.arrets && a < DEPART_M
            val k = ItineraireTransports.couleur(e)
            val pastille = ItineraireTransports.pastille(e)
            if (montez) {
                if (dits.add("m$i")) dit += Annonce("Montez dans ${ItineraireTransports.ditLigne(e)}" +
                    (e.direction.takeIf { it.isNotBlank() }?.let { ", direction $it" } ?: "") + ".", SorteAnnonce.VIRAGE)
                val d = listOf(e.direction.takeIf { it.isNotBlank() }?.let { "direction $it" }, ItineraireTransports.quai(e.depart.quai).ifBlank { null }).filterNotNull().joinToString(" · ")
                EnRouteTransports(i, false, "Montez dans ${ItineraireTransports.ditLigne(e)}", d, pastille, k, prog, ensuite, restants, arrivee, restantS, correspondances)
            } else {
                val nom = e.arrivee.nom
                if (restants == 2 && dits.add("d2-$i")) dit += Annonce(if (nom.isBlank()) "Descendez dans 2 arrêts." else "Descendez à $nom dans 2 arrêts.", SorteAnnonce.VIRAGE)
                if (restants == 1 && dits.add("d1-$i")) dit += Annonce(if (nom.isBlank()) "Descendez au prochain arrêt." else "Descendez au prochain arrêt : $nom.", SorteAnnonce.VIRAGE)
                val min = "${ItineraireTransports.minutes(e.dureeS * (1 - prog))} min"
                val d = when {
                    restants >= 2 -> "dans $restants arrêts · $min"
                    restants == 1 -> "au prochain arrêt · $min"
                    else -> "maintenant"
                }
                EnRouteTransports(i, false, if (nom.isBlank()) "Descendez" else "Descendez à $nom", d, pastille, k, prog, ensuite, restants, arrivee, restantS, correspondances)
            }
        }
        return vu to dit
    }

    /**
     * Les arrêts passés à l'abscisse [a] : ceux qu'on a dépassés de [PASSE_M] ; si igor-geo en annonce plus qu'il n'en
     * détaille (80 au plus), au prorata du tracé, comme s'ils étaient également espacés.
     */
    private fun passes(e: EtapeTransport, t: Troncon, a: Double): Int =
        if (t.arrets.size >= e.arrets || t.longueur <= 0) t.arrets.count { it < a - PASSE_M }
        else floor(max(0.0, a - PASSE_M) * e.arrets / t.longueur).toInt().coerceAtMost(e.arrets - 1)

    /** Arrivé : tout près du bout, ou au bout du tracé et dessus (pas sur une rue parallèle, au niveau de la destination). */
    private fun estArrive(t: Troncon, p: PointGeo, a: Double): Boolean {
        if (t.fin != null && Geodesie.distance(p, t.fin) < ARRIVEE_M) return true
        if (t.trace.size < 2 || t.longueur - a >= ARRIVEE_M) return false
        return (Geodesie.surLigne(p, t.trace)?.distance ?: Double.MAX_VALUE) < SUR_LE_TRACE_M
    }

    /**
     * L'étape dont le tracé passe le plus près, de l'étape en cours jusqu'au bout (sans GPS dans le métro, on peut
     * ressortir bien plus loin) ; à 20 m près, la suivante, mais seulement au bout de l'une (la station). On ne quitte
     * l'étape en cours qu'à son bout ou loin d'elle ; plus loin que la suivante, sur deux relevés concordants.
     */
    private fun choisisEtape(p: PointGeo) {
        val ecarts = (etape..etapes.lastIndex).map { i -> ecart(troncons[i], p) }
        var k = ecarts.indices.minByOrNull { ecarts[it] } ?: return
        if (ecarts[k] > TROP_LOIN_M) { candidate = null; return }
        fun auBout(j: Int): Boolean { val t = troncons[etape + j]; return t.trace.size < 2 || aLong(t, p) >= t.longueur - FIN_M }
        if (k + 1 < ecarts.size && ecarts[k + 1] <= ecarts[k] + EGALITE_M && auBout(k)) k++
        val cible = etape + k
        when {
            cible == etape -> candidate = null
            !auBout(0) && ecarts[0] <= QUITTE_M -> candidate = null
            cible == etape + 1 || candidate == cible -> { etape = cible; candidate = null }
            else -> candidate = cible
        }
    }

    private fun ecart(t: Troncon, p: PointGeo): Double = t.trace.takeIf { it.size >= 2 }?.let { Geodesie.surLigne(p, it)?.distance }
        ?: t.trace.firstOrNull()?.let { Geodesie.distance(p, it) } ?: Double.MAX_VALUE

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
        /** Un relevé moins précis que cela (le réseau, sous terre) ne fait pas avancer le trajet. */
        const val PRECIS_M = 50.0
        /** Sans bon relevé depuis cela, les horaires font avancer le trajet. */
        const val SANS_GPS_MS = 25_000L
        /** Le bout d'une étape : à moins de cela de sa fin, le long du tracé. */
        const val FIN_M = 60.0
        /** Plus loin que cela du tracé de l'étape en cours, on l'a quittée (même avant son bout). */
        const val QUITTE_M = 40.0
        /** Sur le tracé, à cela près (l'arrivée). */
        const val SUR_LE_TRACE_M = 40.0
    }
}
