package work.igor.voiture.ecrans.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.voiture.ecrans.JeuRoute
import work.igor.voiture.guidage.Ambiance
import work.igor.voiture.guidage.EtatGuidage
import work.igor.voiture.guidage.VueGuidage
import java.time.ZoneOffset

/** La rue où l'on roule reste montrée quand des voies s'affichent : à leur droite, tant qu'il y en a trois au plus. */
class PlaqueACoteTest {
    private fun vue(voies: Int, rue: Boolean = true): VueGuidage {
        val code = (List((voies - 1).coerceAtLeast(0)) { "s" } + if (voies > 0) listOf("r*r") else emptyList()).joinToString(",")
        val t = JeuRoute.GUIDEE.let { g -> g.copy(virage = g.virage!!.copy(voies = code), route = if (rue) g.route else null) }
        return EtatGuidage(ZoneOffset.UTC).apply { recoit(t, JeuRoute.T) }.vue(Ambiance(JeuRoute.T))
    }

    @Test fun `with one to three lanes the street plate sits beside them`() {
        for (n in 1..3) { assertEquals(n, vue(n).virage!!.voies.size); assertEquals("Rue de la République", plaqueACote(vue(n))) }
    }

    @Test fun `without lanes or with four and more it keeps its place below`() {
        assertNull(plaqueACote(vue(0)))
        for (n in 4..6) { assertEquals(n, vue(n).virage!!.voies.size); assertNull(plaqueACote(vue(n))) }
    }

    @Test fun `no street, no plate`() { assertNull(plaqueACote(vue(3, rue = false))) }
}
