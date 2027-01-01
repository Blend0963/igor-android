package work.igor.explorer.ecrans.etat

// Le guidage du téléphone publié à l'autoradio (inventaire du 5 décembre 2026, § 5) : le téléphone reste le seul qui
// calcule ; il met son guidage dans une trame (commun/guidage/TrameGuidage.kt) que le site relaie à l'autoradio.
// Ici : la conversion (pure), la cadence (pure, l'heure donnée), le repli sur le téléphone quand aucun autoradio
// n'écoute, les gestes reçus de l'autoradio, et une boucle mince qui envoie. L'original fait foi : publishTurn,
// publishAhead, publishJunction, publishRoutes et say (voice_to) de la carte du site.

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Etape
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.VoiesTroncon
import work.igor.commun.explorer.guidage.PrixPeages
import work.igor.commun.explorer.guidage.AlerteRadar
import work.igor.commun.explorer.guidage.Annonce
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.MeteoTrajet
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.commun.explorer.guidage.Parcours
import work.igor.commun.explorer.guidage.LimitesRadars
import work.igor.commun.explorer.guidage.Radar
import work.igor.commun.explorer.guidage.Restant
import work.igor.commun.explorer.guidage.SorteAnnonce
import work.igor.commun.explorer.guidage.StationTrajet
import work.igor.commun.explorer.guidage.Virage
import work.igor.commun.guidage.ChoixItineraire
import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.EtapeReste
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.JonctionOuverte
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.SorteJonction
import work.igor.commun.guidage.LieuTrame
import work.igor.commun.guidage.MeteoArriveeTrame
import work.igor.commun.guidage.OffreItineraires
import work.igor.commun.guidage.PhraseTrame
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.PontGuidage
import work.igor.commun.guidage.RadarTrame
import work.igor.commun.guidage.Recu
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.RouteTrame
import work.igor.commun.guidage.SortePhrase
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.SuiteGeste
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.LieuTrace
import work.igor.commun.guidage.SuiviTrace
import work.igor.commun.guidage.TraceGuidage
import work.igor.commun.guidage.CodeVoies
import work.igor.commun.guidage.Pictos
import work.igor.commun.guidage.TrameGuidageWire
import work.igor.commun.guidage.VirageSuivant
import work.igor.commun.guidage.VirageTrame
import kotlin.coroutines.ContinuationInterceptor
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Le guidage en voiture tel que le moteur (Navigation) le connaît à l'instant : de quoi faire la trame. */
class GuidageVu(
    val parcours: Parcours,
    /** Les mètres parcourus sur l'itinéraire, et où est la voiture. */
    val a: Double,
    val point: PointGeo,
    /** En m/s. */
    val vitesse: Double,
    val destination: Destination,
    val restant: Restant?,
    /** La limitation montrée (km/h). */
    val limite: Int?,
    val alerte: AlerteRadar?,
    val radars: List<Radar>,
    val stations: List<StationTrajet>,
    val meteo: MeteoTrajet?,
    /** La fenêtre de jonction ouverte (FenetreJonction, calculée par le moteur) : la même que le zoom de la carte. */
    val jonction: JonctionOuverte? = null,
    /** La vitesse à tenir devant chaque radar. */
    val limitesRadars: LimitesRadars = LimitesRadars(),
    /** Croquis 247 : les alertes et les aires de la route ; [autres] : les minutes de l'autre route, par alerte. */
    val alertes: List<work.igor.commun.explorer.guidage.AlerteRoute> = emptyList(),
    val aires: List<work.igor.commun.explorer.guidage.AireRoute> = emptyList(),
    val autres: Map<String, Int> = emptyMap(),
)

/** La jonction qui vient et le virage d'après : ce que [ConversionGuidage.modele] tire de l'itinéraire. */
data class ModeleJonction(
    val modele: String,
    /** « g » ou « d ». */
    val cote: String,
    val voies: Int,
    val voiesSortie: Int,
    val angle: Int,
    /** Rond-point : le rang de la sortie. */
    val sortie: Int? = null,
)

/**
 * L'état du guidage du téléphone → les morceaux de la trame. Pur : ni Android, ni réseau, ni horloge.
 * Les distances partent en mètres et les heures en millisecondes ; c'est l'autoradio qui met en mots.
 */
object ConversionGuidage {
    /** La frise « devant vous » : les 30 prochains kilomètres. */
    const val PORTEE_M = 30_000.0
    /** Un péage vient d'être passé : gardé 1,5 km derrière (l'autoradio en tire « sortie de péage »). */
    const val PEAGE_DERRIERE_M = 1_500.0

    private fun metres(m: Double): Int = m.roundToInt().coerceIn(0, TrameGuidageWire.MAX_METRES)
    private fun picto(p: String): String = if (p in TrameGuidageWire.PICTOS) p else Pictos.TOUT_DROIT
    private fun nom(s: String, sinon: String): String = s.trim().ifEmpty { sinon }

    fun destination(d: Destination): DestinationTrame = DestinationTrame(
        nom(d.nom, "destination"), d.position.lat, d.position.lon,
        d.etapes.take(TrameGuidageWire.MAX_ETAPES).map { LieuTrame(nom(it.nom, "étape"), it.position.lat, it.position.lon) },
    )

    /** À quelle distance le virage se montre (gpsReveal, réglage « tard ») : environ 12 s avant, de 150 à 600 m selon la vitesse. */
    fun revelation(vitesse: Double): Double = when {
        vitesse <= 14 -> (vitesse * 14).coerceIn(150.0, 200.0)
        vitesse <= 25 -> (vitesse * 12).coerceIn(250.0, 300.0)
        else -> (vitesse * 16).coerceIn(400.0, 600.0)
    }

    /** La dernière manœuvre passée : la route où l'on roule est celle qu'elle a fait prendre. */
    private fun passe(p: Parcours, a: Double): Virage? = p.virages.lastOrNull { it.a <= a + 8 }

    /**
     * Le nom de la route où l'on est : celui de la dernière manœuvre passée, ou rien. (Le site le lisait sur les tuiles
     * de la carte ; ici, seulement ce que l'itinéraire dit : rien plutôt qu'un nom d'avant.)
     */
    fun rue(p: Parcours, a: Double): String? = passe(p, a)?.consigne?.let { c -> c.route.trim().ifEmpty { c.numeros.firstOrNull()?.trim().orEmpty() } }?.takeIf { it.isNotEmpty() }

    private val LETTRES = mapOf(
        "STRAIGHT" to "s", "LEFT" to "l", "RIGHT" to "r", "SLIGHT_LEFT" to "a", "SLIGHT_RIGHT" to "b",
        "SHARP_LEFT" to "c", "SHARP_RIGHT" to "d", "LEFT_U_TURN" to "u", "RIGHT_U_TURN" to "u",
    )

    /**
     * Le code des voies de l'original (laneEncode) : « s,s*s,r*r » — une voie par virgule, ses flèches, « * » puis celle
     * à suivre. Trop long pour la trame (64) : chaque voie garde sa première flèche et celle à suivre, jamais moins de voies.
     */
    fun codeVoies(v: VoiesTroncon): String? {
        fun code(max: Int) = v.voies.take(CodeVoies.MAX_VOIES).joinToString(",") { l ->
            val d = l.directions.joinToString("") { LETTRES[it].orEmpty() }.ifEmpty { "s" }.take(max)
            d + if (l.suivre.isNotEmpty()) "*" + (LETTRES[l.suivre] ?: d.take(1)) else ""
        }
        return code(Int.MAX_VALUE).let { if (it.length > 64) code(1) else it }.takeIf { it.isNotEmpty() && it.length <= 64 }
    }

    /**
     * Le prochain virage (publishGuide). [revele] faux : loin du virage, « Continuez sur <rue> » et la flèche vers le
     * haut, sans rien dire encore de la manœuvre. Sans manœuvre devant : le drapeau et ce qui reste.
     */
    fun virage(g: GuidageVu, revele: Boolean): VirageTrame {
        val p = g.parcours
        val v = p.prochain(g.a) ?: return VirageTrame(Pictos.ARRIVEE, metres(p.reste(g.a)), nom(g.destination.nom, "destination"))
        val dn = v.a - g.a
        if (!revele) return VirageTrame(Pictos.TOUT_DROIT, metres(dn), "Continuez" + (rue(p, g.a)?.let { " sur $it" } ?: ""), continuez = true)
        val c = v.consigne
        val apres = p.suivant(v)?.takeIf { it.a - v.a <= 200 }
        val voies = p.voies(g.a, g.vitesse)
        val code = voies?.let(::codeVoies)
        return VirageTrame(
            picto = picto(c.picto), m = metres(dn), texte = nom(c.court, nom(c.texte, "Continuez")),
            puis = apres?.let { n -> "puis " + n.consigne.court.ifEmpty { n.consigne.texte }.replaceFirstChar { it.lowercase() } },
            puisM = apres?.let { metres(it.a - v.a) },
            rue = c.route.trim().ifEmpty { null }, direction = c.direction.trim().ifEmpty { null },
            numeros = c.numeros.map { it.trim() }.filter { it.isNotEmpty() }.take(TrameGuidageWire.MAX_NUMEROS),
            sortie = c.sortie.trim().ifEmpty { null },
            voies = code, voiesM = if (code != null) metres(max(0.0, p.aIndice(voies.debut) - g.a)) else null,
            // Croquis 78 : le pictogramme du « puis … », le rang et le cap de la sortie d'un rond-point (bornés comme la trame).
            puisPicto = apres?.let { picto(it.consigne.picto) },
            rang = c.rang?.takeIf { it in 1..12 }, angle = c.angle?.takeIf { it in -360..360 },
        )
    }

    fun reste(r: Restant): ResteTrame = ResteTrame(
        metres(r.metres), r.secondes.roundToInt().coerceIn(0, 864_000), r.arriveeMs.coerceIn(0, TrameGuidageWire.MAX_MS),
        r.bouchonsMin.takeIf { it > 0 }?.coerceAtMost(1440),
        r.etape?.let { (n, t) -> EtapeReste(nom(n, "étape"), t.coerceIn(0, TrameGuidageWire.MAX_MS)) },
    )

    fun route(g: GuidageVu): RouteTrame = RouteTrame(rue(g.parcours, g.a), g.limite?.takeIf { it in 5..150 })

    /**
     * Le radar à portée. [tenu] : celui qui a déjà été annoncé reste jusqu'à ce qu'on l'ait passé, même si la portée
     * a rétréci en ralentissant (camKeep).
     */
    fun radar(g: GuidageVu, tenu: String?): Pair<RadarTrame, String>? {
        g.alerte?.let { al -> return RadarTrame(metres(al.distance), nom(al.radar.quoi, "Radar"), al.limite?.takeIf { it in 5..150 }, al.radar.sansVitesse) to al.radar.id }
        val r = g.radars.firstOrNull { it.id == tenu } ?: return null
        val d = (g.parcours.aLongDe(r.position, 25.0, g.a) ?: return null) - g.a
        if (d <= 0 || d > 1000) return null
        return RadarTrame(metres(d), nom(r.quoi, "Radar"), g.limitesRadars.de(g.parcours, r, g.a + d), r.sansVitesse) to r.id
    }

    private fun etape(p: Parcours, v: Virage): Etape? {
        val m = v.consigne.manoeuvre
        return p.itineraire.etapes.firstOrNull { it.manoeuvre == m && it.position == v.position && (v.position != null || it.a == v.a) }
    }

    /**
     * Le modèle de la jonction d'une manœuvre (junctionModel de l'original, son niveau 1 : ce que l'itinéraire dit).
     * Null : une manœuvre qui ne se dessine pas (départ, arrivée, tout droit). [code] : le code des voies du moment ;
     * [autoroute] : la route où l'on roule est une autoroute (son numéro commence par A ou E).
     */
    fun modele(p: Parcours, v: Virage, code: String?, autoroute: Boolean): ModeleJonction? {
        val c = v.consigne
        val m = c.manoeuvre
        val t = c.court.ifEmpty { c.texte }
        val e = etape(p, v)
        val voies = code.orEmpty().split(',').filter { it.isNotEmpty() }
        val bonnes = voies.count { '*' in it }
        val gauche = "LEFT" in m || "gauche" in t
        val cote = if (gauche) "g" else "d"
        val angle = (e?.angle?.takeIf { it.isFinite() } ?: if ("LEFT" in m) -90.0 else 90.0)
        fun j(modele: String, cote2: String = cote, n: Int = voies.size, angle2: Double = angle, sortie: Int? = null) =
            ModeleJonction(modele, cote2, n, max(1, bonnes), angle2.roundToInt().coerceIn(-360, 360), sortie)
        val suivant = p.suivant(v)
        return when {
            m.startsWith("ROUNDABOUT") || Pictos.estRondPoint(c.picto) || e?.carrefour == "ROUNDABOUT" -> j("rond_point", sortie = (c.sortie.toIntOrNull() ?: 1).coerceIn(0, 12))
            "UTURN" in m -> j("demi_tour")
            "ENTER" in m || "ENTRANCE" in m -> j("insertion")
            "EXIT" in m || t.contains("sortie", ignoreCase = true) -> {
                val fourche = suivant != null && Regex("^(KEEP|BEAR)").containsMatchIn(suivant.consigne.manoeuvre) && suivant.a - v.a < 700
                if (fourche) j("echangeur", if ("LEFT" in suivant!!.consigne.manoeuvre) "g" else "d", voies.size.takeIf { it > 0 } ?: 3)
                else j(if (gauche) "sortie_gauche" else "sortie_droite", n = voies.size.takeIf { it > 0 } ?: 3)
            }
            m.startsWith("KEEP") || e?.carrefour == "BIFURCATION" ->
                if (autoroute || "MOTORWAY" in m) j("bifurcation", n = voies.size.takeIf { it > 0 } ?: 4) else j("patte_oie", angle2 = if (gauche) -30.0 else 30.0)
            m.startsWith("BEAR") -> j("patte_oie", angle2 = e?.angle?.takeIf { it.isFinite() }?.coerceIn(-60.0, 60.0) ?: if (gauche) -30.0 else 30.0)
            m.startsWith("TURN") || m.startsWith("SHARP") -> j(if (voies.size >= 2 && bonnes > 0) "preselection" else "carrefour")
            else -> null
        }
    }

    /** Les modèles que l'autoradio dessine en plan de dessus : un carrefour compliqué part sous l'un d'eux (un autoradio ancien le lit comme un carrefour). */
    val CARREFOURS = setOf("carrefour", "patte_oie", "t")

    /**
     * La jonction dans la trame. [m] : la distance au point de la jonction, négative une fois dedans (le rond-point se
     * tient jusqu'à sa sortie), jusqu'à −200 m. [code] : le code des voies à la jonction. Le panneau vient de la
     * consigne : numéro de sortie, écussons, lieux ; la route qui continue, de la manœuvre d'avant.
     */
    fun jonction(p: Parcours, v: Virage, j: ModeleJonction, m: Double, code: String? = null): JonctionTrame {
        val n = p.suivant(v)
        val c = v.consigne
        fun numeros(l: List<String>, max: Int) = l.map { it.trim().take(24) }.filter { it.isNotEmpty() }.take(max)
        return JonctionTrame(
            modele = j.modele, m = if (m.isFinite()) m.roundToInt().coerceIn(TrameGuidageWire.MIN_JONCTION_M, TrameGuidageWire.MAX_METRES) else 0,
            cote = j.cote, voies = j.voies.takeIf { it in 1..12 }, voiesSortie = j.voiesSortie.coerceIn(0, 12),
            sortie = j.sortie, angle = j.angle,
            suivant = n?.let { VirageSuivant(picto(it.consigne.picto), nom(it.consigne.court, nom(it.consigne.texte, "Continuez")), metres(it.a - v.a)) },
            codeVoies = code?.takeIf { it.length <= 64 },
            sortieNumero = c.sortie.trim().take(12).ifEmpty { null },
            numeros = numeros(c.numeros, TrameGuidageWire.MAX_NUMEROS),
            vers = c.direction.trim().take(80).ifEmpty { null },
            route = numeros(p.virages.lastOrNull { it.a < v.a }?.consigne?.numeros.orEmpty(), TrameGuidageWire.MAX_ROUTE),
        )
    }

    /**
     * Ce qui attend sur la route (routeEvents de l'original), dans les 30 km, par distance, 24 au plus : radars (15 km,
     * à 25 m du tracé), les deux stations les moins chères en gazole (15 km, à 250 m du tracé), bouchons et
     * ralentissements avec leur longueur, barrières de péage (celle qu'on vient de passer aussi), zones de météo,
     * étapes (ajout du 5 décembre). Au-delà des 30 km : les alertes, aires, péages et étapes seulement ([LOIN]). [entier] : tout le trajet restant (la barre d'Explorer), sans les 15 km des radars
     * et des stations ni les 30 km de la frise.
     */
    fun devant(g: GuidageVu, entier: Boolean = false): List<PointDevant> {
        val p = g.parcours
        val ici = g.a
        val reste = p.reste(ici)
        val autour = if (entier) reste else min(reste, 15_000.0)
        val out = mutableListOf<PointDevant>()
        fun long(de: Double, a: Double) = metres(a - max(de, ici))
        g.radars.forEach { r ->
            if (Geodesie.distance(g.point, r.position) > autour) return@forEach
            val d = (p.aLongDe(r.position, 25.0, ici) ?: return@forEach) - ici
            if (d > 0 && d <= reste) out += PointDevant(SortePoint.Radar, d.roundToInt(), nom(g.limitesRadars.nom(p, r, ici + d), "radar"))
        }
        AlertesTrame.ajoute(out, g, ici, reste)
        g.stations.filter { s -> g.aires.none { Geodesie.distance(it.position, s.position) < AlertesTrame.STATION_DE_L_AIRE_M } }.mapNotNull { s ->
            if (!s.gazole.isFinite() || s.gazole <= 0 || s.gazole > 10 || Geodesie.distance(g.point, s.position) > autour) return@mapNotNull null
            val d = (p.aLongDe(s.position, 250.0, ici) ?: return@mapNotNull null) - ici
            if (d > 0 && d <= reste) s to d else null
        }.sortedBy { it.first.gazole }.take(2).forEach { (s, d) ->
            out += PointDevant(SortePoint.Station, d.roundToInt(), nom(s.marque, "station"), prix = s.gazole, lat = s.position.lat, lon = s.position.lon)
        }
        p.itineraire.bouchons.forEach { b ->
            val de = p.aIndice(b.debut); val a = p.aIndice(b.fin)
            if (a <= ici + 30) return@forEach
            val fort = b.niveau == 2
            out += PointDevant(SortePoint.Bouchon, max(0.0, de - ici).roundToInt(),
                if (fort) (if (b.retardS >= 60) "+${(b.retardS / 60.0).roundToInt()} min" else "bouchon") else "ralenti", long = long(de, a), niveau = if (fort) 2 else 1)
        }
        // Croquis 147 : le prix de chaque gare (HERE), sinon l'estimation du téléphone à la sortie de la portion.
        PrixPeages.peages(p).forEach { g ->
            if (g.a > ici - PEAGE_DERRIERE_M) out += PointDevant(SortePoint.Peage, (g.a - ici).roundToInt(), nom(g.nom, "péage"),
                prix = g.prix?.let { (it * 100).roundToInt() / 100.0 }?.takeIf { it in 0.0..1000.0 }, estime = if (g.prix != null) g.estime else null)
        }
        g.meteo?.zones?.forEach { z ->
            if (z.b <= ici) return@forEach
            out += PointDevant(SortePoint.Meteo, max(0.0, z.a - ici).roundToInt(), nom(z.nom, "météo"), long = long(z.a, z.b),
                sorte = z.sorte.takeIf { it in TrameGuidageWire.METEOS }, conseil = z.conseil.trim().ifEmpty { null })
        }
        val ou = p.etapesALong(g.destination.etapes.map { it.position })
        g.destination.etapes.forEachIndexed { i, e -> (ou[i] - ici).takeIf { it > 0 }?.let { out += PointDevant(SortePoint.Etape, it.roundToInt(), nom(e.nom, "étape")) } }
        if (entier) return out.filter { it.m <= reste }.sortedBy { it.m }.take(MAX_TRAJET)
        val tous = out.filter { it.m <= reste }.sortedBy { it.m }
        val pres = tous.filter { it.m <= PORTEE_M }.take(TrameGuidageWire.MAX_DEVANT)
        // Croquis 248 : plus loin que la frise, ce que la fenêtre « Trajet » montre jusqu'à l'arrivée, dans les places qui restent.
        return pres + tous.filter { it.m > PORTEE_M && it.t in LOIN }.take(TrameGuidageWire.MAX_DEVANT - pres.size)
    }

    private val LOIN = setOf(SortePoint.Alerte, SortePoint.Aire, SortePoint.Peage, SortePoint.Etape)

    /** Les points de la barre d'Explorer sur un long trajet : au plus autant (radars du trajet compris). */
    const val MAX_TRAJET = 300

    /**
     * La trame du trajet entier, pour la barre et les vignettes d'Explorer (croquis 93) : les mêmes points que la frise
     * de l'autoradio, jusqu'à l'arrivée. Elle reste sur le téléphone : la trame envoyée garde ses 30 km.
     */
    fun trameTrajet(g: GuidageVu): TrameGuidage = TrameGuidage(
        seq = 0, a = 0, guide = true, destination = destination(g.destination), reste = g.restant?.let(::reste),
        devant = devant(g, entier = true), meteoArrivee = meteoArrivee(g.meteo),
    )

    /** Le temps à l'arrivée ; rien sans température ni mot (la trame les veut tous les deux). */
    fun meteoArrivee(m: MeteoTrajet?): MeteoArriveeTrame? {
        val a = m?.arrivee ?: return null
        val t = a.temperature?.takeIf { it.isFinite() } ?: return null
        return a.texte.trim().takeIf { it.isNotEmpty() }?.let { MeteoArriveeTrame(t.roundToInt().coerceIn(-80, 60), it.lowercase()) }
    }

    private fun centimes(v: Double, max: Double): Double? = v.takeIf { it.isFinite() && it >= 0 }?.let { min(max, (it * 100).roundToInt() / 100.0) }

    /** L'offre d'itinéraires datée [a] (publishRoutes) : 5 au plus, dans l'ordre de la feuille ; [ChoixItineraire.peage] : il passe par un péage. */
    fun offre(a: Long, choix: List<ChoixVu>): OffreItineraires? = choix.take(TrameGuidageWire.MAX_CHOIX).map { c ->
        val r = c.option.route
        ChoixItineraire(
            min = (r.dureeS / 60).roundToInt().coerceIn(0, 14_400), km = ((r.distanceM / 100).roundToInt() / 10.0).coerceIn(0.0, 10_000.0),
            nom = nom(c.option.libelle, "Itinéraire"), bouchonsMin = c.bouchonsMin.takeIf { it > 0 }?.coerceAtMost(1440),
            peageEur = c.cout?.peage?.takeIf { it > 0 }?.let { centimes(it, 1000.0) }, totalEur = c.cout?.total?.let { centimes(it, 10_000.0) },
            estime = c.cout?.estime ?: false, zfe = r.zfe.isNotEmpty(), meteo = c.meteo?.trim()?.ifEmpty { null },
            peage = r.peages.isNotEmpty(),
        )
    }.takeIf { it.isNotEmpty() }?.let { OffreItineraires(a, it) }

    /** La phrase à dire ; [naissance] : l'heure où elle a été confiée (l'autoradio en juge l'âge). */
    fun phrase(id: Long, a: Annonce, naissance: Long? = null): PhraseTrame =
        PhraseTrame(id, if (a.sorte == SorteAnnonce.VIRAGE) SortePhrase.Virage else SortePhrase.Alerte, a.texte, naissance?.coerceIn(0, TrameGuidageWire.MAX_MS))
}

/**
 * Quand envoyer (pur : l'heure est donnée). Tout de suite quand la [cle] change (virage, radar, jonction, itinéraires,
 * phrase) ; sinon toutes les 2 s en guidage ; un battement toutes les 5 s hors guidage ; jamais deux trames à moins
 * de [MIN_MS] (le site refuse plus d'une par seconde : un peu de marge pour le chemin). `seq` ne fait que croître,
 * même après un redémarrage de l'application (il part de l'heure).
 */
class CadenceGuidage {
    private var dernierA = Long.MIN_VALUE / 2
    private var derniereCle: String? = null
    private var seq = 0L

    /** [presse] : une phrase attend (elle part dès que la seconde est passée). */
    fun due(maintenant: Long, guide: Boolean, cle: String, presse: Boolean = false): Boolean {
        val depuis = maintenant - dernierA
        if (depuis < MIN_MS) return false
        return presse || cle != derniereCle || depuis >= if (guide) GUIDAGE_MS else BATTEMENT_MS
    }

    /** Une trame part : son numéro. */
    fun envoie(maintenant: Long, cle: String): Long {
        dernierA = maintenant; derniereCle = cle
        seq = max(seq + 1, maintenant).coerceAtMost(TrameGuidageWire.MAX_SEQ)
        return seq
    }

    companion object {
        const val MIN_MS = 1_100L
        const val GUIDAGE_MS = 2_000L
        const val BATTEMENT_MS = 5_000L
    }
}

/**
 * Un autoradio écoute-t-il ? Oui après [SUITE] envois de suite reçus par au moins un autoradio ; non après [SUITE]
 * envois de suite sans personne (`recu: 0`, échec, 409) : l'écran et la voix ne clignotent pas sur un envoi perdu.
 */
class RepliGuidage {
    var ecoute = false; private set
    private var contraires = 0

    /** Le sort d'un envoi ; rend vrai si [ecoute] vient de changer. */
    fun note(recu: Int): Boolean {
        val oui = recu >= 1
        if (oui == ecoute) { contraires = 0; return false }
        if (++contraires < SUITE) return false
        ecoute = oui; contraires = 0
        return true
    }

    /** On ne publie plus (le téléphone a quitté la voiture) : le téléphone reprend tout de suite. */
    fun oublie(): Boolean { contraires = 0; return ecoute.also { ecoute = false } }

    companion object { const val SUITE = 2 }
}

/**
 * La publication du guidage, branchée sur le moteur (Navigation) : elle lit l'état d'Explorer et ce que le moteur lui
 * montre ([source]), fabrique la trame quand elle est due ([tic]), retient ce que l'envoi a donné ([resultat]), garde
 * les phrases pour l'autoradio tant qu'il écoute ([dis]) et reçoit ses gestes ([geste]).
 *
 * - Rien ne part tant que le téléphone n'est pas dans la voiture ([enVoiture]) ou que l'appareil n'est pas appairé.
 * - Tant qu'un autoradio écoute, le téléphone ne parle pas : la phrase part dans la trame (`dire`), une seule fois ;
 *   si cette trame n'arrive à personne, le téléphone la dit lui-même. Sans autoradio, il parle comme avant.
 * - [EtatGuidage.autoradioEcoute] le dit aux écrans (l'écran déporté « carte seule »).
 *
 * Tout se passe sur le fil du moteur (le fil principal dans l'application).
 */
class PublicationGuidage(
    private val etat: ExplorerEtat,
    private val envoi: () -> (suspend (TrameGuidage) -> Recu)? = { PontGuidage.envoie },
    private val enVoiture: () -> Boolean = { PontGuidage.enVoiture() },
    private val horloge: () -> Long = System::currentTimeMillis,
    /**
     * Faux pour Igor Sport : un seul moteur parle à l'autoradio, celui d'Explorer (retour du 20 décembre 2026 : les
     * deux publiaient, l'un « avec trajet », l'autre « sans trajet », et l'autoradio basculait de l'un à l'autre ; les
     * gestes de l'autoradio, « Arrêter » compris, allaient au dernier lancé).
     */
    private val autoradio: Boolean = true,
    /** Croquis 157 : l'envoi (ou, avec null, le retrait) de la route du guidage au cœur. */
    private val envoiTrace: () -> (suspend (TraceGuidage?) -> Boolean)? = { PontGuidage.envoieTrace },
) {
    private class Attente(val annonce: Annonce, val depuis: Long)

    private val cadence = CadenceGuidage()
    private val suiviTrace = SuiviTrace()
    private val repli = RepliGuidage()
    private val phrases = ArrayDeque<Attente>()
    private var idPhrase = 0L
    private var enVol: TrameGuidage? = null
    private var enVolPhrase: Annonce? = null
    private var enVolDepuis = 0L
    private var publiait = false
    private var radarTenu: String? = null
    private var parcoursVu: Parcours? = null
    private val reveles = mutableSetOf<Double>()
    private val modeles = mutableMapOf<Double, ModeleJonction?>()
    private var signatureOffre: String? = null

    /** Ce que le moteur montre de son guidage en voiture (null : pas de guidage) ; posé par Navigation. */
    internal var source: () -> GuidageVu? = { null }
    /** Dire une phrase sur le téléphone, selon son réglage de voix ; posé par Navigation. */
    internal var auTelephone: (Annonce) -> Unit = {}
    /** Le moteur peut calculer (igor-geo est là) ; posé par Navigation. */
    internal var pret: () -> Boolean = { true }
    /** Éviter l'alerte de cet identifiant ; faux : elle n'est plus là. Posé par Navigation. */
    internal var contourne: (String) -> Boolean = { false }
    internal var continueRoute: (String) -> Unit = {}

    /** Un autoradio écoute et montre les alertes : il peut proposer « Contourner ». */
    var proposeDetour = false; private set

    init { etat.guidage.prendsAppuiDeporte = { prendsAppui() } }

    /** L'offre d'itinéraires en cours (celle que l'autoradio montre), ou null. */
    @Volatile var offre: OffreItineraires? = null
        private set

    /** Un autoradio écoute (après l'hystérésis). */
    val ecoute: Boolean get() = repli.ecoute

    /** Un autoradio écoute et reçoit la trame : c'est lui qui parle et qui sonne. */
    val parleAilleurs: Boolean get() = repli.ecoute && publie()

    /** L'écran déporté : sur le socle, tant qu'un autoradio écoute. */
    val deporte: Boolean get() = repli.ecoute && etat.trajetEnCours.debut.value != null

    /**
     * Une phrase du guidage. Vrai : elle partira à l'autoradio, le téléphone se tait (toutes les phrases partent, quel
     * que soit le réglage du téléphone : c'est l'autoradio qui applique le sien, par `dire.sorte`). Faux : à l'appelant de la dire.
     */
    fun dis(a: Annonce): Boolean {
        if (!repli.ecoute || !publie() || a.texte.isBlank()) return false
        phrases.addLast(Attente(a, horloge()))
        return true
    }

    private fun publie() = envoi() != null && enVoiture()

    /** La trame à envoyer maintenant, ou null (pas due, pas dans la voiture, un envoi déjà en route). */
    fun tic(): TrameGuidage? {
        val t = horloge()
        if (!publie()) {
            if (publiait) { publiait = false; enVol = null; enVolPhrase = null; if (repli.oublie()) change() }
            return null
        }
        publiait = true
        // Un envoi resté sans réponse : compté comme perdu, la suite reprend.
        if (enVol != null) { if (t - enVolDepuis < PERDU_MS) return null; resultat(0) }
        val g = source()
        majOffre(t, g != null)
        while (phrases.isNotEmpty() && t - phrases.first().depuis > PERIMEE_MS) phrases.removeFirst()
        val trame = if (g != null) deGuidage(g) else TrameGuidage(seq = 0, a = t, guide = false, destination = offre?.let { etat.itineraires.destination.value?.let(ConversionGuidage::destination) }, itineraires = offre)
        val phrase = phrases.firstOrNull()
        val cle = cle(trame)
        if (!cadence.due(t, trame.guide, cle, presse = phrase != null)) return null
        val dire = phrase?.let { phrases.removeFirst(); idPhrase = max(idPhrase + 1, t); ConversionGuidage.phrase(idPhrase, it.annonce, it.depuis) }
        return trame.copy(seq = cadence.envoie(t, cle), a = t, dire = dire).also { enVol = it; enVolPhrase = phrase?.annonce; enVolDepuis = t }
    }

    /**
     * Croquis 157 : la route du guidage pour le cœur, quand elle est due (début, recalcul, une fois l'heure), avec
     * l'heure de la décision ; `second` null : la retirer (fin du guidage, sortie de la voiture). Null : rien à faire.
     */
    fun traceDue(): Pair<Long, TraceGuidage?>? {
        if (!autoradio) return null
        val t = horloge()
        val g = source()
        return when (val s = suiviTrace.tic(t, g != null, envoiTrace() != null && enVoiture(), g?.parcours)) {
            SuiviTrace.Suite.Rien -> null
            SuiviTrace.Suite.Retirer -> t to null
            is SuiviTrace.Suite.Envoyer -> {
                val d = g!!.destination
                t to TraceGuidage(
                    seq = s.seq, points = g.parcours.trace, departMs = t,
                    destination = LieuTrace(d.nom, d.position.lat, d.position.lon),
                    etapes = d.etapes.take(3).map { LieuTrace(it.nom, it.position.lat, it.position.lon) },
                )
            }
        }
    }

    /** L'envoi de la route n'a pas abouti : retenté dans une minute. */
    fun traceRatee(t: Long) = suiviTrace.echec(t)

    /** Ce que l'envoi de la dernière trame a donné : le nombre d'autoradios qui l'ont reçue (0 : personne, ou un échec). */
    fun resultat(recu: Int, alertes: Int = 0) {
        if (enVol == null) return
        // Un envoi perdu n'efface pas un détour proposé : [ecoute] dit les vraies coupures.
        if (recu > 0) proposeDetour = alertes > 0
        val phrase = enVolPhrase
        enVol = null; enVolPhrase = null
        val bascule = repli.note(recu)
        // La phrase n'est arrivée à personne : le téléphone la dit lui-même.
        if (recu < 1) phrase?.let(auTelephone)
        if (bascule) change()
    }

    private fun change() {
        etat.guidage.autoradioEcoute.value = repli.ecoute
        if (!repli.ecoute) { while (phrases.isNotEmpty()) auTelephone(phrases.removeFirst().annonce) }
    }

    private fun deGuidage(g: GuidageVu): TrameGuidage {
        val p = g.parcours
        if (p !== parcoursVu) { parcoursVu = p; reveles.clear(); modeles.clear() }
        val prochain = p.prochain(g.a)
        if (prochain != null && prochain.a - g.a <= ConversionGuidage.revelation(g.vitesse)) reveles += prochain.a
        val virage = ConversionGuidage.virage(g, prochain == null || prochain.a in reveles)
        val radar = ConversionGuidage.radar(g, radarTenu)
        radarTenu = radar?.second
        return TrameGuidage(
            seq = 0, a = 0, guide = true, destination = ConversionGuidage.destination(g.destination), virage = virage,
            reste = g.restant?.let(ConversionGuidage::reste), route = ConversionGuidage.route(g), radar = radar?.first,
            jonction = jonction(g, prochain, virage.voies), devant = ConversionGuidage.devant(g), meteoArrivee = ConversionGuidage.meteoArrivee(g.meteo),
        )
    }

    /**
     * La jonction à montrer (publishJunction) : celle de la fenêtre ouverte par le moteur (FenetreJonction), au même
     * instant que le zoom de la carte du téléphone. Un carrefour compliqué part comme un carrefour (plan de dessus).
     */
    private fun jonction(g: GuidageVu, prochain: Virage?, code: String?): JonctionTrame? {
        val o = g.jonction ?: return null
        val p = g.parcours
        val v = p.virages.firstOrNull { kotlin.math.abs(it.a - o.manoeuvre.a) < 0.5 } ?: return null
        val autoroute = ManoeuvresDuParcours.autorouteAvant(p, v)
        var j = modeles.getOrPut(v.a) { ConversionGuidage.modele(p, v, code.takeIf { v === prochain }, autoroute) } ?: return null
        if (o.sorte == SorteJonction.CARREFOUR_COMPLIQUE && j.modele !in ConversionGuidage.CARREFOURS) j = j.copy(modele = "carrefour")
        return ConversionGuidage.jonction(p, v, j, o.m, code.takeIf { v === prochain }).let { t ->
            if (o.sorte == SorteJonction.CARREFOUR_COMPLIQUE) t.copy(branches = o.manoeuvre.branches?.takeIf { it in 0..12 }) else t
        }
    }

    /** L'offre : tant que la feuille des itinéraires propose des choix en voiture, hors guidage ; sa date ne change que si les choix changent. */
    private fun majOffre(t: Long, guide: Boolean) {
        val it_ = etat.itineraires
        val choix = it_.choix.value
        val d = it_.destination.value
        if (guide || etat.guidage.actif.value || choix.isEmpty() || d == null || it_.mode.value != ModeTrajet.VOITURE ||
            // Un trajet depuis ailleurs, où l'on n'est pas (croquis 180) : l'autoradio n'a rien à lancer.
            !work.igor.commun.explorer.guidage.DepartTrajet.peutPartir(it_.place())) { offre = null; signatureOffre = null; return }
        val signature = "${it_.depart.value?.position}|${d.position}|${d.etapes.map { it.position }}|" + choix.joinToString(";") { "${it.option.libelle}~${it.option.route.distanceM.roundToInt()}~${it.option.route.dureeS.roundToInt()}" }
        val date = if (signature == signatureOffre) offre?.a ?: t else max(t, (offre?.a ?: 0) + 1)
        signatureOffre = signature
        offre = ConversionGuidage.offre(date, choix)
    }

    /** Ce qui, en changeant, fait partir une trame tout de suite : le virage, le radar, la jonction, l'offre (une phrase presse aussi, voir [tic]). */
    private fun cle(t: TrameGuidage): String = listOf(
        t.guide, t.virage?.let { "${it.picto}~${it.texte}~${it.continuez}" }, t.radar?.let { radarTenu ?: it.quoi },
        t.jonction?.let { "${it.modele}~${it.cote}~${it.sortie}" }, t.itineraires?.hashCode(),
        t.devant.filter { it.t == SortePoint.Alerte }.joinToString { "${it.id}~${it.autreMin}" },
    ).joinToString("|")

    /**
     * Un geste de l'autoradio (télécommande) : y aller, une étape, choisir un itinéraire de l'offre, arrêter. Il passe
     * par l'état des itinéraires, comme un geste fait sur le téléphone.
     */
    fun geste(g: GesteTrajet): SuiteGeste {
        val it_ = etat.itineraires
        return when (g) {
            is GesteTrajet.Aller -> {
                if (!pret()) return SuiteGeste.Refuse("La carte du téléphone n'est pas reliée au site d'Igor.")
                // Le bouton « Maison » de l'autoradio mène où mène « Maison » dans Explorer (retour du 28 décembre 2026).
                val ou = work.igor.commun.explorer.Maisons.boutonAutoradio(
                    PointGeo(g.lat, g.lon), g.nom, etat.chercher.maison.value?.maison?.centre, etat.chercher.mesLieux.value.maison?.position)
                it_.allerVers(ou, g.nom, ModeTrajet.VOITURE)
                SuiteGeste.Fait
            }
            is GesteTrajet.Etape -> {
                if (!etat.guidage.actif.value) return SuiteGeste.Refuse("Pas de guidage en cours : choisissez d'abord une destination.")
                if ((it_.destination.value?.etapes?.size ?: 0) >= 3) return SuiteGeste.Refuse("Trois étapes au plus.")
                it_.ajouteEtape(PointGeo(g.lat, g.lon), g.nom)
                SuiteGeste.Fait
            }
            is GesteTrajet.Choisir -> {
                val o = offre
                if (o == null || o.a != g.a || etat.guidage.actif.value) return SuiteGeste.Refuse("Ces itinéraires ne sont plus proposés.")
                if (g.n !in o.choix.indices || g.n !in it_.choix.value.indices) return SuiteGeste.Refuse("Cet itinéraire n'est pas dans la liste.")
                it_.choisis(g.n); it_.partir()
                SuiteGeste.Fait
            }
            GesteTrajet.Arreter -> {
                if (!etat.guidage.actif.value) {
                    it_.destination.value = null; it_.depart.value = null
                    if (etat.panneaux.ouvert.value == Panneau.ITINERAIRES) etat.panneaux.fermeTout()
                }
                it_.arreter()
                SuiteGeste.Fait
            }
            is GesteTrajet.Contourner -> if (g.garder) { continueRoute(g.id); SuiteGeste.Fait } else if (etat.guidage.actif.value && contourne(g.id)) SuiteGeste.Fait else SuiteGeste.Refuse("Cette alerte n'est plus sur la route.")
            // Le téléphone ouvre lui-même Explorer (TrajetDistant) : rien à faire ici.
            GesteTrajet.Ouvrir -> SuiteGeste.Fait
            // Un ancien réglage de l'autoradio, retiré : la carte est celle d'Explorer.
            is GesteTrajet.Carte -> SuiteGeste.Fait
            // Croquis 152 : l'ordre des étapes choisi sur l'autoradio, ou l'ordre automatique.
            is GesteTrajet.Etapes -> {
                val n = it_.destination.value?.etapes?.size ?: return SuiteGeste.Refuse("L'itinéraire n'est plus là.")
                if (n != g.n) return SuiteGeste.Refuse("Les étapes ont changé entre-temps : regardez la liste à nouveau.")
                val ordre = g.ordre
                if (ordre == null) { it_.ordreAuto(); SuiteGeste.Fait }
                else if (it_.ordonne(g.n, ordre)) SuiteGeste.Fait else SuiteGeste.Refuse("Cet ordre des étapes n'est pas valable.")
            }
        }
    }

    /**
     * Sur l'écran déporté, le doigt choisit un itinéraire tracé (choiceDraw) : le tracé le plus proche du point touché,
     * à moins de 24 dp, part. Rend vrai si un itinéraire a été pris.
     */
    fun touche(point: PointGeo): Boolean {
        if (!deporte || offre == null) return false
        val choix = etat.itineraires.choix.value
        val zoom = etat.carte.camera.value?.zoom ?: 13.0
        val tolerance = 24 * 78_271.5 * cos(Math.toRadians(point.lat)) / 2.0.pow(zoom)
        val (i, d) = choix.mapIndexedNotNull { i, c -> Geodesie.surLigne(point, c.option.route.trace)?.let { i to it.distance } }.minByOrNull { it.second } ?: return false
        if (d > tolerance) return false
        etat.itineraires.choisis(i); etat.itineraires.partir()
        return true
    }

    /**
     * Sur l'écran déporté, un appui long montre la vignette : « Ajouter une étape » quand un itinéraire existe (en choix
     * ou en guidage), sinon « Itinéraire jusqu'ici ». Rend vrai si la vignette est montrée.
     */
    fun appuiLong(point: PointGeo): Boolean {
        if (!deporte) return false
        val etape = etat.guidage.actif.value || etat.itineraires.destination.value != null
        etat.guidage.appuiDeporte.value = AppuiDeporte(point, etape)
        return true
    }

    /** Le bouton de la vignette : l'itinéraire jusqu'au point, ou l'étape. Un refus reste écrit sur la vignette. */
    fun prendsAppui(): SuiteGeste {
        val v = etat.guidage.appuiDeporte.value ?: return SuiteGeste.Refuse("Plus de point choisi.")
        val it_ = etat.itineraires
        val suite = if (v.etape) {
            val n = it_.destination.value?.etapes?.size
            when {
                n == null -> SuiteGeste.Refuse("L'itinéraire n'est plus là.")
                n >= 3 -> SuiteGeste.Refuse("Trois étapes au plus.")
                else -> { it_.ajouteEtape(v.point, "Étape ${n + 1}"); SuiteGeste.Fait }
            }
        } else if (!pret()) SuiteGeste.Refuse("La carte du téléphone n'est pas reliée au site d'Igor.")
        else { it_.allerVers(v.point, "Point de la carte", ModeTrajet.VOITURE); SuiteGeste.Fait }
        etat.guidage.appuiDeporte.value = (suite as? SuiteGeste.Refuse)?.let { v.copy(refus = it.raison) }
        return suite
    }

    /** La boucle : les gestes de l'autoradio reçus tant qu'elle tourne, le doigt sur l'écran déporté, et l'envoi des trames dues. */
    suspend fun suis() = coroutineScope {
        if (!autoradio) return@coroutineScope
        val fil = coroutineContext[ContinuationInterceptor]
        val moi: suspend (GesteTrajet) -> SuiteGeste = { g -> if (fil != null) withContext(fil) { geste(g) } else geste(g) }
        PontGuidage.gestes = moi
        try {
            launch {
                etat.touches.collect {
                    if (it is Touche.Carte) touche(it.point)
                    if (it is Touche.Long) appuiLong(it.point)
                }
            }
            while (true) {
                traceDue()?.let { (quand, trace) ->
                    val e = envoiTrace()
                    launch {
                        val ok = try { e != null && (withTimeoutOrNull(ENVOI_MS) { e(trace) } ?: false) }
                            catch (x: CancellationException) { throw x } catch (_: Exception) { false }
                        if (!ok && trace != null) traceRatee(quand)
                    }
                }
                val t = tic()
                val f = envoi()
                if (t != null) launch {
                    val recu = try { if (f == null) null else withTimeoutOrNull(ENVOI_MS) { f(t) } }
                        catch (x: CancellationException) { throw x } catch (_: Exception) { null }
                    if (enVol === t) resultat(recu?.autoradios ?: 0, recu?.alertes ?: 0)
                }
                delay(PAS_MS)
            }
        } finally {
            if (PontGuidage.gestes === moi) PontGuidage.gestes = null
        }
    }

    companion object {
        /** La boucle regarde quatre fois par seconde : « tout de suite » vaut un quart de seconde au plus. */
        const val PAS_MS = 250L
        const val ENVOI_MS = 3_000L
        const val PERDU_MS = 4_000L
        /** Une phrase qui attend depuis plus longtemps n'est plus dite (le virage est passé). */
        const val PERIMEE_MS = 8_000L
        /** Sans choix, le choisi part au bout de 25 s quand l'autoradio peut aussi choisir (10 s sinon). */
        const val DELAI_CHOIX_MS = 25_000L
    }
}
