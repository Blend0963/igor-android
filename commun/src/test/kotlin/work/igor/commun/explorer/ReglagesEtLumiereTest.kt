package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ReglagesEtLumiereTest {
    // --- les réglages, gardés en texte ---
    @Test fun `the default settings are the croquis' ones`() {
        val r = ReglagesCarte()
        assertEquals(FondCarte.MAPBOX, r.fond)
        assertEquals(Eclairage.AUTO, r.eclairage)
        assertEquals(setOf(Calque.TRAFIC, Calque.RELIEF, Calque.TRAJETS), r.calques)
        assertTrue(r.vue3d)
    }

    @Test fun `settings go to text and back`() {
        val r = ReglagesCarte(FondCarte.IGOR, Eclairage.CREPUSCULE, setOf(Calque.SENTIERS, Calque.SOUVENIRS), vue3d = false)
        val t = r.enTexte()
        assertEquals("v=1;fond=igor;eclairage=crepuscule;calques=sentiers,souvenirs;vue=2d", t)
        assertEquals(r, ReglagesCarte.lis(t))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis(ReglagesCarte().enTexte()))
    }

    @Test fun `unknown or broken text gives the defaults, part by part`() {
        assertEquals(ReglagesCarte(), ReglagesCarte.lis(null))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis(""))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis("n'importe quoi"))
        val r = ReglagesCarte.lis("fond=martien;eclairage=nuit;calques=trafic,licornes")
        assertEquals(FondCarte.MAPBOX, r.fond)
        assertEquals(Eclairage.NUIT, r.eclairage)
        assertEquals(setOf(Calque.TRAFIC), r.calques)
        assertEquals(emptySet<Calque>(), ReglagesCarte.lis("calques=").calques)
    }

    @Test fun `every choice has a French name`() {
        assertEquals(listOf("Mapbox 3D", "Igor", "TomTom", "IGN", "Hors ligne"), FondCarte.entries.map { it.nom })
        assertEquals(listOf("Auto", "Aube", "Jour", "Crépuscule", "Nuit"), Eclairage.entries.map { it.nom })
        assertEquals("Sentiers de randonnée", Calque.SENTIERS.nom)
    }

    // --- le soleil ---
    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
    private val paris = PointGeo(48.8566, 2.3522)

    private fun proche(attendu: Long, vu: Long, minutes: Int = 4) =
        assertTrue("écart ${(vu - attendu) / 60000} min", kotlin.math.abs(vu - attendu) <= minutes * 60_000L)

    @Test fun `sunrise and sunset in Paris, summer and winter`() {
        val ete = Soleil.jour(LocalDate.of(2026, 6, 21), paris) as JourSolaire.Normal
        proche(ms(2026, 6, 21, 3, 47), ete.lever)   // 05:47 à Paris
        proche(ms(2026, 6, 21, 19, 58), ete.coucher) // 21:58
        val hiver = Soleil.jour(LocalDate.of(2026, 12, 21), paris) as JourSolaire.Normal
        proche(ms(2026, 12, 21, 7, 42), hiver.lever)  // 08:42
        proche(ms(2026, 12, 21, 15, 56), hiver.coucher) // 16:56
    }

    @Test fun `polar night and midnight sun`() {
        val tromso = PointGeo(69.65, 18.96)
        assertEquals(JourSolaire.NuitPolaire, Soleil.jour(LocalDate.of(2026, 12, 21), tromso))
        assertEquals(JourSolaire.JourPolaire, Soleil.jour(LocalDate.of(2026, 6, 21), tromso))
    }

    @Test fun `the sun's height, as the site reads sun dot sun`() {
        assertTrue(Soleil.elevation(ms(2026, 6, 21, 11, 50), paris) > 60)
        assertTrue(Soleil.elevation(ms(2026, 12, 21, 23, 0), paris) < -40)
    }

    @Test fun `auto light follows the sun where the phone is`() {
        val ici = paris
        assertEquals(Eclairage.JOUR, Eclairage.AUTO.resolu(ms(2026, 12, 3, 12, 0), ici))
        assertEquals(Eclairage.NUIT, Eclairage.AUTO.resolu(ms(2026, 12, 3, 22, 0), ici))
        assertEquals(Eclairage.AUBE, Eclairage.AUTO.resolu(ms(2026, 12, 3, 7, 30), ici))   // 08:30, le soleil se lève
        assertEquals(Eclairage.CREPUSCULE, Eclairage.AUTO.resolu(ms(2026, 12, 3, 16, 10), ici)) // 17:10, il se couche
        // Choisi à la main : tel quel, à toute heure.
        assertEquals(Eclairage.NUIT, Eclairage.NUIT.resolu(ms(2026, 12, 3, 12, 0), ici))
    }

    @Test fun `without a position, the hour decides`() {
        assertEquals(Eclairage.JOUR, Eclairage.AUTO.resolu(0L, null, heureLocale = 13))
        assertEquals(Eclairage.NUIT, Eclairage.AUTO.resolu(0L, null, heureLocale = 2))
        assertEquals(Eclairage.AUBE, Eclairage.AUTO.resolu(0L, null, heureLocale = 7))
        assertEquals(Eclairage.CREPUSCULE, Eclairage.AUTO.resolu(0L, null, heureLocale = 19))
    }

    @Test fun `each light has Mapbox's preset and a palette column`() {
        assertEquals(listOf(null, "dawn", "day", "dusk", "night"), Eclairage.entries.map { it.preset })
        assertTrue(Eclairage.JOUR.clair); assertTrue(Eclairage.AUBE.clair)
        assertFalse(Eclairage.NUIT.clair); assertFalse(Eclairage.CREPUSCULE.clair)
        assertNotNull(work.igor.commun.Lumiere.preset(12))
    }
}
