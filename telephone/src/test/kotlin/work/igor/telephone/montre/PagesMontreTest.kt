package work.igor.telephone.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.montre.NuitResume
import work.igor.commun.montre.Record
import work.igor.commun.montre.ValeurRecord
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.TypePhase

/** Les morceaux purs des pages de la montre (valeurs inventées). */
class PagesMontreTest {
    private val heure = 3_600_000L
    private val n = Nuit("n1", 0, 8 * heure, listOf(Phase(0, 2 * heure, TypePhase.Profond), Phase(2 * heure, 7 * heure, TypePhase.Leger), Phase(7 * heure, 8 * heure, TypePhase.Eveil)))

    @Test fun `la duree de sommeil vient du site, sinon des phases`() {
        assertEquals(7 * 3600, dort(NuitResume(n)))
        assertEquals(410 * 60, dort(NuitResume(n, dureeMin = 410)))
        assertEquals(95 * 60, dureesPhases(NuitResume(n, minutes = mapOf(TypePhase.Profond to 95)))[TypePhase.Profond])
        assertEquals(5 * 3600, dureesPhases(NuitResume(n, minutes = mapOf(TypePhase.Profond to 95)))[TypePhase.Leger])
    }

    @Test fun `la phrase de forme suit le rapport du site`() {
        assertTrue(phraseForme(1.5)!!.startsWith("Semaine chargée"))
        assertTrue(phraseForme(0.5)!!.startsWith("Semaine légère"))
        assertTrue(phraseForme(1.0)!!.startsWith("Charge régulière"))
        assertNull(phraseForme(null))
        assertNull(phraseForme(Double.NaN))
    }

    @Test fun `les records du site en lignes lisibles`() {
        val l = lignesRecords(listOf(
            Record("course", distanceM = ValeurRecord(21_100.0, "s-1"), temps = mapOf(5000 to ValeurRecord(1_490.0, "s-2"))),
            Record("velo"),
        ))
        assertEquals(listOf("Course · 5 km 24:50 · plus longue 21,1 km"), l.map { it.replace('\u00A0', ' ') })
        assertTrue(l[0].contains("21,1\u00A0km"))
    }

    @Test fun `les phrases des alertes ne disent que l'essentiel`() {
        val s = PhrasesAlertes.seance("course", 10_412.0, 3_420)
        assertEquals(SorteAlerteMontre.Seance, s.sorte)
        assertTrue(s.titre, s.titre.contains("10,4 km"))
        val m = PhrasesAlertes.montre()
        assertEquals(SorteAlerteMontre.Montre, m.sorte)
        assertEquals("Montre injoignable", m.titre)
        assertEquals("La montre ne répond plus depuis 2 h (Bluetooth coupé, mode furtif ou trop loin).", m.texte)
    }

    @Test fun `les identifiants de notification pour la montre sont stables et opaques`() {
        val a = IdsMontre.de("0|app|12|null|10001")
        assertEquals(a, IdsMontre.de("0|app|12|null|10001"))
        assertNotEquals(a, IdsMontre.de("0|app|13|null|10001"))
        assertTrue(Regex("^n[0-9a-f]{16}$").matches(a))
    }
}
