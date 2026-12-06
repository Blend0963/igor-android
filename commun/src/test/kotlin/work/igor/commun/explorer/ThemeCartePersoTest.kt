package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le thème de carte personnalisé côté application : vérification stricte (bornes
 *  d'import), lisibilité (pour avertir) et application d'une base Standard. */
class ThemeCartePersoTest {
    private fun lire(s: String): JsonElement = Json.parseToJsonElement(s)

    private fun themeIgor(trace: String = "#6CC4F5", tracePx: Double = 8.0): String = """
        {"v":1,"nom":"Mon thème","base":"igor","variantes":{
          "nuit":{"couleurs":{"bg":"#131211","earth":"#1f3a3d","major":"#8c90c2","city":"#e2e4ff",
                   "halo":"#11122a","trace":"$trace","trace_case":"#0c1733","position":"#E0372F","radar":"#E0372F"},
                  "tailles":{"trace_px":$tracePx,"batiments_opacite":0.9},
                  "polices":{"noms_villes":{"famille":"barlow","graisse":700}}},
          "jour":{"couleurs":{"bg":"#a9c6a2","earth":"#a9c6a2","major":"#ffffff","city":"#20303f",
                   "halo":"#ffffff","trace":"#1c6fb0","trace_case":"#0c1733","position":"#c21f17","radar":"#c21f17"},
                  "tailles":{"trace_px":8,"batiments_opacite":0.9},
                  "polices":{"noms_villes":{"famille":"barlow","graisse":700}}}}}
    """.trimIndent()

    private fun themeStandard(): String = """
        {"v":1,"nom":"Standard à moi","base":"standard","variantes":{
          "nuit":{"standard":{"lightPreset":"night","theme":"faded","show3dObjects":true,"colorRoads":"#8c90c2"},
                  "igor":{"couleurs":{"trace":"#6CC4F5","position":"#E0372F"},"tailles":{"trace_px":8}}},
          "jour":{"standard":{"lightPreset":"day","theme":"default","colorRoads":"#dddddd"},
                  "igor":{"couleurs":{"trace":"#1c6fb0","position":"#c21f17"},"tailles":{"trace_px":8}}}}}
    """.trimIndent()

    @Test fun `un theme d'Igor valide`() {
        val (t, notices) = ThemeCartePerso.verifier(lire(themeIgor()))
        assertEquals("igor", t.base)
        val nuit = t.variantes["nuit"] as ThemeCartePerso.VarianteIgor
        assertEquals("#6CC4F5", nuit.couleurs["trace"])
        assertTrue(notices.isEmpty())
    }

    @Test fun `rgba borne accepte`() {
        val (t, _) = ThemeCartePerso.verifier(lire(themeIgor(trace = "rgba(108, 196, 245, 0.8)")))
        val nuit = t.variantes["nuit"] as ThemeCartePerso.VarianteIgor
        assertTrue(nuit.couleurs["trace"]!!.startsWith("rgba("))
    }

    @Test fun `une couche inconnue est ignoree en le disant`() {
        val s = themeIgor().replace("\"trace\":\"#6CC4F5\"", "\"trace\":\"#6CC4F5\",\"couche_de_demain\":\"#123456\"")
        val (t, notices) = ThemeCartePerso.verifier(lire(s))
        val nuit = t.variantes["nuit"] as ThemeCartePerso.VarianteIgor
        assertNull(nuit.couleurs["couche_de_demain"])
        assertTrue(notices.any { it.contains("couche_de_demain") })
    }

    @Test fun `couleurs dangereuses refusees`() {
        for (m in listOf("url(https://x/y.png)", "javascript:alert(1)", "expression(1)", "<script>", "#12", "rgba(300,0,0,1)", "red")) {
            val s = themeIgor().replace("\"trace\":\"#6CC4F5\"", "\"trace\":\"$m\"")
            try {
                ThemeCartePerso.verifier(lire(s)); throw AssertionError("aurait dû refuser : $m")
            } catch (_: ThemeCartePerso.ThemeRefuse) {
            }
        }
    }

    @Test fun `une expression ou un objet comme couleur est refuse`() {
        for (m in listOf("[\"interpolate\",0]", "{\"stops\":[]}")) {
            val s = themeIgor().replace("\"trace\":\"#6CC4F5\"", "\"trace\":$m")
            try {
                ThemeCartePerso.verifier(lire(s)); throw AssertionError("aurait dû refuser : $m")
            } catch (_: ThemeCartePerso.ThemeRefuse) {
            }
        }
    }

    @Test fun `section inconnue refusee`() {
        val s = themeIgor().replace("\"polices\":", "\"script\":\"x\",\"polices\":")
        try {
            ThemeCartePerso.verifier(lire(s)); throw AssertionError("aurait dû refuser")
        } catch (_: ThemeCartePerso.ThemeRefuse) {
        }
    }

    @Test fun `nombre hors bornes refuse`() {
        val s = themeIgor(tracePx = 999.0)
        try {
            ThemeCartePerso.verifier(lire(s)); throw AssertionError("aurait dû refuser")
        } catch (_: ThemeCartePerso.ThemeRefuse) {
        }
    }

    @Test fun `il faut les deux variantes`() {
        val s = """{"v":1,"nom":"X","base":"igor","variantes":{"nuit":{"couleurs":{},"tailles":{},"polices":{}}}}"""
        try {
            ThemeCartePerso.verifier(lire(s)); throw AssertionError("aurait dû refuser")
        } catch (_: ThemeCartePerso.ThemeRefuse) {
        }
    }

    @Test fun `base Standard valide et appliquee par ses proprietes`() {
        val (t, _) = ThemeCartePerso.verifier(lire(themeStandard()))
        val config = ThemeCartePerso.configStandard(t, "nuit").toMap()
        assertEquals("night", config["lightPreset"])
        assertEquals("faded", config["theme"])
        assertEquals(true, config["show3dObjects"])
        assertEquals("#8c90c2", config["colorRoads"])
        // Les étiquettes de lieux restent masquées (les lieux sont les épingles d'Igor).
        assertEquals(false, config["showPointOfInterestLabels"])
        // Le tracé et la position sont dessinés par-dessus, pas dans Standard.
        val ov = ThemeCartePerso.overlay(t, "nuit")
        assertEquals("#6CC4F5", ov.couleurs["trace"])
    }

    @Test fun `base Standard refuse une couche de fond dans l'overlay`() {
        val s = themeStandard().replace("\"trace\":\"#6CC4F5\"", "\"trace\":\"#6CC4F5\",\"water\":\"#000000\"")
        val (t, notices) = ThemeCartePerso.verifier(lire(s))
        val nuit = t.variantes["nuit"] as ThemeCartePerso.VarianteStandard
        assertNull(nuit.overlayCouleurs["water"])
        assertTrue(notices.any { it.contains("water") })
    }

    @Test fun `base Standard booleen strict`() {
        val s = themeStandard().replace("\"show3dObjects\":true", "\"show3dObjects\":\"oui\"")
        try {
            ThemeCartePerso.verifier(lire(s)); throw AssertionError("aurait dû refuser")
        } catch (_: ThemeCartePerso.ThemeRefuse) {
        }
    }

    @Test fun `contraste et ecart de teinte`() {
        assertEquals(21.0, ThemeCartePerso.contraste("#000000", "#ffffff"), 0.001)
        assertEquals(1.0, ThemeCartePerso.contraste("#ffffff", "#ffffff"), 0.001)
        assertTrue(ThemeCartePerso.ecartTeinte("#ff0000", "#0000ff") > 0.3)
        assertEquals(0.0, ThemeCartePerso.ecartTeinte("#808080", "#808080"), 0.001)
    }

    @Test fun `un theme par defaut est lisible`() {
        val (t, _) = ThemeCartePerso.verifier(lire(themeIgor()))
        assertTrue(ThemeCartePerso.controleTheme(t).lisible)
    }

    @Test fun `avertit d'un trace illisible et trop fin`() {
        var s = themeIgor(tracePx = 3.0)
        // tracé, liseré, routes et sol de la même couleur : illisible.
        s = s.replace("\"trace\":\"#6CC4F5\",\"trace_case\":\"#0c1733\"", "\"trace\":\"#8c90c2\",\"trace_case\":\"#8c90c2\"")
            .replaceFirst("\"earth\":\"#1f3a3d\"", "\"earth\":\"#8c90c2\"")
            .replaceFirst("\"bg\":\"#131211\"", "\"bg\":\"#8c90c2\"")
        val (t, _) = ThemeCartePerso.verifier(lire(s))
        val r = ThemeCartePerso.controleLisibilite(t, "nuit")
        assertFalse(r.lisible)
        assertTrue(r.limites.contains("tracé / routes"))
        assertTrue(r.limites.contains("épaisseur du tracé"))
    }

    @Test fun `le lisere rattrape un trace juste`() {
        val s = themeIgor().replace("\"trace\":\"#6CC4F5\",\"trace_case\":\"#0c1733\"", "\"trace\":\"#8c90c2\",\"trace_case\":\"#000000\"")
        val (t, _) = ThemeCartePerso.verifier(lire(s))
        val r = ThemeCartePerso.controleLisibilite(t, "nuit")
        val trc = r.controles.first { it.nom == "tracé / routes" }
        assertTrue(trc.ok)
        assertTrue(trc.parLisere)
    }
}
