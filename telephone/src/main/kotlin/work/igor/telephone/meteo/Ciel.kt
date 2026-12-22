package work.igor.telephone.meteo

import java.time.Instant
import java.time.ZoneId

/** Ce que l'icône du ciel dessine : les quatorze ciels de la famille « Doux » (croquis 166). */
enum class SorteCiel { SOLEIL, LUNE, PEU_NUAGEUX, PEU_NUAGEUX_NUIT, NUAGE, BROUILLARD, BRUINE, PLUIE, FORTE_PLUIE, PLUIE_NEIGE, NEIGE, GRELE, ORAGE, VENT }

/** Les mots de la météo (codes WMO d'Open-Meteo, indice de l'air, pollens, polluants), en français. Pur. */
object Ciel {
    fun texte(code: Int?, jour: Boolean): String? = when (code) {
        null -> null
        0 -> if (jour) "Ensoleillé" else "Ciel clair"
        1 -> "Peu nuageux"
        2 -> "Partiellement nuageux"
        3 -> "Couvert"
        45, 48 -> "Brouillard"
        51, 53, 55 -> "Bruine"
        56, 57 -> "Bruine verglaçante"
        61 -> "Pluie faible"
        63 -> "Pluie"
        65 -> "Forte pluie"
        66, 67 -> "Pluie verglaçante"
        71 -> "Neige faible"
        73 -> "Neige"
        75 -> "Forte neige"
        77 -> "Grains de neige"
        80 -> "Averses faibles"
        81 -> "Averses"
        82 -> "Fortes averses"
        85, 86 -> "Averses de neige"
        95 -> "Orage"
        96, 99 -> "Orage et grêle"
        else -> null
    }

    fun sorte(code: Int?, jour: Boolean = true): SorteCiel = when (code) {
        0 -> if (jour) SorteCiel.SOLEIL else SorteCiel.LUNE
        // La nuit, des éclaircies sans soleil (le défaut d'avant le croquis 166).
        1, 2 -> if (jour) SorteCiel.PEU_NUAGEUX else SorteCiel.PEU_NUAGEUX_NUIT
        45, 48 -> SorteCiel.BROUILLARD
        in 51..57 -> SorteCiel.BRUINE
        65, 82 -> SorteCiel.FORTE_PLUIE
        66, 67 -> SorteCiel.PLUIE_NEIGE
        in 58..64, 80, 81 -> SorteCiel.PLUIE
        in 71..77, 85, 86 -> SorteCiel.NEIGE
        96, 99 -> SorteCiel.GRELE
        in 95..98 -> SorteCiel.ORAGE
        else -> SorteCiel.NUAGE
    }

    fun pluvieux(code: Int?) = code != null && (code in 51..67 || code in 80..82 || code in 95..99)
    fun neigeux(code: Int?) = code != null && (code in 71..77 || code == 85 || code == 86)

    /** L'indice européen de l'air, de 1 à 6. */
    fun air(indice: Int): String = when (indice) {
        1 -> "Bon"; 2 -> "Assez bon"; 3 -> "Moyen"; 4 -> "Mauvais"; 5 -> "Très mauvais"; else -> "Extrêmement mauvais"
    }

    fun polluant(cle: String?): String? = when (cle) {
        "pm25" -> "particules fines (PM2,5)"
        "pm10" -> "particules (PM10)"
        "o3" -> "ozone"
        "no2" -> "dioxyde d'azote (NO₂)"
        else -> null
    }

    /** Le polluant qui fixe l'indice, avec son article : « des particules fines (PM2,5) », « de l'ozone »… */
    fun aCauseDe(cle: String?): String? = when (cle) {
        "pm25" -> "des particules fines (PM2,5)"
        "pm10" -> "des particules (PM10)"
        "o3" -> "de l'ozone"
        "no2" -> "du dioxyde d'azote (NO₂)"
        else -> null
    }

    fun pollen(cle: String): String = when (cle) {
        "graminees" -> "Graminées"; "bouleau" -> "Bouleau"; "aulne" -> "Aulne"; "armoise" -> "Armoise"
        "olivier" -> "Olivier"; "ambroisie" -> "Ambroisie"; else -> cle
    }

    fun niveauPollen(n: Int): String = when (n) { 0 -> "rien"; 1 -> "faible"; 2 -> "moyen"; 3 -> "élevé"; else -> "très élevé" }

    fun uv(v: Double): String = when {
        v < 3 -> "faible"; v < 6 -> "modéré"; v < 8 -> "élevé"; v < 11 -> "très élevé"; else -> "extrême"
    }

    /** « 17 h », « 17 h 30 ». */
    fun heure(t: Long, zone: ZoneId): String {
        val z = Instant.ofEpochMilli(t).atZone(zone)
        return if (z.minute == 0) "${z.hour} h" else "${z.hour} h ${"%02d".format(z.minute)}"
    }

    /** « 17:30 », pour les heures du lever et du coucher. */
    fun horaire(t: Long, zone: ZoneId): String = Instant.ofEpochMilli(t).atZone(zone).let { "${it.hour}:${"%02d".format(it.minute)}" }
}
