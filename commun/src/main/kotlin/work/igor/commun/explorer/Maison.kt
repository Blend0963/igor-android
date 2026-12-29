package work.igor.commun.explorer

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.EntityState
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Une zone de Home Assistant (zone.*) : son centre, son rayon, son nom. */
data class ZoneMaison(val id: String, val nom: String, val centre: PointGeo, val rayonM: Double)

/** La maison vue de la carte : sa zone, les autres zones, et si quelqu'un y est (capteurs de présence). */
data class EtatMaison(val maison: ZoneMaison?, val zones: List<ZoneMaison>, val presence: List<String>)

/** La maison et les zones (carte du site : gps-home.js), lues dans les états du site. */
object Maisons {
    fun lis(etats: List<EntityState>): EtatMaison {
        val zones = etats.filter { it.domain == "zone" }.mapNotNull(::zone)
        val presence = etats.filter {
            it.domain == "binary_sensor" && it.state == "on" &&
                (it.attributes["device_class"] as? JsonPrimitive)?.contentOrNull in setOf("presence", "occupancy")
        }.map { it.name }
        val maison = zones.firstOrNull { it.id == "zone.home" }?.let { it.copy(nom = if (it.nom == "Home") "Maison" else it.nom) }
        val passives = etats.filter { (it.attributes["passive"] as? JsonPrimitive)?.booleanOrNull == true }.map { it.entityId }.toSet()
        return EtatMaison(maison, zones.filter { it.id != "zone.home" && it.id !in passives }, presence)
    }

    private fun zone(e: EntityState): ZoneMaison? {
        val lat = (e.attributes["latitude"] as? JsonPrimitive)?.doubleOrNull ?: return null
        val lon = (e.attributes["longitude"] as? JsonPrimitive)?.doubleOrNull ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        val r = (e.attributes["radius"] as? JsonPrimitive)?.doubleOrNull ?: 100.0
        return ZoneMaison(e.entityId, e.name.ifBlank { e.entityId.removePrefix("zone.") }, PointGeo(lat, lon), max(30.0, r))
    }

    /**
     * Vous êtes à la maison (homeCheck) : quelqu'un est vu par un capteur de présence, et — quand le téléphone a sa
     * propre position — cette position est dans la zone (rayon + 80 m). Pendant un guidage : jamais.
     */
    fun aLaMaison(m: EtatMaison, ici: PointGeo?, guidage: Boolean = false): Boolean {
        val maison = m.maison ?: return false
        if (guidage || m.presence.isEmpty()) return false
        return ici == null || Distance.metres(ici, maison.centre) < maison.rayonM + 80
    }

    /**
     * Où mène le bouton « Maison » de l'autoradio : là où mène « Maison » dans Explorer. L'autoradio ne connaît que la
     * zone de Home Assistant et l'envoie sous le nom « Maison » ; si une Maison est gardée dans Explorer ([gardee]),
     * c'est elle que l'on prend. Reconnu au nom ET au lieu (à [BOUTON_M] de la [zone]) : un autre lieu appelé
     * « Maison », cherché ailleurs, reste où il est.
     */
    fun boutonAutoradio(demande: PointGeo, nom: String, zone: PointGeo?, gardee: PointGeo?): PointGeo =
        if (gardee != null && zone != null && nom == BOUTON && Distance.metres(demande, zone) < BOUTON_M) gardee else demande

    const val BOUTON = "Maison"
    const val BOUTON_M = 50.0

    /** Le contour d'une zone : 48 côtés (zonesDraw). */
    fun cercle(z: ZoneMaison): List<PointGeo> = (0..48).map { i ->
        val t = i / 48.0 * Math.PI * 2
        PointGeo(z.centre.lat + z.rayonM * cos(t) / 110540.0, z.centre.lon + z.rayonM * sin(t) / (111320.0 * cos(Math.toRadians(z.centre.lat))))
    }
}
