package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le choix et les retouches d'un thème de carte (croquis 75), côté application : logique pure. */
class SelecteurThemePersoTest {
    private fun lire(s: String) = ThemeCartePerso.verifier(Json.parseToJsonElement(s)).first

    private fun themeIgor(nom: String = "Igor", trace: String = "#6CC4F5") = lire(
        """
        {"v":1,"nom":"$nom","base":"igor","variantes":{
          "nuit":{"couleurs":{"bg":"#131211","earth":"#1f3a3d","water":"#2a2f66","park":"#1e5049","major":"#8c90c2","city":"#e2e4ff",
                   "cityhalo":"#11122a","halo":"#11122a","trace":"$trace","trace_case":"#0c1733","position":"#E0372F","radar":"#e2a94a"},
                  "tailles":{"trace_px":7.0,"position_px":22.0,"radar_px":13.0,"nom_ville":22.0},"polices":{}},
          "jour":{"couleurs":{"bg":"#a9c6a2","earth":"#a9c6a2","water":"#3fb2d6","park":"#7fbf73","major":"#ffffff","city":"#20303f",
                   "cityhalo":"#ffffff","halo":"#ffffff","trace":"#1c6fb0","trace_case":"#ffffff","position":"#c21f17","radar":"#b07a1a"},
                  "tailles":{"trace_px":7.0,"position_px":22.0,"radar_px":13.0,"nom_ville":22.0},"polices":{}}}}
        """.trimIndent(),
    )
    private fun themeStandard() = lire(
        """
        {"v":1,"nom":"Mapbox Standard","base":"standard","variantes":{
          "nuit":{"standard":{"lightPreset":"night","theme":"default","colorRoads":"#8c90c2","colorWater":"#2a2f66"},
                  "igor":{"couleurs":{"trace":"#6CC4F5","position":"#E0372F","radar":"#e2a94a"},"tailles":{"trace_px":7.0,"position_px":22.0,"radar_px":13.0}}},
          "jour":{"standard":{"lightPreset":"day","theme":"default","colorRoads":"#dddddd","colorWater":"#3fb2d6"},
                  "igor":{"couleurs":{"trace":"#1c6fb0","position":"#c21f17","radar":"#b07a1a"},"tailles":{"trace_px":7.0,"position_px":22.0,"radar_px":13.0}}}}}
        """.trimIndent(),
    )

    @Test fun `une vignette porte les deux niveaux de lisibilite`() {
        val v = SelecteurThemePerso.vignette("depart:igor", "la palette d'Explorer", themeIgor())
        assertEquals("Igor", v.nom); assertEquals("igor", v.base); assertTrue(v.estDepart)
        assertEquals(2, v.niveauNuit) // lisible de nuit
        assertEquals(6, v.apercuNuit.size)
        assertTrue(v.apercuNuit.all { it.startsWith("#") || it.startsWith("rgb") })
    }

    @Test fun `l'autoradio ne propose pas la base Standard`() {
        val defauts = listOf(
            Triple("depart:igor", "", themeIgor()),
            Triple("depart:standard", "", themeStandard()),
        )
        val tous = SelecteurThemePerso.vignettes(defauts, emptyList())
        val radio = SelecteurThemePerso.vignettes(defauts, emptyList(), sansStandard = true)
        assertEquals(2, tous.size)
        assertEquals(listOf("Igor"), radio.map { it.nom })
    }

    @Test fun `retoucher un theme de depart en fait une copie`() {
        val e = RetoucheThemePerso(themeIgor(), estDepart = true)
        assertFalse(e.copieCreee)
        e.poseCouleur("trace", "#00ff88")
        assertTrue(e.copieCreee)
        assertTrue(e.theme.nom.endsWith("(copie)"))
        assertEquals("#00ff88", e.couleur("trace"))
    }

    @Test fun `annuler remet la couleur d'avant`() {
        val e = RetoucheThemePerso(themeIgor())
        val avant = e.couleur("major")
        e.poseCouleur("major", "#ff00ff")
        assertEquals("#ff00ff", e.couleur("major"))
        assertTrue(e.peutAnnuler)
        e.annule()
        assertEquals(avant, e.couleur("major"))
        assertNotEquals("#ff00ff", e.couleur("major"))
    }

    @Test fun `on retouche la taille du trace`() {
        val e = RetoucheThemePerso(themeIgor())
        assertEquals(7.0, e.taille("trace")!!, 0.001)
        e.poseTaille("trace", 11.0)
        assertEquals(11.0, e.taille("trace")!!, 0.001)
    }

    @Test fun `base Standard verrouille les couches du fond`() {
        val e = RetoucheThemePerso(themeStandard())
        assertTrue(e.verrou("major"))
        assertFalse(e.verrou("trace"))
        val avant = e.theme
        e.poseCouleur("major", "#123456") // verrouillée : rien ne change
        assertEquals(avant, e.theme)
        e.poseCouleur("trace", "#123456") // l'overlay se règle
        assertEquals("#123456", e.couleur("trace"))
    }

    @Test fun `les transformations sont pures`() {
        val t = themeIgor()
        val t2 = avecCouleur(t, "nuit", "trace", "#abcdef")!!
        assertEquals("#6CC4F5", SelecteurThemePerso.couleur(t, "nuit", "trace")) // l'original ne bouge pas
        assertEquals("#abcdef", SelecteurThemePerso.couleur(t2, "nuit", "trace"))
        // Sur une base Standard, une couche du fond ne se transforme pas (null).
        assertNull(avecCouleur(themeStandard(), "nuit", "major", "#000000"))
    }
}
