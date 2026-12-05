package work.igor.commun.reseau

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** La carte du monde des connexions (nives.dns_map), comme la carte du mur. Valeurs inventées. */
class MondeTest {
    private val fond = Fond.of("""{"w":360,"h":150,"land":"M0 0L10 0 10 10Z","c":{"FR":[182.35,41.15],"US":[80.0,50.0],"DE":[190.0,38.0],"ES":[176.0,49.0]},"src":"Natural Earth"}""")!!

    private val brut = """{"status":"ok","minutes":15,"home":"FR","total":40,"located":30,"blocked":3,
        "blocked_by":{"192.0.2.5":2,"tv":1},
        "countries":[
          {"cc":"FR","count":20,"devices":{"192.0.2.5":12,"tv":8},"domains":["exemple.fr"],"orgs":["Orange"]},
          {"cc":"US","count":8,"devices":{"tv":8},"domains":["exemple.com","exemple.net"],"orgs":["Amazon.com","Google"]},
          {"cc":"ZZ","count":2,"devices":{},"domains":[],"orgs":[]},
          {"count":1},
          "rien"
        ],"attribution":"x"}"""

    private fun carte(s: String = brut) = CarteDns.of(Json.parseToJsonElement(s))

    @Test fun `la reponse se lit avec tolerance`() {
        val c = carte()!!
        assertEquals("ok", c.statut)
        assertEquals(3, c.pays.size)
        assertEquals(mapOf("192.0.2.5" to 12, "tv" to 8), c.pays[0].appareils)
        assertEquals(listOf("Amazon.com", "Google"), c.pays[1].operateurs)
        assertEquals(mapOf("192.0.2.5" to 2, "tv" to 1), c.bloqueesPar)
        assertEquals("FR", c.maison)
        assertNull(CarteDns.of(null))
    }

    @Test fun `le fond du monde se lit , un fond illisible n'est rien`() {
        assertEquals(Pt(182.35f, 41.15f), fond.centres["FR"])
        assertEquals("M0 0L10 0 10 10Z", fond.terres)
        assertNull(Fond.of("pas du json"))
        assertNull(Fond.of("""{"w":360}"""))
    }

    @Test fun `le fond embarque dans l'application est celui de Natural Earth, domaine public`() {
        val f = File("../telephone/src/main/res/raw/igor_world.json")
        val w = Fond.of(f.readText())!!
        assertEquals("Natural Earth", w.source)
        assertTrue(w.centres.size > 200)
        assertTrue(w.terres.length > 50_000)
    }

    @Test fun `les pays en francais`() {
        assertEquals("France", nomPays("FR"))
        assertEquals("États-Unis", nomPays("US"))
        assertEquals("Allemagne", nomPays("de"))
        assertEquals("", nomPays(""))
    }

    @Test fun `ce que la carte dit , les pays connus du fond, le resume, la part situee`() {
        val v = vueMonde(carte(), fond, emptyMap(), "")
        assertEquals(listOf("FR", "US"), v.lignes.map { it.cc })
        assertEquals("France · Orange", v.lignes[0].nom)
        assertEquals(1f, v.lignes[0].part)
        assertEquals(0.4f, v.lignes[1].part)
        assertEquals("2 pays · 30 réponses · 3 bloquées", v.resume)
        assertEquals("75 % des requêtes situées", v.note)
        assertNull(v.vide)
    }

    @Test fun `en attendant, pendant le telechargement, une panne, rien de situe`() {
        assertEquals("Lecture…", vueMonde(null, fond, emptyMap(), "").vide)
        assertEquals("Téléchargement des bases d'adresses (une fois par mois)…", vueMonde(carte("""{"status":"downloading","countries":[]}"""), fond, emptyMap(), "").vide)
        assertEquals("Indisponible : maxminddb: absent", vueMonde(carte("""{"status":"error","error":"maxminddb: absent","countries":[]}"""), fond, emptyMap(), "").vide)
        assertEquals("Indisponible : unavailable", vueMonde(carte("""{"status":"unavailable","countries":[]}"""), fond, emptyMap(), "").vide)
        assertEquals("Aucune réponse située sur la période.", vueMonde(carte("""{"status":"ok","countries":[]}"""), fond, emptyMap(), "").vide)
        assertEquals("", vueMonde(carte("""{"status":"downloading","countries":[]}"""), fond, emptyMap(), "").resume)
        // Sans fond (pas encore lu) : aucun pays placé.
        assertEquals(emptyList<LignePays>(), vueMonde(carte(), null, emptyMap(), "").lignes)
    }

    @Test fun `les arcs partent de la maison, plus epais pour les pays qui repondent le plus`() {
        val v = vueMonde(carte(), fond, emptyMap(), "")
        assertEquals(Pt(182.35f, 41.15f), v.maison)
        // La France est chez soi : un point, pas d'arc.
        assertNull(v.arcs.first { it.cc == "FR" }.controle)
        val us = v.arcs.first { it.cc == "US" }
        assertNotNull(us.controle)
        assertTrue(us.controle!!.y < minOf(us.de.y, us.vers.y))
        assertEquals(1f + 3.2f, v.arcs.first { it.cc == "FR" }.epaisseur, 0.001f)
        // Sans pays de la maison connu : Paris.
        assertEquals(Pt(182.35f, 41.15f), vueMonde(carte(brut.replace("\"home\":\"FR\"", "\"home\":\"\"")), fond, emptyMap(), "").maison)
        assertEquals(Pt(190f, 38f), vueMonde(carte(brut.replace("\"home\":\"FR\"", "\"home\":\"DE\"")), fond, emptyMap(), "").maison)
    }

    @Test fun `le detail du pays choisi, sinon du premier, avec les noms donnes , sans choix, les bloquees`() {
        val noms = mapOf("192.0.2.5" to "pc")
        val premier = vueMonde(carte(), fond, noms, "")
        assertEquals("France · 20 réponses", premier.detail!!.titre)
        assertEquals(listOf("pc · 12", "tv · 8"), premier.detail.parties.first { it.first == "appareils" }.second)
        assertEquals(listOf("pc · 2", "tv · 1"), premier.detail.parties.first { it.first == "bloquées par appareil" }.second)
        val us = vueMonde(carte(), fond, noms, "US")
        assertEquals("États-Unis · 8 réponses", us.detail!!.titre)
        assertEquals(listOf("exemple.com", "exemple.net"), us.detail.parties.first { it.first == "domaines" }.second)
        assertNull(us.detail.parties.firstOrNull { it.first == "bloquées par appareil" })
    }

    @Test fun `la fenetre , zoom borne, deplacement borne, l'Europe et le monde`() {
        val monde = Fenetre.MONDE
        assertEquals(Fenetre(0f, 0f, 360f, 150f), monde)
        val z = monde.zoom(1 / 1.5f)
        assertEquals(240f, z.w, 0.01f)
        assertEquals(60f, z.x, 0.01f)
        assertEquals(12f, monde.zoom(0.001f).w, 0.01f)
        assertEquals(360f, z.zoom(100f).w, 0.01f)
        val loin = Fenetre(0f, 0f, 58f, 42f).deplace(10_000f, 10_000f)
        assertEquals(360f - 58f * 0.7f, loin.x, 0.01f)
        assertEquals(150f - 42f * 0.7f, loin.y, 0.01f)
        assertEquals(Fenetre(166f, 16f, 58f, 42f), Fenetre.EUROPE)
    }
}
