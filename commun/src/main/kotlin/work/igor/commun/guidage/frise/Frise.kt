package work.igor.commun.guidage.frise

import work.igor.commun.explorer.guidage.PrixPeages

import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/*
 * La frise « devant vous » (igor-drive-card, drawFrieze ; croquis 79, variante A) : les 30 prochains km, « vous » fixe
 * à gauche et la route qui vient vers lui. Entre deux trames, les distances sont prolongées avec la vitesse OBD (12 s
 * au plus) : les points glissent. Tout est donné en parts de la LARGEUR DE LA PISTE (0 à 1) : « vous » est à 0,025, le
 * bout de la route à 0,97 ; l'écran n'a plus qu'à poser les groupes, les tronçons, les voiles et les étiquettes.
 *
 * Croquis 79 : les points proches (à moins de 34 dp) deviennent un seul groupe, posé au plus proche, avec l'icône la
 * plus importante (radar d'abord), son nombre et la deuxième sorte ; la météo a sa propre rangée (son icône, son nom
 * et sa longueur) ; les étiquettes se posent par priorité (météo, puis prix) et celle qui gêne se tait. Plus aucun
 * caractère ni émoji : chaque point porte une [IconeFrise], dessinée par l'écran.
 */

/** Les teintes de la frise (l'écran les prend dans la palette d'Igor, `Couleurs`). */
enum class TeinteFrise(val hex: String) {
    Route("#59d0e0"), Radar("#e2a94a"), Station("#5cc28f"), Ralenti("#f08c1a"), Bouchon("#e0372f"), TronconRalenti("#f08c1a"), Peage("#6cc4f5"),
    Pluie("#6cc4f5"), Neige("#ece7de"), Verglas("#59d0e0"), Brouillard("#9a948a"), Orage("#b48ce0"), Vent("#e2a94a"),
    Alerte("#e0372f"), Aire("#5cc28f"),
    Etape("#ece7de"), Arrivee("#ece7de"), Suite("#6b665e"),
}

enum class SorteFrise { Radar, Station, Bouchon, Peage, Meteo, Etape, Arrivee, Suite, Alerte, Aire }

/**
 * L'icône d'un point (croquis 79) : une par sorte, dessinée par l'écran. [rang] : l'ordre d'importance dans un groupe
 * (accident et route fermée > radar et danger > bouchon > ralenti > péage, voie et travaux > station et aire > étape > arrivée). [meteo] : pastille carrée arrondie (la route : ronde).
 */
enum class IconeFrise(val nom: String, val pluriel: String, val teinte: TeinteFrise, val meteo: Boolean, val rang: Int) {
    Accident("accident", "accidents", TeinteFrise.Alerte, false, 0),
    Ferme("route fermée", "routes fermées", TeinteFrise.Alerte, false, 0),
    Danger("danger", "dangers", TeinteFrise.Radar, false, 1),
    Panne("véhicule arrêté", "véhicules arrêtés", TeinteFrise.Radar, false, 1),
    Radar("radar", "radars", TeinteFrise.Radar, false, 1),
    Bouchon("bouchon", "bouchons", TeinteFrise.Bouchon, false, 2),
    Ralenti("ralenti", "ralentis", TeinteFrise.Ralenti, false, 3),
    Peage("péage", "péages", TeinteFrise.Peage, false, 4),
    Voie("voie fermée", "voies fermées", TeinteFrise.Alerte, false, 4),
    Travaux("travaux", "travaux", TeinteFrise.Radar, false, 4),
    Station("station", "stations", TeinteFrise.Station, false, 5),
    Aire("aire", "aires", TeinteFrise.Aire, false, 5),
    Etape("étape", "étapes", TeinteFrise.Etape, false, 6),
    Arrivee("arrivée", "arrivées", TeinteFrise.Arrivee, false, 7),
    Suite("la suite", "la suite", TeinteFrise.Suite, false, 9),
    Brouillard("brouillard", "brouillard", TeinteFrise.Brouillard, true, 10),
    Pluie("pluie", "pluie", TeinteFrise.Pluie, true, 10),
    Neige("neige", "neige", TeinteFrise.Neige, true, 10),
    Verglas("verglas", "verglas", TeinteFrise.Verglas, true, 10),
    Vent("vent", "vent", TeinteFrise.Vent, true, 10),
    Orage("orage", "orage", TeinteFrise.Orage, true, 10);

    /** « 3 radars », « 1 station ». */
    fun compte(n: Int): String = "$n " + if (n > 1) pluriel else nom

    companion object {
        /** Les icônes de la légende (« ? »), dans l'ordre du croquis. */
        val LEGENDE: List<IconeFrise> = entries.filter { it != Suite }

        /** L'icône d'une alerte de la trame ([PointDevant.sorte]). */
        fun alerte(sorte: String?): IconeFrise = when (sorte) {
            "accident" -> Accident; "panne" -> Panne; "ferme" -> Ferme; "voie" -> Voie; "travaux" -> Travaux; else -> Danger
        }
    }
}

/** Un phénomène de météo du trajet : son icône (et sa teinte), son conseil. */
enum class MeteoRoute(val cle: String, val icone: IconeFrise, val conseil: String) {
    Pluie("rain", IconeFrise.Pluie, "distances doublées"),
    Neige("snow", IconeFrise.Neige, "route glissante, vitesse réduite"),
    Verglas("ice", IconeFrise.Verglas, "verglas possible, freinage doux"),
    Brouillard("fog", IconeFrise.Brouillard, "feux de brouillard, 50 km/h sous 50 m"),
    Orage("storm", IconeFrise.Orage, "s'arrêter sur une aire en cas de grêle"),
    Vent("wind", IconeFrise.Vent, "tenir le volant, prudence aux camions");

    val teinte: TeinteFrise get() = icone.teinte

    companion object { fun de(cle: String?): MeteoRoute = entries.firstOrNull { it.cle == cle } ?: Pluie }
}

/** Un point de la frise. */
data class PointFrise(
    /** Stable d'une seconde à l'autre (sorte et libellé) : le point glisse au lieu de sauter. */
    val id: String,
    val sorte: SorteFrise,
    val icone: IconeFrise,
    /** Sa place sur la piste, de 0 à 1. */
    val x: Double,
    /** Sa distance prolongée, en mètres (négative : juste derrière, ou dans la zone de météo qu'on traverse). */
    val m: Double,
    val teinte: TeinteFrise,
    /** Le prix d'une station (« 1,689 € »), le nom d'une météo ; vide pour le reste. Écrit sous le point selon [VueFrise.etiquettes]. */
    val etiquette: String,
    /** Le point est proche (un radar à moins de 1,5 km, un autre point à moins de 400 m) : son contour s'épaissit. */
    val bat: Boolean,
    /** Près du bord droit (au-delà de 0,90). */
    val auBout: Boolean,
    /** Passé (distance négative) : le point est transparent. */
    val passe: Boolean,
    /** « dans 3 min », « vers 18:05 » ; vide une fois dessus. */
    val quand: String,
    /** Le point de la trame (nul pour l'arrivée et la suite). */
    val source: PointDevant? = null,
)

/**
 * Un groupe de points proches (croquis 79, variante A), posé au plus proche : on ne croit jamais un radar plus loin
 * qu'il n'est. Il porte l'icône de la sorte la plus importante ([principal]) et son nombre, et la deuxième sorte
 * ([second]) avec le sien. Un point seul est un groupe d'un point, qui garde son [id].
 */
data class GroupeFrise(
    /** Celui du point seul ; « g| » + celui du plus proche pour un groupe de plusieurs. */
    val id: String,
    val x: Double,
    val m: Double,
    val principal: IconeFrise,
    val compte: Int,
    val second: IconeFrise?,
    val compteSecond: Int,
    /** Ses points, du plus proche au plus loin. */
    val points: List<PointFrise>,
) {
    val seul: Boolean get() = points.size == 1
    val passe: Boolean get() = points.all { it.passe }
    val bat: Boolean get() = points.any { it.bat }

    /** « 3 radars, 1 station ». */
    val libelle: String get() = points.groupBy { it.icone }.entries.sortedBy { it.key.rang }.joinToString(", ") { (k, l) -> k.compte(l.size) }

    companion object { const val PREFIXE = "g|" }
}

/** Un tronçon coloré de la route (ralenti ou bouchon), sur sa vraie longueur, avec la largeur de son fondu. */
data class TronconFrise(val de: Double, val a: Double, val fondu: Double, val niveau: Int, val teinte: TeinteFrise)

/** Une zone de météo : un voile en dégradé autour de la route, fondu aux deux bouts (la limite est une estimation). */
data class BandeMeteo(
    val id: String, val de: Double, val largeur: Double, val meteo: MeteoRoute, val nom: String,
    /** La longueur qui reste à traverser, en mètres. */
    val longueurM: Double,
    /** « pluie pendant 12 km · vers 18:05 ». */
    val resume: String,
    /** « brouillard · 7,5 km » : écrit sur la rangée météo, à l'entrée de la zone. */
    val libelle: String = "",
    /** Le point de la zone ([PointFrise.id]) : le toucher de son étiquette ouvre sa vignette. */
    val pointId: String = "",
)

enum class SorteEtiquette { Meteo, Prix, Distance }

/** Une étiquette de la rangée du dessous, posée (celles qui gênaient se sont tues). */
data class EtiquetteFrise(
    /** Le point qu'elle nomme ([PointFrise.id]) : son toucher ouvre sa vignette. */
    val id: String,
    val sorte: SorteEtiquette,
    val texte: String,
    /** Son bord gauche et sa largeur, en parts de la piste (la météo : sa pastille comprise). */
    val de: Double,
    val largeur: Double,
    val icone: IconeFrise?,
    val teinte: TeinteFrise,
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
    /** Tous les points, triés par distance (la météo comprise) : ce que les vignettes décrivent. */
    val points: List<PointFrise>,
    /** Ce que l'écran pose sur la route : les points hors météo, regroupés. */
    val groupes: List<GroupeFrise> = emptyList(),
    /** La rangée du dessous : la météo, puis les prix, posés sans se gêner. */
    val etiquettes: List<EtiquetteFrise> = emptyList(),
    /** Une étape reste avant l'arrivée : la route est turquoise jusqu'à elle (croquis 106), violette après. */
    val versEtape: Boolean = false,
    /** La place (de ICI à BOUT) de la prochaine étape quand elle est dans la frise ; null : au-delà, ou aucune. */
    val etapeX: Double? = null,
) {
    /** La place (de 0 à 1) d'un point ou d'un groupe : sa vignette se pose au-dessus. */
    fun place(id: String): Double? = points.firstOrNull { it.id == id }?.x ?: groupes.firstOrNull { it.id == id }?.x

    fun groupe(id: String): GroupeFrise? = groupes.firstOrNull { it.id == id }
}

object Frise {
    const val PORTEE_M = 30_000.0
    const val PORTEE_MIN_M = 500.0
    /** La prolongation des distances à la vitesse OBD : 12 s au plus. */
    const val PROLONGE_S = 12.0
    const val ICI = 0.025
    const val BOUT = 0.97
    const val EN_TETE_DEGRADE = "radars : liste officielle · sans stations"

    /** La largeur de la piste sur la planche de l'écran Route (frise de 736, marges de 15). */
    const val PISTE_DP = 706.0
    /** Deux pastilles plus proches que cela se regroupent (croquis 79). */
    const val GROUPE_DP = 34.0
    /** Le rayon d'une pastille, celui de la petite pastille de la deuxième sorte et sa place (derrière, à droite et en bas). */
    const val RAYON_DP = 15.0
    const val RAYON_SECOND_DP = 9.0
    const val SECOND_DX_DP = 13.0
    const val SECOND_DY_DP = 11.0
    /** La pastille d'une étiquette de météo et l'écart entre deux étiquettes. */
    const val PASTILLE_METEO_DP = 21.0
    const val ECART_ETIQUETTES_DP = 6.0
    /** La taille des textes de la rangée du dessous (sp sur la planche) et la largeur moyenne d'un caractère de Barlow (em). */
    const val TAILLE_ETIQUETTE = 13.5
    const val CHASSE = 0.5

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

    /** La largeur estimée d'un texte de la rangée du dessous, en dp de la planche. */
    fun largeurTexteDp(t: String): Double = t.length * TAILLE_ETIQUETTE * CHASSE

    /**
     * La frise de [trame] (reçue à [recueA]), à l'instant [maintenant] ; nul quand elle ne guide pas (pas de frise).
     * [degrade] : la trame vient du mode dégradé (en-tête « radars : liste officielle · sans stations »).
     * [pisteDp] : la largeur de la piste, pour le regroupement et les étiquettes. [porteeMax] : la longueur montrée au
     * plus (30 km sur l'autoradio ; tout le trajet restant sur la barre d'Explorer, croquis 93). [groupeDp] : deux points
     * plus proches que cela se regroupent ; un écran aux pastilles plus grandes donne la place des siennes. [distances] :
     * la distance sous chaque point qui n'a pas déjà son prix (croquis 247).
     */
    fun vue(
        trame: TrameGuidage, recueA: Long, maintenant: Long, vitesseKmh: Double?, fuseau: ZoneId = ZoneId.systemDefault(), degrade: Boolean = false,
        pisteDp: Double = PISTE_DP, porteeMax: Double = PORTEE_M, groupeDp: Double = GROUPE_DP, distances: Boolean = false,
    ): VueFrise? {
        if (!trame.guide) return null
        val gone = if (degrade) 0.0 else parcourus(recueA, maintenant, vitesseKmh)
        val reste = max(0.0, (trame.reste?.m ?: 0) - gone)
        val portee = max(PORTEE_MIN_M, min(reste, porteeMax))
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

        // Les points : la météo reste tant qu'on est dans sa zone (son étiquette se touche), le reste jusqu'à 150 m derrière.
        class Brut(val id: String, val sorte: SorteFrise, val icone: IconeFrise, val d: Double, val etiquette: String, val source: PointDevant?, val dansZone: Boolean = false)
        val bruts = evs.filter { (it.d > -150 || (it.p.t == SortePoint.Meteo && it.d + it.len > 0)) && it.d <= portee }.map { e ->
            val p = e.p
            when (p.t) {
                SortePoint.Radar -> Brut("c|${p.nom}", SorteFrise.Radar, IconeFrise.Radar, e.d, "", p)
                SortePoint.Station -> Brut("f|${p.nom}", SorteFrise.Station, IconeFrise.Station, e.d, p.prix?.let { Mots.virgule(it, 3) + " €" }.orEmpty(), p)
                SortePoint.Bouchon -> Brut("j|${p.nom}", SorteFrise.Bouchon, if (e.niveau == 2) IconeFrise.Bouchon else IconeFrise.Ralenti, e.d, "", p)
                SortePoint.Peage -> Brut("p|${p.nom}", SorteFrise.Peage, IconeFrise.Peage, e.d, PrixPeages.etiquette(p.prix, p.estime), p)
                SortePoint.Meteo -> Brut("w|${p.nom}", SorteFrise.Meteo, MeteoRoute.de(p.sorte).icone, e.d, p.nom.lowercase(), p, dansZone = e.d < 0)
                SortePoint.Alerte -> Brut("i|${p.id}", SorteFrise.Alerte, IconeFrise.alerte(p.sorte), e.d, retard(p.retardMin), p)
                SortePoint.Aire -> Brut("a|${p.nom}", SorteFrise.Aire, IconeFrise.Aire, e.d, p.prix?.let { Mots.virgule(it, 3) + " €" }.orEmpty(), p)
                SortePoint.Etape -> Brut("e|${p.nom}", SorteFrise.Etape, IconeFrise.Etape, e.d, "", p)
            }
        }.toMutableList()
        val dansLaFrise = reste <= porteeMax
        bruts += if (dansLaFrise) Brut("dest", SorteFrise.Arrivee, IconeFrise.Arrivee, reste, "", null) else Brut("more", SorteFrise.Suite, IconeFrise.Suite, portee, "", null)

        val vus = mutableSetOf<String>()
        val points = bruts.sortedBy { it.d }.map { q ->
            var id = q.id
            while (!vus.add(id)) id += "'"
            val px = x(max(q.d, 0.0))
            val bat = (q.sorte == SorteFrise.Radar && q.d < 1500) || (q.sorte != SorteFrise.Arrivee && q.sorte != SorteFrise.Suite && q.sorte != SorteFrise.Meteo && q.d < 400)
            PointFrise(id, q.sorte, q.icone, px, q.d, q.icone.teinte, q.etiquette, bat, px > 0.90, q.d < 0 && !q.dansZone,
                if (q.sorte == SorteFrise.Suite) "" else quand(q.d, trame, vitesseKmh, maintenant, fuseau), q.source)
        }

        val bandes = points.filter { it.sorte == SorteFrise.Meteo }.mapNotNull { pt ->
            val p = pt.source ?: return@mapNotNull null
            val len = (p.long ?: 0).toDouble()
            val d = pt.m
            if (d + len <= 0 || d >= portee) return@mapNotNull null
            val k = MeteoRoute.de(p.sorte)
            val x0 = x(max(d, 0.0)); val x1 = x(min(portee, d + max(len, portee / 60)))
            val longueur = max(0.0, len + min(d, 0.0))
            val q = quand(d, trame, vitesseKmh, maintenant, fuseau)
            val resume = p.nom.lowercase() + (if (longueur > 0) " pendant " + Mots.metres(longueur) else "") + if (q.isNotEmpty()) " · $q" else ""
            val libelle = k.icone.nom + if (longueur > 0) " · " + Mots.metres(longueur) else ""
            BandeMeteo("${p.sorte.orEmpty()}|${p.nom}", x0, max(0.01, x1 - x0), k, p.nom, longueur, resume, libelle, pt.id)
        }

        val groupes = groupes(points.filter { it.sorte != SorteFrise.Meteo }, groupeDp / pisteDp)
        val etiquettes = etiquettes(bandes, groupes, pisteDp, distances)
        val etapeX = points.firstOrNull { it.sorte == SorteFrise.Etape && it.m >= 0 }?.x
        val versEtape = etapeX != null || r?.etape != null || trame.destination?.etapes.orEmpty().isNotEmpty()
        return VueFrise(enTete, reste, portee, dansLaFrise, tirets, troncons, bandes, points, groupes, etiquettes, versEtape, etapeX)
    }

    /** « +14 min » ; vide sous une minute. */
    fun retard(min: Int?): String = min?.takeIf { it > 0 }?.let { "+$it min" }.orEmpty()

    /**
     * Le regroupement (un seul passage trié) : de gauche à droite, un point à moins de [seuil] (en parts de la piste) du
     * PREMIER point du groupe le rejoint ; le groupe se pose au plus proche.
     */
    fun groupes(points: List<PointFrise>, seuil: Double): List<GroupeFrise> {
        val paquets = mutableListOf<MutableList<PointFrise>>()
        for (p in points.sortedWith(compareBy({ it.x }, { it.m }))) {
            val g = paquets.lastOrNull()
            if (g != null && p.x - g.first().x < seuil) g += p else paquets += mutableListOf(p)
        }
        return paquets.map { g ->
            val proche = g.first()
            val parSorte = g.groupBy { it.icone }.entries.sortedWith(compareBy({ it.key.rang }, { e -> e.value.minOf { it.m } }))
            val (principal, lesSiens) = parSorte.first()
            val second = parSorte.getOrNull(1)
            GroupeFrise(if (g.size == 1) proche.id else GroupeFrise.PREFIXE + proche.id, proche.x, proche.m, principal, lesSiens.size,
                second?.key, second?.value?.size ?: 0, g.toList())
        }
    }

    /**
     * Les étiquettes de la rangée du dessous, posées par priorité : la météo (son nom et sa longueur, à l'entrée de la
     * zone), puis le prix des stations seules, puis les distances. Celle qui en touche une déjà posée se tait ; son point reste.
     */
    fun etiquettes(bandes: List<BandeMeteo>, groupes: List<GroupeFrise>, pisteDp: Double = PISTE_DP, distances: Boolean = false): List<EtiquetteFrise> {
        class Candidate(val id: String, val sorte: SorteEtiquette, val texte: String, val ancre: Double, val largeurDp: Double, val aGauche: Boolean, val icone: IconeFrise?, val teinte: TeinteFrise)
        val candidates = bandes.sortedBy { it.de }.map {
            Candidate(it.pointId, SorteEtiquette.Meteo, it.libelle, it.de, PASTILLE_METEO_DP + 5 + largeurTexteDp(it.libelle), true, it.meteo.icone, it.meteo.teinte)
        } + groupes.filter { it.seul && (it.principal == IconeFrise.Station || it.principal == IconeFrise.Peage) && it.points[0].etiquette.isNotEmpty() && !it.passe }.map {
            val t = it.points[0].etiquette
            Candidate(it.id, SorteEtiquette.Prix, t, it.x, largeurTexteDp(t), false, null, if (it.principal == IconeFrise.Peage) TeinteFrise.Peage else TeinteFrise.Station)
        } + (if (!distances) emptyList() else groupes.filter { g -> g.m > 0 && g.principal != IconeFrise.Arrivee && g.principal != IconeFrise.Suite &&
            !(g.seul && g.points[0].etiquette.isNotEmpty() && (g.principal == IconeFrise.Station || g.principal == IconeFrise.Peage)) }.sortedBy { it.principal.rang }.map {
            val t = Mots.metres(it.m)
            Candidate(it.id, SorteEtiquette.Distance, t, it.x, largeurTexteDp(t), false, null, TeinteFrise.Suite)
        })
        val posees = mutableListOf<EtiquetteFrise>()
        val ecart = ECART_ETIQUETTES_DP / pisteDp
        for (c in candidates) {
            val l = c.largeurDp / pisteDp
            val brut = if (c.aGauche) c.ancre - PASTILLE_METEO_DP / 2 / pisteDp else c.ancre - l / 2
            val de = brut.coerceIn(0.0, max(0.0, 1 - l))
            if (posees.any { de < it.de + it.largeur + ecart && de + l > it.de - ecart }) continue
            posees += EtiquetteFrise(c.id, c.sorte, c.texte, de, l, c.icone, c.teinte)
        }
        return posees.sortedBy { it.de }
    }
}
