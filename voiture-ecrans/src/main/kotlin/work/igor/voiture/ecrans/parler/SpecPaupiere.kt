package work.igor.voiture.ecrans.parler

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Croquis 74, famille 2, choix de l'utilisateur (6 décembre) : « paire 2.1, la fente ». L'œil de « Parler à Igor »
 * s'ouvre comme une paupière :
 *   - ouverture : un trait rouge s'élargit, la paupière s'ouvre, un regard ;
 *   - écoute : la pupille se dilate avec la voix jusqu'au cercle pointillé du seuil ; cercle (et bords) ambre quand la
 *     voix reste trop faible ;
 *   - fin, sur l'autoradio : l'œil file en haut à gauche, à la place de l'icône d'Igor, et cligne une fois ;
 *   - fin, sur le téléphone : la paupière se ferme, le trait descend et devient la barre de geste (l'autre fin).
 *
 * Tout est pur (aucun Android, aucune vue) : les durées, l'ouverture, la dilatation, le vol et le clignement s'essaient
 * sur la JVM. Le dessin (PaupiereParler.kt) ne fait que lire ces valeurs. Durées non essayées sur le vrai autoradio.
 */
object SpecPaupiere {
    // ── L'ouverture (temps compté depuis le début de l'écoute) ──
    const val FENTE_DUREE = 160L
    const val LID_DEBUT = 160L
    const val LID_DUREE = 380L
    const val OUVERTE = LID_DEBUT + LID_DUREE // la paupière est grande ouverte

    // ── La fin, sur l'autoradio (temps depuis la demande de fermeture) ──
    const val CLIN_DEBUT = 560L
    const val CLIN_DUREE = 240L
    const val POSE = 820L // l'œil est à sa place en haut à gauche

    // ── La fin, sur le téléphone (temps depuis la demande de fermeture) ──
    const val FERME_DUREE = 220L // la paupière se ferme
    const val DESCENTE_DEBUT = 220L
    const val DESCENTE_DUREE = 420L
    const val VOLET_FIN = DESCENTE_DEBUT + DESCENTE_DUREE + 120L

    const val REDUIT_DUREE = 250L

    // La pupille et le cercle du seuil, en fraction du diamètre de l'œil.
    const val PUP_MIN = 0.095f
    const val PUP_MAX = 0.27f

    private fun clamp(x: Float, a: Float = 0f, b: Float = 1f) = x.coerceIn(a, b)
    private fun smooth(k: Float): Float { val c = clamp(k); return c * c * (3 - 2 * c) }
    private fun easeOut(k: Float): Float = 1 - (1 - clamp(k)).pow(3)
    private fun easeIn(k: Float): Float = clamp(k).pow(3)
    private fun easeIO(k: Float): Float { val c = clamp(k); return if (c < .5f) 4 * c * c * c else 1 - (-2 * c + 2).pow(3) / 2 }
    private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k.coerceIn(0f, 1f)
    private fun spring(ms: Long, f: Float, z: Float): Float {
        if (ms <= 0) return 0f
        val s = ms / 1000f; val w = (2 * PI * f).toFloat(); val wd = w * sqrt(1 - z * z)
        return 1 - exp((-z * w * s).toDouble()).toFloat() * (cos(wd * s) + (z * w / wd) * sin(wd * s))
    }

    // ── Ouverture ──
    /** La largeur de la fente (le trait) avant que la paupière s'ouvre : 0,4 → 1. */
    fun fente(ms: Long): Float = lerp(0.4f, 1f, smooth(ms.toFloat() / FENTE_DUREE))
    /** L'ouverture de la paupière (0 = fermée, trait seul ; 1 = grande ouverte). */
    fun ouverture(ms: Long): Float = easeOut((ms - LID_DEBUT).toFloat() / LID_DUREE)

    // ── Écoute ──
    /** Le rayon de la pupille (fraction du diamètre) selon le niveau de la voix (0 à 1). */
    fun rayonPupille(niveau: Float): Float = lerp(PUP_MIN, PUP_MAX, niveau.coerceIn(0f, 1f))
    /** Le rayon du cercle pointillé du seuil (fraction du diamètre) selon le seuil (0 à 1). */
    fun rayonSeuil(seuil: Float): Float = lerp(PUP_MIN, PUP_MAX, seuil.coerceIn(0f, 1f))

    // ── Fin, autoradio : l'œil file à sa place et cligne une fois ──
    /** L'avancée de l'œil vers sa place (0 au milieu, 1 posé en haut à gauche). */
    fun volOeil(ms: Long): Float = spring(ms, 2.2f, 0.86f)
    /** Un clignement, une fois, pendant le vol : 1 (ouvert) → 0 (fermé) → 1 (ouvert). */
    fun clinVol(ms: Long): Float {
        if (ms < CLIN_DEBUT) return 1f
        val k = clamp((ms - CLIN_DEBUT).toFloat() / CLIN_DUREE)
        return (1 - sin(PI * k)).toFloat()
    }
    /** L'œil est-il arrivé à sa place (l'icône de la barre reprend alors sa place) ? */
    fun poseAutoradio(ms: Long): Boolean = ms > POSE

    // ── Fin, téléphone : la paupière se ferme, le trait descend et devient la barre de geste ──
    /** La fermeture de la paupière (0 ouverte → 1 close, en trait). */
    fun fermeture(ms: Long): Float = easeIO(ms.toFloat() / FERME_DUREE)
    /** La descente du trait vers le bas (la barre de geste) : 0 en place → 1 en bas. */
    fun descente(ms: Long): Float = easeIO((ms - DESCENTE_DEBUT).toFloat() / DESCENTE_DUREE)
    /** L'opacité du trait pendant la fin, sur le téléphone (il s'efface une fois en bas). */
    fun opaciteVolet(ms: Long): Float = 1f - smooth((ms - (DESCENTE_DEBUT + DESCENTE_DUREE)).toFloat() / 120)
    /** Le volet est-il refermé ? */
    fun poseTelephone(ms: Long): Boolean = ms >= VOLET_FIN
}
