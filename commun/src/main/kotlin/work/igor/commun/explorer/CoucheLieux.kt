package work.igor.commun.explorer

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/** Un carré de tuiles (z/x/y), celui de places?t=z/x/y. */
data class Tuile(val z: Int, val x: Int, val y: Int) {
    override fun toString() = "$z/$x/$y"
}

/**
 * La couche « Lieux » d'Igor (sa bibliothèque, igor-geo /geo/places, « igor-lieux-db » du site) : quels carrés
 * demander pour la vue, quels lieux montrer selon le zoom et les familles cochées.
 */
object CoucheLieux {
    /** En dessous, la couche se tait (trop de lieux, trop de carrés). */
    const val ZOOM_MIN = 12.0
    /** Un carré se garde une semaine (le site : gardé une semaine). */
    const val GARDE_MS = 7L * 24 * 3600 * 1000
    /** Pas plus de points à la fois sur la carte. */
    const val MAX_POINTS = 400

    fun tuile(p: PointGeo, z: Int): Tuile {
        val n = 1 shl z
        val x = floor((p.lon + 180) / 360 * n).toInt().coerceIn(0, n - 1)
        val la = Math.toRadians(p.lat.coerceIn(-85.05, 85.05))
        val y = floor((1 - ln(tan(la) + 1 / kotlin.math.cos(la)) / PI) / 2 * n).toInt().coerceIn(0, n - 1)
        return Tuile(z, x, y)
    }

    /** Le coin nord-ouest d'un carré. */
    fun coin(t: Tuile): PointGeo {
        val n = 1 shl t.z
        val lon = t.x.toDouble() / n * 360 - 180
        val lat = Math.toDegrees(atan(kotlin.math.sinh(PI * (1 - 2.0 * t.y / n))))
        return PointGeo(lat, lon)
    }

    /** Le zoom des carrés pour un zoom de caméra : 12 à 14 (le serveur en sert de 10 à 16) ; null sous [ZOOM_MIN]. */
    fun zoomDesTuiles(zoomCamera: Double): Int? = if (zoomCamera < ZOOM_MIN) null else floor(zoomCamera).toInt().coerceIn(12, 14)

    /** Les carrés autour du centre de la vue (3 × 3), le centre d'abord. */
    fun tuiles(centre: PointGeo, zoomCamera: Double): List<Tuile> {
        val z = zoomDesTuiles(zoomCamera) ?: return emptyList()
        val c = tuile(centre, z)
        val n = 1 shl z
        return listOf(0 to 0, -1 to 0, 1 to 0, 0 to -1, 0 to 1, -1 to -1, 1 to -1, -1 to 1, 1 to 1)
            .map { (dx, dy) -> Tuile(z, ((c.x + dx) % n + n) % n, (c.y + dy).coerceIn(0, n - 1)) }.distinct()
    }

    /** Le rang le plus fin montré à ce zoom : les arrêts de bus (5) de tout près seulement. */
    fun rangMax(zoomCamera: Double): Int = when {
        zoomCamera >= 16 -> 5
        zoomCamera >= 15 -> 4
        zoomCamera >= 14 -> 3
        else -> 2
    }

    /** Les lieux à montrer : nommés, de rang assez gros, d'une famille cochée ; les plus gros d'abord. */
    fun choisis(lieux: Collection<Lieu>, zoomCamera: Double, eteintes: Set<Famille>): List<Lieu> {
        val r = rangMax(zoomCamera)
        return lieux.asSequence()
            .filter { it.rang <= r && it.nom.isNotBlank() && Genres.de(it).famille !in eteintes }
            .sortedBy { it.rang }.take(MAX_POINTS).toList()
    }

    /** Les familles éteintes, en texte (« manger,sante ») : ce que l'on garde. */
    fun enTexte(eteintes: Set<Famille>): String = Famille.entries.filter { it in eteintes }.joinToString(",") { it.cle }

    fun lisEteintes(texte: String?): Set<Famille> = texte.orEmpty().split(',').mapNotNull { Famille.de(it.trim()) }.toSet()
}
