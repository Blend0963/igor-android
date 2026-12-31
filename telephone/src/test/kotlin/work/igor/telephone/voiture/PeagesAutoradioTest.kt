package work.igor.telephone.voiture

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import work.igor.commun.voiture.CartePeage
import work.igor.commun.voiture.CoutTrajet
import work.igor.commun.voiture.Peage

/** Croquis 244, A : à l'approche, au passage, jamais deux fois. Données inventées. */
@OptIn(ExperimentalCoroutinesApi::class)
class PeagesAutoradioTest {
    private val T = 1_790_000_000_000L
    private var site: CoutTrajet? = CoutTrajet(emptyList(), 1.6)
    private var lus = 0
    private fun gare(m: Int, nom: String = "Val-Songe", prix: Double? = 12.4) = listOf(PointDevant(SortePoint.Station, 100, "Les Tilleuls", prix = 1.6), PointDevant(SortePoint.Peage, m, nom, prix = prix))

    @Test fun `a l approche quinze secondes, puis au passage avec le total, une seule fois`() = runTest {
        val o = PeagesAutoradio(backgroundScope) { lus++; site }
        site = CoutTrajet(listOf(Peage("Vieux", 9.0, T - 3_600_000), Peage("Belle-Rive", 6.3, T - 1_800_000)), 1.6)
        o.tic(T, T - 3_000_000, gare(2_400)); runCurrent(); assertNull(o.carte.value)
        o.tic(T + 10_000, T - 3_000_000, gare(1_990))
        assertEquals(CartePeage.Approche("Péage de Val-Songe", 12.4, false, 1_990), o.carte.value)
        o.tic(T + 20_000, T - 3_000_000, gare(1_600)); assertEquals(1_600, (o.carte.value as CartePeage.Approche).metres)
        o.tic(T + 26_000, T - 3_000_000, gare(1_400)); assertNull(o.carte.value)
        o.tic(T + 60_000, T - 3_000_000, gare(120)); runCurrent()
        o.tic(T + 63_000, T - 3_000_000, emptyList())
        assertEquals(CartePeage.Passe("Péage de Val-Songe", 12.4, true, 18.7), o.carte.value)
        // Le téléphone l'a compté à son tour : relu, mais pas montré de nouveau.
        site = CoutTrajet(site!!.peages + Peage("Val-Songe", 12.2, T + 62_000), 1.6)
        val avant = lus
        for (s in 64..100) { o.tic(T + s * 1000L, T - 3_000_000, emptyList()); runCurrent() }
        assertNull(o.carte.value); assertEquals(avant + 2, lus)
        assertEquals(3, o.cout!!.peages.size)
    }

    @Test fun `sans guidage, le passage vient du telephone, un vieux peage n est pas annonce`() = runTest {
        val o = PeagesAutoradio(backgroundScope) { lus++; site }
        site = CoutTrajet(listOf(Peage("Belle-Rive", 6.3, T - 1_800_000)), null)
        o.tic(T, T - 3_600_000, null); runCurrent(); assertNull(o.carte.value)
        site = CoutTrajet(site!!.peages + Peage(null, 4.1, T + 30_000), null)
        for (s in 1..61) { o.tic(T + s * 1000L, T - 3_600_000, null); runCurrent() }
        assertEquals(CartePeage.Passe("Péage", 4.1, true, 10.4), o.carte.value); assertEquals(2, lus)
        o.tic(T + 75_000, T - 3_600_000, null); assertNull(o.carte.value)
    }

    @Test fun `a l arret rien n est demande, sans prix rien n est montre`() = runTest {
        val o = PeagesAutoradio(backgroundScope) { lus++; site }
        o.tic(T, null, null); runCurrent(); assertEquals(0, lus)
        o.tic(T, T, gare(500, prix = null)); o.tic(T + 1000, T, gare(100, prix = null)); o.tic(T + 2000, T, emptyList()); assertNull(o.carte.value)
        assertTrue(o.cout == null || o.cout!!.peages.isEmpty())
    }
}
