package work.igor.commun.musique

/**
 * L'écoute de l'extrait envoyé au site : sa durée, son débit, le niveau sous lequel rien ne part, et les phrases que
 * l'appareil dit lui-même. Le niveau est l'amplitude la plus haute relevée pendant l'écoute (`MediaRecorder`, 0 à 32 767).
 * Les seuils sont des estimations : ils n'ont pas été mesurés sur le vrai téléphone ni sur le vrai autoradio.
 */
object EcouteMusique {
    /** Dix secondes d'écoute (la conception, § 1). */
    const val EXTRAIT_MS = 10_000
    /** AAC à 64 kb/s pour la musique (32 kb/s pour la voix) : 10 s font environ 80 Ko. */
    const val DEBIT = 64_000
    /** Le format envoyé : AAC dans MP4, celui que produit l'enregistreur d'Android. */
    const val FORMAT = "m4a"

    /** Sous ce niveau, il n'y a pas de musique à reconnaître : rien ne part. */
    const val SEUIL_TELEPHONE = 400
    /** L'autoradio a un micro plus faible, souvent loin (comme pour la voix, `Silence.PLANCHER_VOITURE`). */
    const val SEUIL_AUTORADIO = 250

    const val ECOUTE = "J'écoute la musique…"
    const val PAS_DE_MUSIQUE = "Je n'entends pas de musique."
    const val PAS_DE_MICRO = "Je n'ai pas de micro pour écouter la musique."

    fun entendue(niveauMax: Int, autoradio: Boolean): Boolean = niveauMax >= if (autoradio) SEUIL_AUTORADIO else SEUIL_TELEPHONE
}
