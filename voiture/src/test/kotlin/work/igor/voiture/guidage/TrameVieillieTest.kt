package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.PhraseTrame
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.RadarTrame
import work.igor.commun.guidage.SortePhrase
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.VirageTrame

/** La dernière trame du téléphone, avancée du chemin fait depuis (tunnel : vitesse OBD). */
class TrameVieillieTest {
    private val t = Trames.guidee(1, m = 300, resteM = 10_000,
        virage = VirageTrame("tourner-droite", 300, "Tournez à droite", puis = "puis tournez à gauche", puisM = 150, puisPicto = "tourner-gauche")).copy(
        radar = RadarTrame(500, "Radar fixe", 90),
        jonction = JonctionTrame("sortie_droite", 250),
        devant = listOf(PointDevant(SortePoint.Station, 80, "Station"), PointDevant(SortePoint.Station, 900, "Aire")),
        dire = PhraseTrame(1, SortePhrase.Virage, "Dans 300 m, tournez à droite"),
    )

    @Test fun `every distance shrinks by the metres travelled, the time to go in proportion`() {
        val v = TrameVieillie.avance(t, 100.0)
        assertEquals(200, v.virage!!.m)
        assertEquals(9_900, v.reste!!.m)
        assertEquals(1320 * 9_900 / 10_000, v.reste!!.s)
        assertEquals(400, v.radar!!.m)
        assertEquals(150, v.jonction!!.m)
        assertEquals(listOf(800), v.devant.map { it.m })  // la station est passée
        assertNull("une phrase n'est jamais redite", v.dire)
    }

    @Test fun `a passed turn gives way to the next one, a passed radar or junction disappears`() {
        val v = TrameVieillie.avance(t, 600.0)
        // Virage passé (300 m) : « puis tournez à gauche · 150 m » devient le virage, 50 m après le premier.
        assertEquals("Tournez à gauche", v.virage!!.texte)
        assertEquals("tourner-gauche", v.virage!!.picto)
        assertEquals(0, v.virage!!.m)  // 300 + 150 - 600 < 0 : borné à 0
        assertNull(v.virage!!.puis)
        assertNull(v.radar)
        assertNull(v.jonction)  // 250 - 600 < -200
        val w = TrameVieillie.avance(t, 350.0)
        assertEquals(100, w.virage!!.m)
        assertEquals(-100, w.jonction!!.m)  // dedans, encore montrée
    }

    @Test fun `without the next arrow the passed turn stays at zero, nothing guessed`() {
        // Le « puis » sans son pictogramme : on ne devine pas la flèche.
        val sans = Trames.guidee(1, m = 300)
        val v = TrameVieillie.avance(sans, 500.0)
        assertEquals(0, v.virage!!.m); assertEquals("Tournez à droite", v.virage!!.texte)
        // Le reste ne passe jamais sous zéro.
        assertEquals(0, TrameVieillie.avance(sans, 20_000.0).reste!!.m)
    }

    @Test fun `a jam that began behind stays while its tail is ahead`() {
        val b = t.copy(devant = listOf(PointDevant(SortePoint.Bouchon, -50, "Bouchon", long = 400)))
        assertEquals(listOf(-150), TrameVieillie.avance(b, 100.0).devant.map { it.m })
        assertEquals(emptyList<Int>(), TrameVieillie.avance(b, 400.0).devant.map { it.m })
    }

    @Test fun `past the last known turn (and its next one when its arrow is known), by more than 50 m`() {
        // 300 m puis 150 m avec sa flèche : connu jusqu'à 450 m.
        assertFalse(TrameVieillie.depassee(t, 490.0)); assertTrue(TrameVieillie.depassee(t, 510.0))
        // Le « puis » sans flèche : connu jusqu'à 300 m.
        val sans = Trames.guidee(1, m = 300)
        assertFalse(TrameVieillie.depassee(sans, 340.0)); assertTrue(TrameVieillie.depassee(sans, 360.0))
    }
}
