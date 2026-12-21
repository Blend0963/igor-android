package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 21 décembre : « dans 5 min » alors que le bus était passé. Les minutes se recomptent depuis l'heure du passage. */
class PassagesEnDirectTest {
    private val t0 = 1_766_336_400_000L
    private fun d(ligne: String, a: Long?, min: Int = 5) = Depart("Bus", ligne, "#6E8494", "#FFFFFF", "Gare", "18:05", min, true, 0, "", a)

    @Test fun `minutes are counted again from the passage time, departed ones removed`() {
        val l = listOf(d("38", t0 + 5 * 60_000), d("91", t0 + 20_000), d("21", t0 - 60_000), d("27", null, min = 7))
        // Quatre minutes plus tard : le 38 dans 1 min, le 91 et le 21 partis, le 27 (sans heure) inchangé.
        val apres = Gares.aJour(l, t0 + 4 * 60_000)
        assertEquals(listOf("38" to 1, "27" to 7), apres.map { it.ligne to it.minutes })
        // Tout de suite : le 91 à quai (0), le 21 parti depuis plus de 30 s.
        assertEquals(listOf("38" to 5, "91" to 0, "27" to 7), Gares.aJour(l, t0).map { it.ligne to it.minutes })
        // Parti depuis 20 s seulement : encore montré, « à quai ».
        assertEquals(0, Gares.aJour(listOf(d("91", t0)), t0 + 20_000).single().minutes)
    }

    @Test fun `the passage time is read from igor-geo, missing or zero is unknown`() {
        val o = Json.parseToJsonElement("""{"ok":true,"enabled":true,"source":"prim","direct":true,"departures":[
            {"mode":"RER","line":"A","color":"#E2231A","text_color":"#FFFFFF","direction":"Cergy","time":"18:05","min":3,"realtime":true,"delay":0,"at":$t0},
            {"mode":"RER","line":"A","direction":"Boissy","time":"18:07","min":5,"realtime":false,"delay":0},
            {"mode":"RER","line":"A","direction":"Boissy","time":"18:07","min":5,"realtime":false,"delay":0,"at":0}]}""")
        val l = Lecture.departs(o).departs
        assertEquals(t0, l[0].a); assertNull(l[1].a); assertNull(l[2].a)
    }

    /** 21 décembre (capture) : « Bus 238 à quai vers Zac Louvresses » alors que ce bus était parti ; la fiche montrait le 238 vers Saint-Gratien dans 13 min. */
    @Test fun `Igor's sentence counts the minutes again too, a departed bus is not at the stop`() {
        val parti = Depart("Bus", "238", "#F49FC4", "#111111", "Zac Louvresses", "18:06", 0, true, 0, "", t0)
        val suivant = Depart("Bus", "238", "#F49FC4", "#111111", "Saint-Gratien", "18:19", 13, true, 0, "", t0 + 13 * 60_000)
        val d = Departs(true, true, null, null, listOf(parti, suivant), emptyList(), "prim")
        // Une minute plus tard, le bus vers Zac Louvresses est parti.
        assertEquals("Bus 238 dans 12 min vers Saint-Gratien.", Gares.conseil(d, t0 + 60_000))
    }
}
