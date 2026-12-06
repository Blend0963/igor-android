package work.igor.clavier.noyau

/*
 * Croquis 73 — « en roulant ». Au-delà d'un seuil de vitesse, pas de frappe libre : la voix d'Igor et trois
 * propositions, à un toucher. Mêmes seuils que l'écran Chercher de l'autoradio (`ReglesChercher`) : on bascule
 * au-dessus de 5 km/h, le clavier ne revient qu'à 3 km/h (pas de va-et-vient). Vitesse inconnue : on garde l'état
 * précédent. La vitesse vient de l'application Igor (OBD, sinon GPS) ; le clavier ne la mesure pas lui-même.
 *
 * Cette règle ne vaut que sur l'autoradio : un téléphone n'a pas de vitesse qui l'empêche de taper.
 */

enum class Saisie { Clavier, Voix }

object ReglesVitesse {
    const val CLAVIER_MAX_KMH = 5.0
    const val RETOUR_CLAVIER_KMH = 3.0

    /**
     * Clavier ou voix, selon la vitesse. [avant] est l'état d'avant (hystérésis). Une vitesse nulle, négative ou non
     * finie, ou `null`, garde [avant] (et le clavier au départ, comme l'original).
     */
    fun saisie(avant: Saisie, vitesseKmh: Double?): Saisie {
        val v = vitesseKmh?.takeIf { it.isFinite() } ?: return avant
        return when (avant) {
            Saisie.Clavier -> if (v > CLAVIER_MAX_KMH) Saisie.Voix else Saisie.Clavier
            Saisie.Voix -> if (v <= RETOUR_CLAVIER_KMH) Saisie.Clavier else Saisie.Voix
        }
    }

    /** Sur le téléphone, jamais de bascule : on tape toujours. */
    fun saisiePourGabarit(gabarit: Gabarit, avant: Saisie, vitesseKmh: Double?): Saisie =
        if (gabarit == Gabarit.Autoradio) saisie(avant, vitesseKmh) else Saisie.Clavier
}
