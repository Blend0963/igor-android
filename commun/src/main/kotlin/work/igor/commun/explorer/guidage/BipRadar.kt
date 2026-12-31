package work.igor.commun.explorer.guidage

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Le bip discret du radar (demande du 31 décembre 2026) : la voix coupée (« Muet »), un radar arrive et l'on roule
 * au-dessus de SA limite. Un bip par radar, dès l'excès ; aucun si la limite est inconnue, si le radar ne mesure pas
 * la vitesse (un feu, un passage à niveau), ou si la voix parle (elle dit déjà le radar). Pur : l'hôte joue le son.
 */
class BipRadar {
    private var sonne = false
    private var derniere = 0.0
    private var vuA = 0L

    /** Un relevé : le radar devant à [distance] m (null : aucun), sa [limite], la vitesse [kmh]. Vrai : sonner maintenant. */
    fun avance(distance: Double?, limite: Int?, sansVitesse: Boolean, kmh: Double?, mode: ModeVoix, maintenant: Long): Boolean {
        if (distance == null) return false
        // Un autre radar : la distance remonte d'un coup, ou il n'y en avait plus depuis un moment.
        if (distance > derniere + AUTRE_M || maintenant - vuA > OUBLI_MS) sonne = false
        derniere = distance; vuA = maintenant
        if (sonne || mode != ModeVoix.MUET || sansVitesse || limite == null || kmh == null || kmh <= limite + TOLERANCE_KMH) return false
        sonne = true
        return true
    }

    companion object {
        /** La même tolérance que la carte du radar (« respecte ») : le GPS et le compteur ne sont pas au km/h près. */
        const val TOLERANCE_KMH = 2
        private const val AUTRE_M = 150.0
        private const val OUBLI_MS = 30_000L

        const val FREQUENCE = 44_100
        /** Le temps laissé à la musique pour baisser avant le bip, en secondes. */
        const val AVANCE_S = 0.25

        /** Le son : un silence (la musique baisse), puis deux notes douces de 0,12 s, montantes, sans clic. PCM 16 bits, mono. */
        fun son(): ShortArray {
            val notes = listOf(AVANCE_S to 660.0, AVANCE_S + 0.17 to 880.0)
            val duree = 0.12
            val out = ShortArray(((notes.last().first + duree + 0.05) * FREQUENCE).toInt())
            for ((debut, hz) in notes) {
                val n = (duree * FREQUENCE).toInt()
                val d = (debut * FREQUENCE).toInt()
                for (i in 0 until n) {
                    val t = i.toDouble() / FREQUENCE
                    val enveloppe = min(1.0, min(t / 0.012, (duree - t) / 0.06))
                    out[d + i] = (sin(2 * PI * hz * t) * enveloppe * VOLUME * Short.MAX_VALUE).toInt().toShort()
                }
            }
            return out
        }

        /** Discret : un tiers du volume. */
        private const val VOLUME = 0.33
    }
}
