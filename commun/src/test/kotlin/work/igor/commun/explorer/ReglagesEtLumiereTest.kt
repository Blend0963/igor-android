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
    @Test fun `the default settings - the croquis' layers, relief off, 3D`() {
        val r = ReglagesCarte()
        assertEquals(setOf(Calque.TRAFIC, Calque.TRAJETS), r.calques)
        assertFalse(Calque.RELIEF in r.calques)
        assertTrue(r.vue3d)
        assertTrue(r.zoomCarrefour)
        assertFalse(r.satellite)
    }

    @Test fun `the satellite view is kept from one opening to the next, written only when on`() {
        val sat = ReglagesCarte(satellite = true)
        assertEquals("v=3;calques=trafic,trajets;vue=3d;satellite=oui", sat.enTexte())
        assertEquals(sat, ReglagesCarte.lis(sat.enTexte()))
        assertTrue(sat.aLOuverture().satellite)
        assertFalse(ReglagesCarte().enTexte().contains("satellite"))
        assertEquals(ReglagesCarte(zoomCarrefour = false, satellite = true), ReglagesCarte.lis("v=3;calques=trafic,trajets;vue=3d;carrefour=non;satellite=oui"))
        // Une valeur inconnue : coupé, le reste gardé.
        assertEquals(ReglagesCarte(vue3d = false), ReglagesCarte.lis("v=3;calques=trafic,trajets;vue=2d;satellite=peut-etre"))
    }

    @Test fun `the texts kept before the satellite view are read without error, satellite off`() {
        for (t in listOf("v=3;calques=trafic,trajets;vue=3d", "v=3;calques=sentiers,souvenirs;vue=2d;carrefour=non",
            "v=2;theme=igor;eclairage=jour;calques=trafic;vue=2d;perso=0123456789ab", "v=1;fond=mapbox;eclairage=auto;calques=trafic;vue=2d",
            "fond=mapbox;eclairage=aube")) {
            assertFalse(t, ReglagesCarte.lis(t).satellite)
        }
        assertEquals(ReglagesCarte(setOf(Calque.SENTIERS, Calque.SOUVENIRS), vue3d = false, zoomCarrefour = false),
            ReglagesCarte.lis("v=3;calques=sentiers,souvenirs;vue=2d;carrefour=non"))
    }

    @Test fun `settings go to text and back, without the relief`() {
        val r = ReglagesCarte(setOf(Calque.SENTIERS, Calque.SOUVENIRS), vue3d = false)
        val t = r.enTexte()
        assertEquals("v=3;calques=sentiers,souvenirs;vue=2d", t)
        assertEquals(r, ReglagesCarte.lis(t))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis(ReglagesCarte().enTexte()))
        assertEquals("v=3;calques=trafic,trajets;vue=3d;carrefour=non", ReglagesCarte(zoomCarrefour = false).enTexte())
    }

    @Test fun `the relief is never kept - switched on, written, read back switched off`() {
        val allume = ReglagesCarte().avec(Calque.RELIEF, true)
        assertTrue(Calque.RELIEF in allume.calques)
        assertFalse(allume.enTexte().contains("relief"))
        assertFalse(Calque.RELIEF in ReglagesCarte.lis(allume.enTexte()).calques)
    }

    @Test fun `unknown or broken text gives the defaults, part by part`() {
        assertEquals(ReglagesCarte(), ReglagesCarte.lis(null))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis(""))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis("n'importe quoi"))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis("x".repeat(3000)))
        val r = ReglagesCarte.lis("v=3;calques=trafic,licornes;vue=4d")
        assertEquals(setOf(Calque.TRAFIC), r.calques)
        assertTrue(r.vue3d)
        assertEquals(emptySet<Calque>(), ReglagesCarte.lis("calques=").calques)
    }

    @Test fun `old settings are read without error - theme, light, own theme and relief forgotten, the rest kept`() {
        // v=2 : le thème Igor ou Mapbox, l'éclairage, un thème à soi, le relief à trois positions.
        val v2 = ReglagesCarte.lis("v=2;theme=igor;eclairage=jour;calques=trafic,relief,souvenirs;vue=2d;relief=toujours;perso=0123456789ab;carrefour=non")
        assertEquals(ReglagesCarte(setOf(Calque.TRAFIC, Calque.SOUVENIRS), vue3d = false, zoomCarrefour = false), v2)
        assertEquals(ReglagesCarte(), ReglagesCarte.lis("v=2;theme=mapbox;eclairage=crepuscule;calques=trafic,trajets;vue=3d"))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis("v=2;theme=igor;eclairage=auto;calques=trafic,relief,trajets;vue=3d;perso=pas-un-id"))
        // v=1 (cinq fonds) et sans « v= » (premiers réglages).
        assertEquals(ReglagesCarte(setOf(Calque.TRAFIC), vue3d = false), ReglagesCarte.lis("v=1;fond=mapbox;eclairage=auto;calques=trafic;vue=2d"))
        for (f in listOf("igor", "mapbox", "tomtom", "ign", "hors-ligne")) assertEquals(f, ReglagesCarte(), ReglagesCarte.lis("v=1;fond=$f;eclairage=nuit"))
        assertEquals(ReglagesCarte(), ReglagesCarte.lis("fond=mapbox;eclairage=aube"))
        // Relu puis regardé : écrit en v=3, sans thème, éclairage, thème à soi ni relief.
        assertEquals("v=3;calques=trafic,souvenirs;vue=2d;carrefour=non", v2.enTexte())
    }

    @Test fun `every choice has a French name`() {
        assertEquals(listOf("Auto", "Aube", "Jour", "Crépuscule", "Nuit"), Eclairage.entries.map { it.nom })
        assertEquals("Sentiers de randonnée", Calque.SENTIERS.nom)
        assertEquals("Relief et altitudes", Calque.RELIEF.nom)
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
        // La batterie qui baisse, le réglage allumé : moins de jour, la nuit inchangée.
        assertEquals(0.6f, Soleil.luminositeSocle(0, null, 13, baisse = true))
        assertEquals(Soleil.LUMINOSITE_NUIT, Soleil.luminositeSocle(0, null, 23, baisse = true))
    }
}
