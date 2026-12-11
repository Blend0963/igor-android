package work.igor.explorer.ecrans

import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.RouteProche
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.Caleur

/** Le calage branché à la carte : routes lues autour, position calée donnée au repère. Lieu inventé. */
class CaleurTest {
    private val base = PointGeo(48.80, 2.30)
    private fun ici(nord: Double, est: Double = 0.0) = Geodesie.projette(Geodesie.projette(base, 0.0, nord), 90.0, est)
    private fun pos(nord: Double, est: Double, t: Long) = PositionCarte(ici(nord, est), 0.0, 14.0, 8.0, t)

    @Test fun `en voiture le repere est cale sur la route lue dans la carte, a pied il reprend la position brute`() = runTest {
        val c = CarteFactice().apply { routesDuMoteur = listOf(RouteProche("A", listOf(ici(-200.0), ici(2000.0)))) }
        val k = Caleur(c)
        // Premier relevé : les routes sont demandées ; le suivant est calé.
        k.cale(pos(0.0, 6.0, 0), 14.0, null, 25.0, true, this); runCurrent()
        val r = k.cale(pos(15.0, 6.0, 1000), 14.0, null, 25.0, true, this)
        assertEquals("A", r.route)
        assertEquals(0.0, Geodesie.distance(c.positionCalee!!.point, ici(15.0)), 0.5)
        // À pied : la position brute, et le repère le sait.
        k.cale(pos(30.0, 6.0, 2000), 1.2, null, 25.0, false, this)
        assertNull(c.positionCalee)
    }

    /**
     * Le défaut du 11 décembre 2026 : à l'arrêt, le calage rendait la position brute (et son cap du GPS) et le repère
     * la suivait, de la rue d'à côté au demi-tour. En voiture, la position donnée au repère ne bouge plus.
     */
    @Test fun `a l arret en voiture, le repere reste cale ou il s est arrete, malgre le bruit du GPS`() = runTest {
        val c = CarteFactice().apply { routesDuMoteur = listOf(RouteProche("A", listOf(ici(-200.0), ici(2000.0))), RouteProche("B", listOf(ici(-200.0, 20.0), ici(2000.0, 20.0)))) }
        val k = Caleur(c)
        k.cale(pos(0.0, 2.0, 0), 14.0, null, 25.0, true, this); runCurrent()
        k.cale(pos(14.0, 2.0, 1000), 14.0, null, 25.0, true, this)
        val arretee = c.positionCalee!!
        // 30 s arrêtée : le GPS penche vers B, à 15 m près, le cap au hasard.
        val hasard = kotlin.random.Random(5)
        repeat(30) { i ->
            val p = PositionCarte(ici(14.0 + hasard.nextDouble(-15.0, 15.0), 12.0 + hasard.nextDouble(-6.0, 6.0)), hasard.nextDouble(0.0, 360.0), 0.3, 15.0, 2000L + i * 1000)
            k.cale(p, 0.3, null, 25.0, true, this)
            val vu = c.positionCalee
            assertEquals("position tenue", 0.0, Geodesie.distance(vu!!.point, arretee.point), 0.5)
            assertEquals("cap tenu", 0.0, Geodesie.ecart(vu.cap!!, arretee.cap!!), 1.0)
            assertEquals("vitesse nulle : le repère ne prolonge rien", 0.0, vu.vitesse!!, 1e-9)
        }
    }
}
