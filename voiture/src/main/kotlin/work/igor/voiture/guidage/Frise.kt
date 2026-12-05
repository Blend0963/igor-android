package work.igor.voiture.guidage

import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/*
 * La frise « devant vous » (igor-drive-card, drawFrieze) : les 30 prochains km, « vous » fixe à gauche et la route
 * qui vient vers lui. Entre deux trames, les distances sont prolongées avec la vitesse OBD (12 s au plus) : les
 * points glissent. Tout est donné en parts de la LARGEUR DE LA PISTE (0 à 1) : « vous » est à 0,025, le bout de la
 * route à 0,97 ; l'écran n'a plus qu'à poser les points, les tronçons et les bandes.
 */

/** Les teintes de l'original (l'écran peut les reprendre ou prendre celles de sa palette). */
enum class TeinteFrise(val hex: String) {
    Route("#59d0e0"), Radar("#e5a04c"), Station("#5cc28f"), Ralenti("#e5823b"), Bouchon("#e5323b"), TronconRalenti("#f08c1a"), Peage("#c792ea"),
    Pluie("#6cc4f5"), Neige("#e8e4dc"), Verglas("#7fe0ff"), Brouillard("#9aa3ad"), Orage("#c792ea"), Vent("#e5a04c"),
    Etape("#e8e4dc"), Arrivee("#e8e4dc"), Suite("#8a9099"),
}

enum class SorteFrise { Radar, Station, Bouchon, Peage, Meteo, Etape, Arrivee, Suite }

/** Le motif d'une bande de météo : plein, pointillé (pluie), ou deux teintes alternées (verglas : cyan et blanc). */
enum class MotifBande { Plein, Pointille, Alterne }

/** Un phénomène de météo du trajet : son symbole, sa teinte, le motif de sa bande, son conseil. */
enum class MeteoRoute(val cle: String, val symbole: String, val teinte: TeinteFrise, val motif: MotifBande, val conseil: String) {
    Pluie("rain", "☂", TeinteFrise.Pluie, MotifBande.Pointille, "distances doublées"),
    Neige("snow", "❄", TeinteFrise.Neige, MotifBande.Plein, "route glissante, vitesse réduite"),
    Verglas("ice", "❄", TeinteFrise.Verglas, MotifBande.Alterne, "verglas possible, freinage doux"),
    Brouillard("fog", "≋", TeinteFrise.Brouillard, MotifBande.Plein, "feux de brouillard, 50 km/h sous 50 m"),
    Orage("storm", "⚡", TeinteFrise.Orage, MotifBande.Plein, "s'arrêter sur une aire en cas de grêle"),
    Vent("wind", "≈", TeinteFrise.Vent, MotifBande.Plein, "tenir le volant, prudence aux camions");

    companion object { fun de(cle: String?): MeteoRoute = entries.firstOrNull { it.cle == cle } ?: Pluie }
}

/** Un point de la frise. */
data class PointFrise(
    /** Stable d'une seconde à l'autre (sorte et libellé) : le point glisse au lieu de sauter. */
    val id: String,
    val sorte: SorteFrise,
    /** Sa place sur la piste, de 0 à 1. */
    val x: Double,
    /** Sa distance prolongée, en mètres (négative : juste derrière). */
    val m: Double,
    val symbole: String,
    val teinte: TeinteFrise,
    /** Sous le point : le prix d'une station (« 1,689 € »), le nom d'une météo ; vide pour le reste. */
    val etiquette: String,
    /** Son étiquette s'efface (trop près de la précédente) ; le point reste. */
    val muette: Boolean,
    /** Le point bat : un radar à moins de 1,5 km, un autre point à moins de 400 m. */
    val bat: Boolean,
    /** Près du bord droit (au-delà de 0,90) : l'étiquette s'aligne à droite. */
    val auBout: Boolean,
    /** Passé (distance négative) : le point est transparent. */
    val passe: Boolean,
    /** « dans 3 min », « vers 18:05 » ; vide une fois dessus. */
    val quand: String,
    /** Le point de la trame (nul pour l'arrivée et la suite). */
    val source: PointDevant? = null,
)

/** Un tronçon coloré de la route (ralenti ou bouchon), sur sa vraie longueur, avec la largeur de son fondu. */
data class TronconFrise(val de: Double, val a: Double, val fondu: Double, val niveau: Int, val teinte: TeinteFrise)

/** Une bande de météo sous la route. */
data class BandeMeteo(
    val id: String, val de: Double, val largeur: Double, val meteo: MeteoRoute, val nom: String,
    /** La longueur qui reste à traverser, en mètres. */
    val longueurM: Double,
    /** « pluie pendant 12 km · vers 18:05 ». */
    val resume: String,
)

/** Les tirets de la route : ils défilent à la vitesse de la voiture, immobiles à l'arrêt. */
data class Tirets(val defilent: Boolean, val periodeS: Double)

data class VueFrise(
    /** « 14 km · 22 min · arrivée 18:27 · 7 °C pluie », ou « les 30 prochains km · arrivée 18:27 · … ». */
    val enTete: String,
    val resteM: Double,
    val porteeM: Double,
    val arriveeDansLaFrise: Boolean,
    val tirets: Tirets,
    val troncons: List<TronconFrise>,
    val bandes: List<BandeMeteo>,
    /** Triés par distance. */
    val points: List<PointFrise>,
)

object Frise {
    const val PORTEE_M = 30_000.0
    const val PORTEE_MIN_M = 500.0
    /** La prolongation des distances à la vitesse OBD : 12 s au plus. */
    const val PROLONGE_S = 12.0
    const val ICI = 0.025
    const val BOUT = 0.97
    const val EN_TETE_DEGRADE = "radars : liste officielle · sans stations"

    /** Les mètres parcourus depuis la réception de la trame, à la vitesse OBD (12 s au plus). */
    fun parcourus(recueA: Long, maintenant: Long, vitesseKmh: Double?): Double =
        ((maintenant - recueA) / 1000.0).coerceIn(0.0, PROLONGE_S) * max(0.0, vitesseKmh ?: 0.0) / 3.6

    /** Les secondes d'ici à un point à [m] mètres : au rythme du temps restant du trajet, sinon à la vitesse (8 m/s au moins). */
    fun secondesJusqua(m: Double, trame: TrameGuidage, vitesseKmh: Double?): Double {
        val r = trame.reste
        return if (r != null && r.m > 0 && r.s > 0) r.s.toDouble() * m / r.m else m / max((vitesseKmh ?: 0.0) / 3.6, 8.0)
    }

    /** « dans 3 min » à moins de 90 s, sinon « vers 18:05 ». */
    fun quand(m: Double, trame: TrameGuidage, vitesseKmh: Double?, maintenant: Long, fuseau: ZoneId): String {
        if (m <= 0) return ""
        val s = secondesJusqua(m, trame, vitesseKmh)
        return if (s < 90) "dans ${max(1, (s / 60).roundToInt())} min" else "vers " + Mots.heure(maintenant + (s * 1000).toLong(), fuseau)
    }

    /**
     * La frise de [trame] (reçue à [recueA]), à l'instant [maintenant] ; nul quand elle ne guide pas (pas de frise).
     * [degrade] : la trame vient du mode dégradé (en-tête « radars : liste officielle · sans stations »).
     */
    fun vue(trame: TrameGuidage, recueA: Long, maintenant: Long, vitesseKmh: Double?, fuseau: ZoneId = ZoneId.systemDefault(), degrade: Boolean = false): VueFrise? {
        if (!trame.guide) return null
        val gone = if (degrade) 0.0 else parcourus(recueA, maintenant, vitesseKmh)
        val reste = max(0.0, (trame.reste?.m ?: 0) - gone)
        val portee = max(PORTEE_MIN_M, min(reste, PORTEE_M))
        fun part(d: Double) = (d / portee).coerceIn(0.0, 1.0)
        fun x(d: Double) = ICI + part(d) * (BOUT - ICI)

        val r = trame.reste
        val meteoArrivee = trame.meteoArrivee?.let { "${it.temp} °C" + if (it.texte.isNotEmpty()) " " + it.texte.lowercase() else "" }.orEmpty()
        val arrivee = r?.let { "arrivée " + Mots.heure(it.arrivee, fuseau) }.orEmpty()
        val enTete = when {
            degrade -> listOf(EN_TETE_DEGRADE)
            reste <= PORTEE_M -> listOf(Mots.metres((reste / 100).roundToLong() * 100.0), r?.let { "${Mots.minutes(it.s.toDouble())} min" }.orEmpty(), arrivee, meteoArrivee)
            else -> listOf("les 30 prochains km", arrivee, meteoArrivee)
        }.filter { it.isNotEmpty() }.joinToString(" · ")

        val kmh = max(0.0, vitesseKmh ?: 0.0)
        val tirets = Tirets(kmh >= 3, if (kmh >= 3) 44 / (20 + kmh * 0.9) else 0.0)

        class Ev(val p: PointDevant, val d: Double) { val len = (p.long ?: 0).toDouble(); val niveau = p.niveau ?: 2 }
        val evs = trame.devant.map { Ev(it, it.m - gone) }

        val troncons = evs.filter { it.p.t == SortePoint.Bouchon && it.d + it.len > 0 && it.d < portee }.map { e ->
            val a = part(e.d); val z = part(e.d + max(e.len, portee / 60))
            val echelle = BOUT - ICI
            TronconFrise(ICI + a * echelle, ICI + z * echelle, min(0.02, (z - a) / 3) * echelle, e.niveau, if (e.niveau == 2) TeinteFrise.Bouchon else TeinteFrise.TronconRalenti)
        }
        val bandes = evs.filter { it.p.t == SortePoint.Meteo && it.d + it.len > 0 && it.d < portee }.map { e ->
            val k = MeteoRoute.de(e.p.sorte)
            val x0 = x(max(e.d, 0.0)); val x1 = x(min(portee, e.d + max(e.len, portee / 60)))
            val longueur = max(0.0, e.len + min(e.d, 0.0))
            val q = quand(e.d, trame, vitesseKmh, maintenant, fuseau)
            val resume = e.p.nom.lowercase() + (if (longueur > 0) " pendant " + Mots.metres(longueur) else "") + if (q.isNotEmpty()) " · $q" else ""
            BandeMeteo("${e.p.sorte.orEmpty()}|${e.p.nom}", x0, max(0.01, x1 - x0), k, e.p.nom, longueur, resume)
        }

        class Brut(val id: String, val sorte: SorteFrise, val d: Double, val symbole: String, val teinte: TeinteFrise, val etiquette: String, val source: PointDevant?)
        val bruts = evs.filter { it.d > -150 && it.d <= portee }.map { e ->
            val p = e.p
            val wk = if (p.t == SortePoint.Meteo) MeteoRoute.de(p.sorte) else null
            // Sous les points, seulement le prix des stations (et le nom d'une météo) : le reste rendait la frise illisible.
            val etiquette = when {
                p.t == SortePoint.Station && p.prix != null -> Mots.virgule(p.prix!!, 3) + " €"
                wk != null -> p.nom.lowercase()
                else -> ""
            }
            when (p.t) {
                SortePoint.Radar -> Brut("c|${p.nom}", SorteFrise.Radar, e.d, "📷", TeinteFrise.Radar, etiquette, p)
                SortePoint.Station -> Brut("f|${p.nom}", SorteFrise.Station, e.d, "⛽", TeinteFrise.Station, etiquette, p)
                SortePoint.Bouchon -> Brut("j|${p.nom}", SorteFrise.Bouchon, e.d, "!", if (e.niveau == 2) TeinteFrise.Bouchon else TeinteFrise.Ralenti, etiquette, p)
                SortePoint.Peage -> Brut("p|${p.nom}", SorteFrise.Peage, e.d, "€", TeinteFrise.Peage, etiquette, p)
                SortePoint.Meteo -> Brut("w|${p.nom}", SorteFrise.Meteo, e.d, wk!!.symbole, wk.teinte, etiquette, p)
                SortePoint.Etape -> Brut("e|${p.nom}", SorteFrise.Etape, e.d, "⚐", TeinteFrise.Etape, etiquette, p)
            }
        }.toMutableList()
        val dansLaFrise = reste <= PORTEE_M
        bruts += if (dansLaFrise) Brut("dest", SorteFrise.Arrivee, reste, "⚑", TeinteFrise.Arrivee, "", null) else Brut("more", SorteFrise.Suite, portee, "›", TeinteFrise.Suite, "", null)

        val vus = mutableSetOf<String>()
        var dernierX = -1.0
        val points = bruts.sortedBy { it.d }.map { q ->
            var id = q.id
            while (!vus.add(id)) id += "'"
            val px = x(max(q.d, 0.0))
            val bat = (q.sorte == SorteFrise.Radar && q.d < 1500) || (q.sorte != SorteFrise.Arrivee && q.sorte != SorteFrise.Suite && q.d < 400)
            // Deux étiquettes trop proches : la plus lointaine s'efface (son point reste).
            val muette = q.etiquette.isNotEmpty() && px - dernierX < 0.11
            if (q.etiquette.isNotEmpty() && !muette) dernierX = px
            PointFrise(id, q.sorte, px, q.d, q.symbole, q.teinte, q.etiquette, muette, bat, px > 0.90, q.d < 0,
                if (q.sorte == SorteFrise.Suite) "" else quand(q.d, trame, vitesseKmh, maintenant, fuseau), q.source)
        }
        return VueFrise(enTete, reste, portee, dansLaFrise, tirets, troncons, bandes, points)
    }
}
