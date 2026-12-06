package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.GeoException
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.ThemeApplique
import work.igor.commun.explorer.ThemeCarte
import work.igor.commun.explorer.ThemeCartePerso
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.Panneau

/** igor-geo, joué pour les thèmes : une réponse par chemin exact, chaque demande et chaque corps notés. */
class GeoThemes : Geo {
    override val base = "https://igor.exemple/site/app/geo/"
    val reponses = mutableMapOf<String, String>()
    val demandes = mutableListOf<String>()
    val corps = mutableListOf<JsonElement>()
    var refus: GeoException? = null
    private fun rep(c: String): JsonElement {
        demandes += c
        refus?.let { throw it }
        return Json.parseToJsonElement(reponses[c] ?: throw GeoException(404, "pas de réponse pour $c"))
    }
    override suspend fun get(chemin: String, parametres: Map<String, String>) = rep("GET $chemin")
    override suspend fun post(chemin: String, corps: JsonElement): JsonElement { this.corps += corps; return rep("POST $chemin") }
    override suspend fun appel(service: String, donnees: JsonObject) = rep("call/$service") as JsonObject
    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
    override fun entetes(methode: String, url: String): Map<String, String>? = null
}

internal fun themeJson(nom: String, trace: String = "#6CC4F5", base: String = "igor"): String = if (base == "igor") """
    {"v":1,"nom":"$nom","base":"igor","variantes":{
      "nuit":{"couleurs":{"earth":"#1f3a3d","water":"#2a2f66","major":"#8c90c2","city":"#e2e4ff","halo":"#11122a","trace":"$trace","position":"#E0372F","radar":"#e2a94a"},"tailles":{"trace_px":7.0},"polices":{}},
      "jour":{"couleurs":{"earth":"#a9c6a2","water":"#3fb2d6","major":"#ffffff","city":"#20303f","halo":"#ffffff","trace":"#1c6fb0","position":"#c21f17","radar":"#b07a1a"},"tailles":{"trace_px":7.0},"polices":{}}}}
""".trimIndent() else """
    {"v":1,"nom":"$nom","base":"standard","variantes":{
      "nuit":{"standard":{"lightPreset":"night","colorRoads":"#8c90c2"},"igor":{"couleurs":{"trace":"$trace"},"tailles":{}}},
      "jour":{"standard":{"lightPreset":"day"},"igor":{"couleurs":{"trace":"#1c6fb0"},"tailles":{}}}}}
""".trimIndent()

internal const val ID_A = "0123456789ab"
internal const val ID_B = "bbbbbbbbbbbb"

internal fun GeoThemes.remplis() {
    reponses["GET themes/defauts"] = """{"ok":true,"defauts":[{"id":"depart:igor","ligne":"la palette d'Explorer","theme":${themeJson("Igor")}}]}"""
    reponses["GET themes"] = """{"ok":true,"themes":[{"id":"$ID_A","nom":"Nuit bleue","base":"igor","versions":2,"at":2},{"id":"$ID_B","nom":"Standard doux","base":"standard","versions":1,"at":1}]}"""
    reponses["GET themes/$ID_A"] = """{"ok":true,"id":"$ID_A","theme":${themeJson("Nuit bleue", trace = "#59D0E0")}}"""
    reponses["GET themes/$ID_B"] = """{"ok":true,"id":"$ID_B","theme":${themeJson("Standard doux", base = "standard")}}"""
}

@OptIn(ExperimentalCoroutinesApi::class)
class EtatThemesTest {
    @Test fun `the panel reads the person's themes and the starting ones from the site`() = runTest {
        val g = GeoThemes().apply { remplis() }
        val e = ExplorerEtat()
        e.themes.charge(g)
        val v = e.themes.vue.value
        assertFalse(v.chargement)
        assertNull(v.erreur)
        assertEquals(listOf(ID_A, ID_B), v.miens.map { it.id })
        assertEquals("Nuit bleue", v.miens[0].theme.nom)
        assertEquals(listOf("depart:igor"), v.defauts.map { it.id })
    }

    @Test fun `a refusal from the site is said, nothing breaks`() = runTest {
        val g = GeoThemes().apply { refus = GeoException(403, "La carte n'est pas ouverte à cet appareil.") }
        val e = ExplorerEtat()
        e.themes.charge(g)
        assertEquals("La carte n'est pas ouverte à cet appareil.", e.themes.vue.value.erreur)
        assertTrue(e.themes.vue.value.miens.isEmpty())
    }

    @Test fun `choosing one of my themes is kept, choosing Igor or Mapbox again forgets it`() {
        val gardes = mutableListOf<ReglagesCarte>()
        val e = ExplorerEtat(garde = { gardes += it })
        e.carte.choisisThemePerso(ID_A)
        assertEquals(ID_A, e.carte.reglages.value.perso)
        assertEquals(ID_A, gardes.last().perso)
        e.carte.choisisTheme(ThemeCarte.MAPBOX)
        assertNull(e.carte.reglages.value.perso)
        e.carte.choisisThemePerso(ID_A)
        e.carte.choisisEclairage(Eclairage.JOUR)
        assertNull(e.carte.reglages.value.perso)
        // Un identifiant qui n'est pas celui d'igor-geo (un thème de départ) n'est jamais gardé comme choix.
        e.carte.choisisThemePerso("depart:igor")
        assertNull(e.carte.reglages.value.perso)
    }

    @Test fun `the chosen theme really goes to the map, with the variant of the hour`() = runTest {
        val g = GeoThemes().apply { remplis() }
        val e = ExplorerEtat()
        val carte = CarteFactice()
        // Midi : la variante « jour » (éclairage AUTO, sans position : l'heure locale).
        backgroundScope.launch { LiaisonCarte(e, carte, horloge = { 0L }, heureLocale = { 12 }).suis() }
        runCurrent()
        assertNull(carte.themePerso)
        e.themes.charge(g)
        e.carte.choisisThemePerso(ID_A); runCurrent()
        val a = carte.themePerso as ThemeApplique.StyleSite
        assertEquals("themes/$ID_A/style", a.chemin)
        assertEquals("jour", a.parametres["variante"])
        // Un thème Standard : ses propriétés.
        e.carte.choisisThemePerso(ID_B); runCurrent()
        assertTrue(carte.themePerso is ThemeApplique.Standard)
        // Retour au thème Igor : plus rien d'à soi sur la carte.
        e.carte.choisisTheme(ThemeCarte.IGOR); runCurrent()
        assertNull(carte.themePerso)
        assertEquals(ThemeCarte.IGOR, carte.theme)
    }

    @Test fun `a theme chosen before (kept) is read again at the start, only that one`() = runTest {
        val g = GeoThemes().apply { remplis() }
        val e = ExplorerEtat(ReglagesCarte(perso = ID_A))
        e.themes.chargeLeChoisi(g, e.carte.reglages.value.perso)
        assertEquals(listOf("GET themes/$ID_A"), g.demandes)
        assertEquals("Nuit bleue", e.themes.vue.value.theme(ID_A)?.nom)
    }

    @Test fun `retouching a starting theme makes a copy, saved as a new theme of mine`() = runTest {
        val g = GeoThemes().apply { remplis() }
        val e = ExplorerEtat()
        e.themes.charge(g)
        assertTrue(e.themes.ouvre("depart:igor"))
        e.themes.retouche { choisir("trace"); poseCouleur("trace", "#E2A94A") }
        val r = e.themes.retouche.value!!
        assertEquals("Igor (copie)", r.edition.theme.nom)
        assertTrue(r.edition.peutAnnuler)
        assertNull(r.id)
        g.reponses["POST themes"] = """{"ok":true,"id":"cccccccccccc","theme":${themeJson("Igor (copie)", trace = "#E2A94A")}}"""
        val id = e.themes.enregistre(g)
        assertEquals("cccccccccccc", id)
        // Une copie neuve part sans identifiant.
        assertFalse("id" in g.corps.single().jsonObject)
        assertEquals("cccccccccccc", e.themes.retouche.value!!.id)
        assertEquals("cccccccccccc", e.themes.vue.value.miens.first().id)
        assertEquals("Version enregistrée.", e.themes.retouche.value!!.message)
    }

    @Test fun `saving one of my themes again sends a new version with its id`() = runTest {
        val g = GeoThemes().apply { remplis() }
        val e = ExplorerEtat()
        e.themes.charge(g)
        assertTrue(e.themes.ouvre(ID_A))
        e.themes.retouche { variante("jour"); poseCouleur("major", "#ECE7DE") }
        g.reponses["POST themes"] = """{"ok":true,"id":"$ID_A","theme":${themeJson("Nuit bleue")}}"""
        assertEquals(ID_A, e.themes.enregistre(g))
        assertEquals(ID_A, (g.corps.single().jsonObject["id"] as kotlinx.serialization.json.JsonPrimitive).content)
        assertEquals(2, e.themes.vue.value.miens.size)
    }

    @Test fun `use everywhere - saves only what must be, then chooses it on the map`() = runTest {
        val g = GeoThemes().apply { remplis() }
        val e = ExplorerEtat()
        e.themes.charge(g)
        // Un des miens, sans retouche : rien n'est envoyé, il est choisi.
        e.themes.ouvre(ID_A)
        assertEquals(ID_A, e.themes.utilise(g, e.carte))
        assertTrue(g.corps.isEmpty())
        assertEquals(ID_A, e.carte.reglages.value.perso)
        // Un thème de départ : enregistré d'abord comme une copie, puis choisi.
        e.themes.ouvre("depart:igor")
        g.reponses["POST themes"] = """{"ok":true,"id":"cccccccccccc","theme":${themeJson("Igor (copie)")}}"""
        assertEquals("cccccccccccc", e.themes.utilise(g, e.carte))
        assertEquals(1, g.corps.size)
        assertEquals("cccccccccccc", e.carte.reglages.value.perso)
        assertFalse(e.themes.retouche.value!!.modifie)
    }

    @Test fun `a refused save is said and the retouch is kept`() = runTest {
        val g = GeoThemes().apply { remplis() }
        val e = ExplorerEtat()
        e.themes.charge(g)
        e.themes.ouvre(ID_A)
        e.themes.retouche { poseCouleur("trace", "#E2A94A") }
        g.reponses.remove("POST themes")
        assertNull(e.themes.enregistre(g))
        val r = e.themes.retouche.value!!
        assertNotNull(r.message)
        assertTrue(r.edition.peutAnnuler)
    }

    @Test fun `the retouch opens as its own panel above the layers, and back returns to them`() {
        val e = ExplorerEtat()
        e.onglet(Panneau.CALQUES)
        e.panneaux.ouvre(Panneau.THEME)
        assertEquals(Panneau.THEME, e.panneaux.ouvert.value)
        assertTrue(e.retour())
        assertEquals(Panneau.CALQUES, e.panneaux.ouvert.value)
    }

    @Test fun `the readability check only warns - a hard-to-read theme can still be chosen`() = runTest {
        val g = GeoThemes().apply { remplis() }
        g.reponses["GET themes/$ID_A"] = """{"ok":true,"id":"$ID_A","theme":${themeJson("Trop discret", trace = "#1f3a3d")}}"""
        val e = ExplorerEtat()
        e.themes.charge(g)
        val t = e.themes.vue.value.theme(ID_A)!!
        assertEquals(0, ThemeCartePerso.controleTheme(t).niveau)
        e.carte.choisisThemePerso(ID_A)
        assertEquals(ID_A, e.carte.reglages.value.perso)
    }
}
