package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Les couleurs des thèmes par usage (croquis 94) : la table (miroir d'igor-geo) et les contrastes mesurés.
 * Seuils : noms ≥ 4,5:1 sur leur halo ; l'itinéraire se distingue des routes par la CLARTÉ (≥ 2:1) ou par son
 * liseré (≥ 3:1), jamais par la seule teinte (daltonisme) ; le contrôle d'Igor dit « lisible » de nuit et de jour.
 */
class PaletteUsagesTest {
    private val usages = listOf("conduite", "ville", "randonnee", "transports")
    private val variantes = listOf("nuit", "jour")
    private val hex = Regex("^#[0-9a-f]{6}$")
    private fun c(u: String, v: String) = PaletteUsages.palette(u, v)!!
    private fun cr(a: String, b: String) = ThemeCartePerso.contraste(a, b)

    @Test fun `la table est entiere et fermee`() {
        assertEquals(usages.toSet(), PaletteUsages.PALETTES.keys)
        assertEquals(ThemeCartePerso.USAGES, PaletteUsages.PALETTES.keys)
        for (u in usages) for (v in variantes) {
            val p = c(u, v)
            assertEquals("$u $v", ThemeCartePerso.COULEURS_IGOR, p.keys)
            for ((k, x) in p) if (k == "region") assertTrue(x.startsWith("rgba(")) else assertTrue("$u $v $k $x", hex.matches(x))
        }
    }

    @Test fun `quelques valeurs de la table`() {
        for (u in usages) {
            assertEquals(PaletteExplorer.ROUGE.lowercase(), c(u, "nuit")["position"])
            assertEquals(PaletteExplorer.AMBRE.lowercase(), c(u, "nuit")["radar"])
            assertEquals(PaletteExplorer.CYAN.lowercase(), c(u, "nuit")["pin"])
            assertEquals(PaletteExplorer.TEXTE.lowercase(), c(u, "nuit")["city"])
            assertEquals(PaletteExplorer.FOND.lowercase(), c(u, "jour")["city"])
        }
        assertEquals(PaletteExplorer.BLEU.lowercase(), c("ville", "nuit")["trace"])
        assertEquals(PaletteExplorer.BLEU.lowercase(), c("randonnee", "nuit")["trace"])
        assertEquals("#8fd3fa", c("conduite", "nuit")["trace"])
        assertEquals("#9b73d6", c("transports", "nuit")["rail"])
        assertEquals("#8f8470", c("randonnee", "nuit")["path"])
        assertEquals("#67625a", c("ville", "nuit")["major"])
        assertEquals(PaletteUsages.Trait("#8c7a5b", 0.5), PaletteUsages.courbes(clair = false))
        assertEquals(PaletteUsages.Trait("#9a7b4f", 0.45), PaletteUsages.courbes(clair = true))
        assertEquals(10.0, PaletteUsages.TAILLES.getValue("conduite").getValue("trace_px"), 0.0)
    }

    @Test fun `les noms se lisent`() {
        for (u in usages) for (v in variantes) {
            val p = c(u, v)
            for ((t, f) in listOf("city" to "cityhalo", "quarter" to "halo", "wlabel" to "halo", "glabel" to "halo"))
                assertTrue("$u $v $t ${cr(p.getValue(t), p.getValue(f))}", cr(p.getValue(t), p.getValue(f)) >= 4.5)
            assertTrue(cr(p.getValue("city"), p.getValue("earth")) >= 4.5 && cr(p.getValue("quarter"), p.getValue("earth")) >= 4.5)
        }
    }

    @Test fun `l itineraire se distingue sans la teinte`() {
        for (u in usages) for (v in variantes) {
            val p = c(u, v)
            for (route in listOf("major", "hw")) {
                val ok = cr(p.getValue("trace"), p.getValue(route)) >= 2.0 || cr(p.getValue("trace_case"), p.getValue(route)) >= 3.0
                assertTrue("$u $v $route", ok)
            }
            assertTrue("$u $v", cr(p.getValue("trace"), p.getValue("earth")) >= 3.0)
        }
    }

    @Test fun `le controle d Igor dit lisible de nuit et de jour`() {
        for (u in usages) {
            val ctl = ThemeCartePerso.controleTheme(PaletteUsages.theme(u, u))
            assertEquals("$u ${ctl.variantes.mapValues { it.value.limites }}", 2, ctl.niveau)
        }
    }

    @Test fun `ce que chaque usage met en avant`() {
        val n = c("conduite", "nuit")
        assertTrue(cr(n.getValue("major"), n.getValue("earth")) >= 4.0 && cr(n.getValue("hw"), n.getValue("earth")) >= 4.5)
        assertTrue(cr(n.getValue("bld"), n.getValue("earth")) < 1.2)
        assertTrue(cr(c("ville", "nuit").getValue("bld"), c("ville", "nuit").getValue("earth")) > 1.4)
        for (v in variantes) {
            val r = c("randonnee", v)
            assertTrue(cr(r.getValue("path"), r.getValue("earth")) >= 3.0)
            assertTrue(cr(r.getValue("wood"), r.getValue("earth")) >= 1.3 && cr(r.getValue("water"), r.getValue("earth")) >= 1.4)
            val t = c("transports", v)
            assertTrue(cr(t.getValue("rail"), t.getValue("earth")) >= 3.0)
            assertTrue(cr(t.getValue("major"), t.getValue("earth")) < 1.6)
            assertTrue(cr(t.getValue("rail"), t.getValue("trace")) >= 2.0)
        }
    }

    @Test fun `les courbes restent discretes et visibles`() {
        // La couleur vue sur le sol (mélange à l'opacité) : visible (≥ 1,4:1) sans lutter avec les chemins.
        fun vue(t: PaletteUsages.Trait, sol: String): String {
            fun rgb(x: String) = listOf(1, 3, 5).map { x.substring(it, it + 2).toInt(16) }
            val a = rgb(t.couleur); val b = rgb(sol)
            return "#" + a.indices.joinToString("") { "%02x".format(Math.round(a[it] * t.opacite + b[it] * (1 - t.opacite)).toInt()) }
        }
        for ((clair, v) in listOf(false to "nuit", true to "jour")) {
            val sol = c("randonnee", v).getValue("earth")
            val k = cr(vue(PaletteUsages.courbes(clair), sol), sol)
            assertTrue("$v $k", k >= 1.4 && k < cr(c("randonnee", v).getValue("path"), sol))
        }
    }

    @Test fun `on the road the 3D buildings stay, the trees and detailed facades go`() {
        val enRoute = PaletteExplorer.config3d(true).toMap()
        org.junit.Assert.assertEquals(false, enRoute["show3dTrees"])
        org.junit.Assert.assertEquals(false, enRoute["show3dFacades"])
        org.junit.Assert.assertFalse("show3dBuildings" in enRoute || "show3dObjects" in enRoute)
        org.junit.Assert.assertEquals(mapOf("show3dTrees" to true), PaletteExplorer.config3d(false).toMap())
    }
}
