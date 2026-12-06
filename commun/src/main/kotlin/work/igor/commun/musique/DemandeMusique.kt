package work.igor.commun.musique

import java.text.Normalizer

/*
 * « C'est quoi cette chanson ? » (conception du 6 décembre 2026, reconnaissance musicale) : c'est l'appareil qui
 * reconnaît la question, par une liste de phrases fermée, et qui fait le reste (ce qui joue, l'écoute, l'envoi au site).
 * La phrase ne part pas à Igor et n'entre pas dans le fil. La même liste existe en Python dans EAR
 * (`ear/igor_ear/music.py`) : les deux sont essayées sur le même corpus (DemandeMusiqueTest).
 */
object DemandeMusique {
    /** Les noms d'Igor, retirés en tête ou en fin de phrase (« Igor, c'est quoi cette chanson ? »). */
    val NOMS = listOf("igor", "mado")

    /** Les formules de politesse, retirées en tête ou en fin. */
    private val FORMULES = listOf("s il te plait", "s il vous plait", "dis moi")

    /** La seule fin permise en plus de la question : du remplissage. */
    private val REMPLISSAGE = listOf("ca", "la", "en ce moment", "maintenant", "a la radio", "qui passe")

    private const val CHOSE = "(cette chanson|cette musique|ce morceau|ce titre)"
    private const val GENRE = "(chanson|musique|morceau|titre)"

    /** Toute la phrase doit être l'une de ces formes (ancrées). */
    private val FORMES = Regex(
        "^(" + listOf(
            "c est quoi $CHOSE",
            "c est quoi (le titre|le nom) de $CHOSE",
            "c est quoi la (musique|chanson)",
            "(quel|quelle) est $CHOSE",
            "c est (quel|quelle) $GENRE",
            "qu est ce que c est comme $GENRE",
            "comment s appelle $CHOSE",
            "qui chante",
            "c est qui qui chante",
            "qui est ce qui chante",
            "tu (connais|reconnais) $CHOSE",
            "shazam",
        ).joinToString("|") + ")$",
    )

    /** La question de musique ? [noms] : d'autres noms donnés à Igor (ceux de la maison), en plus de [NOMS]. */
    fun est(t: String, noms: List<String> = emptyList()): Boolean {
        var s = plie(t)
        val bords = (NOMS + noms.map(::plie)).filter { it.isNotBlank() } + FORMULES
        do {
            val avant = s
            for (b in bords) s = s.removePrefix("$b ").removeSuffix(" $b")
            for (r in REMPLISSAGE) s = s.removeSuffix(" $r")
        } while (s != avant)
        return FORMES.matches(s)
    }

    /** Minuscules, accents repliés, apostrophes et ponctuation en espaces, espaces resserrés. */
    internal fun plie(t: String): String =
        Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()
            .replace(Regex("[^a-z0-9]+"), " ").trim()
}
