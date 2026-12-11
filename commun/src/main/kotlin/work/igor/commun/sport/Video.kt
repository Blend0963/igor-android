package work.igor.commun.sport

/**
 * La vidéo du survol (choix du 11 décembre 2026) : MP4 H.264 de [cote] × [cote], [imagesParSeconde] images par seconde,
 * 20 s au plus, 25 Mo au plus. Fabriquée sur le téléphone, jamais envoyée au site ; le fichier est effacé après le
 * partage, ou au plus tard 24 h après ([aEffacer]).
 *
 * L'image k montre la caméra du survol à la fraction [fraction] de la distance, et porte l'instant [instantUs].
 */
data class CalendrierVideo(val cote: Int, val imagesParSeconde: Int, val images: Int, val debit: Int) {
    fun instantUs(k: Int): Long = k * 1_000_000L / imagesParSeconde

    fun fraction(k: Int): Double = if (images <= 1) 0.0 else (k.toDouble() / (images - 1)).coerceIn(0.0, 1.0)

    /** Un calendrier au débit plus bas, après une vidéo de [taille] octets trop lourde ; null s'il n'y a plus de marge. */
    fun plusLeger(taille: Long): CalendrierVideo? {
        if (debit <= DEBIT_MIN || taille <= 0) return null
        val nouveau = (debit.toDouble() * OCTETS_MAX / taille * 0.85).toInt().coerceAtMost(debit - 1)
        return copy(debit = nouveau.coerceAtLeast(DEBIT_MIN))
    }

    companion object {
        const val COTE = 1080
        const val IMAGES_PAR_SECONDE = 30
        const val DUREE_MAX_S = 20
        const val OCTETS_MAX = 25L * 1024 * 1024
        const val DEBIT_MAX = 8_000_000
        const val DEBIT_MIN = 2_000_000
        /** Le fichier temporaire ne vit pas plus longtemps. */
        const val VIE_MAX_MS = 24L * 3_600_000
        /** Le dossier du cache où la vidéo est écrite (prêtée au partage par un FileProvider). */
        const val DOSSIER = "survol"

        /** [dureeS] : la durée voulue, bornée à 1..20 s. Le débit laisse 15 % de marge sous 25 Mo. */
        fun de(dureeS: Int = DUREE_MAX_S): CalendrierVideo {
            val d = dureeS.coerceIn(1, DUREE_MAX_S)
            val debit = minOf(DEBIT_MAX.toLong(), OCTETS_MAX * 8 * 85 / 100 / d).toInt()
            return CalendrierVideo(COTE, IMAGES_PAR_SECONDE, d * IMAGES_PAR_SECONDE, debit)
        }

        fun tailleOk(octets: Long): Boolean = octets in 1..OCTETS_MAX

        /** Un fichier de vidéo à effacer : plus de 24 h, ou daté du futur (horloge changée). */
        fun aEffacer(modifie: Long, maintenant: Long): Boolean = modifie > maintenant || maintenant - modifie > VIE_MAX_MS
    }
}

/**
 * Le passage d'un pixel ARGB au YUV de l'encodeur H.264 (BT.601, plage limitée : Y de 16 à 235, U et V de 16 à 240),
 * comme l'attendent les encodeurs d'Android en YUV 4:2:0.
 */
object Yuv {
    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF

    fun y(c: Int): Int = ((66 * r(c) + 129 * g(c) + 25 * b(c) + 128) shr 8) + 16
    fun u(c: Int): Int = ((-38 * r(c) - 74 * g(c) + 112 * b(c) + 128) shr 8) + 128
    fun v(c: Int): Int = ((112 * r(c) - 94 * g(c) - 18 * b(c) + 128) shr 8) + 128
}
