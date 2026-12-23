package work.igor.commun.explorer

import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Là où des pistes commencent : une, ou plusieurs qui partent du même endroit. */
data class DepartPistes(val id: String, val point: PointGeo, val pistes: List<Piste>)

enum class TriPistes(val nom: String) { LONGUE("Plus longue"), RAIDE("Plus raide"), NOM("Nom") }

/**
 * Le départ de chaque piste d'une station, et la liste de ses pistes (croquis 189, planche B). Les morceaux sans nom
 * (liaisons, variantes) sont dessinés sur la carte, sans départ ni ligne : la même règle que les nombres de [StationsSki].
 * Le haut d'une piste est le début de son tracé (l'usage d'OpenStreetMap), corrigé par les altitudes de l'IGN dès qu'elles
 * sont lues.
 */
object DepartsPistes {
    /** Deux pistes qui commencent à moins de cela partent « du même endroit ». */
    const val RAYON_M = 60.0
    const val VIDE = """{"type":"FeatureCollection","features":[]}"""
    private const val PREFIXE = "sport-piste-"
    /** Une remontée arrive ici : le nom du lieu. */
    private const val PRES_M = 150.0
    /** igor-geo lit 150 points à la fois. */
    const val PISTES_PAR_LECTURE = 75

    private val ORDRE = compareBy<Piste>({ it.niveau.ordinal }, { it.nom })

    /** Les pistes qui comptent, dans les couleurs montrées. */
    fun pistes(l: List<Piste>, filtre: Set<Piste.Niveau> = emptySet()): List<Piste> {
        val toutes = l.filter { it.sorte != Piste.Sorte.REMONTEE && trace(it).size >= 2 }
        val nommees = toutes.filter { it.nom.isNotBlank() }
        return (if (4 * nommees.size < toutes.size) toutes else nommees).filter { filtre.isEmpty() || it.niveau in filtre }
    }

    /** Le plus long morceau : la piste elle-même. */
    fun trace(p: Piste): List<PointGeo> = p.traces.maxByOrNull { longueur(it) }.orEmpty()
    private fun longueur(t: List<PointGeo>) = t.zipWithNext { a, b -> Sentiers.distanceM(a, b) }.sum()
    fun longueurM(p: Piste): Double = p.traces.sumOf { longueur(it) }

    /** Les points à demander à l'IGN : les deux bouts de chaque piste. */
    fun bouts(l: List<Piste>): Echantillons = l.flatMap { p -> trace(p).let { listOf(it.first(), it.last()) } }.let { Echantillons(it, it.map { 0.0 }, 0.0) }

    /** [zs] relus : l'altitude au début et à la fin du tracé de chaque piste ; vide si le compte n'y est pas. */
    fun altitudes(l: List<Piste>, zs: List<Double>): Map<String, Pair<Double, Double>> =
        if (zs.size != 2 * l.size) emptyMap() else l.mapIndexed { i, p -> p.id to (zs[2 * i] to zs[2 * i + 1]) }
            // Hors de France, l'IGN rend un nombre qui n'est pas une altitude.
            .filter { (_, z) -> z.first in -500.0..9000.0 && z.second in -500.0..9000.0 }.toMap()

    fun haut(p: Piste, z: Pair<Double, Double>?): PointGeo = trace(p).let { if (z != null && z.second > z.first + 5) it.last() else it.first() }

    /** Le dénivelé et la pente ; null pour le fond (une boucle revient d'où elle part) ou sans altitudes. */
    fun mesure(p: Piste, z: Pair<Double, Double>?): MesurePiste? =
        if (z == null || p.sorte != Piste.Sorte.ALPIN) null else StationsSki.mesure(listOf(z.first, z.second), longueur(trace(p)))?.takeIf { it.deniveleM > 0 }

    fun de(l: List<Piste>, filtre: Set<Piste.Niveau>, z: Map<String, Pair<Double, Double>> = emptyMap()): List<DepartPistes> {
        val groupes = mutableListOf<Pair<PointGeo, MutableList<Piste>>>()
        for (p in pistes(l, filtre)) {
            val h = haut(p, z[p.id])
            groupes.minByOrNull { Sentiers.distanceM(it.first, h) }?.takeIf { Sentiers.distanceM(it.first, h) <= RAYON_M }?.second?.add(p) ?: groupes.add(h to mutableListOf(p))
        }
        return groupes.map { (h, g) -> DepartPistes(g.minOf { it.id }, h, g.sortedWith(ORDRE)) }
    }

    /** L'image d'un départ : ses couleurs, et son cercle blanc quand il est touché. */
    fun image(niveaux: List<Piste.Niveau>, choisi: Boolean = false): String = PREFIXE + niveaux.take(NIVEAUX_MAX).joinToString(".") { it.cle.ifEmpty { "x" } } + "/${niveaux.size}" + if (choisi) "/c" else ""

    /** Les couleurs, le nombre et l'état d'une image ; null pour une autre image. */
    data class ImageDepart(val niveaux: List<Piste.Niveau>, val nombre: Int, val choisi: Boolean)
    fun imageDe(nom: String): ImageDepart? {
        if (!nom.startsWith(PREFIXE)) return null
        val m = nom.removePrefix(PREFIXE).split('/')
        return ImageDepart(m[0].split('.').map { Pistes.niveau(it) }, m.getOrNull(1)?.toIntOrNull() ?: return null, m.getOrNull(2) == "c")
    }
    private const val NIVEAUX_MAX = 8

    /** Les départs à dessiner (GeoJSON) : le nom à côté d'une piste seule ; le plus grand groupe passe devant. */
    fun geojson(l: List<DepartPistes>, choisi: String? = null): String = buildJsonObject {
        put("type", "FeatureCollection")
        putJsonArray("features") {
            for (d in l) addJsonObject {
                put("type", "Feature")
                putJsonObject("geometry") { put("type", "Point"); putJsonArray("coordinates") { add(d.point.lon); add(d.point.lat) } }
                putJsonObject("properties") {
                    put("id", d.id); put("image", image(d.pistes.map { it.niveau }, d.id == choisi))
                    put("nom", if (d.pistes.size == 1) d.pistes[0].nom.trim() else "")
                    put("rang", if (d.id == choisi) -1000 else -d.pistes.size)
                }
            }
        }
    }.toString()

    /** « Télésiège des Crêtes · 2 140 m » : la remontée qui arrive là, l'altitude ; ce qui n'est pas connu n'est pas dit. */
    fun lieu(d: DepartPistes, tout: List<Piste>, z: Map<String, Pair<Double, Double>>): String {
        val r = tout.filter { it.sorte == Piste.Sorte.REMONTEE && it.nom.isNotBlank() && it.traces.isNotEmpty() }
            .minByOrNull { r -> bout(r, d.point) }?.takeIf { bout(it, d.point) <= PRES_M }
        val alt = d.pistes.firstNotNullOfOrNull { z[it.id] }?.let { maxOf(it.first, it.second) }
        return listOfNotNull(r?.nom?.trim(), alt?.let { work.igor.commun.sport.LigneSeance.milliers(it.toInt()) + " m" }).joinToString(" · ")
    }
    private fun bout(r: Piste, p: PointGeo) = r.traces.filter { it.isNotEmpty() }.minOfOrNull { minOf(Sentiers.distanceM(it.first(), p), Sentiers.distanceM(it.last(), p)) } ?: Double.MAX_VALUE

    /** « Bleue · −420 m · 14 % » ; [pente] : dans la liste seulement. */
    fun detail(p: Piste, z: Pair<Double, Double>?, pente: Boolean): String {
        val m = mesure(p, z)
        return listOfNotNull(
            p.niveau.mot.ifEmpty { null }?.replaceFirstChar(Char::uppercase), p.sorte.mot.takeIf { p.sorte != Piste.Sorte.ALPIN },
            m?.let { "−${work.igor.commun.sport.LigneSeance.milliers(it.deniveleM)} m" }, m?.takeIf { pente }?.let { "${it.pentePct} %" },
        ).joinToString(" · ").ifEmpty { "Piste" }
    }

    fun trie(l: List<Piste>, tri: TriPistes, z: Map<String, Pair<Double, Double>>): List<Piste> = when (tri) {
        TriPistes.LONGUE -> l.sortedByDescending(::longueurM)
        TriPistes.RAIDE -> l.sortedByDescending { mesure(it, z[it.id])?.pentePct ?: -1 }
        TriPistes.NOM -> l.sortedBy { Pistes.titre(it).lowercase() }
    }
}
