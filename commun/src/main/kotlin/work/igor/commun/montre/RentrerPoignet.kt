package work.igor.commun.montre

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import work.igor.commun.explorer.Autour
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.parcours.EchangeParcours
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** À pied ou à vélo : [cle] est la valeur de l'ordre `rentrer`, [geo] le mode d'igor-geo (`route`). */
enum class ModeRentrer(val cle: String, val geo: String, val dit: String) {
    PIED("pied", "pedestrian", "à pied"),
    VELO("velo", "bicycle", "à vélo");

    companion object {
        /** Seulement « pied » ou « velo » ; toute autre valeur : null. */
        fun lis(v: String?): ModeRentrer? = entries.firstOrNull { it.cle == v }
    }
}

/** Ce qu'il est advenu du parcours vers la maison. */
sealed interface ParcoursRentrer {
    data object Envoye : ParcoursRentrer
    /** [raison] : la phrase de l'envoi (« La montre a refusé ce parcours. »). */
    data class Refuse(val raison: String) : ParcoursRentrer
    /** igor-geo n'a pas donné d'itinéraire : le cap et la distance seuls. */
    data object SansItineraire : ParcoursRentrer
}

/**
 * « Rentrer » (conception « Finir la montre », § 2) : le téléphone lit sa position, demande l'itinéraire vers la maison
 * à igor-geo, l'envoie à la montre en parcours (le chemin GPX qui existe déjà), puis la notification « Maison : 2,3 km,
 * cap 145° (SE) ». Le cap est celui de la maison à vol d'oiseau ; la distance, celle de l'itinéraire s'il y en a un.
 * Pur ; jamais de position dans le journal.
 */
object RentrerPoignet {
    const val NOM_PARCOURS = "Maison"
    /** Plus près, on est à la maison. */
    const val ICI_M = 30.0
    const val A_LA_MAISON = "Vous êtes à la maison."
    const val SANS_POSITION = "Position du téléphone inconnue : impossible de rentrer."
    const val SANS_MAISON = "Igor ne connaît pas la position de la maison."
    const val SANS_MONTRE = "La montre n'est pas connectée : rien n'est parti."

    /** Le cap de [de] vers [vers], arrondi au degré, de 0 à 359. */
    fun cap(de: PointGeo, vers: PointGeo): Int = Distance.cap(de, vers).roundToInt() % 360

    /** « N », « NE », « E », « SE », « S », « SO », « O », « NO ». */
    fun cardinal(cap: Int): String = Autour.cardinal(cap.toDouble())

    /** « 850 m » (à 10 m près), « 2,3 km », « 12 km ». */
    fun distance(m: Double): String {
        val dix = (m / 10).roundToLong() * 10
        if (dix < 1_000) return "$dix m"
        val dixiemes = (m / 100).roundToLong()
        if (dixiemes < 100) return if (dixiemes % 10 == 0L) "${dixiemes / 10} km" else "${dixiemes / 10},${dixiemes % 10} km"
        return "${(m / 1000).roundToLong()} km"
    }

    /** « Maison : 2,3 km, cap 145° (SE) » ; [itineraireM] : la longueur de l'itinéraire, sinon à vol d'oiseau. */
    fun ligne(ici: PointGeo, maison: PointGeo, itineraireM: Double? = null): String {
        val droit = Distance.metres(ici, maison)
        if (droit < ICI_M) return A_LA_MAISON
        val c = cap(ici, maison)
        return "$NOM_PARCOURS : ${distance(itineraireM ?: droit)}, cap $c° (${cardinal(c)})"
    }

    /** Le texte de la notification de la montre, [QuestionsPoignet.REPONSE_MAX] caractères au plus. */
    fun texte(ici: PointGeo, maison: PointGeo, mode: ModeRentrer, itineraireM: Double?, parcours: ParcoursRentrer): String {
        if (Distance.metres(ici, maison) < ICI_M) return A_LA_MAISON
        val t = when (parcours) {
            ParcoursRentrer.Envoye -> ligne(ici, maison, itineraireM) + "\nParcours « $NOM_PARCOURS » sur la montre, ${mode.dit}."
            is ParcoursRentrer.Refuse -> ligne(ici, maison, itineraireM) + "\nParcours non envoyé : ${parcours.raison}"
            ParcoursRentrer.SansItineraire -> ligne(ici, maison) + "\nÀ vol d'oiseau : pas d'itinéraire."
        }
        return QuestionsPoignet.coupe(t)
    }

    /** Sur le téléphone, quand la montre n'est pas là. */
    fun sansMontre(ici: PointGeo, maison: PointGeo): String = "$SANS_MONTRE\n${ligne(ici, maison)}"

    private fun cinq(x: Double): Double = (x * 1e5).roundToLong() / 1e5

    /** La demande du service `route` d'igor-geo (même forme qu'Explorer), positions à 5 décimales. */
    fun corpsRoute(ici: PointGeo, maison: PointGeo, mode: ModeRentrer): JsonObject = buildJsonObject {
        put("from", JsonArray(listOf(JsonPrimitive(cinq(ici.lat)), JsonPrimitive(cinq(ici.lon)))))
        put("to", JsonArray(listOf(JsonPrimitive(cinq(maison.lat)), JsonPrimitive(cinq(maison.lon)))))
        put("via", JsonArray(emptyList()))
        put("route_type", "fastest")
        put("mode", mode.geo)
    }

    /** Le GPX du parcours « Maison » (lu ensuite par le chemin de l'envoi à la montre) ; null sans deux points valables. */
    fun gpx(trace: List<PointGeo>): String? {
        if (trace.size < 2 || trace.any { it.lat !in -90.0..90.0 || it.lon !in -180.0..180.0 || it.lat.isNaN() || it.lon.isNaN() }) return null
        return EchangeParcours.gpx(NOM_PARCOURS, listOf(trace))
    }
}
