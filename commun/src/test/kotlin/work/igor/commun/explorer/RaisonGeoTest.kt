package work.igor.commun.explorer

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.JcaSigner
import work.igor.commun.SiteAddress
import work.igor.commun.SiteClient
import work.igor.commun.Transport
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** Pourquoi la carte ne répond pas : chaque cas dit sa vraie raison (RaisonGeo), jusque par la porte (GeoSite). */
class RaisonGeoTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun geo(t: Transport) =
        SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1_000L }).geo()
    private fun repond(status: Int, corps: String) = object : Transport {
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?) = Answer(status, corps)
    }
    private fun leve(x: Exception) = object : Transport {
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer = throw x
    }
    private fun refusDe(t: Transport): GeoException =
        try { runBlocking { geo(t).appel("car_nearby") }; throw AssertionError("pas de refus") } catch (e: GeoException) { e }
    private fun j(s: String) = Json.parseToJsonElement(s).jsonObject

    private val pageNginx = "<html>\r\n<head><title>404 Not Found</title></head>\r\n<body>\r\n<center><h1>404 Not Found</h1></center>\r\n<hr><center>nginx</center>\r\n</body>\r\n</html>"

    @Test fun `404 from the proxy (its page, or nothing) - the step of maj-tout to run`() {
        for (corps in listOf(pageNginx, "")) {
            val e = refusDe(repond(404, corps))
            assertEquals(404, e.status)
            assertEquals("Le proxy refuse cette adresse : lancez l'étape 3 de maj-tout.sh (maj-nginx-geo.sh sur le proxy).", e.message)
        }
    }

    @Test fun `404 from the site or igor-geo is not blamed on the proxy`() {
        assertEquals(RaisonGeo.ADRESSE_INCONNUE, refusDe(repond(404, """{"error":"not found"}""")).message)
        assertEquals(RaisonGeo.ADRESSE_INCONNUE, refusDe(repond(404, "404: Not Found")).message)
        assertEquals(RaisonGeo.SITE_ANCIEN, refusDe(repond(404, "<!DOCTYPE html><pre>Cannot POST /site/app/geo/call/car_nearby</pre>")).message)
    }

    @Test fun `401 - pairing, 403 - role`() {
        assertEquals(RaisonGeo.APPAIRAGE, refusDe(repond(401, """{"error":"refused"}""")).message)
        assertTrue(RaisonGeo.APPAIRAGE.contains("appairage"))
        for (corps in listOf("""{"error":"accès à la carte refusé pour ce rôle"}""", """{"error":"no role"}""", "403: Forbidden")) {
            val e = refusDe(repond(403, corps))
            assertEquals(403, e.status); assertEquals(RaisonGeo.ROLE, e.message)
        }
        assertTrue(RaisonGeo.ROLE.contains("rôle"))
    }

    @Test fun `502, 503, 504 - igor-geo does not answer (or the site behind the proxy)`() {
        assertEquals(RaisonGeo.GEO_MUET, refusDe(repond(502, """{"error":"igor-geo ne répond pas"}""")).message)
        assertEquals(RaisonGeo.GEO_MUET, refusDe(repond(504, "")).message)
        assertEquals(RaisonGeo.GEO_ABSENT, refusDe(repond(503, """{"error":"carte indisponible"}""")).message)
        for (m in listOf(RaisonGeo.GEO_MUET, RaisonGeo.GEO_ABSENT)) assertTrue(m, m.contains("igor-geo ne répond pas"))
        // La page du proxy : c'est le site qui est tombé, pas igor-geo.
        assertEquals(RaisonGeo.SITE_MUET, refusDe(repond(502, "<html><center>nginx</center></html>")).message)
        assertEquals(RaisonGeo.SITE_MUET, refusDe(repond(503, "<html><center>nginx</center></html>")).message)
    }

    @Test fun `other refusals keep igor-geo's own word`() {
        assertEquals("La carte a refusé : requête refusée : rayon", refusDe(repond(400, """{"error":"requête refusée : rayon"}""")).message)
        assertEquals(RaisonGeo.TROP, refusDe(repond(429, "{}")).message)
        assertEquals("La carte a répondu 500.", refusDe(repond(500, "oups")).message)
    }

    @Test fun `no network is said only for a real connection error`() {
        for (x in listOf(java.net.UnknownHostException("igor.example"), java.net.ConnectException("refused"), java.net.NoRouteToHostException())) {
            val e = refusDe(leve(x))
            assertEquals(RaisonGeo.CONNEXION, e.status); assertEquals(RaisonGeo.SANS_RESEAU, e.message)
            assertTrue(RaisonGeo.connexion(e))
        }
        assertEquals(RaisonGeo.HORS_DELAI, refusDe(leve(java.net.SocketTimeoutException("timeout"))).message)
        assertEquals(RaisonGeo.CERTIFICAT, refusDe(leve(javax.net.ssl.SSLHandshakeException("cert"))).message)
        // Une réponse trop grosse, coupée… : le réseau marche ; on ne parle pas de connexion.
        val coupee = refusDe(leve(java.io.IOException("réponse trop grande"))).message!!
        assertFalse(coupee, coupee.contains("connexion", ignoreCase = true) || coupee.contains("internet"))
        // Un refus (404, 401…) n'est jamais une erreur de connexion.
        assertFalse(RaisonGeo.connexion(refusDe(repond(404, pageNginx))))
        assertFalse(RaisonGeo.SANS_RESEAU == refusDe(repond(401, "{}")).message)
    }

    @Test fun `a cancelled request stays cancelled`() {
        try { runBlocking { geo(leve(CancellationException("fini"))).get("health") }; fail() } catch (e: CancellationException) { /* attendu */ }
    }

    @Test fun `a device that is not paired says so`() {
        val sans = SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(keys.private, keys.public), repond(200, "{}"), null, clock = { 1L }).geo()
        try { runBlocking { sans.get("health") }; fail() } catch (e: GeoException) { assertEquals("Ce téléphone n'est pas appairé.", e.message) }
    }

    @Test fun `enabled false - the missing key is named, to type in Igor's settings`() {
        assertEquals("Clé TomTom, HERE ou Mapbox absente dans igor-geo : à saisir dans Réglages d'Igor.", RaisonGeo.reponse("route", j("""{"enabled": false}""")))
        assertEquals("Clé TomTom absente dans igor-geo : à saisir dans Réglages d'Igor.", RaisonGeo.reponse("car_limit", j("""{"enabled": false}""")))
        assertEquals("Clé HERE absente dans igor-geo : à saisir dans Réglages d'Igor.", RaisonGeo.reponse("here_parking", j("""{"enabled": false}""")))
        // La réponse le dit (une note) : on reprend la clé qu'elle nomme.
        assertEquals("Clé HERE absente dans igor-geo : à saisir dans Réglages d'Igor.",
            RaisonGeo.reponse("autre", j("""{"enabled": false, "note": "aucune clé HERE dans les options d'Igor"}""")))
        assertEquals("Une clé manque dans igor-geo pour ce service : à saisir dans Réglages d'Igor.", RaisonGeo.reponse("autre", j("""{"enabled": false}""")))
        // « pas de clé TomTom » (car_pois) : le même conseil.
        assertEquals("Clé TomTom absente dans igor-geo : à saisir dans Réglages d'Igor.", RaisonGeo.reponse("car_pois", j("""{"ok": false, "error": "pas de clé TomTom"}""")))
    }

    @Test fun `igor-geo's own word comes first, a good answer has nothing to say`() {
        assertEquals("flux des prix injoignable (…timeout)", RaisonGeo.reponse("car_fuel", j("""{"ok": false, "error": "flux des prix injoignable (…timeout)"}""")))
        assertEquals("clé TomTom refusée", RaisonGeo.reponse("traffic", j("""{"enabled": true, "incidents": [], "error": "clé TomTom refusée"}""")))
        assertNull(RaisonGeo.reponse("traffic", j("""{"enabled": true, "incidents": []}""")))
        assertNull(RaisonGeo.reponse("car_nearby", j("""{"ok": true, "places": []}""")))
    }

    // --- le diagnostic de la carte ---
    private class GeoDiag(val reponses: Map<String, Any>) : Geo {
        override val base = "https://exemple.invalid/site/app/geo/"
        val demandes = mutableListOf<String>()
        private fun rends(cle: String): JsonElement {
            demandes += cle
            return when (val r = reponses[cle] ?: throw GeoException(404, RaisonGeo.PROXY)) {
                is Exception -> throw r
                else -> Json.parseToJsonElement(r as String)
            }
        }
        override suspend fun get(chemin: String, parametres: Map<String, String>) = rends(chemin)
        override suspend fun post(chemin: String, corps: JsonElement) = rends(chemin)
        override suspend fun appel(service: String, donnees: JsonObject) = rends("call/$service").jsonObject
        override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
        override fun entetes(methode: String, url: String): Map<String, String>? = null
    }

    private val toutVaBien = mapOf(
        "health" to """{"ok":true}""", "mapbox" to """{"ok":true,"token":"pk.JETON-A-NE-JAMAIS-MONTRER","style":"mapbox://styles/x"}""",
        "call/car_map_status" to """{"ok":true}""", "call/traffic" to """{"enabled":true,"incidents":[]}""",
        "call/car_fuel" to """{"ok":true,"stations":[]}""", "places/status" to """{"ok":true,"count":3}""", "trips" to """{"trips":[]}""",
    )

    @Test fun `the diagnosis lists each address, OK everywhere, and never shows the token`() = runBlocking {
        val g = GeoDiag(toutVaBien)
        val vues = mutableListOf<Int>()
        val l = DiagnosticCarte.fais(g, PointGeo(48.8, 2.3)) { vues += it.size }
        assertEquals(listOf("health", "mapbox", "call/car_map_status", "call/traffic", "call/car_fuel", "places/status", "trips"), g.demandes)
        assertEquals(7, l.size); assertTrue(l.all { it.ok && it.detail == "OK" })
        assertEquals("Porte de la carte (health) : OK", l[0].texte)
        assertEquals((1..7).toList(), vues)
        val texte = DiagnosticCarte.texte(l)
        assertFalse(texte.contains("pk.")); assertFalse(texte.contains("JETON")); assertFalse(texte.contains("exemple.invalid"))
    }

    @Test fun `the diagnosis gives the reason of each failure, with the HTTP status`() = runBlocking {
        val g = GeoDiag(toutVaBien + mapOf(
            "mapbox" to """{"ok":false,"token":"","style":"x"}""",
            "call/traffic" to """{"enabled":false,"incidents":[]}""",
            "call/car_fuel" to GeoException(502, RaisonGeo.GEO_MUET),
            "trips" to GeoException(403, RaisonGeo.ROLE),
        ) - "call/car_map_status")
        val l = DiagnosticCarte.fais(g, PointGeo(48.8, 2.3)).associate { it.nom to it }
        assertTrue(l["Porte de la carte (health)"]!!.ok)
        assertEquals("Jeton public Mapbox absent dans igor-geo : à saisir dans Réglages d'Igor.", l["Mapbox (mapbox)"]!!.detail)
        assertEquals("404 · " + RaisonGeo.PROXY, l["Services (call/car_map_status)"]!!.detail)
        assertEquals("Clé TomTom ou HERE absente dans igor-geo : à saisir dans Réglages d'Igor.", l["Trafic (call/traffic)"]!!.detail)
        assertEquals("502 · " + RaisonGeo.GEO_MUET, l["Prix des carburants (call/car_fuel)"]!!.detail)
        assertEquals("403 · " + RaisonGeo.ROLE, l["Trajets (trips)"]!!.detail)
        assertFalse(l["Trajets (trips)"]!!.ok)
    }

    @Test fun `without a position, the diagnosis says what it did not try, and a dead network once per line`() = runBlocking {
        val g = GeoDiag(toutVaBien.mapValues { GeoException(RaisonGeo.CONNEXION, RaisonGeo.SANS_RESEAU) })
        val l = DiagnosticCarte.fais(g, null)
        assertEquals(7, l.size)
        assertEquals(DiagnosticCarte.SANS_POSITION, l[3].detail); assertEquals(DiagnosticCarte.SANS_POSITION, l[4].detail)
        assertEquals(RaisonGeo.SANS_RESEAU, l[0].detail)
        assertFalse(g.demandes.any { it == "call/traffic" || it == "call/car_fuel" })
    }
}
