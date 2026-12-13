package work.igor.explorer.ecrans

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Un trajet en transports comme igor-geo 0.85 le rend (le contrat de geo/README.md) : à pied jusqu'à Porte de la
 * Villette, le métro 7 jusqu'à Gare de l'Est (4 arrêts traversés), à pied jusqu'à Magenta, le RER E jusqu'à
 * Haussmann-Saint-Lazare, à pied jusqu'à Auber, le RER A jusqu'à Gare de Lyon (par Châtelet), à pied jusqu'au travail.
 * Les positions sont proches des vraies, sans plus. (La même que dans les essais de commun.)
 */
object TrajetExemple {
    data class A(val nom: String, val lat: Double?, val lon: Double?, val hhmm: String, val quai: String = "")

    val MAISON = A("", 48.8985, 2.3925, "14:02")
    val VILLETTE = A("Porte de la Villette", 48.8977, 2.3858, "14:06", quai = "1")
    val CRIMEE = A("Crimée", 48.8909, 2.3768, "14:08")
    val RIQUET = A("Riquet", 48.8882, 2.3737, "14:10")
    val STALINGRAD = A("Stalingrad", 48.8843, 2.3685, "14:12")
    val LOUIS_BLANC = A("Louis Blanc", 48.8813, 2.3646, "")
    val GARE_EST = A("Gare de l'Est", 48.8762, 2.3584, "14:17")
    val MAGENTA = A("Magenta", 48.8806, 2.3561, "14:20", quai = "Voie 2")
    val HAUSSMANN = A("Haussmann-Saint-Lazare", 48.8754, 2.3290, "14:24")
    val AUBER = A("Auber", 48.8728, 2.3298, "14:31")
    val CHATELET = A("Châtelet-Les Halles", 48.8619, 2.3470, "14:34")
    val GARE_LYON = A("Gare de Lyon", 48.8443, 2.3730, "14:38")
    val TRAVAIL = A("", 48.8456, 2.3700, "14:44")

    private fun arret(a: A) = buildString {
        append("""{"name":${kotlinx.serialization.json.JsonPrimitive(a.nom)},""")
        append(""""lat":${a.lat},"lon":${a.lon},""")
        append(""""time":"${if (a.hhmm.isEmpty()) "" else "2026-12-12T${a.hhmm}:00+01:00"}","hhmm":"${a.hhmm}"""")
        if (a.quai.isNotEmpty()) append(""","platform":"${a.quai}"""")
        append("}")
    }

    /** Le tracé d'une étape : la droite d'un arrêt au suivant, coupée en 4. */
    private fun trace(arrets: List<A>): String {
        val pts = mutableListOf<Pair<Double, Double>>()
        arrets.zipWithNext().forEach { (a, b) ->
            for (k in 0 until 4) pts += (a.lon!! + (b.lon!! - a.lon) * k / 4) to (a.lat!! + (b.lat!! - a.lat) * k / 4)
        }
        pts += arrets.last().lon!! to arrets.last().lat!!
        return pts.joinToString(",", "[", "]") { (x, y) -> "[%.6f,%.6f]".format(java.util.Locale.ROOT, x, y) }
    }

    private fun aPied(de: A, a: A, s: Int, m: Int) =
        """{"mode":"pedestrian","kind":"à pied","name":"","headsign":"","color":"","from":"${de.nom}","to":"${a.nom}","dep":"${de.hhmm}","arr":"${a.hhmm}",
           "stops":0,"duration":$s,"distance":$m,"coords":${trace(listOf(de, a))},"line":"","long_name":"","text_color":"","color_source":"","agency":"",
           "departure":${arret(de)},"arrival":${arret(a)},"intermediate":[]}"""

    private fun ligne(mode: String, kind: String, name: String, line: String, couleur: String, texte: String, direction: String, de: A, par: List<A>, a: A, s: Int, m: Int) =
        """{"mode":"$mode","kind":"$kind","name":"$name","line":"$line","long_name":"$kind $line","agency":"RATP","headsign":"$direction",
           "color":"$couleur","text_color":"$texte","color_source":"idfm","from":"${de.nom}","to":"${a.nom}","dep":"${de.hhmm}","arr":"${a.hhmm}",
           "stops":${par.size},"duration":$s,"distance":$m,"coords":${trace(listOf(de) + par + a)},
           "departure":${arret(de)},"arrival":${arret(a)},"intermediate":[${par.joinToString(",") { arret(it) }}]}"""

    val ETAPES = listOf(
        aPied(MAISON, VILLETTE, 240, 320),
        ligne("subway", "métro", "M7", "7", "#F3A4BA", "#000000", "Mairie d'Ivry", VILLETTE, listOf(CRIMEE, RIQUET, STALINGRAD, LOUIS_BLANC), GARE_EST, 660, 3400),
        aPied(GARE_EST, MAGENTA, 180, 250),
        ligne("cityTrain", "RER", "RER E", "E", "#C04191", "#FFFFFF", "Haussmann-Saint-Lazare", MAGENTA, emptyList(), HAUSSMANN, 240, 2100),
        aPied(HAUSSMANN, AUBER, 240, 300),
        ligne("cityTrain", "RER", "RER A", "A", "#E3051C", "#FFFFFF", "Boissy-Saint-Léger", AUBER, listOf(CHATELET), GARE_LYON, 420, 4200),
        aPied(GARE_LYON, TRAVAIL, 360, 450),
    )

    /** Une option complète (0.85). */
    fun option(etapes: List<String> = ETAPES, dep: String = "14:02", arr: String = "14:44", trip: Int = 2520) =
        """{"mode":"transit","dep":"$dep","arr":"$arr","dep_time":"2026-12-12T$dep:00+01:00","arr_time":"2026-12-12T$arr:00+01:00",
            "trip_s":$trip,"duration":2340,"distance":11020,"transfers":2,"walk_s":1020,"walk_m":1320,"walk_min":17,
            "lines":[{"mode":"subway","kind":"métro","line":"7","color":"#F3A4BA","text_color":"#000000"},
                     {"mode":"cityTrain","kind":"RER","line":"E","color":"#C04191","text_color":"#FFFFFF"},
                     {"mode":"cityTrain","kind":"RER","line":"A","color":"#E3051C","text_color":"#FFFFFF"}],
            "coords":[[2.3925,48.8985],[2.37,48.845]],"steps":[],"legs":[${etapes.joinToString(",")}]}"""

    /** Une autre option : à pied, le bus 56, à pied (sans correspondance). */
    val BUS = """{"mode":"transit","dep":"14:04","arr":"14:53","trip_s":2940,"duration":2940,"distance":7000,"transfers":0,"walk_min":11,"walk_s":660,"walk_m":800,
        "coords":[[2.3925,48.8985],[2.37,48.845]],"steps":[],"legs":[
        ${aPied(MAISON, A("Jaurès", 48.8828, 2.3700, "14:06"), 120, 150)},
        ${ligne("bus", "bus", "Bus 56", "56", "#8D653D", "#FFFFFF", "Porte de Vincennes", A("Jaurès", 48.8828, 2.3700, "14:06"), listOf(A("République", 48.8674, 2.3636, "14:20")), A("Bastille", 48.8531, 2.3691, "14:44"), 2280, 5600)},
        ${aPied(A("Bastille", 48.8531, 2.3691, "14:44"), TRAVAIL, 540, 650)}]}"""

    fun reponse(vararg options: String = arrayOf(option())): JsonObject =
        Json.parseToJsonElement("""{"enabled":true,"ok":true,"source":"here","routes":[${options.joinToString(",")}]}""").jsonObject

    /** La même réponse d'un igor-geo d'avant la 0.85 : les étapes sans tracé ni arrêts. */
    val ANCIENNE: JsonObject = Json.parseToJsonElement(
        """{"enabled":true,"ok":true,"source":"here","routes":[{"mode":"transit","coords":[[2.3925,48.8985],[2.3858,48.8977],[2.3584,48.8762]],
            "distance":5000,"duration":1500,"steps":[],
            "legs":[{"mode":"pedestrian","kind":"à pied","name":"","headsign":"","color":"","from":"","to":"Porte de la Villette","dep":"14:02","arr":"14:06","stops":0,"duration":240},
                    {"mode":"subway","kind":"métro","name":"M7","headsign":"Mairie d'Ivry","color":"#F3A4BA","from":"Porte de la Villette","to":"Gare de l'Est","dep":"14:06","arr":"14:17","stops":4,"duration":660}]}]}""",
    ).jsonObject
}
