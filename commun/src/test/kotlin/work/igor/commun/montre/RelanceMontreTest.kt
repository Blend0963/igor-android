package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La file arrêtée par « trop de demandes » (429) repart seule, après un délai croissant. */
class RelanceMontreTest {
    @Test fun `429 de suite, 30 s, 1 min, 2 min, puis 5 min`() {
        val r = RelanceMontre()
        assertEquals(listOf(30_000L, 60_000L, 120_000L, 300_000L, 300_000L, 300_000L), List(6) { r.apres(ArretMontre.TropTot) })
    }

    @Test fun `un envoi qui passe (ou s'arrete autrement) remet a zero, sans relance`() {
        val r = RelanceMontre()
        r.apres(ArretMontre.TropTot); r.apres(ArretMontre.TropTot)
        assertNull(r.apres(null))
        assertEquals(30_000L, r.apres(ArretMontre.TropTot))
        for (a in ArretMontre.entries.filter { it != ArretMontre.TropTot }) assertNull("$a", r.apres(a))
        assertEquals(30_000L, r.apres(ArretMontre.TropTot))
    }

    @Test fun `apres une heure de 429 cumulee, plus de relance avant un evenement`() {
        val r = RelanceMontre()
        val delais = generateSequence { r.apres(ArretMontre.TropTot) }.take(100).toList()
        assertTrue(delais.sum() <= 3_600_000L)
        assertTrue(delais.sum() > 3_000_000L)
        assertNull(r.apres(ArretMontre.TropTot))
        r.reprise() // une nouvelle donnée, l'ouverture de l'écran
        assertEquals(30_000L, r.apres(ArretMontre.TropTot))
    }
}
