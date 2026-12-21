package work.igor.commun

/**
 * When to stop recording, from the microphone's loudness read every ~100 ms.
 * The room's own noise is learnt first (a fan, a car, a quiet phone differ
 * by ten times), then a voice is what rises clearly above it. Once a voice
 * was heard, 1.2 s back near the noise ends the sentence; nothing heard in
 * 6 s, it stops too (and says so); 20 s of talk at most.
 */
class Silence(
    private val pauseMs: Long = 1_200,
    private val nothingMs: Long = 6_000,
    private val longestMs: Long = 20_000,
    /** Une voix monte au moins de ce facteur au-dessus du bruit… */
    private val facteur: Double = 2.5,
    /** … et d'autant au-dessus, et jamais sous [plancher]. */
    private val marge: Double = 500.0,
    private val plancher: Double = PLANCHER,
) {
    enum class Verdict { Go, Done, Nothing }

    companion object {
        /**
         * L'autoradio : son micro est faible (souvent loin, derrière le tableau de bord) ; facteur 1,8, plancher 300.
         * La route est bruyante : 0,9 s de calme finit la phrase, 12 s au plus (croquis 158, C).
         */
        fun voiture() = Silence(pauseMs = 900, longestMs = 12_000, facteur = 1.8, marge = 300.0, plancher = PLANCHER_VOITURE)
        /**
         * La dictée du fil et des notes (demande 13) : on y réfléchit en parlant. 3 s de calme après la voix la
         * finissent, 2 min au plus ; rien entendu en 8 s, « Je n'ai rien entendu ».
         */
        fun dictee() = Silence(pauseMs = 3_000, nothingMs = 8_000, longestMs = 120_000)
        /** Le moins fort qu'une voix puisse être (amplitude) : au téléphone, sur l'autoradio. */
        const val PLANCHER = 700.0
        const val PLANCHER_VOITURE = 300.0
    }

    private var start = -1L
    private var last = -1L
    private var floor = -1.0
    private var heardMs = 0L
    private var quietSince = -1L
    private var heard = false

    /** Une voix a été entendue depuis le début. */
    val entendu: Boolean get() = heard

    private fun loud(): Double = maxOf(floor * facteur, floor + marge, plancher)
    // Le retour au calme : un peu plus de la moitié du chemin vers la voix (1,6 et 250 pour le téléphone).
    private fun quiet(): Double = maxOf(floor * (1 + (facteur - 1) * 0.4), floor + marge / 2)

    fun feed(amplitude: Int, atMs: Long): Verdict {
        val a = amplitude.coerceAtLeast(0).toDouble()
        if (start < 0) { start = atMs; last = atMs; floor = a }
        val step = (atMs - last).coerceAtLeast(0)
        last = atMs
        // The noise floor follows the quiet moments: fast down, slow up (a voice never becomes the floor).
        if (a < floor) floor = floor * 0.6 + a * 0.4
        else if (a < quiet()) floor = floor * 0.97 + a * 0.03
        val elapsed = atMs - start
        if (elapsed < 300) return Verdict.Go
        when {
            a >= loud() -> { heardMs += step; quietSince = -1; if (heardMs >= 300) heard = true }
            a <= quiet() -> if (quietSince < 0) quietSince = atMs
            else -> {}
        }
        if (!heard && a <= quiet()) heardMs = 0
        return when {
            heard && quietSince >= 0 && atMs - quietSince >= pauseMs -> Verdict.Done
            heard && elapsed >= longestMs -> Verdict.Done
            !heard && elapsed >= nothingMs -> Verdict.Nothing
            else -> Verdict.Go
        }
    }
}
