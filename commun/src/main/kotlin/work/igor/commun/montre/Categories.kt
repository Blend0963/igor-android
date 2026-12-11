package work.igor.commun.montre

/**
 * Le nom et la catégorie d'une séance (demande 9 du 10 décembre 2026) : la personne renomme une séance et la range
 * dans une catégorie ; le site les garde (`POST montre/seance/<id>/nom`, site/montre-etiquettes.ts) et les rend dans
 * chaque résumé. Les mêmes règles qu'au site : une liste courte et fixe, la catégorie du sport de la montre par
 * défaut ; un nom sans invisibles, 60 caractères au plus, vide = aucun nom (le titre redevient celui du sport).
 */
enum class Categorie(val cle: String, val nom: String) {
    Course("course", "Course"),
    Velo("velo", "Vélo"),
    Randonnee("randonnee", "Randonnée"),
    Marche("marche", "Marche"),
    Natation("natation", "Natation"),
    Musculation("musculation", "Musculation"),
    Autre("autre", "Autre"),
    ;

    companion object {
        /** Le plus long nom gardé (en caractères, comme le site). */
        const val NOM_MAX = 60

        fun de(cle: String?): Categorie? = entries.firstOrNull { it.cle == cle }

        /** La catégorie par défaut, d'après le sport de la montre (Contrat.SPORTS). */
        fun deSport(sport: String): Categorie = when (sport) {
            "course", "trail" -> Course
            "velo", "vtt" -> Velo
            "randonnee" -> Randonnee
            "marche" -> Marche
            "natation" -> Natation
            "salle" -> Musculation
            else -> Autre
        }

        /** Contrôles, invisibles et marques de sens (la classe HIDDEN du site). */
        private val CACHES = Regex("[\\u0000-\\u0008\\u000B-\\u001F\\u007F-\\u009F\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]")

        /** Le nom nettoyé comme au site, ou null s'il n'en reste rien. Jamais coupé au milieu d'un émoji. */
        fun nettoyerNom(v: String?): String? {
            if (v == null) return null
            val net = v.replace(Regex("[\\r\\n\\t]"), " ").replace(CACHES, "").replace(Regex("\\s+"), " ").trim()
            if (net.isEmpty()) return null
            val n = net.codePointCount(0, net.length)
            val coupe = if (n <= NOM_MAX) net else net.substring(0, net.offsetByCodePoints(0, NOM_MAX))
            return coupe.trim().ifEmpty { null }
        }
    }
}

/** Le titre d'une séance : le nom choisi, sinon le nom de son type (« Course à pied », « Squash », « Tactique »). */
fun SeanceResume.titre(): String = nom ?: type.nom

/** Les séances d'une catégorie ; null : toutes. */
fun List<SeanceResume>.de(categorie: Categorie?): List<SeanceResume> = if (categorie == null) this else filter { it.categorie == categorie }
