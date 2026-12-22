package work.igor.commun.montre

import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.connect.contrat.Flux
import kotlin.math.cos
import kotlin.math.roundToInt

/** La coloration d'un tracé (croquis 84, écran 6) : par l'effort (zones de pouls), l'allure, la pente, l'altitude, la cadence. */
enum class ModeCouleur(val titre: String) { Effort("Effort"), Allure("Allure"), Pente("Pente"), Altitude("Altitude"), Cadence("Cadence") }

/** Un arrêt du dégradé de « line-gradient » : [fraction] de la ligne dessinée (0 à 1), [couleur] en ARGB. */
data class Arret(val fraction: Double, val couleur: Long)

/** Un point du tracé : [index] dans le flux, et sa [fraction] de la ligne dessinée (comme line-progress). */
data class PointTrace(val index: Int, val lat: Double, val lon: Double, val fraction: Double)

/**
 * Les couleurs du tracé, du froid au chaud, celles du croquis 172 (planche H) : le bleu, la sarcelle, l'ambre, l'orange
 * d'Igor Sport (le dégradé du croquis, bleu, sarcelle à 35 %, ambre à 70 %, orange, relevé en cinq points égaux). Les mêmes sur la carte d'Explorer (Mapbox), le dessin de secours et la légende.
 */
object Coloration {
    const val FROID = 0xFF62B6EA
    const val FRAIS = 0xFF54C3CA
    const val TIEDE = 0xFF8EBB8C
    const val CHAUD = 0xFFE79F45
    const val BRULANT = 0xFFFF6B2C
    val PALETTE = listOf(FROID, FRAIS, TIEDE, CHAUD, BRULANT)
    const val MAX_ARRETS = 256

    /** La pente qui donne le plus froid (descente) et le plus chaud (montée) : ±10 %. */
    const val PENTE_MAX = 0.10
    /** La fenêtre de lissage de la pente, en mètres. */
    const val LISSAGE_M = 50.0

    /** La couleur d'une valeur de 0 (froid) à 1 (chaud), fondue entre les cinq couleurs. */
    fun couleur(v: Double): Long {
        val x = v.coerceIn(0.0, 1.0) * (PALETTE.size - 1)
        val i = x.toInt().coerceAtMost(PALETTE.size - 2)
        return melange(PALETTE[i], PALETTE[i + 1], x - i)
    }

    /** La couleur du tracé à la fraction [f], d'après ses arrêts. */
    fun a(arrets: List<Arret>, f: Double): Long {
        if (arrets.isEmpty()) return FROID
        if (f <= arrets.first().fraction) return arrets.first().couleur
        for (k in 1 until arrets.size) {
            val b = arrets[k]
            if (f <= b.fraction) {
                val a = arrets[k - 1]
                val l = b.fraction - a.fraction
                return melange(a.couleur, b.couleur, if (l > 0) (f - a.fraction) / l else 0.0)
            }
        }
        return arrets.last().couleur
    }

    /** « #RRGGBB ». */
    fun hex(c: Long): String = "#%06X".format(c and 0xFFFFFF)

    /** L'expression « line-gradient » de Mapbox (JSON), interpolée le long de « line-progress ». */
    fun expression(arrets: List<Arret>): String =
        arrets.joinToString(",", "[\"interpolate\",[\"linear\"],[\"line-progress\"],", "]") { "${it.fraction.coerceIn(0.0, 1.0)},\"${hex(it.couleur)}\"" }

    /** La légende d'un mode : cinq couleurs et leurs mots (zones pour l'effort ; des bornes pour les autres). */
    fun legende(mode: ModeCouleur): List<String> = when (mode) {
        ModeCouleur.Effort -> Zones.NOMS
        ModeCouleur.Allure -> listOf("lent", "", "", "", "rapide")
        ModeCouleur.Pente -> listOf("−10 %", "", "plat", "", "+10 %")
        ModeCouleur.Altitude -> listOf("bas", "", "", "", "haut")
        ModeCouleur.Cadence -> listOf("basse", "", "", "", "haute")
    }

    internal fun melange(a: Long, b: Long, t: Double): Long {
        if (t <= 0.0) return a
        if (t >= 1.0) return b
        fun c(x: Long, s: Int) = ((x shr s) and 0xFF).toInt()
        fun m(s: Int) = (c(a, s) + (c(b, s) - c(a, s)) * t).roundToInt().toLong()
        return (0xFFL shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
    }
}

/**
 * Les points du tracé qui ont une position, avec leur fraction de la ligne dessinée. La fraction est celle de
 * « line-progress » de Mapbox, mesurée dans la projection de la carte (Mercator), comme DegradeTrafic.
 */
fun trace(flux: Flux): List<PointTrace> {
    if (flux.lat.size != flux.t.size || flux.lon.size != flux.t.size) return emptyList()
    // Les positions inutilisables (0, 0 d'une montre sans position, NaN, hors du globe) sont écartées : elles étireraient
    // le cadrage et la ligne jusqu'au golfe de Guinée.
    val idx = flux.t.indices.filter { i -> positionValide(flux.lat[i], flux.lon[i]) }
    if (idx.size < 2) return emptyList()
    val cumul = DoubleArray(idx.size)
    for (k in 1 until idx.size) {
        val a = PointGeo(flux.lat[idx[k - 1]]!!, flux.lon[idx[k - 1]]!!)
        val b = PointGeo(flux.lat[idx[k]]!!, flux.lon[idx[k]]!!)
        val m = cos(Math.toRadians((a.lat + b.lat) / 2)).coerceAtLeast(0.01)
        cumul[k] = cumul[k - 1] + Geodesie.distance(a, b) / m
    }
    val total = cumul.last()
    if (total <= 0.0) return emptyList()
    return idx.mapIndexed { k, i -> PointTrace(i, flux.lat[i]!!, flux.lon[i]!!, if (k == idx.size - 1) 1.0 else cumul[k] / total) }
}

/** Une position du flux utilisable sur la carte ([work.igor.commun.explorer.Cadrage.valide]). */
internal fun positionValide(lat: Double?, lon: Double?): Boolean =
    lat != null && lon != null && work.igor.commun.explorer.Cadrage.valide(PointGeo(lat, lon))

/**
 * Les points d'une ligne GeoJSON : une Feature (ce que [ligneGeoJson] écrit et que le téléphone donne à la carte de
 * l'aperçu) ou une LineString seule. Vide pour tout le reste ; les positions inutilisables sont écartées.
 */
fun pointsDeLigne(geojson: String): List<PointGeo> = runCatching {
    val o = kotlinx.serialization.json.Json.parseToJsonElement(geojson) as? kotlinx.serialization.json.JsonObject ?: return emptyList()
    val g = if ((o["type"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "Feature") o["geometry"] as? kotlinx.serialization.json.JsonObject else o
    if ((g?.get("type") as? kotlinx.serialization.json.JsonPrimitive)?.content != "LineString") return emptyList()
    val c = g["coordinates"] as? kotlinx.serialization.json.JsonArray ?: return emptyList()
    c.mapNotNull { p ->
        val a = p as? kotlinx.serialization.json.JsonArray ?: return@mapNotNull null
        val lon = (a.getOrNull(0) as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()
        val lat = (a.getOrNull(1) as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()
        if (positionValide(lat, lon)) PointGeo(lat!!, lon!!) else null
    }
}.getOrDefault(emptyList())

/**
 * Le tracé en GeoJSON (une Feature LineString, coordonnées [lon, lat] à six décimales) pour la source de Mapbox
 * (avec lineMetrics, pour line-gradient). Vide (sans coordonnées) s'il n'y a pas de tracé.
 */
fun ligneGeoJson(points: List<PointTrace>): String =
    points.joinToString(",", "{\"type\":\"Feature\",\"properties\":{},\"geometry\":{\"type\":\"LineString\",\"coordinates\":[", "]}}") {
        "[" + "%.6f".format(java.util.Locale.ROOT, it.lon) + "," + "%.6f".format(java.util.Locale.ROOT, it.lat) + "]"
    }

/** Les distances cumulées (m) aux points qui ont une position ; null ailleurs. */
fun distances(flux: Flux): List<Double?> {
    val out = MutableList<Double?>(flux.t.size) { null }
    if (flux.lat.size != flux.t.size || flux.lon.size != flux.t.size) return out
    var prec: PointGeo? = null
    var d = 0.0
    for (i in flux.t.indices) {
        val la = flux.lat[i] ?: continue
        val lo = flux.lon[i] ?: continue
        if (!positionValide(la, lo)) continue
        val p = PointGeo(la, lo)
        prec?.let { d += Geodesie.distance(it, p) }
        prec = p
        out[i] = d
    }
    return out
}

/**
 * La pente en chaque point (0,05 = 5 %), lissée sur [Coloration.LISSAGE_M] mètres autour du point ; null sans position
 * ni altitude, ou quand le point n'a pas assez de chemin autour de lui (moins de 10 m).
 */
fun pentes(flux: Flux): List<Double?> {
    val d = distances(flux)
    val out = MutableList<Double?>(flux.t.size) { null }
    if (flux.alt.size != flux.t.size) return out
    val ok = flux.t.indices.filter { d[it] != null && flux.alt[it] != null }
    if (ok.size < 2) return out
    val demi = Coloration.LISSAGE_M / 2
    var j = 0
    var k = 0
    for ((n, i) in ok.withIndex()) {
        val di = d[i]!!
        while (d[ok[j]]!! < di - demi) j++
        if (k < n) k = n
        while (k + 1 < ok.size && d[ok[k + 1]]!! <= di + demi) k++
        val a = ok[j]; val b = ok[k]
        val l = d[b]!! - d[a]!!
        out[i] = if (l < 10.0) null else (flux.alt[b]!! - flux.alt[a]!!) / l
    }
    return out
}

/**
 * Les arrêts de « line-gradient » du tracé de [flux] coloré selon [mode] : au plus [Coloration.MAX_ARRETS], fractions
 * strictement croissantes de 0 à 1. Vide si la séance n'a pas de position (salle, piscine) ou pas la mesure du mode :
 * la ligne garde alors sa couleur unie.
 */
fun couleurs(flux: Flux, mode: ModeCouleur, zones: Zones): List<Arret> = arretsDe(flux, valeurs(flux, mode, zones))

/**
 * Les arrêts de « line-gradient » d'après des valeurs de 0 (froid) à 1 (chaud), une par point du flux (null : pas de
 * mesure). Mêmes règles que [couleurs], dont c'est le cœur ; la carte Sport s'en sert pour ses propres mesures.
 */
fun arretsDe(flux: Flux, valeurs: List<Double?>): List<Arret> {
    val tr = trace(flux)
    if (tr.size < 2 || valeurs.size != flux.t.size) return emptyList()
    val brutes: List<Double?> = tr.map { valeurs[it.index] }
    if (brutes.all { it == null }) return emptyList()
    // Les trous : la valeur d'avant, sinon celle d'après.
    val v = DoubleArray(tr.size)
    var der: Double? = brutes.firstNotNullOf { it }
    for (i in tr.indices) { brutes[i]?.let { der = it }; v[i] = der!! }

    val n = minOf(Coloration.MAX_ARRETS, tr.size)
    val out = ArrayList<Arret>(n)
    var p = 0
    for (k in 0 until n) {
        val f = if (k == n - 1) 1.0 else k.toDouble() / (n - 1)
        val bas = (k - 0.5) / (n - 1); val haut = (k + 0.5) / (n - 1)
        while (p < tr.size && tr[p].fraction < bas) p++
        var somme = 0.0; var nb = 0; var q = p
        while (q < tr.size && tr[q].fraction < haut) { somme += v[q]; nb++; q++ }
        val valeur = if (nb > 0) somme / nb else interpole(tr, v, f)
        out += Arret(f, Coloration.couleur(valeur))
    }
    return out
}

private fun interpole(tr: List<PointTrace>, v: DoubleArray, f: Double): Double {
    val i = tr.indexOfFirst { it.fraction >= f }
    if (i <= 0) return if (i == 0) v[0] else v.last()
    val a = tr[i - 1]; val b = tr[i]
    val l = b.fraction - a.fraction
    return v[i - 1] + (if (l > 0) (f - a.fraction) / l else 0.0) * (v[i] - v[i - 1])
}

/** Les valeurs de 0 (froid) à 1 (chaud) de chaque point du flux, pour [mode] ; null là où la mesure manque. */
fun valeurs(flux: Flux, mode: ModeCouleur, zones: Zones): List<Double?> {
    val n = flux.t.size
    fun <T> col(c: List<T?>): List<T?> = if (c.size == n) c else List(n) { null }
    return when (mode) {
        ModeCouleur.Effort -> col(flux.bpm).map { b -> b?.let { (zones.zone(it) - 1) / 4.0 } }
        ModeCouleur.Pente -> pentes(flux).map { g -> g?.let { (it + Coloration.PENTE_MAX) / (2 * Coloration.PENTE_MAX) }?.coerceIn(0.0, 1.0) }
        ModeCouleur.Altitude -> normalise(col(flux.alt), 0.0, 1.0)
        ModeCouleur.Allure -> normalise(vitesses(flux), 0.05, 0.95)
        ModeCouleur.Cadence -> normalise(col(flux.cadence).map { it?.toDouble() }, 0.05, 0.95)
    }
}

/** La vitesse (m/s) : celle de la montre, sinon tirée des positions. */
fun vitesses(flux: Flux): List<Double?> {
    if (flux.vitesse.size == flux.t.size && flux.vitesse.any { it != null }) return flux.vitesse
    val d = distances(flux)
    return flux.t.indices.map { i ->
        if (i == 0 || d[i] == null || d[i - 1] == null) null
        else (flux.t[i] - flux.t[i - 1]).takeIf { it > 0 }?.let { (d[i]!! - d[i - 1]!!) / it }
    }
}

/** De 0 à 1 entre les quantiles [bas] et [haut] (les valeurs extrêmes ne volent pas toute l'échelle). */
internal fun normalise(c: List<Double?>, bas: Double, haut: Double): List<Double?> {
    val tri = c.filterNotNull().sorted()
    if (tri.isEmpty()) return c
    val a = tri[((tri.size - 1) * bas).toInt()]
    val b = tri[((tri.size - 1) * haut).toInt()]
    return c.map { x -> x?.let { if (b > a) ((it - a) / (b - a)).coerceIn(0.0, 1.0) else 0.5 } }
}
