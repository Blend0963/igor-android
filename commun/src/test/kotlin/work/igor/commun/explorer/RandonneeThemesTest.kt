package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** La randonnée (sentiers de Waymarked Trails, couleur du balisage, courbes) et les thèmes par usage (10 décembre 2026). */
class RandonneeThemesTest {
    private fun theme(nom: String = "Randonnée", usage: String? = "randonnee"): ThemeCartePerso.Theme = ThemeCartePerso.verifier(Json.parseToJsonElement(
        """
        {"v":1,"nom":"$nom","base":"igor",${usage?.let { "\"usage\":\"$it\"," } ?: ""}"variantes":{
          "nuit":{"couleurs":{"earth":"#1f3a3d","major":"#8c90c2","trace":"#6CC4F5"},"tailles":{},"polices":{}},
          "jour":{"couleurs":{"earth":"#a9c6a2","major":"#ffffff","trace":"#1c6fb0"},"tailles":{},"polices":{}}}}
        """.trimIndent(),
    )).first

    // --- Waymarked Trails ---
    @Test fun `la couche de Waymarked Trails - adresse, zooms, tuile et attribution`() {
        assertEquals("https://tile.waymarkedtrails.org/hiking/{z}/{x}/{y}.png", SentiersWaymarked.URL)
        assertEquals(8, SentiersWaymarked.ZOOM_MIN)
        assertEquals(17, SentiersWaymarked.ZOOM_MAX)
        assertEquals(256, SentiersWaymarked.TUILE)
        assertEquals("Sentiers et pistes : données © OpenStreetMap", SentiersWaymarked.ATTRIBUTION)
    }

    @Test fun `la couche se montre quand le calque Sentiers est allume ou le theme Randonnee choisi`() {
        assertFalse(SentiersWaymarked.visible(calqueSentiers = false, themeRandonnee = false))
        // Igor Sport (croquis 148) : plus de raster, les sentiers sont vectoriels.
        assertFalse(SentiersWaymarked.visible(calqueSentiers = true, themeRandonnee = false))
        assertFalse(SentiersWaymarked.visible(calqueSentiers = false, themeRandonnee = true))
        // Les courbes de niveau : avec le thème Randonnée seulement, dès le zoom 12, sur le fond Mapbox.
        assertEquals(12.0, SentiersWaymarked.COURBES_ZOOM, 0.0)
        assertEquals("mapbox://mapbox.mapbox-terrain-v2", SentiersWaymarked.COURBES_SOURCE)
        assertEquals("contour", SentiersWaymarked.COURBES_CALQUE)
        assertTrue(SentiersWaymarked.courbes(themeRandonnee = true))
        assertFalse(SentiersWaymarked.courbes(themeRandonnee = false))
    }

    // --- la couleur du balisage ---
    @Test fun `la couleur d'un sentier - la sienne, sinon celle du balisage (osmc), sinon celle du reseau`() {
        assertEquals("#3366CC", Sentiers.couleur("lwn", "#3366cc", "red:white:red_bar"))
        assertEquals("#FFFF00", Sentiers.couleur("lwn", "", "yellow:white:yellow_bar"))
        assertEquals("#FF0000", Sentiers.couleur("lwn", "", "red:white:red_bar"))
        assertEquals("#0000FF", Sentiers.couleur("", "", " Blue :white"))
        assertEquals("#E5323B", Sentiers.couleur("nwn", "", "nimporte:white"))
        assertEquals("#F2C14E", Sentiers.couleur("lwn", "", ""))
        assertEquals("#F2C14E", Sentiers.couleur("lwn", "", ":white:red_bar"))
        // Sans balisage, comme avant.
        assertEquals("#E5323B", Sentiers.couleur("nwn", ""))
    }

    @Test fun `le balisage arrive avec le sentier (osmc)`() {
        val t = Lecture.sentiers(Json.parseToJsonElement(
            """{"ok":true,"geojson":{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"MultiLineString","coordinates":[[[2.1,48.7],[2.2,48.71]]]},"properties":{"id":"r9","name":"PR 3","ref":"","net":"lwn","colour":"","osmc":"yellow:white:yellow_bar"}}]}}""",
        ))
        assertEquals("yellow:white:yellow_bar", t.sentiers.single().osmc)
        // Un ancien carreau (sans osmc) se lit toujours.
        val vieux = Lecture.sentiers(Json.parseToJsonElement(
            """{"ok":true,"geojson":{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"MultiLineString","coordinates":[[[2.1,48.7],[2.2,48.71]]]},"properties":{"id":"r9","net":"nwn"}}]}}""",
        ))
        assertEquals("", vieux.sentiers.single().osmc)
    }

    // --- l'usage d'un thème ---
    @Test fun `l'usage d'un theme est facultatif, dans une liste fermee, et se relit`() {
        assertEquals("randonnee", theme().usage)
        assertNull(theme(usage = null).usage)
        assertEquals(theme(), ThemeCartePerso.verifier(ThemesSite.enJson(theme())).first)
        assertFalse("usage" in ThemesSite.enJson(theme(usage = null)))
        assertEquals(JsonPrimitive("randonnee"), ThemesSite.enJson(theme())["usage"])
        assertThrows(ThemeCartePerso.ThemeRefuse::class.java) { theme(usage = "javascript") }
        assertThrows(ThemeCartePerso.ThemeRefuse::class.java) { theme(usage = "Randonnee") }
    }

    @Test fun `le theme Randonnee actif - celui choisi porte l'usage randonnee`() {
        assertTrue(ThemesUsage.randonnee(theme()))
        assertFalse(ThemesUsage.randonnee(theme(nom = "Ville", usage = "ville")))
        assertFalse(ThemesUsage.randonnee(theme(usage = null)))
        assertFalse(ThemesUsage.randonnee(null))
    }

    @Test fun `choisir un theme d'Igor reprend sa copie deja gardee plutot que d'en refaire une`() {
        val miens = listOf("0123456789ab" to theme(nom = "Ville", usage = "ville"), "bbbbbbbbbbbb" to theme())
        assertEquals("bbbbbbbbbbbb", ThemesUsage.copieDe(theme(), miens))
        assertNull(ThemesUsage.copieDe(theme(nom = "Transports", usage = "transports"), miens))
        // Même nom mais un autre usage : ce n'est pas sa copie.
        assertNull(ThemesUsage.copieDe(theme(nom = "Ville", usage = null), miens))
    }

    // --- supprimer ---
    @Test fun `seul un theme de la personne se supprime, jamais un theme d'Igor`() {
        assertTrue(ThemesSite.supprimable("0123456789ab"))
        for (id in listOf("depart:randonnee", "depart:igor", "", "0123456789AB", "0123456789abc", null)) assertFalse(id.toString(), ThemesSite.supprimable(id))
        assertTrue(ThemesSite.lisSuppression(Json.parseToJsonElement("""{"ok":true,"removed":true}""")))
        assertFalse(ThemesSite.lisSuppression(Json.parseToJsonElement("""{"ok":true,"removed":false}""")))
        assertFalse(ThemesSite.lisSuppression(JsonObject(emptyMap())))
    }
}
