package work.igor.voiture.can

/** Ce qu'Igor fait d'une fenêtre qui s'ouvre. */
sealed interface ActionVolant {
    data object Aucune : ActionVolant
    /** La page du téléphone du fabricant se ferme et Igor écoute ; [dansIgor] faux : l'écran d'avant n'est pas à lui. */
    data class Ecoute(val dansIgor: Boolean) : ActionVolant
    /** La page des consommations : à couvrir si ses textes sont bien ceux de l'ordinateur de bord. */
    data object Bord : ActionVolant
}

/**
 * Les deux boutons du volant. L'autoradio ne donne pas leurs touches : ils se reconnaissent à la page que chacun ouvre.
 * La même page ouverte du doigt (depuis Igor ou l'écran d'accueil du fabricant) reste ce qu'elle est.
 */
class SuiviVolant(private val igor: String, accueils: Set<String>) {
    private val accueils = accueils - igor
    /** La dernière application devant, hors des deux pages du fabricant. */
    var avant: String? = null
        private set
    private var attendu: Pair<String, Long>? = null

    /** Igor ouvre lui-même cette application, à la demande. */
    fun ouvre(paquet: String, a: Long) { attendu = paquet to a }

    fun fenetre(paquet: String, classe: String, a: Long, appel: Boolean): ActionVolant {
        if (paquet in IGNORES || classe.startsWith("android.widget.") || classe.startsWith("android.app.") || classe.contains("inputmethod", true)) return ActionVolant.Aucune
        // Le volet de la voix et les pages posées par Igor ne sont pas l'écran d'avant.
        if (paquet == igor && (classe.endsWith(".AskActivity") || classe.startsWith("androidx."))) return ActionVolant.Aucune
        if (paquet != TELEPHONE && paquet != BOITIER) { avant = paquet; attendu = null; return ActionVolant.Aucune }
        if (attendu?.let { it.first == paquet && a - it.second in 0..ATTENTE_MS } == true) { avant = paquet; attendu = null; return ActionVolant.Aucune }
        val p = avant
        // Déjà dessus, venu de l'accueil du fabricant, ou rien de connu : un doigt, pas le volant.
        if (p == null || p == paquet || p in accueils) { avant = paquet; return ActionVolant.Aucune }
        if (paquet == BOITIER) return ActionVolant.Bord
        return if (appel) ActionVolant.Aucune else ActionVolant.Ecoute(p == igor)
    }

    companion object {
        /** Ce que le test du 2 janvier a montré : le premier bouton ouvre le téléphone, le second le boîtier CAN. */
        const val TELEPHONE = "com.autochips.bluetooth"
        const val BOITIER = "com.hcn.autocan"
        const val ATTENTE_MS = 4_000L
        private val IGNORES = setOf("com.android.systemui", "android")
    }
}

/** Le retour automatique : ouvert par le volant, l'ordinateur de bord s'en va après [DUREE_MS] sans toucher ; ouvert du doigt, il reste. */
class RetourBord(val volantOuvert: Boolean, ouvert: Long) {
    private var depuis = ouvert
    fun touche(a: Long) { depuis = a }
    fun fini(a: Long): Boolean = volantOuvert && a - depuis >= DUREE_MS
    companion object { const val DUREE_MS = 15_000L }
}
