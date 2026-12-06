package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les thèmes de la personne, lus et écrits par les routes /geo/themes du site (croquis 75), et ce que la carte en applique. */
class ThemesSiteTest {
    private fun lire(s: String): JsonElement = Json.parseToJsonElement(s)

    private val igorJson = """
        {"v":1,"nom":"Mon thème","base":"igor","variantes":{
          "nuit":{"couleurs":{"earth":"#1f3a3d","major":"#8c90c2","trace":"#6CC4F5"},"tailles":{"trace_px":8.0},
                  "polices":{"noms_villes":{"famille":"barlow","graisse":700}}},
          "jour":{"couleurs":{"earth":"#a9c6a2","major":"#ffffff","trace":"#1c6fb0"},"tailles":{"trace_px":8.0},"polices":{}}}}
    """.trimIndent()

    private val standardJson = """
        {"v":1,"nom":"Standard à moi","base":"standard","variantes":{
          "nuit":{"standard":{"lightPreset":"night","theme":"faded","colorRoads":"#8c90c2"},"igor":{"couleurs":{"trace":"#6CC4F5"},"tailles":{"trace_px":8.0}}},
          "jour":{"standard":{"lightPreset":"day","show3dObjects":true},"igor":{"couleurs":{"trace":"#1c6fb0"},"tailles":{}}}}}
    """.trimIndent()

    private val igor = ThemeCartePerso.verifier(lire(igorJson)).first
    private val standard = ThemeCartePerso.verifier(lire(standardJson)).first

    @Test fun `un theme ecrit en JSON se relit a l'identique (Igor et Standard)`() {
        assertEquals(igor, ThemeCartePerso.verifier(ThemesSite.enJson(igor)).first)
        assertEquals(standard, ThemeCartePerso.verifier(ThemesSite.enJson(standard)).first)
    }

    @Test fun `seul un identifiant du site (12 chiffres hexadecimaux) est accepte`() {
        assertTrue(ThemesSite.idValide("0123456789ab"))
        assertFalse(ThemesSite.idValide("depart:igor"))
        assertFalse(ThemesSite.idValide("../secrets"))
        assertFalse(ThemesSite.idValide("0123456789AB"))
        assertFalse(ThemesSite.idValide(null))
    }

    @Test fun `la liste des themes de la personne, sans ce qui est mal forme`() {
        val l = ThemesSite.lisListe(lire("""
            {"ok":true,"themes":[
              {"id":"0123456789ab","nom":"Nuit bleue","base":"igor","versions":3,"at":1700},
              {"id":"pas-un-id","nom":"x","base":"igor","versions":1,"at":1},
              {"id":"aaaaaaaaaaaa","nom":"Standard","base":"standard","versions":1,"at":1600}
            ]}
        """))
        assertEquals(listOf("0123456789ab", "aaaaaaaaaaaa"), l.map { it.id })
        assertEquals("Nuit bleue", l[0].nom)
        assertEquals(3, l[0].versions)
        assertEquals(emptyList<ThemesSite.Resume>(), ThemesSite.lisListe(lire("""{"ok":true}""")))
    }

    @Test fun `les themes de depart, un theme refuse est laisse de cote`() {
        val d = ThemesSite.lisDefauts(lire("""
            {"ok":true,"defauts":[
              {"id":"depart:igor","ligne":"la palette","theme":$igorJson},
              {"id":"depart:casse","ligne":"x","theme":{"v":9}},
              {"id":"depart:standard","ligne":"Mapbox","theme":$standardJson}
            ]}
        """))
        assertEquals(listOf("depart:igor", "depart:standard"), d.map { it.first })
        assertEquals("la palette", d[0].second)
        assertEquals(igor, d[0].third)
    }

    @Test fun `un theme lu, et la reponse d'un enregistrement`() {
        assertEquals(igor, ThemesSite.lisUn(lire("""{"ok":true,"id":"0123456789ab","theme":$igorJson}""")))
        assertEquals("0123456789ab", ThemesSite.lisId(lire("""{"ok":true,"id":"0123456789ab","theme":$igorJson}""")))
        assertNull(ThemesSite.lisId(lire("""{"ok":true,"id":"../x"}""")))
    }

    @Test fun `le corps d'un enregistrement - nouvelle copie sans id, nouvelle version avec`() {
        val neuf = ThemesSite.corps(null, igor).jsonObject
        assertEquals(setOf("theme"), neuf.keys)
        val version = ThemesSite.corps("0123456789ab", igor).jsonObject
        assertEquals("0123456789ab", version["id"]!!.jsonPrimitive.content)
        assertEquals(igor, ThemeCartePerso.verifier(version["theme"]!!).first)
    }

    @Test fun `la carte applique un theme d'Igor par le style que rend le site, selon la variante`() {
        val nuit = ThemeApplique.de("0123456789ab", igor, clair = false) as ThemeApplique.StyleSite
        assertEquals("themes/0123456789ab/style", nuit.chemin)
        assertEquals(mapOf("variante" to "nuit", "b3" to "1"), nuit.parametres)
        assertTrue(GeoChemin.valide(nuit.chemin))
        val jour = ThemeApplique.de("0123456789ab", igor, clair = true) as ThemeApplique.StyleSite
        assertEquals("jour", jour.parametres["variante"])
        assertFalse(nuit.cle == jour.cle)
        assertEquals("#6CC4F5", nuit.overlay.couleurs["trace"])
    }

    @Test fun `la carte applique un theme Standard par ses proprietes`() {
        val a = ThemeApplique.de("aaaaaaaaaaaa", standard, clair = false) as ThemeApplique.Standard
        assertEquals(ThemeCartePerso.configStandard(standard, "nuit"), a.config)
        assertTrue(("theme" to "faded") in a.config)
        val j = ThemeApplique.de("aaaaaaaaaaaa", standard, clair = true) as ThemeApplique.Standard
        assertTrue(("lightPreset" to "day") in j.config)
    }

    @Test fun `rien a appliquer sans identifiant du site ou sans theme`() {
        assertNull(ThemeApplique.de(null, igor, clair = false))
        assertNull(ThemeApplique.de("0123456789ab", null, clair = false))
        assertNull(ThemeApplique.de("depart:igor", igor, clair = false))
    }

    @Test fun `le theme choisi est garde dans les reglages, et un mauvais identifiant est oublie`() {
        val r = ReglagesCarte(perso = "0123456789ab")
        assertEquals(r, ReglagesCarte.lis(r.enTexte()))
        assertTrue(r.enTexte().endsWith(";perso=0123456789ab"))
        assertNull(ReglagesCarte.lis("v=2;theme=igor;perso=../x").perso)
        // Sans thème à soi, le texte ne change pas (les réglages déjà gardés restent les mêmes).
        assertEquals("v=2;theme=igor;eclairage=auto;calques=trafic,relief,trajets;vue=3d", ReglagesCarte().enTexte())
    }
}
