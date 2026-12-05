package work.igor.voiture.trajet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.Trajet
import work.igor.voiture.obd.FausseMemoire

/** La reprise intelligente du trajet : la règle seule, la fusion, puis le suivi d'un arrêt à l'autre. */
class RepriseTest {
    private val min = 60_000L
    private val h = 3_600_000L

    private fun s(
        arret: Long, guidage: Boolean = false, rapide: Boolean = false, capAvant: Double? = null, capApres: Double? = null,
        maison: Boolean? = false, capFini: Boolean = false,
    ) = Situation(arret, guidage, rapide, capAvant, capApres, maison, capFini)

    // ── La règle ─────────────────────────────────────────────────────────────────────────────────────────────────

    @Test fun `moins de 45 min avec le guidage encore actif reprend seul`() {
        assertEquals(Decision.Reprise, Reprise.decide(s(20 * min, guidage = true)))
    }

    @Test fun `moins de 45 min apres avoir roule a plus de 90 reprend seul`() {
        assertEquals(Decision.Reprise, Reprise.decide(s(44 * min, rapide = true)))
    }

    @Test fun `moins de 45 min dans le meme cap a 45 degres pres reprend seul`() {
        assertEquals(Decision.Reprise, Reprise.decide(s(10 * min, capAvant = 350.0, capApres = 30.0)))
        assertEquals(Decision.Reprise, Reprise.decide(s(10 * min, capAvant = 90.0, capApres = 135.0)))
    }

    @Test fun `moins de 45 min sans aucune condition pose la question`() {
        assertEquals(Decision.Question, Reprise.decide(s(10 * min, capAvant = 90.0, capApres = 136.0)))
        assertEquals(Decision.Question, Reprise.decide(s(10 * min)))
    }

    @Test fun `le cap pas encore connu fait attendre puis la question`() {
        assertEquals(Decision.Attendre, Reprise.decide(s(10 * min, capAvant = 90.0)))
        assertEquals(Decision.Question, Reprise.decide(s(10 * min, capAvant = 90.0, capFini = true)))
    }

    @Test fun `entre 45 min et 3 h pose la question meme avec le guidage`() {
        assertEquals(Decision.Question, Reprise.decide(s(45 * min, guidage = true, rapide = true)))
        assertEquals(Decision.Question, Reprise.decide(s(3 * h)))
    }

    @Test fun `au-dela de 3 h c'est un nouveau trajet`() {
        assertEquals(Decision.Nouveau, Reprise.decide(s(3 * h + 1, guidage = true)))
    }

    @Test fun `un arret a la maison fait toujours un nouveau trajet`() {
        assertEquals(Decision.Nouveau, Reprise.decide(s(5 * min, guidage = true, rapide = true, maison = true)))
    }

    @Test fun `sans savoir si l'on est a la maison on demande au lieu de reprendre seul`() {
        assertEquals(Decision.Question, Reprise.decide(s(5 * min, guidage = true, maison = null)))
    }

    @Test fun `une heure qui recule fait poser la question`() {
        assertEquals(Decision.Question, Reprise.decide(s(-5 * min, guidage = true)))
    }

    @Test fun `le texte des pauses`() {
        assertEquals("", Reprise.pauses(0, 0))
        assertEquals("1 pause · 12 min", Reprise.pauses(1, 12 * min))
        assertEquals("2 pauses · 1 h 05", Reprise.pauses(2, 65 * min))
    }

    // ── La fusion ────────────────────────────────────────────────────────────────────────────────────────────────

    private fun trajet(debut: Long, fin: Long, km: Double, actif: Boolean = false, kmh: Double = 100.0, t0100: Double? = null) = Trajet(
        id = debut, active = actif, startMs = debut, endMs = fin, distanceKm = km, drivingSeconds = (fin - debut) / 1000.0 - 60,
        idleSeconds = 60.0, maxSpeedKmh = kmh, maxRpm = 3000.0, maxCoolantC = 90.0, fuelLitres = km / 20, harshAccelerations = 1,
        harshBrakings = 0, overRevs = 0, coldOverRevs = 0, crankVoltage = 10.5, zeroTo100Seconds = t0100, eightyTo120Seconds = null,
        fuelRateLh = if (actif) 4.0 else null, fuelL100 = null,
    )

    @Test fun `la fusion additionne et garde le depart du premier`() {
        val a = trajet(0, 30 * min, 40.0, kmh = 130.0, t0100 = 11.0)
        val b = trajet(50 * min, 80 * min, 30.0, actif = true, kmh = 110.0, t0100 = 10.2)
        val f = Reprise.fusionne(a, b)
        assertEquals(a.id, f.id); assertEquals(0L, f.startMs); assertEquals(80 * min, f.endMs)
        assertEquals(70.0, f.distanceKm, 1e-9); assertEquals(3.5, f.fuelLitres, 1e-9)
        assertEquals(130.0, f.maxSpeedKmh, 0.0); assertEquals(10.2, f.zeroTo100Seconds!!, 0.0)
        assertEquals(2, f.harshAccelerations); assertTrue(f.active); assertEquals(4.0, f.fuelRateLh!!, 0.0)
    }

    // ── Le suivi ─────────────────────────────────────────────────────────────────────────────────────────────────

    private val memoire = FausseMemoire()
    private var suivi = SuiviReprise(memoire)

    /** Un premier trajet de 0 à 30 min, fermé ; [vite] : à 120 km/h juste avant l'arrêt. */
    private fun premier(vite: Boolean = false, cap: Double = 90.0): Trajet {
        suivi.allure(25 * min, if (vite) 120.0 else 70.0, cap)
        suivi.allure(29 * min, 50.0, cap)
        val t = trajet(0, 30 * min, 40.0)
        suivi.trajetFini(t)
        return t
    }

    @Test fun `sans trajet precedent rien n'est demande`() {
        val p = suivi.pas(10 * min, trajet(5 * min, 10 * min, 3.0, actif = true), guidageActif = true, aLaMaison = false)
        assertNull(p.question); assertFalse(p.envoyerReprise); assertEquals(0, p.trajet!!.pauses)
    }

    @Test fun `apres une pause rapide le trajet reprend seul et se cumule`() {
        premier(vite = true)
        val b = trajet(42 * min, 43 * min, 1.0, actif = true)
        val p = suivi.pas(43 * min, b, guidageActif = false, aLaMaison = false)
        assertEquals(Decision.Reprise, p.decision); assertTrue(p.envoyerReprise); assertNull(p.question)
        assertEquals(1, p.trajet!!.pauses); assertEquals("1 pause · 12 min", p.trajet!!.texte)
        assertEquals(41.0, p.trajet!!.trajet.distanceKm, 1e-9); assertEquals(0L, p.trajet!!.trajet.startMs)
        // La reprise n'est envoyée qu'une fois.
        assertFalse(suivi.pas(44 * min, b, false, false).envoyerReprise)
    }

    @Test fun `la vitesse de plus de 5 min avant l'arret ne compte pas`() {
        suivi.allure(20 * min, 130.0, 90.0)
        suivi.allure(29 * min, 50.0, 90.0)
        suivi.trajetFini(trajet(0, 30 * min, 40.0))
        val p = suivi.pas(43 * min, trajet(42 * min, 43 * min, 1.0, actif = true), false, false)
        assertEquals(Decision.Attendre, p.decision)
    }

    @Test fun `le meme cap se juge une fois la voiture lancee`() {
        premier(cap = 90.0)
        val b = trajet(42 * min, 42 * min, 0.0, actif = true)
        assertEquals(Decision.Attendre, suivi.pas(42 * min, b, false, false).decision)
        suivi.allure(42 * min + 5_000, 5.0, 270.0)   // trop lent : le cap ne compte pas encore
        assertEquals(Decision.Attendre, suivi.pas(42 * min + 6_000, b, false, false).decision)
        suivi.allure(42 * min + 20_000, 40.0, 100.0)
        val p = suivi.pas(42 * min + 21_000, b, false, false)
        assertEquals(Decision.Reprise, p.decision); assertTrue(p.envoyerReprise)
    }

    @Test fun `le cap oppose ou qui ne vient pas pose la question`() {
        premier(cap = 90.0)
        val b = trajet(42 * min, 42 * min, 0.0, actif = true)
        suivi.pas(42 * min, b, false, false)
        val p = suivi.pas(42 * min + SuiviReprise.ATTENTE_CAP_MS + 1, b, false, false)
        assertEquals(Decision.Question, p.decision); assertNotNull(p.question); assertFalse(p.envoyerReprise)
        assertEquals(12, p.question!!.arretMin)
    }

    @Test fun `oui a la question reprend et envoie la reprise`() {
        premier()
        val b = trajet(90 * min, 91 * min, 1.0, actif = true)
        assertNotNull(suivi.pas(91 * min, b, false, false).question)
        assertTrue(suivi.repond(oui = true))
        val p = suivi.pas(92 * min, b, false, false)
        assertNull(p.question); assertEquals(1, p.trajet!!.pauses); assertEquals("1 pause · 1 h 00", p.trajet!!.texte)
    }

    @Test fun `nouveau trajet a la question ne cumule rien`() {
        premier()
        val b = trajet(90 * min, 91 * min, 1.0, actif = true)
        suivi.pas(91 * min, b, false, false)
        assertFalse(suivi.repond(oui = false))
        val p = suivi.pas(92 * min, b, false, false)
        assertNull(p.question); assertEquals(0, p.trajet!!.pauses); assertEquals(1.0, p.trajet!!.trajet.distanceKm, 1e-9)
    }

    @Test fun `la question sans reponse s'efface et vaut nouveau trajet`() {
        premier()
        val b = trajet(90 * min, 91 * min, 1.0, actif = true)
        suivi.pas(91 * min, b, false, false)
        val p = suivi.pas(91 * min + SuiviReprise.QUESTION_TENUE_MS + 1, b, false, false)
        assertNull(p.question); assertEquals(Decision.Nouveau, p.decision)
        assertFalse(suivi.repond(oui = true))
    }

    @Test fun `trois troncons repris font deux pauses`() {
        premier(vite = true)
        val b = trajet(40 * min, 70 * min, 30.0, actif = true)
        suivi.pas(40 * min, b, true, false)
        suivi.allure(69 * min, 120.0, 90.0)
        suivi.trajetFini(b.copy(active = false))
        assertEquals(1, suivi.dernier!!.pauses)
        val c = trajet(85 * min, 86 * min, 2.0, actif = true)
        val p = suivi.pas(86 * min, c, false, false)
        assertEquals(2, p.trajet!!.pauses); assertEquals("2 pauses · 25 min", p.trajet!!.texte)
        assertEquals(72.0, p.trajet!!.trajet.distanceKm, 1e-9)
    }

    @Test fun `entre deux trajets le dernier montre est le cumul`() {
        premier(vite = true)
        val b = trajet(40 * min, 70 * min, 30.0, actif = true)
        suivi.pas(40 * min, b, true, false)
        suivi.trajetFini(b.copy(active = false))
        val p = suivi.pas(75 * min, null, false, false)
        assertEquals(70.0, p.trajet!!.trajet.distanceKm, 1e-9); assertFalse(p.trajet!!.trajet.active); assertEquals("1 pause · 10 min", p.trajet!!.texte)
    }

    @Test fun `l'application arretee pendant la pause retrouve le trajet precedent et la decision`() {
        premier(vite = true)
        suivi = SuiviReprise(memoire)
        val b = trajet(42 * min, 43 * min, 1.0, actif = true)
        assertEquals(Decision.Reprise, suivi.pas(43 * min, b, false, false).decision)
        suivi = SuiviReprise(memoire)
        val p = suivi.pas(50 * min, b, false, false)
        assertEquals(1, p.trajet!!.pauses); assertFalse(p.envoyerReprise)
    }

    @Test fun `une memoire abimee repart de zero sans tomber`() {
        memoire.ecrit(SuiviReprise.CLE_PRECEDENT, "n'importe quoi|||")
        memoire.ecrit(SuiviReprise.CLE_COURANT, "x|y|z")
        suivi = SuiviReprise(memoire)
        val p = suivi.pas(10 * min, trajet(5 * min, 10 * min, 3.0, actif = true), true, false)
        assertNull(p.question); assertEquals(0, p.trajet!!.pauses)
    }

    @Test fun `oublier efface tout`() {
        premier(vite = true)
        suivi.oublie()
        assertNull(memoire.lit(SuiviReprise.CLE_PRECEDENT))
        val p = suivi.pas(43 * min, trajet(42 * min, 43 * min, 1.0, actif = true), true, false)
        assertEquals(0, p.trajet!!.pauses); assertFalse(p.envoyerReprise)
    }
}
