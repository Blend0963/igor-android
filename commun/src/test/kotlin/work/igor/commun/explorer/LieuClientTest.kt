package work.igor.commun.explorer

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import java.time.LocalDateTime

/**
 * Le lieu touché (`POST /site/app/igor/lieu`) et Wikipédia en français (`GET /site/app/geo/place/wiki`) : le corps
 * tient à la lettre du contrat du site (une clé de trop, une valeur trop longue : 400), et un site plus ancien (404)
 * laisse l'ancien chemin et l'ancien lien.
 */
class LieuClientTest {
    private class PorteFactice(vararg reponses: Pair<Int, String>) : Porte {
        val appels = mutableListOf<String>()
        val corps = mutableListOf<String?>()
        private val file = ArrayDeque(reponses.toList())
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
            appels += "$method $path"; corps += body?.decodeToString()
            val (s, t) = file.removeFirst()
            return Answer(s, t)
        }
        fun objet(i: Int = 0): JsonObject = Json.parseToJsonElement(corps[i]!!).jsonObject
    }

    private class GeoFactice(val reponse: (Map<String, String>) -> String = { "{}" }, val refus: Int? = null) : Geo {
        override val base = "https://igor.example/site/app/geo/"
        val demandes = mutableListOf<Pair<String, Map<String, String>>>()
        override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement {
            demandes += chemin to parametres
            refus?.let { throw GeoException(it, "refus $it") }
            return Json.parseToJsonElement(reponse(parametres))
        }
        override suspend fun post(chemin: String, corps: JsonElement): JsonElement = JsonObject(emptyMap())
        override suspend fun appel(service: String, donnees: JsonObject): JsonObject = JsonObject(emptyMap())
        override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
        override fun entetes(methode: String, url: String): Map<String, String>? = null
    }

    private val zinc = Lieu("n42", PointGeo(48.8566, 2.357), "food", "restaurant", "Le Petit Zinc", 3,
        mapOf("opening_hours" to "Mo-Su 12:00-23:00", "cuisine" to "burger", "addr:street" to "rue Voltaire", "phone" to "+33 1 00 00 00 00"))
    private val ici = PointGeo(48.8566, 2.3522)
    private val cles = setOf("v", "id", "nom", "sous_classe", "lat", "lon", "distance_m", "mode", "tags", "fsq", "web")

    // --- les faits ---

    @Test fun `the facts of a place - what the site reads, no instruction written`() {
        val f = InviteIgor.faits(zinc, FicheLieu(note = 8.8, prix = "€€", ouvert = true, resume = "Un bistrot de quartier."), ici, ModeDeplacement.A_PIED)
        assertEquals("n42", f.id)
        assertEquals("Le Petit Zinc", f.nom)
        assertEquals("restaurant", f.sousClasse)
        assertEquals(350.0, f.distanceM!!.toDouble(), 5.0)
        assertEquals("pedestrian", f.mode)
        // Les seules étiquettes que le site lit : ni l'adresse ni le téléphone.
        assertEquals(mapOf("opening_hours" to "Mo-Su 12:00-23:00", "cuisine" to "burger"), f.tags)
        assertEquals(FaitsFsq(8.8, 2, true), f.fsq)
        assertEquals("Un bistrot de quartier.", f.web)
    }

    @Test fun `the facts are cut and cleaned to the contract`() {
        val tags = buildMap {
            put("opening_hours", "x".repeat(900)); put("Cuisine", "refusée"); put("brand", " "); put("fee", "yes"); put("wheelchair", "limited")
            put("capacity", "40"); put("description", "Une terrasse."); put("socket:type2", "2"); put("socket:TYPE", "1"); put("socket:" + "a".repeat(60), "1")
            put("website", "https://example.org"); put("name:fr", "Zinc")
            repeat(60) { put("socket:s$it", "1") }
        }
        val f = InviteIgor.faits(Lieu("mapbox/poi 12", PointGeo(48.856612, 2.357049), "", "Fast Food", "  " + "N".repeat(300), 3, tags),
            FicheLieu(note = 12.0, prix = "cher", resume = "w".repeat(5000)), null, null)
        // Un identifiant que le site refuserait : les coordonnées, à 5 décimales.
        assertEquals("48.85661,2.35705", f.id)
        assertEquals(120, f.nom.length)
        assertEquals("", f.sousClasse)
        assertNull(f.distanceM)
        assertEquals("", f.mode)
        assertTrue(f.tags.size <= 40)
        assertTrue(f.tags.keys.all { Regex("^[a-z0-9_:-]{1,40}$").matches(it) })
        assertTrue(f.tags.values.all { it.length <= 300 && it.isNotBlank() })
        assertEquals(300, f.tags["opening_hours"]!!.length)
        assertEquals("2", f.tags["socket:type2"])
        assertFalse("website" in f.tags || "name:fr" in f.tags || "Cuisine" in f.tags || "brand" in f.tags || "socket:TYPE" in f.tags)
        assertNull(f.fsq)
        assertEquals(1500, f.web!!.length)
        // Un lieu sans nom : son genre, sinon « Lieu ».
        assertEquals("Restaurant", InviteIgor.faits(zinc.copy(nom = ""), null, null, null).nom)
        assertEquals("Lieu", InviteIgor.faits(Lieu("pt", ici, "", "", "", 5), null, null, null).nom)
    }

    @Test fun `the price of Foursquare becomes a whole number from 1 to 4`() {
        assertEquals(1, InviteIgor.prix("€"))
        assertEquals(4, InviteIgor.prix("€€€€"))
        assertEquals(3, InviteIgor.prix(" $$$ "))
        assertEquals(2, InviteIgor.prix("2"))
        assertNull(InviteIgor.prix("€€€€€"))
        assertNull(InviteIgor.prix("0"))
        assertNull(InviteIgor.prix("cher"))
        assertNull(InviteIgor.prix(null))
        assertEquals(FaitsFsq(null, null, false), InviteIgor.faits(zinc, FicheLieu(ouvert = false), null, null).fsq)
    }

    // --- POST /site/app/igor/lieu ---

    @Test fun `the place goes to the site as facts, with no key the contract does not know`() = runTest {
        val p = PorteFactice(200 to """{"ok":true,"text":" Il ferme dans vingt minutes. "}""")
        val f = InviteIgor.faits(zinc, FicheLieu(note = 8.8, prix = "€€", ouvert = true, resume = "Un bistrot."), ici, ModeDeplacement.VOITURE)
        assertEquals("Il ferme dans vingt minutes.", ClientLieu(p, null).lieu(f))
        assertEquals(listOf("POST /site/app/igor/lieu"), p.appels)
        val o = p.objet()
        assertEquals(cles, o.keys)
        assertEquals(JsonPrimitive(1), o["v"])
        assertEquals(JsonPrimitive("n42"), o["id"])
        assertEquals(JsonPrimitive("Le Petit Zinc"), o["nom"])
        assertEquals(JsonPrimitive("restaurant"), o["sous_classe"])
        assertEquals(JsonPrimitive(48.8566), o["lat"])
        assertEquals(JsonPrimitive("car"), o["mode"])
        assertEquals(JsonPrimitive("burger"), o["tags"]!!.jsonObject["cuisine"])
        assertEquals(setOf("note", "prix", "ouvert"), o["fsq"]!!.jsonObject.keys)
        assertEquals("2", o["fsq"]!!.jsonObject["prix"].toString())
        assertEquals(JsonPrimitive(true), o["fsq"]!!.jsonObject["ouvert"])
        assertEquals(JsonPrimitive("Un bistrot."), o["web"])
        // Aucune consigne : ni question, ni contexte.
        assertFalse(p.corps[0]!!.contains("phrases") || p.corps[0]!!.contains("contexte"))
    }

    @Test fun `what is not known is left out of the body`() = runTest {
        val p = PorteFactice(200 to """{"ok":true,"text":""}""")
        assertEquals("", ClientLieu(p, null).lieu(InviteIgor.faits(Lieu("pt", ici, "", "", "Ce point", 5), null, null, null)))
        assertEquals(setOf("v", "id", "nom", "lat", "lon"), p.objet().keys)
        // Des faits faits à la main, hors contrat : le client ne les envoie pas tels quels.
        val q = PorteFactice(200 to """{"ok":true,"text":""}""")
        ClientLieu(q, null).lieu(FaitsLieu("a b", "x".repeat(500), "Fast Food", 95.0, 200.0, -4, "avion", mapOf("Bad Key" to "v", "fee" to "y".repeat(900)),
            FaitsFsq(99.0, 7, null), "w".repeat(3000)))
        val o = q.objet()
        assertEquals(setOf("v", "id", "nom", "lat", "lon", "tags", "web"), o.keys)
        assertEquals(JsonPrimitive("90.00000,180.00000"), o["id"])
        assertEquals(120, (o["nom"] as JsonPrimitive).content.length)
        assertEquals(setOf("fee"), o["tags"]!!.jsonObject.keys)
        assertEquals(300, (o["tags"]!!.jsonObject["fee"] as JsonPrimitive).content.length)
        assertEquals(1500, (o["web"] as JsonPrimitive).content.length)
    }

    @Test fun `an empty text is nothing to say, an older site is null, a refusal is said`() = runTest {
        val f = InviteIgor.faits(zinc, null, null, null)
        assertEquals("", ClientLieu(PorteFactice(200 to """{"ok":true,"text":"  "}"""), null).lieu(f))
        assertNull(ClientLieu(PorteFactice(404 to """{"error":"not_found"}"""), null).lieu(f))
        fun refus(statut: Int, corps: String = "{}") = runCatching { kotlinx.coroutines.runBlocking { ClientLieu(PorteFactice(statut to corps), null).lieu(f) } }.exceptionOrNull() as SiteException
        assertEquals(429, refus(429, """{"ok":false,"error":"too soon"}""").status)
        assertEquals("Trop de questions : attendez une minute.", refus(429).message)
        assertEquals(400, refus(400).status)
        assertEquals(403, refus(403).status)
        assertEquals(502, refus(502).status)
        assertEquals(503, refus(503).status)
        assertEquals(413, refus(413).status)
        // 200 sans « ok » ou illisible : un refus aussi, jamais une phrase.
        assertTrue(refus(200, """{"ok":false,"error":"x"}""").message!!.isNotBlank())
        assertTrue(refus(200, "<html>").message!!.isNotBlank())
        // La phrase reste bornée à ce que la bulle garde.
        assertEquals(280, ClientLieu(PorteFactice(200 to """{"ok":true,"text":"${"m".repeat(900)}"}"""), null).lieu(f)!!.length)
    }

    // --- GET /site/app/geo/place/wiki ---

    private val pageFr = """{"ok":true,"lang":"fr","title":"Tour Eiffel","url":"https://fr.wikipedia.org/wiki/Tour_Eiffel","extract":"La tour Eiffel est une tour de fer.","repli":false}"""

    @Test fun `Wikipedia is asked to igor-geo with the tag as it is, the item, the name and the town`() = runTest {
        val g = GeoFactice({ pageFr })
        val p = ClientLieu(PorteFactice(), g).wiki("en:Eiffel Tower", "Q243", "Tour Eiffel", "Paris")
        assertEquals(PageWiki("fr", "Tour Eiffel", "https://fr.wikipedia.org/wiki/Tour_Eiffel", "La tour Eiffel est une tour de fer.", false), p)
        assertEquals("place/wiki", g.demandes.single().first)
        assertEquals(mapOf("wikipedia" to "en:Eiffel Tower", "wikidata" to "Q243", "name" to "Tour Eiffel", "city" to "Paris"), g.demandes.single().second)
    }

    @Test fun `what the route would refuse is not sent`() = runTest {
        val g = GeoFactice({ pageFr })
        val c = ClientLieu(PorteFactice(), g)
        c.wiki("fr:" + "x".repeat(400), "Q0", " " + "n".repeat(300), "v".repeat(200))
        assertEquals(setOf("name", "city"), g.demandes[0].second.keys)
        assertEquals(120, g.demandes[0].second["name"]!!.length)
        assertEquals(80, g.demandes[0].second["city"]!!.length)
        // Une ville seule ne suffit pas : rien n'est demandé.
        assertNull(c.wiki(null, "pas un Q", "  ", "Paris"))
        assertEquals(1, g.demandes.size)
        // Sans carte (pas appairé) : rien non plus.
        assertNull(ClientLieu(PorteFactice(), null).wiki("fr:Tour Eiffel", null, null, null))
    }

    @Test fun `nothing found, out of reach, an older igor-geo - no page, the old link stays`() = runTest {
        assertNull(ClientLieu(PorteFactice(), GeoFactice({ """{"ok":false,"error":"rien"}""" })).wiki("fr:X", null, null, null))
        assertNull(ClientLieu(PorteFactice(), GeoFactice({ """{"ok":false,"error":"injoignable"}""" })).wiki("fr:X", null, null, null))
        assertNull(ClientLieu(PorteFactice(), GeoFactice(refus = 404)).wiki("fr:X", null, null, null))
        assertNull(ClientLieu(PorteFactice(), GeoFactice(refus = 400)).wiki("fr:X", null, null, null))
        assertNull(ClientLieu(PorteFactice(), GeoFactice({ "[]" })).wiki("fr:X", null, null, null))
        // Une adresse qui n'est pas un article de Wikipédia en https n'est jamais ouverte.
        for (u in listOf("http://fr.wikipedia.org/wiki/X", "https://fr.wikipedia.org.example/wiki/X", "https://example.org/wiki/X", "javascript:alert(1)", "https://fr.wikipedia.org/w/index.php?x", ""))
            assertNull(u, ClientLieu(PorteFactice(), GeoFactice({ """{"ok":true,"lang":"fr","title":"X","url":"$u","extract":"","repli":false}""" })).wiki("fr:X", null, null, null))
    }

    // --- le lien de la fiche ---

    @Test fun `the link says the language when the article is not in French`() {
        val fr = PageWiki("fr", "Tour Eiffel", "https://fr.wikipedia.org/wiki/Tour_Eiffel", "", false)
        assertEquals("Wikipédia", Fiches.libelleWiki(null))
        assertEquals("Wikipédia", Fiches.libelleWiki(fr))
        assertEquals("Wikipédia (en anglais)", Fiches.libelleWiki(fr.copy(lang = "en", repli = true)))
        assertEquals("Wikipédia (pas en français)", Fiches.libelleWiki(fr.copy(lang = "de", repli = true)))
        // « repli » faux : le site dit que c'est du français, quoi que dise « lang ».
        assertEquals("Wikipédia", Fiches.libelleWiki(fr.copy(lang = "en", repli = false)))
    }

    @Test fun `the sheet opens the page received, and the old link while it is searched or when nothing came`() {
        val tour = zinc.copy(nom = "Tour Eiffel", infos = mapOf("wikipedia" to "en:Eiffel Tower", "addr:city" to "Paris"))
        val soir = LocalDateTime.of(2026, 12, 3, 20, 0)
        val sans = Fiches.vue(tour, null, null, soir).liens.first()
        assertEquals(LienFiche("Wikipédia", "wikipedia", "https://en.m.wikipedia.org/wiki/Eiffel_Tower"), sans)
        val page = PageWiki("fr", "Tour Eiffel", "https://fr.wikipedia.org/wiki/Tour_Eiffel", "La tour.", false)
        assertEquals(LienFiche("Wikipédia", "wikipedia", page.url), Fiches.vue(tour, null, null, soir, page).liens.first())
        val repli = page.copy(lang = "en", url = "https://en.wikipedia.org/wiki/Eiffel_Tower", repli = true)
        assertEquals(LienFiche("Wikipédia (en anglais)", "wikipedia", repli.url), Fiches.vue(tour, null, null, soir, repli).liens.first())
        assertEquals(listOf("wikipedia", "taxi", "bus-multiple"), Fiches.vue(tour, null, null, soir, repli).liens.map { it.picto })
    }

    @Test fun `what is asked for a place - its tags, its name and its town`() {
        val tour = zinc.copy(nom = "Tour Eiffel", infos = mapOf("wikipedia" to "en:Eiffel Tower", "wikidata" to "Q243", "addr:city" to "Paris"))
        assertEquals(DemandeWiki("en:Eiffel Tower", "Q243", "Tour Eiffel", "Paris"), Fiches.demandeWiki(tour))
        assertEquals(DemandeWiki(null, null, "Le Petit Zinc", null), Fiches.demandeWiki(zinc))
        // Un lieu sans nom ni étiquette : rien à demander.
        assertNull(Fiches.demandeWiki(Lieu("pt", ici, "", "", "", 5)))
    }
}
