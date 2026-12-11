package work.igor.telephone.coeur

import work.igor.commun.coeur.Attente
import work.igor.commun.coeur.ClientRappels
import work.igor.commun.coeur.FileNotes
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.Reveils
import work.igor.commun.coeur.SorteNote
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/*
 * « Me le rappeler » dans une note (chantier « agenda et notes », § 5) : un rappel par la route des rappels
 * (`/site/app/rappels`, contrat K5) avec le champ `note`. Quand, et ce que dit le rappel : pur.
 */

enum class QuandNote(val titre: String) { DANS_1H("Dans 1 h"), CE_SOIR("Ce soir"), DEMAIN_MATIN("Demain matin"), DATE("Une date…") }

object RappelDeNote {
    /** « Ce soir » : 19 h, proposé seulement avant 18 h. */
    private const val SOIR = 19
    private const val SOIR_AVANT = 18
    /** « Demain matin » : 8 h. */
    private const val MATIN = 8

    fun choix(maintenant: Long, zone: ZoneId): List<QuandNote> {
        val h = Instant.ofEpochMilli(maintenant).atZone(zone).hour
        return QuandNote.entries.filter { it != QuandNote.CE_SOIR || h < SOIR_AVANT }
    }

    /** L'instant du rappel ; null : pas possible (le soir déjà là, une date passée, une heure illisible). */
    fun quand(c: QuandNote, maintenant: Long, zone: ZoneId, date: LocalDate? = null, heure: String? = null): Long? {
        val z = Instant.ofEpochMilli(maintenant).atZone(zone)
        return when (c) {
            // Arrondi à la minute d'après.
            QuandNote.DANS_1H -> (maintenant + 3_600_000L).let { it - it % 60_000L + 60_000L }
            QuandNote.CE_SOIR -> if (z.hour >= SOIR_AVANT) null else z.toLocalDate().atTime(SOIR, 0).atZone(zone).toInstant().toEpochMilli()
            QuandNote.DEMAIN_MATIN -> z.toLocalDate().plusDays(1).atTime(MATIN, 0).atZone(zone).toInstant().toEpochMilli()
            QuandNote.DATE -> {
                val h = heure?.let(Reveils::heure) ?: return null
                val t = (date ?: return null).atTime(LocalTime.parse(h)).atZone(zone).toInstant().toEpochMilli()
                t.takeIf { it > maintenant }
            }
        }
    }

    /**
     * Ce que dit le rappel, qui s'affiche sur l'écran verrouillé : jamais les lignes de la note. Une note gardée au
     * modèle local : « Note privée » ; fermée à Igor : « Votre note » ; sinon son titre, mais seulement s'il vient d'une
     * vraie ligne de titre (`# …`, la première ligne écrite) : sans elle, le site prend la première ligne du texte
     * (« Code du portail 4521 »), et le rappel dit « Note » ou « Liste ». Le site compte les articles d'une liste.
     */
    fun texte(n: Note): String = when {
        n.local -> "Note privée"
        n.igor == NiveauIgor.FERMEE -> "Votre note"
        else -> ligneDeTitre(n.corps) ?: if (n.sorte == SorteNote.LISTE) "Liste" else "Note"
    }.take(ClientRappels.TEXTE_MAX)

    /** Le texte de la ligne `# …` si c'est la première ligne écrite de [corps] ; null sinon. */
    private fun ligneDeTitre(corps: String): String? =
        corps.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
            ?.let { TITRE.matchEntire(it)?.groupValues?.get(1)?.trim() }?.ifEmpty { null }

    private val TITRE = Regex("^# +(.*)$")

    /** Une note pas encore arrivée au site (créée hors ligne) ne peut pas encore porter de rappel : en mots ; null si elle le peut. */
    fun empechement(n: Note, file: FileNotes): String? =
        if (file.attente.any { it is Attente.Cree && it.note.id == n.id }) "Cette note n'est pas encore arrivée sur le site : réessayez une fois en ligne." else null
}
