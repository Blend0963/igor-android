package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.VoiesTroncon
import work.igor.commun.guidage.Pictos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Une position pour le guidage : [vitesse] en m/s (0 inconnue), [precision] en mètres. */
data class Releve(val point: PointGeo, val cap: Double?, val vitesse: Double, val precision: Double?, val instant: Long)

/** Le bandeau du haut : la manœuvre en grand, sa distance, la rue, « puis … », les panneaux et les voies. */
data class Bandeau(
    val picto: String,
    val distance: String,
    val texte: String,
    val puis: String = "",
    val direction: String = "",
    val numeros: List<String> = emptyList(),
    val voies: VoiesTroncon? = null,
    /** « attente » (calcul, route déviée), « arrive », ou rien. */
    val sorte: String = "",
    /** Rond-point : le rang de la sortie et son cap (croquis 78) ; étape : son numéro. */
    val rang: Int? = null,
    val angle: Int? = null,
    /** La rue de la manœuvre (pour la montre), même quand [texte] est encore court. */
    val rue: String = "",
    /** Change à chaque nouvelle manœuvre (sa place sur le parcours) : la montre ne reçoit qu'une notification par manœuvre. */
    val cle: String = "",
    /** Le pictogramme de la manœuvre d'après, quand [puis] l'annonce (croquis 175 : « puis ↰ à gauche ») ; vide sinon. */
    val puisPicto: String = "",
)

/** Ce qui reste : distance, secondes, l'heure d'arrivée, les minutes de bouchons, l'heure de la prochaine étape. */
data class Restant(val metres: Double, val secondes: Double, val arriveeMs: Long, val bouchonsMin: Int, val etape: Pair<String, Long>?)

enum class Evenement { RECALCUL, ETAPE_ATTEINTE, ARRIVEE, PARKINGS, RAFRAICHIR, PAUSE }

/** Un repère de la barre du trajet (0 : ici, 1 : l'arrivée). */
/** Un repère de la barre du trajet, à [part] de ce qui reste ; [fin] : où finit un ralenti ou un bouchon (sa longueur). */
data class Repere(val part: Double, val sorte: String, val nom: String, val fin: Double? = null)

/** Un pas du guidage. */
data class Tour(
    val place: Place?,
    val surLaRoute: Boolean,
    val bandeau: Bandeau?,
    val restant: Restant?,
    val annonces: List<Annonce> = emptyList(),
    val messages: List<String> = emptyList(),
    val evenements: Set<Evenement> = emptySet(),
    val limiteRoute: Int? = null,
    /** La distance exacte (m) que [bandeau] arrondit : celle de la manœuvre, ou de l'arrivée. Pour le décompte au mètre. */
    val metresBandeau: Double? = null,
    /** La rue où l'on roule ; vide : inconnue. */
    val rue: String = "",
    /** Où est la prochaine manœuvre ; null : plus aucune avant l'arrivée, ou hors de la route. */
    val manoeuvre: PointGeo? = null,
)

/**
 * Le guidage, pas à pas (navTick, routeExtras, wxTick, pauseTick du site), sans Android ni réseau : on lui donne les
 * positions, il dit quoi montrer, quoi dire et quoi faire (recalculer, étape atteinte, arrivée…). Seuils du site :
 * hors route après 5 relevés plus loin que la précision le permet (25 à 120 m) en roulant, et pas dans les 8 s qui
 * suivent un calcul ; étape à 50 m, arrivée à 30 m ; annonces à 450, 130 et 40 m ; péage, ferry, ZFE à 2 km ;
 * rafraîchissement du trafic toutes les 3 min ; parkings à 1,2 km de l'arrivée ; pause après 1 h 50.
 */
class Guide(
    val parcours: Parcours,
    val destination: Destination,
    /** Quand le trajet a commencé (pour la pause), en ms. */
    private val debutTrajet: Long,
    /** En voiture (radars, péages, parkings, pause) ou non. */
    private val enVoiture: Boolean = true,
    /** Ce qui a déjà été dit (gardé d'un itinéraire recalculé au suivant, pour ne pas tout redire). */
    private val dits: MutableMap<String, Int> = mutableMapOf(),
) {
    /** Quand l'itinéraire a été calculé (le dernier calcul), en ms : le recalcul et le rafraîchissement en partent. */
    var calculeA: Long = debutTrajet
    var meteo: MeteoTrajet? = null
    private var segment = 1
    private var horsRoute = 0
    /** Les relevés de suite calés sur une autre route que l'itinéraire (CalageRoute). */
    private var autreRoute = 0
    private var arrive = false
    var parkingsDemandes = destination.nom.contains("parking", ignoreCase = true)
    var pauseDite = false
    private val etapesA: List<Double> = parcours.etapesALong(destination.etapes.map { it.position })
    /** Les étapes déjà atteintes : elles ne se redisent pas en attendant le nouvel itinéraire. */
    private var faites = 0
    var derniere: Place? = null; private set

    /**
     * Un relevé. [routeCalee] : la route où CalageRoute l'a calé (null : pas calé) ; calé 3 relevés de suite sur une
     * autre route que l'itinéraire, le recalcul part sans attendre la marge (une parallèle à 15 m n'est plus confondue).
     */
    fun avance(r: Releve, routeCalee: String? = null): Tour {
        val p = parcours
        // En roulant, le cap dit le sens ; où l'on était dit le passage, sur une route prise deux fois.
        val pl = p.place(r.point, segment, r.cap?.takeIf { r.vitesse > 2.0 }, derniere?.a ?: 0.0) ?: return Tour(null, false, null, null)
        segment = pl.segment
        derniere = pl
        val a = pl.a
        val roule = r.vitesse > 2.0
        val marge = Geodesie.confiance(r.precision, 25.0, 120.0, 45.0)
        val surLaRoute = pl.ecart <= marge
        val reste = p.reste(a)
        val annonces = mutableListOf<Annonce>()
        val messages = mutableListOf<String>()
        val ev = mutableSetOf<Evenement>()

        horsRoute = if (!surLaRoute && roule) horsRoute + 1 else 0
        autreRoute = if (roule && routeCalee != null && routeCalee != CalageRoute.ITINERAIRE) autreRoute + 1 else 0
        if ((horsRoute >= 5 || autreRoute >= CalageRoute.RELEVES) && r.instant - calculeA > 8_000) {
            horsRoute = 0; autreRoute = 0
            return Tour(pl, false, Bandeau("routes", "", "Route déviée · nouvel itinéraire", sorte = "attente"), null,
                listOf(Annonce("Nouvel itinéraire", SorteAnnonce.ALERTE)), listOf("Route déviée · nouvel itinéraire"), setOf(Evenement.RECALCUL))
        }
        if (p.itineraire.source == "tomtom" && roule && r.instant - calculeA > 180_000) ev += Evenement.RAFRAICHIR

        destination.etapes.getOrNull(faites)?.let { e ->
            // Au pied de l'étape ; ou, en retrait de la route, à la hauteur où l'itinéraire y passe.
            if (Geodesie.distance(r.point, e.position) < 50 || (surLaRoute && a - etapesA[faites] in 0.0..ETAPE_PASSEE_M)) {
                faites++
                val nom = e.nom.takeIf { it.isNotBlank() && it != "destination" }
                return Tour(pl, surLaRoute, null, null, listOf(Annonce("Vous êtes arrivé à l'étape" + (nom?.let { " : $it" } ?: ""), SorteAnnonce.VIRAGE)),
                    listOf("Vous êtes arrivé à l'étape" + (nom?.let { " · $it" } ?: "")), setOf(Evenement.ETAPE_ATTEINTE))
            }
        }
        // La destination passée une première fois en allant vers une étape n'est pas l'arrivée.
        if (reste < 30 || (faites >= destination.etapes.size && Geodesie.distance(r.point, destination.position) < 30)) {
            if (arrive) return Tour(pl, surLaRoute, null, null)
            arrive = true
            val nom = destination.nom.takeIf { it != "destination" }
            return Tour(pl, surLaRoute, Bandeau(Pictos.ARRIVEE, "", "Vous êtes arrivé" + (nom?.let { " : $it" } ?: ""), sorte = "arrive"), null,
                listOf(Annonce("Vous êtes arrivé" + (nom?.let { ", $it" } ?: ""), SorteAnnonce.VIRAGE)), emptyList(), setOf(Evenement.ARRIVEE))
        }
        arrive = false
        if (enVoiture && reste < 1200 && !parkingsDemandes) { parkingsDemandes = true; ev += Evenement.PARKINGS }
        if (enVoiture && !pauseDite && r.instant - debutTrajet >= 110 * 60_000L) { pauseDite = true; ev += Evenement.PAUSE }

        // Péage, ferry, zone à faibles émissions à moins de 2 km : un mot, une fois.
        if (enVoiture) for ((portions, nom, cle) in listOf(Triple(p.itineraire.peages, "Péage", "p"), Triple(p.itineraire.ferries, "Ferry", "f"), Triple(p.itineraire.zfe, "Zone à faibles émissions", "z"))) {
            for (sp in portions) {
                val d = p.aIndice(sp.debut) - a
                val id = cle + sp.debut
                if (d > 0 && d < 2000 && id !in dits) {
                    dits[id] = 9
                    messages += "$nom · dans ${Manoeuvres.metres(d)}"
                    annonces += Annonce("$nom dans ${Manoeuvres.dite(d)}", SorteAnnonce.ALERTE)
                }
            }
        }
        // Le mauvais temps qui vient (5 min de route, 3 km au moins) : une fois par zone.
        meteo?.let { m ->
            val proche = max(3000.0, max(8.0, r.vitesse) * 300)
            for (z in m.zones) {
                val d = z.a - a
                val id = "m${z.sorte}${(z.a / 1000).roundToInt()}"
                if (d > 0 && d < proche && id !in dits) {
                    dits[id] = 9
                    messages += "${z.nom} dans ${Manoeuvres.metres(d)} · ${z.conseil}"
                    annonces += Annonce("${z.nom} dans ${Manoeuvres.dite(d)}. ${z.conseil.split(",").first()}.", SorteAnnonce.ALERTE)
                }
            }
        }

        val prochain = p.prochain(a)
        val bandeau = if (prochain != null) {
            val dn = prochain.a - a
            // La phrase entière (rue, panneaux) quand le virage vient (25 s : 250 m en ville, jusqu'à 1,5 km) ; avant, l'action seule.
            val bientot = dn < max(250.0, min(1500.0, r.vitesse * 25))
            val c = prochain.consigne
            val texte = if (bientot) c.texte else c.court.ifEmpty { c.texte }
            val etage = when { dn < 40 -> 3; dn < 130 -> 2; dn < 450 -> 1; else -> 0 }
            val cle = prochain.a.roundToInt().toString()
            if (etage > (dits[cle] ?: 0)) {
                dits[cle] = etage
                annonces += Annonce(Manoeuvres.annonce(c, dn, etage == 3), SorteAnnonce.VIRAGE)
            }
            Bandeau(c.picto, Manoeuvres.metres(dn), texte, p.puis(prochain), if (bientot) Manoeuvres.direction(c, texte) else "",
                if (bientot) c.numeros else emptyList(), p.voies(a, r.vitesse), rang = c.rang, angle = c.angle, rue = c.route, cle = cle, puisPicto = p.puisPicto(prochain))
        } else Bandeau(Pictos.ARRIVEE, Manoeuvres.metres(reste), destination.nom, rue = destination.nom, cle = "arrivee")

        val secondes = p.secondesRestantes(a)
        val bouchons = if (p.itineraire.source == "tomtom" && p.itineraire.retardS >= 60) (p.itineraire.retardS / 60).roundToInt() else 0
        val etape = destination.etapes.getOrNull(faites)?.let { e -> e.nom to (r.instant + (secondesEtape(etapesA[faites], a) * 1000).toLong()) }
        return Tour(pl, surLaRoute, bandeau, Restant(reste, secondes, r.instant + (secondes * 1000).toLong(), bouchons, etape), annonces, messages, ev,
            p.limite(pl.segment), metresBandeau = prochain?.let { it.a - a } ?: reste, rue = if (surLaRoute) p.rue(a) else "", manoeuvre = if (surLaRoute) prochain?.position else null)
    }

    /**
     * Les secondes jusqu'à la prochaine étape (le long de la trace en [ea], la voiture en [a]). Avec un tronçon par
     * étape (le calculateur, « legs ») : la durée du premier tronçon, au prorata de ce qui en reste — une étape en
     * ville avant l'autoroute ne sort plus trop tôt. Sinon : au prorata du trajet entier, comme avant.
     */
    private fun secondesEtape(ea: Double, a: Double): Double {
        val p = parcours
        val t = p.itineraire.troncons
        if (faites == 0 && t.size == destination.etapes.size + 1) {
            val somme = t.sumOf { it.metres }
            if (somme > 0) {
                val fin = t[0].metres * p.total / somme // la fin du tronçon, à l'échelle de la trace
                return t[0].secondes * max(0.0, fin - a) / max(1.0, fin)
            }
        }
        return p.duree * max(0.0, ea - a) / max(1.0, p.total)
    }

    /** Les repères de la barre du trajet, de la position à l'arrivée : radars, péages, stations, pluie, étapes. */
    fun reperes(a: Double, radars: List<Radar>, stations: List<StationTrajet>): List<Repere> {
        val p = parcours
        val reste = p.reste(a)
        if (reste <= 0) return emptyList()
        fun part(x: Double) = ((x - a) / reste).takeIf { it in 0.0..1.0 }
        val out = mutableListOf<Repere>()
        radars.forEach { r -> p.aLongDe(r.position, Radars.LARGEUR_M, a)?.let(::part)?.let { out += Repere(it, "radar", r.quoi) } }
        p.itineraire.peages.forEach { s -> part(p.aIndice(s.debut))?.let { out += Repere(it, "peage", "Péage") } }
        p.itineraire.ferries.forEach { s -> part(p.aIndice(s.debut))?.let { out += Repere(it, "ferry", "Ferry") } }
        p.itineraire.zfe.forEach { s -> part(p.aIndice(s.debut))?.let { out += Repere(it, "zfe", "ZFE") } }
        stations.sortedBy { it.gazole }.take(2).forEach { s -> (s.aLongM ?: p.aLongDe(s.position, 400.0, a))?.let(::part)?.let { out += Repere(it, "carburant", s.marque) } }
        meteo?.zones?.forEach { z -> part(max(a, z.a))?.let { out += Repere(it, "meteo", z.nom) } }
        etapesA.forEachIndexed { i, ea -> if (i >= faites) part(ea)?.let { out += Repere(it, "etape", destination.etapes[i].nom) } }
        // Les ralentis et les bouchons devant, sur leur longueur (la barre les colore, croquis 106) ; celui où l'on est part d'ici.
        p.itineraire.bouchons.forEach { j ->
            val fin = p.aIndice(j.fin)
            if (fin <= a) return@forEach
            val de = part(max(a, p.aIndice(j.debut))) ?: return@forEach
            val bouchon = j.niveau >= 2
            out += Repere(de, if (bouchon) "bouchon" else "ralenti", if (bouchon) "Bouchon" else "Ralenti", fin = ((fin - a) / reste).coerceAtMost(1.0))
        }
        return out.sortedBy { it.part }
    }

    private companion object {
        /** Jusqu'où, après la hauteur d'une étape, elle est dite atteinte (entre deux relevés à 130 km/h) ; plus loin, on l'a rejointe autrement. */
        const val ETAPE_PASSEE_M = 150.0
    }
}
