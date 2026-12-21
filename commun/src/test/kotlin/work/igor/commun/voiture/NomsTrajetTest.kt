package work.igor.commun.voiture

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.explorer.PointGeo

/** Les noms du départ et de l'arrivée d'un trajet sans destination (igor-geo `car_limit` : ville et rue). */
class NomsTrajetTest {
    private fun o(s: String): JsonObject = Json.parseToJsonElement(s).jsonObject

    @Test fun `the town and street are read strictly`() {
        assertEquals(LieuNomme("Lyon", "Rue Garibaldi"), NomsTrajet.lis(o("""{"enabled":true,"ok":true,"town":" Lyon ","street":"Rue Garibaldi"}""")))
        assertNull(NomsTrajet.lis(o("""{"enabled":false}""")))
        assertNull(NomsTrajet.lis(o("""{"enabled":true,"ok":false}""")))
        assertNull(NomsTrajet.lis(o("""{"enabled":true,"ok":true,"town":"","street":""}""")))
        assertEquals(LieuNomme(null, "A7"), NomsTrajet.lis(o("""{"ok":true,"town":"\u0007","street":"A7"}""")))
    }

    @Test fun `two towns give the towns, the same town gives the streets`() {
        assertEquals("Lyon" to "Valence", NomsTrajet.noms(LieuNomme("Lyon", "Rue A"), LieuNomme("Valence", "Rue B")))
        assertEquals("Rue A" to "Rue B", NomsTrajet.noms(LieuNomme("Lyon", "Rue A"), LieuNomme("lyon", "Rue B")))
        assertEquals("Lyon" to "Rue B", NomsTrajet.noms(LieuNomme("Lyon", null), LieuNomme("Lyon", "Rue B")))
        assertEquals("Lyon" to null, NomsTrajet.noms(LieuNomme("Lyon", "Rue A"), null))
    }

    @Test fun `home is called Maison`() {
        assertEquals("Maison" to "Valence", NomsTrajet.noms(LieuNomme("Lyon", "Rue A"), LieuNomme("Valence", null), departMaison = true))
        assertEquals(null to "Maison", NomsTrajet.noms(null, null, arriveeMaison = true))
    }

    @Test fun `only missing names are filled, the guided destination stays`() {
        val p = PartTelephone("00000000-0000-4000-8000-000000000001", 0, 600_000, 12_000.0, listOf(PointGeo(45.0, 4.0), PointGeo(45.1, 4.1)), arrivee = "Gare Part-Dieu")
        val q = NomsTrajet.complete(p, "Maison", "Lyon")
        assertEquals("Maison", q.depart)
        assertEquals("Gare Part-Dieu", q.arrivee)
    }

    @Test fun `the summary line says where from and where to`() {
        val p = PartTelephone("00000000-0000-4000-8000-000000000001", 0, 1_500_000, 12_400.0, listOf(PointGeo(45.0, 4.0), PointGeo(45.1, 4.1)), depart = "Maison", arrivee = "Lyon")
        assertEquals("Maison → Lyon · 12 km · 25 min", ResumeTrajet.ligne(p))
    }
}
