package work.igor.voiture.guidage

import work.igor.commun.guidage.frise.*

import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.Radar
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.RadarTrame
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Le milieu de l'écran Route (igor-drive-card) : ce que le moment demande. Priorité de l'original :
 * itinéraires à choisir > jonction > radar > moteur à l'accélération (pas près d'une manœuvre) > voiture arrêtée
 * (dernier trajet) > trajet en cours. Une vue calme reste au moins 8 s ; radar, jonction, itinéraires et moteur
 * viennent tout de suite. Fondu : 120 ms pour le radar, 200 ms sinon.
 *
 * Branchement : `mesure(…)` à chaque relevé de la voiture (deux par seconde au plus), `vue(…)` chaque seconde.
 */

/** Un relevé de la voiture (OBD). */
data class MesuresMoteur(
    val vitesseKmh: Double?,
    val regime: Double? = null,
    /** La charge du moteur, en %. */
    val charge: Double? = null,
    /** La pression du turbo au-dessus de l'air extérieur, en bar ; sinon [pressionAdmissionKpa]. */
    val turboBar: Double? = null,
    val pressionAdmissionKpa: Double? = null,
    val eauC: Double? = null,
    val admissionC: Double? = null,
    /** Le conseil de rapport (« 5 »), ou nul. */
    val conseilRapport: String? = null,
    /** La consommation de l'instant, en L/100. */
    val consoL100: Double? = null,
    /** Le dernier 0 → 100 du carnet, en secondes. */
    val zeroCentS: Double? = null,
)

/** Les réglages de l'original (`tune`, et les bornes du cadran). */
data class ReglagesMilieu(
    val chargePleine: Double = 75.0, val fenetreS: Double = 2.6,
    /**
     * L'accélération (m/s²) d'une conduite vive, selon l'allure : une voiture tire bien moins fort à 120 qu'à 40. À
     * l'arrêt [accelBas], moins [accelParKmh] par km/h, jamais sous [accelHaut].
     */
    val accelBas: Double = 2.1, val accelParKmh: Double = 0.012, val accelHaut: Double = 0.65,
    /** Un régime de relance (rétrogradage) : vaut un pied lourd. */
    val regimeVif: Double = 3000.0,
    val vitesseMinKmh: Double = 20.0, val turboFort: Double = 0.6,
    /** Parti d'en dessous de [departKmh] (un démarrage) : il faut [accelDepart], pour ne pas s'ouvrir à chaque démarrage. */
    val departKmh: Double = 8.0, val accelDepart: Double = 2.2,
    /** La relance tenue : [gainLongKmh] gagnés en [fenetreLongueS] pied lourd, jusqu'à [vitesseLongKmh] au moins ; sans charge ni turbo, [gainSeulKmh]. */
    val fenetreLongueS: Double = 10.0, val gainLongKmh: Double = 35.0, val vitesseLongKmh: Double = 50.0, val gainSeulKmh: Double = 55.0,
    /** Le pied au plancher, vu tout de suite : deux relevés de suite à [chargePlancher] et plus, et la voiture qui accélère déjà : [partPlancher] du seuil de l'allure, [accelPlancher] au moins. */
    val chargePlancher: Double = 90.0, val partPlancher: Double = 0.7, val accelPlancher: Double = 0.6,
    val gainS: Double = 4.0, val tenueS: Double = 8.0, val calmeS: Double = 4.0, val vueMinS: Double = 8.0, val reposS: Double = 3.0, val tenuePicS: Double = 5.0,
    val regimeMax: Double = 5000.0, val regimeAmbre: Double = 3500.0, val regimeRouge: Double = 4300.0, val turboMax: Double = 2.0,
)

/** Un itinéraire proposé. */
data class VueOption(
    /** « 38 min », « 1 h 05 ». */
    val duree: String,
    val nom: String,
    /** « 21,7 km · péage 3,40 € · ZFE · total ≈ 6,10 € · pluie vers 18 h ». */
    val detail: String,
    /** « +6 min » ou « fluide ». */
    val trafic: String,
    val fluide: Boolean,
    /** Le premier est liseré : c'est lui qui est pris sans choix. */
    val premier: Boolean,
)

data class VueItineraires(val titre: String, val options: List<VueOption>, val note: String, val resteS: Int, val a: Long)

enum class PanneauRadar { Limite, Feu, PassageANiveau }
enum class NiveauRadar { Ambre, Rouge }

data class VueRadar(
    val panneau: PanneauRadar,
    /** La limite dans le panneau rond ; nulle : « ? ». */
    val limite: Int?,
    /** « Radar fixe », « Radar fixe · environ ». */
    val quoi: String,
    /** « 420 m », « ≈ 420 m ». */
    val distance: String,
    /** La barre qui se remplit en approchant, de 0 à 1. */
    val barre: Double,
    /** « 92 km/h · ralentissez de 12 km/h », « 78 km/h · vitesse conforme », « arrêtez-vous au rouge »… */
    val message: String,
    /** Ambre à la limite ou en dessous, rouge au-dessus. */
    val niveau: NiveauRadar,
    /** « sans téléphone : position de l'autoradio, moins précise », ou nul. */
    val note: String?,
)

/** Une barre de la vue moteur : sa valeur en mots, sa part (0 à 1) et son pic tenu (trait rouge), ou nul. */
data class BarreMoteur(val nom: String, val valeur: String, val part: Double, val pic: Double?)

data class ChronoMoteur(val nom: String, val valeur: String, val enCours: Boolean)

enum class ZoneRegime { Inconnu, Vert, Ambre, Rouge }

data class VueMoteur(
    /** « accélération · dépassement ». */
    val titre: String,
    val depuisS: Int,
    val regime: Int?,
    val zone: ZoneRegime,
    /** Le régime, son pic et les seuils, en parts du cadran (0 à 1). */
    val partRegime: Double, val partPic: Double?, val partAmbre: Double, val partRouge: Double,
    val barres: List<BarreMoteur>,
    /** « ▲ 5 », ou vide. */
    val conseil: String,
    /** Le chrono (montré quand il n'y a pas de conseil). */
    val chrono: ChronoMoteur?,
    val eau: String, val admission: String,
)

sealed interface Milieu {
    data class Itineraires(val vue: VueItineraires) : Milieu
    /** Tout le milieu, sans titre ni frise, tant qu'elle dure. */
    data class Jonction(val affichee: JonctionAffichee, val vue: VueJonction) : Milieu
    data class Radar(val vue: VueRadar) : Milieu
    data class Moteur(val vue: VueMoteur) : Milieu
    /** Croquis 247 : une alerte à l'approche, une aire touchée dans la frise ([AlertesMilieu]). */
    data class Alerte(val vue: VueAlerte) : Milieu
    data class Aire(val vue: VueAire) : Milieu
    /** La voiture arrêtée : le dernier trajet (l'écran le tient du carnet). */
    data object DernierTrajet : Milieu
    /** Par défaut : le trajet en cours et sa consommation. */
    data object TrajetEnCours : Milieu
}

data class VueDuMilieu(
    val milieu: Milieu,
    /** La frise se cache pendant la vue de jonction. */
    val friseCachee: Boolean,
    /** La vue vient de changer : fondu de [fonduMs]. */
    val change: Boolean,
    val fonduMs: Int,
)

/** Ce que l'hôte sait à l'instant, pour le milieu. */
data class EntreeMilieu(
    val maintenant: Long,
    /** [VueGuidage.trame] et [VueGuidage.trameRecueA]. */
    val trame: TrameGuidage?,
    val trameRecueA: Long,
    /** La trame vient du mode dégradé : radar « environ », pas d'itinéraires. */
    val degrade: Boolean = false,
    /** La voiture est en marche (liaison OBD vivante). */
    val enMarche: Boolean = true,
    /** Sans téléphone : le radar de la liste officielle devant l'autoradio ([RadarsAutour.devant]). */
    val radarSansTelephone: RadarTrame? = null,
    val nomDestination: String? = null,
    /**
     * Réglage « Croquis des carrefours » de l'autoradio : faux, pas de vue de jonction au milieu (la colonne garde la
     * flèche, la distance et le numéro de sortie ; la voix ne change pas).
     */
    val croquisCarrefours: Boolean = true,
)

class VueMilieu(private val r: ReglagesMilieu = ReglagesMilieu()) {
    private class Echantillon(val t: Long, val v: Double?, val charge: Double?, val turbo: Double?, val regime: Double?)
    private class Pic(var v: Double, var a: Long, var dernier: Long)
    private class Bas(val v: Double, val t: Long)
    /** Le dernier départ lancé chronométré : de [de] km/h (0 : arrêté) à 100, en [s] secondes. */
    data class Lance(val de: Int, val s: Double)

    private enum class Sorte { Itineraires, Jonction, Radar, Alerte, Moteur, Arret, Trajet }

    private val echantillons = ArrayDeque<Echantillon>()
    private var derniereMesure: MesuresMoteur? = null
    private var dernierEchantillonA = Long.MIN_VALUE / 2
    private var effort = 0.0
    private var effortA: Long? = null
    private var accel = 0.0
    private val pics = mutableMapOf<String, Pic>()
    private var bas: Bas? = null
    private var haut = 0.0
    private var precedent: Bas? = null
    /** À garder d'un lancement de l'application au suivant, si l'hôte le veut. */
    var dernierLance: Lance? = null

    private var sport = 0L
    private var finSport = 0L
    private var calmeDepuis = 0L
    private var raison = ""

    private var vueCourante: Sorte? = null
    private var vueA = 0L
    private var tenue: Triple<JonctionAffichee, Long, Long>? = null   // la jonction, quand, la trame d'alors
    private var offre: Pair<Long, Long>? = null   // la date de l'offre, quand elle a été vue ici
    private var choisie: Long? = null

    /** Les alertes et les aires : un point touché, « Continuer ». */
    val alertes = AlertesMilieu()
    private val conso = ArrayDeque<Double>()
    private var consoA: Long? = null

    /** La jonction que le milieu montre : à donner à [Ambiance.jonction] (la colonne dit alors ce qui vient après). */
    var jonction: JonctionAffichee? = null; private set

    /** La courbe de consommation : un point toutes les 10 s, les 15 dernières minutes (90 points), de 0 à 30 L/100. */
    val courbeConso: List<Double> get() = conso.toList()

    /** « consommation · 15 dernières minutes », « consommation · depuis 4 min », « consommation ». */
    fun titreConso(): String {
        val minutes = (conso.size / 6.0).roundToInt()
        return when { conso.size >= 90 -> "consommation · 15 dernières minutes"; minutes >= 1 -> "consommation · depuis $minutes min"; else -> "consommation" }
    }

    private fun turbo(m: MesuresMoteur): Double? = m.turboBar ?: m.pressionAdmissionKpa?.takeIf { it > 20 }?.let { ((it - 101.3) / 100 * 100).roundToInt() / 100.0 }

    /** Un relevé de la voiture (deux par seconde au plus : les autres sont ignorés). */
    fun mesure(m: MesuresMoteur, maintenant: Long) {
        derniereMesure = m
        val t = maintenant
        if (t - dernierEchantillonA < 450) return
        dernierEchantillonA = t
        val v = m.vitesseKmh
        val e = Echantillon(t, v, m.charge, turbo(m), m.regime)
        echantillons += e
        while (echantillons.isNotEmpty() && t - echantillons.first().t > 20_000) echantillons.removeFirst()
        m.consoL100?.let { c -> if (consoA == null || t - consoA!! >= 10_000) { consoA = t; conso += c.coerceIn(0.0, 30.0); if (conso.size > 90) conso.removeFirst() } }
        // L'effort, lissé sur six secondes environ : un changement de rapport le bouge à peine.
        val avant = echantillons.firstOrNull { t - it.t <= 2600 && it.v != null }
        accel = if (avant != null && v != null && t > avant.t) ((v - avant.v!!) / 3.6) / ((t - avant.t) / 1000.0) else 0.0
        val inst = ((e.charge ?: 0.0) / 100).coerceIn(0.0, 1.0) * (if (accel > 0.2) 1.0 else 0.55) * 0.6 + (accel / 2.5).coerceIn(0.0, 1.0) * 0.4
        val dt = effortA?.let { min(3.0, (t - it) / 1000.0) } ?: 1.0
        effortA = t
        effort += (inst - effort) * (1 - exp(-dt / 6))
        // Les pics, tenus comme sur un vumètre : 5 s, puis ils redescendent doucement.
        pic("regime", e.regime, r.regimeMax, t); pic("turbo", e.turbo?.let { max(0.0, it) }, r.turboMax, t)
        pic("charge", e.charge, 100.0, t); pic("g", max(0.0, accel / 9.81), 0.6, t)
        lance(v, t)
    }

    private fun pic(k: String, v: Double?, echelle: Double, t: Long) {
        v ?: return
        val p = pics[k]
        if (p == null || v >= p.v) { pics[k] = Pic(v, t, t); return }
        if (t - p.a > r.tenuePicS * 1000) p.v = max(v, p.v - echelle * 0.25 * (t - p.dernier) / 1000.0)
        p.dernier = t
    }

    /** Le départ lancé : chronométré du point le plus lent avant la relance jusqu'à 100 km/h ; lever le pied (5 km/h perdus) le relance. */
    private fun lance(v: Double?, t: Long) {
        v ?: return
        val b = bas
        if (b == null || v < b.v) { bas = Bas(v, t); haut = v } else { haut = max(haut, v); if (v < haut - 5) { bas = Bas(v, t); haut = v } }
        val l = bas; val p = precedent
        if (l != null && l.v < 90 && p != null && p.v < 100 && v >= 100) {
            val tc = p.t + (t - p.t) * ((100 - p.v) / max(0.1, v - p.v))
            val s = (tc - l.t) / 1000
            if (s > 2 && s < 60) dernierLance = Lance(if (l.v < 3) 0 else l.v.roundToInt(), s)
            bas = Bas(v, t); haut = v
        }
        precedent = Bas(v, t)
    }

    private class Tire(val oui: Boolean, val fort: Boolean)

    /**
     * Le conducteur a-t-il le pied au plancher ? Deux façons de le voir :
     * - le coup de pied : sur [ReglagesMilieu.fenetreS], la charge ou le turbo hauts et un gain franc (plus franc encore
     *   parti de l'arrêt : un démarrage ordinaire ne l'ouvre pas) ;
     * - la relance tenue : sur [ReglagesMilieu.fenetreLongueS], pied lourd et beaucoup de vitesse gagnée, passages de
     *   vitesse compris (sortie de péage, insertion pied au plancher sur un diesel qui tire moins fort à chaque rapport).
     * Les relevés d'un passage de vitesse (embrayage, charge au plus bas) ne comptent pas contre le pied lourd.
     */
    private fun tire(t: Long): Tire {
        val court = coup(t)
        val long = relance(t)
        return Tire(court != null || long || plancher(t), (court ?: 0.0) >= 2.25)
    }

    /**
     * Le pied au plancher, sans attendre la vitesse gagnée : les deux derniers relevés (moins de 1,6 s d'écart), en
     * roulant (au moins [ReglagesMilieu.vitesseMinKmh], donc jamais un démarrage), la charge au plancher, et la vitesse
     * qui monte déjà : en côte, la charge est au plancher sans que le conducteur accélère. Un à-coup ne suffit pas.
     */
    private fun plancher(t: Long): Boolean {
        if (echantillons.size < 2) return false
        val b = echantillons[echantillons.size - 1]; val a = echantillons[echantillons.size - 2]
        if (t - b.t > 1_000 || b.t - a.t > 1_600) return false
        val va = a.v ?: return false; val vb = b.v ?: return false
        if (va < r.vitesseMinKmh) return false
        val avant = echantillons.lastOrNull { b.t - it.t >= 1_200 && it.v != null }?.takeIf { b.t - it.t <= 2_200 } ?: return false
        val acc = ((vb - avant.v!!) / 3.6) / ((b.t - avant.t) / 1000.0)
        return listOf(a, b).all { (it.charge ?: 0.0) >= r.chargePlancher } && acc >= max(r.accelPlancher, seuil(vb) * r.partPlancher)
    }

    private fun seuil(kmh: Double) = max(r.accelHaut, r.accelBas - r.accelParKmh * kmh)

    /** Le pied lourd sur ces relevés : vrai, faux, ou null si la voiture ne donne ni charge ni turbo. */
    private fun piedLourd(w: List<Echantillon>): Boolean? {
        // Un passage de vitesse (charge presque nulle) ne compte ni pour ni contre.
        val utiles = w.filter { it.charge == null || it.charge >= PASSAGE }
        val charges = utiles.filter { it.charge != null }; val turbos = utiles.filter { it.turbo != null }
        val plancher = if (charges.size >= 2) charges.count { it.charge!! >= r.chargePleine }.toDouble() / charges.size >= 0.6 else null
        val souffle = if (turbos.size >= 2) turbos.count { it.turbo!! >= r.turboFort }.toDouble() / turbos.size >= 0.6 else null
        val vif = utiles.size >= 2 && utiles.count { (it.regime ?: 0.0) >= r.regimeVif && (it.charge ?: 100.0) >= CHARGE_VIVE }.toDouble() / utiles.size >= 0.6
        return if (vif) true else if (plancher == null && souffle == null) null else plancher == true || souffle == true
    }

    /** Les relevés de la fenêtre, le premier et le dernier ayant une vitesse ; null s'ils ne couvrent pas presque toute la fenêtre. */
    private fun fenetre(t: Long, fen: Double): Pair<List<Echantillon>, Pair<Echantillon, Echantillon>>? {
        val w = echantillons.filter { t - it.t <= fen + 300 }
        if (w.count { it.v != null } < 3) return null
        val premier = w.firstOrNull { it.v != null } ?: return null
        val dernier = w.lastOrNull { it.v != null } ?: return null
        // Le gain mesuré sur presque toute la fenêtre, jamais entre deux relevés à une fraction de seconde.
        if (dernier.t - premier.t < fen * 0.7) return null
        return w to (premier to dernier)
    }

    /** Le coup de pied : l'accélération (m/s²) s'il y en a un, sinon null. */
    private fun coup(t: Long): Double? {
        val (w, bouts) = fenetre(t, r.fenetreS * 1000) ?: return null
        val (premier, dernier) = bouts
        if (dernier.v!! < r.vitesseMinKmh) return null
        val acc = ((dernier.v - premier.v!!) / 3.6) / ((dernier.t - premier.t) / 1000.0)
        val depart = echantillons.any { t - it.t <= DEPART_MS && (it.v ?: 99.0) < r.departKmh }
        val vif = seuil((premier.v + dernier.v) / 2)
        val seuil = if (depart) max(vif, r.accelDepart) else vif
        val oui = when (piedLourd(w)) { null -> acc >= max(seuil, vif * 1.45); true -> acc >= seuil; false -> false }
        return acc.takeIf { oui }
    }

    /** La relance tenue, passages de vitesse compris. */
    private fun relance(t: Long): Boolean {
        val (w, bouts) = fenetre(t, r.fenetreLongueS * 1000) ?: return false
        val (premier, dernier) = bouts
        if (dernier.v!! < r.vitesseLongKmh) return false
        // Un démarrage ordinaire est déjà écarté par la vitesse atteinte ; parti de l'arrêt, il faut le pied lourd.
        val gain = dernier.v - premier.v!!
        return when (piedLourd(w)) { null -> gain >= r.gainSeulKmh && premier.v >= r.departKmh; true -> gain >= r.gainLongKmh; false -> false }
    }

    /** Pourquoi la voiture tire, dit une fois au début : sortie de péage, démarrage, dépassement, relance. */
    private fun pourquoi(e: EntreeMilieu, v: Double?): String {
        val t = e.maintenant
        e.trame?.let { tr ->
            val gone = max(0.0, (t - e.trameRecueA) / 1000.0) * max(0.0, v ?: 0.0) / 3.6
            if (tr.devant.any { it.t == SortePoint.Peage && it.m - gone <= 80 && it.m - gone >= -1500 }) return "sortie de péage"
        }
        val de = echantillons.firstOrNull { t - it.t <= r.gainS * 1000 + 1000 && it.v != null }?.v ?: v ?: return ""
        return if (de < 15) "démarrage" else if ((v ?: 0.0) >= 70 && de >= 55) "dépassement" else "relance"
    }

    /** Un toucher sur l'itinéraire de rang [n] : le geste à envoyer, ou nul s'il n'y a plus d'offre. */
    fun choisit(n: Int, trame: TrameGuidage?, maintenant: Long): GesteTrajet.Choisir? {
        val o = offre(trame, maintenant) ?: return null
        if (n !in o.choix.indices) return null
        choisie = o.a
        return GesteTrajet.Choisir(o.a, n)
    }

    /** L'offre d'itinéraires encore valable : 40 s après sa première vue ICI (horloge de l'autoradio), pas encore choisie. */
    private fun offre(trame: TrameGuidage?, maintenant: Long) = trame?.itineraires?.let { o ->
        if (offre?.first != o.a) offre = o.a to maintenant
        o.takeIf { maintenant - offre!!.second <= OFFRE_MS && choisie != o.a }
    }

    private fun jonction(e: EntreeMilieu, v: Double?): JonctionAffichee? {
        val t = e.maintenant
        val kmh = max(0.0, v ?: 0.0)
        val tr = e.trame?.takeIf { it.guide && !e.degrade }
        var j: JonctionAffichee? = null
        tr?.jonction?.let { jt ->
            val d = jt.m - max(0.0, (t - e.trameRecueA) / 1000.0) * kmh / 3.6
            val portee = if (kmh > 70) 1500 else 800
            if (d <= portee && d >= apres(jt.modele)) j = JonctionAffichee(jt, d)
        }
        val h = tenue
        if (j != null) tenue = Triple(j!!, t, e.trameRecueA)
        // Tenue seulement tant que le téléphone ne dit rien de neuf : une nouvelle trame sans jonction la lâche tout de suite.
        else if (h != null && e.trame != null && e.trameRecueA != h.third) tenue = null
        else if (h != null && t - h.second < TENUE_JONCTION_MS) {
            val d = h.first.m - max(0.0, (t - h.second) / 1000.0) * kmh / 3.6
            if (d > apres(h.first.jonction.modele)) j = h.first.copy(m = d) else tenue = null
        } else tenue = null
        return j
    }

    private fun apres(modele: String) = if (modele == "rond_point") -100 else -70

    /** Une manœuvre à moins de 600 m (1 km au-dessus de 70) : elle passe avant la vue moteur. */
    private fun manoeuvreProche(e: EntreeMilieu, v: Double?): Boolean {
        val kmh = max(0.0, v ?: 0.0)
        val m = (e.trame?.virage?.m ?: return false) - max(0.0, (e.maintenant - e.trameRecueA) / 1000.0) * kmh / 3.6
        return m <= if (kmh > 70) 1_000 else 600
    }

    /** La vue du moment (à appeler chaque seconde). */
    fun vue(e: EntreeMilieu): VueDuMilieu {
        val t = e.maintenant
        val m = derniereMesure
        val v = m?.vitesseKmh
        val guide = e.trame?.guide == true
        val radar = (e.trame?.radar ?: e.radarSansTelephone.takeIf { e.trame == null })
        val approx = e.degrade || (e.trame == null && radar != null)

        val p = tire(t)
        if (sport == 0L && p.oui && (finSport == 0L || t - finSport > r.reposS * 1000 || p.fort)) { sport = t; calmeDepuis = 0; raison = pourquoi(e, v) }
        if (sport != 0L) {
            if (effort < 0.35 && !p.oui) { if (calmeDepuis == 0L) calmeDepuis = t } else calmeDepuis = 0
            if (t - sport > r.tenueS * 1000 && calmeDepuis != 0L && t - calmeDepuis > r.calmeS * 1000) { sport = 0; finSport = t }
        }
        val offre = if (e.degrade) null else offre(e.trame, t)
        val jx = if (e.croquisCarrefours) jonction(e, v) else { tenue = null; null }
        jonction = jx

        val alerte = alertes.vue(e.trame?.takeIf { !e.degrade }, e.trameRecueA, t, v)
        var veut = when {
            offre != null -> Sorte.Itineraires
            jx != null -> Sorte.Jonction
            radar != null -> Sorte.Radar
            alerte != null -> Sorte.Alerte
            sport != 0L && !(guide && manoeuvreProche(e, v)) -> Sorte.Moteur
            !e.enMarche && (v == null || v < 1) -> Sorte.Arret
            else -> Sorte.Trajet
        }
        val pressees = setOf(Sorte.Radar, Sorte.Moteur, Sorte.Itineraires, Sorte.Jonction, Sorte.Alerte)
        val cur = vueCourante
        if (veut != cur && cur != null && veut !in pressees && cur != Sorte.Radar && cur != Sorte.Moteur && cur != Sorte.Itineraires && cur != Sorte.Jonction && cur != Sorte.Alerte && t - vueA < r.vueMinS * 1000) veut = cur
        val change = veut != cur
        if (change) { vueCourante = veut; vueA = t }

        val milieu: Milieu = when (veut) {
            Sorte.Itineraires -> Milieu.Itineraires(itineraires(offre!!, e, t))
            Sorte.Jonction -> Milieu.Jonction(jx!!, JonctionModele.vue(jx.jonction, jx.m, e.trame?.virage))
            Sorte.Radar -> Milieu.Radar(radar(radar!!, approx, v))
            Sorte.Alerte -> alerte!!
            Sorte.Moteur -> Milieu.Moteur(moteur(m ?: MesuresMoteur(null), t))
            Sorte.Arret -> Milieu.DernierTrajet
            Sorte.Trajet -> Milieu.TrajetEnCours
        }
        return VueDuMilieu(milieu, veut == Sorte.Jonction, change && cur != null, if (veut == Sorte.Radar) 120 else 200)
    }

    private fun itineraires(o: work.igor.commun.guidage.OffreItineraires, e: EntreeMilieu, t: Long): VueItineraires {
        val reste = max(0, 25 - ((t - offre!!.second) / 1000.0).roundToInt())
        fun euros(v: Double, estime: Boolean) = (if (estime) "≈ " else "") + Mots.virgule(v, 2) + " €"
        val options = o.choix.take(work.igor.commun.guidage.TrameGuidageWire.MAX_CHOIX).mapIndexed { i, c ->
            val bouchons = c.bouchonsMin ?: 0
            val detail = listOf(
                Mots.metres(c.km * 1000),
                c.peageEur?.takeIf { it > 0 }?.let { "péage " + euros(it, c.estime) } ?: if (c.peage) "péage" else "",
                if (c.zfe) "ZFE" else "",
                c.totalEur?.takeIf { it > 0 }?.let { "total " + euros(it, c.estime) }.orEmpty(),
                c.meteo.orEmpty(),
            ).filter { it.isNotEmpty() }.joinToString(" · ")
            VueOption(Mots.duree(c.min), c.nom.ifBlank { "itinéraire ${i + 1}" }, detail, if (bouchons > 0) "+$bouchons min" else "fluide", bouchons <= 0, i == 0)
        }
        val nom = (e.trame?.destination?.nom ?: e.nomDestination)?.takeIf { it.isNotBlank() }
        return VueItineraires("itinéraires" + (nom?.let { " vers $it" } ?: ""), options, "sans choix, le premier est pris dans $reste s", reste, o.a)
    }

    private fun radar(rad: RadarTrame, approx: Boolean, v: Double?): VueRadar {
        // La limite au radar ; inconnue, jamais celle de la route où l'on roule : elle peut changer d'ici là.
        val lim = rad.limite
        val exces = if (v != null && lim != null) v - lim else null
        val niveau = if (rad.sansVitesse || exces == null || exces <= 0) NiveauRadar.Ambre else NiveauRadar.Rouge
        val portee = if ((v ?: 0.0) > 90) 1000.0 else 500.0
        val d = max(0.0, rad.m.toDouble())
        val passage = Regex("passage|niveau", RegexOption.IGNORE_CASE).containsMatchIn(rad.quoi)
        val message = when {
            rad.sansVitesse -> if (passage) "ne vous engagez pas si ça sonne" else "arrêtez-vous au rouge"
            exces == null -> v?.let { "${it.roundToInt()} km/h" }.orEmpty()
            exces <= 0 -> "${v!!.roundToInt()} km/h · vitesse conforme"
            else -> "${v!!.roundToInt()} km/h · ralentissez de ${exces.roundToInt()} km/h"
        }
        return VueRadar(
            panneau = if (!rad.sansVitesse) PanneauRadar.Limite else if (passage) PanneauRadar.PassageANiveau else PanneauRadar.Feu,
            limite = lim.takeIf { !rad.sansVitesse }, quoi = rad.quoi.ifBlank { "radar" } + if (approx) " · environ" else "",
            distance = (if (approx) "≈ " else "") + Mots.metres(d), barre = (1 - d / portee).coerceIn(0.0, 1.0), message = message, niveau = niveau,
            note = if (approx) "sans téléphone : position de l'autoradio, moins précise" else null,
        )
    }

    private fun moteur(m: MesuresMoteur, t: Long): VueMoteur {
        val rpm = m.regime
        fun part(x: Double) = (x / r.regimeMax).coerceIn(0.0, 1.0)
        val zone = when { rpm == null -> ZoneRegime.Inconnu; rpm >= r.regimeRouge -> ZoneRegime.Rouge; rpm >= r.regimeAmbre -> ZoneRegime.Ambre; else -> ZoneRegime.Vert }
        val conseil = m.conseilRapport?.takeIf { it.isNotBlank() && !Regex("^(aucun|unknown|unavailable)$", RegexOption.IGNORE_CASE).matches(it) }?.let { "▲ $it" }.orEmpty()
        val g = max(0.0, accel / 9.81)
        val turbo = turbo(m)?.let { max(0.0, it) }
        val barres = listOf(
            BarreMoteur("turbo", turbo?.let { Mots.virgule(it, 1) + " bar" } ?: "—", ((turbo ?: 0.0) / r.turboMax).coerceIn(0.0, 1.0), pics["turbo"]?.let { (it.v / r.turboMax).coerceIn(0.0, 1.0) }),
            BarreMoteur("charge", m.charge?.let { "${it.roundToInt()} %" } ?: "—", ((m.charge ?: 0.0) / 100).coerceIn(0.0, 1.0), pics["charge"]?.let { (it.v / 100).coerceIn(0.0, 1.0) }),
            BarreMoteur("accélération", if (g > 0.02) Mots.virgule(g, 2) + " g" else "—", (g / 0.6).coerceIn(0.0, 1.0), pics["g"]?.let { (it.v / 0.6).coerceIn(0.0, 1.0) }),
        )
        val v = m.vitesseKmh
        val l = bas
        val chrono = when {
            l != null && l.v <= 85 && v != null && v > l.v + 3 && v < 100 && sport != 0L ->
                ChronoMoteur("lancé ${l.v.roundToInt()} → ${v.roundToInt()}", Mots.virgule((t - l.t) / 1000.0, 1) + " s", true)
            dernierLance != null -> dernierLance!!.let { ChronoMoteur(if (it.de == 0) "0 → 100" else "lancé ${it.de} → 100", Mots.virgule(it.s, 1) + " s", false) }
            m.zeroCentS != null -> ChronoMoteur("0 → 100", Mots.virgule(m.zeroCentS, 1) + " s", false)
            else -> null
        }
        return VueMoteur(
            titre = "accélération" + if (raison.isNotEmpty()) " · $raison" else "", depuisS = if (sport != 0L) ((t - sport) / 1000.0).roundToInt() else 0,
            regime = rpm?.roundToInt(), zone = zone, partRegime = part(rpm ?: 0.0), partPic = pics["regime"]?.let { part(it.v) }, partAmbre = part(r.regimeAmbre), partRouge = part(r.regimeRouge),
            barres = barres, conseil = conseil, chrono = chrono,
            eau = m.eauC?.let { "${it.roundToInt()} °C" } ?: "—", admission = m.admissionC?.let { "${it.roundToInt()} °C" } ?: "—",
        )
    }

    companion object {
        /** Une offre d'itinéraires vaut 40 s ; sans choix, le téléphone prend le premier au bout de 25 s. */
        /** En dessous de cette charge, un passage de vitesse (embrayage) : le relevé ne dit rien du pied. */
        private const val PASSAGE = 25.0
        /** Un haut régime pied léger (on retient la voiture, ou on la laisse filer) ne compte pas. */
        private const val CHARGE_VIVE = 50.0
        /** Parti de l'arrêt il y a moins longtemps : un démarrage, qui demande davantage. */
        private const val DEPART_MS = 6_000L
        const val OFFRE_MS = 40_000L
        /** Une jonction tenue sans nouvelles : 10 min au plus (un garde-fou). */
        const val TENUE_JONCTION_MS = 600_000L

        /** « · conduite souple | dynamique | sportive », d'après la note éco du trajet. */
        fun styleDeConduite(noteEco: Double?): String = when { noteEco == null || !noteEco.isFinite() -> ""; noteEco >= 80 -> "conduite souple"; noteEco >= 60 -> "conduite dynamique"; else -> "conduite sportive" }
    }
}

/**
 * Le radar sans téléphone (serverRadar de l'original) : la liste officielle autour de l'autoradio (`car_cameras`,
 * 4 km), redemandée chaque minute ou tous les 2 km ; le plus proche dans un cône de 30° devant, au-dessus de 15 km/h.
 */
class RadarsAutour {
    private var demandeA: Long? = null
    private var demandeDe: PointGeo? = null
    private var radars: List<Radar>? = null

    /** Vrai : demander `car_cameras` autour de [position], rayon [RAYON_KM]. */
    fun doitDemander(maintenant: Long, position: PointGeo): Boolean {
        val a = demandeA; val de = demandeDe
        if (a != null && maintenant - a <= 60_000 && !(de != null && Geodesie.distance(de, position) > 2000)) return false
        demandeA = maintenant; demandeDe = position
        return true
    }

    fun recus(liste: List<Radar>) { radars = liste }

    /** Le radar devant, ou nul. [cap] : le cap de la voiture (GPS de l'autoradio). */
    fun devant(position: PointGeo, cap: Double?, vitesseKmh: Double?): RadarTrame? {
        val v = vitesseKmh ?: 0.0
        val liste = radars ?: return null
        if (cap == null || !cap.isFinite() || v < 15) return null
        val portee = if (v > 90) 1200 else 700
        return liste.map { it to Geodesie.distance(position, it.position) }
            .filter { (q, d) -> d <= portee && Geodesie.ecart(Geodesie.cap(position, q.position), cap) <= 30 }
            .minByOrNull { it.second }
            ?.let { (q, d) -> RadarTrame(d.roundToInt(), q.quoi.ifBlank { "Radar" }, null, q.sansVitesse || Regex("feu|passage", RegexOption.IGNORE_CASE).containsMatchIn(q.quoi)) }
    }

    companion object { const val RAYON_KM = 4 }
}
