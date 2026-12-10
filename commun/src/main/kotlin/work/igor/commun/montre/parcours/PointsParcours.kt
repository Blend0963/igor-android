package work.igor.commun.montre.parcours

/**
 * Les points d'un parcours, en tableaux (et non en objets) : deux millions de points tiennent en quelques dizaines de
 * Mo. [ele] vaut NaN pour un point sans altitude.
 */
class PointsParcours(val lat: DoubleArray, val lon: DoubleArray, val ele: DoubleArray) {
    init { require(lat.size == lon.size && lon.size == ele.size) }
    val taille: Int get() = lat.size

    /** Une partie des points, bornes comprises. */
    fun tranche(r: IntRange): PointsParcours =
        PointsParcours(lat.copyOfRange(r.first, r.last + 1), lon.copyOfRange(r.first, r.last + 1), ele.copyOfRange(r.first, r.last + 1))
}

/** Le tracé dépasse le nombre de points permis (la lecture s'arrête). */
internal class TropDePoints : Exception()

/** Des tableaux qui grandissent, pour lire sans connaître le nombre de points. */
internal class PointsEnCours(private val max: Int = Int.MAX_VALUE) {
    private var lat = DoubleArray(1024)
    private var lon = DoubleArray(1024)
    private var ele = DoubleArray(1024)
    var taille = 0
        private set

    fun ajoute(la: Double, lo: Double, e: Double) {
        if (taille >= max) throw TropDePoints()
        if (taille == lat.size) {
            val n = lat.size * 2
            lat = lat.copyOf(n); lon = lon.copyOf(n); ele = ele.copyOf(n)
        }
        lat[taille] = la; lon[taille] = lo; ele[taille] = e
        taille++
    }

    fun fige(): PointsParcours = PointsParcours(lat.copyOf(taille), lon.copyOf(taille), ele.copyOf(taille))
}
