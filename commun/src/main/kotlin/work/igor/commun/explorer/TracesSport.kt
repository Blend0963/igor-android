package work.igor.commun.explorer

import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.math.roundToInt

/** Comment un tracé se dessine : plein, en tirets (« 9 6 » de la planche C) ou en points (« 1 7 », bouts ronds). */
data class MarqueBalise(val bandes: List<String>, val ronde: Boolean = false)

enum class MotifTrace(val cle: String) { PLEIN("plein"), TIRETS("tirets"), POINTS("points") }

/** Un tracé à montrer seul : sa couleur dit son type (croquis 178, planche C). Largeurs en dp ; [lisereDp] : ce que le liseré ajoute. */
data class TraceChoisi(
    val lignes: List<List<PointGeo>>, val couleur: String, val motif: MotifTrace = MotifTrace.PLEIN,
    val largeur: Double = TracesSport.LARGEUR, val lisere: String = TracesSport.LISERE, val lisereDp: Double = 3.0,
    val lueur: Boolean = false,
    /** La seconde couleur, pleine sous les tirets : le blanc d'un GR, le jaune d'un GR de Pays ; null : une seule couleur. */
    val fond: String? = null,
)

/**
 * Ce qui est choisi sur la carte Igor Sport (un départ des tuiles, une piste, une de mes séances) : l'épingle, grande, et
 * son tracé dès qu'il est lu. [fait] : le liseré or, de l'épingle comme du tracé. [style] : tant que le tracé exact n'est
 * pas là, comment dessiner celui, simplifié, que les tuiles ont déjà : il se voit dès le toucher.
 */
data class ChoisiSport(
    val id: String, val famille: FamilleSport, val fait: Boolean, val depart: PointGeo, val nom: String = "", val trace: TraceChoisi? = null,
    val style: TraceChoisi? = null,
)

/**
 * Le tracé choisi seul, à la couleur de son type (croquis 178), et ce que sa feuille calcule des données déjà connues.
 * Le type d'un parcours (GR, PR, ski de fond et sa couleur…) est celui que dit igor-geo ([style]) ; sans lui, la couleur du sport.
 */
object TracesSport {
    const val LARGEUR = 6.0
    const val LARGEUR_SEANCE = 5.0
    /** Le liseré de tout tracé, et celui, clair, d'une piste noire. */
    const val LISERE = "rgba(4,6,12,0.85)"
    const val LISERE_NOIRE = "#F2EFE9"
    /** Les autres pistes du domaine, tant qu'une est choisie, gardées en repère. */
    const val AUTRES_PISTES = 0.25
    /** Une remontée est « proche » d'une piste à moins de ce nombre de mètres de son haut. */
    const val REMONTEE_M = 400.0

    const val ROUGE_BALISE = "#E0332B"
    const val JAUNE_BALISE = "#FFD21F"
    const val BLANC_BALISE = "#FFFFFF"
    /** Les autres balisages, tels que les nomme igor-geo (liste fermée : rien du web n'arrive jusqu'au style). */
    private val BALISES = mapOf("rouge" to ROUGE_BALISE, "bleu" to "#3B9BFF", "vert" to "#22A65A", "orange" to "#FF8A1F", "violet" to "#9B59D0",
        "noir" to "#1B1B1F", "marron" to "#8A5A33")

    /**
     * Un parcours, à la couleur de son type (croquis 178, planche C) : [balise] est le mot d'igor-geo (gr, grp, pr, une
     * couleur, fond, fond-bleu, rando, vtt, route) ; inconnu : la couleur du sport, en tirets pour une randonnée. [vtt] : on
     * sait déjà que c'en est un.
     */
    fun course(f: FamilleSport, points: List<PointGeo>, vtt: Boolean = false, balise: String? = null): TraceChoisi {
        val l = listOf(points)
        when (f) {
            FamilleSport.RANDO -> when (balise) {
                "gr" -> return TraceChoisi(l, ROUGE_BALISE, MotifTrace.TIRETS, fond = BLANC_BALISE)
                "grp" -> return TraceChoisi(l, ROUGE_BALISE, MotifTrace.TIRETS, fond = JAUNE_BALISE)
                "pr" -> return TraceChoisi(l, JAUNE_BALISE)
                else -> BALISES[balise]?.let { return TraceChoisi(l, it, MotifTrace.TIRETS, fond = BLANC_BALISE) }
            }
            FamilleSport.SKI -> if (balise != null) {
                if (balise == "rando") return TraceChoisi(l, f.couleur, MotifTrace.TIRETS)
                if (balise == "fond") return TraceChoisi(l, f.couleur, MotifTrace.POINTS)
                val n = Pistes.niveau(balise.removePrefix("fond-"))
                if (balise.startsWith("fond-") && n != Piste.Niveau.AUCUN) return piste(Piste("", "", Piste.Sorte.FOND, n, "", l))
            }
            else -> {}
        }
        return TraceChoisi(l, f.couleur, if (f == FamilleSport.RANDO || vtt || (f == FamilleSport.VELO && balise == "vtt")) MotifTrace.TIRETS else MotifTrace.PLEIN)
    }

    /** La marque à montrer dans la feuille : les traits peints d'un balisage de rando, la pastille d'une piste ; null : rien de sûr. */
    fun marque(f: FamilleSport, balise: String?): MarqueBalise? = when (f) {
        FamilleSport.RANDO -> when (balise) {
            "gr" -> MarqueBalise(listOf(BLANC_BALISE, ROUGE_BALISE))
            "grp" -> MarqueBalise(listOf(JAUNE_BALISE, ROUGE_BALISE))
            "pr" -> MarqueBalise(listOf(JAUNE_BALISE))
            "blanc" -> MarqueBalise(listOf(BLANC_BALISE))
            else -> BALISES[balise]?.let { MarqueBalise(listOf(it)) }
        }
        FamilleSport.SKI -> if (balise?.startsWith("fond-") == true && nomBalise(f, balise) != null) MarqueBalise(listOf(course(f, emptyList(), balise = balise).couleur), ronde = true) else null
        else -> null
    }

    /** Le type en clair, pour la feuille : « GR », « PR », « Ski de fond · piste bleue » ; null : rien de sûr à dire. */
    fun nomBalise(f: FamilleSport, balise: String?): String? = when (f) {
        FamilleSport.RANDO -> when (balise) { "gr" -> "GR"; "grp" -> "GR de Pays"; "pr" -> "PR"; in BALISES -> "Balisage $balise"; "blanc" -> "Balisage blanc"; else -> null }
        FamilleSport.VELO -> when (balise) { "vtt" -> "VTT"; "route" -> "Véloroute"; else -> null }
        FamilleSport.SKI -> when {
            balise == "rando" -> "Ski de rando"
            balise == "fond" -> "Ski de fond"
            balise?.startsWith("fond-") == true -> Pistes.niveau(balise.removePrefix("fond-")).takeIf { it != Piste.Niveau.AUCUN }?.let { "Fond · ${it.mot}" }
            else -> null
        }
        else -> null
    }

    /** Une de mes séances : or, avec une lueur. */
    fun seance(points: List<PointGeo>) = TraceChoisi(listOf(points), FamilleSport.OR, largeur = LARGEUR_SEANCE, lueur = true)

    /** Une piste : sa couleur officielle ; le fond en points, le ski de randonnée en tirets, la noire cernée de clair. */
    fun piste(p: Piste): TraceChoisi {
        val noire = p.niveau == Piste.Niveau.NOIR
        return TraceChoisi(
            p.traces, if (p.sorte == Piste.Sorte.RANDO && p.niveau == Piste.Niveau.AUCUN) FamilleSport.SKI.couleur else if (p.sorte == Piste.Sorte.REMONTEE) "#8A8F98" else Pistes.couleur(p),
            when (p.sorte) { Piste.Sorte.FOND -> MotifTrace.POINTS; Piste.Sorte.RANDO, Piste.Sorte.REMONTEE -> MotifTrace.TIRETS; Piste.Sorte.ALPIN -> MotifTrace.PLEIN },
            lisere = if (noire) LISERE_NOIRE else LISERE, lisereDp = if (noire) 2.6 else 3.0,
        )
    }

    /** La même couleur, à [part] de sa force (« #RRGGBB » ou « rgba(r,g,b,a) ») ; une écriture inconnue est rendue telle quelle. */
    fun pale(couleur: String, part: Double): String {
        fun rgba(r: Int, g: Int, b: Int, a: Double) = "rgba($r,$g,$b,${(a * 100).roundToInt() / 100.0})"
        if (HEX.matches(couleur)) return couleur.drop(1).chunked(2).map { it.toInt(16) }.let { (r, g, b) -> rgba(r, g, b, part) }
        val m = RGBA.matchEntire(couleur) ?: return couleur
        val (r, g, b, a) = m.destructured
        return rgba(r.toInt(), g.toInt(), b.toInt(), (a.toDoubleOrNull() ?: return couleur) * part)
    }
    private val HEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val RGBA = Regex("^rgba\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*([0-9.]+)\\s*\\)$")

    /** Le tracé choisi, puis son départ (l'épingle et le point blanc) ; [c] null : rien. */
    fun geojson(c: ChoisiSport?): String = buildJsonObject {
        put("type", "FeatureCollection")
        putJsonArray("features") {
            if (c == null) return@putJsonArray
            c.trace?.let { t ->
                t.lignes.filter { it.size >= 2 }.forEach { l ->
                    addJsonObject {
                        put("type", "Feature")
                        putJsonObject("geometry") {
                            put("type", "LineString")
                            putJsonArray("coordinates") { l.forEach { p -> addJsonArray { add(p.lon); add(p.lat) } } }
                        }
                        putJsonObject("properties") {
                            put("couleur", t.couleur); put("motif", t.motif.cle); put("largeur", t.largeur)
                            put("lisere", t.lisere); put("lisereDp", t.lisereDp); t.fond?.let { put("fond", it) }
                            put("lueur", if (t.lueur) 1 else 0); put("fait", if (c.fait && !t.lueur) 1 else 0)
                        }
                    }
                }
            }
            addJsonObject {
                put("type", "Feature")
                putJsonObject("geometry") { put("type", "Point"); putJsonArray("coordinates") { add(c.depart.lon); add(c.depart.lat) } }
                putJsonObject("properties") {
                    put("id", c.id); put("d", c.famille.cle); put("nom", c.nom); put("image", StyleDepartsSport.nomEpingleChoisie(c.famille.cle, c.fait))
                }
            }
        }
    }.toString()

    /** « télésiège des Crêtes » : le genre de la remontée (OSM) et son nom, sans répéter le genre. */
    fun nomRemontee(r: Piste): String {
        val genre = Pistes.sousTitre(r).lowercase()
        val nom = r.nom.trim()
        return if (nom.isEmpty()) genre else if (nom.lowercase().startsWith(genre)) nom.replaceFirstChar(Char::lowercase) else "$genre $nom"
    }

    /** La remontée des pistes chargées dont un bout est le plus près du haut de [p] (OSM trace une piste de haut en bas) ; null au-delà de [REMONTEE_M]. */
    fun remonteeProche(p: Piste, pistes: List<Piste>): String? {
        val haut = p.traces.maxByOrNull { it.size }?.firstOrNull() ?: return null
        return pistes.filter { it.sorte == Piste.Sorte.REMONTEE && it.id != p.id }
            .mapNotNull { r -> r.traces.flatMap { listOfNotNull(it.firstOrNull(), it.lastOrNull()) }.minOfOrNull { Sentiers.distanceM(it, haut) }?.let { r to it } }
            .filter { it.second <= REMONTEE_M }.minByOrNull { it.second }?.first?.let(::nomRemontee)
    }

    /**
     * La durée estimée, en minutes, par la règle d'igor-geo (sorties.py, `temps_estime`, ses allures par défaut) : la fiche
     * d'un départ touché sur la carte ne la porte pas. Pour la marche et le ski de randonnée, la montée compte (10 min par
     * 100 m) : inconnue, pas d'estimation.
     */
    fun estimeMin(s: SportCourse, km: Double, monteeM: Double?): Int? {
        if (km <= 0) return null
        val marche = s == SportCourse.RANDONNEE || s == SportCourse.SKI
        if (marche && monteeM == null) return null
        val allure = when (s) {
            SportCourse.RANDONNEE -> 15.0; SportCourse.TRAIL -> 8.0; SportCourse.COURSE -> 6.0
            SportCourse.VTT -> 4.0; SportCourse.KAYAK -> 10.0; SportCourse.SKI -> 12.0
        }
        return (km * allure + if (marche) (monteeM ?: 0.0).coerceAtLeast(0.0) / 10 else 0.0).roundToInt().takeIf { it > 0 }
    }
}
