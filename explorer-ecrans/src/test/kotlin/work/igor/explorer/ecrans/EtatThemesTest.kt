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
import kotlinx.coroutines.flow.first
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.VueRandonnee
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.GeoException
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.ThemeApplique
import work.igor.commun.explorer.ThemeCarte
import work.igor.commun.explorer.ThemeCartePerso
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte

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
    override suspend fun supprime(chemin: String): JsonElement = rep("DELETE $chemin")
    override suspend fun appel(service: String, donnees: JsonObject) = rep("call/$service") as JsonObject
    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
    override fun entetes(methode: String, url: String): Map<String, String>? = null
}

internal fun themeJson(nom: String, trace: String = "#6CC4F5", base: String = "igor", usage: String? = null): String = if (base == "igor") """
    {"v":1,"nom":"$nom","base":"igor",${usage?.let { "\"usage\":\"$it\"," } ?: ""}"variantes":{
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

    @Test fun `choosing one of Igor's themes keeps a copy of mine and chooses it, then takes that copy again`() = runTest {
        val g = GeoThemes().apply { remplis() }
        g.reponses["GET themes/defauts"] = """{"ok":true,"defauts":[{"id":"depart:randonnee","ligne":"pour marcher","theme":${themeJson("Randonnée", usage = "randonnee")}}]}"""
        g.reponses["POST themes"] = """{"ok":true,"id":"cccccccccccc","theme":${themeJson("Randonnée", usage = "randonnee")}}"""
        val e = ExplorerEtat()
        e.themes.charge(g)
        assertEquals("cccccccccccc", e.themes.choisis(g, e.carte, "depart:randonnee"))
        assertEquals("cccccccccccc", e.carte.reglages.value.perso)
        // La copie part sans identifiant, avec son usage.
        val corps = g.corps.single().jsonObject
        assertFalse("id" in corps)
        assertEquals("randonnee", (corps["theme"]!!.jsonObject["usage"] as kotlinx.serialization.json.JsonPrimitive).content)
        assertTrue(e.themeRandonneeActif())
        // Choisi de nouveau : sa copie est reprise, rien ne repart.
        e.carte.choisisTheme(ThemeCarte.IGOR)
        assertFalse(e.themeRandonneeActif())
        assertEquals("cccccccccccc", e.themes.choisis(g, e.carte, "depart:randonnee"))
        assertEquals(1, g.corps.size)
        // Un des miens est choisi tel quel.
        assertEquals(ID_A, e.themes.choisis(g, e.carte, ID_A))
        assertEquals(1, g.corps.size)
    }

    @Test fun `deleting one of my themes - it leaves the list, and the map if it was chosen`() = runTest {
        val g = GeoThemes().apply { remplis() }
        g.reponses["DELETE themes/$ID_A"] = """{"ok":true,"removed":true}"""
        val e = ExplorerEtat()
        e.themes.charge(g)
        e.carte.choisisThemePerso(ID_A)
        assertTrue(e.themes.supprime(g, e.carte, ID_A))
        assertTrue("DELETE themes/$ID_A" in g.demandes)
        assertEquals(listOf(ID_B), e.themes.vue.value.miens.map { it.id })
        assertNull(e.carte.reglages.value.perso)
        assertEquals("« Nuit bleue » est supprimé.", e.themes.vue.value.message)
    }

    @Test fun `Igor's themes are never deleted, and a refusal is said`() = runTest {
        val g = GeoThemes().apply { remplis() }
        val e = ExplorerEtat()
        e.themes.charge(g)
        assertFalse(e.themes.supprime(g, e.carte, "depart:igor"))
        assertTrue(g.demandes.none { it.startsWith("DELETE") })
        // Le site refuse : le thème reste, le refus est dit.
        assertFalse(e.themes.supprime(g, e.carte, ID_B))
        assertEquals(2, e.themes.vue.value.miens.size)
        assertNotNull(e.themes.vue.value.erreur)
    }

    @Test fun `the Randonnee theme lights Waymarked Trails and the contour lines, the Trails layer lights Waymarked Trails only`() = runTest {
        val g = GeoThemes().apply { remplis() }
        g.reponses["GET themes"] = """{"ok":true,"themes":[{"id":"$ID_A","nom":"Randonnée","base":"igor","versions":1,"at":2,"usage":"randonnee"}]}"""
        g.reponses["GET themes/$ID_A"] = """{"ok":true,"id":"$ID_A","theme":${themeJson("Randonnée", usage = "randonnee")}}"""
        val e = ExplorerEtat()
        val carte = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, carte, horloge = { 0L }, heureLocale = { 12 }).suis() }
        runCurrent()
        assertEquals(VueRandonnee(sentiers = false, courbes = false), carte.randonnee)
        e.carte.bascule(Calque.SENTIERS, true); runCurrent()
        assertEquals(VueRandonnee(sentiers = true, courbes = false), carte.randonnee)
        e.carte.bascule(Calque.SENTIERS, false)
        e.themes.charge(g)
        e.carte.choisisThemePerso(ID_A); runCurrent()
        assertEquals(VueRandonnee(sentiers = true, courbes = true), carte.randonnee)
        assertTrue(e.themeRandonnee.first())
        e.carte.choisisTheme(ThemeCarte.MAPBOX); runCurrent()
        assertEquals(VueRandonnee(sentiers = false, courbes = false), carte.randonnee)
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

    @Test fun `un changement d'eclairage de Lagune Nuit a Jour retransmet le theme une fois`() = runTest {
        // Le style d'igor-geo (Lagune) se recharge à chaque changement de variante : la carte doit le recevoir une fois, pas plus.
        val e = ExplorerEtat(ReglagesCarte(ThemeCarte.LAGUNE, eclairage = Eclairage.NUIT))
        val carte = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, carte, horloge = { 0L }, heureLocale = { 12 }).suis() }
        runCurrent()
        assertEquals(listOf("theme LAGUNE NUIT"), carte.journal.filter { it.startsWith("theme ") })
        carte.journal.clear()
        e.carte.choisisEclairage(Eclairage.JOUR); runCurrent()
        assertEquals(listOf("theme LAGUNE JOUR"), carte.journal.filter { it.startsWith("theme ") })
        assertEquals(ThemeCarte.LAGUNE, e.carte.reglages.value.theme)
    }
}
