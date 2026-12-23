package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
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
    COURSE("course", "Course · Trail", "#FF6B2C", "course-pied"),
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
        /** Les tracés sont dans les tuiles dès ce zoom (igor-geo) ; il n'en est montré qu'un, celui du départ choisi. */
        const val ZOOM_TRACES = 11.0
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
    /** Ce qui est choisi : son tracé et son épingle ([TracesSport.geojson]). */
    const val SOURCE_CHOISI = "igor-sport-choisi"
    /** Le domaine de la station choisie et les épingles des stations ([StationsSki], croquis 188). */
    const val SOURCE_DOMAINE = "igor-sport-domaine"
    const val SOURCE_STATIONS = "igor-sport-stations"
    const val CALQUE_STATIONS = "sport-stations"
    /** Le départ de chaque piste du domaine ([DepartsPistes], croquis 189). */
    const val SOURCE_DEPARTS_PISTES = "igor-sport-pistes-departs"
    const val CALQUE_DEPARTS_PISTES = "sport-pistes-departs"
    const val COUCHE_DEPARTS = "departs"
    const val COUCHE_TRACES = "traces"
        private const val BLANC = "#FFFFFF"

    /** L'épingle choisie, au-dessus de tout : la seule dont la taille change (le rebond au toucher). */
    const val CALQUE_CHOISI = "sport-choisi"

    /** Tous les calques, dans l'ordre de [calques] (pour les retirer d'un coup en quittant le Sport). */
    val IDS = listOf(
        "sport-domaine-remontees", "sport-domaine-gris", "sport-domaine-lisere", "sport-domaine-plein", "sport-domaine-tirets", "sport-domaine-points", "sport-domaine-noms",
        "sport-traces-faites", "sport-traces-lisere", "sport-traces", "sport-traces-tirets", "sport-traces-points",
        "sport-choisi-lueur", "sport-choisi-or", "sport-choisi-lisere", "sport-choisi-fond", "sport-choisi-trace", "sport-choisi-tirets", "sport-choisi-points", "sport-choisi-point",
        "sport-groupes-fond", "sport-groupes", "sport-departs", "sport-noms",
        "sport-moi-groupes-fond", "sport-moi-groupes", "sport-moi-departs", CALQUE_STATIONS, CALQUE_DEPARTS_PISTES, CALQUE_CHOISI,
    )

    /** Les calques que le doigt peut toucher : la zone est toute l'image de l'épingle (tête, tige et point). */
    val TOUCHABLES = listOf("sport-groupes", "sport-departs", "sport-moi-groupes", "sport-moi-departs", CALQUE_STATIONS, CALQUE_DEPARTS_PISTES, CALQUE_CHOISI)

    // La géométrie des épingles (croquis 164, planche A), en dp, partagée entre les calques et le dessin des images.
    /** La marge sous le point posé au sol (l'ombre) : l'image ancrée en bas est redescendue d'autant. */
    const val MARGE_SOL_DP = 5.0
    /** La hauteur du centre de la tête au-dessus du sol : d'un départ, d'un groupe. */
    const val TETE_DEPART_DP = 40.0
    const val TETE_GROUPE_DP = 35.0
    /** Le sol d'une épingle de station, depuis le bord gauche de son image. */
    const val SOL_STATION_DP = 20.0
    private const val TAILLE_NOMBRE = 14.0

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

    /** L'épingle choisie, grande (40 dp, croquis 178, planche B) : « sport-epingle-course-1-g ». */
    fun nomEpingleChoisie(cle: String, fait: Boolean): String = nomEpingle(cle, fait) + "-g"

    /** La famille et l'état d'une image d'épingle choisie ; null pour un autre nom. */
    fun epingleChoisieDe(nom: String): Pair<FamilleSport, Boolean>? = if (nom.endsWith("-g")) epingleDe(nom.removeSuffix("-g")) else null

    /** L'image de secours d'un groupe (anneau gris) : dessous, le temps que le moteur demande et reçoive l'anneau partagé. */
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

    /** Les images dessinées dès le chargement du style : les épingles, le secours des groupes, et les anneaux d'un seul sport (ceux d'un filtre). */
    val IMAGES_PRETES: List<String> = FamilleSport.entries.flatMap { f ->
        listOf(false, true).flatMap { listOf(nomEpingle(f.cle, it), nomEpingleChoisie(f.cle, it), nomGroupe(AnneauSport.cle(mapOf(f to 1)), it)) } + nomEpingleNeutre(f.cle)
    } + NOM_GROUPE_NEUTRE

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
            SOURCE_CHOISI to buildJsonObject { put("type", "geojson"); put("data", vide) }.toString(),
            SOURCE_DOMAINE to buildJsonObject { put("type", "geojson"); put("data", vide) }.toString(),
            SOURCE_STATIONS to buildJsonObject { put("type", "geojson"); put("data", vide) }.toString(),
            SOURCE_DEPARTS_PISTES to buildJsonObject { put("type", "geojson"); put("data", vide) }.toString(),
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
        if (layout.isNotEmpty()) put("layout", JsonObject(layout))
        if (paint.isNotEmpty()) put("paint", JsonObject(paint))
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

    /**
     * L'épingle d'un groupe : son anneau par famille et, dans la tête, le nombre de ce qui est montré. Une discipline
     * choisie : l'anneau de sa seule couleur et le nombre de ses départs (croquis 178, planche A).
     */
    private fun epingleGroupe(fait: Boolean, filtre: FamilleSport?, vu: String): Map<String, JsonElement> = epingle(
        if (filtre == null) a("concat", nomGroupe("", fait), AnneauSport.expression()) else nomGroupe(AnneauSport.cle(mapOf(filtre to 1)), fait),
        "text-field" to if (filtre == null) a("to-string", a("coalesce", get("point_count_abbreviated"), get("point_count"))) else nombre(filtre),
        "text-size" to TAILLE_NOMBRE, "text-anchor" to "center", "text-offset" to a(0, -TETE_GROUPE_DP / TAILLE_NOMBRE),
        "text-allow-overlap" to true, "visibility" to vu,
    )

    /** Le nombre de départs de [f] dans un groupe ; dès mille, abrégé comme le fait le moteur (« 1.2k »). */
    private fun nombre(f: FamilleSport) = a("case", a("<", n(f), 1000), a("to-string", n(f)), a("concat", a("to-string", a("/", a("round", a("/", n(f), 100)), 10)), "k"))

    /** Un trait aux bouts ronds, montré ou non. */
    private fun rond(vu: String) = m("line-cap" to "round", "line-join" to "round", "visibility" to vu)

    /**
     * Les calques, dans l'ordre : le tracé du départ choisi tel que les tuiles l'ont (le temps que sa fiche arrive), LE
     * tracé choisi, exact, les groupes (le secours
     * dessous, l'anneau et le nombre), les départs, les noms (zoom 14), mes groupes et mes départs, l'épingle choisie.
     *
     * Les noms, l'ordre et les propriétés ne changent jamais, quoi qu'on montre : seules les valeurs changent
     * ([changements]), et la carte les pose en place, sans rien retirer (croquis 178 : « les départs viennent et vont »).
     *
     * [filtre] : une discipline choisie. Ses départs gardent leur couleur, ceux des autres sont neutres ; un groupe ne
     * compte plus qu'elle, et disparaît, nombre compris, quand il n'en a pas. [choisi] : un départ (ou une piste, une
     * séance) est choisi ; lui seul reste, avec son épingle ; les autres et les noms sont cachés (demande du 23 décembre).
     * [ski] : les stations sont là (croquis 188) ; aucun départ, seulement leurs épingles, ou le domaine de l'une d'elles.
     */
    fun calques(filtre: FamilleSport?, faites: Set<String>, choisi: ChoisiSport? = null, ski: Boolean = false): List<String> {
        val f = famille(filtre)
        val tz = FamilleSport.ZOOM_TRACES
        val groupes = if (filtre == null) groupe else a("all", groupe, a(">", n(filtre), 0))
        val vu = if (choisi == null && !ski) "visible" else "none"
        // Aucun tracé sur la carte tant que rien n'est choisi (demande du 23 décembre). Choisi, le sien est montré dès le toucher
        // par les tuiles, puis par sa fiche, exact.
        val st = choisi?.style ?: SANS_STYLE
        val vuApercu = if (choisi?.style != null && choisi.trace == null) "visible" else "none"
        val lui = a("==", get("id"), choisi?.id.orEmpty())
        // Fait : cerné d'or ; de la discipline choisie (ou sans discipline choisie) : à sa couleur ; d'une autre : neutre.
        val etat = if (filtre == null) a("case", faite(faites), "-1", "-0")
        else a("case", faite(faites), "-1", a("==", get("d"), filtre.cle), "-0", "-n")
        val emissif = "line-emissive-strength" to 1
        // Une épingle derrière une crête reste entière (le relief en 3D ne la cache pas).
        val devant = arrayOf<Pair<String, Any>>("icon-emissive-strength" to 1, "icon-occlusion-opacity" to 1)
        val teteGroupe = m("text-color" to BLANC, "text-emissive-strength" to 1, "text-occlusion-opacity" to 1, *devant)
        fun motif(x: MotifTrace) = a("==", get("motif"), x.cle)
        val ligne = a("==", a("geometry-type"), "LineString")
        val toujours = rond("visible")
        fun domaine(id: String, motif: String, layout: Map<String, JsonElement>, vararg trait: Pair<String, Any>) =
            calque("sport-domaine-$id", "line", SOURCE_DOMAINE, null, null, a("all", ligne, a("==", get("motif"), motif)), layout, m("line-color" to get("couleur"), "line-width" to get("largeur"), emissif, *trait))
        return listOf(
            domaine("remontees", "remontee", toujours, "line-dasharray" to a(1.25, 3.1)),
            domaine("gris", "gris", toujours),
            calque("sport-domaine-lisere", "line", SOURCE_DOMAINE, null, null, a("all", ligne, a(">", get("lisereDp"), 0)), toujours,
                m("line-color" to get("lisere"), "line-width" to a("+", get("largeur"), get("lisereDp")), emissif)),
            domaine("plein", MotifTrace.PLEIN.cle, toujours),
            domaine("tirets", MotifTrace.TIRETS.cle, m("line-join" to "round"), "line-dasharray" to TIRETS),
            domaine("points", MotifTrace.POINTS.cle, toujours, "line-dasharray" to a(0.2, 1.4)),
            // Les noms : dès que l'on trie par couleur, sinon de près. Celui qui en gênerait un autre attend.
            calque("sport-domaine-noms", "symbol", SOURCE_DOMAINE, null, null,
                a("all", a("==", a("geometry-type"), "Point"), a("any", a("==", get("toujours"), 1), a(">=", a("zoom"), Pistes.ZOOM_NOMS))),
                m("text-field" to get("nom"), "text-size" to 11.5, "text-variable-anchor" to a("left", "right", "top", "bottom"), "text-radial-offset" to 0.7, "text-justify" to "auto"),
                m("text-color" to PaletteExplorer.TEXTE, "text-halo-color" to PaletteExplorer.FOND, "text-halo-width" to 1.5, "text-emissive-strength" to 1)),
            calque("sport-traces-faites", "line", SOURCE, COUCHE_TRACES, tz, lui, rond(if (choisi?.fait == true) vuApercu else "none"), m("line-color" to FamilleSport.OR, "line-width" to TracesSport.LARGEUR + 5.5, emissif)),
            calque("sport-traces-lisere", "line", SOURCE, COUCHE_TRACES, tz, lui, rond(vuApercu), m("line-color" to st.lisere, "line-width" to st.largeur + st.lisereDp, emissif)),
            calque("sport-traces", "line", SOURCE, COUCHE_TRACES, tz, lui, rond(if (st.motif == MotifTrace.PLEIN || st.fond != null) vuApercu else "none"), m("line-color" to (st.fond ?: st.couleur), "line-width" to st.largeur, emissif)),
            calque("sport-traces-tirets", "line", SOURCE, COUCHE_TRACES, tz, lui, m("line-join" to "round", "visibility" to if (st.motif == MotifTrace.TIRETS) vuApercu else "none"),
                m("line-color" to st.couleur, "line-width" to st.largeur, "line-dasharray" to TIRETS, emissif)),
            calque("sport-traces-points", "line", SOURCE, COUCHE_TRACES, tz, lui, rond(if (st.motif == MotifTrace.POINTS) vuApercu else "none"),
                m("line-color" to st.couleur, "line-width" to st.largeur, "line-dasharray" to a(0.2, 1.4), emissif)),
            // Le tracé choisi, seul (planche B) : la fonction « trace » du croquis, trait par trait.
            calque("sport-choisi-lueur", "line", SOURCE_CHOISI, null, null, a("all", ligne, a("==", get("lueur"), 1)), toujours,
                m("line-color" to get("couleur"), "line-width" to a("+", get("largeur"), 12), "line-opacity" to 0.28, "line-blur" to 8, emissif)),
            calque("sport-choisi-or", "line", SOURCE_CHOISI, null, null, a("all", ligne, a("==", get("fait"), 1)), toujours,
                m("line-color" to FamilleSport.OR, "line-width" to a("+", get("largeur"), 5.5), emissif)),
            calque("sport-choisi-lisere", "line", SOURCE_CHOISI, null, null, ligne, toujours,
                m("line-color" to get("lisere"), "line-width" to a("+", get("largeur"), get("lisereDp")), emissif)),
            calque("sport-choisi-fond", "line", SOURCE_CHOISI, null, null, a("all", ligne, a("has", "fond")), toujours, m("line-color" to a("coalesce", get("fond"), BLANC), "line-width" to get("largeur"), emissif)),
            calque("sport-choisi-trace", "line", SOURCE_CHOISI, null, null, a("all", ligne, motif(MotifTrace.PLEIN)), toujours, m("line-color" to get("couleur"), "line-width" to get("largeur"), emissif)),
            calque("sport-choisi-tirets", "line", SOURCE_CHOISI, null, null, a("all", ligne, motif(MotifTrace.TIRETS)), m("line-join" to "round"),
                m("line-color" to get("couleur"), "line-width" to get("largeur"), "line-dasharray" to TIRETS, emissif)),
            calque("sport-choisi-points", "line", SOURCE_CHOISI, null, null, a("all", ligne, motif(MotifTrace.POINTS)), toujours,
                m("line-color" to get("couleur"), "line-width" to get("largeur"), "line-dasharray" to a(0.2, 1.4), emissif)),
            calque("sport-choisi-point", "circle", SOURCE_CHOISI, null, null, a("==", a("geometry-type"), "Point"), paint = m("circle-radius" to 5, "circle-color" to BLANC, "circle-emissive-strength" to 1)),
            calque("sport-groupes-fond", "symbol", SOURCE, COUCHE_DEPARTS, null, groupes, epingle(NOM_GROUPE_NEUTRE, "visibility" to vu), m(*devant)),
            calque("sport-groupes", "symbol", SOURCE, COUCHE_DEPARTS, null, groupes, epingleGroupe(false, filtre, vu), teteGroupe),
            calque("sport-departs", "symbol", SOURCE, COUCHE_DEPARTS, null, tous(seul), epingle(a("concat", PREFIXE_EPINGLE, get("d"), etat), "visibility" to vu), m(*devant)),
            calque("sport-noms", "symbol", SOURCE, COUCHE_DEPARTS, FamilleSport.ZOOM_NOMS, tous(seul, plus = f),
                m("text-field" to get("nom"), "text-size" to 11.5, "text-anchor" to "top", "text-offset" to a(0, 0.7), "text-optional" to true, "visibility" to vu),
                m("text-color" to PaletteExplorer.TEXTE, "text-halo-color" to PaletteExplorer.FOND, "text-halo-width" to 1.2, "text-emissive-strength" to 1)),
            calque("sport-moi-groupes-fond", "symbol", SOURCE_MOI, null, null, groupes, epingle(NOM_GROUPE_NEUTRE, "visibility" to vu), m(*devant)),
            calque("sport-moi-groupes", "symbol", SOURCE_MOI, null, null, groupes, epingleGroupe(true, filtre, vu), teteGroupe),
            calque("sport-moi-departs", "symbol", SOURCE_MOI, null, null, tous(seul, plus = f),
                epingle(a("concat", PREFIXE_EPINGLE, get("d"), "-1"), "visibility" to vu), m(*devant)),
            // Les stations : l'épingle et son nom en une image, l'épingle au sol à gauche ; la plus grande passe devant.
            calque(CALQUE_STATIONS, "symbol", SOURCE_STATIONS, null, null, null,
                m("icon-image" to get("image"), "icon-anchor" to "bottom-left", "icon-offset" to a(-SOL_STATION_DP, MARGE_SOL_DP), "icon-padding" to 4,
                    "symbol-sort-key" to get("rang"), "visibility" to if (ski) "visible" else "none"), m(*devant)),
            // Les départs des pistes : deux qui se gênent, le plus grand groupe reste (l'autre vient en se rapprochant) ; le nom, s'il a la place.
            calque(CALQUE_DEPARTS_PISTES, "symbol", SOURCE_DEPARTS_PISTES, null, null, null,
                m("icon-image" to get("image"), "symbol-sort-key" to get("rang"), "icon-padding" to 0, "text-field" to get("nom"), "text-size" to 11.5,
                    "text-anchor" to "left", "text-offset" to a(1.55, 0), "text-optional" to true),
                m("text-color" to PaletteExplorer.TEXTE, "text-halo-color" to PaletteExplorer.FOND, "text-halo-width" to 1.5, "text-emissive-strength" to 1, *devant)),
            // La piste d'un domaine n'a que son point blanc, en haut (croquis 188, écran 4).
            calque(CALQUE_CHOISI, "symbol", SOURCE_CHOISI, null, null, a("==", a("geometry-type"), "Point"),
                epingle(get("image"), "visibility" to if (ski) "none" else "visible"), m(*devant)),
        )
    }

    /** Les tirets de la planche C (« 9 6 » pour un trait de 6), en largeurs de trait. */
    private val TIRETS = a(1.5, 1)
    private val SANS_STYLE = TraceChoisi(emptyList(), "#FFFFFF")

    /**
     * Ce qui change d'un état des calques à l'autre ([calques]), propriété par propriété : de quoi mettre la carte à jour
     * EN PLACE. Les calques gardent leurs noms et leurs propriétés, donc rien n'est jamais à ajouter ni à retirer.
     */
    fun changements(avant: List<String>, apres: List<String>): List<ChangementCalque> {
        fun lu(l: List<String>) = l.associate { c -> (Json.parseToJsonElement(c) as JsonObject).let { (it.getValue("id") as JsonPrimitive).content to it } }
        fun plat(o: JsonObject?): Map<String, JsonElement> = buildMap {
            o?.get("filter")?.let { put("filter", it) }
            for (k in listOf("layout", "paint")) (o?.get(k) as? JsonObject)?.let(::putAll)
        }
        val a = lu(avant)
        return lu(apres).flatMap { (id, o) ->
            val p = plat(a[id])
            plat(o).filter { (k, v) -> p[k] != v }.map { (k, v) -> ChangementCalque(id, k, v.toString()) }
        }
    }
}

/** Une propriété d'un calque de la carte Sport à poser en place : [valeur] en JSON (« filter » compris). */
data class ChangementCalque(val calque: String, val propriete: String, val valeur: String)
