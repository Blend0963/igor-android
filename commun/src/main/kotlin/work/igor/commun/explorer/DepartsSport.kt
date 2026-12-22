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
        "sport-groupes", "sport-departs", "sport-noms",
        "sport-moi-traces", "sport-moi-groupes", "sport-moi-departs",
    )

    /** Les calques que le doigt peut toucher : la zone est toute l'image de l'épingle (tête, tige et point). */
    val TOUCHABLES = listOf("sport-groupes", "sport-departs", "sport-moi-groupes", "sport-moi-departs")

    // La géométrie des épingles (croquis 164, planche A), en dp, partagée entre les calques et le dessin des images.
    /** La marge sous le point posé au sol (l'ombre) : l'image ancrée en bas est redescendue d'autant. */
    const val MARGE_SOL_DP = 5.0
    /** La hauteur du centre de la tête au-dessus du sol : d'un départ, d'un groupe. */
    const val TETE_DEPART_DP = 40.0
    const val TETE_GROUPE_DP = 50.0
    private const val TAILLE_NOMBRE = 16.0

    private const val PREFIXE_EPINGLE = "sport-epingle-"
    private const val PREFIXE_GROUPE = "sport-groupe-"

    /** L'image de l'épingle d'un départ (« sport-epingle-course-1 » : une course faite). */
    fun nomEpingle(cle: String, fait: Boolean): String = "$PREFIXE_EPINGLE$cle-${if (fait) 1 else 0}"

    /**
     * L'image de l'épingle NEUTRE d'un départ (croquis 175, planche G : « orange pour la discipline choisie, neutres
     * pour les autres ») : « sport-epingle-rando-n ». Elle sert aux départs des autres familles quand une discipline est choisie.
     */
    fun nomEpingleNeutre(cle: String): String = "$PREFIXE_EPINGLE$cle-n"

    /** La famille d'une image d'épingle neutre ; null pour un autre nom. */
    fun epingleNeutreDe(nom: String): FamilleSport? = FamilleSport.entries.firstOrNull { nomEpingleNeutre(it.cle) == nom }

    /** L'image d'un groupe NEUTRE : avec une discipline choisie, un groupe qui n'a aucun départ de cette famille (anneau gris). */
    const val NOM_GROUPE_NEUTRE = "sport-groupe-n"

    /** L'image de l'épingle d'un groupe, d'après la clé de son anneau ([AnneauSport.cle]) ; [fait] : le liseré doré. */
    fun nomGroupe(anneau: String, fait: Boolean): String = "$PREFIXE_GROUPE${if (fait) 1 else 0}-$anneau"

    /** La famille et l'état d'une image de départ ; null pour un autre nom. */
    fun epingleDe(nom: String): Pair<FamilleSport, Boolean>? =
        FamilleSport.entries.flatMap { f -> listOf(f to false, f to true) }.firstOrNull { nomEpingle(it.first.cle, it.second) == nom }

    /** Les parts de l'anneau et le liseré d'une image de groupe ; null pour un autre nom. */
    fun groupeDe(nom: String): Pair<List<Pair<FamilleSport, Int>>, Boolean>? {
        for (fait in listOf(false, true)) {
            val prefixe = nomGroupe("", fait)
            if (nom.startsWith(prefixe)) return AnneauSport.parts(nom.removePrefix(prefixe)).takeIf { it.isNotEmpty() }?.let { it to fait }
        }
        return null
    }

    /** Les calques des épingles de départ, dont la taille suit le rebond de l'épingle touchée (planche D). */
    val CALQUES_EPINGLES = listOf("sport-departs", "sport-moi-departs")

    /**
     * L'« icon-size » des épingles de départ : l'épingle [id] à l'[echelle] donnée, les autres à 1 ; sans [id], toutes à 1.
     * (« icon-size » est une propriété de mise en page : un état d'objet n'y entre pas, d'où une expression sur l'id.)
     */
    fun tailleEpingle(id: String?, echelle: Double): String =
        if (id == null) JsonPrimitive(1.0).toString() else a("case", a("==", get("id"), id), echelle, 1.0).toString()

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

    /** Ce qui est commun aux épingles : ancrées au sol, sans se cacher, la plus basse à l'écran (au sud) devant. */
    private fun epingle(image: Any, vararg plus: Pair<String, Any>): Map<String, JsonElement> =
        m("icon-image" to image, "icon-anchor" to "bottom", "icon-offset" to a(0, MARGE_SOL_DP), "icon-allow-overlap" to true,
            "symbol-z-order" to "viewport-y", *plus)

    /** L'épingle d'un groupe : son anneau par famille et, dans la tête, le nombre de départs. */
    private fun epingleGroupe(fait: Boolean, neutreSans: FamilleSport? = null): Map<String, JsonElement> = epingle(
        a("concat", nomGroupe("", fait), AnneauSport.expression()).let { anneau ->
            if (neutreSans == null) anneau else a("case", a(">", n(neutreSans), 0), anneau, NOM_GROUPE_NEUTRE)
        },
        "text-field" to a("to-string", a("coalesce", get("point_count_abbreviated"), get("point_count"))),
        "text-size" to TAILLE_NOMBRE, "text-anchor" to "center", "text-offset" to a(0, -TETE_GROUPE_DP / TAILLE_NOMBRE),
        "text-allow-overlap" to true,
    )

    /**
     * Les calques, dans l'ordre : halo, liseré, tracés faits (pleins, or), tracés à faire (tirets de la couleur),
     * flèches de sens (pas sur une boucle), groupes (épingle, anneau et nombre), départs (épingle de la famille, or s'ils
     * sont faits), noms (zoom 14) ; puis mes séances (toujours faites).
     *
     * [filtre] : une discipline choisie (croquis 175, planche G). Ses départs restent orange ; ceux des AUTRES familles
     * restent visibles, en épingle neutre (on peut les toucher), et un groupe qui n'en a aucun de la famille choisie reste
     * là, en anneau neutre. Les tracés, les flèches et les noms ne sont montrés que pour la famille choisie ; mes séances
     * (départs, groupes, tracés) suivent le filtre comme avant.
     */
    fun calques(filtre: FamilleSport?, faites: Set<String>): List<String> {
        val f = famille(filtre)
        val tz = FamilleSport.ZOOM_TRACES
        val traces = tous(plus = f)
        val mesGroupes = if (filtre == null) groupe else a("all", groupe, a(">", n(filtre), 0))
        // Fait : dorée ; de la discipline choisie (ou sans discipline choisie) : orange ; d'une autre : neutre.
        val etat = if (filtre == null) a("case", faite(faites), "-1", "-0")
        else a("case", faite(faites), "-1", a("==", get("d"), filtre.cle), "-0", "-n")
        val emissif = "line-emissive-strength" to 1
        val blanc = m("text-color" to BLANC, "icon-emissive-strength" to 1, "text-emissive-strength" to 1)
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
            calque("sport-groupes", "symbol", SOURCE, COUCHE_DEPARTS, null, groupe, epingleGroupe(false, filtre), blanc),
            calque("sport-departs", "symbol", SOURCE, COUCHE_DEPARTS, null, tous(seul),
                epingle(a("concat", PREFIXE_EPINGLE, get("d"), etat)),
                m("icon-emissive-strength" to 1)),
            calque("sport-noms", "symbol", SOURCE, COUCHE_DEPARTS, FamilleSport.ZOOM_NOMS, tous(seul, plus = f),
                m("text-field" to get("nom"), "text-size" to 11.5, "text-anchor" to "top", "text-offset" to a(0, 0.7), "text-optional" to true),
                m("text-color" to PaletteExplorer.TEXTE, "text-halo-color" to PaletteExplorer.FOND, "text-halo-width" to 1.2, "text-emissive-strength" to 1)),
            calque("sport-moi-traces", "line", SOURCE_MOI_TRACES, null, tz, tous(plus = f),
                m("line-cap" to "round", "line-join" to "round"), m("line-color" to FamilleSport.OR, "line-width" to 2.4, "line-opacity" to 0.9, emissif)),
            calque("sport-moi-groupes", "symbol", SOURCE_MOI, null, null, mesGroupes, epingleGroupe(true), blanc),
            calque("sport-moi-departs", "symbol", SOURCE_MOI, null, null, tous(seul, plus = f),
                epingle(a("concat", PREFIXE_EPINGLE, get("d"), "-1")), m("icon-emissive-strength" to 1)),
        )
    }
}
