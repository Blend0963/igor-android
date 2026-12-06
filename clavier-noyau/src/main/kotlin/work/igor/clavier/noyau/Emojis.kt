package work.igor.clavier.noyau

/*
 * Croquis 73 (ajout du 6 décembre) — la recherche d'émojis, HORS LIGNE. En tapant un mot, le clavier propose les
 * émojis qui correspondent (barre de suggestions), et un champ de recherche dans le panneau des émojis cherche de
 * même. Les noms viennent d'une table française embarquée (données Unicode CLDR, libres) : `emojis-fr.txt` dans les
 * ressources du module, une ligne par émoji « emoji⟶nom⟶mots-clés ». Aucun réseau, aucun apprentissage.
 *
 * La table livrée ici est un sous-ensemble courant, rangé par catégorie ; elle se remplace par la table CLDR
 * complète (même format) sans toucher au code. La recherche est pure et s'essaie sur la JVM.
 */

/** Un émoji et son nom français, tels que montrés dans le panneau et la barre de suggestions. */
data class Emoji(val symbole: String, val nom: String, val motsCles: List<String>, val categorie: String)

object Emojis {
    /** Au plus tant d'émojis dans la barre de suggestions pendant la frappe. */
    const val MAX_SUGGESTIONS = 6

    /** Enlève accents et casse, pour comparer « café » et « cafe ». */
    fun normalise(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s.lowercase()) sb.append(
            when (c) {
                'à', 'â', 'ä', 'á', 'ã' -> 'a'; 'ç' -> 'c'; 'é', 'è', 'ê', 'ë' -> 'e'
                'î', 'ï', 'í', 'ì' -> 'i'; 'ô', 'ö', 'ó', 'ò', 'õ' -> 'o'
                'ù', 'û', 'ü', 'ú' -> 'u'; 'ÿ' -> 'y'; 'œ' -> 'o'; 'æ' -> 'a'
                else -> c
            }
        )
        return sb.toString()
    }

    private fun tokens(e: Emoji): List<String> = (e.nom.split(' ', '\'', '-', ',') + e.motsCles).map { normalise(it) }.filter { it.isNotEmpty() }

    /**
     * Les émojis qui correspondent à [requete], du meilleur au moins bon, au plus [max]. La requête est le mot en
     * cours de frappe, ou le texte du champ de recherche. Vide : rien. Un mot qui est le DÉBUT d'un jeton compte
     * plus qu'un simple fragment ; un nom entier qui commence par la requête passe devant.
     */
    fun cherche(requete: String, table: List<Emoji> = TABLE, max: Int = MAX_SUGGESTIONS): List<Emoji> {
        val q = normalise(requete.trim())
        if (q.isEmpty()) return emptyList()
        data class Note(val e: Emoji, val score: Int)
        val notes = ArrayList<Note>()
        for (e in table) {
            val toks = tokens(e)
            val nomN = normalise(e.nom)
            var score = when {
                nomN == q -> 100
                nomN.startsWith("$q ") || nomN.startsWith("$q'") -> 80
                toks.any { it == q } -> 70
                toks.any { it.startsWith(q) } -> 50
                nomN.contains(q) -> 30
                toks.any { it.contains(q) } -> 20
                else -> 0
            }
            if (score == 0) continue
            // Un nom plus court, plus proche de la requête, passe devant à score égal.
            score = score * 100 - nomN.length
            notes += Note(e, score)
        }
        return notes.sortedByDescending { it.score }.take(max).map { it.e }
    }

    /** Les catégories, dans l'ordre d'affichage du panneau. */
    fun categories(table: List<Emoji> = TABLE): List<String> = table.map { it.categorie }.distinct()

    /** La table embarquée, lue une fois depuis la ressource. */
    val TABLE: List<Emoji> by lazy { charge() }

    private fun charge(): List<Emoji> {
        val flux = Emojis::class.java.getResourceAsStream("/emojis-fr.txt") ?: return emptyList()
        return flux.bufferedReader(Charsets.UTF_8).useLines { lignes ->
            lignes.map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .mapNotNull { ligne ->
                    val p = ligne.split('\t')
                    if (p.size < 4) null
                    else Emoji(p[0], p[1], p[2].split(',').map { it.trim() }.filter { it.isNotEmpty() }, p[3])
                }
                .toList()
        }
    }
}
