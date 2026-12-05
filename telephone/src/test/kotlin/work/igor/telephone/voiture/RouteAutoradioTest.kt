package work.igor.telephone.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.guidage.LieuChoisi

class RouteAutoradioTest {
    @Test
    fun `les derniers lieux se relisent tels qu'écrits, et un texte abîmé ne donne rien de faux`() {
        val l = listOf(LieuChoisi("Gare\tcentrale", 45.5, 4.8, "quai 2"), LieuChoisi("Bureau", -10.0, 170.0))
        val relus = Recents.lit(Recents.ecrit(l))
        assertEquals(listOf("Gare centrale", "Bureau"), relus.map { it.nom })
        assertEquals(45.5, relus[0].lat, 0.0)
        assertEquals(170.0, relus[1].lon, 0.0)
        assertEquals(emptyList<LieuChoisi>(), Recents.lit("x\t95\t4"))
        assertEquals(emptyList<LieuChoisi>(), Recents.lit(null))
        assertEquals(emptyList<LieuChoisi>(), Recents.lit("seul"))
    }

    @Test
    fun `une question oui ou non fait réécouter, une réponse ordinaire non`() {
        assertTrue(ParlerAutoradio.attendOuiNon("Voulez-vous que je lance le guidage ?"))
        assertTrue(ParlerAutoradio.attendOuiNon("Dois-je ajouter une étape ?"))
        assertFalse(ParlerAutoradio.attendOuiNon("Il fait 9 °C à l'arrivée."))
        assertFalse(ParlerAutoradio.attendOuiNon("Quelle heure est-il ?"))
    }

    @Test fun `deux reecoutes oui ou non au plus`() {
        assertTrue(ParlerAutoradio.reecoute(ouiNon = true, deja = 0))
        assertTrue(ParlerAutoradio.reecoute(ouiNon = true, deja = 1))
        assertFalse(ParlerAutoradio.reecoute(ouiNon = true, deja = 2))
        assertFalse(ParlerAutoradio.reecoute(ouiNon = false, deja = 0))
    }
}
