package work.igor.telephone.coeur

import work.igor.commun.coeur.FileNotes
import work.igor.commun.coeur.LigneNote
import work.igor.commun.coeur.LignesNote
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.SorteNote

/* Les notes dans l'application (croquis 92, planches 1 à 3) : l'état pur. */

sealed interface FeuilleNote {
    /** Une nouvelle note ou liste ; [commune] : la liste de la maison. */
    data class Nouvelle(val sorte: SorteNote, val titre: String = "", val commune: Boolean = false) : FeuilleNote
    /** « Igor et cette note » : les trois niveaux et « seulement le modèle local ». */
    data class Igor(val id: String) : FeuilleNote
    data class Menu(val id: String) : FeuilleNote
    data class Supprimer(val id: String) : FeuilleNote
    /** « Me le rappeler » : quand ([QuandNote]) ; [jour] et [heure] pour « une date ». */
    data class Rappel(val id: String, val quand: QuandNote = QuandNote.DANS_1H, val jour: java.time.LocalDate, val heure: String = "09:00") : FeuilleNote
}

/** La saisie d'une liste : 500 caractères au plus. */
const val SAISIE_MAX = 500

data class NotesEtat(
    /** La copie du téléphone (null : pas encore lue). */
    val notes: List<Note>? = null,
    val probleme: String? = null,
    /** Le site ne répond pas : la copie est montrée, les gestes attendent. */
    val horsLigne: Boolean = false,
    val file: FileNotes = FileNotes(emptyList()),
    val recherche: String = "",
    val ouverte: String? = null,
    /** Le texte en cours d'écriture de la note ouverte, sans son titre (null : lecture). */
    val edition: String? = null,
    /** Le champ « Titre » de l'écriture : vide, le titre est automatique. */
    val titreEdition: String = "",
    val saisie: String = "",
    val feuille: FeuilleNote? = null,
    val dit: String? = null,
    val occupe: Boolean = false,
    val dictee: Boolean = false,
) {
    fun note(id: String?) = id?.let { i -> notes?.firstOrNull { it.id == i } }
    val courante: Note? get() = note(ouverte)

    /** Épinglées d'abord, puis les plus récentes ; la corbeille n'est pas montrée ; la recherche porte sur le texte. */
    fun visibles(): List<Note> {
        val q = LignesNote.plier(recherche.trim())
        return (notes ?: emptyList()).filter { it.supprimee == null }
            .filter { q.isEmpty() || LignesNote.plier(it.corps).contains(q) || it.etiquettes.any { e -> LignesNote.plier(e).contains(q) } }
            .sortedWith(compareByDescending<Note> { it.epinglee }.thenByDescending { it.modifiee })
    }

    /**
     * La dictée est finie (demande 13) : le texte s'ajoute à la saisie si la note [id] est toujours ouverte (null : la liste des notes) ; rien
     * n'est ajouté à la liste sans le bouton « Ajouter ».
     */
    fun dicte(texte: String, id: String?): NotesEtat {
        val t = texte.trim()
        if (t.isEmpty() || ouverte != id) return copy(dictee = false)
        return copy(saisie = (saisie.trimEnd() + " " + t).trim().take(SAISIE_MAX), dictee = false)
    }

    /** « Modifier » : le titre choisi va dans son champ, le reste dans l'éditeur. */
    fun modifie(n: Note): NotesEtat = TitreNote.separe(n.corps).let { (titre, texte) -> copy(edition = texte, titreEdition = titre, feuille = null) }

    /** Remplace (ou ajoute) une note de la copie. */
    fun avec(n: Note): NotesEtat = copy(notes = (notes ?: emptyList()).filter { it.id != n.id } + n)
    fun sans(id: String): NotesEtat = copy(notes = notes?.filter { it.id != id }, ouverte = if (ouverte == id) null else ouverte)
}

/** Ce que montre la ligne d'une note dans la liste : « 4 à prendre · commune », « Igor : lecture ». */
object ResumeNote {
    fun sous(n: Note): String = buildList {
        if (n.sorte == SorteNote.LISTE) {
            val (reste, tout) = LignesNote.compte(n.corps)
            add(if (tout == 0) "liste vide" else if (reste == 0) "tout est pris" else "$reste à prendre")
        } else {
            apercu(n)?.let(::add)
        }
        if (n.commune) add("commune")
        if (n.conflit) add("copie en conflit")
    }.joinToString(" · ")

    fun apercu(n: Note): String? = LignesNote.decoupe(n.corps).drop(1).firstNotNullOfOrNull {
        when (it) {
            is LigneNote.Texte -> it.texte
            is LigneNote.Puce -> it.texte
            is LigneNote.Case -> it.texte
            is LigneNote.Titre -> it.texte
            LigneNote.Vide -> null
        }
    }?.take(80)

    /** L'œil de la ligne : ouvert si Igor peut la lire. */
    fun igor(n: Note): String = when {
        n.local -> "Igor : local"
        n.igor == NiveauIgor.FERMEE -> "fermée à Igor"
        else -> "Igor : " + n.igor.nom.lowercase()
    }

    /** L'en-tête d'une note ouverte (croquis 175, planche A) : en une phrase, « Igor peut lire et ajouter ». */
    fun enTete(n: Note): String = when {
        n.local -> "Igor : local"
        n.igor == NiveauIgor.FERMEE -> "fermée à Igor"
        n.igor == NiveauIgor.LECTURE -> "Igor peut lire"
        else -> "Igor peut lire et ajouter"
    }

    /** Le texte lu à voix haute : une liste dit ce qui reste à prendre ; une note, ses lignes sans les marques. */
    fun parole(n: Note): String {
        val l = LignesNote.decoupe(n.corps)
        if (n.sorte == SorteNote.LISTE) {
            val reste = l.filterIsInstance<LigneNote.Case>().filter { !it.cochee }.map { it.texte }
            return if (reste.isEmpty()) "${n.titre} : tout est pris." else "${n.titre}. Reste à prendre : ${reste.joinToString(", ")}."
        }
        return l.mapNotNull {
            when (it) {
                is LigneNote.Titre -> it.texte.trimEnd('.') + "."
                is LigneNote.Case -> (if (it.cochee) "Fait : " else "À faire : ") + it.texte + "."
                is LigneNote.Puce -> it.texte
                is LigneNote.Texte -> it.texte
                LigneNote.Vide -> null
            }
        }.joinToString("\n").replace(Regex("[*_`~]+"), "")
    }
}

/**
 * Ce que « Ajouter » d'une liste fait d'une saisie : une phrase (« lait, pain et œufs ») comme le cœur la couperait,
 * ou une liste collée, une ligne par article, sans ses marques (« - [ ] », « - », « • », « * », « 1. »).
 */
object SaisieListe {
    private val MARQUE = Regex("""^\s*(?:[-*•]\s*)?(?:\[[ xX]?]\s*)?(?:\d+[.)]\s+)?""")

    fun elements(saisie: String): List<String> =
        saisie.split(Regex("\r?\n")).flatMap { ligne -> ligne.replace(MARQUE, "").split(Regex(",|;|\\s+et\\s+")) }
            .map { it.trim() }.filter { it.isNotEmpty() }
}

/**
 * Le titre choisi d'une note (conception du 11 décembre 2026, § 1) : la première ligne non vide du texte, quand c'est un
 * titre Markdown de niveau 1 (`# …`). Sans lui, le titre est automatique : celui d'Igor si la note lui est ouverte,
 * sinon sa première ligne (c'est le cœur qui le choisit et le renvoie).
 */
object TitreNote {
    private val TETE = Regex("""^#[ \t]+(.*\S)\s*$""")
    private val MARQUES = Regex("""^(#{1,6}[ \t]+|[-*+] \[[ xX]] |[-*+] |> |\d+\. )""")

    /** Le titre choisi (vide s'il n'y en a pas) et le texte sans lui ni les lignes vides qui le suivent. */
    fun separe(corps: String): Pair<String, String> {
        val lignes = corps.split("\n")
        val i = lignes.indexOfFirst { it.isNotBlank() }
        val m = if (i >= 0) TETE.matchEntire(lignes[i].trim()) else null
        if (m == null) return "" to corps
        return m.groupValues[1].trim() to lignes.drop(i + 1).dropWhile { it.isBlank() }.joinToString("\n")
    }

    /** Le texte avec son titre en tête ; un titre vide n'ajoute rien. */
    fun assemble(titre: String, texte: String): String {
        val t = propre(titre)
        if (t.isEmpty()) return texte
        return if (texte.isBlank()) "# $t\n" else "# $t\n\n" + texte.trimStart('\n', '\r')
    }

    /** Ce qu'« Enregistrer » envoie : le texte d'origine tel quel si ni le titre ni le texte n'ont changé. */
    fun enregistre(origine: String, titre: String, texte: String): String =
        separe(origine).let { (t, x) -> if (propre(t) == propre(titre) && x == texte) origine else assemble(titre, texte) }

    /** Le texte d'une nouvelle note : vide sans titre (plus de « # Nouvelle note »). */
    fun creation(titre: String): String = assemble(titre, "")

    /** Le titre montré en attendant le cœur : le titre choisi, sinon la première ligne sans ses marques. */
    fun provisoire(corps: String): String? {
        separe(corps).first.takeIf { it.isNotEmpty() }?.let { return it.take(80) }
        val l = corps.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        return l.replace(MARQUES, "").trim().take(80).ifEmpty { null }
    }

    private fun propre(titre: String) = titre.replace(Regex("""\s+"""), " ").trim()
}
