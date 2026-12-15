package work.igor.commun

/** L'ordre « ecran » du cœur : allumer, éteindre (la maison dort), ou la veille du bouton (le toucher rallume pour de bon). */
enum class EcranOrdre(val valeur: String) {
    ALLUME("on"), ETEINT("off"), VEILLE("veille");

    companion object { fun lis(v: String?): EcranOrdre? = entries.firstOrNull { it.valeur == v } }
}

/**
 * La veille de la tablette (lot 2, point 7), pure : l'écran reste allumé tant que la maison est éveillée, et pendant
 * [delaiMs] après le dernier toucher quand elle dort. Ensuite, l'application retire FLAG_KEEP_SCREEN_ON (Android
 * éteint selon son propre délai) et tente `lockNow()` si l'administration de l'appareil est accordée.
 * Sans ordre reçu, la maison est tenue pour éveillée (comme avant).
 */
class VeilleTablette(private val delaiMs: Long = DELAI_MS) {
    @Volatile var maisonEveillee = true
        private set
    @Volatile private var douce = false
    @Volatile private var dernierContact: Long? = null

    @Synchronized fun ordre(o: EcranOrdre, maintenant: Long) {
        when (o) {
            EcranOrdre.ALLUME -> { maisonEveillee = true; douce = false; dernierContact = maintenant }
            EcranOrdre.ETEINT -> { maisonEveillee = false; douce = false }
            // Le bouton « Éteindre l'écran » : éteint tout de suite, quel que soit le dernier toucher.
            EcranOrdre.VEILLE -> { maisonEveillee = false; douce = true; dernierContact = null }
        }
    }

    /** Un toucher de l'écran. Après la veille du bouton, il rallume pour de bon. */
    @Synchronized fun contact(maintenant: Long) {
        dernierContact = maintenant
        if (douce) { douce = false; maisonEveillee = true }
    }

    fun garderAllume(maintenant: Long): Boolean {
        if (maisonEveillee) return true
        val c = dernierContact ?: return false
        return maintenant - c < delaiMs
    }

    /** Dans combien de temps revoir la question ; null : rien à attendre (maison éveillée ou écran déjà rendu). */
    fun prochainExamen(maintenant: Long): Long? {
        if (maisonEveillee) return null
        val c = dernierContact ?: return null
        return (c + delaiMs - maintenant).takeIf { it > 0 }
    }

    companion object { const val DELAI_MS = 5 * 60_000L }
}
