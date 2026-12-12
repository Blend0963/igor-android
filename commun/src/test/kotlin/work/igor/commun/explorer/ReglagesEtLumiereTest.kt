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
    @Test fun `the default settings - Igor's theme, light by the sun, the croquis' layers`() {
        val r = ReglagesCarte()
        assertEquals(ThemeCarte.IGOR, r.theme)
        assertEquals(Eclairage.AUTO, r.eclairage)
        assertEquals(setOf(Calque.TRAFIC, Calque.TRAJETS), r.calques)
        assertEquals(ModeRelief.AUTO, r.relief)
        assertTrue(r.vue3d)
    }

    @Test fun `settings go to text and back`() {
        val r = ReglagesCarte(ThemeCarte.MAPBOX, Eclairage.CREPUSCULE, setOf(Calque.SENTIERS, Calque.SOUVENIRS), vue3d = false)
        val t = r.enTexte()
        assertEquals("v=2;theme=mapbox;eclairage=crepuscule;calques=sentiers,relief,souvenirs;vue=2d", t)
        assertEquals(r, ReglagesCarte.lis(t))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis(ReglagesCarte().enTexte()))
    }

    @Test fun `unknown or broken text gives the defaults, part by part`() {
        assertEquals(ReglagesCarte(), ReglagesCarte.lis(null))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis(""))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis("n'importe quoi"))
        val r = ReglagesCarte.lis("v=2;theme=martien;eclairage=nuit;calques=trafic,licornes")
        assertEquals(ThemeCarte.IGOR, r.theme)
        assertEquals(Eclairage.NUIT, r.eclairage)
        assertEquals(setOf(Calque.TRAFIC), r.calques)
        assertEquals(emptySet<Calque>(), ReglagesCarte.lis("calques=").calques)
    }

    @Test fun `old settings (v=1, five backgrounds) become one of the two themes, the rest kept`() {
        // Mapbox recoloré la nuit ou en auto : c'était le thème Igor.
        // (Le calque « relief » absent : le relief à « Jamais ».)
        assertEquals(ReglagesCarte(ThemeCarte.IGOR, Eclairage.AUTO, setOf(Calque.TRAFIC), vue3d = false, relief = ModeRelief.JAMAIS),
            ReglagesCarte.lis("v=1;fond=mapbox;eclairage=auto;calques=trafic;vue=2d"))
        assertEquals(ThemeCarte.IGOR, ReglagesCarte.lis("v=1;fond=mapbox;eclairage=nuit").theme)
        // Un éclairage clair choisi (aube, jour, crépuscule) : seul le thème Mapbox les a.
        val jour = ReglagesCarte.lis("v=1;fond=mapbox;eclairage=jour;calques=sentiers;vue=3d")
        assertEquals(ThemeCarte.MAPBOX, jour.theme); assertEquals(Eclairage.JOUR, jour.eclairage); assertEquals(setOf(Calque.SENTIERS), jour.calques)
        assertEquals(ThemeCarte.MAPBOX, ReglagesCarte.lis("v=1;fond=mapbox;eclairage=crepuscule").theme)
        // La carte d'Igor, TomTom, l'IGN, hors ligne : ce ne sont plus des thèmes ; le noir d'Igor les remplace.
        for (f in listOf("igor", "tomtom", "ign", "hors-ligne")) assertEquals(f, ThemeCarte.IGOR, ReglagesCarte.lis("v=1;fond=$f;eclairage=nuit").theme)
        // Sans « v= » (premiers réglages) : lu comme v=1.
        assertEquals(ThemeCarte.MAPBOX, ReglagesCarte.lis("fond=mapbox;eclairage=aube").theme)
        // Relu puis regardé : écrit en v=2.
        assertTrue(ReglagesCarte.lis("v=1;fond=ign;eclairage=nuit").enTexte().startsWith("v=2;theme=igor;"))
    }

    @Test fun `Igor's theme is black only, Mapbox's has the five lights`() {
        assertEquals(Eclairage.NUIT, ReglagesCarte(ThemeCarte.IGOR, Eclairage.JOUR).eclairageVoulu)
        assertEquals(Eclairage.NUIT, ReglagesCarte(ThemeCarte.IGOR, Eclairage.AUTO).eclairageVoulu)
        assertEquals(Eclairage.JOUR, ReglagesCarte(ThemeCarte.MAPBOX, Eclairage.JOUR).eclairageVoulu)
        assertEquals(Eclairage.AUTO, ReglagesCarte(ThemeCarte.MAPBOX, Eclairage.AUTO).eclairageVoulu)
        assertFalse(ThemeCarte.IGOR.eclairages); assertTrue(ThemeCarte.MAPBOX.eclairages)
    }

    @Test fun `every choice has a French name`() {
        assertEquals(listOf("Igor", "Mapbox", "Lagune", "Ardoise"), ThemeCarte.entries.map { it.nom })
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

    @Test fun `on the dock the screen is full bright by day, dimmed at night`() {
        assertEquals(1f, Soleil.luminositeSocle(ms(2026, 6, 21, 11, 50), paris, -1))
        assertEquals(Soleil.LUMINOSITE_NUIT, Soleil.luminositeSocle(ms(2026, 12, 21, 23, 0), paris, -1))
        // Sans position : l'heure locale.
        assertEquals(1f, Soleil.luminositeSocle(0, null, 13))
        assertEquals(Soleil.LUMINOSITE_NUIT, Soleil.luminositeSocle(0, null, 23))
        assertEquals(0.3f, Soleil.LUMINOSITE_NUIT, 0.05f)
    }
}
