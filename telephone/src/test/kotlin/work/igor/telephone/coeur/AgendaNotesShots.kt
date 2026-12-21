package work.igor.telephone.coeur

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Freshness
import work.igor.commun.coeur.Agenda
import work.igor.commun.coeur.CalendrierAgenda
import work.igor.commun.coeur.EtatRappel
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.coeur.Ou
import work.igor.commun.coeur.Rappel
import work.igor.commun.coeur.SorteCalendrier
import work.igor.commun.coeur.SorteNote
import work.igor.commun.coeur.Synchro
import work.igor.telephone.AskBar
import work.igor.telephone.BoardView
import work.igor.telephone.ExtraPage
import work.igor.telephone.Maquette
import work.igor.telephone.ONGLET_AGENDA
import work.igor.telephone.ONGLET_NOTES
import work.igor.telephone.ONGLET_SANTE
import work.igor.telephone.ONGLET_SPORT
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Le chantier « agenda et notes » : les vues Semaine et Mois, le filtre, l'agenda dans le tableau, « Me le rappeler ». Données inventées. */
class AgendaNotesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private val zone = ZoneId.of("Europe/Paris")
    private fun le(j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val maintenant = le(10, 10)
    private val jeudi = LocalDate.of(2026, 12, 10)

    private val agenda = Agenda("Europe/Paris", listOf(
        CalendrierAgenda("c-p", "Personnel", 0xFF4FC3D9, SorteCalendrier.NEXTCLOUD, true, true, true),
        CalendrierAgenda("c-t", "Travail", 0xFFE2A94A, SorteCalendrier.NEXTCLOUD, true, true, false),
        CalendrierAgenda("c-m", "Maison", 0xFFB48CE0, SorteCalendrier.LOCAL, true, true, false),
        CalendrierAgenda("c-a", "Anniversaires", 0xFF7FB58F, SorteCalendrier.NEXTCLOUD, false, true, false),
    ), Synchro("ok", maintenant, null))
    private val evenements = listOf(
        OccurrenceAgenda("a1", "a1", "c-a", "Anniversaire de Léa", le(11, 0), le(12, 0), true, lectureSeule = true),
        OccurrenceAgenda("a2", "a2", "c-t", "Réunion d'équipe", le(8, 9, 30), le(8, 11), false, lieu = "Bureau", recurrent = true),
        OccurrenceAgenda("a2b", "a2", "c-t", "Réunion d'équipe", le(10, 9, 30), le(10, 11), false, lieu = "Bureau", recurrent = true),
        OccurrenceAgenda("a3", "a3", "c-p", "Dentiste", le(10, 10), le(10, 11), false, lieu = "Cabinet du centre"),
        OccurrenceAgenda("a4", "a4", "c-m", "Courses", le(12, 17), le(12, 18), false, enAttente = true),
        OccurrenceAgenda("a5", "a5", "c-p", "Piscine", le(9, 18), le(9, 19), false, recurrent = true),
        OccurrenceAgenda("a6", "a6", "c-t", "Garage : vidange", le(11, 8), le(11, 8, 45), false),
        OccurrenceAgenda("a7", "a7", "c-p", "Concert", le(13, 20), le(13, 23), false),
        OccurrenceAgenda("a8", "a8", "c-m", "Vacances", le(21, 0), le(26, 0), true),
        OccurrenceAgenda("a9", "a9", "c-p", "Noël chez les parents", le(24, 19), le(24, 23), false),
        OccurrenceAgenda("a10", "a10", "c-t", "Point annuel", le(17, 14), le(17, 15), false),
    )
    private val e = AgendaEtat(agenda, evenements, jour = jeudi)
    private val onglets = @androidx.compose.runtime.Composable { }  // Agenda : un onglet du tableau, sans rangée propre (21 déc.)

    @Test fun agendaSemaine() = paparazzi.snapshot { AgendaVue(e.copy(vue = VueAgenda.SEMAINE), AgendaActions(), jeudi, onglets) }

    @Test fun agendaMois() = paparazzi.snapshot { AgendaVue(e.copy(vue = VueAgenda.MOIS), AgendaActions(), jeudi, onglets) }

    @Test fun agendaFiltre() = paparazzi.snapshot { AgendaVue(e.copy(vue = VueAgenda.SEMAINE, masques = setOf("c-t"), feuille = FeuilleAgenda.Filtre), AgendaActions(), jeudi) }

    /** L'agenda, page du tableau juste après Sport : la rangée du tableau au-dessus, « Demander à Igor » dessous. */
    @Test fun agendaDansLeTableau() = paparazzi.snapshot {
        val b = Maquette.board.copy(views = Maquette.board.views.filter { it.path in setOf("pieces", "commandes") })
        val pages = listOf(
            ExtraPage(ONGLET_SANTE, "Santé") {},
            ExtraPage(ONGLET_SPORT, "Sport") {},
            ExtraPage(ONGLET_AGENDA, "Agenda") {
                CompositionLocalProvider(LocalPageTableau provides true) { AgendaVue(e.copy(vue = VueAgenda.MOIS), AgendaActions(), jeudi) }
            },
            ExtraPage(ONGLET_NOTES, "Notes") {},
        )
        BoardView(b, ONGLET_AGENDA, {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }, extraPages = pages)
    }

    private fun note(id: String, corps: String, sorte: SorteNote = SorteNote.NOTE) =
        Note(id, "anna", false, sorte, corps.lineSequence().first().removePrefix("# "), corps, emptyList(), false, NiveauIgor.FERMEE, false, 3, le(9, 10), le(10, 9), "telephone", false)
    private val courses = note("3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c", "# Courses de Noël\n- [ ] Chapon\n- [ ] Marrons\n- [x] Bûche", SorteNote.LISTE)
    private val banque = note("0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d", "# Banque\nAppeler la conseillère pour le prêt.")

    @Test fun notesDansLeTableau() = paparazzi.snapshot {
        val b = Maquette.board.copy(views = Maquette.board.views.filter { it.path in setOf("pieces", "commandes") })
        val pages = listOf(
            ExtraPage(ONGLET_SANTE, "Santé") {},
            ExtraPage(ONGLET_SPORT, "Sport") {},
            ExtraPage(ONGLET_AGENDA, "Agenda") {},
            ExtraPage(ONGLET_NOTES, "Notes") {
                CompositionLocalProvider(LocalPageTableau provides true) { NotesVue(NotesEtat(notes = listOf(courses, banque)), NotesActions(), maintenant, zone) }
            },
        )
        BoardView(b, ONGLET_NOTES, {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }, extraPages = pages)
    }

    @Test fun noteMeLeRappeler() = paparazzi.snapshot {
        NotesVue(NotesEtat(notes = listOf(courses, banque), ouverte = banque.id, feuille = FeuilleNote.Rappel(banque.id, QuandNote.DEMAIN_MATIN, jeudi.plusDays(1))), NotesActions(), maintenant, zone)
    }

    @Test fun noteMeLeRappelerUneDate() = paparazzi.snapshot {
        NotesVue(NotesEtat(notes = listOf(courses, banque), ouverte = banque.id, feuille = FeuilleNote.Rappel(banque.id, QuandNote.DATE, jeudi.plusDays(5), "14:30")), NotesActions(), maintenant, zone)
    }

    @Test fun rappelsAvecNote() = paparazzi.snapshot {
        val r = listOf(
            Rappel("r1", "Courses de Noël", le(10, 19), null, listOf(Ou.TELEPHONE), EtatRappel.ACTIF, null, false, note = courses.id),
            Rappel("r2", "Banque", le(11, 8), null, listOf(Ou.TELEPHONE, Ou.AUTORADIO), EtatRappel.ACTIF, null, false, note = banque.id),
            Rappel("r3", "Note privée", le(11, 9), null, listOf(Ou.TELEPHONE), EtatRappel.ACTIF, null, false, note = "11111111-2222-3333-4444-555555555555"),
            Rappel("r4", "Appeler le plombier", le(12, 10), null, listOf(Ou.TELEPHONE), EtatRappel.ACTIF, null, false),
        )
        RappelsVue(RappelsEtat(r, notes = mapOf(courses.id to courses.titre, banque.id to banque.titre)), RappelsActions(), maintenant, zone, true,
            @androidx.compose.runtime.Composable { Onglets(OngletCoeur.RAPPELS, OngletCoeur.entries) {} })
    }
}
