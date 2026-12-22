package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Un résultat de « Où allez-vous ? » (call/car_search, ou un lieu gardé, ou l'historique). */
data class ResultatRecherche(val nom: String, val adresse: String, val position: PointGeo, val nature: NatureLieu = NatureLieu.AUTRE)

/** Les quatre façons d'y aller, gardées entre deux ouvertures (le site : igor-travel-mode). */
enum class ModeDeplacement(val cle: String, val nom: String, val picto: String, val kmh: Double) {
    VOITURE("car", "Voiture", "car", 35.0),
    TRANSPORTS("transit", "Transports", "bus", 18.0),
    A_PIED("pedestrian", "À pied", "walk", 4.5),
    VELO("bicycle", "Vélo", "bike", 15.0);

    companion object {
        fun de(cle: String?): ModeDeplacement = entries.firstOrNull { it.cle == cle } ?: VOITURE
    }
}

/** Les règles de la recherche (carte du site : search, gps-core.js). */
object RegleRecherche {
    /** On cherche en écrivant après 600 ms sans frappe, dès 3 caractères. */
    const val ATTENTE_MS = 600L
    const val MIN_CARACTERES = 3
    const val LIMITE = 6
    const val RIEN = "Rien trouvé."
    const val EN_COURS = "Recherche…"
    const val IMPOSSIBLE = "Recherche impossible (pas d'internet ?)"

    fun enDirect(texte: String): Boolean = texte.trim().length >= MIN_CARACTERES

    /** Les données de call/car_search : la question (200 caractères au plus), la position si on l'a. */
    fun demande(texte: String, ici: PointGeo?): JsonObject = JsonObject(buildMap {
        put("query", JsonPrimitive(texte.trim().take(200)))
        put("limit", JsonPrimitive(LIMITE))
        if (ici != null) { put("latitude", JsonPrimitive(ici.lat)); put("longitude", JsonPrimitive(ici.lon)) }
    })

    /** {ok, results:[{lat, lon, name, address}]} ; ok faux : null (recherche impossible). */
    fun resultats(o: JsonObject): List<ResultatRecherche>? {
        if ((o["ok"] as? JsonPrimitive)?.contentOrNull != "true") return null
        return (o["results"] as? JsonArray).orEmpty().mapNotNull { r ->
            val x = r as? JsonObject ?: return@mapNotNull null
            val lat = (x["lat"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val lon = (x["lon"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
            val nom = (x["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().ifEmpty { "lieu" }.take(80)
            val adresse = (x["address"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().take(160)
            val propre = if (adresse == nom) "" else adresse
            // La nature (le zoom où on le montre) : gardée telle quelle dans l'historique, sinon lue du type du géocodeur.
            val nature = NatureLieu.deCle((x["nature"] as? JsonPrimitive)?.contentOrNull)
                ?: NatureLieu.de((x["type"] as? JsonPrimitive)?.contentOrNull, (x["city"] as? JsonPrimitive)?.contentOrNull, propre)
            ResultatRecherche(nom, propre, PointGeo(lat, lon), nature)
        }
    }
}

/** L'historique des recherches choisies : six au plus, le plus récent d'abord, sans doublon (même nom, ou à 200 m). */
class Historique(initial: List<ResultatRecherche> = emptyList()) {
    var liste: List<ResultatRecherche> = initial.take(TAILLE); private set

    fun retiens(r: ResultatRecherche): List<ResultatRecherche> {
        val propre = r.copy(nom = r.nom.take(40))
        liste = (listOf(propre) + liste.filter { it.nom != propre.nom && Distance.metres(it.position, propre.position) > 200 }).take(TAILLE)
        return liste
    }

    fun enTexte(): String = JsonArray(liste.map {
        JsonObject(mapOf("name" to JsonPrimitive(it.nom), "address" to JsonPrimitive(it.adresse), "lat" to JsonPrimitive(it.position.lat), "lon" to JsonPrimitive(it.position.lon),
            "nature" to JsonPrimitive(it.nature.cle)))
    }).toString()

    companion object {
        const val TAILLE = 6

        /** Relu des préférences ; illisible : vide. */
        fun lis(texte: String?): Historique {
            if (texte.isNullOrBlank() || texte.length > 8000) return Historique()
            val a = runCatching { Json.parseToJsonElement(texte) as? JsonArray }.getOrNull() ?: return Historique()
            return Historique(RegleRecherche.resultats(JsonObject(mapOf("ok" to JsonPrimitive(true), "results" to a))).orEmpty())
        }
    }
}

/** Distances et caps sur la sphère (comme gpsDist et gpsBearing du site). */
object Distance {
    private const val R = 6371000.0

    fun metres(a: PointGeo, b: PointGeo): Double {
        val la1 = Math.toRadians(a.lat); val la2 = Math.toRadians(b.lat)
        val dla = la2 - la1; val dlo = Math.toRadians(b.lon - a.lon)
        val h = sin(dla / 2) * sin(dla / 2) + cos(la1) * cos(la2) * sin(dlo / 2) * sin(dlo / 2)
        return 2 * R * asin(min(1.0, sqrt(h)))
    }

    /** Le cap de a vers b, 0 (nord) à 360. */
    fun cap(a: PointGeo, b: PointGeo): Double {
        val la1 = Math.toRadians(a.lat); val la2 = Math.toRadians(b.lat); val dlo = Math.toRadians(b.lon - a.lon)
        val y = sin(dlo) * cos(la2)
        val x = cos(la1) * sin(la2) - sin(la1) * cos(la2) * cos(dlo)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** L'écart d'un cap à la direction regardée, de -180 (à gauche) à 180 (à droite). */
    fun ecart(cap: Double, regard: Double): Double = ((cap - regard) % 360 + 540) % 360 - 180

    /** Les minutes pour y aller (le site : distance / vitesse du mode × 1,3, une minute au moins). */
    fun minutes(metres: Double, mode: ModeDeplacement): Int = max(1, (metres / 1000 / mode.kmh * 60 * 1.3).roundToInt())

    /** « 4 min à pied », « 12 min ». */
    fun temps(metres: Double, mode: ModeDeplacement): String =
        "${minutes(metres, mode)} min" + if (mode == ModeDeplacement.A_PIED) " à pied" else if (mode == ModeDeplacement.VELO) " à vélo" else ""

    /** Où est le point vu d'ici en marchant vers [regard] : devant, à droite, derrière, à gauche. */
    fun cote(ici: PointGeo, la: PointGeo, regard: Double): String {
        val d = ecart(cap(ici, la), regard)
        return when {
            kotlin.math.abs(d) < 35 -> "devant"
            kotlin.math.abs(d) > 145 -> "derrière"
            d > 0 -> "à droite"
            else -> "à gauche"
        }
    }
}
