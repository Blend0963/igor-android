package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** La forme d'une pastille de ligne (croquis 159 B) : ronde pour le métro, carrée pour le RER et le Transilien, rectangle sinon. */
enum class FormePastille { ROND, CARRE, RECTANGLE }

/** Une ligne de l'arrêt : son numéro écrit dans sa couleur. */
data class PastilleLigne(val texte: String, val couleur: String, val encre: String, val forme: FormePastille)

/**
 * Le dessin d'un arrêt (croquis 159, proposition B, choisie le 21 décembre 2026) : la petite [lettre] du mode sur un
 * cartouche sombre (null : le pictogramme du train), puis ses lignes, chacune dans sa couleur ([pastilles]), et
 * « +n » pour celles qui ne tiennent pas ([plus]).
 */
data class PlaqueArret(val lettre: String?, val pastilles: List<PastilleLigne>, val plus: Int)

/**
 * Les arrêts reconnus à leur transport et à leurs lignes, à la manière d'une signalétique de transports, sans le
 * logo ni la police d'aucun exploitant : la lettre du mode (M, RER, T, B ; le train pour une gare), puis les lignes
 * dans leurs couleurs (données publiques d'IDFM et d'OSM). De loin, la première ligne seulement ; de près
 * ([ZOOM_LIGNES] et plus), trois, puis « +n ».
 */
object PlaquesArrets {
    const val FOND_LETTRE = "#2A2F3A"
    const val ENCRE_CLAIRE = "#FFFFFF"
    const val COULEUR_NEUTRE = "#5A7D9A"
    /** Le préfixe des images de la carte (les noms des épingles commencent par « igl| »). */
    const val PREFIXE = "igor-plaque"
    /** À partir de ce zoom, trois lignes et « +n » ; avant, la première seulement. */
    const val ZOOM_LIGNES = 15.0
    const val MAX_LIGNES = 3

    private val HEX = Regex("#[0-9A-Fa-f]{6}")
    private fun couleur(c: String): String = if (HEX.matches(c)) c.uppercase() else COULEUR_NEUTRE

    /** La lettre d'un mode ; null : le pictogramme du train (gares, TER, Transilien, mode inconnu). */
    fun lettre(mode: String): String? = when (mode) { "subway" -> "M"; "rer" -> "RER"; "tram" -> "T"; "bus" -> "B"; else -> null }

    fun forme(mode: String): FormePastille = when (mode) {
        "subway" -> FormePastille.ROND; "rer", "transilien" -> FormePastille.CARRE; else -> FormePastille.RECTANGLE
    }

    /** La pastille d'une ligne, ou null sans numéro. Un numéro de plus de 4 caractères est coupé. */
    fun pastille(l: LigneDeStation): PastilleLigne? {
        val t = l.ref.trim().take(4)
        if (t.isEmpty()) return null
        val c = couleur(l.couleur)
        return PastilleLigne(t, c, Gares.encre(c), forme(l.mode))
    }

    /** La plaque d'une station à ce zoom : ses lignes dans l'ordre d'igor-geo (métro, RER, Transilien, trains, trams). */
    fun de(s: Station, zoom: Double): PlaqueArret {
        val toutes = s.lignes.mapNotNull(::pastille).distinctBy { it.texte to it.forme }
        val max = if (zoom >= ZOOM_LIGNES) MAX_LIGNES else 1
        val gardees = toutes.take(max)
        return PlaqueArret(lettre(s.mode), gardees, if (zoom >= ZOOM_LIGNES) toutes.size - gardees.size else 0)
    }

    /** Le nom de l'image de cette plaque pour la carte, le même pour le même dessin. */
    fun nom(p: PlaqueArret): String {
        fun net(t: String) = t.lowercase().map { if (it in 'a'..'z' || it in '0'..'9' || it == '+') it else '_' }.joinToString("")
        val lignes = p.pastilles.joinToString("") { "-" + it.forme.name.first().lowercaseChar() + net(it.texte) + it.couleur.removePrefix("#").lowercase() }
        return "$PREFIXE-${net(p.lettre ?: "train")}$lignes${if (p.plus > 0) "-p${p.plus}" else ""}"
    }

    /** Hauteur d'une plaque en dp ; la largeur suit ce qu'elle porte ([largeurDp]). */
    const val HAUTEUR_DP = 26
    const val PASTILLE_DP = 20
    const val MARGE_DP = 3
    const val ECART_DP = 3

    fun largeurLettreDp(l: String?): Int = if (l == null) 20 else (10 + 7 * l.length).coerceAtLeast(20)
    fun largeurPastilleDp(p: PastilleLigne): Int = when (p.forme) {
        FormePastille.ROND, FormePastille.CARRE -> (PASTILLE_DP + 6 * (p.texte.length - 2).coerceAtLeast(0))
        FormePastille.RECTANGLE -> (8 + 7 * p.texte.length).coerceAtLeast(PASTILLE_DP + 4)
    }
    fun largeurPlusDp(n: Int): Int = if (n <= 0) 0 else 8 + 7 * ("+$n").length

    fun largeurDp(p: PlaqueArret): Int {
        val morceaux = listOf(largeurLettreDp(p.lettre)) + p.pastilles.map(::largeurPastilleDp) + listOfNotNull(largeurPlusDp(p.plus).takeIf { it > 0 })
        return 2 * MARGE_DP + morceaux.sum() + ECART_DP * (morceaux.size - 1)
    }

    // --- les arrêts de Mapbox (« transit_stop_label ») : la lettre de leur mode seule (leurs lignes ne sont pas connues) ---

    private fun modeMapbox(mode: String): String = when (mode) {
        "metro_rail" -> "subway"; "tram", "light_rail" -> "tram"; "bus" -> "bus"; else -> "train"
    }

    private fun seule(mode: String) = PlaqueArret(lettre(modeMapbox(mode)), emptyList(), 0)

    fun nomMapbox(mode: String): String = nom(seule(mode))

    /** Les images des arrêts de Mapbox, posées une fois par style : (nom, dessin). */
    fun mapbox(): List<Pair<String, PlaqueArret>> = listOf("metro_rail", "tram", "bus", "rail").map { nomMapbox(it) to seule(it) }

    /**
     * Les carrés de zoom 11 où igor-geo a ses stations, en un MultiPolygon GeoJSON (pour l'expression « within » de
     * Mapbox) ; null s'il n'y en a pas. Une clé qui n'est pas « 11/x/y » est ignorée.
     */
    fun couverture(cles: Set<String>): String? {
        val carres = cles.sorted().mapNotNull { k ->
            val p = k.split("/").mapNotNull { it.toIntOrNull() }
            if (p.size != 3 || p[0] != 11 || k.count { it == '/' } != 2) null else Carreaux.bornes(p[0], p[1], p[2])
        }
        if (carres.isEmpty()) return null
        return buildJsonObject {
            put("type", "MultiPolygon")
            put("coordinates", buildJsonArray {
                for ((o, s, e, n) in carres) add(buildJsonArray {
                    add(buildJsonArray {
                        for ((x, y) in listOf(o to s, e to s, e to n, o to n, o to s)) add(buildJsonArray { add(x); add(y) })
                    })
                })
            })
        }.toString()
    }

    /** L'icône d'un arrêt de Mapbox selon son mode (le bac garde son épingle). */
    fun imageMapbox(bac: String): JsonArray = buildJsonArray {
        add("match"); add(buildJsonArray { add("get"); add("mode") })
        add(buildJsonArray { add("metro_rail") }); add(nomMapbox("metro_rail"))
        add(buildJsonArray { add("tram"); add("light_rail") }); add(nomMapbox("tram"))
        add(buildJsonArray { add("bus") }); add(nomMapbox("bus"))
        add(buildJsonArray { add("ferry") }); add(bac)
        add(nomMapbox("rail"))
    }
}
