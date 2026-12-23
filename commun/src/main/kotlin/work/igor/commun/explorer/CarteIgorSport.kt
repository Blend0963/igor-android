package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.PlaceCasier
import work.igor.commun.montre.Territoire
import java.time.Instant
import java.time.ZoneId
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * La carte Igor Sport (croquis 148, planches B et C) : ce qu'elle montre et calcule, sans dessin. Les départs de
 * course sont les Sorties d'igor-geo (relations d'OSM et Geotrek, `GET /geo/sorties`) ; les sommets, cols et refuges,
 * `GET /geo/sommets` ; la fiche d'une course, `GET /geo/sortie/<id>`. Rien n'est inventé : un chiffre que personne
 * n'a donné n'est pas montré.
 */
enum class SportCourse(val cle: String, val nom: String, val picto: String, val couleur: String, val geo: String) {
    TRAIL("trail", "Trail", "course-pied", "#FF6A2B", "trail"),
    RANDONNEE("randonnee", "Randonnée", "hiking", "#FFC83D", "randonnee"),
    VTT("vtt", "VTT", "bike", "#2FD69B", "vtt"),
    SKI("ski", "Ski de rando", "ski", "#8FD3FF", "ski_rando"),
    KAYAK("kayak", "Kayak", "kayak", "#3D8BFF", "kayak"),
    COURSE("course", "Course", "course-pied", "#FF4F9A", "course"),
    ;

    /** Le matériel qui compte pour ce sport, par place du casier (« Équipement conseillé »). */
    val places: List<PlaceCasier>
        get() = when (this) {
            TRAIL, COURSE -> listOf(PlaceCasier.PIEDS, PlaceCasier.SAC, PlaceCasier.MONTRE)
            RANDONNEE -> listOf(PlaceCasier.PIEDS, PlaceCasier.SAC, PlaceCasier.BATONS)
            VTT -> listOf(PlaceCasier.VELO, PlaceCasier.TETE, PlaceCasier.MAINS)
            SKI -> listOf(PlaceCasier.SKI, PlaceCasier.BATONS, PlaceCasier.TETE)
            KAYAK -> listOf(PlaceCasier.BATEAU, PlaceCasier.HAUT)
        }

    companion object { fun de(cle: String?) = entries.firstOrNull { it.cle == cle } }
}

/** Un départ de course (une Sortie d'igor-geo). [monteeM] seulement si igor-geo l'a donnée. */
data class DepartCourse(
    val id: String, val nom: String, val sport: SportCourse, val distanceKm: Double, val monteeM: Double?,
    val boucle: Boolean, val complet: Boolean, val depart: PointGeo, val eloignementKm: Double?, val tempsMin: Int?,
    val reseau: String?, val source: String,
)

data class Abri(val nom: String, val sorte: String, val point: PointGeo, val distanceM: Int)

/** La fiche d'une course : son tracé, son profil (altitudes de l'IGN, null là où il n'y en a pas), ses abris. */
data class FicheCourse(
    val id: String, val nom: String, val points: List<PointGeo>, val profil: List<Double?>, val monteeM: Double?,
    val descenteM: Double?, val pointHautM: Int?, val abris: List<Abri>, val gpx: Boolean, val complet: Boolean,
    val credits: List<String>, val reseau: String?,
)

enum class SorteMontagne { SOMMET, COL, REFUGE }

data class LieuMontagne(val id: String, val sorte: SorteMontagne, val nom: String?, val alt: Int?, val point: PointGeo)

/** La difficulté (les chevrons de la balise) : 1 facile, 2 moyen, 3 difficile, d'après la longueur et la montée. */
enum class Difficulte(val chevrons: Int, val nom: String) {
    FACILE(1, "Facile"), MOYEN(2, "Moyen"), DIFFICILE(3, "Difficile");

    companion object {
        /** Effort en « km-effort » (1 km + 1 km par 100 m de montée) : < 12 facile, < 25 moyen, sinon difficile. */
        fun de(km: Double, monteeM: Double?): Difficulte {
            val e = km + (monteeM ?: 0.0) / 100.0
            return if (e < 12) FACILE else if (e < 25) MOYEN else DIFFICILE
        }
    }
}

/** Le créneau sans pluie (« Fenêtre idéale ») : de [debut] à [fin] heures, aujourd'hui. */
data class Fenetre(val debut: Int, val fin: Int) {
    fun texte() = "$debut–$fin h"
}

/** Ce que la course ferait gagner (« À débloquer ») : des sommets pas encore atteints et la part de territoire. */
data class ADebloquer(val sommets: List<LieuMontagne>, val territoirePct: Double?)

/** Une ligne d'« Équipement conseillé » : l'objet du casier pour cette place, ou null (il manque : pastille rose). */
data class Conseil(val place: PlaceCasier, val objet: ObjetCasier?)

object CarteSport {
    /** Le rayon des départs autour du centre de la carte. */
    const val RAYON_KM = 15
    /** Un sommet est « sur » la course à moins de ce nombre de mètres de son tracé (comme la collection du site). */
    const val SOMMET_SUR_TRACE_M = 60.0
    /** Les heures où une fenêtre peut tenir, et sa longueur minimale. */
    const val JOUR_DEBUT = 8
    const val JOUR_FIN = 20
    const val FENETRE_MIN_H = 2
    /** Une heure « idéale » : pluie probable sous ce seuil et code météo (WMO) d'un ciel sans précipitation. */
    const val PLUIE_MAX = 30
    /** Sous ce niveau d'énergie (Body Battery de la montre), Igor ne propose pas de sortir. */
    const val ENERGIE_MIN = 50

    // --- Lectures ---------------------------------------------------------------------------------------------------

    fun departs(e: JsonElement, sport: SportCourse): List<DepartCourse> {
        val o = e as? JsonObject ?: return emptyList()
        if (o.bool("ok") == false) return emptyList()
        return (o["sorties"] as? JsonArray).orEmpty().mapNotNull { x ->
            val s = x as? JsonObject ?: return@mapNotNull null
            val p = point(s["depart"]) ?: return@mapNotNull null
            DepartCourse(
                id = s.texte("id")?.takeIf { ID.matches(it) } ?: return@mapNotNull null,
                nom = s.texte("nom")?.take(80) ?: "Sans nom", sport = sport,
                distanceKm = s.reel("distance_km")?.takeIf { it >= 0 } ?: return@mapNotNull null,
                monteeM = s.reel("montee_m")?.takeIf { it >= 0 }, boucle = s.bool("boucle") ?: false,
                complet = s.bool("complet") ?: false, depart = p, eloignementKm = s.reel("eloignement_km"),
                tempsMin = s.reel("temps_min")?.roundToInt(), reseau = s.texte("reseau"), source = s.texte("source") ?: "osm",
            )
        }.take(40)
    }

    fun fiche(e: JsonElement): FicheCourse? {
        val s = e as? JsonObject ?: return null
        if (s.bool("ok") == false) return null
        val pts = (s["points"] as? JsonArray).orEmpty().mapNotNull { point(it) }
        val profil = (s["profil"] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.doubleOrNull }
        val abris = (s["abris"] as? JsonArray).orEmpty().mapNotNull { x ->
            val a = x as? JsonObject ?: return@mapNotNull null
            val lat = a.reel("lat") ?: return@mapNotNull null; val lon = a.reel("lon") ?: return@mapNotNull null
            Abri(a.texte("nom")?.take(80) ?: "Sans nom", a.texte("sorte") ?: "abri", PointGeo(lat, lon), a.reel("distance_m")?.roundToInt() ?: 0)
        }
        return FicheCourse(
            id = s.texte("id") ?: return null, nom = s.texte("nom")?.take(80) ?: "Sans nom", points = pts, profil = profil.take(400),
            monteeM = s.reel("montee_m"), descenteM = s.reel("descente_m"), pointHautM = s.reel("point_haut_m")?.roundToInt(),
            abris = abris.take(20), gpx = s.bool("gpx") ?: false, complet = s.bool("complet") ?: pts.isNotEmpty(),
            credits = (s["credits"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.take(80) },
            reseau = s.texte("reseau"),
        )
    }

    fun lieux(e: JsonElement): List<LieuMontagne> {
        val o = e as? JsonObject ?: return emptyList()
        return (o["lieux"] as? JsonArray).orEmpty().mapNotNull { x ->
            val l = x as? JsonObject ?: return@mapNotNull null
            val sorte = when (l.texte("sorte")) { "sommet" -> SorteMontagne.SOMMET; "col" -> SorteMontagne.COL; "refuge" -> SorteMontagne.REFUGE; else -> return@mapNotNull null }
            val lat = l.reel("lat") ?: return@mapNotNull null; val lon = l.reel("lon") ?: return@mapNotNull null
            LieuMontagne(l.texte("id") ?: "$lat,$lon", sorte, l.texte("nom")?.take(60), l.reel("alt")?.roundToInt(), PointGeo(lat, lon))
        }.take(200)
    }

    // --- Calculs ----------------------------------------------------------------------------------------------------

    /** La boîte demandée à igor-geo pour les sommets : centrée, 0,5° au plus de côté (sa borne). */
    fun boite(centre: PointGeo, demiCote: Double = 0.2): String {
        val d = demiCote.coerceIn(0.01, 0.25)
        fun f(v: Double) = "%.4f".format(java.util.Locale.ROOT, v)
        return "${f(centre.lon - d)},${f(centre.lat - d)},${f(centre.lon + d)},${f(centre.lat + d)}"
    }

    /** Un sommet est-il dans la collection (atteint) ? À 60 m d'un sommet atteint, ou du même identifiant. */
    fun atteint(l: LieuMontagne, c: CollectionSommets?): Boolean =
        c != null && c.sommets.any { it.id == l.id || Sentiers.distanceM(it.point, l.point) <= SOMMET_SUR_TRACE_M }

    /**
     * La plus longue suite d'heures sans pluie aujourd'hui, de [JOUR_DEBUT] à [JOUR_FIN] et pas avant l'heure en
     * cours, d'au moins [FENETRE_MIN_H] heures ; null s'il n'y en a pas (ou pas de prévision).
     */
    fun fenetre(heures: List<work.igor.connect.contrat.Temps>, maintenant: Long, zone: ZoneId): Fenetre? {
        val auj = Instant.ofEpochMilli(maintenant).atZone(zone)
        val hNow = auj.hour
        val bonnes = heures.mapNotNull { t ->
            val z = Instant.ofEpochMilli(t.t).atZone(zone)
            if (z.toLocalDate() != auj.toLocalDate() || z.hour < maxOf(JOUR_DEBUT, hNow) || z.hour >= JOUR_FIN) return@mapNotNull null
            z.hour.takeIf { (t.pluieProba ?: 100) < PLUIE_MAX && t.code in CIEL_SEC }
        }.toSortedSet()
        var meilleur: Fenetre? = null
        var debut = -1; var prec = -2
        for (h in bonnes + listOf(Int.MAX_VALUE)) {
            if (h != prec + 1) {
                if (debut >= 0 && prec + 1 - debut >= FENETRE_MIN_H && (meilleur == null || prec + 1 - debut > meilleur.fin - meilleur.debut)) meilleur = Fenetre(debut, prec + 1)
                debut = h
            }
            prec = h
        }
        return meilleur
    }

    /**
     * L'invitation d'Igor (« Igor · On y va ? »), seulement quand tout le permet : une fenêtre sans pluie, une énergie
     * (Body Battery de la montre) d'au moins [ENERGIE_MIN], et aucun rendez-vous de l'agenda pendant la fenêtre.
     * Jamais un reproche : sinon, rien.
     */
    fun invitation(f: Fenetre?, energie: Int?, occupe: List<Pair<Int, Int>>, d: DepartCourse?): String? {
        if (f == null || energie == null || energie < ENERGIE_MIN || d == null) return null
        if (occupe.any { (a, b) -> a < f.fin && b > f.debut }) return null
        val loin = d.eloignementKm?.let { if (it < 1) "tout près" else "à ${km(it)} km" } ?: "près d'ici"
        return "Ciel sans pluie de ${f.debut} h à ${f.fin} h, Body Battery $energie. ${d.nom} vous attend, $loin."
    }

    /** Les sommets à moins de 60 m du tracé et pas encore atteints, et la part de territoire neuve. */
    fun aDebloquer(trace: List<PointGeo>, lieux: List<LieuMontagne>, c: CollectionSommets?, t: Territoire?): ADebloquer {
        val sommets = lieux.filter { it.sorte == SorteMontagne.SOMMET && !atteint(it, c) && trace.any { p -> Sentiers.distanceM(p, it.point) <= SOMMET_SUR_TRACE_M } }
        val pct = t?.takeIf { it.sentiers > 0 && it.pasLat > 0 && it.pasLon > 0 }?.let { ter ->
            val deja = ter.cellules.toHashSet()
            val neuves = trace.map { floor(it.lat / ter.pasLat).toInt() to floor(it.lon / ter.pasLon).toInt() }.toHashSet() - deja
            (neuves.size * 100.0 / ter.sentiers).takeIf { it >= 0.1 }
        }
        return ADebloquer(sommets, pct)
    }

    /** « Équipement conseillé » : pour chaque place utile au sport, l'objet du casier le plus usé (pas retiré). */
    fun conseils(s: SportCourse, casier: List<ObjetCasier>): List<Conseil> =
        s.places.map { p -> Conseil(p, casier.filter { !it.retire && it.place == p }.maxByOrNull { it.km + it.heures }) }

    /** La durée estimée, « 2 h 05 » ou « 45 min ». */
    fun duree(min: Int): String = if (min < 60) "$min min" else "${min / 60} h %02d".format(min % 60)

    fun km(v: Double): String = if (v >= 10) v.roundToInt().toString() else "%.1f".format(java.util.Locale.FRANCE, v)

    // --- Aides ------------------------------------------------------------------------------------------------------

    private val ID = Regex("^[A-Za-z0-9_-]{1,40}$")
    /** Les codes WMO d'un ciel sans précipitation : clair à couvert, brouillard. */
    private val CIEL_SEC = setOf(0, 1, 2, 3, 45, 48)

    private fun point(e: JsonElement?): PointGeo? {
        val a = e as? JsonArray ?: return null
        val lat = (a.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: return null
        val lon = (a.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return null
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) PointGeo(lat, lon) else null
    }
    private fun JsonObject.texte(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    private fun JsonObject.reel(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull
    @Suppress("unused") private fun JsonObject.entier(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
}

/** Ce que la carte Sport demande à igor-geo, par la porte de la carte. */
class ClientCarteSport(private val geo: Geo) {
    /** L'état des tuiles de sport de la maison (croquis 156) ; null en panne ou réponse illisible. */
    suspend fun etatTuiles(): EtatTuilesSport? =
        runCatching { LecturesCarteSport.etatTuiles(geo.get("sport/tuiles/etat")) }.getOrNull()

    suspend fun departs(centre: PointGeo, sport: SportCourse, rayonKm: Int = CarteSport.RAYON_KM): List<DepartCourse> =
        CarteSport.departs(geo.get("sorties", mapOf(
            "lat" to "%.4f".format(java.util.Locale.ROOT, centre.lat), "lon" to "%.4f".format(java.util.Locale.ROOT, centre.lon),
            "rayon_km" to rayonKm.toString(), "sport" to sport.geo)), sport)

    suspend fun fiche(id: String): FicheCourse? = CarteSport.fiche(geo.get("sortie/$id"))

    /** Chercher un lieu pour les Sorties (« Chamrousse », « Annecy ») : 5 au plus, jamais le premier pris en silence. */
    suspend fun ou(q: String): List<Pair<String, PointGeo>> {
        val t = q.trim().take(80).takeIf { it.length >= 2 } ?: return emptyList()
        val o = geo.get("sorties/lieux", mapOf("q" to t)) as? JsonObject ?: return emptyList()
        return (o["lieux"] as? JsonArray).orEmpty().mapNotNull { x ->
            val l = x as? JsonObject ?: return@mapNotNull null
            val lat = (l["lat"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val lon = (l["lon"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val nom = (l["nom"] as? JsonPrimitive)?.content?.take(60) ?: return@mapNotNull null
            val d = (l["detail"] as? JsonPrimitive)?.content?.take(60)
            (if (d.isNullOrBlank()) nom else "$nom · $d") to PointGeo(lat, lon)
        }.take(5)
    }

    suspend fun lieux(centre: PointGeo): List<LieuMontagne> = CarteSport.lieux(geo.get("sommets", mapOf("bbox" to CarteSport.boite(centre))))
}

/**
 * Ce que le cœur sait du sport de l'utilisateur, pour la carte Sport (croquis 148) : la collection des sommets, le
 * territoire découvert, le casier, la Body Battery de la montre (jamais inventée : null sans montre), les heures
 * occupées d'aujourd'hui (agenda) et le ciel heure par heure. Chaque partie peut manquer.
 */
data class DonneesSport(
    val collection: CollectionSommets? = null,
    val territoire: Territoire? = null,
    val casier: List<ObjetCasier> = emptyList(),
    val energie: Int? = null,
    val occupe: List<Pair<Int, Int>> = emptyList(),
    val heures: List<work.igor.connect.contrat.Temps> = emptyList(),
)

object AgendaSport {
    /** Les heures occupées d'aujourd'hui ([debut], [fin] en heures locales), sans les journées entières. */
    fun occupe(evenements: List<work.igor.commun.coeur.OccurrenceAgenda>, maintenant: Long, zone: ZoneId): List<Pair<Int, Int>> {
        val jour = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        return evenements.filter { !it.journee }.mapNotNull { o ->
            val d = Instant.ofEpochMilli(o.debut).atZone(zone)
            val f = Instant.ofEpochMilli(o.fin).atZone(zone)
            if (d.toLocalDate() > jour || f.toLocalDate() < jour) return@mapNotNull null
            val a = if (d.toLocalDate() < jour) 0 else d.hour
            val b = if (f.toLocalDate() > jour) 24 else f.hour + if (f.minute > 0) 1 else 0
            (a to b).takeIf { b > a }
        }
    }
}

/** Une caméra posée au pied d'une montée, tournée vers son sommet (demande du 19 décembre : « caler la vue en bas du sommet »). */
data class CameraPied(val centre: PointGeo, val cap: Double, val inclinaison: Double, val zoom: Double)

object VueDuPied {
    const val INCLINAISON = 72.0
    /** Le centre de la vue, entre le pied et le sommet : le pied reste en bas de l'écran, le sommet en haut. */
    const val PART_VERS_SOMMET = 0.35

    /** La caméra au pied [pied], vers [sommet] ; null s'ils sont à moins de 50 m l'un de l'autre. */
    fun camera(pied: PointGeo, sommet: PointGeo): CameraPied? {
        val d = Sentiers.distanceM(pied, sommet)
        if (d < 50) return null
        val centre = PointGeo(pied.lat + (sommet.lat - pied.lat) * PART_VERS_SOMMET, pied.lon + (sommet.lon - pied.lon) * PART_VERS_SOMMET)
        val zoom = (15.5 - kotlin.math.ln(d / 500.0) / kotlin.math.ln(2.0)).coerceIn(11.5, 16.5)
        return CameraPied(centre, work.igor.commun.explorer.guidage.Geodesie.cap(pied, sommet), INCLINAISON, zoom)
    }

    /** Une course : de son départ à son point le plus haut (profil de l'IGN), sinon à son dernier point. */
    fun course(points: List<PointGeo>, profil: List<Double?>): CameraPied? {
        if (points.size < 2) return null
        val haut = profil.withIndex().filter { it.value != null && it.index < points.size }.maxByOrNull { it.value!! }?.index ?: points.lastIndex
        return camera(points.first(), points[if (haut == 0) points.lastIndex else haut])
    }

    /** Une piste (OSM la trace de haut en bas) : du bas vers le haut. */
    fun piste(trace: List<PointGeo>): CameraPied? = if (trace.size < 2) null else camera(trace.last(), trace.first())
}

/**
 * Le voile du territoire (planche B) : un carré sombre et hachuré autour de [centre], percé des cellules déjà
 * parcourues (la grille du cœur, floor(lat / pas)). Au plus [MAX_TROUS] cellules, les plus proches du centre.
 */
object VoileTerritoire {
    const val DEMI_COTE = 0.25
    const val MAX_TROUS = 2500

    fun contour(centre: PointGeo, d: Double = DEMI_COTE) = listOf(
        PointGeo(centre.lat - d, centre.lon - d), PointGeo(centre.lat - d, centre.lon + d),
        PointGeo(centre.lat + d, centre.lon + d), PointGeo(centre.lat + d, centre.lon - d),
    )

    fun trous(t: Territoire, centre: PointGeo, d: Double = DEMI_COTE): List<List<PointGeo>> {
        if (t.pasLat <= 0 || t.pasLon <= 0) return emptyList()
        // Un peu en dedans du contour : un trou ne touche jamais le bord.
        val m = d - maxOf(t.pasLat, t.pasLon)
        return t.cellules.asSequence()
            .map { (i, j) -> Triple(i, j, PointGeo(i * t.pasLat, j * t.pasLon)) }
            .filter { (_, _, p) -> kotlin.math.abs(p.lat - centre.lat) < m && kotlin.math.abs(p.lon - centre.lon) < m }
            .sortedBy { (_, _, p) -> kotlin.math.abs(p.lat - centre.lat) + kotlin.math.abs(p.lon - centre.lon) }
            .take(MAX_TROUS)
            .map { (i, j, _) ->
                val a = i * t.pasLat; val b = j * t.pasLon
                listOf(PointGeo(a, b), PointGeo(a + t.pasLat, b), PointGeo(a + t.pasLat, b + t.pasLon), PointGeo(a, b + t.pasLon))
            }.toList()
    }
}

/** Le temps d'accès estimé jusqu'à un départ (« À ≈ 6 min ») : la distance à vol d'oiseau × 1,3, à 45 km/h. */
fun accesMin(eloignementKm: Double): Int = kotlin.math.max(1, (eloignementKm * 1.3 / 45.0 * 60).roundToInt())

/** Une étape du survol : la caméra, la durée pour y aller, et si c'est un vol (arc qui monte) ou un glissé. */
data class EtapeSurvol(val camera: CameraPied, val dureeMs: Long, val vol: Boolean)

/**
 * Le survol d'un tracé, comme l'aperçu d'une épreuve dans un jeu (demande du 19 décembre) : tout le parcours vu de
 * haut, puis la caméra file le long du tracé dans son sens, puis se pose au départ, penchée vers le but. Pour tous
 * les tracés : courses, sentiers, tracés gardés, pistes. Un geste sur la carte l'interrompt (côté carte).
 */
object SurvolTrace {
    private const val ARRETS = 4

    /** [points] dans le sens du parcours ; [but] : là où regarder depuis le départ (le sommet), sinon le point le plus loin. */
    fun trace(points: List<PointGeo>, but: PointGeo?): List<EtapeSurvol> {
        if (points.size < 2) return emptyList()
        val loin = but ?: points.maxBy { Sentiers.distanceM(points.first(), it) }
        val fin = VueDuPied.camera(points.first(), loin) ?: return emptyList()
        return apercu(points) + longe(points) + EtapeSurvol(fin, 1_800L, vol = false)
    }

    /** Une course : regardée depuis son départ vers son point le plus haut (profil de l'IGN). */
    fun course(points: List<PointGeo>, profil: List<Double?>): List<EtapeSurvol> {
        val haut = profil.withIndex().filter { it.value != null && it.index in 1 until points.size }.maxByOrNull { it.value!! }?.index
        return trace(points, haut?.let { points[it] })
    }

    /** Une piste (OSM la trace du haut vers le bas) : survolée de bas en haut, puis posée en haut, face à la pente. */
    fun piste(trace: List<PointGeo>): List<EtapeSurvol> {
        if (trace.size < 2) return emptyList()
        val pente = trace[(trace.size * 0.6).toInt().coerceIn(1, trace.lastIndex)]
        val fin = VueDuPied.camera(trace.first(), pente) ?: return emptyList()
        val montee = trace.reversed()
        return apercu(montee) + longe(montee) + EtapeSurvol(fin, 1_800L, vol = false)
    }

    /**
     * Le même survol, mais posé à la fin sur le tracé entier, dans ce que la feuille laisse voir (croquis 178, planche B) :
     * au pied du départ, la feuille le cacherait. Sans la taille de la carte ([largeur], [hauteur] en dp) : inchangé.
     */
    fun cadre(etapes: List<EtapeSurvol>, points: List<PointGeo>, largeur: Double, hauteur: Double, marges: MargesCadre): List<EtapeSurvol> {
        if (etapes.isEmpty() || points.size < 2) return etapes
        val c = Cadrage.camera(points, largeur, hauteur, marges, POSE_INCLINAISON) ?: return etapes
        return etapes.dropLast(1) + etapes.last().copy(camera = CameraPied(c.centre, 0.0, POSE_INCLINAISON, c.zoom))
    }

    /** La place prise autour du tracé choisi : l'en-tête et les boutons, et la feuille ([feuilleDp] : sa hauteur mesurée), dessous ou à gauche sur un écran large. */
    fun marges(largeur: Int, hauteur: Int, feuilleDp: Int?): MargesCadre =
        if (largeur > 600) MargesCadre(haut = 40, droite = 84, bas = 32, gauche = 584)
        else MargesCadre(haut = 156, droite = 76, bas = (feuilleDp ?: FEUILLE_DP).coerceAtMost((hauteur * 0.6).toInt().coerceAtLeast(0)) + 24, gauche = 32)
    private const val FEUILLE_DP = 336
    private const val POSE_INCLINAISON = 30.0

    /**
     * L'étape [e] dégagée du relief (demande du 19 décembre : « attention aux montagnes devant la caméra ») : si une
     * montagne coupe la vue sur le centre, la caméra tourne autour de lui (±30 à 180°) puis, au besoin, regarde plus
     * d'en haut, comme la relecture (CameraDegagee). L'altitude vient de la carte ; inconnue, rien ne change.
     */
    fun degage(e: EtapeSurvol, altitude: (PointGeo) -> Double?, hauteurDp: Double): EtapeSurvol {
        val c = e.camera
        val d = work.igor.commun.sport.CameraDegagee(hauteurDp)
            .verifie(altitude, work.igor.commun.sport.CameraSurvol(c.centre.lat, c.centre.lon, c.cap, c.inclinaison, c.zoom, 0.0))
        if (d == work.igor.commun.sport.Degagement.AUCUN) return e
        return e.copy(camera = c.copy(cap = ((c.cap + d.ecartCap) % 360 + 360) % 360, inclinaison = d.inclinaison?.let { minOf(it, c.inclinaison) } ?: c.inclinaison))
    }

    /** Tout le parcours, vu de haut et un peu penché, tourné dans le sens du départ vers l'arrivée. */
    private fun apercu(p: List<PointGeo>): List<EtapeSurvol> {
        val s = p.minOf { it.lat }; val n = p.maxOf { it.lat }; val o = p.minOf { it.lon }; val e = p.maxOf { it.lon }
        val centre = PointGeo((s + n) / 2, (o + e) / 2)
        val diag = Sentiers.distanceM(PointGeo(s, o), PointGeo(n, e)).coerceAtLeast(200.0)
        val zoom = (14.2 - kotlin.math.ln(diag / 1000.0) / kotlin.math.ln(2.0)).coerceIn(9.0, 15.0)
        // Vers l'arrivée ; pour une boucle (arrivée au départ), vers le point le plus loin du départ.
        val vers = if (Sentiers.distanceM(p.first(), p.last()) > 300) p.last() else p.maxBy { Sentiers.distanceM(p.first(), it) }
        val cap = if (Sentiers.distanceM(p.first(), vers) > 100) work.igor.commun.explorer.guidage.Geodesie.cap(p.first(), vers) else 0.0
        return listOf(EtapeSurvol(CameraPied(centre, cap, 45.0, zoom), 2_000L, vol = true))
    }

    /** Quelques arrêts le long du tracé (à 20, 40, 60, 80 % de sa longueur), la caméra tournée vers la suite. */
    private fun longe(p: List<PointGeo>): List<EtapeSurvol> {
        val cumul = DoubleArray(p.size)
        for (i in 1 until p.size) cumul[i] = cumul[i - 1] + Sentiers.distanceM(p[i - 1], p[i])
        val total = cumul.last()
        if (total < 300) return emptyList()
        fun a(part: Double): Int { val d = total * part; return cumul.indexOfFirst { it >= d }.let { if (it < 0) p.lastIndex else it } }
        val zoom = (16.0 - kotlin.math.ln(total / 2000.0) / kotlin.math.ln(2.0)).coerceIn(13.0, 16.0)
        return (1..ARRETS).mapNotNull { k ->
            val i = a(k / (ARRETS + 1.0)); val j = a((k + 0.6) / (ARRETS + 1.0))
            if (j <= i || Sentiers.distanceM(p[i], p[j]) < 20) null
            else EtapeSurvol(CameraPied(p[i], work.igor.commun.explorer.guidage.Geodesie.cap(p[i], p[j]), 62.0, zoom), 900L, vol = false)
        }
    }
}
