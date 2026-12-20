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

/** Les lectures du site (formes du lot G) : strictes sur la forme, tolérantes sur les champs (jamais d'exception). */
class LecturesSiteTest {
    @Test fun `le resume des jours, des nuits, de la charge, des objectifs et de la semaine`() {
        val r = LecturesSite.resume("""{"de":"2026-11-07","a":"2026-12-06",
            "jours":[{"date":"2026-12-06","repos":54,"pas":8412,"calories":2100,"bpmMin":49,"bpmMax":152,"bpmMoy":71,"stressMoy":23,
                      "energieMin":12,"energieMax":88,"energieFin":62,"spo2Min":91,"spo2Moy":95,"respirationMoy":14.5,
                      "points":[{"t":2000,"bpm":70},{"t":1000,"bpm":68,"stress":20,"respiration":13.5}]},
                     {"date":"pas une date"}, 12],
            "nuits":[{"id":"n1","debut":1000,"fin":26000000,"score":80,"dureeMin":420,"profondMin":90,"legerMin":200,"paradoxalMin":110,"eveilMin":20,
                      "phases":[{"debut":1000,"fin":2000,"type":"Profond"},{"debut":2000,"fin":3000,"type":"Inconnu"}]}],
            "charge":{"j7":320,"j28":1100,"ratio":1.16},
            "objectifs":{"pas":{"objectif":10000,"fait":8412,"date":"2026-12-06"},"kmSemaine":null},
            "semaine":[{"date":"2026-12-05","pas":7000,"repos":55,"sommeilMin":400},{"date":"2026-12-06","pas":8412,"repos":54,"sommeilMin":null},{"pas":1}],
            "inconnu":{"x":1}}""")!!
        assertEquals(1, r.jours.size)
        val j = r.jours[0]
        assertEquals("2026-12-06", j.date)
        assertEquals(54, j.repos); assertEquals(8412, j.pas); assertEquals(49, j.bpmMin); assertEquals(71, j.bpmMoy)
        assertEquals(23, j.stressMoy); assertEquals(62, j.energieFin); assertEquals(12, j.energieMin); assertEquals(95, j.spo2Moy); assertEquals(91, j.spo2Min)
        assertEquals(14.5, j.respirationMoy!!, 0.0)
        assertEquals(listOf(1000L, 2000L), j.points.map { it.t })
        assertEquals(1, r.nuits.size)
        val n = r.nuits[0]
        assertEquals(listOf(TypePhase.Profond), n.nuit.phases.map { it.type })
        assertEquals(420, n.dureeMin); assertEquals(90, n.minutes[TypePhase.Profond]); assertEquals(20, n.minutes[TypePhase.Eveil])
        assertEquals(1.16, r.charge!!.ratio!!, 0.0)
        assertEquals(10000, r.objectifs!!.pas); assertEquals(8412, r.objectifs!!.pasFaits)
        assertNull(r.objectifs!!.kmSemaine)
        assertEquals(listOf("2026-12-05", "2026-12-06"), r.semaine.map { it.date })
        assertEquals(400, r.semaine[0].sommeilMin); assertNull(r.semaine[1].sommeilMin)
    }

    @Test fun `un resume vide ou bancal ne leve jamais`() {
        assertNotNull(LecturesSite.resume("""{}"""))
        assertEquals(0, LecturesSite.resume("""{"jours":"non","nuits":null,"charge":3,"objectifs":{"pas":5}}""")!!.jours.size)
        assertNull(LecturesSite.resume("""{"objectifs":{"pas":5}}""")!!.objectifs!!.pas)
        assertNull(LecturesSite.resume("pas du json"))
        assertNull(LecturesSite.resume("[1,2]"))
        assertNull(LecturesSite.resume("x".repeat(9_000_000)))
    }

    @Test fun `la liste des seances, la suite et les records`() {
        val l = LecturesSite.seances("""{"seances":[
            {"id":"s-1-1000","sport":"course","debut":1765000000000,"dureeS":3160,"distanceM":10400.0,"dPlus":86,"dMoins":80,"calories":700,
             "poulsMoy":154,"poulsMax":180,"cadenceMoy":170,"fitId":"f-1-1000","gps":true,"allureMoyS":304,"teAerobie":3.4,
             "apercu":[[45.0,5.0],[45.1,5.1],["x"]],"meilleurs":{"1000":281,"5000":1490,"10000":null},
             "zonesS":[60,600,1500,900,100],"zonesMax":188,"meteo":{"temp":12.5,"condition":"nuageux","vent":15,"pluie":0,"source":"meteo"}},
            {"id":"s-2-1000","sport":"plongee","debut":1764900000000,"dureeS":2100,"gps":false,"zonesS":[1,2],"teAerobie":9},
            {"id":"S/../x","sport":"course","debut":1},
            {"sport":"course"}],
            "suite":1764900000000,
            "records":[{"sport":"course","distanceM":{"valeur":21100,"seance":"s-9-1"},"dureeS":null,"dPlus":{"valeur":"x"},
                        "temps":{"1000":{"valeur":270,"seance":"s-8-1"},"5000":null}},{"sport":7}]}""")!!
        assertEquals(listOf("s-1-1000", "s-2-1000"), l.seances.map { it.id })
        val s = l.seances[0]
        assertEquals(2, s.apercu.size)
        assertEquals(true, s.gps); assertEquals(304, s.allureMoyS); assertEquals("f-1-1000", s.fitId)
        assertEquals(mapOf(1000 to 281, 5000 to 1490), s.meilleurs)
        assertEquals(listOf(60, 600, 1500, 900, 100), s.zonesS); assertEquals(188, s.zonesMax)
        assertEquals(12.5, s.meteo!!.temp!!, 0.0); assertEquals("nuageux", s.meteo!!.condition)
        assertEquals(3.4, s.teAerobie!!, 0.0); assertNull(l.seances[1].teAerobie)
        assertEquals("autre", l.seances[1].sport)
        assertNull(l.seances[1].distanceM)
        assertTrue(l.seances[1].zonesS.isEmpty())
        assertEquals(1764900000000L, l.suite)
        assertEquals(1, l.records.size)
        val rec = l.records[0]
        assertEquals("course", rec.sport)
        assertEquals(21100.0, rec.distanceM!!.valeur, 0.0); assertEquals("s-9-1", rec.distanceM!!.seance)
        assertNull(rec.dureeS); assertNull(rec.dPlus)
        assertEquals(270.0, rec.temps[1000]!!.valeur, 0.0); assertNull(rec.temps[5000])
    }

    @Test fun `une seance en detail, avec tours, flux et portions`() {
        val d = LecturesSite.seance("""{"id":"s-1-1000","sport":"course","debut":1000,"dureeS":4,"distanceM":12.0,"poulsMoy":140,"fitId":"f-1-1000",
            "gps":true,"meteo":{"temp":6,"condition":"pluie"},"zonesS":[0,4,0,0,0],
            "tours":[{"debut":1000,"dureeS":4,"distanceM":12.0},{"x":1}],
            "flux":{"t":[0,1,2,3,4],"lat":[45.0,45.0,45.0,45.0,45.0],"lon":[5.0,5.0,5.0,5.0,5.0],"bpm":[140,141,142,143,144]},
            "portions":[{"id":"p1","longueurM":1200,"debut":[45.0,5.0],"fin":[45.01,5.0],
                          "passages":[{"seance":"s-1-1000","tempsS":312,"de":0,"a":4},{"seance":"s-0-1","tempsS":298}],
                          "meilleur":{"seance":"s-0-1","tempsS":298}},{"x":1}]}""")!!
        assertEquals("s-1-1000", d.seance.id)
        assertEquals(5, d.seance.flux.t.size)
        assertEquals(1, d.seance.tours.size)
        assertEquals(6.0, d.resume.meteo!!.temp!!, 0.0)
        assertEquals(listOf(0, 4, 0, 0, 0), d.resume.zonesS)
        assertEquals(1, d.portions.size)
        val p = d.portions[0]
        assertEquals(1200.0, p.longueurM!!, 0.0)
        assertEquals(312, p.passage("s-1-1000")?.tempsS)
        assertEquals(298, p.meilleur!!.tempsS)
    }

    @Test fun `une seance au flux boiteux ou sans identifiant n'est pas lue`() {
        val d = LecturesSite.seance("""{"id":"s1","sport":"velo","debut":1,"dureeS":10,"flux":{"t":[0,1],"bpm":[100,101]}}""")!!
        assertEquals(listOf(100, 101), d.seance.flux.bpm)
        assertTrue(d.portions.isEmpty())
        assertNull(LecturesSite.seance("""{"id":"s1","sport":"velo","debut":1,"dureeS":10,"flux":{"t":[0,1],"bpm":[100]}}"""))
        assertNull(LecturesSite.seance("""{"sport":"velo","debut":1,"dureeS":10,"flux":{"t":[]}}"""))
        assertNull(LecturesSite.seance("""{"id":"s1","sport":"velo","debut":1,"dureeS":10}"""))
    }

    @Test fun `les reglages, et null pour retirer un champ`() {
        val a = LecturesSite.reglages("""{"zonesMax":188,"seuilHaut":115,"seuilBas":38,"minutes":12,"objectifPas":9000}""")!!
        assertEquals(ReglagesSite(188, 115, 38, 12, 9000, null), a)
        val b = LecturesSite.reglages("""{"seuilHaut":120}""")!!
        assertEquals(120, b.seuilHaut); assertEquals(40, b.seuilBas); assertEquals(10, b.minutes)
        assertEquals("""{"seuilHaut":120,"seuilBas":40,"minutes":10,"zonesMax":null,"objectifPas":null,"objectifKmSemaine":null,"murRetour":false,"motMatinVoix":false}""", b.json())
        assertEquals(Seuils(120, 40, 10), b.seuils())
        // Le mot du matin lu à voix haute : éteint sauf si la personne l'allume.
        assertEquals(true, LecturesSite.reglages("""{"motMatinVoix":true}""")!!.motMatinVoix)
        assertEquals(false, LecturesSite.reglages("""{"motMatinVoix":"oui"}""")!!.motMatinVoix)
    }

    @Test fun `la forme du jour, selon la montre, champ par champ`() {
        val r = LecturesSite.resume("""{"jours":[{"date":"2026-12-19","forme":{"vo2max":52.5,"vo2maxVelo":null,"ageForme":31,"chargeAigue":420,"chargeChronique":380,"recuperationH":"x"}},
            {"date":"2026-12-18","forme":null}],"nuits":[]}""")!!
        val f = r.jours.first { it.date == "2026-12-19" }.forme!!
        assertEquals(52.5, f.vo2max!!, 0.0); assertEquals(null, f.vo2maxVelo); assertEquals(31, f.ageForme)
        assertEquals(420, f.chargeAigue); assertEquals(380, f.chargeChronique); assertEquals(null, f.recuperationH)
        assertEquals(null, r.jours.first { it.date == "2026-12-18" }.forme)
        assertEquals(FormeJour(vo2max = 52.5, ageForme = 31, chargeAigue = 420, chargeChronique = 380), FormeJour.derniere(r.jours))
    }
}

/** Les routes du site sur la porte signée. */
class ClientMontreTest {
    @Test fun `les lectures passent par la porte, avec leurs parametres`() = runTest {
        val p = FaussePorte(
            Answer(200, """{"jours":[],"nuits":[]}"""),
            Answer(200, """{"seances":[]}"""),
            Answer(200, """{"id":"s1","sport":"velo","debut":1,"dureeS":10,"flux":{"t":[]}}"""),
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
        for (id in listOf("../reglages", "S-1-1000", "s".repeat(81))) {
            try { ClientMontre(p).seance(id); fail() } catch (e: SiteException) { assertEquals(400, e.status) }
        }
        assertTrue(p.appels.isEmpty())
        assertNull(ElementsMontre.fit("F-1", ByteArray(1)))
    }

    @Test fun `effacer une seance, ou tout, avec la confirmation exacte`() = runTest {
        val p = FaussePorte(Answer(200, """{"ok":true}"""), Answer(200, """{"ok":true}"""))
        val c = ClientMontre(p)
        c.efface("s-1-1000")
        c.effaceTout()
        assertEquals(listOf("DELETE /site/app/montre/seance/s-1-1000", "POST /site/app/montre/effacer-tout"), p.appels.map { "${it.first} ${it.second}" })
        assertNull(p.appels[0].third)
        assertEquals("""{"confirmer":true}""", String(p.appels[1].third!!))
    }

    @Test fun `trop de demandes, le mot du site`() = runTest {
        try { ClientMontre(FaussePorte(Answer(429, """{"ok":false,"error":"too soon"}"""))).reglages(); fail() } catch (e: SiteException) {
            assertEquals(429, e.status); assertEquals("too soon", e.error)
        }
    }
}
