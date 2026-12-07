package work.igor.commun.montre

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.SiteException
import work.igor.connect.contrat.TypePhase
import java.time.LocalDate

/** Les lectures du site : strictes sur la forme, tolérantes sur les champs (jamais d'exception). */
class LecturesSiteTest {
    @Test fun `le resume des jours et des nuits`() {
        val r = LecturesSite.resume("""{"ok":true,
            "jours":[{"date":"2026-12-06","repos":54,"pas":8412,"bpmMin":49,"bpmMax":152,"stress":23,"energie":62,"spo2":95,"spo2Min":91,
                      "points":[{"t":2000,"bpm":70},{"t":1000,"bpm":68,"stress":20}]},
                     {"date":"pas une date"}, 12],
            "nuits":[{"id":"n1","debut":1000,"fin":26000000,"score":80,"phases":[{"debut":1000,"fin":2000,"type":"Profond"},{"debut":2000,"fin":3000,"type":"Inconnu"}]}],
            "charge":{"j7":320,"j28":1100},
            "objectifs":{"pas":10000,"kmSemaine":30.5,"kmFaits":12.3},
            "inconnu":{"x":1}}""")!!
        assertEquals(1, r.jours.size)
        val j = r.jours[0]
        assertEquals("2026-12-06", j.date)
        assertEquals(54, j.repos); assertEquals(8412, j.pas); assertEquals(49, j.bpmMin); assertEquals(91, j.spo2Min)
        assertEquals(listOf(1000L, 2000L), j.points.map { it.t })
        assertEquals(1, r.nuits.size)
        assertEquals(listOf(TypePhase.Profond), r.nuits[0].phases.map { it.type })
        assertEquals(320, r.charge!!.j7)
        assertEquals(10000, r.objectifs!!.pas)
        assertEquals(30.5, r.objectifs!!.kmSemaine!!, 0.0)
    }

    @Test fun `un resume vide ou bancal ne leve jamais`() {
        assertNotNull(LecturesSite.resume("""{"ok":true}"""))
        assertEquals(0, LecturesSite.resume("""{"jours":"non","nuits":null}""")!!.jours.size)
        assertNull(LecturesSite.resume("pas du json"))
        assertNull(LecturesSite.resume("[1,2]"))
        assertNull(LecturesSite.resume("x".repeat(9_000_000)))
    }

    @Test fun `la liste des seances et les records`() {
        val l = LecturesSite.seances("""{"seances":[
            {"id":"s1","sport":"course","debut":1765000000000,"dureeS":3160,"distanceM":10400.0,"dPlus":86,"poulsMoy":154,"apercu":[[45.0,5.0],[45.1,5.1],["x"]]},
            {"id":"s2","sport":"plongee","debut":1764900000000,"dureeS":2100},
            {"sport":"course"}],
            "records":[{"titre":"5 km","valeur":"24:51"},{"titre":7}]}""")!!
        assertEquals(listOf("s1", "s2"), l.seances.map { it.id })
        assertEquals("autre", l.seances[1].sport)
        assertEquals(2, l.seances[0].apercu.size)
        assertNull(l.seances[1].distanceM)
        assertEquals(1, l.records.size)
        assertEquals("24:51", l.records[0].valeur)
    }

    @Test fun `une seance en detail, avec meteo et portions`() {
        val f = Fabrique.flux(5)
        val s = work.igor.connect.contrat.Wire.encode(Fabrique.seance(f))
        val d = LecturesSite.seance("""{"ok":true,"seance":$s,"meteo":{"temp":12.5,"condition":"nuageux","vent":15,"pluie":0},
            "portions":[{"nom":"La montée du parc","dureeS":312,"meilleurS":298},{"x":1}],"phrase":"Départ rapide."}""")!!
        assertEquals("s-1-1000", d.seance.id)
        assertEquals(5, d.seance.flux.t.size)
        assertEquals(12.5, d.meteo!!.temp!!, 0.0)
        assertEquals("nuageux", d.meteo!!.condition)
        assertEquals(1, d.portions.size)
        assertEquals(298, d.portions[0].meilleurS)
        assertEquals("Départ rapide.", d.phrase)
    }

    @Test fun `une seance sans v ni type, ou au flux boiteux`() {
        val d = LecturesSite.seance("""{"seance":{"id":"s1","sport":"velo","debut":1,"dureeS":10,"flux":{"t":[0,1],"bpm":[100,101]}}}""")!!
        assertEquals(listOf(100, 101), d.seance.flux.bpm)
        assertNull(LecturesSite.seance("""{"seance":{"id":"s1","sport":"velo","debut":1,"dureeS":10,"flux":{"t":[0,1],"bpm":[100]}}}"""))
        assertNull(LecturesSite.seance("""{"seance":{"sport":"velo"}}"""))
    }

    @Test fun `les reglages, a plat ou dans reglages`() {
        val a = LecturesSite.reglages("""{"zonesMax":188,"seuilHaut":115,"seuilBas":38,"minutes":12,"objectifPas":9000}""")!!
        assertEquals(ReglagesSite(188, 115, 38, 12, 9000, null), a)
        val b = LecturesSite.reglages("""{"ok":true,"reglages":{"seuilHaut":120}}""")!!
        assertEquals(120, b.seuilHaut); assertEquals(40, b.seuilBas); assertEquals(10, b.minutes)
        assertEquals("""{"seuilHaut":120,"seuilBas":40,"minutes":10}""", b.json())
        assertEquals(Seuils(120, 40, 10), b.seuils())
    }
}

/** Les routes du site sur la porte signée. */
class ClientMontreTest {
    @Test fun `les lectures passent par la porte, avec leurs parametres`() = runTest {
        val p = FaussePorte(
            Answer(200, """{"jours":[],"nuits":[]}"""),
            Answer(200, """{"seances":[]}"""),
            Answer(200, """{"seance":{"id":"s1","sport":"velo","debut":1,"dureeS":10,"flux":{"t":[]}}}"""),
            Answer(200, """{"seuilHaut":110,"seuilBas":40,"minutes":10}"""),
            Answer(200, """{"ok":true}"""),
        )
        val c = ClientMontre(p)
        c.resume(LocalDate.of(2026, 11, 8), LocalDate.of(2026, 12, 7))
        c.seances(avant = 1_765_000_000_000, n = 80)
        c.seance("s-1_2")
        val r = c.reglages()
        c.ecrisReglages(r.copy(seuilHaut = 115))
        assertEquals(listOf(
            "GET /site/app/montre/resume?de=2026-11-08&a=2026-12-07",
            "GET /site/app/montre/seances?avant=1765000000000&n=50",
            "GET /site/app/montre/seance/s-1_2",
            "GET /site/app/montre/reglages",
            "POST /site/app/montre/reglages",
        ), p.appels.map { "${it.first} ${it.second}" })
        assertTrue(String(p.appels[4].third!!).contains("\"seuilHaut\":115"))
    }

    @Test fun `un refus du site devient une SiteException avec une phrase, une forme fausse aussi`() = runTest {
        for ((r, statut) in listOf(Answer(403, """{"ok":false,"error":"not allowed"}""") to 403, Answer(404, "{}") to 404, Answer(200, "[]") to 200)) {
            try { ClientMontre(FaussePorte(r)).seances(null); fail() } catch (e: SiteException) {
                assertEquals(statut, e.status)
                assertTrue(e.message!!.isNotBlank())
            }
        }
    }

    @Test fun `un identifiant de seance bizarre ne part jamais dans l'adresse`() = runTest {
        val p = FaussePorte()
        try { ClientMontre(p).seance("../reglages"); fail() } catch (e: SiteException) { assertEquals(400, e.status) }
        assertTrue(p.appels.isEmpty())
    }
}
