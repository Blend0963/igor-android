package work.igor.commun.guidage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo

/** Croquis 157 : la route du téléphone, envoyée au cœur pour les outils de la voiture. */
class TraceGuidageTest {
    private fun ligne(n: Int) = (0 until n).map { i -> PointGeo(48.0 + i * 0.001, 2.0 + kotlin.math.sin(i / 7.0) * 0.01) }

    @Test fun `la simplification garde les deux bouts et tient en 400 points`() {
        val pts = ligne(5_000)
        val s = Simplification.douglasPeucker(pts, 400)
        assertTrue(s.size in 2..400)
        assertEquals(pts.first(), s.first())
        assertEquals(pts.last(), s.last())
    }

    @Test fun `une ligne droite se resume a deux points, une courte reste telle quelle`() {
        val droite = (0..1000).map { PointGeo(48.0 + it * 0.001, 2.0) }
        assertEquals(2, Simplification.douglasPeucker(droite, 400).size)
        val courte = ligne(30)
        assertEquals(30, Simplification.douglasPeucker(courte, 400).size)
    }

    @Test fun `le corps suit le contrat du site`() {
        val t = TraceGuidage(
            seq = 7, points = listOf(PointGeo(48.123456789, 2.987654321), PointGeo(48.2, 2.1)), departMs = 1_700_000_000_000,
            destination = LieuTrace("  Gare\u200B de Lyon " + "x".repeat(80), 48.84, 2.37),
            etapes = (1..5).map { LieuTrace("Étape $it", 48.0, 2.0) },
        )
        val o = Json.parseToJsonElement(String(TraceGuidageWire.body(t)!!)).jsonObject
        assertEquals(1L, o["v"]!!.jsonPrimitive.long)
        assertEquals(7L, o["seq"]!!.jsonPrimitive.long)
        val p0 = o["points"]!!.jsonArray[0].jsonArray
        assertEquals("2.98765", p0[0].jsonPrimitive.content)   // [lon, lat], 5 décimales
        assertEquals("48.12346", p0[1].jsonPrimitive.content)
        val nom = o["destination"]!!.jsonObject["nom"]!!.jsonPrimitive.content
        assertTrue(nom.length <= 60 && nom.startsWith("Gare de Lyon"))
        assertEquals(3, (o["etapes"] as JsonArray).size)
        assertEquals(setOf("v", "seq", "points", "depart_ms", "destination", "etapes"), o.keys)
    }

    @Test fun `sans etapes la cle est absente, un nom vide prend Destination, moins de deux points rien ne part`() {
        val t = TraceGuidage(1, listOf(PointGeo(48.0, 2.0), PointGeo(48.1, 2.1)), 0, LieuTrace("  ", 48.1, 2.1), emptyList())
        val o = Json.parseToJsonElement(String(TraceGuidageWire.body(t)!!)) as JsonObject
        assertTrue("etapes" !in o)
        assertEquals("Destination", o["destination"]!!.jsonObject["nom"]!!.jsonPrimitive.content)
        assertNull(TraceGuidageWire.body(t.copy(points = listOf(PointGeo(48.0, 2.0)))))
    }

    @Test fun `le suivi envoie au debut, a chaque recalcul, une fois l'heure, et retire a la fin`() {
        val s = SuiviTrace()
        val a = Any(); val b = Any()
        assertTrue(s.tic(0, guide = true, publie = true, itineraire = a) is SuiviTrace.Suite.Envoyer)
        assertEquals(SuiviTrace.Suite.Rien, s.tic(1_000, true, true, a))
        assertTrue(s.tic(2_000, true, true, b) is SuiviTrace.Suite.Envoyer)
        assertEquals(SuiviTrace.Suite.Rien, s.tic(2_000 + SuiviTrace.RENVOI_MS - 1, true, true, b))
        assertTrue(s.tic(2_000 + SuiviTrace.RENVOI_MS, true, true, b) is SuiviTrace.Suite.Envoyer)
        assertEquals(SuiviTrace.Suite.Retirer, s.tic(9_999_999, guide = false, publie = true, itineraire = null))
        assertEquals(SuiviTrace.Suite.Rien, s.tic(10_000_000, false, true, null))
    }

    @Test fun `le numero monte, et quitter la voiture retire aussi`() {
        val s = SuiviTrace()
        val e1 = s.tic(0, true, true, Any()) as SuiviTrace.Suite.Envoyer
        val e2 = s.tic(1, true, true, Any()) as SuiviTrace.Suite.Envoyer
        assertTrue(e2.seq > e1.seq)
        assertEquals(SuiviTrace.Suite.Retirer, s.tic(2, guide = true, publie = false, itineraire = Any()))
        assertEquals(SuiviTrace.Suite.Rien, s.tic(3, true, false, Any()))
        assertTrue(s.tic(4, true, true, Any()) is SuiviTrace.Suite.Envoyer)
    }

    @Test fun `un envoi rate est retente apres une minute`() {
        val s = SuiviTrace()
        val a = Any()
        s.tic(0, true, true, a)
        s.echec(0)
        assertEquals(SuiviTrace.Suite.Rien, s.tic(SuiviTrace.REESSAI_MS - 1, true, true, a))
        assertTrue(s.tic(SuiviTrace.REESSAI_MS, true, true, a) is SuiviTrace.Suite.Envoyer)
    }
}
