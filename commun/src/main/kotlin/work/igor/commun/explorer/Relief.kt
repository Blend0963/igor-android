package work.igor.commun.explorer

import work.igor.commun.explorer.guidage.ModeTrajet

/** Le relief (ombrage et 3D du terrain) : trois positions (conception GPS du 10 décembre 2026, § 5). */
enum class ModeRelief(val cle: String, val nom: String) {
    /** Selon l'usage : la randonnée, la montre, la marche et le vélo l'allument ; la voiture et les transports l'éteignent. */
    AUTO("auto", "Auto"),
    TOUJOURS("toujours", "Toujours"),
    JAMAIS("jamais", "Jamais"),
}

/**
 * Ce que la carte fait en ce moment, pour décider du relief : [seance] une séance de la montre ouverte,
 * [traceAffiche] un tracé GPX affiché, [trajet] le mode du guidage en cours (null : pas de guidage),
 * [trajetVoiture] un trajet en voiture suivi (le téléphone sur le socle) sans guidage, [themeRandonnee] le thème
 * Randonnée choisi.
 */
data class UsageCarte(
    val seance: Boolean = false,
    val traceAffiche: Boolean = false,
    val trajet: ModeTrajet? = null,
    val trajetVoiture: Boolean = false,
    val themeRandonnee: Boolean = false,
)

object Relief {
    /**
     * Le relief allumé ou non. Toujours et Jamais ont le dernier mot. Auto : allumé pour une séance de la montre ;
     * éteint en guidage voiture, en transports et en trajet en voiture ; allumé pour un tracé GPX affiché, un trajet
     * à pied ou à vélo ; ailleurs (exploration simple), il suit le thème (Randonnée : allumé).
     */
    fun allume(mode: ModeRelief, u: UsageCarte): Boolean = when (mode) {
        ModeRelief.TOUJOURS -> true
        ModeRelief.JAMAIS -> false
        ModeRelief.AUTO -> when {
            u.seance -> true
            u.trajet == ModeTrajet.VOITURE || u.trajet == ModeTrajet.TRANSPORTS || u.trajetVoiture -> false
            u.traceAffiche || u.trajet == ModeTrajet.A_PIED || u.trajet == ModeTrajet.VELO -> true
            else -> u.themeRandonnee
        }
    }

    /**
     * Le réglage d'avant (le calque « Relief » à interrupteur) relu : [calques] la liste gardée (null : jamais
     * écrite). Allumé ou jamais écrit : Auto ; éteint : Jamais.
     */
    fun depuisCalques(calques: Set<Calque>?): ModeRelief = if (calques == null || Calque.RELIEF in calques) ModeRelief.AUTO else ModeRelief.JAMAIS
}
