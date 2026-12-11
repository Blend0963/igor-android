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
    /** Le texte en cours d'écriture de la note ouverte (null : lecture). */
    val edition: String? = null,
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
     * La dictée est finie (demande 13) : le texte s'ajoute à la saisie si la note [id] est toujours ouverte ; rien
     * n'est ajouté à la liste sans le bouton « Ajouter ».
     */
    fun dicte(texte: String, id: String): NotesEtat {
        val t = texte.trim()
        if (t.isEmpty() || ouverte != id) return copy(dictee = false)
        return copy(saisie = (saisie.trimEnd() + " " + t).trim().take(SAISIE_MAX), dictee = false)
    }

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
