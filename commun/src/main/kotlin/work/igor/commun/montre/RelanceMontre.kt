package work.igor.commun.montre

/**
 * La file vers le site arrêtée par « trop de demandes » (429) repart seule, après un délai croissant : 30 s, 1 min,
 * 2 min, puis toutes les 5 min, une heure en tout au plus. Un envoi qui passe, ou qui s'arrête pour une autre raison, remet le compte à zéro
 * (les autres arrêts attendent un nouvel élément ou l'ouverture de la page Montre).
 */
class RelanceMontre {
    private var n = 0
    private var cumul = 0L

    /**
     * Le délai avant de relancer l'envoi, après un envoi qui s'est arrêté sur [arret] ; null : pas de relance. Après
     * [PLAFOND_MS] d'attente cumulée, plus de relance : on attend un événement ([reprise]).
     */
    @Synchronized fun apres(arret: ArretMontre?): Long? {
        if (arret != ArretMontre.TropTot) { n = 0; cumul = 0; return null }
        val d = DELAIS[minOf(n, DELAIS.lastIndex)]
        if (cumul + d > PLAFOND_MS) return null
        n++; cumul += d
        return d
    }

    /** Un événement (une nouvelle donnée, l'ouverture de l'écran Montre) : les relances repartent de 30 s. */
    @Synchronized fun reprise() { n = 0; cumul = 0 }

    companion object {
        val DELAIS = listOf(30_000L, 60_000L, 120_000L, 300_000L)
        const val PLAFOND_MS = 3_600_000L
    }
}
