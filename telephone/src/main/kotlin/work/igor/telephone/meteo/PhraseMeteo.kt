package work.igor.telephone.meteo

import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.MeteoComplete
import work.igor.commun.meteo.Vigilance
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * La phrase d'en-tête de l'écran Météo (conception « météo et widgets », § 5) : une seule chose utile, écrite sur le
 * téléphone à partir des données, sans appel au modèle. Dans l'ordre : vigilance orange ou rouge, la pluie (en cours ou
 * à venir), vigilance jaune, gelée, rafales, UV forts, sinon « Pas de pluie prévue. » ; un air mauvais s'ajoute en
 * seconde phrase. Pur.
 */
object PhraseMeteo {
    private const val PLUIE_MM = 0.1
    private const val HEURE_MM = 0.3

    fun de(m: MeteoComplete, maintenant: Long, zone: ZoneId): String {
        val v = m.vigilance
        val premiere = when {
            v != null && v.couleur.rang >= CouleurVigilance.ORANGE.rang -> vigilance(v, maintenant, zone)
            else -> pluie(m, maintenant, zone)
                ?: v?.takeIf { it.couleur == CouleurVigilance.JAUNE }?.let { vigilance(it, maintenant, zone) }
                ?: gel(m, maintenant, zone) ?: rafales(m, maintenant, zone) ?: uv(m, maintenant, zone)
                ?: "Pas de pluie prévue."
        }
        val air = m.air?.takeIf { it.indice >= 4 }?.let { "Air ${Ciel.air(it.indice).lowercase()} : limitez l'effort dehors." }
        return if (air == null) premiere else if (premiere == "Pas de pluie prévue.") air else "$premiere $air"
    }

    private fun vigilance(v: Vigilance, maintenant: Long, zone: ZoneId): String {
        val risque = v.risques.maxByOrNull { it.couleur.rang }?.nom?.lowercase()
        val fin = v.fin?.takeIf { it > maintenant }?.let { "jusqu'à " + quand(it, maintenant, zone) }
        return listOfNotNull("Vigilance ${v.couleur.cle}", risque, fin).joinToString(" ") + "."
    }

    /** « 6 h » aujourd'hui, « demain 6 h », sinon « lundi 6 h ». */
    private fun quand(t: Long, maintenant: Long, zone: ZoneId): String {
        val j = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val h = Ciel.heure(t, zone)
        return when (j) {
            auj -> h
            auj.plusDays(1) -> "demain $h"
            else -> j.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRENCH) + " " + h
        }
    }

    private fun pluie(m: MeteoComplete, maintenant: Long, zone: ZoneId): String? {
        val quarts = m.pluie15.sortedBy { it.t }
        val enCours = quarts.lastOrNull { it.t <= maintenant && maintenant - it.t < 15 * 60_000L }
        val neige = Ciel.neigeux(m.maintenant.code)
        val tombe = (enCours?.let { it.mm >= PLUIE_MM } ?: false) || Ciel.pluvieux(m.maintenant.code) || neige
        if (tombe) {
            val verbe = if (neige) "Il neige" else "Il pleut"
            if (enCours != null && enCours.mm >= PLUIE_MM) quarts.firstOrNull { it.t > maintenant && it.mm < PLUIE_MM }?.let {
                return "$verbe ; ça s'arrête dans ${minutes(it.t - maintenant)} min."
            }
            val fin = m.heures.filter { it.t > maintenant && it.t - maintenant <= 12 * 3_600_000L }.firstOrNull { (it.pluieMm ?: 0.0) < PLUIE_MM }
            return if (fin != null) "$verbe ; ça s'arrête vers ${Ciel.heure(fin.t, zone)}." else "$verbe, et pour un moment."
        }
        quarts.firstOrNull { it.t > maintenant && it.mm >= PLUIE_MM }?.let { q ->
            val min = minutes(q.t - maintenant)
            return if (min < 60) "Pluie dans $min min." else "Pluie vers ${Ciel.heure(q.t, zone)}."
        }
        val h = m.heures.filter { it.t > maintenant && it.t - maintenant <= 12 * 3_600_000L }
            .firstOrNull { (it.pluieMm ?: 0.0) >= HEURE_MM || (it.pluieProba ?: 0) >= 50 } ?: return null
        return "Pluie vers ${Ciel.heure(h.t, zone)}."
    }

    private fun minutes(ms: Long): Int = (((ms / 60_000.0) / 5).roundToInt() * 5).coerceAtLeast(5)

    private fun gel(m: MeteoComplete, maintenant: Long, zone: ZoneId): String? {
        val z = Instant.ofEpochMilli(maintenant).atZone(zone)
        val (jour, quand) = if (z.hour >= 15) z.toLocalDate().plusDays(1) to "cette nuit" else z.toLocalDate() to if (z.hour < 10) "ce matin" else return null
        val min = m.jours.firstOrNull { it.date == jour }?.min?.takeIf { it <= 0.0 } ?: return null
        return "Gelée $quand, jusqu'à ${min.roundToInt()}°."
    }

    private fun rafales(m: MeteoComplete, maintenant: Long, zone: ZoneId): String? {
        val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val r = listOfNotNull(m.maintenant.rafalesKmh, m.jours.firstOrNull { it.date == auj }?.rafalesMax).maxOrNull()?.takeIf { it >= 70 } ?: return null
        return "Rafales jusqu'à ${r.roundToInt()} km/h."
    }

    private fun uv(m: MeteoComplete, maintenant: Long, zone: ZoneId): String? {
        val z = Instant.ofEpochMilli(maintenant).atZone(zone)
        if (z.hour >= 16) return null
        m.jours.firstOrNull { it.date == z.toLocalDate() }?.uvMax?.takeIf { it >= 6 } ?: return null
        return "UV forts aujourd'hui : protégez-vous."
    }
}
