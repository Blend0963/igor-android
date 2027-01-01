package work.igor.voiture.can

/** Une fenêtre d'une autre application, vue pendant le test. [changements] : combien de fois ses textes ont changé. */
data class FenetreVue(val paquet: String, val classe: String, val textes: List<String>, val changements: Int = 0, /** Ce que l'application laisse ouvert ; null : invisible pour Igor. */ val acces: List<String>? = null) {
    /** Combien de ses textes parlent de l'ordinateur de bord. */
    val indices: Int get() = textes.count { MOTS.containsMatchIn(it) }
    /** Un compteur de vitesse ne suffit pas : il faut une consommation ou un trajet. */
    val parlante: Boolean get() = indices >= 2 && textes.any { FORTS.containsMatchIn(it) }

    private companion object {
        val FORTS = Regex("""l/100|\bfuel\b|\bconso|mileage|\btrip ?\d|autonomie""", RegexOption.IGNORE_CASE)
        val MOTS = Regex("""l/100|km/h|\bkm\b|\bfuel\b|\bconso|mileage|\btrip ?\d|\bspeed\b|\bdistance|autonomie""", RegexOption.IGNORE_CASE)
    }
}

enum class EtapeCan { Autorisation, Ecoute, Fini }
enum class VerdictCan { Lisible, AutreTexte, SansTexte, Aucune }

/** Ce que la page « Tester le boîtier CAN » montre. [fenetre] : la plus parlante ; [autres] : le nom des autres applications vues. */
data class EssaiCanVu(
    val etape: EtapeCan, val appareil: String, val fenetre: FenetreVue? = null, val autres: List<String> = emptyList(), val touches: List<String> = emptyList(),
) {
    val verdict: VerdictCan
        get() = when {
            fenetre == null -> VerdictCan.Aucune
            fenetre.parlante -> VerdictCan.Lisible
            fenetre.textes.isNotEmpty() -> VerdictCan.AutreTexte
            else -> VerdictCan.SansTexte
        }
}

/**
 * Le test du boîtier CAN : ce que les fenêtres des autres applications montrent pendant que la personne ouvre
 * l'ordinateur de bord du fabricant. Lecture seule, en mémoire vive, borné ; les textes d'une seule fenêtre sont montrés.
 */
class ReleveCan(private val appareil: String, private val ignores: Set<String>, private val accueils: Set<String> = emptySet()) {
    private val fenetres = LinkedHashMap<String, FenetreVue>()
    private val touches = LinkedHashSet<String>()

    /** Une lecture ; les fenêtres visibles ensemble se donnent de celle du dessous à celle du dessus. */
    fun voit(paquet: String, classe: String, textes: List<String>) {
        if (paquet in ignores) return
        val propres = textes.map { it.trim().replace(Regex("\\s+"), " ").take(LONGUEUR) }.filter { it.isNotEmpty() }.take(TEXTES)
        val avant = fenetres.remove(paquet)
        val nouvelle = FenetreVue(paquet, classe.ifEmpty { avant?.classe.orEmpty() }, propres, avant?.changements ?: 0)
        // La fenêtre qui se ferme ou charge ne doit pas effacer ce qui a déjà été lu.
        fenetres[paquet] = when {
            avant == null -> nouvelle
            nouvelle.indices < avant.indices || propres.isEmpty() -> avant
            propres != avant.textes -> nouvelle.copy(changements = avant.changements + 1)
            else -> nouvelle
        }
        while (fenetres.size > FENETRES) fenetres.remove(fenetres.keys.firstOrNull { it != choisie()?.paquet } ?: break)
    }

    fun touche(nom: String) { if (touches.size < TOUCHES) touches += nom }

    private fun choisie(): FenetreVue? {
        val l = fenetres.values.toList()
        return l.filter { it.parlante }.maxByOrNull { it.indices } ?: l.lastOrNull { it.paquet != SYSTEME && it.paquet !in accueils } ?: l.lastOrNull { it.paquet != SYSTEME }
    }

    /** L'ordinateur de bord a été lu : le retour dans Igor finit le test. */
    val concluant: Boolean get() = choisie()?.parlante == true
    /** Une vraie application a été vue (pas seulement l'écran d'accueil). */
    val vue: Boolean get() = choisie()?.let { it.paquet !in accueils } == true
    val paquet: String? get() = choisie()?.paquet

    fun vu(etape: EtapeCan, acces: List<String>? = null): EssaiCanVu {
        val c = choisie()
        return EssaiCanVu(etape, appareil, c?.copy(acces = acces?.take(ACCES)), fenetres.keys.filter { it != c?.paquet }, touches.toList())
    }

    companion object {
        const val TEXTES = 40
        const val LONGUEUR = 48
        private const val FENETRES = 6
        private const val TOUCHES = 6
        private const val ACCES = 6
        private const val SYSTEME = "com.android.systemui"
    }
}
