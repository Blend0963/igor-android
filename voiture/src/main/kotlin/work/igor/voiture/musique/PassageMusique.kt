package work.igor.voiture.musique

/* La musique qui passe d'un appareil à l'autre : les décisions, sans Android ni réseau. Les heures comptent aussi le sommeil de l'appareil. */

object ReglesPartout {
    /** « Sur le téléphone », ou le nom de la pièce. */
    fun ou(e: EnceintePartout): String = when (e.genre) {
        GenreEnceinte.Telephone -> "Sur le téléphone"
        GenreEnceinte.Voiture -> "Sur l'autoradio"
        GenreEnceinte.Pc -> "Sur le PC"
        GenreEnceinte.Maison -> e.nom
    }

    /** Une enceinte par genre, dans l'ordre du croquis ; pour la maison, celle qui a la musique, sinon la première. */
    fun quatre(v: VuePartout): List<EnceintePartout> = listOf(GenreEnceinte.Telephone, GenreEnceinte.Voiture, GenreEnceinte.Maison, GenreEnceinte.Pc)
        .mapNotNull { g -> v.joue?.takeIf { it.genre == g } ?: v.enceintes.firstOrNull { it.genre == g } }

    fun aLaMusique(e: EnceintePartout): Boolean = e.titre != null && (e.etat == EtatLecture.Lecture || e.etat == EtatLecture.Pause)

    /** La position reçue, avancée du temps passé si la musique joue. */
    fun position(e: EnceintePartout, depuisMs: Long): Int? = e.positionS?.let { p ->
        (if (e.etat == EtatLecture.Lecture) p + (depuisMs.coerceAtLeast(0) / 1_000).toInt() else p).let { s -> e.dureeS?.let { d -> s.coerceAtMost(d) } ?: s }
    }

    /**
     * L'écart entre la position du titre et celle du son reçu : une musique déplacée ou avancée arrive en un son qui
     * repart de zéro. L'écart d'[avant] est gardé tant que le site ne dit pas nettement autre chose (il date de quelques secondes).
     */
    fun decalage(avant: Long, siteMs: Long, iciMs: Long): Long = (siteMs - iciMs).let { if (kotlin.math.abs(it - avant) < FLOU_MS) avant else it }
    private const val FLOU_MS = 6_000L
}

/** Quand l'enceinte du téléphone s'éteint seule : écouter les ordres coûte de la batterie. */
class VeilleEnceinte {
    private var depuis = 0L
    private var avant: Triple<Boolean, Boolean, Boolean>? = null

    /** Une raison d'écouter vient d'arriver (la page, un ordre) : l'attente repart de zéro. */
    fun reveille(maintenant: Long) { avant = null; depuis = maintenant }

    /** Vrai : à éteindre. [enMain] : un morceau est là, en lecture ou en pause. */
    fun eteint(page: Boolean, enMain: Boolean, joue: Boolean, maintenant: Long): Boolean {
        val e = Triple(page, enMain, joue)
        if (e != avant) { if (avant != null) depuis = maintenant; avant = e }
        return !page && !joue && maintenant - depuis >= if (enMain) PAUSE_MS else VIDE_MS
    }

    companion object {
        const val PAUSE_MS = 30 * 60_000L
        const val VIDE_MS = 5 * 60_000L
    }
}

/** Ce que l'arrivée fait faire. */
sealed interface GesteArrivee {
    data object Attend : GesteArrivee
    data class Propose(val e: EnceintePartout) : GesteArrivee
    data class Prend(val e: EnceintePartout) : GesteArrivee
    /** Ce qui était proposé ne vaut plus. */
    data object Retire : GesteArrivee
}

/**
 * L'autoradio en montant : une fois par trajet, la musique qui joue ailleurs est proposée, ou prise. Un trajet commence
 * à la première connexion, ou après dix minutes sans elle. Passé [FENETRE_MS], une musique lancée ailleurs est laissée en paix.
 * [dejaA] : la dernière heure en ligne d'un trajet où tout a déjà été dit, quand l'application renaît en route.
 */
class ArriveeAutoradio(dejaA: Long? = null) {
    private var debut: Long? = dejaA
    private var enLigne = dejaA ?: 0L
    private var faite = dejaA != null
    /** À garder pour [dejaA] ; null : ce trajet a encore quelque chose à dire. */
    val gardeA: Long? get() = enLigne.takeIf { faite }
    private var montreeA: Long? = null

    /** À chaque battement ; vrai : lire où joue la musique, puis donner la réponse à [lu]. */
    fun tic(connecte: Boolean, maintenant: Long): Boolean {
        if (!connecte) return montreeA != null
        if (debut == null || maintenant - enLigne > PAUSE_MS) { debut = maintenant; faite = false; montreeA = null }
        enLigne = maintenant
        return montreeA != null || !faite && maintenant - debut!! <= FENETRE_MS
    }

    /** [v] null : pas de réponse. */
    fun lu(v: VuePartout?, maintenant: Long): GesteArrivee {
        val m = montreeA
        val e = v?.proposer
        if (m != null) {
            if (maintenant - m > MONTREE_MS || v != null && (e == null || v.suite == SuiteMusique.Jamais)) { montreeA = null; return GesteArrivee.Retire }
            return e?.let { GesteArrivee.Propose(it) } ?: GesteArrivee.Attend
        }
        if (faite || e == null || debut == null) return GesteArrivee.Attend
        faite = true
        return when (v.suite) {
            SuiteMusique.Proposer -> { montreeA = maintenant; GesteArrivee.Propose(e) }
            SuiteMusique.Auto -> GesteArrivee.Prend(e)
            SuiteMusique.Jamais -> GesteArrivee.Attend
        }
    }

    /** « Continuer ici » ou « Plus tard » : plus rien avant le prochain trajet. */
    fun repondu() { faite = true; montreeA = null }

    companion object {
        const val PAUSE_MS = 10 * 60_000L
        const val FENETRE_MS = 3 * 60_000L
        const val MONTREE_MS = 45_000L
    }
}

/**
 * Le téléphone qui entre dans la voiture : la même chose, vue de sa poche. L'autoradio passe d'abord : en mode « auto », le
 * téléphone ne déplace la musique que s'il ne l'a pas prise au bout de [RELAIS_MS] ; et rien n'est fait tant qu'il n'écoute pas.
 */
class PassageVoiture {
    private var dedans = false
    private var entree = 0L
    private var sorti: Long? = null
    private var faite = false
    private var montreeA: Long? = null
    private var presentA: Long? = null

    /** Dans la voiture ou non ; une coupure de quelques minutes est le même trajet. Vrai : à suivre. */
    fun voiture(oui: Boolean, maintenant: Long): Boolean {
        if (oui && !dedans) {
            if (sorti.let { it == null || maintenant - it > PAUSE_MS }) { faite = false; entree = maintenant; presentA = null }
            montreeA = null
        }
        if (!oui && dedans) sorti = maintenant
        dedans = oui
        return suit(maintenant)
    }

    /** Il reste quelque chose à faire ce trajet-ci. */
    fun suit(maintenant: Long): Boolean = dedans && (montreeA != null || !faite && maintenant - entree <= FENETRE_MS)

    /** [enMain] : une musique en pause au téléphone vaut aussi (les écouteurs qu'on vient de retirer l'ont arrêtée). */
    fun lu(v: VuePartout?, enMain: Boolean, maintenant: Long): GesteArrivee {
        if (!dedans) return if (montreeA != null) { montreeA = null; GesteArrivee.Retire } else GesteArrivee.Attend
        val e = v?.joue?.takeIf { it.genre != GenreEnceinte.Voiture && (it.etat == EtatLecture.Lecture || enMain && it.genre == GenreEnceinte.Telephone && it.etat == EtatLecture.Pause) }
        val m = montreeA
        if (m != null) {
            if (maintenant - m > MONTREE_MS || v != null && e == null) { montreeA = null; return GesteArrivee.Retire }
            return GesteArrivee.Attend
        }
        if (faite || v == null) return GesteArrivee.Attend
        // La musique y est déjà : l'autoradio l'a prise, ou elle n'en était pas partie.
        if (v.suite == SuiteMusique.Jamais || v.joue?.let { it.genre == GenreEnceinte.Voiture && it.etat == EtatLecture.Lecture } == true) { faite = true; return GesteArrivee.Attend }
        if (v.enceintes.none { it.genre == GenreEnceinte.Voiture && it.present }) { presentA = null; return GesteArrivee.Attend }
        val present = presentA ?: maintenant.also { presentA = it }
        if (e == null) return GesteArrivee.Attend
        return when (v.suite) {
            SuiteMusique.Proposer -> { faite = true; montreeA = maintenant; GesteArrivee.Propose(e) }
            else -> if (maintenant - present < RELAIS_MS) GesteArrivee.Attend else { faite = true; GesteArrivee.Prend(e) }
        }
    }

    fun repondu() { faite = true; montreeA = null }

    companion object {
        const val PAUSE_MS = 5 * 60_000L
        const val FENETRE_MS = 10 * 60_000L
        const val MONTREE_MS = 5 * 60_000L
        const val RELAIS_MS = 20_000L
    }
}
