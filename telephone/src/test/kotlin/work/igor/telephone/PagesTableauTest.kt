package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.DeviceRules
import work.igor.commun.Ouvre

/** Agenda et Notes, pages du tableau juste après Sport (chantier § 1), et ce qu'ouvre une intention. */
class PagesTableauTest {
    @Test fun `after Health and Sport come Agenda and Notes, then Bourse and Actualites, with the same rights as the core's tabs`() {
        assertEquals(listOf(ONGLET_SANTE, ONGLET_SPORT, ONGLET_AGENDA, ONGLET_NOTES, ONGLET_BOURSE, ONGLET_ACTUALITES, ONGLET_VOITURE), PagesTableau.chemins(DeviceRules.PHONE, admin = true, wall = false))
        // Pas administrateur : ses notes, pas l'agenda de la maison ; la bourse et les actualités restent.
        assertEquals(listOf(ONGLET_SANTE, ONGLET_SPORT, ONGLET_NOTES, ONGLET_BOURSE, ONGLET_ACTUALITES, ONGLET_VOITURE), PagesTableau.chemins(DeviceRules.PHONE, admin = false, wall = false))
        // Ni la tablette, ni le mur, ni l'autoradio.
        assertEquals(emptyList<String>(), PagesTableau.chemins(DeviceRules.PHONE, admin = true, wall = true))
        assertEquals(emptyList<String>(), PagesTableau.chemins("vehicle", admin = true, wall = false))
        assertEquals(emptyList<String>(), PagesTableau.chemins(null, admin = true, wall = false))
    }

    @Test fun `with Igor Sport installed the Sport tab goes, Health stays first`() {
        assertEquals(listOf(ONGLET_SANTE, ONGLET_AGENDA, ONGLET_NOTES, ONGLET_BOURSE, ONGLET_ACTUALITES, ONGLET_VOITURE),
            PagesTableau.chemins(DeviceRules.PHONE, admin = true, wall = false, igorSport = true))
    }

    @Test fun `what an intent asks to open, read again here`() {
        val u = "0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d"
        assertEquals(Ouverture(Ouvre.Note(u), false), Ouverture.de("note/$u", agenda = false, nouveau = false))
        assertEquals(Ouverture(Ouvre.Agenda(u, 5), false), Ouverture.de("agenda/${u}_5", agenda = false, nouveau = false))
        // « + » du widget : la création d'un événement.
        assertEquals(Ouverture(null, true), Ouverture.de(null, agenda = true, nouveau = true))
        // Un événement au nom illisible : l'agenda quand même, sans cible.
        assertEquals(Ouverture(null, false, agenda = true), Ouverture.de("agenda/e-1", agenda = true, nouveau = false))
        assertNull(Ouverture.de("fil/$u", agenda = false, nouveau = false))
        assertNull(Ouverture.de(null, agenda = false, nouveau = false))
    }
}
