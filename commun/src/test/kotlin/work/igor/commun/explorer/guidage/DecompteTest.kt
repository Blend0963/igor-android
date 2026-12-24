package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Le décompte de la distance du guidage (croquis 176, 22 décembre) : le mètre un par un, de 999 m à 0 m, entre deux
 * positions du GPS. L'horloge est donnée (des millisecondes) : rien ne dépend de l'heure réelle.
 */
class DecompteTest {
    // --- le texte ---

    @Test fun `sous le kilometre, le metre entier, un par un`() {
        assertEquals("999 m", DistanceFluide.texte(999.9))
        assertEquals("999 m", DistanceFluide.texte(999.0))
        assertEquals("998 m", DistanceFluide.texte(998.99))
        assertEquals("437 m", DistanceFluide.texte(437.4))
        assertEquals("12 m", DistanceFluide.texte(12.0))
        assertEquals("1 m", DistanceFluide.texte(1.2))
        assertEquals("0 m", DistanceFluide.texte(0.7))
        assertEquals("0 m", DistanceFluide.texte(-3.0))
        // Chaque mètre a son texte : ni par 5, ni par 10.
        assertEquals(1000, (0..999).map { DistanceFluide.texte(it + 0.5) }.distinct().size)
    }

    @Test fun `au-dessus du kilometre, comme aujourd'hui`() {
        for (m in listOf(1000.0, 1049.0, 1050.0, 1234.0, 9_949.0, 10_000.0, 14_400.0)) assertEquals(Manoeuvres.metres(m), DistanceFluide.texte(m))
        assertEquals("1,4 km", DistanceFluide.texte(1400.0))
    }

    @Test fun `le passage du kilometre ne revient jamais en arriere`() {
        // De 1,2 km à 990 m, mètre par mètre : la valeur lue (en mètres) ne remonte jamais.
        fun lue(t: String): Double = if (t.endsWith(" km")) t.removeSuffix(" km").replace(',', '.').toDouble() * 1000 else t.removeSuffix(" m").toDouble()
        var avant = Double.MAX_VALUE
        var m = 1200.0
        while (m > 990.0) { val v = lue(DistanceFluide.texte(m)); assertTrue("à $m : $v après $avant", v <= avant); avant = v; m -= 0.25 }
        assertEquals("1 km", DistanceFluide.texte(1000.0))
        assertEquals("999 m", DistanceFluide.texte(999.99))
    }

    // --- le décompte entre deux positions ---

    @Test fun `a vitesse constante, la distance descend continument entre deux positions`() {
        val d = Decompte()
        d.releve("v1", 300.0, 10.0, 0)
        assertEquals(300.0, d.affichee(0), 1e-9)
        assertEquals(295.0, d.affichee(500), 1e-9)
        assertEquals(290.0, d.affichee(1000), 1e-9)
        // La position suivante confirme : rien ne saute.
        d.releve("v1", 290.0, 10.0, 1000)
        assertEquals(290.0, d.affichee(1000), 1e-9)
        // À 10 m/s et 60 images par seconde, chaque mètre est montré.
        val vus = (0..1000 step 16).map { DistanceFluide.texte(d.affichee(1000L + it)) }.distinct()
        assertEquals((290 downTo 280).map { "$it m" }, vus)
    }

    @Test fun `arretee, la distance ne bouge pas`() {
        val d = Decompte()
        d.releve("v1", 120.0, 0.0, 0)
        assertEquals(120.0, d.affichee(2500), 1e-9)
        // Une vitesse infime (le bruit du GPS à l'arrêt) ne fait pas décompter.
        d.releve("v1", 120.0, 0.2, 3000)
        assertEquals(120.0, d.affichee(5000), 1e-9)
    }

    @Test fun `une position vieille de plus de trois secondes - le decompte se fige`() {
        val d = Decompte()
        d.releve("v1", 500.0, 20.0, 0)
        assertEquals(440.0, d.affichee(3000), 1e-9)
        assertEquals(440.0, d.affichee(3001), 1e-9)
        assertEquals(440.0, d.affichee(60_000), 1e-9)
    }

    @Test fun `petit ecart - recale en douceur, en une seconde, sans jamais remonter`() {
        val d = Decompte()
        d.releve("v1", 300.0, 10.0, 0)
        // Une seconde plus tard on montrait 290 ; le GPS dit 284 (la voiture a accéléré).
        d.releve("v1", 284.0, 12.0, 1000)
        assertEquals(290.0, d.affichee(1000), 1e-9)
        val suite = (1000..2000 step 50).map { d.affichee(it.toLong()) }
        suite.zipWithNext().forEach { (a, b) -> assertTrue("$a puis $b", b < a) }
        // Une seconde après, l'écart est résorbé : la distance est celle du GPS, avancée de sa vitesse.
        assertEquals(284.0 - 12.0, suite.last(), 1e-9)
        assertEquals(284.0 - 12.0 * 1.2, d.affichee(2200), 1e-9)
        // Le pas le plus grand reste celui d'un décompte, pas d'un saut : 6 m d'écart rattrapés en 1 s.
        assertTrue(suite.zipWithNext().maxOf { (a, b) -> a - b } < 1.0)
    }

    @Test fun `le GPS dit un peu plus loin que montre - on attend, on ne remonte pas`() {
        val d = Decompte()
        d.releve("v1", 300.0, 10.0, 0)
        // On montrait 290 ; le GPS dit 294 (la voiture a ralenti).
        d.releve("v1", 294.0, 8.0, 1000)
        assertEquals(290.0, d.affichee(1000), 1e-9)
        assertEquals(290.0, d.affichee(1400), 1e-9)
        // Quand la vraie distance repasse sous ce qui est montré (294 - 8 × 0,5 = 290), le décompte reprend.
        assertEquals(294.0 - 8.0 * 0.75, d.affichee(1750), 1e-9)
        val suite = (1000..3000 step 40).map { d.affichee(it.toLong()) }
        suite.zipWithNext().forEach { (a, b) -> assertTrue(b <= a) }
    }

    @Test fun `grand ecart - la valeur du GPS est prise telle quelle`() {
        val d = Decompte()
        d.releve("v1", 300.0, 10.0, 0)
        d.releve("v1", 180.0, 10.0, 1000) // un saut du GPS, un tunnel
        assertEquals(180.0, d.affichee(1000), 1e-9)
        d.releve("v1", 420.0, 10.0, 2000) // un nouvel itinéraire vers la même manœuvre
        assertEquals(420.0, d.affichee(2000), 1e-9)
    }

    @Test fun `nouvelle manoeuvre - sa distance telle quelle, meme plus grande`() {
        val d = Decompte()
        d.releve("v1", 12.0, 10.0, 0)
        assertEquals(7.0, d.affichee(500), 1e-9)
        d.releve("v2", 1400.0, 10.0, 1000)
        assertEquals(1400.0, d.affichee(1000), 1e-9)
        assertEquals("1,4 km", DistanceFluide.texte(d.affichee(1000)))
        assertEquals(1390.0, d.affichee(2000), 1e-9)
    }

    @Test fun `jamais sous zero`() {
        val d = Decompte()
        d.releve("v1", 15.0, 10.0, 0)
        assertEquals(0.0, d.affichee(2000), 1e-9)
        assertEquals("0 m", DistanceFluide.texte(d.affichee(2900)))
    }

    @Test fun `le passage du kilometre en roulant - 1 km, puis 999 m, 998 m`() {
        val d = Decompte()
        d.releve("v1", 1003.0, 10.0, 0)
        val vus = (0..600 step 20).map { DistanceFluide.texte(d.affichee(it.toLong())) }.distinct()
        assertEquals(listOf("1 km", "999 m", "998 m", "997 m"), vus)
    }

    @Test fun `sans vitesse connue (l'autoradio) - elle se deduit des distances recues`() {
        val d = Decompte()
        d.releve("v1", 300.0, null, 0)
        // Une seule distance : on ne sait pas encore à quelle allure elle descend.
        assertEquals(300.0, d.affichee(900), 1e-9)
        d.releve("v1", 285.0, null, 1000)
        // 15 m en une seconde ; ce que l'on montrait (300) rejoint le GPS en douceur, puis descend à 15 m/s.
        assertEquals(285.0 - 15.0, d.affichee(2000), 1e-9)
        d.releve("v1", 270.0, null, 2000)
        assertEquals(262.5, d.affichee(2500), 1e-9)
    }

    @Test fun `sans vitesse connue - la distance recue ne change plus, le decompte se fige vite`() {
        val d = Decompte()
        d.releve("v1", 300.0, null, 0); d.releve("v1", 285.0, null, 1000); d.releve("v1", 270.0, null, 2000)
        // Plus de trame (la voiture est arrêtée, la trame est la même) : un quart d'intervalle d'avance au plus, pas 3 s.
        val fin = d.affichee(10_000)
        assertTrue("$fin", fin >= 270.0 - 15.0 * 1.25 - 1e-9)
        assertEquals(fin, d.affichee(3300), 1e-9)
        assertTrue(d.fige(3300))
        // La même distance redonnée : la vitesse lue est nulle, plus rien ne bouge.
        d.releve("v1", 270.0, null, 11_000)
        assertEquals(fin, d.affichee(13_000), 1e-9)
    }

    @Test fun `sans vitesse connue - au freinage, pas d'avance qui obligerait a geler longtemps`() {
        val d = Decompte()
        // 15 m/s, puis 10, puis 5, puis l'arrêt à 270 m : la décélération est prolongée, pas la vitesse moyenne.
        d.releve("v1", 300.0, null, 0); d.releve("v1", 285.0, null, 1000); d.releve("v1", 275.0, null, 2000); d.releve("v1", 270.0, null, 3000)
        val arret = d.affichee(60_000)
        assertTrue("$arret", arret >= 269.0)
        // Elle repart : le décompte reprend sans attendre.
        d.releve("v1", 268.0, null, 61_000); d.releve("v1", 262.0, null, 62_000)
        assertEquals(256.0, d.affichee(63_000), 1e-9)
    }

    @Test fun `demi-tour - quand la distance remonte nettement, on la suit`() {
        val d = Decompte()
        d.releve("v1", 100.0, 10.0, 0)
        assertEquals(90.0, d.affichee(1000), 1e-9)
        // Une position qui dit plus loin : peut-être du bruit, on attend sans décompter.
        d.releve("v1", 110.0, 10.0, 1000)
        assertEquals(90.0, d.affichee(1900), 1e-9)
        // Une deuxième de suite : la voiture s'éloigne vraiment. La distance réelle, sans décompte à rebours.
        d.releve("v1", 120.0, 10.0, 2000)
        assertEquals(120.0, d.affichee(2000), 1e-9)
        assertEquals(120.0, d.affichee(2900), 1e-9)
        d.releve("v1", 131.0, 10.0, 3000)
        assertEquals(131.0, d.affichee(3500), 1e-9)
        // Elle revient vers la manœuvre : le décompte reprend.
        d.releve("v1", 121.0, 10.0, 4000)
        assertEquals(111.0, d.affichee(5000), 1e-9)
    }

    @Test fun `bornes - NaN et vitesses absurdes filtres, jamais de texte vide`() {
        val d = Decompte()
        d.releve("v1", Double.NaN, 10.0, 0)
        assertTrue(!d.suit)
        d.releve("v1", 200.0, Double.NaN, 0) // vitesse illisible : comme inconnue
        assertEquals(200.0, d.affichee(900), 1e-9)
        d.releve("v1", Double.POSITIVE_INFINITY, 10.0, 1000) // distance illisible : ignorée
        d.releve("v1", Double.NaN, 10.0, 1000)
        assertEquals(200.0, d.affichee(1000), 1e-9)
        val e = Decompte()
        e.releve("v1", 900.0, 1e9, 0) // 252 km/h au plus
        assertEquals(900.0 - Decompte.VITESSE_MAX, e.affichee(1000), 1e-9)
        val f = Decompte()
        f.releve("v1", 500.0, -40.0, 0)
        assertEquals(500.0, f.affichee(2000), 1e-9)
        f.releve("v1", 500.0, Double.NEGATIVE_INFINITY, 2000)
        assertTrue(!f.affichee(2500).isNaN())
        // Le texte : jamais vide, quoi qu'on lui donne.
        for (m in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -1.0, 0.0, 1e12)) assertTrue("$m", DistanceFluide.texte(m).isNotEmpty())
        assertEquals("0 m", DistanceFluide.texte(Double.NaN))
    }

    @Test fun `le cran - il ne change que quand le texte change`() {
        var m = 12_500.0
        var cran = DistanceFluide.cran(m); var texte = DistanceFluide.texte(m)
        while (m > -2.0) {
            m -= 0.37
            val c = DistanceFluide.cran(m); val t = DistanceFluide.texte(m)
            // Même cran : même texte (on ne refait pas la chaîne). Texte changé : cran changé.
            if (c == cran) assertEquals("à $m", texte, t)
            if (t != texte) assertTrue("à $m", c != cran)
            cran = c; texte = t
        }
        assertEquals(DistanceFluide.cran(Double.NaN), DistanceFluide.cran(0.0))
    }

    @Test fun `ce qui a ete montre ne remonte pas, meme si l'on redemande un instant passe`() {
        val d = Decompte()
        d.releve("v1", 100.0, 10.0, 0)
        assertEquals(90.0, d.affichee(1000), 1e-9)
        assertEquals(90.0, d.affichee(400), 1e-9)
    }

    @Test fun `fige - arretee et recalee, ou position trop vieille`() {
        val d = Decompte()
        assertTrue(d.fige(0)); assertTrue(!d.suit)
        d.releve("v1", 100.0, 10.0, 0)
        assertTrue(d.suit); assertTrue(!d.fige(500)); assertTrue(d.fige(3000))
        d.releve("v1", 92.0, 0.0, 4000) // on montrait 70 : le GPS dit plus loin, on attend, rien ne bouge
        assertTrue(d.fige(4000))
        val e = Decompte()
        e.releve("v1", 100.0, 10.0, 0)
        e.releve("v1", 88.0, 0.0, 1000) // on montrait 90 : 2 m à rattraper, puis plus rien
        assertTrue(!e.fige(1500)); assertTrue(e.fige(2000))
        assertEquals(88.0, e.affichee(2000), 1e-9)
    }

    @Test fun `horloge qui recule ou releve repete - rien ne casse`() {
        val d = Decompte()
        d.releve("v1", 100.0, 10.0, 5000)
        assertEquals(100.0, d.affichee(4000), 1e-9)
        d.releve("v1", 100.0, 10.0, 5000)
        assertEquals(95.0, d.affichee(5500), 1e-9)
        assertEquals(Double.NaN, Decompte().affichee(0), 0.0)
    }

    // --- l'autoradio (souple) : des distances venues par le réseau, avec la vitesse OBD ---

    @Test fun `souple - une trame en retard ne met jamais le decompte en pause`() {
        val d = Decompte(souple = true); val v = 50 / 3.6
        // Une position par seconde ; une sur deux dit jusqu'à 7 m de trop (elle a traîné en route).
        val retards = listOf(0.0, 7.0, 2.0, 0.0, 6.0, 1.0, 5.0, 0.0, 7.0, 0.0, 3.0, 0.0)
        var avant = 300.0; var pire = 0L; var depuis = 0L
        for (t in 0L until 12_000L step 20) {
            if (t % 1000 == 0L) { val i = (t / 1000).toInt(); d.releve("v1", 300 - v * i + retards[i], v, t) }
            val m = d.affichee(t)
            assertTrue("à $t : $m après $avant", m <= avant)
            if (m < avant) depuis = t else pire = maxOf(pire, t - depuis)
            // Jamais loin de la vérité.
            assertTrue("à $t : $m pour ${300 - v * t / 1000}", abs(m - (300 - v * t / 1000)) < 8.0)
            avant = m
        }
        assertTrue("$pire ms sans bouger", pire <= 40)
    }

    @Test fun `souple - arretee, elle ne bouge pas, et un demi-tour se voit`() {
        val d = Decompte(souple = true)
        d.releve("v1", 120.0, 0.0, 0); assertEquals(120.0, d.affichee(2500), 1e-9)
        d.releve("v1", 124.0, 0.0, 3000); assertEquals(120.0, d.affichee(5000), 1e-9)
        d.releve("v1", 160.0, 5.0, 6000); assertEquals(160.0, d.affichee(6000), 1e-9)
    }

    @Test fun `passe la manoeuvre, la distance du dessin continue sous zero, le chiffre non`() {
        val d = Decompte(souple = true)
        d.releve("v1", 5.0, 10.0, 0)
        assertEquals(0.0, d.affichee(1000), 1e-9); assertEquals(-5.0, d.prolongee(1000), 1e-9)
        d.releve("v1", -5.0, 10.0, 1000)
        assertEquals(0.0, d.affichee(1500), 1e-9); assertEquals(-10.0, d.prolongee(1500), 1e-9)
    }
}
