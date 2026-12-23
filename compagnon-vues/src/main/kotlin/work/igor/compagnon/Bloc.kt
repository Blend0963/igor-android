package work.igor.compagnon

/** Les pictogrammes au trait des deux applications. */
enum class Picto(internal val dessin: Int) {
    Igor(R.drawable.picto_igor), Bluetooth(R.drawable.picto_bluetooth), Montre(R.drawable.picto_montre),
    Voiture(R.drawable.picto_voiture), Proximite(R.drawable.picto_proximite), Eclair(R.drawable.picto_eclair),
    Synchro(R.drawable.picto_synchro), Coeur(R.drawable.picto_coeur),
}

/** Une ligne d'état : ce que c'est, sa valeur, et si tout va bien (sinon la valeur est en ambre). */
data class Ligne(val nom: String, val valeur: String, val bien: Boolean = true, val picto: Picto? = null, val fait: Boolean = false)

/** Un petit chiffre dans sa carte : « Batterie 68 % ». [jauge] de 0 à 100. */
data class Chiffre(val titre: String, val valeur: String, val unite: String? = null, val note: String? = null, val jauge: Int? = null, val bien: Boolean = true)

enum class Genre { Principal, Simple, Discret }

/**
 * Ce qu'un écran montre, de haut en bas (croquis 185). Des données seules : l'écran se décrit et s'essaie sans Android,
 * et [PageCompagnon] ne redessine que les blocs qui ont changé.
 */
sealed interface Bloc {
    data class Tete(val titre: String, val etat: String, val bien: Boolean, val picto: Picto) : Bloc
    data class Texte(val texte: String, val alerte: Boolean = false) : Bloc
    data class Intertitre(val texte: String) : Bloc
    data class Etats(val lignes: List<Ligne>) : Bloc
    data class Chiffres(val chiffres: List<Chiffre>) : Bloc
    /** [bpm] : null, on attend et [attente] dit quoi. */
    data class Pouls(val bpm: Int?, val attente: String, val note: String) : Bloc
    /** [geste] : le nom rendu à [PageCompagnon] quand on appuie. */
    data class Bouton(val texte: String, val geste: String, val genre: Genre = Genre.Simple, val picto: Picto? = null) : Bloc
}
