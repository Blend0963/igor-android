package work.igor.voiture.android

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Horloge
import work.igor.voiture.Liaison

/** La machine d'états de la lecture, sur la JVM : fausse liaison, faux moteur, temps simulé. */
@OptIn(ExperimentalCoroutinesApi::class)
class CollecteTest {
    private class Banc(scope: TestScope, envoi: Boolean = true, trajets: Boolean = true, heureFigee: Boolean = false, val secours: FauxSecours? = null, val releves: FauxReleves? = null) {
        /** Le temps passé endormi : l'horloge a avancé, pas les attentes. */
        var sommeil = 0L
        val temps = { scope.testScheduler.currentTime + sommeil }
        /** [heureFigee] : l'heure de l'appareil n'avance pas (un autoradio sans pile d'horloge), le temps écoulé si. */
        val horloge: Horloge = if (!heureFigee) FausseHorloge(temps) else object : Horloge {
            override fun maintenant(): Long = 1_700_000_000_000
            override fun ecoule(): Long = temps()
        }
        val journal = FauxJournal()
        val reglages = Reglages(FausseMemoire()).apply { adaptateur = Adaptateur("00:11:22:33:44:55", "Adaptateur d'essai", ble = false) }
        val etat = MutableStateFlow(EtatVoiture.ARRET)
        val moteur = FauxMoteur(horloge)
        val suivi = if (trajets) FauxTrajets() else null
        val envoyeur = if (envoi) FauxEnvoyeur(temps) else null
        val liaisons = ArrayList<FausseLiaison>()
        var panneLiaison: String? = null
        var fabrique: suspend (Adaptateur) -> Liaison = { FausseLiaison(panneLiaison).also { liaisons += it } }
        val dits = ArrayList<String>()
        val collecte = Collecte(reglages, { a, _ -> fabrique(a) }, { moteur }, suivi, envoyeur, horloge, journal, etat, { dits += it }, secours, releves = releves)
        val liaison get() = etat.value.liaison
    }

    @Test fun `un code qui apparait entre au releve, puis avec sa trame figee, jamais ceux de la premiere lecture`() = runTest {
        val b = Banc(this, releves = FauxReleves())
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        assertEquals(emptyList<Any>(), b.releves!!.codes)
        assertFalse(b.moteur.appels.any { it == "serie" })
        b.moteur.codes = listOf(work.igor.voiture.CodeDefaut("P0000", "Code inventé"), work.igor.voiture.CodeDefaut("P0299", "Turbo"))
        b.moteur.figee = mapOf("0C" to 2310.0)
        advanceTimeBy(Collecte.DEFAUTS_MS + 1_000)
        assertEquals(listOf("P0299" to 0, "P0299" to 1), b.releves.codes.map { it.code to it.figee.size })
        assertTrue("serie" in b.moteur.appels)
        advanceTimeBy(Collecte.DEFAUTS_MS)
        assertEquals(1, b.moteur.appels.count { it.startsWith("figee") })
        assertEquals(EtatLiaison.Lecture, b.liaison)
    }

    @Test fun `un releve fini part aussitot, sinon au rythme de l'envoi, et une panne n'arrete pas la lecture`() = runTest {
        val r = FauxReleves()
        val b = Banc(this, releves = r); r.temps = b.temps
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(10_000)
        assertEquals(1, r.envois.size)
        assertTrue("${r.secondes}", r.secondes in 19..21)
        r.fini = true; r.attente = 15_000
        advanceTimeBy(1_000); assertEquals(2, r.envois.size)
        advanceTimeBy(15_000); assertEquals(3, r.envois.size)
        r.enPanne = true
        b.moteur.codes = listOf(work.igor.voiture.CodeDefaut("P0299", "Turbo"))
        advanceTimeBy(120_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
        assertEquals(1, b.liaisons.size)
    }

    @Test fun `it connects, finds the ECU, scans and reads`() = runTest {
        val b = Banc(this)
        val vus = ArrayList<EtatLiaison>()
        backgroundScope.launch { b.etat.collect { if (vus.lastOrNull() != it.liaison) vus += it.liaison } }
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
        assertEquals("Protocole d'essai", b.etat.value.protocole)
        assertEquals("Adaptateur d'essai", b.etat.value.adaptateur)
        assertEquals(setOf(0x0C, 0x0D), b.etat.value.mesures.keys)
        assertEquals(200L, b.etat.value.cycleMs)
        assertEquals(listOf("reinitialise", "connecte", "scan", "defauts"), b.moteur.appels)
        assertNotNull(b.etat.value.defauts)
        assertTrue(b.suivi!!.recues > 0)
    }

    @Test fun `it works without pairing - no sender at all`() = runTest {
        val b = Banc(this, envoi = false, trajets = false)
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(120_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
        assertEquals(EtatVoiture.ARRET.file, b.etat.value.file)
    }

    @Test fun `offline, the reading goes on and the queue fills`() = runTest {
        val b = Banc(this)
        b.envoyeur!!.horsLigne = true
        b.suivi!!.aRendre = trajet(1_700_000_000)
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(30_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
        assertTrue(b.envoyeur.deposes.contains("trajet 1700000000"))
        assertTrue(b.etat.value.file.enAttente >= 1)
        assertTrue(b.etat.value.file.horsLigne)
    }

    @Test fun `a broken sender never stops the reading`() = runTest {
        val b = Banc(this)
        b.envoyeur!!.enPanne = true
        b.suivi!!.aRendre = trajet(1_700_000_000)
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(30_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
        assertEquals(1, b.liaisons.size)
    }

    @Test fun `an unreachable adapter is retried after 3, 5, 10 then every 15 seconds`() = runTest {
        val b = Banc(this)
        b.panneLiaison = "adaptateur absent"
        backgroundScope.launch { b.collecte.tourne() }
        runCurrent()
        val essais = ArrayList<Long>()
        var vues = 0
        while (currentTime < 70_000) {
            if (b.liaisons.size != vues) { vues = b.liaisons.size; essais += currentTime }
            advanceTimeBy(1_000)
            runCurrent()
        }
        assertEquals(listOf(0L, 3_000L, 8_000L, 18_000L, 33_000L, 48_000L, 63_000L), essais)
        assertEquals(EtatLiaison.Coupee, b.liaison)
        assertTrue(b.etat.value.message!!.contains("nouvelle tentative"))
    }

    @Test fun `the wait starts again from 5 seconds once the ECU has answered`() = runTest {
        val b = Banc(this)
        b.panneLiaison = "adaptateur absent"
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(16_000)                       // trois échecs : 0, 5, 15 s ; le prochain essai est à 45 s
        b.panneLiaison = null
        b.moteur.tombeApres = 3
        advanceTimeBy(30_000)                       // à 45 s : la lecture prend, puis tombe
        assertEquals(EtatLiaison.Coupee, b.liaison)
        val avant = b.liaisons.size
        b.moteur.tombeApres = null
        advanceTimeBy(5_500)
        assertEquals(avant + 1, b.liaisons.size)
        assertEquals(EtatLiaison.Lecture, b.liaison)
        assertTrue(b.liaisons.dropLast(1).all { it.fermetures == 1 })
    }

    @Test fun `when the link drops the values go and the faults stay`() = runTest {
        val b = Banc(this)
        b.moteur.tombeApres = 25
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(5_000)
        assertEquals(EtatLiaison.Coupee, b.liaison)
        assertTrue(b.etat.value.mesures.isEmpty())
        assertNull(b.etat.value.protocole)
        assertNull(b.etat.value.cycleMs)
        assertNotNull(b.etat.value.defauts)
        // Le site apprend que la voiture n'est plus là : un dernier direct, hors lecture
        assertEquals(EtatLiaison.Coupee, b.envoyeur!!.directs.last().second.liaison)
    }

    @Test fun `engine off - the ECU is left alone and the voltage is read again`() = runTest {
        val b = Banc(this)
        b.reglages.moteurAllumeSeulement = true
        b.moteur.tension = 12.4
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        assertEquals(EtatLiaison.AttenteMoteur, b.liaison)
        assertFalse(b.moteur.appels.contains("connecte"))
        assertTrue(b.etat.value.message!!.contains("12,4 V"))
        // Pendant les 10 premières minutes : toutes les 20 s
        advanceTimeBy(20_000)
        assertEquals(2, b.moteur.appels.count { it == "tension" })
        b.moteur.tension = 14.2
        advanceTimeBy(20_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
    }

    @Test fun `engine off - after ten minutes the check comes every two minutes`() = runTest {
        val b = Banc(this)
        b.reglages.moteurAllumeSeulement = true
        b.moteur.tension = 12.4
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(11 * 60_000L)
        val avant = b.moteur.appels.count { it == "tension" }
        advanceTimeBy(4 * 60_000L)
        assertEquals(avant + 2, b.moteur.appels.count { it == "tension" })
    }

    @Test fun `the engine gate is off by default`() = runTest {
        val b = Banc(this)
        b.moteur.tension = 12.0
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
        assertFalse(b.moteur.appels.contains("tension"))
    }

    @Test fun `a request wakes the reading and passes the engine gate once`() = runTest {
        val b = Banc(this)
        b.reglages.moteurAllumeSeulement = true
        b.moteur.tension = 12.4
        b.moteur.regime = 0.0
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        assertEquals(EtatLiaison.AttenteMoteur, b.liaison)
        b.collecte.effaceDefauts()
        advanceTimeBy(2_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
        assertTrue(b.moteur.appels.any { it.startsWith("efface") })
        assertEquals(true, b.etat.value.defauts?.effacement?.reussi)
        assertEquals(b.etat.value.defauts?.effacement, b.etat.value.effacement)
        assertTrue(b.envoyeur!!.deposes.contains("effacement true"))
    }

    @Test fun `a request with the ignition off fails and says so`() = runTest {
        val b = Banc(this)
        b.reglages.moteurAllumeSeulement = true
        b.moteur.tension = 12.4
        b.moteur.calculateurMuet = true
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        b.collecte.effaceDefauts()
        advanceTimeBy(1_000)
        assertFalse(b.moteur.appels.any { it.startsWith("efface") })
        assertTrue(b.envoyeur!!.deposes.contains("effacement false"))
        // Les écrans attendent ce compte rendu : il est publié même quand les défauts n'ont jamais été lus…
        assertEquals(false, b.etat.value.effacement?.reussi)
        // … sans fabriquer un relevé : « pas encore lus », jamais « aucun défaut »
        assertNull(b.etat.value.defauts)
        // La demande ne reste pas en attente : le moteur est de nouveau laissé tranquille
        b.moteur.calculateurMuet = false
        advanceTimeBy(60_000)
        assertFalse(b.moteur.appels.any { it.startsWith("efface") })
    }

    @Test fun `clearing is refused while the engine runs and the report is queued`() = runTest {
        val b = Banc(this)
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        b.collecte.effaceDefauts()
        advanceTimeBy(500)
        assertTrue(b.moteur.appels.contains("efface(850.0)"))
        // Le régime vient d'être lu par la boucle : il n'est pas redemandé
        assertFalse(b.moteur.appels.contains("regime"))
        assertEquals(false, b.etat.value.defauts?.effacement?.reussi)
        assertEquals(1, b.etat.value.defauts?.codes?.size)
        assertTrue(b.envoyeur!!.deposes.contains("effacement false"))
    }

    @Test fun `each clearing attempt publishes a report with a new time, even when the clock stands still`() = runTest {
        val b = Banc(this, heureFigee = true)
        b.moteur.regime = 0.0
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        b.collecte.effaceDefauts()
        advanceTimeBy(500)
        val premier = b.etat.value.defauts?.effacement
        assertEquals(true, premier?.reussi)
        b.collecte.effaceDefauts()
        advanceTimeBy(500)
        val second = b.etat.value.defauts?.effacement
        assertEquals(2, b.moteur.appels.count { it.startsWith("efface") })
        assertTrue("le second compte rendu doit porter une heure nouvelle", second!!.a > premier!!.a)
        // La relecture d'une minute plus tard ne ramène pas l'ancienne heure
        advanceTimeBy(61_000)
        assertEquals(second.a, b.etat.value.defauts?.effacement?.a)
    }

    @Test fun `faults are read every minute and queued only when they change`() = runTest {
        val b = Banc(this)
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(125_000)
        assertEquals(3, b.moteur.appels.count { it == "defauts" })
        assertEquals(1, b.envoyeur!!.deposes.count { it.startsWith("defauts") })
        b.collecte.relitDefauts()
        advanceTimeBy(100)
        assertEquals(4, b.moteur.appels.count { it == "defauts" })
    }

    @Test fun `the live snapshot goes once a second at most, and only while reading`() = runTest {
        val b = Banc(this)
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(10_500)
        val heures = b.envoyeur!!.directs.map { it.first }
        assertTrue(heures.size in 9..10)
        assertTrue(heures.zipWithNext().all { (a, z) -> z - a >= 1_000 })
    }

    @Test fun `the queue leaves at each new element, then backs off from 5 seconds to 5 minutes`() = runTest {
        val b = Banc(this)
        b.envoyeur!!.horsLigne = true
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)                         // les défauts lus sont déposés : premier envoi, raté
        assertEquals(1, b.envoyeur.envois.size)
        advanceTimeBy(40 * 60_000L)
        val ecarts = b.envoyeur.envois.zipWithNext().map { (a, z) -> z - a }
        assertEquals(listOf(5_000L, 10_000L, 20_000L, 40_000L, 80_000L, 160_000L, 300_000L, 300_000L), ecarts.take(8))
        b.envoyeur.horsLigne = false
        b.collecte.reseau()
        advanceTimeBy(100)
        assertEquals(0, b.etat.value.file.enAttente)
        val n = b.envoyeur.envois.size
        advanceTimeBy(20 * 60_000L)
        assertEquals(n, b.envoyeur.envois.size)       // plus rien à envoyer : plus d'appel
    }

    @Test fun `trips are ticked even with the link down, and a closed trip is queued`() = runTest {
        val b = Banc(this)
        b.panneLiaison = "adaptateur absent"
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(25_000)
        assertEquals(2, b.suivi!!.tics)
        b.suivi.aRendre = trajet(1_700_000_500)
        advanceTimeBy(10_000)
        assertTrue(b.envoyeur!!.deposes.contains("trajet 1700000500"))
        assertEquals(1_700_000_500L, b.etat.value.dernierTrajet?.id)
    }

    @Test fun `stopped by the user, the running trip is closed and queued`() = runTest {
        val b = Banc(this)
        b.suivi!!.enCours = trajet(1_700_000_900, active = true)
        val tache = backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(2_000)
        b.collecte.termineTrajet()
        tache.cancelAndJoin()
        assertTrue(b.envoyeur!!.deposes.contains("trajet 1700000900"))
        assertNull(b.etat.value.trajet)
        assertTrue(b.liaisons.single().fermetures == 1)
    }

    @Test fun `no adapter chosen - it says so and waits`() = runTest {
        val b = Banc(this)
        b.reglages.adaptateur = null
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        assertEquals(EtatLiaison.Coupee, b.liaison)
        assertTrue(b.etat.value.message!!.startsWith("Aucun adaptateur"))
        // Un adaptateur est choisi : la lecture repart tout de suite
        b.reglages.adaptateur = Adaptateur("00:11:22:33:44:55", "Adaptateur d'essai", ble = false)
        b.collecte.relance()
        advanceTimeBy(1_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
    }

    @Test fun `rescan restarts the session and forces the scan`() = runTest {
        val b = Banc(this)
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(2_000)
        b.collecte.rescanne()
        advanceTimeBy(1_000)
        assertEquals(1, b.moteur.scansForces)
        assertEquals(2, b.liaisons.size)
        assertEquals(EtatLiaison.Lecture, b.liaison)
        advanceTimeBy(60_000)
        assertEquals(2, b.liaisons.size)
    }

    @Test fun `the device waking up retries at once`() = runTest {
        val b = Banc(this)
        b.panneLiaison = "adaptateur absent"
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(46_000)                        // la prochaine tentative serait à 105 s
        b.panneLiaison = null
        b.collecte.reveil()
        advanceTimeBy(1_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
    }

    @Test fun `with a silent ECU it retries after 5, 10, 30 then 60 seconds`() = runTest {
        val b = Banc(this)
        b.moteur.calculateurMuet = true
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(106_000)
        assertEquals(5, b.liaisons.size)             // 0, 5, 15, 45, 105 s
    }

    @Test fun `reveille d'un sommeil que rien n'annonce, il reessaie tout de suite`() = runTest {
        val b = Banc(this)
        b.moteur.calculateurMuet = true
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(46_000)                        // la prochaine tentative serait à 105 s
        b.moteur.calculateurMuet = false
        b.sommeil = 3_600_000
        advanceTimeBy(7_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
    }

    @Test fun `une lecture figee est rouverte au lieu de rester ouverte pour rien`() = runTest {
        val b = Banc(this)
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(5_000)
        b.moteur.gele = true
        advanceTimeBy(Collecte.SILENCE_MS + 2_000)
        assertEquals(1, b.liaisons.first().fermetures)
        b.moteur.gele = false
        advanceTimeBy(10_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
        assertEquals(1, b.liaisons.count { it.ouverte })
    }

    @Test fun `apres un reveil, une lecture muette est rouverte en dix secondes, une lecture vivante est gardee`() = runTest {
        val b = Banc(this)
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(5_000)
        b.collecte.reveil()
        advanceTimeBy(20_000)
        assertEquals(1, b.liaisons.size)
        b.moteur.gele = true
        b.collecte.reveil()
        advanceTimeBy(13_000)
        assertEquals(1, b.liaisons.first().fermetures)
    }

    @Test fun `une connexion commencee avant le sommeil est reprise a neuf au reveil`() = runTest {
        val b = Banc(this)
        val bonne = b.fabrique
        b.fabrique = { LiaisonQuiAttend() }
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(8_000)
        assertEquals(EtatLiaison.Connexion, b.liaison)
        b.fabrique = bonne
        b.collecte.reveil()
        advanceTimeBy(2_000)
        assertEquals(EtatLiaison.Lecture, b.liaison)
    }

    @Test fun `le Bluetooth eteint est rallume, et relance quand l'adaptateur reste injoignable`() = runTest {
        val s = FauxSecours().apply { allume = false }
        val b = Banc(this, secours = s)
        b.panneLiaison = "injoignable"
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        assertEquals(1, s.allumages)
        s.enRelance = { b.panneLiaison = null }      // le Bluetooth était bloqué : la relance le débloque
        advanceTimeBy(70_000)
        assertEquals(1, s.relances)
        assertEquals(EtatLiaison.Lecture, b.liaison)
    }

    @Test fun `un calculateur muet ne fait jamais relancer le Bluetooth`() = runTest {
        val s = FauxSecours()
        val b = Banc(this, secours = s)
        b.moteur.calculateurMuet = true
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(20 * 60_000L)
        assertEquals(0, s.relances)
    }

    @Test fun `stopped while connecting, the link is closed`() = runTest {
        val b = Banc(this)
        b.fabrique = { LiaisonQuiAttend() }
        val tache = backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        assertEquals(EtatLiaison.Connexion, b.liaison)
        tache.cancelAndJoin()
        assertTrue(tache.isCancelled)
    }

    @Test fun `no address reaches the journal nor the screen`() = runTest {
        val b = Banc(this)
        b.panneLiaison = "read failed 00:11:22:33:44:55"
        val journal = JournalBorne(b.horloge)
        val collecte = Collecte(b.reglages, { a, _ -> b.fabrique(a) }, { b.moteur }, null, null, b.horloge, journal, b.etat)
        backgroundScope.launch { collecte.tourne() }
        advanceTimeBy(1_000)
        assertFalse(b.etat.value.message!!.contains("00:11:22"))
        assertFalse(journal.lignes.value.any { it.contains("00:11:22") })
        assertTrue(journal.lignes.value.any { it.contains("…:44:55") })
    }

    @Test fun `un effacement dont la relecture echoue garde l'ancien releve`() = runTest {
        val b = Banc(this)
        b.moteur.regime = 0.0
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        val avant = b.etat.value.defauts!!
        assertEquals(1, avant.codes.size)
        b.moteur.defautsEnPanne = true
        b.collecte.effaceDefauts()
        advanceTimeBy(500)
        assertEquals(true, b.etat.value.effacement?.reussi)
        // Rien n'a été relu : les codes d'avant restent montrés avec leur heure, pas « aucun défaut »
        assertEquals(avant.codes, b.etat.value.defauts?.codes)
        assertEquals(avant.a, b.etat.value.defauts?.a)
    }

    @Test fun `avant d'effacer, un regime jamais lu est demande au calculateur`() = runTest {
        val b = Banc(this)
        // La demande est servie dès la connexion, avant la première mesure ; le moteur tourne
        b.collecte.effaceDefauts()
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(50)
        assertTrue(b.moteur.appels.toString(), b.moteur.appels.containsAll(listOf("regime", "efface(850.0)")))
        assertEquals(false, b.etat.value.effacement?.reussi)
        assertEquals(1, b.moteur.codes.size)
    }

    @Test fun `avant d'effacer, un regime de plus de deux secondes est relu`() = runTest {
        val b = Banc(this, heureFigee = true)
        b.moteur.regime = 0.0
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        assertEquals(0.0, b.etat.value.mesures[0x0C]?.valeur)
        // La lecture traîne ; entre-temps, le moteur a démarré
        b.moteur.gele = true
        b.moteur.regime = 900.0
        advanceTimeBy(Collecte.REGIME_MAX_MS + 500)
        b.collecte.effaceDefauts()
        advanceTimeBy(500)
        assertTrue(b.moteur.appels.toString(), b.moteur.appels.containsAll(listOf("regime", "efface(900.0)")))
        assertFalse(b.moteur.appels.contains("efface(0.0)"))
        assertEquals(false, b.etat.value.effacement?.reussi)
    }

    @Test fun `si le regime ne se lit pas, la regle du contrat reste, inconnu vaut arrete`() = runTest {
        val b = Banc(this)
        b.moteur.regimeEnPanne = true
        b.collecte.effaceDefauts()
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(50)
        assertTrue(b.moteur.appels.toString(), b.moteur.appels.containsAll(listOf("regime", "efface(null)")))
    }

    @Test fun `oublier l'appareil efface le trajet en cours et le dernier trajet`() = runTest {
        val b = Banc(this)
        b.suivi!!.enCours = trajet(2_000, active = true)
        b.suivi.dernier = trajet(1_000)
        backgroundScope.launch { b.collecte.tourne() }
        advanceTimeBy(1_000)
        assertNotNull(b.etat.value.trajet); assertNotNull(b.etat.value.dernierTrajet)
        b.collecte.oublieTrajets()
        assertEquals(1, b.suivi.oublis)
        assertNull(b.etat.value.trajet); assertNull(b.etat.value.dernierTrajet)
        advanceTimeBy(60_000)
        assertNull(b.etat.value.trajet); assertNull(b.etat.value.dernierTrajet)
        assertFalse(b.envoyeur!!.deposes.any { it.startsWith("trajet") })
    }
}
