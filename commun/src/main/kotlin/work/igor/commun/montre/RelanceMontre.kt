package work.igor.commun.montre

/**
 * La file vers le site arrêtée par « trop de demandes » (429) repart seule, après un délai croissant : 30 s, 1 min,
 * 2 min, puis toutes les 5 min. Un envoi qui passe, ou qui s'arrête pour une autre raison, remet le compte à zéro
 * (les autres arrêts attendent un nouvel élément ou l'ouverture de la page Montre).
 */
class RelanceMontre {
    private var n = 0

    /** Le délai avant de relancer l'envoi, après un envoi qui s'est arrêté sur [arret] ; null : pas de relance. */
    @Synchronized fun apres(arret: ArretMontre?): Long? {
        if (arret != ArretMontre.TropTot) { n = 0; return null }
        return DELAIS[minOf(n, DELAIS.lastIndex)].also { n++ }
    }

    companion object {
        val DELAIS = listOf(30_000L, 60_000L, 120_000L, 300_000L)
    }
}
