package work.igor.voiture.ecrans.parler

/**
 * « Musique entendue » (Réglages, sur le téléphone et l'autoradio ; décision du 6 décembre 2026) : pendant une écoute,
 * le petit modèle local (YAMNet) distingue la parole de la musique. [Essai] (au départ) : il montre ce qu'il entend
 * (« musique 85 % · parole 5 % ») sans rien lancer, le temps de quelques trajets ; [Active] : 2 s de musique sans voix,
 * et Igor cherche le morceau tout seul ; [Eteinte] : rien n'est analysé (le téléphone garde alors son micro d'avant).
 * Le son analysé ne quitte jamais l'appareil ; seul l'extrait du morceau part, comme pour « C'est quoi cette chanson ? ».
 */
enum class DetectionMusique(val nom: String, val detail: String) {
    Eteinte("éteinte", "rien n'est analysé pendant l'écoute"),
    Essai("essai", "montre « parole » ou « musique » pendant l'écoute, sans rien lancer"),
    Active("allumée", "2 s de musique sans voix : Igor cherche le morceau tout seul");

    /** Le suivant, pour une ligne qu'on touche : essai → allumée → éteinte → essai. */
    fun suivant(): DetectionMusique = when (this) { Essai -> Active; Active -> Eteinte; Eteinte -> Essai }

    val analyse: Boolean get() = this != Eteinte
    val bascule: Boolean get() = this == Active

    companion object {
        val DEPART = Essai
        /** Lu de la mémoire (le nom de l'enum) ; inconnu ou absent : [DEPART]. */
        fun lit(s: String?): DetectionMusique = entries.firstOrNull { it.name == s } ?: DEPART
        const val TITRE = "Musique entendue"
    }
}
