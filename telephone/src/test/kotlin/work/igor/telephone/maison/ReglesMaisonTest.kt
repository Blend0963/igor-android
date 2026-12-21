package work.igor.telephone.maison

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.maison.CauseSourdine
import work.igor.commun.maison.EtatMaison
import work.igor.commun.maison.Sourdine
import java.time.ZoneId
import java.time.ZonedDateTime

/** Les règles pures des notifications de la maison sur le téléphone (A3, A4). */
class ReglesMaisonTest {
    @Test fun `les notifications permanentes suivent l etat`() {
        assertEquals(PlanNotifs(sourdine = false, invite = false), ReglesMaison.plan(null))
        assertEquals(PlanNotifs(sourdine = false, invite = false), ReglesMaison.plan(EtatMaison(null, false)))
        assertEquals(PlanNotifs(sourdine = true, invite = true), ReglesMaison.plan(EtatMaison(Sourdine(null, CauseSourdine.Voix), true)))
    }

    @Test fun `l ecran plein seulement la ou Android le permet`() {
        assertTrue(ReglesMaison.pleinEcran(29, null))
        assertTrue(ReglesMaison.pleinEcran(33, null))
        assertTrue(ReglesMaison.pleinEcran(34, true))
        assertFalse(ReglesMaison.pleinEcran(34, false))
        assertFalse(ReglesMaison.pleinEcran(35, null))
    }

    @Test fun `un cliche pas encore pris est redemande, un refus ne l est pas`() {
        // Les clichés sont pris à la détection, à +5 s et à +10 s : le dernier peut ne pas exister à l'arrivée.
        assertEquals(3_000L, ReglesMaison.attentePhoto(0, 404))
        assertEquals(4_000L, ReglesMaison.attentePhoto(1, 404))
        assertEquals(6_000L, ReglesMaison.attentePhoto(2, 503))
        assertNull(ReglesMaison.attentePhoto(3, 404))
        assertNull(ReglesMaison.attentePhoto(0, 403))
        assertNull(ReglesMaison.attentePhoto(0, 410))
        assertNull(ReglesMaison.attentePhoto(0, 200))
    }

    @Test fun `les trois cliches cote a cote dans une seule image`() {
        val m = ReglesMaison.montage(3, 960)
        assertEquals(3, m.cases.size)
        // 4:3, 8 px entre deux, rien ne déborde.
        assertEquals(0, m.cases[0].x)
        assertTrue(m.cases.all { it.x + it.l <= 960 && it.h == m.hauteur })
        assertEquals(m.cases[0].l * 3 / 4, m.hauteur)
        assertEquals(m.cases[1].x, m.cases[0].l + 8)
        val un = ReglesMaison.montage(1, 960)
        assertEquals(listOf(Case(0, 960, 720)), un.cases)
        assertTrue(ReglesMaison.montage(0, 960).cases.isEmpty())
    }

    @Test fun `l heure de fin de la sourdine`() {
        val zone = ZoneId.of("Europe/Paris")
        val t = ZonedDateTime.of(2026, 12, 22, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("7:00", ReglesMaison.heure(t, zone))
        assertNull(ReglesMaison.heure(null, zone))
    }

    @Test fun `desactiver le mode invite demande un verrou du telephone`() {
        assertTrue(ReglesMaison.peutDesactiver(verrouDisponible = true))
        assertFalse(ReglesMaison.peutDesactiver(verrouDisponible = false))
        assertTrue(ReglesMaison.SANS_VERROU.contains("verrouillage"))
    }
}
