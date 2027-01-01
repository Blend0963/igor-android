package work.igor.commun.explorer

import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/** Un jour vu du soleil, à un endroit. */
sealed interface JourSolaire {
    /** Lever et coucher, en millisecondes (UTC). */
    data class Normal(val lever: Long, val coucher: Long) : JourSolaire
    data object NuitPolaire : JourSolaire
    data object JourPolaire : JourSolaire
}

/**
 * Le soleil, calculé ici (sans réseau, sans Home Assistant) : l'équation du lever (à la minute près) et la hauteur
 * du soleil (formules de la NOAA, à quelques dixièmes de degré).
 */
object Soleil {
    private const val RAD = PI / 180
    private const val JOUR_MS = 86_400_000.0

    fun jour(date: LocalDate, ou: PointGeo): JourSolaire {
        val n = date.toEpochDay() - 10_957.0 // jours depuis le 1er janvier 2000 à midi (J2000)
        val jEtoile = n - ou.lon / 360
        val m = norm(357.5291 + 0.98560028 * jEtoile)
        val c = 1.9148 * sin(m * RAD) + 0.02 * sin(2 * m * RAD) + 0.0003 * sin(3 * m * RAD)
        val lambda = norm(m + c + 180 + 102.9372)
        val transit = 2_451_545.0 + jEtoile + 0.0053 * sin(m * RAD) - 0.0069 * sin(2 * lambda * RAD)
        val sinDecl = sin(lambda * RAD) * sin(23.4397 * RAD)
        val cosDecl = cos(asin(sinDecl))
        val cosW = (sin(-0.833 * RAD) - sin(ou.lat * RAD) * sinDecl) / (cos(ou.lat * RAD) * cosDecl)
        if (cosW > 1) return JourSolaire.NuitPolaire
        if (cosW < -1) return JourSolaire.JourPolaire
        val w = acos(cosW) / RAD
        return JourSolaire.Normal(julienEnMs(transit - w / 360), julienEnMs(transit + w / 360))
    }

    /** La hauteur du soleil au-dessus de l'horizon, en degrés (négative la nuit). */
    fun elevation(instantMs: Long, ou: PointGeo): Double {
        val jd = instantMs / JOUR_MS + 2_440_587.5
        val t = (jd - 2_451_545.0) / 36_525
        val l0 = norm(280.46646 + t * (36_000.76983 + t * 0.0003032))
        val m = 357.52911 + t * (35_999.05029 - 0.0001537 * t)
        val e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
        val c = sin(m * RAD) * (1.914602 - t * (0.004817 + 0.000014 * t)) + sin(2 * m * RAD) * (0.019993 - 0.000101 * t) + sin(3 * m * RAD) * 0.000289
        val omega = 125.04 - 1934.136 * t
        val lambda = l0 + c - 0.00569 - 0.00478 * sin(omega * RAD)
        val eps0 = 23 + (26 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60) / 60
        val eps = eps0 + 0.00256 * cos(omega * RAD)
        val decl = asin(sin(eps * RAD) * sin(lambda * RAD))
        val y = Math.tan(eps * RAD / 2).let { it * it }
        val eqTemps = 4 / RAD * (y * sin(2 * l0 * RAD) - 2 * e * sin(m * RAD) + 4 * e * y * sin(m * RAD) * cos(2 * l0 * RAD) -
            0.5 * y * y * sin(4 * l0 * RAD) - 1.25 * e * e * sin(2 * m * RAD))
        val minutesUtc = ((instantMs % JOUR_MS.toLong() + JOUR_MS.toLong()) % JOUR_MS.toLong()) / 60_000.0
        val tempsSolaire = (minutesUtc + eqTemps + 4 * ou.lon).mod(1440.0)
        val angleHoraire = tempsSolaire / 4 - 180
        val cosZenith = sin(ou.lat * RAD) * sin(decl) + cos(ou.lat * RAD) * cos(decl) * cos(angleHoraire * RAD)
        return 90 - acos(cosZenith.coerceIn(-1.0, 1.0)) / RAD
    }

    /** La luminosité de l'écran la nuit, sur le socle (de jour : 1, le plein). */
    const val LUMINOSITE_NUIT = 0.3f

    /** De jour, la batterie qui baisse et le réglage « Baisser la luminosité… » allumé. */
    const val LUMINOSITE_BAISSEE = 0.6f

    /**
     * La luminosité de l'écran sur le socle, en mode trajet : pleine tant que le soleil est levé, [LUMINOSITE_NUIT]
     * une fois couché (hauteur négative). Sans position : l'heure locale (la nuit de [work.igor.commun.Lumiere]).
     */
    fun luminositeSocle(instantMs: Long, ou: PointGeo?, heureLocale: Int, baisse: Boolean = false): Float {
        val nuit = if (ou != null) elevation(instantMs, ou) < 0 else work.igor.commun.Lumiere.preset(heureLocale) == "night"
        return if (nuit) LUMINOSITE_NUIT else if (baisse) LUMINOSITE_BAISSEE else 1f
    }

    private fun norm(d: Double) = d.mod(360.0)
    private fun julienEnMs(j: Double) = ((j - 2_440_587.5) * JOUR_MS).toLong()
}

/** L'éclairage de la carte (croquis 59 ; inventaire § 3 : la règle du site, d'après la hauteur du soleil). */
enum class Eclairage(val cle: String, val nom: String, val preset: String?) {
    AUTO("auto", "Auto", null),
    AUBE("aube", "Aube", "dawn"),
    JOUR("jour", "Jour", "day"),
    CREPUSCULE("crepuscule", "Crépuscule", "dusk"),
    NUIT("nuit", "Nuit", "night");

    /** La colonne « jour » de la palette (sol clair) ou la colonne « nuit ». */
    val clair: Boolean get() = this == AUBE || this == JOUR

    /**
     * L'éclairage à appliquer (jamais AUTO). AUTO, avec une position : comme le site, soleil à moins de −6° : nuit ;
     * entre −6° et 6° : aube s'il monte, crépuscule s'il descend ; au-dessus : jour. Sans position : l'heure locale.
     */
    fun resolu(instantMs: Long, ou: PointGeo?, heureLocale: Int = -1): Eclairage {
        if (this != AUTO) return this
        if (ou == null) return entries.first { it.preset == work.igor.commun.Lumiere.preset(if (heureLocale >= 0) heureLocale else 12) }
        val el = Soleil.elevation(instantMs, ou)
        return when {
            el < -6 -> NUIT
            el < 6 -> if (Soleil.elevation(instantMs + 600_000, ou) > el) AUBE else CREPUSCULE
            else -> JOUR
        }
    }
}
