package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.hypot
import kotlin.math.pow

/**
 * Le thème de carte personnalisé (croquis 75), côté application : le même format
 * et la même vérification stricte que `igor_geo/themes.py` (igor-geo) et que
 * `site/themes.ts` (le site). Le thème est gardé par igor-geo, le même partout ;
 * l'application le relit, le vérifie, le contrôle (pour AVERTIR) et l'applique
 * (base Igor : le style de secours vient d'igor-geo ; base Standard : ses
 * propriétés par [configStandard], posées une à une par `setStyleImportConfigProperty`).
 *
 * Un thème ne contient QUE des couleurs (#hex ou rgb()/rgba()), des nombres bornés
 * et deux polices connues (Barlow, Rubik), en deux variantes réglées à la main
 * (« nuit », « jour »). Aucune URL, aucun script, aucune expression : la seule
 * surface d'attaque est la valeur d'une couleur, vérifiée par une liste fermée.
 * Les couches inconnues sont ignorées en le disant ; toute section inconnue est
 * refusée. Logique pure (aucune vue, aucun réseau) : elle se teste seule.
 */
object ThemeCartePerso {
    const val V = 1
    const val NOM_MAX = 60
    val VARIANTES = listOf("nuit", "jour")

    val FOND_COULEURS = setOf(
        "bg", "earth", "water", "water2", "park", "grass", "wood", "field", "sand",
        "urban", "bld", "bld2", "hw", "hwcase", "hwfar", "major", "minor", "path",
        "case", "rail", "city", "cityhalo", "region", "quarter", "wlabel", "glabel",
        "halo", "border",
    )
    val OVERLAY_COULEURS = setOf("trace", "trace_case", "position", "position_halo", "radar", "pin")
    val COULEURS_IGOR = FOND_COULEURS + OVERLAY_COULEURS

    val TAILLES_FOND = mapOf(
        "batiments_opacite" to (0.3..1.0), "batiments_hauteur" to (0.0..3.0),
        "nom_ville" to (8.0..32.0), "nom_quartier" to (6.0..24.0), "nom_eau" to (6.0..24.0),
        "nom_region" to (8.0..40.0), "halo_px" to (0.0..4.0),
    )
    val TAILLES_OVERLAY = mapOf(
        "trace_px" to (2.0..16.0), "position_px" to (6.0..40.0), "radar_px" to (6.0..40.0),
    )
    val TAILLES_IGOR = TAILLES_FOND + TAILLES_OVERLAY

    val FAMILLES = setOf("barlow", "rubik")
    val GRAISSES = setOf(300, 400, 500, 600, 700)
    val POLICES_SLOTS = setOf("noms_villes", "noms_quartiers", "noms_eau", "noms_vert", "noms_region")

    val STANDARD_ENUMS = mapOf(
        "lightPreset" to setOf("dawn", "day", "dusk", "night"),
        "theme" to setOf("default", "faded", "monochrome"),
    )
    val STANDARD_BOOLS = setOf(
        "show3dObjects", "showPlaceLabels", "showRoadLabels",
        "showPointOfInterestLabels", "showTransitLabels", "showPedestrianRoads",
    )
    val STANDARD_COULEURS = setOf(
        "colorMotorways", "colorRoads", "colorTrunks", "colorPlaceLabels",
        "colorRoadLabels", "colorWater", "colorGreenspace", "colorAdminBoundaries",
        "colorBuildingHighlight", "colorBuildingSelect",
    )

    private val COULEUR_RE = Regex("^#(?:[0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")
    private val RGBA_RE = Regex("^rgba?\\(([^()]{1,64})\\)$")

    class ThemeRefuse(message: String) : Exception(message)

    data class Police(val famille: String, val graisse: Int)

    sealed interface Variante
    data class VarianteIgor(
        val couleurs: Map<String, String>,
        val tailles: Map<String, Double>,
        val polices: Map<String, Police>,
    ) : Variante
    data class VarianteStandard(
        val standard: Map<String, Any>,
        val overlayCouleurs: Map<String, String>,
        val overlayTailles: Map<String, Double>,
    ) : Variante

    /** [usage] : facultatif, l'un de [USAGES] (ce que la carte allume avec le thème : Randonnée → sentiers, relief, courbes). */
    data class Theme(val nom: String, val base: String, val variantes: Map<String, Variante>, val usage: String? = null)

    /** Les usages connus (liste fermée, la même qu'igor-geo et le site). */
    val USAGES = setOf("conduite", "ville", "randonnee", "transports")

    // ----- vérification stricte -----
    private fun verifierCouleur(v: JsonElement?, quoi: String): String {
        val s = (v as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            ?: throw ThemeRefuse("$quoi : une couleur doit être un texte court")
        if (s.length > 64) throw ThemeRefuse("$quoi : couleur trop longue")
        val t = s.trim()
        if (COULEUR_RE.matches(t)) return t
        val m = RGBA_RE.find(t)
        if (m != null) {
            val parts = m.groupValues[1].split(",").map { it.trim() }
            if (parts.size == 3 || parts.size == 4) {
                val nums = parts.map { it.toDoubleOrNull() }
                if (nums.all { it != null && it.isFinite() }) {
                    val n = nums.map { it!! }
                    val rgbOk = n.take(3).all { it in 0.0..255.0 }
                    val aOk = n.size == 3 || n[3] in 0.0..1.0
                    if (rgbOk && aOk) return t
                }
            }
        }
        throw ThemeRefuse("$quoi : couleur non reconnue (seuls #hex et rgb()/rgba() sont acceptés)")
    }

    private fun verifierNombre(v: JsonElement?, bornes: ClosedFloatingPointRange<Double>, quoi: String): Double {
        val d = (v as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
            ?: throw ThemeRefuse("$quoi : un nombre est attendu")
        if (d !in bornes) throw ThemeRefuse("$quoi : hors bornes (${bornes.start} à ${bornes.endInclusive})")
        return (d * 1e4).toLong() / 1e4
    }

    private fun verifierPolice(v: JsonElement?, quoi: String): Police {
        val o = v as? JsonObject ?: throw ThemeRefuse("$quoi : une police s'écrit {famille, graisse}")
        if (o.keys.any { it != "famille" && it != "graisse" }) throw ThemeRefuse("$quoi : police refusée")
        val fam = (o["famille"] as? JsonPrimitive)?.contentOrNull
        if (fam !in FAMILLES) throw ThemeRefuse("$quoi : famille inconnue (barlow ou rubik)")
        val gr = (o["graisse"] as? JsonPrimitive)?.intOrNull ?: 400
        if (gr !in GRAISSES) throw ThemeRefuse("$quoi : graisse hors de la liste (300 à 700)")
        return Police(fam!!, gr)
    }

    private fun texteUneLigne(v: JsonElement?, most: Int, quoi: String): String {
        val s = (v as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            ?: throw ThemeRefuse("$quoi : un texte est attendu")
        val t = s.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
        val invisible = t.any { it.code < 0x20 || (it.code in 0x7f..0x9f) || it.code == 0x2028 || it.code == 0x2029 }
        if (t.isEmpty() || t.length > most || invisible) throw ThemeRefuse("$quoi : texte refusé")
        return t
    }

    private fun couleurs(brut: JsonElement?, permis: Set<String>, quoi: String, notices: MutableList<String>): Map<String, String> {
        val o = (brut as? JsonObject) ?: if (brut == null) JsonObject(emptyMap()) else throw ThemeRefuse("$quoi : les couleurs forment un objet")
        val out = LinkedHashMap<String, String>()
        for ((k, v) in o) {
            if (k !in permis) { notices.add("couche de couleur inconnue ignorée : $quoi.$k"); continue }
            out[k] = verifierCouleur(v, "$quoi.$k")
        }
        return out
    }

    private fun tailles(brut: JsonElement?, permis: Map<String, ClosedFloatingPointRange<Double>>, quoi: String, notices: MutableList<String>): Map<String, Double> {
        val o = (brut as? JsonObject) ?: if (brut == null) JsonObject(emptyMap()) else throw ThemeRefuse("$quoi : les tailles forment un objet")
        val out = LinkedHashMap<String, Double>()
        for ((k, v) in o) {
            val b = permis[k]
            if (b == null) { notices.add("taille inconnue ignorée : $quoi.$k"); continue }
            out[k] = verifierNombre(v, b, "$quoi.$k")
        }
        return out
    }

    private fun polices(brut: JsonElement?, quoi: String, notices: MutableList<String>): Map<String, Police> {
        val o = (brut as? JsonObject) ?: if (brut == null) JsonObject(emptyMap()) else throw ThemeRefuse("$quoi : les polices forment un objet")
        val out = LinkedHashMap<String, Police>()
        for ((k, v) in o) {
            if (k !in POLICES_SLOTS) { notices.add("police inconnue ignorée : $quoi.$k"); continue }
            out[k] = verifierPolice(v, "$quoi.$k")
        }
        return out
    }

    private fun standard(brut: JsonElement?, quoi: String, notices: MutableList<String>): Map<String, Any> {
        val o = (brut as? JsonObject) ?: if (brut == null) JsonObject(emptyMap()) else throw ThemeRefuse("$quoi : les propriétés de Standard forment un objet")
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in o) {
            when {
                k in STANDARD_ENUMS -> {
                    val s = (v as? JsonPrimitive)?.contentOrNull
                    if (s == null || s !in STANDARD_ENUMS.getValue(k)) throw ThemeRefuse("$quoi.$k : valeur hors de la liste")
                    out[k] = s
                }
                k in STANDARD_BOOLS -> {
                    val b = (v as? JsonPrimitive)?.booleanOrNull ?: throw ThemeRefuse("$quoi.$k : vrai ou faux")
                    out[k] = b
                }
                k in STANDARD_COULEURS -> out[k] = verifierCouleur(v, "$quoi.$k")
                else -> notices.add("propriété Standard inconnue ignorée : $quoi.$k")
            }
        }
        return out
    }

    private fun sansAutresCles(brut: JsonElement?, permis: Set<String>, quoi: String): JsonObject {
        val o = brut as? JsonObject ?: throw ThemeRefuse("$quoi : un objet est attendu")
        val inconnues = o.keys - permis
        if (inconnues.isNotEmpty()) throw ThemeRefuse("$quoi : clé inconnue (${inconnues.sorted().joinToString(", ")})")
        return o
    }

    private fun varianteIgor(brut: JsonElement?, quoi: String, notices: MutableList<String>): VarianteIgor {
        val o = sansAutresCles(brut, setOf("couleurs", "tailles", "polices"), quoi)
        return VarianteIgor(
            couleurs(o["couleurs"], COULEURS_IGOR, "$quoi.couleurs", notices),
            tailles(o["tailles"], TAILLES_IGOR, "$quoi.tailles", notices),
            polices(o["polices"], "$quoi.polices", notices),
        )
    }

    private fun varianteStandard(brut: JsonElement?, quoi: String, notices: MutableList<String>): VarianteStandard {
        val o = sansAutresCles(brut, setOf("standard", "igor"), quoi)
        val igor = sansAutresCles(o["igor"] ?: JsonObject(emptyMap()), setOf("couleurs", "tailles"), "$quoi.igor")
        return VarianteStandard(
            standard(o["standard"], "$quoi.standard", notices),
            couleurs(igor["couleurs"], OVERLAY_COULEURS, "$quoi.igor.couleurs", notices),
            tailles(igor["tailles"], TAILLES_OVERLAY, "$quoi.igor.tailles", notices),
        )
    }

    /** Le thème vérifié (nettoyé) et la liste des couches ignorées ; ThemeRefuse sinon. */
    fun verifier(brut: JsonElement): Pair<Theme, List<String>> {
        val notices = mutableListOf<String>()
        val o = sansAutresCles(brut, setOf("v", "nom", "base", "variantes", "usage"), "thème")
        if ((o["v"] as? JsonPrimitive)?.intOrNull != V) throw ThemeRefuse("thème refusé : version du format inconnue")
        val base = (o["base"] as? JsonPrimitive)?.contentOrNull
        if (base != "igor" && base != "standard") throw ThemeRefuse("thème refusé : base inconnue (igor ou standard)")
        val nom = texteUneLigne(o["nom"], NOM_MAX, "nom")
        val variantes = o["variantes"] as? JsonObject
        if (variantes == null || variantes.keys.sorted() != listOf("jour", "nuit")) {
            throw ThemeRefuse("thème refusé : il faut exactement deux variantes (nuit, jour)")
        }
        val out = VARIANTES.associateWith { nomV ->
            if (base == "igor") varianteIgor(variantes[nomV], "variantes.$nomV", notices)
            else varianteStandard(variantes[nomV], "variantes.$nomV", notices)
        }
        val usage = if ("usage" in o) {
            (o["usage"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it in USAGES }
                ?: throw ThemeRefuse("thème refusé : usage inconnu (conduite, ville, randonnee ou transports)")
        } else null
        return Theme(nom, base, out, usage) to notices
    }

    // ----- application d'une base Standard (setStyleImportConfigProperty) -----
    /** Les propriétés d'une variante Standard, dans l'ordre, pour le moteur de carte.
     *  Les étiquettes de lieux restent masquées (les lieux sont les épingles d'Igor). */
    fun configStandard(theme: Theme, variante: String): List<Pair<String, Any>> {
        val v = theme.variantes[variante] as? VarianteStandard
            ?: throw ThemeRefuse("configStandard ne vaut que pour une base Standard")
        val base = linkedMapOf<String, Any>("showPointOfInterestLabels" to false, "showTransitLabels" to false)
        for ((k, value) in v.standard) base[k] = value
        return base.toList()
    }

    // ----- ce que l'application dessine par-dessus -----
    data class Overlay(val couleurs: Map<String, String>, val tailles: Map<String, Double>)

    fun overlay(theme: Theme, variante: String): Overlay = when (val v = theme.variantes[variante]) {
        is VarianteIgor -> Overlay(
            v.couleurs.filterKeys { it in OVERLAY_COULEURS },
            v.tailles.filterKeys { it in TAILLES_OVERLAY },
        )
        is VarianteStandard -> Overlay(v.overlayCouleurs, v.overlayTailles)
        null -> throw ThemeRefuse("variante inconnue")
    }

    /** Les couleurs du fond d'une base Igor (ce qu'igor-geo traduit en tuiles / carte de secours). */
    fun paletteFond(theme: Theme, variante: String): Map<String, String> {
        val v = theme.variantes[variante] as? VarianteIgor
            ?: throw ThemeRefuse("seul un thème d'Igor a un fond réglable couche par couche")
        return v.couleurs.filterKeys { it in FOND_COULEURS }
    }

    // ----- contrôle de lisibilité (WCAG + OKLab), pour AVERTIR seulement -----
    private fun rgb(c: String): Triple<Double, Double, Double> {
        val m = RGBA_RE.find(c.trim())
        if (m != null) {
            val p = m.groupValues[1].split(",").map { it.trim().toDouble() }
            return Triple(p[0], p[1], p[2])
        }
        var h = c.trim().removePrefix("#")
        if (h.length == 3 || h.length == 4) h = h.take(3).map { "$it$it" }.joinToString("")
        return Triple(h.substring(0, 2).toInt(16).toDouble(), h.substring(2, 4).toInt(16).toDouble(), h.substring(4, 6).toInt(16).toDouble())
    }

    private fun lin(c: Double): Double { val x = c / 255.0; return if (x <= 0.04045) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4) }
    private fun luminance(c: String): Double { val (r, g, b) = rgb(c); return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b) }

    fun contraste(a: String, b: String): Double {
        val la = luminance(a); val lb = luminance(b)
        val hi = maxOf(la, lb); val lo = minOf(la, lb)
        return Math.round((hi + 0.05) / (lo + 0.05) * 1e3) / 1e3
    }

    private fun oklabAb(c: String): Pair<Double, Double> {
        val (R, G, B) = rgb(c)
        val r = lin(R); val g = lin(G); val b = lin(B)
        val l = 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b
        val m = 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b
        val s = 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b
        val l_ = Math.cbrt(l); val m_ = Math.cbrt(m); val s_ = Math.cbrt(s)
        return Pair(
            1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_,
            0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_,
        )
    }

    fun ecartTeinte(a: String, b: String): Double {
        val (a1, b1) = oklabAb(a); val (a2, b2) = oklabAb(b)
        return Math.round(hypot(a1 - a2, b1 - b2) * 1e3) / 1e3
    }

    // Trois niveaux, comme la maquette (croquis 75) : 2 « lisible », 1 « limite »
    // (on avertit), 0 « illisible en roulant » (on avertit fort). On n'agit JAMAIS.
    val MOTS = listOf("illisible en roulant", "limite", "lisible")
    private fun niveauLigne(clarte: Double, teinte: Double): Int =
        if (clarte >= 3.0 || teinte >= 0.15) 2 else if (clarte >= 1.8 || teinte >= 0.08) 1 else 0
    private fun niveauTexte(clarte: Double): Int = if (clarte >= 4.5) 2 else if (clarte >= 3.0) 1 else 0

    data class Controle(val nom: String, val niveau: Int, val clarte: Double? = null, val teinte: Double? = null, val px: Double? = null, val seuil: Double, val parLisere: Boolean = false, val texte: Boolean = false) {
        val ok: Boolean get() = niveau == 2
    }
    data class ControleVariante(val lisible: Boolean, val niveau: Int, val mot: String, val variante: String, val controles: List<Controle>, val limites: List<String>)

    private data class D(val clarte: Double, val teinte: Double, val niveau: Int)
    private fun distingue(avant: String, fond: String): D {
        val c = contraste(avant, fond); val t = ecartTeinte(avant, fond)
        return D(c, t, niveauLigne(c, t))
    }

    /** Juge le tracé, la position, les noms, les radars ; n'agit jamais, avertit (croquis 75, §4). */
    fun controleLisibilite(theme: Theme, variante: String): ControleVariante {
        val c = LinkedHashMap<String, String>()
        val tails = LinkedHashMap<String, Double>()
        when (val v = theme.variantes[variante]) {
            is VarianteIgor -> { c.putAll(v.couleurs); tails.putAll(v.tailles) }
            is VarianteStandard -> {
                c.putAll(v.overlayCouleurs); tails.putAll(v.overlayTailles)
                val std = v.standard
                c.getOrPut("major") { std["colorRoads"] as? String ?: "#808080" }
                c.getOrPut("earth") { std["colorGreenspace"] as? String ?: std["colorWater"] as? String ?: "#404040" }
                c.getOrPut("city") { std["colorPlaceLabels"] as? String ?: "#ffffff" }
                c.getOrPut("halo") { "#000000" }
            }
            null -> throw ThemeRefuse("variante inconnue")
        }
        val route = c["major"] ?: c["minor"] ?: "#808080"
        val sol = c["earth"] ?: c["bg"] ?: "#404040"
        val trace = c["trace"] ?: "#6CC4F5"
        val traceBord = c["trace_case"]
        val controles = mutableListOf<Controle>()

        fun ajoute(nom: String, avant: String, fond: String, seuil: Double) {
            var d = distingue(avant, fond)
            var parLisere = false
            if (nom.startsWith("tracé") && traceBord != null) {
                val d2 = distingue(traceBord, fond)
                if (d2.niveau > d.niveau) { d = d2; parLisere = true }
            }
            controles.add(Controle(nom, d.niveau, d.clarte, d.teinte, seuil = seuil, parLisere = parLisere))
        }
        ajoute("tracé / routes", trace, route, 3.0)
        ajoute("tracé / sol", trace, sol, 3.0)
        ajoute("position / routes", c["position"] ?: "#E0372F", route, 3.0)
        // Les radars sont posés sur le fond : on les juge sur le sol (comme la maquette).
        ajoute("radars", c["radar"] ?: "#E0372F", sol, 3.0)
        val halo = c["halo"] ?: "#000000"
        for ((nomC, cle, cleHalo) in listOf(Triple("noms des lieux", "city", "cityhalo"), Triple("noms de l'eau", "wlabel", "halo"), Triple("noms de la nature", "glabel", "halo"))) {
            val col = c[cle] ?: continue
            val clarte = contraste(col, c[cleHalo] ?: halo)
            controles.add(Controle(nomC, niveauTexte(clarte), clarte, seuil = 4.5, texte = true))
        }
        tails["trace_px"]?.let {
            val n = if (it >= 6.0) 2 else if (it >= 4.0) 1 else 0
            controles.add(Controle("épaisseur du tracé", n, px = it, seuil = 6.0))
        }

        val niveau = controles.minOfOrNull { it.niveau } ?: 2
        val limites = controles.filter { it.niveau < 2 }.map { it.nom }
        return ControleVariante(niveau == 2, niveau, MOTS[niveau], variante, controles, limites)
    }

    data class ControleTheme(val lisible: Boolean, val niveau: Int, val mot: String, val variantes: Map<String, ControleVariante>)
    fun controleTheme(theme: Theme): ControleTheme {
        val par = VARIANTES.associateWith { controleLisibilite(theme, it) }
        val niveau = par.values.minOfOrNull { it.niveau } ?: 2
        return ControleTheme(niveau == 2, niveau, MOTS[niveau], par)
    }
}
