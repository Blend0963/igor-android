package work.igor.voiture.trajet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.voiture.Trajet
import work.igor.voiture.obd.FausseMemoire

/** La reprise intelligente du trajet : la règle seule, la fusion, puis le suivi d'un arrêt à l'autre. */
class RepriseTest {
    private val min = 60_000L
    private val h = 3_600_000L

    private fun s(
        arret: Long, guidage: Boolean = false, rapide: Boolean = false, capAvant: Double? = null, capApres: Double? = null,
        maison: Boolean? = false, capFini: Boolean = false, avantGuide: Boolean = false, arrive: Boolean = false, proposer: Boolean = true,
    ) = Situation(arret, guidage, rapide, capAvant, capApres, maison, capFini, avantGuide, arrive, proposer)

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
        assertEquals(Decision.Nouveau, Reprise.decide(s(3 * h + 1, rapide = true)))
    }

    @Test fun `au-dela de 3 h avec un guidage non arrive on demande quand meme (nuit d'etape)`() {
        assertEquals(Decision.Question, Reprise.decide(s(11 * h, avantGuide = true)))
        assertEquals(Decision.Question, Reprise.decide(s(11 * h, guidage = true)))
        assertEquals(Decision.Nouveau, Reprise.decide(s(11 * h, avantGuide = true, arrive = true)))
    }

    @Test fun `la destination atteinte fait toujours un nouveau trajet`() {
        assertEquals(Decision.Nouveau, Reprise.decide(s(10 * min, rapide = true, capAvant = 90.0, capApres = 90.0, arrive = true)))
        assertEquals(Decision.Nouveau, Reprise.decide(s(60 * min, arrive = true)))
    }

    @Test fun `un guidage non arrive a l'arret suffit pour reprendre seul`() {
        assertEquals(Decision.Reprise, Reprise.decide(s(30 * min, avantGuide = true)))
    }

    @Test fun `reglage coupe, jamais de question mais la reprise seule reste`() {
        assertEquals(Decision.Reprise, Reprise.decide(s(20 * min, rapide = true, proposer = false)))
        assertEquals(Decision.Nouveau, Reprise.decide(s(20 * min, proposer = false)))
        assertEquals(Decision.Nouveau, Reprise.decide(s(90 * min, guidage = true, proposer = false)))
        assertEquals(Decision.Nouveau, Reprise.decide(s(11 * h, avantGuide = true, proposer = false)))
    }

    @Test fun `le choix par defaut d'une question sans reponse`() {
        assertTrue(Reprise.defautReprise(s(60 * min, avantGuide = true)))
        assertTrue(Reprise.defautReprise(s(60 * min, rapide = true)))
        assertFalse(Reprise.defautReprise(s(60 * min, capAvant = 90.0, capApres = 90.0)))
        assertFalse(Reprise.defautReprise(s(60 * min)))
    }

    @Test fun `un arret a la maison fait toujours un nouveau trajet`() {
        assertEquals(Decision.Nouveau, Reprise.decide(s(5 * min, guidage = true, rapide = true, maison = true)))
    }

    @Test fun `maison inconnue, la vitesse ou le cap seuls font poser la question, le guidage suffit`() {
        assertEquals(Decision.Question, Reprise.decide(s(5 * min, rapide = true, maison = null)))
        assertEquals(Decision.Question, Reprise.decide(s(5 * min, capAvant = 90.0, capApres = 95.0, maison = null)))
        assertEquals(Decision.Reprise, Reprise.decide(s(5 * min, guidage = true, maison = null)))
    }

    @Test fun `une heure qui recule fait poser la question`() {
        assertEquals(Decision.Question, Reprise.decide(s(-5 * min, guidage = true)))
    }

    @Test fun `le texte des pauses`() {
        assertEquals("", Reprise.pauses(0, 0))
        assertEquals("1 pause · 12 min", Reprise.pauses(1, 12 * min))
        assertEquals("2 pauses · 1 h 05", Reprise.pauses(2, 65 * min))
    }

    @Test fun `les textes de la question et de l'encart`() {
        val q = QuestionReprise(52, 214.04, "Lyon", defautReprise = true)
        assertEquals("Reprendre le trajet vers Lyon ?", Reprise.titre(q))
        assertEquals("Reprendre le trajet ?", Reprise.titre(q.copy(vers = null)))
        assertEquals("Arrêt de 52 min · 214 km avant", Reprise.detail(q))
        assertEquals("Arrêt de 1 h 05 · 40,2 km avant", Reprise.detail(QuestionReprise(65, 40.24)))
        val e = Reprise.encart(PasReprise(null, q))!!
        assertTrue(e.question); assertEquals(listOf("Oui", "Nouveau trajet"), e.boutons.map { it.texte })
        assertEquals("Sans réponse, le trajet sera repris.", e.pied)
        // Le bandeau dit que c'est fait ; un petit « Annuler » avec le compte à rebours (retour du 18 déc. 2026).
        val r = Reprise.encart(PasReprise(null, bandeau = BandeauReprise(true, "1 pause · 12 min", 52)))!!
        assertEquals("Trajet repris", r.titre); assertEquals("1 pause · 12 min", r.detail)
        assertEquals("Annuler · 52 s", r.boutons.single().texte); assertFalse(r.boutons.single().reprendre)
        val n = Reprise.encart(PasReprise(null, bandeau = BandeauReprise(false, "", 3)))!!
        assertEquals("Nouveau trajet", n.titre); assertEquals("Annuler · 3 s", n.boutons.single().texte); assertTrue(n.boutons.single().reprendre)
        assertNull(Reprise.encart(PasReprise(null)))
    }

    // ── La fusion ────────────────────────────────────────────────────────────────────────────────────────────────

    @Test fun `the head unit shows the whole resumed trip and not the new part alone`() {
        val avant = trajet(0, 3_600_000, 100.0)
        val apres = trajet(4_200_000, 4_800_000, 10.0, actif = true)
        val cumul = TrajetCumule(Reprise.fusionne(avant, apres), 1, 600_000)
        val repris = PasReprise(cumul, decision = Decision.Reprise)
        assertEquals(110.0, Reprise.trajetAffiche(repris, apres)!!.distanceKm, 1e-9)
        assertEquals(0L, Reprise.trajetAffiche(repris, apres)!!.startMs)
        // Nouveau trajet, question en cours ou rien : le trajet tel quel.
        assertEquals(10.0, Reprise.trajetAffiche(repris.copy(decision = Decision.Nouveau), apres)!!.distanceKm, 1e-9)
        assertEquals(10.0, Reprise.trajetAffiche(repris.copy(decision = Decision.Question), apres)!!.distanceKm, 1e-9)
        assertEquals(10.0, Reprise.trajetAffiche(null, apres)!!.distanceKm, 1e-9)
        assertEquals(null, Reprise.trajetAffiche(repris, null))
    }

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
    private val maison = PointGeo(45.0, 5.0)
    private val aire = PointGeo(46.0, 4.8)
    private val lyon = PointGeo(45.76, 4.84)
    private val sans = GuidageReprise.AUCUN
    private fun versLyon(arrive: Boolean = false) = GuidageReprise(true, "Lyon", lyon, arrive)

    /** Un premier trajet de 0 à 30 min, fermé à [ou] ; [vite] : à 120 km/h juste avant l'arrêt ; [guidage] pendant le trajet. */
    private fun premier(vite: Boolean = false, cap: Double = 90.0, ou: PointGeo = aire, guidage: GuidageReprise = sans): Trajet {
        val t = trajet(0, 30 * min, 40.0)
        suivi.pas(min, trajet(0, min, 1.0, actif = true), guidage, maison)
        suivi.allure(25 * min, if (vite) 120.0 else 70.0, cap, ou)
        suivi.allure(29 * min, 50.0, cap, ou)
        suivi.pas(29 * min, trajet(0, 29 * min, 39.0, actif = true), guidage, maison)
        suivi.trajetFini(t)
        return t
    }

    private fun pas(a: Long, t: Trajet?, g: GuidageReprise = sans, proposer: Boolean = true) = suivi.pas(a, t, g, maison, proposer)

    @Test fun `sans trajet precedent rien n'est demande`() {
        val p = pas(10 * min, trajet(5 * min, 10 * min, 3.0, actif = true), versLyon())
        assertNull(p.question); assertNull(p.bandeau); assertFalse(p.envoyerReprise); assertEquals(0, p.trajet!!.pauses)
    }

    @Test fun `scenario 4, aire d'autoroute, la reprise seule avec son bandeau puis l'envoi`() {
        premier(vite = true)
        val b = trajet(42 * min, 43 * min, 1.0, actif = true)
        val p = pas(43 * min, b)
        assertEquals(Decision.Reprise, p.decision); assertNull(p.question)
        assertFalse(p.envoyerReprise)   // pas encore : le temps de changer d'avis
        assertEquals(BandeauReprise(true, "1 pause · 12 min", 8), p.bandeau)
        assertEquals(41.0, p.trajet!!.trajet.distanceKm, 1e-9); assertEquals(0L, p.trajet!!.trajet.startMs)
        val apres = pas(44 * min + 1, b)
        assertTrue(apres.envoyerReprise); assertNull(apres.bandeau)
        assertFalse(pas(45 * min, b).envoyerReprise)
    }

    @Test fun `scenario 4, guidage non arrive pendant le trajet precedent, reprise seule meme si le telephone se tait`() {
        premier(guidage = versLyon())
        val p = pas(50 * min, trajet(50 * min, 50 * min, 0.0, actif = true))
        assertEquals(Decision.Reprise, p.decision)
    }

    @Test fun `scenario 4, guidage repris au depart, reprise seule`() {
        premier()
        val p = pas(50 * min, trajet(50 * min, 50 * min, 0.0, actif = true), versLyon())
        assertEquals(Decision.Reprise, p.decision)
    }

    @Test fun `scenario 9, nouveau trajet touche pendant le bandeau, rien n'est envoye, puis reprendre est encore possible`() {
        premier(vite = true)
        val b = trajet(42 * min, 43 * min, 1.0, actif = true)
        pas(43 * min, b)
        assertTrue(suivi.repond(false, 43 * min + 3_000))
        val p = pas(43 * min + 4_000, b)
        assertEquals(Decision.Nouveau, p.decision); assertEquals(BandeauReprise(false, "", 7), p.bandeau); assertEquals(0, p.trajet!!.pauses)
        assertTrue(suivi.repond(true, 43 * min + 8_000))
        assertEquals(Decision.Reprise, pas(43 * min + 9_000, b).decision)
        assertTrue(pas(43 * min + 17_000, b).envoyerReprise)
        // Le temps passé et la reprise dite : plus de retour.
        assertFalse(suivi.repond(false, 45 * min))
    }

    @Test fun `scenario 2, a la maison jamais de question ni de bandeau`() {
        premier(vite = true, ou = PointGeo(45.001, 5.001))
        val p = pas(43 * min, trajet(42 * min, 43 * min, 1.0, actif = true), versLyon())
        assertEquals(Decision.Nouveau, p.decision); assertNull(p.question); assertNull(p.bandeau); assertFalse(p.envoyerReprise)
    }

    @Test fun `scenario 3, destination atteinte annoncee, nouveau trajet`() {
        premier(guidage = versLyon(arrive = true))
        val p = pas(50 * min, trajet(50 * min, 50 * min, 0.0, actif = true))
        assertEquals(Decision.Nouveau, p.decision); assertNull(p.question); assertNull(p.bandeau)
    }

    @Test fun `scenario 3, arrete a moins de 300 m de la destination, nouveau trajet`() {
        premier(vite = true, ou = PointGeo(45.761, 4.841), guidage = versLyon())
        val p = pas(70 * min, trajet(70 * min, 70 * min, 0.0, actif = true))
        assertEquals(Decision.Nouveau, p.decision); assertNull(p.question)
    }

    @Test fun `la vitesse de plus de 5 min avant l'arret ne compte pas`() {
        suivi.allure(20 * min, 130.0, 90.0, aire)
        suivi.allure(29 * min, 50.0, 90.0, aire)
        suivi.trajetFini(trajet(0, 30 * min, 40.0))
        assertEquals(Decision.Attendre, pas(43 * min, trajet(42 * min, 43 * min, 1.0, actif = true)).decision)
    }

    @Test fun `le meme cap se juge une fois la voiture lancee`() {
        premier(cap = 90.0)
        val b = trajet(42 * min, 42 * min, 0.0, actif = true)
        assertEquals(Decision.Attendre, pas(42 * min, b).decision)
        suivi.allure(42 * min + 5_000, 5.0, 270.0, aire)   // trop lent : le cap ne compte pas encore
        assertEquals(Decision.Attendre, pas(42 * min + 6_000, b).decision)
        suivi.allure(42 * min + 20_000, 40.0, 100.0, aire)
        assertEquals(Decision.Reprise, pas(42 * min + 21_000, b).decision)
    }

    @Test fun `le cap se calcule entre deux positions du GPS`() {
        suivi.allure(28 * min, 50.0, null, PointGeo(45.5, 5.0))
        suivi.allure(29 * min, 50.0, null, PointGeo(45.5, 5.01))   // vers l'est : 90°
        suivi.trajetFini(trajet(0, 30 * min, 40.0))
        val b = trajet(42 * min, 42 * min, 0.0, actif = true)
        pas(42 * min, b)
        suivi.allure(42 * min + 10_000, 40.0, null, PointGeo(45.5, 5.02))
        suivi.allure(42 * min + 20_000, 40.0, null, PointGeo(45.5, 5.03))
        assertEquals(Decision.Reprise, pas(42 * min + 21_000, b).decision)
    }

    @Test fun `scenario 5, sans indice la question est posee et dite une fois`() {
        premier(cap = 90.0)
        val b = trajet(42 * min, 42 * min, 0.0, actif = true)
        pas(42 * min, b)
        val p = pas(42 * min + SuiviReprise.ATTENTE_CAP_MS + 1, b)
        assertEquals(Decision.Question, p.decision); assertEquals(12, p.question!!.arretMin); assertTrue(p.direQuestion)
        assertNull(p.question!!.vers); assertFalse(p.question!!.defautReprise)
        assertFalse(pas(42 * min + SuiviReprise.ATTENTE_CAP_MS + 2_000, b).direQuestion)
    }

    @Test fun `scenario 5, de 45 min a 3 h la question dit vers ou l'on allait`() {
        premier(guidage = versLyon())
        val p = pas(91 * min, trajet(90 * min, 91 * min, 1.0, actif = true))
        assertEquals("Lyon", p.question!!.vers); assertTrue(p.question!!.defautReprise)
    }

    @Test fun `scenario 6, une nuit d'etape avec un guidage non arrive pose la question`() {
        premier(guidage = versLyon())
        val p = pas(12 * h, trajet(12 * h, 12 * h, 0.0, actif = true))
        assertEquals(Decision.Question, p.decision); assertEquals("Lyon", p.question!!.vers)
    }

    @Test fun `scenario 6, plus de 3 h sans guidage, nouveau trajet`() {
        premier(vite = true)
        assertEquals(Decision.Nouveau, pas(5 * h, trajet(5 * h, 5 * h, 0.0, actif = true)).decision)
    }

    @Test fun `oui a la question reprend, l'envoi suit le bandeau`() {
        premier()
        val b = trajet(90 * min, 91 * min, 1.0, actif = true)
        assertNotNull(pas(91 * min, b).question)
        assertTrue(suivi.repond(true, 92 * min))
        val p = pas(92 * min, b)
        assertNull(p.question); assertEquals(1, p.trajet!!.pauses); assertEquals("1 pause · 1 h 00", p.trajet!!.texte)
        assertEquals(BandeauReprise(true, "1 pause · 1 h 00", 8), p.bandeau)
        assertTrue(pas(93 * min, b).envoyerReprise)
    }

    @Test fun `nouveau trajet a la question ne cumule rien`() {
        premier()
        val b = trajet(90 * min, 91 * min, 1.0, actif = true)
        pas(91 * min, b)
        assertTrue(suivi.repond(false, 91 * min))
        val p = pas(92 * min, b)
        assertNull(p.question); assertEquals(0, p.trajet!!.pauses); assertEquals(1.0, p.trajet!!.trajet.distanceKm, 1e-9)
        assertFalse(p.envoyerReprise)
    }

    @Test fun `scenario 7, la question sans reponse au bout de 20 s, nouveau trajet par defaut`() {
        premier()
        val b = trajet(90 * min, 91 * min, 1.0, actif = true)
        pas(91 * min, b)
        val p = pas(91 * min + SuiviReprise.QUESTION_TENUE_MS + 1, b)
        assertNull(p.question); assertEquals(Decision.Nouveau, p.decision); assertEquals(BandeauReprise(false, "", 8), p.bandeau)
    }

    @Test fun `scenario 7, sans reponse apres l'autoroute, reprise par defaut, puis envoi`() {
        premier(vite = true)
        val b = trajet(90 * min, 91 * min, 1.0, actif = true)
        assertNotNull(pas(91 * min, b).question); assertNotNull(pas(91 * min + 19_000, b).question)
        val p = pas(91 * min + 21_000, b)
        assertEquals(Decision.Reprise, p.decision); assertNull(p.question); assertNotNull(p.bandeau)
        val fin = pas(91 * min + 30_000, b)
        assertTrue(fin.envoyerReprise); assertNull(fin.bandeau)
    }

    @Test fun `la croix efface la question tout de suite, avec le choix par defaut`() {
        premier(vite = true)
        val b = trajet(90 * min, 91 * min, 1.0, actif = true)
        pas(91 * min, b)
        suivi.ferme(91 * min + 2_000)
        val p = pas(91 * min + 3_000, b)
        assertNull(p.question); assertNull(p.bandeau); assertNull(Reprise.encart(p))
        assertEquals(Decision.Reprise, p.decision); assertTrue(p.envoyerReprise)
        assertFalse(pas(91 * min + 4_000, b).envoyerReprise)
    }

    @Test fun `la croix efface le bandeau sans changer le choix`() {
        premier()
        suivi.ferme(90 * min)   // rien à l'écran : sans effet
        val b = trajet(90 * min, 91 * min, 1.0, actif = true)
        pas(91 * min, b); suivi.repond(false, 91 * min)
        suivi.ferme(91 * min + 1_000)
        val p = pas(91 * min + 2_000, b)
        assertNull(p.bandeau); assertEquals(Decision.Nouveau, p.decision); assertFalse(p.envoyerReprise)
    }

    @Test fun `reglage coupe, ni question ni bandeau hors reprise seule`() {
        premier()
        val p = pas(91 * min, trajet(90 * min, 91 * min, 1.0, actif = true), proposer = false)
        assertEquals(Decision.Nouveau, p.decision); assertNull(p.question); assertNull(p.bandeau)
    }

    @Test fun `trois troncons repris font deux pauses`() {
        premier(vite = true)
        val b = trajet(40 * min, 70 * min, 30.0, actif = true)
        pas(40 * min, b, versLyon())
        suivi.allure(69 * min, 120.0, 90.0, aire)
        assertTrue(suivi.trajetFini(b.copy(active = false)))   // fini avant la fin de la minute : la reprise part là
        assertEquals(1, suivi.dernier!!.pauses)
        val c = trajet(85 * min, 86 * min, 2.0, actif = true)
        val p = pas(86 * min, c)
        assertEquals(2, p.trajet!!.pauses); assertEquals("2 pauses · 25 min", p.trajet!!.texte)
        assertEquals(72.0, p.trajet!!.trajet.distanceKm, 1e-9)
    }

    @Test fun `entre deux trajets le dernier montre est le cumul`() {
        premier(vite = true)
        val b = trajet(40 * min, 70 * min, 30.0, actif = true)
        pas(40 * min, b, versLyon())
        suivi.trajetFini(b.copy(active = false))
        val p = pas(75 * min, null)
        assertEquals(70.0, p.trajet!!.trajet.distanceKm, 1e-9); assertFalse(p.trajet!!.trajet.active); assertEquals("1 pause · 10 min", p.trajet!!.texte)
    }

    @Test fun `un trajet fini deja vu est sans effet (le lancement de l'application)`() {
        val t = premier(vite = true)
        assertFalse(suivi.trajetFini(t))
        suivi = SuiviReprise(memoire)
        assertFalse(suivi.trajetFini(t))
        assertEquals(Decision.Reprise, pas(43 * min, trajet(42 * min, 43 * min, 1.0, actif = true)).decision)
    }

    @Test fun `scenario 8, l'application arretee pendant la pause garde l'allure, la position et le guidage`() {
        // Le trajet roule ; l'application est tuée avant qu'il ne se ferme (contact coupé).
        suivi.pas(min, trajet(0, min, 1.0, actif = true), versLyon(), maison)
        suivi.allure(28 * min, 120.0, 90.0, aire)
        suivi = SuiviReprise(memoire)
        // Relancée, SuiviTrajet ferme le trajet gardé : il arrive à la reprise au premier état.
        suivi.trajetFini(trajet(0, 30 * min, 40.0))
        suivi = SuiviReprise(memoire)
        val b = trajet(52 * min, 53 * min, 1.0, actif = true)
        val p = pas(53 * min, b)
        // 22 min d'arrêt, le guidage vers Lyon pas arrivé, gardés malgré deux relances : reprise seule.
        assertEquals(Decision.Reprise, p.decision)
        assertEquals(1, p.trajet!!.pauses)
    }

    @Test fun `scenario 8, la decision et le bandeau survivent a l'application tuee`() {
        premier(vite = true)
        suivi = SuiviReprise(memoire)
        val b = trajet(42 * min, 43 * min, 1.0, actif = true)
        assertEquals(Decision.Reprise, pas(43 * min, b).decision)
        suivi = SuiviReprise(memoire)
        val p = pas(43 * min + 5_000, b)
        assertEquals(1, p.trajet!!.pauses); assertFalse(p.envoyerReprise); assertNotNull(p.bandeau)
        assertTrue(pas(44 * min + 1, b).envoyerReprise)
        suivi = SuiviReprise(memoire)
        assertFalse(pas(45 * min, b).envoyerReprise)
    }

    @Test fun `l'ancienne forme gardee se lit encore`() {
        memoire.ecrit(SuiviReprise.CLE_PRECEDENT, "0|0|${25 * min}|90.0|" + GardeTrajet.encode(trajet(0, 30 * min, 40.0)))
        memoire.ecrit(SuiviReprise.CLE_ALLURE, "|")
        suivi = SuiviReprise(memoire)
        suivi.allure(42 * min, 50.0, null, aire)
        assertEquals(Decision.Reprise, pas(43 * min, trajet(42 * min, 43 * min, 1.0, actif = true)).decision)
    }

    @Test fun `une memoire abimee repart de zero sans tomber`() {
        memoire.ecrit(SuiviReprise.CLE_PRECEDENT, "n'importe quoi|||")
        memoire.ecrit(SuiviReprise.CLE_COURANT, "x|y|z")
        memoire.ecrit(SuiviReprise.CLE_ALLURE, "a|b|c|d|e|f|g|h|i|j")
        suivi = SuiviReprise(memoire)
        val p = pas(10 * min, trajet(5 * min, 10 * min, 3.0, actif = true), versLyon())
        assertNull(p.question); assertEquals(0, p.trajet!!.pauses)
    }

    @Test fun `oublier efface tout`() {
        premier(vite = true)
        suivi.oublie()
        assertNull(memoire.lit(SuiviReprise.CLE_PRECEDENT))
        val p = pas(43 * min, trajet(42 * min, 43 * min, 1.0, actif = true), versLyon())
        assertEquals(0, p.trajet!!.pauses); assertFalse(p.envoyerReprise)
    }
}
