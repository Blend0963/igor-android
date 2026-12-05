package work.igor.telephone.coeur

import work.igor.commun.coeur.Categories
import work.igor.commun.coeur.ClientMemoire
import work.igor.commun.coeur.Fait
import work.igor.commun.coeur.MemoireVue

/* La mémoire dans l'application (croquis 71, écrans 16 à 21) : l'état pur. */

sealed interface FeuilleMemoire {
    data class Ajouter(val texte: String, val categorie: String) : FeuilleMemoire
    data class Corriger(val id: String, val texte: String, val categorie: String) : FeuilleMemoire
    /** Effacer un fait : « effacer aussi le message d'origine » coché par défaut (choix du 5 décembre). */
    data class Effacer(val id: String, val message: Boolean) : FeuilleMemoire
    /** Tout effacer : [jeton] null à l'étape 1 ; à l'étape 2, le mot à taper. */
    data class ToutEffacer(val nombre: Int, val jeton: String?, val mot: String) : FeuilleMemoire {
        val pret: Boolean get() = jeton != null && mot == ClientMemoire.MOT
        override fun toString() = "ToutEffacer($nombre, étape ${if (jeton == null) 1 else 2}, mot=$mot)"
    }
    data object Oublies : FeuilleMemoire
}

data class MemoireEtat(
    val vue: MemoireVue? = null,
    val probleme: String? = null,
    val recherche: String = "",
    /** La catégorie choisie (pastille), ou toutes. */
    val categorie: String? = null,
    /** Le fait ouvert en plein écran. */
    val ouvert: String? = null,
    val feuille: FeuilleMemoire? = null,
    val dit: String? = null,
    val occupe: Boolean = false,
) {
    fun fait(id: String): Fait? = vue?.faits?.firstOrNull { it.id == id }

    fun comptes(): Map<String, Int> = (vue?.faits ?: emptyList()).groupingBy { it.categorie }.eachCount()

    /** Par catégorie, dans l'ordre des six ; la recherche et la pastille appliquées. */
    fun groupes(): List<Pair<String, List<Fait>>> {
        val q = recherche.trim().lowercase()
        val l = (vue?.faits ?: emptyList()).filter { (categorie == null || it.categorie == categorie) && (q.isEmpty() || it.texte.lowercase().contains(q)) }
        val g = l.groupBy { it.categorie }
        return (Categories.TOUTES + g.keys.filter { it !in Categories.TOUTES }).mapNotNull { c -> g[c]?.let { c to it } }
    }

    fun ajouter() = copy(feuille = FeuilleMemoire.Ajouter("", "preference"), dit = null)
    fun corriger(id: String) = fait(id)?.let { copy(feuille = FeuilleMemoire.Corriger(id, it.texte, it.categorie.takeIf { c -> c in Categories.TOUTES } ?: "preference"), dit = null) } ?: this
    fun effacer(id: String) = copy(feuille = FeuilleMemoire.Effacer(id, message = true), dit = null)
    fun toutEffacer(nombre: Int) = copy(feuille = FeuilleMemoire.ToutEffacer(nombre, null, ""), dit = null)

    /** Un fait parti : la liste suit sans relire. */
    /** Un fait corrigé : il prend le nouvel identifiant rendu par le site (Shodh ne modifie pas, il remplace). */
    fun corrige(ancien: String, nouvel: String, texte: String, categorie: String) = copy(
        vue = vue?.copy(faits = vue.faits.map { if (it.id == ancien) it.copy(id = nouvel, texte = texte.trim(), categorie = categorie) else it }),
        ouvert = if (ouvert == ancien) nouvel else ouvert, feuille = null,
    )

    fun sans(id: String) = copy(vue = vue?.copy(faits = vue.faits.filterNot { it.id == id }), ouvert = if (ouvert == id) null else ouvert, feuille = null)
}
