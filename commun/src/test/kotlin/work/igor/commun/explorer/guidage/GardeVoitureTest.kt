package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import kotlin.random.Random

/**
 * La garde de la voiture (défaut du 11 décembre 2026 : à l'arrêt, la flèche sautait dans la rue d'à côté, faisait
 * demi-tour, changeait de rue). Une voiture ne se téléporte pas : arrêtée, elle reste où elle s'est arrêtée, dans son
 * sens ; en roulant, un relevé impossible est jeté. Lieu inventé.
 */
class GardeVoitureTest {
    private val base = PointGeo(48.80, 2.30)

    /** Un point à [nord] mètres au nord et [est] mètres à l'est de [base]. */
    private fun ici(nord: Double, est: Double = 0.0) = Geodesie.projette(Geodesie.projette(base, 0.0, nord), 90.0, est)

    /** La rue de la voiture (double sens, vers le nord), une parallèle à 20 m, une rue qui la croise à 210 m. */
    private val a = RouteProche("A", listOf(ici(-200.0), ici(2000.0)))
    private val b = RouteProche("B", listOf(ici(-200.0, 20.0), ici(2000.0, 20.0)))
    private val c = RouteProche("C", listOf(ici(210.0, -300.0), ici(210.0, 300.0)))
    private val routes = listOf(a, b, c)

    private fun releve(nord: Double, est: Double, cap: Double?, v: Double, t: Long, precision: Double = 8.0) =
        Releve(ici(nord, est), cap, v, precision, t)

    /** La garde et le repère : chaque relevé gardé va au Glisseur, comme dans la carte. */
    private class Chaine(val routes: List<RouteProche>) {
        val garde = GardeVoiture()
        val glisseur = Glisseur()
        fun pas(r: Releve, obd: Double? = null): Calage {
            val c = garde.recoit(r, obd, routes = routes)
            glisseur.recoit(Cible(c.point, c.cap, if (c.sorte == SorteGarde.TENUE) 0.0 else (obd ?: r.vitesse), r.instant, c.ligne))
            return c
        }
        /** Les images de la flèche d'une seconde. */
        fun images(de: Long): List<Glisse> = (de until de + 1000 step 33).mapNotNull { glisseur.position(it) }
    }

    /** 200 m vers le nord sur A à 14 m/s (un relevé par seconde), du temps 0 à 14 s. */
    private fun Chaine.roule(jusqua: Double = 196.0): Long {
        var t = 0L
        var n = 0.0
        while (n <= jusqua) { pas(releve(n, 1.0, 0.0, 14.0, t)); images(t); n += 14.0; t += 1000 }
        return t
    }

    @Test fun `a l arret, le bruit du GPS (15 m) et ses caps au hasard ne font bouger ni la fleche ni son cap`() {
        val k = Chaine(routes)
        var t = k.roule()
        val hasard = Random(42)
        val tenues = mutableListOf<Calage>()
        val vues = mutableListOf<Glisse>()
        repeat(90) {
            val c = k.pas(releve(200.0 + hasard.nextDouble(-15.0, 15.0), hasard.nextDouble(-15.0, 15.0), hasard.nextDouble(0.0, 360.0),
                hasard.nextDouble(0.0, 1.2), t, precision = 15.0))
            tenues += c
            vues += k.images(t)
            t += 1000
        }
        val premiere = tenues.first()
        assertTrue("tenue à l'arrêt", tenues.all { it.sorte != SorteGarde.PRISE })
        assertTrue("toujours sur A", tenues.all { it.route == "A" })
        assertTrue("position immobile", tenues.all { Geodesie.distance(it.point, premiere.point) < 0.5 })
        assertTrue("cap immobile, vers le nord", tenues.all { Geodesie.ecart(it.cap!!, 0.0) < 1.0 })
        // Et la flèche elle-même, image par image : sur A, vers le nord, sans dériver.
        val premiereVue = vues.first()
        assertTrue("flèche immobile : ${vues.maxOf { Geodesie.distance(it.point, premiereVue.point) }} m",
            vues.all { Geodesie.distance(it.point, premiereVue.point) < 1.0 })
        assertTrue("flèche toujours vers le nord", vues.all { Geodesie.ecart(it.cap!!, 0.0) < 1.0 })
        assertTrue("flèche sur A", vues.all { Geodesie.distance(it.point, ici(Geodesie.distance(base, it.point))) < 1.0 })
    }

    @Test fun `arretee pres d un carrefour et d une parallele a 20 m, elle reste sur sa rue`() {
        val k = Chaine(routes)
        var t = k.roule()
        // Le GPS penche vers la parallèle B et vers la rue C du carrefour (à 10 m devant).
        val hasard = Random(7)
        repeat(60) {
            val c = k.pas(releve(205.0 + hasard.nextDouble(-6.0, 6.0), 17.0 + hasard.nextDouble(-4.0, 4.0), hasard.nextDouble(0.0, 360.0), 0.4, t))
            assertEquals("A", c.route)
            assertEquals(0.0, Geodesie.ecart(c.cap!!, 0.0), 1.0)
            t += 1000
        }
    }

    @Test fun `un saut de 300 m en une seconde est jete, la fleche reste en route`() {
        val k = Chaine(routes)
        var t = k.roule()
        val avant = k.pas(releve(210.0, 1.0, 0.0, 14.0, t)); t += 1000
        val saut = k.pas(releve(224.0, 300.0, 90.0, 14.0, t)); t += 1000
        assertEquals(SorteGarde.JETEE, saut.sorte)
        assertEquals(avant.point, saut.point)
        assertEquals("A", saut.route)
        // Le relevé suivant, de nouveau sur A : pris.
        val suite = k.pas(releve(238.0, 1.0, 0.0, 14.0, t))
        assertEquals(SorteGarde.PRISE, suite.sorte)
        assertEquals(0.0, Geodesie.distance(suite.point, ici(238.0)), 0.5)
    }

    @Test fun `un demi-tour instantane est jete, en roulant comme a l arret`() {
        val k = Chaine(routes)
        var t = k.roule()
        // En roulant à 14 m/s, le cap du GPS se retourne d'un coup : impossible.
        val retourne = k.pas(releve(210.0, 1.0, 180.0, 14.0, t)); t += 1000
        assertEquals(SorteGarde.JETEE, retourne.sorte)
        assertEquals(0.0, Geodesie.ecart(retourne.cap!!, 0.0), 1.0)
        k.pas(releve(224.0, 1.0, 0.0, 14.0, t)); t += 1000
        // À l'arrêt, le GPS dit un demi-tour et un recul de 10 m : la flèche ne bouge pas.
        val arret = k.pas(releve(230.0, 1.0, 0.0, 0.5, t)); t += 1000
        val demiTour = k.pas(releve(220.0, 2.0, 180.0, 1.0, t))
        assertEquals(arret.point, demiTour.point)
        assertEquals(0.0, Geodesie.ecart(demiTour.cap!!, 0.0), 1.0)
        assertEquals("A", demiTour.route)
    }

    @Test fun `au redemarrage la fleche suit, sans attendre un faux depart`() {
        val k = Chaine(routes)
        var t = k.roule()
        repeat(10) { k.pas(releve(200.0, 3.0, 123.0, 0.3, t)); t += 1000 }
        // Un pic du GPS à 2,7 m/s une seule fois : toujours à l'arrêt.
        val pic = k.pas(releve(203.0, 3.0, 0.0, 2.7, t)); t += 1000
        assertEquals(SorteGarde.TENUE, pic.sorte)
        k.pas(releve(203.0, 3.0, 0.0, 0.3, t)); t += 1000
        // Le vrai départ : 3, 5, 7, 9 m/s vers le nord.
        var n = 203.0
        val prises = listOf(3.0, 5.0, 7.0, 9.0).map { v -> n += v; k.pas(releve(n, 2.0, 0.0, v, t)).also { t += 1000 } }
        assertEquals(SorteGarde.TENUE, prises[0].sorte)
        assertTrue(prises.drop(1).all { it.sorte == SorteGarde.PRISE && it.route == "A" })
        assertEquals(0.0, Geodesie.distance(prises.last().point, ici(n)), 0.5)
    }

    @Test fun `avec la vitesse de la prise OBD, un seul releve suffit pour repartir et le GPS ne la contredit pas`() {
        val k = Chaine(routes)
        var t = k.roule()
        // Arrêtée (OBD 0), le GPS croit rouler à 3 m/s : toujours tenue.
        repeat(5) { k.pas(releve(200.0, 4.0, 270.0, 3.0, t), obd = 0.0).also { c -> assertEquals(SorteGarde.TENUE, c.sorte) }; t += 1000 }
        val part = k.pas(releve(204.0, 1.0, 0.0, 0.8, t), obd = 3.5)
        assertEquals(SorteGarde.PRISE, part.sorte)
        assertEquals("A", part.route)
    }

    @Test fun `dans un bouchon au pas, la fleche avance le long de sa rue, jamais en arriere ni de cote`() {
        val k = Chaine(routes)
        var t = k.roule()
        val hasard = Random(3)
        var n = 200.0
        val tenues = mutableListOf<Calage>()
        // 40 s à 1,5 m/s : 60 m, avec 5 m de bruit.
        repeat(40) {
            n += 1.5
            tenues += k.pas(releve(n + hasard.nextDouble(-5.0, 5.0), 1.0 + hasard.nextDouble(-5.0, 5.0), hasard.nextDouble(0.0, 360.0), 1.5, t))
            t += 1000
        }
        val nords = tenues.map { Geodesie.distance(base, it.point) }
        assertTrue("jamais en arrière", nords.zipWithNext().all { (x, y) -> y >= x - 0.01 })
        assertTrue("sur A", tenues.all { Geodesie.distance(it.point, ici(Geodesie.distance(base, it.point))) < 0.5 })
        assertTrue("cap de la rue", tenues.all { Geodesie.ecart(it.cap!!, 0.0) < 1.0 })
        assertTrue("elle a suivi : ${nords.last()} pour $n", nords.last() > n - 20)
    }

    @Test fun `a la sortie d un tunnel, 60 s plus tard et 900 m plus loin, la position est reprise`() {
        val k = Chaine(routes)
        var t = k.roule()
        t += 60_000
        val sortie = k.pas(releve(1100.0, 1.0, 0.0, 14.0, t))
        assertEquals(SorteGarde.PRISE, sortie.sorte)
        assertEquals(0.0, Geodesie.distance(sortie.point, ici(1100.0)), 0.5)
    }

    @Test fun `une position fausse au depart ne bloque pas a jamais - des releves coherents la remplacent`() {
        val k = Chaine(routes)
        var t = 0L
        // L'application rouverte à l'arrêt : la dernière position connue est fausse, à 900 m.
        k.pas(releve(1100.0, 0.0, 45.0, 0.0, t)); t += 1000
        val vus = (0 until 8).map { k.pas(releve(200.0 + it % 2, 1.0, 270.0, 0.0, t)).also { t += 1000 } }
        assertEquals(SorteGarde.JETEE, vus.first().sorte)
        val derniere = vus.last()
        assertTrue("reprise : ${Geodesie.distance(derniere.point, ici(200.0, 1.0))} m", Geodesie.distance(derniere.point, ici(200.0, 1.0)) < 5.0)
        // Arrêtée, le cap ne vient jamais du GPS (270°, faux).
        assertTrue(derniere.cap.let { it == null || Geodesie.ecart(it, 270.0) > 1.0 })
    }

    @Test fun `en roulant, une trace fausse mais suivie (5 releves coherents) finit par etre reprise`() {
        val k = Chaine(routes)
        var t = k.roule()
        // Le GPS se recale à 300 m à l'est (sur aucune route connue) et continue, cohérent.
        val vus = (0 until 6).map { i -> k.pas(releve(210.0 + 14.0 * i, 300.0, 0.0, 14.0, t)).also { t += 1000 } }
        assertTrue(vus.take(4).all { it.sorte == SorteGarde.JETEE })
        assertEquals(SorteGarde.PRISE, vus.last().sorte)
    }

    @Test fun `l estime du tunnel devient la position tenue si la voiture s arrete a la sortie`() {
        val k = Chaine(routes)
        var t = k.roule()
        // 10 s d'estime le long de A, jusqu'à 340 m.
        t += 10_000
        k.garde.estimee(Calage(ici(340.0), 0.0, CalageRoute.ITINERAIRE, true, EtatCalage(), listOf(ici(240.0), ici(740.0))))
        val arret = k.pas(releve(345.0, 6.0, 200.0, 0.5, t + 1000))
        assertNotNull(arret.cap)
        assertTrue("pas de retour en arrière : ${Geodesie.distance(arret.point, ici(340.0))} m", Geodesie.distance(arret.point, ici(340.0)) < 10.0)
        assertEquals(0.0, Geodesie.ecart(arret.cap!!, 0.0), 1.0)
    }
}
