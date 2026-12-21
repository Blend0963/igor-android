package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.floor

/**
 * La carte Igor Sport « façon jeu » (croquis 156, conception du 20 décembre 2026) : les départs de France, tirés des
 * tuiles qu'igor-geo fabrique chaque nuit (`sport/tuiles/{z}/{x}/{y}.pbf`, couches `departs` et `traces`), et mes
 * propres séances (une source GeoJSON regroupée de la même façon). Rien ici ne dessine : des sources et des calques de
 * style en JSON, que le moteur de carte lit tels quels ([CarteMapbox] dans :explorer), et l'anneau des groupes.
 */
enum class FamilleSport(val cle: String, val nom: String, val couleur: String, val picto: String) {
    COURSE("course", "Course · Trail", "#FF5A1F", "course-pied"),
    RANDO("rando", "Randonnée", "#2FE07A", "hiking"),
    VELO("velo", "Vélo · VTT", "#2F8BFF", "bike"),
    SKI("ski", "Ski", "#A45CFF", "ski"),
    KAYAK("kayak", "Kayak", "#22D3EE", "kayak"),
    ;

    /** L'image du départ (pastille et pictogramme blanc), que la carte dessine quand le moteur la demande. */
    val image: String get() = "sport-$cle"

    /** Le sport des Sorties d'igor-geo le plus proche (la fiche `sortie/{id}`, le carrousel) ; la course est un trail. */
    val sportCourse: SportCourse get() = when (this) {
        COURSE -> SportCourse.TRAIL; RANDO -> SportCourse.RANDONNEE; VELO -> SportCourse.VTT; SKI -> SportCourse.SKI; KAYAK -> SportCourse.KAYAK
    }

    companion object {
        /** Ce qui est fait : l'anneau d'un départ, le tracé plein. */
        const val OR = "#FFC83D"
        const val ZOOM_TRACES = 12.0
        const val ZOOM_GROUPES_MAX = 11.0
        const val ZOOM_NOMS = 14.0

        fun de(s: SportCourse): FamilleSport = when (s) {
            SportCourse.TRAIL, SportCourse.COURSE -> COURSE
            SportCourse.RANDONNEE -> RANDO
            SportCourse.VTT -> VELO
            SportCourse.SKI -> SKI
            SportCourse.KAYAK -> KAYAK
        }

        fun deCle(cle: String?): FamilleSport? = entries.firstOrNull { it.cle == cle }
    }
}

private fun a(vararg e: Any): JsonArray = buildJsonArray {
    e.forEach { v ->
        add(when (v) {
            is JsonElement -> v
            is String -> JsonPrimitive(v)
            is Number -> JsonPrimitive(v)
            is Boolean -> JsonPrimitive(v)
            else -> error("valeur inconnue")
        })
    }
}
private fun get(nom: String) = a("get", nom)
private fun n(f: FamilleSport) = a("coalesce", get("n_${f.cle}"), 0)

/**
 * L'anneau d'un groupe de départs : un cercle partagé en huitièmes, une part par famille présente (une au moins, même
 * pour un seul départ sur mille). La clé (« anneau-c3r4v1s0k0 », dans l'ordre course, rando, vélo, ski, kayak) est
 * calculée par le moteur avec [expressionCle] et par [cle] de la même façon : arrondi de 8 × n / total, 1 au moins ;
 * [parts] la ramène à 8 exactement pour dessiner.
 */
object AnneauSport {
    private val LETTRES = listOf("c", "r", "v", "s", "k")
    private val CLE = Regex("^anneau-c(\\d)r(\\d)v(\\d)s(\\d)k(\\d)$")

    fun cle(n: Map<FamilleSport, Int>): String {
        val total = n.values.filter { it > 0 }.sum().coerceAtLeast(1)
        return "anneau-" + FamilleSport.entries.mapIndexed { i, f ->
            val v = n[f] ?: 0
            LETTRES[i] + if (v > 0) floor(8.0 * v / total + 0.5).toInt().coerceIn(1, 8) else 0
        }.joinToString("")
    }

    fun parts(cle: String): List<Pair<FamilleSport, Int>> {
        val m = CLE.matchEntire(cle) ?: return emptyList()
        val p = FamilleSport.entries.mapIndexed { i, f -> f to m.groupValues[i + 1].toInt() }.filter { it.second > 0 }.toMutableList()
        if (p.isEmpty()) return emptyList()
        while (p.sumOf { it.second } > 8) {
            val i = p.indices.filter { p[it].second > 1 }.maxByOrNull { p[it].second } ?: break
            p[i] = p[i].first to p[i].second - 1
        }
        while (p.sumOf { it.second } < 8) {
            val i = p.indices.maxBy { p[it].second }
            p[i] = p[i].first to p[i].second + 1
        }
        return p
    }

    /** La même clé, calculée par le moteur à partir des sommes `n_*` d'un groupe. */
    fun expressionCle(): String = expression().toString()

    internal fun expression(): JsonArray {
        val total = a("max", 1, a("+", *FamilleSport.entries.map { n(it) }.toTypedArray()))
        val morceaux = mutableListOf<Any>("concat", "anneau-")
        FamilleSport.entries.forEachIndexed { i, f ->
            morceaux.add(LETTRES[i])
            morceaux.add(a("to-string", a("case", a(">", n(f), 0), a("min", 8, a("max", 1, a("round", a("/", a("*", 8, n(f)), total)))), 0)))
        }
        return a(*morceaux.toTypedArray())
    }
}

/** Les sources et les calques de la carte Igor Sport, dans l'ordre de dessin. */
object StyleDepartsSport {
    const val SOURCE = "igor-sport"
    const val SOURCE_MOI = "igor-sport-moi"
    const val SOURCE_MOI_TRACES = "igor-sport-moi-traces"
    const val COUCHE_DEPARTS = "departs"
    const val COUCHE_TRACES = "traces"
    private const val FOND = "#07080A"
    private const val BLANC = "#FFFFFF"

    /** Tous les calques, dans l'ordre de [calques] (pour les retirer d'un coup). */
    val IDS = listOf(
        "sport-traces-halo", "sport-traces-lisere", "sport-traces-faites", "sport-traces", "sport-fleches",
        "sport-groupes", "sport-departs", "sport-departs-picto", "sport-noms",
        "sport-moi-traces", "sport-moi-groupes", "sport-moi-groupes-nombre", "sport-moi-departs", "sport-moi-departs-picto",
    )

    fun sources(base: String): List<Pair<String, String>> {
        val vide = buildJsonObject { put("type", "FeatureCollection"); put("features", JsonArray(emptyList())) }
        return listOf(
            SOURCE to buildJsonObject {
                put("type", "vector")
                put("tiles", a("${base}sport/tuiles/{z}/{x}/{y}.pbf"))
                put("minzoom", 4); put("maxzoom", 14)
            }.toString(),
            SOURCE_MOI to buildJsonObject {
                put("type", "geojson"); put("data", vide)
                put("cluster", true); put("clusterMaxZoom", ZOOM_GROUPES.toInt()); put("clusterRadius", 40)
                put("clusterProperties", buildJsonObject { FamilleSport.entries.forEach { f -> put("n_${f.cle}", a("+", get("n_${f.cle}"))) } })
            }.toString(),
            SOURCE_MOI_TRACES to buildJsonObject { put("type", "geojson"); put("data", vide) }.toString(),
        )
    }

    private val ZOOM_GROUPES = FamilleSport.ZOOM_GROUPES_MAX

    private fun couleur(): JsonArray = a("match", get("d"), *FamilleSport.entries.flatMap { listOf(it.cle, it.couleur) }.toTypedArray(), BLANC)
    private fun faite(faites: Set<String>): JsonArray = a("in", get("id"), a("literal", JsonArray(faites.sorted().map { JsonPrimitive(it) })))
    private val groupe = a("has", "point_count")
    private val seul = a("!", a("has", "point_count"))
    private fun famille(f: FamilleSport?): List<JsonArray> = if (f == null) emptyList() else listOf(a("==", get("d"), f.cle))
    private fun tous(vararg e: JsonArray, plus: List<JsonArray> = emptyList()): JsonArray = a("all", *(e.toList() + plus).toTypedArray())

    private fun calque(id: String, type: String, source: String, couche: String?, minzoom: Double?, filtre: JsonArray?,
                       layout: Map<String, JsonElement> = emptyMap(), paint: Map<String, JsonElement> = emptyMap()): String = buildJsonObject {
        put("id", id); put("type", type); put("source", source)
        if (couche != null) put("source-layer", couche)
        if (minzoom != null) put("minzoom", minzoom)
        if (filtre != null) put("filter", filtre)
        if (layout.isNotEmpty()) put("layout", kotlinx.serialization.json.JsonObject(layout))
        if (paint.isNotEmpty()) put("paint", kotlinx.serialization.json.JsonObject(paint))
    }.toString()

    private fun p(v: Any): JsonElement = when (v) {
        is JsonElement -> v
        is String -> JsonPrimitive(v)
        is Number -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        else -> error("valeur inconnue")
    }
    private fun m(vararg e: Pair<String, Any>): Map<String, JsonElement> = e.associate { it.first to p(it.second) }

    /**
     * Les calques, dans l'ordre : halo, liseré, tracés faits (pleins, or), tracés à faire (tirets de la couleur),
     * flèches de sens (pas sur une boucle), groupes (anneau et nombre), départs (pastille, anneau or s'ils sont faits),
     * pictogrammes, noms (zoom 14) ; puis mes séances (toujours en or). [filtre] : une seule famille ; les groupes qui
     * n'en ont aucune disparaissent.
     */
    fun calques(filtre: FamilleSport?, faites: Set<String>): List<String> {
        val f = famille(filtre)
        val tz = FamilleSport.ZOOM_TRACES
        val traces = tous(plus = f)
        val groupes = if (filtre == null) groupe else a("all", groupe, a(">", n(filtre), 0))
        val emissif = "line-emissive-strength" to 1
        return listOf(
            calque("sport-traces-halo", "line", SOURCE, COUCHE_TRACES, tz, traces,
                m("line-cap" to "round", "line-join" to "round"), m("line-color" to FOND, "line-opacity" to 0.35, "line-width" to 9, "line-blur" to 3)),
            calque("sport-traces-lisere", "line", SOURCE, COUCHE_TRACES, tz, traces,
                m("line-cap" to "round", "line-join" to "round"), m("line-color" to FOND, "line-opacity" to 0.8, "line-width" to 5.5)),
            calque("sport-traces-faites", "line", SOURCE, COUCHE_TRACES, tz, tous(faite(faites), plus = f),
                m("line-cap" to "round", "line-join" to "round"), m("line-color" to FamilleSport.OR, "line-width" to 3.2, emissif)),
            calque("sport-traces", "line", SOURCE, COUCHE_TRACES, tz, tous(a("!", faite(faites)), plus = f),
                m("line-join" to "round"), m("line-color" to couleur(), "line-width" to 3, "line-dasharray" to a(2, 1.6), emissif)),
            calque("sport-fleches", "symbol", SOURCE, COUCHE_TRACES, tz, tous(a("==", get("boucle"), 0), plus = f),
                m("symbol-placement" to "line", "symbol-spacing" to 120, "text-field" to "›", "text-size" to 18,
                    "text-keep-upright" to false, "text-allow-overlap" to true, "text-ignore-placement" to true),
                m("text-color" to couleur(), "text-halo-color" to FOND, "text-halo-width" to 1, "text-emissive-strength" to 1)),
            calque("sport-groupes", "symbol", SOURCE, COUCHE_DEPARTS, null, groupes,
                m("icon-image" to AnneauSport.expression(), "icon-allow-overlap" to true,
                    "text-field" to a("to-string", a("coalesce", get("point_count_abbreviated"), get("point_count"))),
                    "text-size" to 13, "text-allow-overlap" to true),
                m("text-color" to BLANC, "icon-emissive-strength" to 1, "text-emissive-strength" to 1)),
            calque("sport-departs", "circle", SOURCE, COUCHE_DEPARTS, null, tous(seul, plus = f),
                paint = m("circle-color" to couleur(), "circle-radius" to 9,
                    "circle-stroke-color" to a("case", faite(faites), FamilleSport.OR, FOND),
                    "circle-stroke-width" to a("case", faite(faites), 3, 1.5), "circle-emissive-strength" to 1)),
            calque("sport-departs-picto", "symbol", SOURCE, COUCHE_DEPARTS, null, tous(seul, plus = f),
                m("icon-image" to a("concat", "sport-", get("d")), "icon-size" to 0.55, "icon-allow-overlap" to true),
                m("icon-emissive-strength" to 1)),
            calque("sport-noms", "symbol", SOURCE, COUCHE_DEPARTS, FamilleSport.ZOOM_NOMS, tous(seul, plus = f),
                m("text-field" to get("nom"), "text-size" to 11.5, "text-anchor" to "top", "text-offset" to a(0, 1.1), "text-optional" to true),
                m("text-color" to PaletteExplorer.TEXTE, "text-halo-color" to PaletteExplorer.FOND, "text-halo-width" to 1.2, "text-emissive-strength" to 1)),
            calque("sport-moi-traces", "line", SOURCE_MOI_TRACES, null, tz, tous(plus = f),
                m("line-cap" to "round", "line-join" to "round"), m("line-color" to FamilleSport.OR, "line-width" to 2.4, "line-opacity" to 0.9, emissif)),
            calque("sport-moi-groupes", "circle", SOURCE_MOI, null, null, if (filtre == null) groupe else a("all", groupe, a(">", n(filtre), 0)),
                paint = m("circle-color" to FamilleSport.OR, "circle-radius" to 11, "circle-stroke-color" to FOND, "circle-stroke-width" to 1.5,
                    "circle-translate" to a(16, -16), "circle-emissive-strength" to 1)),
            calque("sport-moi-groupes-nombre", "symbol", SOURCE_MOI, null, null, if (filtre == null) groupe else a("all", groupe, a(">", n(filtre), 0)),
                m("text-field" to a("concat", "★", a("to-string", get("point_count"))), "text-size" to 11, "text-allow-overlap" to true),
                m("text-color" to FOND, "text-translate" to a(16, -16), "text-emissive-strength" to 1)),
            calque("sport-moi-departs", "circle", SOURCE_MOI, null, null, tous(seul, plus = f),
                paint = m("circle-color" to couleur(), "circle-radius" to 8, "circle-stroke-color" to FamilleSport.OR,
                    "circle-stroke-width" to 3, "circle-emissive-strength" to 1)),
            calque("sport-moi-departs-picto", "symbol", SOURCE_MOI, null, null, tous(seul, plus = f),
                m("icon-image" to a("concat", "sport-", get("d")), "icon-size" to 0.5, "icon-allow-overlap" to true),
                m("icon-emissive-strength" to 1)),
        )
    }
}
