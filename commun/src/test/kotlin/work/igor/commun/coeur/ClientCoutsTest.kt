package work.igor.commun.coeur

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.SiteException

/** Les coûts (contrat K6) : réponses écrites à la main, montants inventés, en euros. */
class ClientCoutsTest {
    private val mois = """{"mois":"2026-12","total":2.31,"alerte":10,
        "parPorte":[{"porte":"site","eur":1.02},{"porte":"voix","eur":0.58},{"porte":"telephone","eur":"beaucoup"}],
        "parSorte":[{"sorte":"conversation","eur":1.9},{"sorte":"titres","eur":0.01},{"sorte":"memoire","eur":0.1},{"sorte":"ocr","eur":0.2},{"sorte":"recherche","eur":0.05},{"sorte":"voix","eur":0.05},{"sorte":"magie","eur":9}],
        "parJour":[{"jour":"2026-12-01","eur":0.4},{"jour":"hier","eur":1},{"jour":"2026-12-02","eur":0.5}],
        "parModele":[{"modele":"mistral-medium","eur":1.18,"jetonsEntree":1900000,"jetonsSortie":84000},{"modele":"modele-local","eur":0,"jetonsEntree":1000,"jetonsSortie":10}]}"""

    @Test fun `a month is read in euros, the six kinds, bad lines left out`() = runTest {
        val p = FaussePorte(200 to mois)
        val m = ClientCouts(p).mois("2026-12")
        assertEquals("/site/app/couts?mois=2026-12", p.appels[0].second)
        assertEquals("2026-12", m.mois)
        assertEquals(2.31, m.total, 1e-9)
        assertEquals(10.0, m.alerte!!, 1e-9)
        assertEquals(listOf("site", "voix"), m.parPorte.map { it.porte })
        assertEquals(6, m.parSorte.size)
        assertEquals("Recherche web", Sortes.nom("recherche"))
        assertEquals(listOf("2026-12-01", "2026-12-02"), m.parJour.map { it.jour })
        assertEquals(CoutModele("mistral-medium", 1.18, 1_900_000, 84_000), m.parModele[0])
    }

    @Test fun `the current month when none is asked, no alert read as null`() = runTest {
        val p = FaussePorte(200 to """{"mois":"2026-11","total":0,"alerte":null,"parPorte":[],"parSorte":[],"parJour":[],"parModele":[]}""")
        val m = ClientCouts(p).mois(null)
        assertEquals("/site/app/couts", p.appels[0].second)
        assertNull(m.alerte)
    }

    @Test fun `a month that is not one is never asked`() = runTest {
        val p = FaussePorte()
        val e = runCatching { ClientCouts(p).mois("2026-13") }.exceptionOrNull() as SiteException
        assertEquals(0, e.status)
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `euros are written the French way`() {
        assertEquals("2,31 €", Euros.texte(2.31))
        assertEquals("0,00 €", Euros.texte(0.0))
        assertEquals("1 234,50 €", Euros.texte(1234.5))
        assertEquals("≈ 0,004 €", Euros.texte(0.0042))
    }

    @Test fun `the alert and the prices`() = runTest {
        val p = FaussePorte(200 to "{}", 200 to "{}",
            200 to """{"tarifs":[{"modele":"mistral-medium","entree":0.37,"sortie":1.85},{"modele":"","entree":1,"sortie":1}]}""",
            200 to "{}")
        val c = ClientCouts(p)
        c.alerte(12.5)
        c.alerte(null)
        val t = c.tarifs()
        c.changeTarifs(listOf(Tarif("mistral-small", 0.09, 0.28)))
        assertEquals("PUT", p.appels[0].first)
        assertEquals("/site/app/couts/alerte", p.appels[0].second)
        assertEquals("""{"eur":12.5}""", p.appels[0].third)
        assertEquals("""{"eur":null}""", p.appels[1].third)
        assertEquals(listOf(Tarif("mistral-medium", 0.37, 1.85)), t)
        assertEquals("""{"tarifs":[{"modele":"mistral-small","entree":0.09,"sortie":0.28}]}""", p.appels[3].third)
    }

    @Test fun `prices given as an object are read too`() = runTest {
        val p = FaussePorte(200 to """{"mistral-small":{"entree":0.09,"sortie":0.28}}""")
        assertEquals(listOf(Tarif("mistral-small", 0.09, 0.28)), ClientCouts(p).tarifs())
    }

    @Test fun `a negative alert is refused before sending`() = runTest {
        val p = FaussePorte()
        val e = runCatching { ClientCouts(p).alerte(-1.0) }.exceptionOrNull() as SiteException
        assertEquals("Un montant positif, en euros.", e.message)
        assertTrue(p.appels.isEmpty())
    }
}
