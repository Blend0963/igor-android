package work.igor.commun.coeur

/*
 * « Lire à voix haute » une réponse d'Igor, par la voix d'Igor (`POST /site/app/igor/tts`, 600 caractères au plus par
 * demande) : la voix saute le code, les graphiques, les liens et les tableaux (comme le panneau d'origine), dit la
 * question puis les choix d'un sondage, et dit le reste par
 * morceaux coupés entre deux phrases.
 */
object LireAVoixHaute {
    const val MAX = 600

    private val BLOC_CODE = Regex("```[\\s\\S]*?(```|$)")
    private val CODE = Regex("`[^`\\n]*`")
    private val LIEN = Regex("!?\\[([^\\]]*)]\\([^)]*\\)")
    private val ADRESSE = Regex("https?://\\S+")
    private val MARQUES = Regex("[*_#>~]+")

    /** Les morceaux à dire, dans l'ordre ; vide s'il n'y a rien à dire. */
    fun morceaux(texte: String): List<String> {
        val lignes = lignes(texte)
        // Une ligne sans ponctuation (un titre, un point de liste) finit sa phrase, sauf la dernière.
        val phrase = lignes.mapIndexed { i, l -> if (i == lignes.lastIndex || l.last() in ".!?…:;") l else "$l." }.joinToString(" ")
        if (phrase.isBlank()) return emptyList()
        return decoupe(phrase)
    }

    /** Les lignes à dire ou à montrer : sans code, liens, adresses, tableaux ni marques. */
    private fun lignes(texte: String): List<String> {
        // Un sondage dit sa question puis ses choix ; un graphique, du code, se tait (croquis 77).
        val sans = RenduFil.pourLaVoix(texte).replace(BLOC_CODE, "\n")
        return sans.lines().mapNotNull { l ->
            val t = l.trim()
            if (t.startsWith("|")) return@mapNotNull null
            t.replace(LIEN, "$1").replace(ADRESSE, "").replace(CODE, "").replace(MARQUES, "")
                .replace(Regex("^[-+] "), "").replace(Regex("\\s+"), " ").trim().replace(Regex(" ([.,;:!?])$"), "$1")
                .takeIf { it.isNotEmpty() }
        }
    }

    private val MARKDOWN = Regex("\\*\\*|\\||(^|\\n)\\s*#")

    /**
     * La réponse telle que l'assistant vocal la montre : si elle porte encore des marques Markdown (`**`, `|`, `#` en
     * tête de ligne), elles sont retirées comme pour la voix (sans tableau), ligne à ligne ; sinon elle est montrée telle
     * quelle. Un filet de sécurité : le cœur répond déjà sans mise en forme quand la question porte `voix`.
     */
    fun affiche(texte: String): String = if (MARKDOWN.containsMatchIn(texte)) lignes(texte).joinToString("\n") else texte

    private fun decoupe(t: String): List<String> {
        val phrases = Regex("(?<=[.!?…])\\s+").split(t).filter { it.isNotBlank() }
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        fun pousse() { if (cur.isNotEmpty()) { out += cur.toString(); cur.setLength(0) } }
        for (p in phrases) {
            if (p.length > MAX) {
                pousse()
                // Une phrase trop longue : coupée sur une espace.
                var reste = p
                while (reste.length > MAX) {
                    val i = reste.lastIndexOf(' ', MAX).takeIf { it > 0 } ?: MAX
                    out += reste.substring(0, i).trim()
                    reste = reste.substring(i).trim()
                }
                if (reste.isNotEmpty()) cur.append(reste)
                continue
            }
            if (cur.isNotEmpty() && cur.length + 1 + p.length > MAX) pousse()
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(p)
        }
        pousse()
        return out
    }
}
