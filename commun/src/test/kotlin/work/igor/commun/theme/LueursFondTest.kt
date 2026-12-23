package work.igor.commun.theme

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.theme.LueursFond.Teinte
import work.igor.commun.theme.LueursFond.Voulues

/** Croquis 177 : « pas d'information, pas de lueur ». Tous les états de la légende, les priorités, le hors connexion. */
class LueursFondTest {
    private fun maison(lampes: Int = 0, musique: Boolean = false, ventilateur: Boolean = false, alerte: Boolean = false, enDirect: Boolean = true) =
        LueursFond.maison(enDirect, lampes, musique, ventilateur, alerte)

    @Test fun `tout eteint, aucune lueur`() = assertEquals(Voulues.AUCUNE, maison())

    @Test fun `les lampes allument l'ambre en haut, sur trois paliers`() {
        assertEquals(Teinte.AMBRE, maison(lampes = 1).haut!!.teinte)
        assertEquals(LueursFond.LAMPES_PEU, maison(lampes = 1).haut!!.force)
        for (n in 2..4) assertEquals(LueursFond.LAMPES_MOYEN, maison(lampes = n).haut!!.force)
        for (n in listOf(5, 6, 12, 40)) assertEquals(LueursFond.LAMPES_BEAUCOUP, maison(lampes = n).haut!!.force)
        assertTrue(LueursFond.LAMPES_PEU < LueursFond.LAMPES_MOYEN && LueursFond.LAMPES_MOYEN < LueursFond.LAMPES_BEAUCOUP)
        // Les lampes ne disent rien du bas.
        assertNull(maison(lampes = 3).bas)
    }

    @Test fun `en bas, la musique passe devant le ventilateur`() {
        assertEquals(Teinte.VIOLET, maison(musique = true).bas!!.teinte)
        assertEquals(Teinte.SARCELLE, maison(ventilateur = true).bas!!.teinte)
        assertEquals(Teinte.VIOLET, maison(musique = true, ventilateur = true).bas!!.teinte)
        assertNull(maison(musique = true).haut)
    }

    @Test fun `le haut et le bas sont independants, lampes et musique se montrent ensemble`() {
        val v = maison(lampes = 2, musique = true)
        assertEquals(Teinte.AMBRE, v.haut!!.teinte); assertEquals(Teinte.VIOLET, v.bas!!.teinte)
    }

    @Test fun `l'alerte prend le haut et le bas, devant tout`() {
        val v = maison(lampes = 6, musique = true, ventilateur = true, alerte = true)
        assertEquals(Teinte.ROUGE, v.haut!!.teinte); assertEquals(Teinte.ROUGE, v.bas!!.teinte)
        assertTrue(v.haut!!.vive && v.bas!!.vive)
    }

    @Test fun `sans la maison, rien, meme en alerte`() {
        assertEquals(Voulues.AUCUNE, maison(lampes = 6, musique = true, ventilateur = true, alerte = true, enDirect = false))
    }

    @Test fun `une alerte arrive en 0,6 s, tout le reste prend 2 s, son depart aussi`() {
        assertEquals(600, LueursFond.dureeMs(maison(alerte = true).haut))
        assertEquals(2_000, LueursFond.dureeMs(maison(lampes = 1).haut))
        assertEquals(2_000, LueursFond.dureeMs(maison(musique = true).bas))
        assertEquals(2_000, LueursFond.dureeMs(null))   // une lueur qui s'éteint, celle d'une alerte comprise
    }

    private fun e(id: String, etat: String, attrs: String = "{}") = EntityState(id, etat, Json.parseToJsonElement(attrs) as JsonObject)

    @Test fun `la regle se lit dans les etats deja recus de la maison`() {
        val calme = listOf(e("light.salon", "off"), e("media_player.enceinte", "paused"), e("fan.chambre", "off"),
            e("alarm_control_panel.maison", "armed_away"), e("binary_sensor.fumee", "off", """{"device_class":"smoke"}"""))
        assertEquals(Voulues.AUCUNE, LueursFond.maison(calme, enDirect = true))
        val soir = listOf(e("light.salon", "on"), e("light.cuisine", "on"), e("light.couloir", "unavailable"), e("media_player.enceinte", "playing"), e("fan.chambre", "on"))
        assertEquals(maison(lampes = 2, musique = true, ventilateur = true), LueursFond.maison(soir, enDirect = true))
        assertEquals(Voulues.AUCUNE, LueursFond.maison(soir, enDirect = false))
        // Les trois alertes de la légende : l'alarme déclenchée, la fumée, la fuite. Une porte ouverte n'en est pas une.
        for (alerte in listOf(e("alarm_control_panel.maison", "triggered"), e("binary_sensor.fumee", "on", """{"device_class":"smoke"}"""),
            e("binary_sensor.fuite", "on", """{"device_class":"moisture"}""")))
            assertEquals(Teinte.ROUGE, LueursFond.maison(soir + alerte, enDirect = true).haut!!.teinte)
        assertEquals(Teinte.AMBRE, LueursFond.maison(soir + e("binary_sensor.porte", "on", """{"device_class":"door"}"""), enDirect = true).haut!!.teinte)
        // L'alarme de Camille armée, sans être déclenchée : pas de rouge.
        assertNull(LueursFond.maison(listOf(e("alarm_control_panel.camille", "armed_home")), enDirect = true).haut)
    }

    @Test fun `l'autoradio, une lueur derriere le guidage, de la couleur de la fleche`() {
        fun route(guide: Boolean = true, etape: Boolean = false, degrade: Boolean = false, radar: Boolean = false) = LueursFond.route(guide, etape, degrade, radar)
        assertEquals(Voulues.AUCUNE, route(guide = false))
        assertEquals(Voulues.AUCUNE, route(guide = false, etape = true))
        assertEquals(Teinte.SARCELLE, route().bas!!.teinte)
        assertEquals(Teinte.VIOLET, route(etape = true).bas!!.teinte)
        assertEquals(Teinte.AMBRE, route(degrade = true).bas!!.teinte)
        assertEquals(Teinte.AMBRE, route(degrade = true, etape = true).bas!!.teinte)
        assertNull(route().haut)
        // Le rouge du radar s'ajoute derrière la vitesse, il ne remplace pas la lueur du trajet ; il arrive en 0,6 s.
        val r = route(etape = true, radar = true)
        assertEquals(Teinte.ROUGE, r.haut!!.teinte); assertEquals(Teinte.VIOLET, r.bas!!.teinte)
        assertEquals(600, LueursFond.dureeMs(r.haut)); assertEquals(2_000, LueursFond.dureeMs(r.bas))
        // Un radar sans trajet : le rouge seul.
        assertEquals(Teinte.ROUGE, route(guide = false, radar = true).haut!!.teinte)
    }

    // ----- la couleur réelle des lampes (demande du 23 décembre 2026) -----
    private fun composantes(c: Long) = Triple((c shr 16 and 0xFF).toInt(), (c shr 8 and 0xFF).toInt(), (c and 0xFF).toInt())

    @Test fun `une lampe bleue donne une lueur bleue, pas ambre`() {
        val (r, v, b) = composantes(LueursFond.maison(listOf(e("light.a", "on", """{"rgb_color":[0,60,255]}""")), true).haut!!.couleurs.single())
        assertTrue(b > 150 && r < 20 && v < 80)
    }

    @Test fun `un blanc chaud reste l'ambre du croquis, a peu de chose pres`() {
        val (r, v, b) = composantes(LueursFond.maison(listOf(e("light.a", "on", """{"color_temp_kelvin":2700}""")), true).haut!!.couleurs.single())
        assertEquals(185, r); assertTrue(v in 110..130 && b in 40..80)
    }

    @Test fun `une lampe qui ne dit pas sa couleur donne l'ambre`() =
        assertEquals(listOf(Teinte.AMBRE.argb), LueursFond.maison(listOf(e("light.a", "on")), true).haut!!.couleurs)

    @Test fun `deux couleurs differentes se montrent ensemble, les voisines se fondent en une`() {
        val etats = listOf(e("light.a", "on", """{"rgb_color":[0,60,255]}"""), e("light.b", "on", """{"color_temp_kelvin":2700}"""), e("light.c", "on", """{"color_temp_kelvin":2500}"""))
        val v = LueursFond.maison(etats, true).haut!!
        assertEquals(2, v.couleurs.size); assertEquals(LueursFond.LAMPES_MOYEN, v.force)
        // L'ordre des appareils ne change pas le dessin.
        assertEquals(v.couleurs, LueursFond.maison(etats.reversed(), true).haut!!.couleurs)
    }

    @Test fun `trois couleurs au plus, les plus portees`() {
        val rouge = 0xFFFF0000L; val vert = 0xFF00FF00L; val bleu = 0xFF0000FFL; val magenta = 0xFFFF00FFL
        val m = LueursFond.melange(listOf(rouge, rouge, vert, vert, bleu, bleu, magenta))
        assertEquals(3, m.size); assertTrue(m.none { composantes(it).let { (r, _, b) -> r > 100 && b > 100 } })
    }

    @Test fun `une lampe eteinte ne donne pas sa couleur, l'alerte reste rouge seule`() {
        val bleue = e("light.b", "off", """{"rgb_color":[0,60,255]}""")
        assertEquals(listOf(Teinte.AMBRE.argb), LueursFond.maison(listOf(bleue, e("light.a", "on")), true).haut!!.couleurs)
        assertEquals(listOf(Teinte.ROUGE.argb), LueursFond.maison(listOf(e("light.b", "on", """{"rgb_color":[0,60,255]}"""), e("alarm_control_panel.m", "triggered")), true).haut!!.couleurs)
    }
}
