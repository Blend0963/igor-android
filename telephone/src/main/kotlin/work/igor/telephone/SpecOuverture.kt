package work.igor.telephone

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Croquis 74, famille 3, choix de l'utilisateur (6 décembre) : « 3.4, la paupière d'abord ». À l'ouverture de
 * l'application sur le téléphone, après l'écran de démarrage d'Android (l'icône, dessinée par le système) : l'œil de
 * l'icône cligne (comme l'assistant), puis descend dans la barre « Demander à Igor » ; de là une onde légère part et
 * éveille l'accueil (les blocs, les pastilles), du plus proche au plus loin.
 *
 * Les temps sont comptés depuis le moment où l'application prend la main (après l'écran de démarrage du système).
 * « Mouvements réduits » : pas de clignement ni d'onde, l'accueil paraît en un fondu.
 *
 * Pur (aucun Android, aucune vue) : s'essaie sur la JVM.
 */
object SpecOuverture {
    const val CLIN_DEBUT = 40L
    const val CLIN_DUREE = 260L
    const val DESCENTE_DEBUT = 300L
    const val ONDE_DEBUT = 500L
    const val ONDE_DUREE = 700L
    const val DUREE = 1500L
    const val REDUIT_DUREE = 220L

    private fun clamp(x: Float, a: Float = 0f, b: Float = 1f) = x.coerceIn(a, b)
    private fun smooth(k: Float): Float { val c = clamp(k); return c * c * (3 - 2 * c) }
    private fun easeOut(k: Float): Float = 1 - (1 - clamp(k)).pow(3)
    private fun spring(ms: Long, f: Float, z: Float): Float {
        if (ms <= 0) return 0f
        val s = ms / 1000f; val w = (2 * PI * f).toFloat(); val wd = w * sqrt(1 - z * z)
        return 1 - exp((-z * w * s).toDouble()).toFloat() * (cos(wd * s) + (z * w / wd) * sin(wd * s))
    }

    /** Le clignement de l'icône (1 ouvert → 0 fermé, en trait → 1 ouvert). */
    fun clin(ms: Long): Float {
        if (ms < CLIN_DEBUT) return 1f
        val k = clamp((ms - CLIN_DEBUT).toFloat() / CLIN_DUREE)
        return (1 - sin(PI * k)).toFloat()
    }

    /** La descente de l'œil, du milieu (0) vers la barre « Demander à Igor » (1). */
    fun descente(ms: Long): Float = if (ms < DESCENTE_DEBUT) 0f else spring(ms - DESCENTE_DEBUT, 2.8f, 0.85f)

    /** Le rayon de l'onde partie de la barre (0 à 1 : fraction de la plus grande distance de l'écran). */
    fun onde(ms: Long): Float = easeOut((ms - ONDE_DEBUT).toFloat() / ONDE_DUREE)

    /**
     * Combien un point à la distance [dist] de la barre (0 au plus proche, 1 au plus loin) est éveillé (0 éteint,
     * 1 allumé), au temps [ms]. L'onde le gagne quand elle l'atteint.
     */
    fun eveil(ms: Long, dist: Float): Float = easeOut((onde(ms) - dist.coerceIn(0f, 1f)) / 0.35f)

    /** L'animation est-elle finie d'elle-même ? */
    fun finie(ms: Long): Boolean = ms >= DUREE

    /** « Mouvements réduits » : la part de l'accueil déjà posée (un simple fondu). */
    fun partReduite(ms: Long): Float = smooth(ms.toFloat() / REDUIT_DUREE)
}
