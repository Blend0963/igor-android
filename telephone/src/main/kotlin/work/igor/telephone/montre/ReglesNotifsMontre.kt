package work.igor.telephone.montre

import work.igor.commun.Privacy

/** Les règles pures des notifications envoyées à la montre (essayées sur la JVM). */
object ReglesNotifsMontre {
    /**
     * Le titre et le texte qui partent à la montre : un code à usage unique masque les deux, comme sur l'autoradio
     * (le mot est souvent dans le titre et le code dans le texte).
     */
    fun contenu(titre: String, texte: String): Pair<String, String> = Privacy.masque(titre, texte)
}

/**
 * L'appel qui sonne, tel qu'il a été relayé à la montre (la clé d'Android de sa notification). Décrocher ou raccrocher
 * depuis la montre n'agit que si un appel lui a réellement été relayé.
 */
class AppelRelaye {
    @Volatile private var cle: String? = null

    fun sonne(cle: String) { this.cle = cle }

    /** Vrai si [cle] était l'appel relayé (il est alors oublié). */
    @Synchronized fun fini(cle: String): Boolean {
        if (cle != this.cle) return false
        this.cle = null
        return true
    }

    fun peutAgir(): Boolean = cle != null
}
