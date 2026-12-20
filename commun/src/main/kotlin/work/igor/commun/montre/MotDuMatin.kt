package work.igor.commun.montre

/**
 * Le mot d'Igor du matin (croquis 145 B) : montré en tête de Santé, et lu à voix haute une fois par jour seulement
 * si la personne l'a allumé (réglage `motMatinVoix`, éteint par défaut).
 */
object MotDuMatin {
    /** Vrai s'il faut le dire maintenant : allumé, un mot du jour même, pas encore dit aujourd'hui. */
    fun aDire(allume: Boolean, mot: MotIgor?, dejaDit: String?, aujourdhui: String): Boolean =
        allume && mot != null && mot.date == aujourdhui && dejaDit != aujourdhui

    private val NOMS = mapOf("montre" to "la montre", "meteo" to "la météo", "agenda" to "l'agenda", "seances" to "les séances")

    /** « d'après la montre et la météo » ; null sans source. */
    fun sources(l: List<String>): String? {
        val n = l.map { NOMS[it] ?: it }.distinct().takeIf { it.isNotEmpty() } ?: return null
        val liste = if (n.size == 1) n[0] else n.dropLast(1).joinToString(", ") + " et " + n.last()
        return "d'après $liste"
    }
}
