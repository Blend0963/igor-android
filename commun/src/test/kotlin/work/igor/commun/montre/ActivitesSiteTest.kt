package work.igor.commun.montre

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.Answer
import java.time.LocalDate

/** Le type des séances et les activités détectées par la montre, lus du site (données inventées). */
class ActivitesSiteTest {
    @Test fun `chaque seance garde son type et son profil, une seance d'avant prend le type de son sport`() {
        val l = LecturesSite.seances("""{"seances":[
            {"id":"s1","sport":"autre","activite":"squash","nomProfil":"Squash match\n- Player 1","debut":3,"dureeS":2400},
            {"id":"s2","sport":"autre","activite":"tactique","debut":2,"dureeS":900},
            {"id":"s3","sport":"salle","debut":1,"dureeS":600},
            {"id":"s4","sport":"autre","activite":"Pas Une Clé","debut":0,"dureeS":60},
            {"id":"s5","sport":"autre","activite":"inconnue_demain","debut":0,"dureeS":60,"nom":"Ma séance"}]}""")!!
        assertEquals(listOf("Squash", "Tactique", "Renforcement", "Activité", "Ma séance"), l.seances.map { it.titre() })
        assertEquals("Squash match - Player 1", l.seances[0].nomProfil)
        assertEquals(listOf("squash", "tactique", null, null, "inconnue_demain"), l.seances.map { it.activite })
        // Une clé que ce téléphone ne connaît pas encore s'affiche comme le repli.
        assertEquals("activite", l.seances[4].type.picto)
        assertEquals("haltere", l.seances[2].type.picto)
    }

    @Test fun `les detections et les apercus sante, bornes, les mal formes oublies`() {
        val d = LecturesSite.detections("""{"de":"2026-12-01","a":"2026-12-07",
            "detections":[{"debut":1000,"dureeS":1500,"type":"marche"},{"debut":2000,"dureeS":0,"type":"marche"},
                          {"debut":3000,"dureeS":900,"type":"Marche"},{"dureeS":900,"type":"course"},12],
            "apercus":[{"id":"s-9","debut":5000,"dureeS":120,"poulsMoy":64},{"id":"../x","debut":1,"dureeS":1}]}""")!!
        assertEquals(listOf(DetectionSite(1000, 1500, "marche")), d.detections)
        assertEquals(listOf(ApercuSante("s-9", 5000, 120, 64)), d.apercus)
        assertEquals(Detections(), LecturesSite.detections("{}"))
        assertNull(LecturesSite.detections("[]"))
    }

    @Test fun `les detections passent par la porte, un site d'avant (404) n'en a aucune`() = runTest {
        val p = FaussePorte(Answer(200, """{"detections":[{"debut":1,"dureeS":700,"type":"course"}],"apercus":[]}"""), Answer(404, "{}"))
        val c = ClientMontre(p)
        assertEquals(1, c.detections(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7)).detections.size)
        assertEquals(Detections(), c.detections(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7)))
        assertEquals("GET /site/app/montre/detections?de=2026-12-01&a=2026-12-07", p.appels[0].let { "${it.first} ${it.second}" })
    }
}
