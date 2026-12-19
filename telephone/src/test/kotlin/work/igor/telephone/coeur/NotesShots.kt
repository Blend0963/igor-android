package work.igor.telephone.coeur

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.coeur.Attente
import work.igor.commun.coeur.FileNotes
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.OpListe
import work.igor.commun.coeur.SorteNote
import java.time.ZoneId
import java.time.ZonedDateTime

/** Les notes (croquis 92), avec des données inventées. */
class NotesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private val zone = ZoneId.of("Europe/Paris")
    private val maintenant = ZonedDateTime.of(2026, 12, 10, 18, 0, 0, 0, zone).toInstant().toEpochMilli()
    private fun il(min: Long) = maintenant - min * 60_000

    private fun note(id: String, corps: String, sorte: SorteNote = SorteNote.NOTE, igor: NiveauIgor = NiveauIgor.FERMEE, modifiee: Long = il(5), epinglee: Boolean = false, commune: Boolean = false, local: Boolean = false, conflit: Boolean = false) =
        Note(id, "anna", commune, sorte, corps.lineSequence().first().removePrefix("# "), corps, emptyList(), epinglee, igor, local, 3, il(60 * 24 * 3), modifiee, "telephone", conflit)

    private val courses = note("note-courses", "# Courses\n\n## Frais\n- [ ] lait (2 l)\n- [ ] yaourts\n- [x] beurre\n\n## Boulangerie\n- [ ] pain\n\n## Maison\n- [x] piles\n- [ ] liquide vaisselle",
        SorteNote.LISTE, NiveauIgor.AJOUT, il(12), epinglee = true, commune = true)
    private val idees = note("note-idees", "# Idées pour le week-end\n\nAller voir l'expo de photos.\n- [ ] réserver le restaurant\n- [x] vérifier la météo\n- balade en forêt si beau temps", igor = NiveauIgor.LECTURE, modifiee = il(90))
    private val notes = listOf(
        courses, idees,
        note("note-code", "# Code du portail de la cave\n\nÀ changer en janvier.", modifiee = il(60 * 26)),
        note("note-livres", "# Livres à lire\n\n- L'Écume des jours\n- Les Misérables", igor = NiveauIgor.LECTURE, modifiee = il(60 * 24 * 6), local = true),
        note("note-conflit", "# Idées pour le week-end (conflit, téléphone, 10 déc. 14:32)\n\nAller voir l'expo.", modifiee = il(200), conflit = true),
    )
    private val onglets = @androidx.compose.runtime.Composable { Onglets(OngletCoeur.NOTES, listOf(OngletCoeur.FILS, OngletCoeur.NOTES)) {} }

    @Test fun liste() = paparazzi.snapshot { NotesVue(NotesEtat(notes = notes), NotesActions(), maintenant, zone, onglets = onglets) }

    @Test fun vide() = paparazzi.snapshot { NotesVue(NotesEtat(notes = emptyList()), NotesActions(), maintenant, zone, onglets = onglets) }

    @Test fun note() = paparazzi.snapshot { NotesVue(NotesEtat(notes = notes, ouverte = idees.id), NotesActions(), maintenant, zone) }

    @Test fun courses() = paparazzi.snapshot { NotesVue(NotesEtat(notes = notes, ouverte = courses.id, saisie = "deux litres de lait et du pain"), NotesActions(), maintenant, zone) }

    @Test fun coursesHorsLigne() = paparazzi.snapshot {
        val f = FileNotes(listOf(Attente.Ops(courses.id, listOf(OpListe.Coche("pain"))), Attente.Ops(courses.id, listOf(OpListe.Ajoute("œufs")))))
        NotesVue(NotesEtat(notes = notes, ouverte = courses.id, horsLigne = true, file = f), NotesActions(), maintenant, zone)
    }

    @Test fun igorPeutLire() = paparazzi.snapshot { NotesVue(NotesEtat(notes = notes, ouverte = idees.id, feuille = FeuilleNote.Igor(idees.id)), NotesActions(), maintenant, zone) }

    @Test fun nouvelleListe() = paparazzi.snapshot { NotesVue(NotesEtat(notes = notes, feuille = FeuilleNote.Nouvelle(SorteNote.LISTE, "Courses", commune = true)), NotesActions(), maintenant, zone, onglets = onglets) }

    @Test fun edition() = paparazzi.snapshot { NotesVue(NotesEtat(notes = notes, ouverte = idees.id).modifie(idees), NotesActions(), maintenant, zone) }
}
