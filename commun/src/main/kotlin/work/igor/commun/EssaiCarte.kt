package work.igor.commun

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

// L'essai de la carte Mapbox hors ligne (croquis 62, piste A) : ce qui se calcule sans Android ni Mapbox.
// La zone à télécharger, la mesure de fluidité et le rapport à recopier. Servira aussi à Explorer.

/** Un carré autour d'un centre, en degrés : la région à télécharger. */
data class ZoneCarte(val sud: Double, val ouest: Double, val nord: Double, val est: Double, val rayonKm: Double) {
    val surfaceKm2: Double get() = (2 * rayonKm) * (2 * rayonKm)

    /** Le contour fermé, en [longitude, latitude] comme le veut GeoJSON. */
    fun anneau(): List<Pair<Double, Double>> =
        listOf(ouest to sud, est to sud, est to nord, ouest to nord, ouest to sud)

    companion object {
        private const val KM_PAR_DEGRE = 111.32

        fun autour(lat: Double, lon: Double, rayonKm: Double): ZoneCarte? {
            if (lat.isNaN() || lon.isNaN() || abs(lat) > 85.0 || abs(lon) > 180.0) return null
            if (rayonKm <= 0.0 || rayonKm > 500.0) return null
            val dLat = rayonKm / KM_PAR_DEGRE
            if (abs(lat) + dLat > 85.0) return null
            val dLon = rayonKm / (KM_PAR_DEGRE * cos(lat * PI / 180.0))
            return ZoneCarte(lat - dLat, lon - dLon, lat + dLat, lon + dLon, rayonKm)
        }
    }
}

/** Les images par seconde, une valeur par seconde de rendu. */
class MesureImages {
    private val valeurs = mutableListOf<Double>()

    @Synchronized fun ajoute(fps: Double) {
        if (fps.isNaN() || fps < 0.0 || fps > 240.0) return
        valeurs += fps
    }

    val nombre: Int @Synchronized get() = valeurs.size
    val moyenne: Double @Synchronized get() = if (valeurs.isEmpty()) 0.0 else valeurs.average()
    val plusBas: Double @Synchronized get() = valeurs.minOrNull() ?: 0.0

    @Synchronized fun partSous(seuil: Double): Double =
        if (valeurs.isEmpty()) 0.0 else valeurs.count { it < seuil }.toDouble() / valeurs.size

    @Synchronized fun vide() = valeurs.clear()

    fun resume(): String = if (nombre == 0) "aucune mesure" else
        "${moyenne.roundToInt()} images/s en moyenne, ${plusBas.roundToInt()} au plus bas, " +
            "${(partSous(30.0) * 100).roundToInt()} % du temps sous 30"
}

/** Une taille en octets, en français : « 820 Mo », « 1,4 Go ». */
fun taille(octets: Long): String {
    if (octets < 1024) return if (octets <= 1) "$octets octet" else "$octets octets"
    val unites = listOf("Ko", "Mo", "Go", "To")
    var v = octets / 1024.0
    var i = 0
    while (v >= 1024 && i < unites.lastIndex) { v /= 1024; i++ }
    val n = if (v >= 100 || v == v.roundToInt().toDouble()) v.roundToInt().toString()
    else String.format(Locale.FRANCE, "%.1f", v)
    return "$n ${unites[i]}"
}

/** Le rapport de l'essai, à recopier dans la conversation : aucune clé, aucune adresse. */
data class RapportEssai(
    val appareil: String,
    val zone: ZoneCarte,
    val zoomMax: Int,
    val ressources: Long,
    val octets: Long,
    val dureeS: Long,
    val enLigne: MesureImages,
    val horsLigne: MesureImages,
    val horsLigneOk: Boolean?,
    val erreurs: List<String>,
    val prevues: Long = 0,
    val manquantes: Int = 0,
    val heure: String = "",
) {
    fun texte(): String = buildString {
        appendLine("Essai de la carte Mapbox hors ligne — $appareil" + if (heure.isNotEmpty()) ", $heure" else "")
        val cote = (2 * zone.rayonKm).roundToInt()
        appendLine("Zone : carré de $cote km de côté (${zone.surfaceKm2.roundToInt()} km²), zooms 0 à $zoomMax")
        val duree = if (dureeS >= 60) "${dureeS / 60} min ${dureeS % 60} s" else "$dureeS s"
        val compte = if (prevues > 0) "$ressources / $prevues" else "$ressources"
        appendLine("Téléchargé : ${taille(octets)}, $compte ressources, en $duree")
        appendLine("En ligne : ${enLigne.resume()}")
        appendLine("Hors ligne : " + when (horsLigneOk) {
            true -> "la carte s'affiche, $manquantes tuiles manquantes (hors de la zone ou pas téléchargées) — ${horsLigne.resume()}"
            false -> "la carte ne s'affiche pas" + if (horsLigne.nombre > 0) " — ${horsLigne.resume()}" else ""
            null -> "pas encore essayé"
        })
        if (erreurs.isNotEmpty()) {
            appendLine("Erreurs :")
            erreurs.take(10).forEach { appendLine("- ${it.take(200)}") }
        }
    }.trimEnd()
}
