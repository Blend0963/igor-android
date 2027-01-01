package work.igor.commun.voiture

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La page Voiture (croquis 246 D). */
class VoitureEnBrefTest {
    private val z = ZoneId.of("Europe/Paris")
    private fun le(mois: Int, j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, mois, j, h, m, 0, 0, z).toInstant().toEpochMilli()
    private val maintenant = le(12, 23, 19, 32)
    private fun t(id: String, debut: Long, km: Double?, litres: Double?, min: Int = 60) = TrajetVu(id, debut, debut + min * 60_000L, km, "Belle-Rive", "Val-Songe", 20.0, false, litres, 11.85, null, false)
    private val trajets = listOf(t("b", le(12, 20, 9), 100.0, 7.0), t("a", le(12, 22, 16, 36), 200.0, 12.0, 134), t("vieux", le(10, 1, 9), 500.0, 50.0))
    private fun sante(km: Double?) = SanteVoiture(maintenant, 3, null, km, "Peugeot 407", null, emptyList(), null, null, emptyList(), emptyList(), emptyList(), null)

    @Test fun `le dernier trajet, le mois, la moyenne de trente jours`() {
        val b = VoitureEnBref.de(trajets, listOf(MoisDepenses("2026-12", 61.0, 127.0)), sante(214_380.0), maintenant, z)
        assertEquals("Peugeot 407 · dernier trajet hier", b.sous); assertEquals("a", b.dernier?.id); assertEquals(listOf("b", "vieux"), b.trajets.map { it.id })
        assertEquals(19.0 / 3, b.conso!!, 1e-9); assertEquals("péages 61\u00a0€ · carburant 127\u00a0€", VoitureEnBref.partage(b.mois!!))
        assertEquals("hier, 16:36", VoitureEnBref.quand(b.dernier!!, maintenant, z)); assertEquals("200 km · 2 h 14 · 6,0 L/100", VoitureEnBref.detail(b.dernier!!)); assertEquals("1 oct. · 500 km", VoitureEnBref.court(b.trajets[1], maintenant, z))
    }

    @Test fun `sans donnees, rien n'est invente`() {
        val b = VoitureEnBref.de(emptyList(), null, null, maintenant, z)
        assertEquals("", b.sous); assertNull(b.km); assertNull(b.tete); assertNull(b.dernier); assertNull(b.mois); assertNull(b.conso)
        assertNull(VoitureEnBref.conso(listOf(t("x", maintenant, 5.0, 1.0)), maintenant)); assertNull(VoitureEnBref.conso(listOf(t("x", maintenant, null, null)), maintenant))
    }

    @Test fun `a surveiller, en un mot`() {
        fun t(cle: String, e: EtatTendance = EtatTendance.SURVEILLER) = Tendance(cle, e, -1.0, null, listOf(PointTendance(1, 11.0)))
        assertNull(MotsSante.enBref(sante(null)))
        assertEquals("1 point à surveiller · batterie", MotsSante.enBref(sante(null).copy(tendances = listOf(t("demarrage"), t("turbo", EtatTendance.STABLE)))))
        assertEquals("2 points à surveiller", MotsSante.enBref(sante(null).copy(tendances = listOf(t("montee"), t("turbo")))))
        assertEquals("1 point à surveiller · code P0401", MotsSante.enBref(sante(null).copy(diag = DiagVoiture(1, true, listOf(CodePresent("P0401", "x", false)), emptyList()))))
    }

    @Test fun `au debut du mois, la carte montre le mois d'avant`() {
        val m = listOf(MoisDepenses("2026-11", 10.0, 20.0))
        assertEquals("2026-11", VoitureEnBref.de(trajets, m, null, maintenant, z).mois?.mois)
        assertEquals(MoisDepenses("2026-12", 0.0, 0.0), VoitureEnBref.de(trajets, emptyList(), null, maintenant, z).mois)
    }
}
