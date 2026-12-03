package work.igor.commun.explorer

import java.time.LocalDateTime

/** Ouvert ou fermé maintenant, et le mot qui suit (croquis 59 : « Ouvert · ferme à 23 h »). */
data class Ouverture(val ouvert: Boolean, val texte: String)

/**
 * Les horaires d'OpenStreetMap (opening_hours) les plus courants, lus pour dire « ouvert · ferme à 23 h » :
 * « 24/7 », des jours (Mo-Fr, Sa,Su, Mo-We,Fr) puis des plages (09:00-12:00,14:00-18:30, 18:00-02:00 passe minuit),
 * « off »/« closed », une règle sans jours vaut pour toute la semaine, une règle suivante remplace la précédente sur
 * ses jours. Le reste (mois, dates, jours fériés seuls, « sunset »…) : null, on n'invente rien.
 */
object Horaires {
    private val JOURS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
    private val NOMS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
    private val PLAGE = Regex("^(\\d{1,2}):(\\d{2})-(\\d{1,2}):(\\d{2})\\+?$")
    private val JOUR_SEUL = Regex("^(Mo|Tu|We|Th|Fr|Sa|Su)(-(Mo|Tu|We|Th|Fr|Sa|Su))?$")

    /** Les plages de chaque jour (0 = lundi), en minutes depuis minuit ; une fin au-delà de 1440 passe minuit. */
    fun lis(texte: String?): List<List<IntRange>>? {
        val t = texte?.trim().orEmpty()
        if (t.isEmpty() || t.length > 400) return null
        if (t == "24/7") return List(7) { listOf(0..1440) }
        val semaine = MutableList<List<IntRange>?>(7) { null }
        var vu = false
        for (brut in t.split(';', '|').map { it.trim() }.filter { it.isNotEmpty() }) {
            val regle = brut.replace(Regex("\\s+"), " ")
            val (jours, reste) = jours(regle) ?: return null
            val plages = plages(reste) ?: return null
            for (j in jours) semaine[j] = plages
            vu = true
        }
        if (!vu) return null
        return semaine.map { it ?: emptyList() }
    }

    /** Les jours d'une règle et ce qui suit ; une règle sans jour vaut tous les jours. */
    private fun jours(regle: String): Pair<List<Int>, String>? {
        val premier = regle.substringBefore(' ')
        if (premier.isEmpty()) return null
        // Pas de jour : la règle commence par une heure, « off », « closed » ou « 24/7 ».
        if (premier[0].isDigit() || premier == "off" || premier == "closed") return (0..6).toList() to regle
        val reste = regle.substringAfter(' ', "")
        val jours = mutableListOf<Int>()
        for (morceau in premier.split(',')) {
            if (morceau == "PH" || morceau == "SH") continue
            val m = JOUR_SEUL.matchEntire(morceau) ?: return null
            val a = JOURS.indexOf(m.groupValues[1])
            val b = m.groupValues[3].takeIf { it.isNotEmpty() }?.let(JOURS::indexOf) ?: a
            var j = a
            while (true) { jours += j; if (j == b) break; j = (j + 1) % 7 }
        }
        // « PH off » seul : rien à dire des jours ordinaires.
        if (jours.isEmpty()) return emptyList<Int>() to reste.ifEmpty { "off" }
        return jours to reste
    }

    private fun plages(reste: String): List<IntRange>? {
        val r = reste.trim().removeSuffix(",")
        if (r == "off" || r == "closed") return emptyList()
        if (r.isEmpty() || r == "24/7" || r == "00:00-24:00") return listOf(0..1440)
        return r.split(',').map { it.trim() }.map { p ->
            val m = PLAGE.matchEntire(p) ?: return null
            val (h1, m1, h2, m2) = m.destructured
            val debut = h1.toInt() * 60 + m1.toInt()
            var fin = h2.toInt() * 60 + m2.toInt()
            if (debut > 1440 || fin > 1440 * 2) return null
            if (fin <= debut) fin += 1440
            debut..fin
        }
    }

    /** Ouvert maintenant ? null si les horaires ne se lisent pas. */
    fun maintenant(texte: String?, quand: LocalDateTime): Ouverture? {
        val semaine = lis(texte) ?: return null
        if (semaine.all { j -> j.any { it.first == 0 && it.last >= 1440 } }) return Ouverture(true, "Ouvert 24 h/24")
        val jour = quand.dayOfWeek.value - 1
        val minute = quand.hour * 60 + quand.minute
        // Aujourd'hui, ou la nuit d'hier qui déborde.
        val enCours = semaine[jour].firstOrNull { minute in it.first until it.last }
            ?: semaine[(jour + 6) % 7].firstOrNull { it.last > 1440 && minute < it.last - 1440 }?.let { (it.first - 1440)..(it.last - 1440) }
        if (enCours != null) {
            return Ouverture(true, "Ouvert · ferme à ${heure(enCours.last)}")
        }
        for (d in 0..7) {
            val j = (jour + d) % 7
            val prochaine = semaine[j].filter { d > 0 || it.first > minute }.minByOrNull { it.first } ?: continue
            val quandOuvre = when (d) { 0 -> "à ${heure(prochaine.first)}"; 1 -> "demain à ${heure(prochaine.first)}"; else -> "${NOMS[j]} à ${heure(prochaine.first)}" }
            return Ouverture(false, "Fermé · ouvre $quandOuvre")
        }
        return Ouverture(false, "Fermé")
    }

    /** « 23 h », « 9 h 30 », « minuit ». */
    fun heure(minutes: Int): String {
        val m = ((minutes % 1440) + 1440) % 1440
        if (m == 0) return "minuit"
        val h = m / 60
        val mm = m % 60
        return if (mm == 0) "$h h" else "$h h ${mm.toString().padStart(2, '0')}"
    }
}
