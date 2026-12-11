package work.igor.commun.montre

import work.igor.connect.contrat.Diagnostic
import work.igor.connect.contrat.FichierMontre

/**
 * Le diagnostic de la montre (message `Diagnostic` de Connect) mis en texte, pour l'écran « Diagnostic de la montre »
 * et son bouton « Copier » : ce que l'utilisateur collera après son premier essai sur la vraie montre. Rien de
 * personnel : la montre n'annonce ni nom de fichier, ni date, ni position, et rien d'autre n'est ajouté que son nom
 * et la version de son micrologiciel.
 */
object TexteDiagnostic {
    const val TEXTE_MAX = 200
    private val INVISIBLES = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]")

    /** Les types FIT connus (sous-type du répertoire, quand le type est 128). */
    private val TYPES = mapOf(
        1 to "appareil", 2 to "réglages", 3 to "profil sportif", 4 to "activité", 5 to "entraînement", 6 to "parcours",
        7 to "programmes", 9 to "poids", 10 to "totaux", 11 to "objectifs", 14 to "pression", 15 to "suivi (ancien)",
        20 to "résumé d'activité", 28 to "suivi (ancien)", 32 to "suivi", 34 to "segment", 35 to "liste de segments",
        44 to "METRICS", 49 to "sommeil", 58 to "dernière mesure", 68 to "HRV", 70 to "HSA", 73 to "rapport",
    )

    /** Les bornes de l'écran : listes de [Diagnostic.MAX] au plus, textes sans caractère de contrôle, [TEXTE_MAX] au plus. */
    fun borne(d: Diagnostic): Diagnostic = d.copy(
        protocole = d.protocole?.takeIf { it in 1..2 },
        capacites = d.capacites.take(Diagnostic.MAX).map(::propre),
        fichiers = d.fichiers.take(Diagnostic.MAX),
        inconnus = d.inconnus.take(Diagnostic.MAX),
        agps = d.agps.take(Diagnostic.MAX).map(::propre),
    )

    fun propre(t: String): String = t.replace(INVISIBLES, " ").trim().take(TEXTE_MAX)

    fun fichier(f: FichierMontre): String {
        val nom = if (f.type == 128) TYPES[f.sousType]?.let { " ($it)" } ?: "" else ""
        return "${f.type}/${f.sousType}$nom : ${Formats.entier(f.taille.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt())} octets" +
            if (f.archive) ", archivé" else ""
    }

    fun texte(brut: Diagnostic, micrologiciel: String?, nom: String?): String {
        val d = borne(brut)
        return buildString {
            appendLine("Diagnostic de la montre (Igor Connect)")
            nom?.let { appendLine("Montre : ${propre(it)}") }
            appendLine("Protocole : ${d.protocole?.let { "V$it" } ?: "inconnu"}")
            appendLine("Micrologiciel : ${micrologiciel?.let(::propre) ?: "inconnu"}")
            appendLine("Capacités annoncées (${d.capacites.size}) : ${d.capacites.joinToString(", ").ifEmpty { "aucune" }}")
            appendLine("Fichiers de la montre (${d.fichiers.size}) :" + if (d.fichiers.isEmpty()) " aucun" else "")
            d.fichiers.forEach { appendLine("  ${fichier(it)}") }
            appendLine("Messages FIT inconnus : ${d.inconnus.joinToString(", ").ifEmpty { "aucun" }}")
            append("Données satellites demandées : ${d.agps.joinToString(", ").ifEmpty { "aucune" }}")
        }
    }
}
