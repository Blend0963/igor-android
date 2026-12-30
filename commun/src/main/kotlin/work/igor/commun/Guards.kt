package work.igor.commun

/*
 * The phone's own guards (third security review): the calls Igor may place,
 * the phone's state that goes to the car radio only in the car, the size of a
 * picture before it is decoded. Pure, tried on the JVM.
 */

/** The calls: never an emergency number, five in ten minutes at most (kept between runs). */
object CallGuard {
    const val MAX = 5
    const val WINDOW_MS = 600_000L
    const val EMERGENCY_REFUSAL = "Igor ne passe pas d'appel d'urgence : appelez vous-même."

    /** The French and European emergency numbers, whatever Android says (its own list is checked as well). */
    val EMERGENCY = setOf("15", "17", "18", "112", "114", "115", "119", "116000", "191", "196", "197")

    fun emergency(number: String): Boolean = number.filter(Char::isDigit) in EMERGENCY

    fun quota(s: String?, clock: () -> Long = System::currentTimeMillis): SmsLimit = SmsLimit.decode(s, clock, MAX, WINDOW_MS)
}

/**
 * The phone's state for the car radio (contrat § 4, `/telephone`) goes while the
 * car's Bluetooth is connected; when it goes away, once an empty state, so that
 * the car radio shows nothing of the phone any more. Hors de la voiture, seul
 * l'appel (sonne, en cours, puis fin) part encore, sans musique ni messages : la
 * maison annonce l'appel et le fait décrocher.
 */
object CarReport {
    /** Le téléphone a quitté la voiture (Bluetooth de la voiture coupé). */
    val EMPTY = PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false), absent = true)

    /** Le téléphone est dans la voiture, sans rien dire de plus : ni appel, ni musique, ni messages (« télécommande » éteinte). */
    fun presence(socle: Boolean?) = PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false), socle = socle)

    /** L'état à dire. Sans la télécommande ([tout] faux), ni l'appel ni [complet] (musique, messages) ne sont lus. */
    fun etat(tout: Boolean, inCar: Boolean, socle: Boolean?, appel: () -> CallInfo, last: PhoneState?, complet: () -> PhoneState): PhoneState = when {
        !inCar -> if (tout) horsVoiture(appel(), last) else EMPTY
        tout -> complet()
        else -> presence(socle)
    }

    /**
     * Sans nouvelles du téléphone depuis ce temps (il redit son état toutes les [RAPPEL_MS] dans la voiture), l'autoradio
     * le dit absent : téléphone éteint, application arrêtée, plus de réseau au moment de partir.
     */
    const val SILENCE_MS = 150_000L

    /**
     * Le téléphone est-il dans la voiture, vu de l'autoradio ? [depuisMs] : depuis le dernier état reçu ; [fluxOuvert] :
     * la connexion de l'autoradio au site est ouverte (fermée, il ne peut rien recevoir : le dernier état reste).
     */
    fun present(s: PhoneState?, depuisMs: Long, fluxOuvert: Boolean): Boolean =
        s != null && !s.absent && (!fluxOuvert || depuisMs < SILENCE_MS)

    /**
     * Dans la voiture, l'état repart aussi sans changement toutes les [RAPPEL_MS] : le site ne donne à un autoradio qui
     * se (re)connecte que l'état reçu depuis moins de 10 min (`PHONE_STATE_FRESH`). Sans ce rappel, un téléphone posé
     * sans musique ni appel disparaissait (« absent », « le téléphone a quitté le socle ») passé ce délai.
     */
    const val RAPPEL_MS = 60_000L

    /** What to send now, or null for nothing. [depuisMs]: time since the last state actually sent (null: never). */
    fun next(inCar: Boolean, current: PhoneState, last: PhoneState?, depuisMs: Long? = null): PhoneState? =
        if (inCar) current.takeIf { it != last || (depuisMs != null && depuisMs >= RAPPEL_MS) }
        else if (!current.absent) current.takeIf { it != last }
        else EMPTY.takeIf { last != null && last != EMPTY }

    /** Hors de la voiture : l'état d'appel seul, tant qu'il y a un appel ou que sa fin n'est pas encore dite ; sinon [EMPTY]. */
    fun horsVoiture(appel: CallInfo, last: PhoneState?): PhoneState {
        val finADire = last != null && !last.absent && last.call.status != CallStatus.None
        return if (appel.status != CallStatus.None || finADire) PhoneState(appel, MediaInfo(null, null, null, false)) else EMPTY
    }
}

/** A picture's size, read before it is decoded: cut down to [MAX_SIDE] a side, refused past [MAX_PIXELS]. */
object ImageSampling {
    const val MAX_SIDE = 1920
    const val MAX_PIXELS = 40_000_000L

    /** Android's `inSampleSize` (a power of two), or null when the picture is to be left alone. */
    fun sample(width: Int, height: Int): Int? {
        if (width <= 0 || height <= 0 || width.toLong() * height > MAX_PIXELS) return null
        var s = 1
        while (maxOf(width, height) / s > MAX_SIDE) s *= 2
        return s
    }
}
