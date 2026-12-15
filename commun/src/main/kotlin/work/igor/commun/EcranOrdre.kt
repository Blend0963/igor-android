package work.igor.commun

/**
 * L'ordre « ecran » du cœur : allumer, éteindre (la maison dort), ou la veille du bouton « Éteindre l'écran »
 * (le voile seul, sans dire que la maison dort). Ce qu'en fait l'appareil : [VeilleEcran].
 */
enum class EcranOrdre(val valeur: String) {
    ALLUME("on"), ETEINT("off"), VEILLE("veille");

    companion object { fun lis(v: String?): EcranOrdre? = entries.firstOrNull { it.valeur == v } }
}
