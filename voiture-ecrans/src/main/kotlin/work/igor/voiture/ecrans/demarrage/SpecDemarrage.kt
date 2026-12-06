package work.igor.voiture.ecrans.demarrage

import kotlin.math.pow

/*
 * Croquis 74, famille 1, choix de l'utilisateur (6 décembre) : « 1.4, les lanceurs en compte-tours ». Pas de cadran :
 * la rangée du bas (les lanceurs de l'écran Route) s'allume de gauche à droite comme une barre de régime, les deux
 * derniers crans en rouge, pendant que la pupille de l'œil du milieu se dilate ; au plus haut, tout bat une fois ;
 * puis la lumière monte de la rangée dans les cartes, de bas en haut ; l'œil file à sa place en haut à gauche. 2,2 s.
 *
 * Coupée net si la Route est prête avant la fin (fondu de 250 ms), ou au premier toucher. « Mouvements réduits »
 * (réglage d'Android) : pas de transition, l'état final tout de suite (les cartes allumées, l'œil à sa place).
 *
 * Tout est pur (aucun Android) : les durées, l'allumage des crans, la montée de la lumière et la coupure s'essaient
 * sur la JVM. Le dessin (SpecDemarrage → DemarrageAutoradio.kt) ne fait que lire ces valeurs.
 */
object SpecDemarrage {
    /** La barre monte (easeIn), tient au plus haut, puis retombe. */
    const val BARRE_DEBUT = 150L
    const val BARRE_HAUT = 1000L
    const val BARRE_TENUE = 1150L
    const val BARRE_FIN = 1600L

    /** La lumière monte de la rangée dans les cartes, de bas en haut. */
    const val LUMIERE_DEBUT = 1250L
    const val LUMIERE_DUREE = 600L

    /** L'œil quitte le milieu pour sa place en haut à gauche. */
    const val OEIL_PART = 1300L
    const val OEIL_POSE = 1750L

    /** La durée totale de l'animation (2,2 s) ; la Route est entièrement révélée à [REVELE]. */
    const val DUREE = 2200L
    const val REVELE = 2600L

    /** Le fondu de coupure (Route prête, ou toucher) : 250 ms. */
    const val FONDU = 250L

    /** « Mouvements réduits » : l'état final se pose en 300 ms, sans la jauge ni le balayage. */
    const val REDUIT_DUREE = 300L

    private fun clamp(x: Float, a: Float = 0f, b: Float = 1f) = x.coerceIn(a, b)
    private fun smooth(k: Float): Float { val c = clamp(k); return c * c * (3 - 2 * c) }
    private fun easeIn(k: Float): Float = clamp(k).pow(3)
    private fun easeIO(k: Float): Float { val c = clamp(k); return if (c < .5f) 4 * c * c * c else 1 - (-2 * c + 2).pow(3) / 2 }
    /** Un ressort amorti résolu (0 → 1), comme `spring` de la maquette. En Compose : spring(dampingRatio = z). */
    private fun spring(ms: Long, f: Float = 2.2f, z: Float = .86f): Float {
        if (ms <= 0) return 0f
        val s = ms / 1000f; val w = (2 * Math.PI * f).toFloat()
        val wd = w * kotlin.math.sqrt(1 - z * z)
        return 1 - Math.exp((-z * w * s).toDouble()).toFloat() * (kotlin.math.cos(wd * s) + (z * w / wd) * kotlin.math.sin(wd * s))
    }

    /** Le niveau de la barre de régime (0 à 1) : monte (easeIn), tient au plus haut, retombe. */
    fun niveauBarre(ms: Long): Float = when {
        ms < BARRE_HAUT -> easeIn((ms - BARRE_DEBUT).toFloat() / (BARRE_HAUT - BARRE_DEBUT))
        ms < BARRE_TENUE -> 1f
        else -> 1 - easeIO((ms - BARRE_TENUE).toFloat() / (BARRE_FIN - BARRE_TENUE))
    }

    /**
     * L'allumage d'un cran (0 à 1) à la place [i] sur [n], au temps [ms] : il s'allume quand la barre le dépasse, de
     * gauche à droite ; après le plus haut, tous les crans se posent à un allumage calme (0,85).
     */
    fun cranAllume(i: Int, n: Int, ms: Long): Float {
        val v = niveauBarre(ms)
        val u = (i + 1).toFloat() / n
        val au = clamp((v - u + 1f / n) * n)
        val reste = smooth((ms - BARRE_TENUE).toFloat() / 300)
        return maxOf(au * .85f, reste)
    }

    /** Les deux derniers crans sont rouges (le haut du régime). */
    fun cranRouge(i: Int, n: Int): Boolean = i >= n - 2

    /** « Tout bat une fois » au plus haut : un éclair bref (0 à 1) autour de 1 000–1 150 ms. */
    fun battement(ms: Long): Float {
        val x = clamp((ms - BARRE_HAUT).toFloat() / 50) * (1 - smooth((ms - BARRE_TENUE).toFloat() / 50))
        return clamp(x)
    }

    /** La pupille de l'œil du milieu se dilate avec le régime (fraction en plus du rayon, 0 à ~0,07) ; nulle une fois l'œil parti. */
    fun dilatationPupille(ms: Long): Float = if (ms < OEIL_PART) 18f / 256f * niveauBarre(ms) else 0f

    /** Le front de lumière qui monte de la rangée dans les cartes (0 à 1 : fraction de la hauteur des cartes gagnée). */
    fun frontLumiere(ms: Long): Float = clamp((ms - LUMIERE_DEBUT).toFloat() / LUMIERE_DUREE)

    /** L'avancée de l'œil vers sa place (0 au milieu, 1 posé en haut à gauche). */
    fun volOeil(ms: Long): Float = if (ms < OEIL_PART) 0f else spring(ms - OEIL_PART)

    /** L'œil est-il arrivé à sa place (l'icône de la barre reprend alors sa place) ? */
    fun oeilPose(ms: Long): Boolean = ms > OEIL_POSE && volOeil(ms) > .985f

    /** L'animation est-elle finie d'elle-même (sans coupure) ? */
    fun finie(ms: Long): Boolean = ms >= DUREE

    /**
     * Le fondu de l'habillage de démarrage vers la Route (1 = démarrage visible, 0 = Route nue). [coupeeA] : l'instant
     * où la Route est devenue prête (ou le toucher), ou null si l'animation va jusqu'au bout. Dans les deux cas, un
     * fondu de [FONDU] ms.
     */
    fun opacite(ms: Long, coupeeA: Long? = null): Float {
        val depart = coupeeA ?: DUREE
        if (ms < depart) return 1f
        return clamp(1 - (ms - depart).toFloat() / FONDU)
    }

    /** « Mouvements réduits » : la part de l'état final déjà posée (0 à 1), sans jauge ni balayage. */
    fun partReduite(ms: Long): Float = smooth(ms.toFloat() / REDUIT_DUREE)
}
