// Igor Connect (AGPL-3.0, voir LICENSE) : les essais du deuxième morceau (faux OAuth, météo, trouver le téléphone,
// musique) avec la fausse montre. Toutes les valeurs (lieu, météo, titres) sont inventées.
package work.igor.connect.montre

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import nodomain.freeyourgadget.gadgetbridge.devices.garmin.GarminCapability
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.WeatherReport
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.WeatherStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.CommandeMusique
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.JourMeteo
import work.igor.connect.contrat.Meteo
import work.igor.connect.contrat.Musique
import work.igor.connect.contrat.SorteDemande
import work.igor.connect.contrat.Temps
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

class MontreM2Test {

    private val maintenant = 1_796_500_000_000L

    private val meteo = Meteo(
        lieu = "Lieu-Essai",
        t = maintenant,
        maintenant = Temps(maintenant, 15.4, 61, ventKmh = 18.0, ventDir = 270, humidite = 80, pluieProba = 70, ressentie = 13.2),
        heures = (1..24).map { Temps(maintenant + it * 3_600_000L, 10.0 + it, if (it % 2 == 0) 0 else 3, 10.0, 90, 50, 10) },
        jours = listOf(
            JourMeteo("2026-12-05", 8.0, 16.0, 61, 70),
            JourMeteo("2026-12-06", 5.0, 12.0, 3, 20),
            JourMeteo("2026-12-07", 4.0, 11.0, 71, 60),
            JourMeteo("2026-12-08", 3.0, 10.0, 95, 90),
            JourMeteo("2026-12-09", 2.0, 9.0, 45, 0),
            JourMeteo("2026-12-10", 1.0, 8.0, 0, 0),
        ),
    )

    private class Banc(val montre: FausseMontre, val session: Session) {
        val demandes = mutableListOf<Demande>()
        val meteoDemandee = mutableListOf<Boolean>()
    }

    private suspend fun TestScope.banc(meteoFit: Boolean = false): Banc {
        val montre = FausseMontre(capacitesEnPlus = if (meteoFit) setOf(GarminCapability.WEATHER_CONDITIONS) else emptySet())
        val s = Session(montre, { maintenant }, SessionTest.RangementMemoire(), backgroundScope)
        val b = Banc(montre, s)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { s.demandes.collect { b.demandes += it } }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { s.meteoDemandee.collect { b.meteoDemandee += it } }
        assertTrue(s.ouvrir() is Ouverture.Ok)
        runCurrent()
        return b
    }

    private fun Banc.reponseBrute(): GdiHttp.RawResourceResponse =
        montre.reponsesProtobuf.last { it.hasConnectIqHttpService() }.connectIqHttpService.rawResourceResponse

    private fun GdiHttp.RawResourceResponse.json(): JsonElement {
        val gzip = headersList.any { it.key.equals("Content-Encoding", true) && it.value == "gzip" }
        val octets = resourceData.toByteArray()
        val texte = if (gzip) GZIPInputStream(ByteArrayInputStream(octets)).readBytes() else octets
        return Json.parseToJsonElement(String(texte, Charsets.UTF_8))
    }

    private val JsonElement.o: JsonObject get() = jsonObject

    // ---------- Faux OAuth ----------

    @Test
    fun `les quatre adresses de jeton recoivent un jeton invente`() = runTest {
        val b = banc()
        val chemins = listOf(
            "https://connectapi.garmin.com/oauth/connect_exchange/token",
            "https://services.garmin.com/oauthTokenExchangeService/connectToIT",
            "https://connectapi.garmin.com/api/oauth/token",
            "https://connectapi.garmin.com/oauth/refresh_token/token",
        )
        for ((i, adresse) in chemins.withIndex()) {
            b.montre.demanderRessourceBrute(adresse, GdiHttp.RawResourceRequest.HTTPMethod.POST, demande = 50 + i)
            runCurrent()
            val r = b.reponseBrute()
            assertEquals(adresse, GdiHttp.RawResourceResponse.ResponseStatus.OK, r.status)
            assertEquals(200, r.httpStatusCode)
            val j = r.json().o
            val jeton = (j["accessToken"] ?: j["access_token"])!!.jsonPrimitive.content
            assertTrue(jeton.length >= 32)
            assertEquals(7_776_000, (j["expiresIn"] ?: j["expires_in"])!!.jsonPrimitive.int)
        }
        assertEquals(4, b.montre.reponsesProtobuf.count { it.hasConnectIqHttpService() })
    }

    @Test
    fun `deux jetons de suite sont differents`() = runTest {
        val b = banc()
        val adresse = "https://services.garmin.com/oauthTokenExchangeService/connectToIT"
        b.montre.demanderRessourceBrute(adresse, GdiHttp.RawResourceRequest.HTTPMethod.POST, demande = 60)
        runCurrent()
        val premier = b.reponseBrute().json().o["accessToken"]!!.jsonPrimitive.content
        b.montre.demanderRessourceBrute(adresse, GdiHttp.RawResourceRequest.HTTPMethod.POST, demande = 61)
        runCurrent()
        val second = b.reponseBrute().json().o["accessToken"]!!.jsonPrimitive.content
        assertNotEquals(premier, second)
    }

    @Test
    fun `le renouvellement garde le jeton de renouvellement de la montre`() = runTest {
        val b = banc()
        b.montre.demanderRessourceBrute(
            "https://connectapi.garmin.com/oauth/refresh_token/token",
            GdiHttp.RawResourceRequest.HTTPMethod.POST,
            corps = "grant_type=refresh_token&refresh_token=jeton-essai&client_id=client-essai",
        )
        runCurrent()
        assertEquals("jeton-essai", b.reponseBrute().json().o["refresh_token"]!!.jsonPrimitive.content)
    }

    @Test
    fun `une demande OAuth qui n est pas un POST ou a une autre adresse est refusee`() = runTest {
        val b = banc()
        b.montre.demanderRessourceBrute("https://connectapi.garmin.com/api/oauth/token", demande = 70)
        runCurrent()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, b.reponseBrute().status)
        b.montre.demanderRessourceBrute("https://connectapi.garmin.com/oauth/autre", GdiHttp.RawResourceRequest.HTTPMethod.POST, demande = 71)
        runCurrent()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, b.reponseBrute().status)
    }

    @Test
    fun `les autres requetes web restent refusees, meme avec une meteo gardee`() = runTest {
        val b = banc()
        b.session.donnerMeteo(meteo)
        b.montre.demanderRessourceBrute("https://exemple.invalid/weather/v2/current", demande = 80)
        runCurrent()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, b.reponseBrute().status)
        b.montre.demanderRessourceBrute("https://api.gcs.garmin.com/ephemeris/cpe", demande = 81)
        runCurrent()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, b.reponseBrute().status)
        b.montre.demanderPageWeb("https://api.gcs.garmin.com/weather/v2/current?lat=1&lon=2")
        runCurrent()
        val web = b.montre.reponsesProtobuf.last { it.hasConnectIqHttpService() }.connectIqHttpService.connectIqHttpResponse
        assertEquals(GdiHttp.ConnectIQHTTPResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, web.status)
    }

    // ---------- Météo par HTTP ----------

    private val actuelle = "https://api.gcs.garmin.com/weather/v2/current?lat=123&lon=456&tempUnit=CELSIUS&speedUnit=KILOMETERS_PER_HOUR&provider=dci"

    @Test
    fun `sans meteo gardee la demande de meteo est refusee et signalee`() = runTest {
        val b = banc()
        b.montre.demanderRessourceBrute(actuelle, gzip = true)
        runCurrent()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, b.reponseBrute().status)
        assertEquals(listOf(false), b.meteoDemandee)
    }

    @Test
    fun `la meteo actuelle est servie, compressee si la montre le demande`() = runTest {
        val b = banc()
        b.session.donnerMeteo(meteo)
        b.montre.demanderRessourceBrute(actuelle, gzip = true)
        runCurrent()
        val r = b.reponseBrute()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.OK, r.status)
        assertEquals(200, r.httpStatusCode)
        assertTrue(r.headersList.any { it.key == "Content-Encoding" && it.value == "gzip" })
        val j = r.json().o
        assertEquals(15, j["temperature"]!!.o["value"]!!.jsonPrimitive.int)
        assertEquals("CELSIUS", j["temperature"]!!.o["units"]!!.jsonPrimitive.content)
        assertEquals(13, j["feelsLikeTemperature"]!!.o["value"]!!.jsonPrimitive.int)
        assertEquals("Lieu-Essai", j["locationName"]!!.jsonPrimitive.content)
        assertEquals(17, j["icon"]!!.jsonPrimitive.int) // pluie (WMO 61 → OWM 500)
        assertEquals(80, j["relativeHumidity"]!!.jsonPrimitive.int)
        assertEquals(18.0, j["wind"]!!.o["speed"]!!.o["value"]!!.jsonPrimitive.double, 0.01)
        assertEquals("W", j["wind"]!!.o["directionString"]!!.jsonPrimitive.content)
        assertEquals(maintenant / 1000, j["epochSeconds"]!!.jsonPrimitive.long)
        assertEquals(listOf(true), b.meteoDemandee)
    }

    @Test
    fun `les jours et les heures sont servis`() = runTest {
        val b = banc()
        b.session.donnerMeteo(meteo)
        b.montre.demanderRessourceBrute("https://api.gcs.garmin.com/weather/v2/forecast/day?lat=1&lon=2&duration=3&tempUnit=CELSIUS")
        runCurrent()
        val jours = b.reponseBrute().json() as JsonArray
        assertEquals(3, jours.size)
        assertEquals(16, jours[0].o["high"]!!.o["value"]!!.jsonPrimitive.int)
        assertEquals(5, jours[1].o["low"]!!.o["value"]!!.jsonPrimitive.int)
        assertEquals(15, jours[1].o["icon"]!!.jsonPrimitive.int) // couvert (WMO 3 → OWM 804)
        b.montre.demanderRessourceBrute("https://api.gcs.garmin.com/weather/v2/forecast/hour?lat=1&lon=2&duration=12", demande = 45)
        runCurrent()
        val heures = b.reponseBrute().json().jsonArray
        assertEquals(12, heures.size)
        assertEquals(meteo.heures[0].t / 1000, heures[0].o["epochSeconds"]!!.jsonPrimitive.long)
        assertEquals(11, heures[0].o["temp"]!!.o["value"]!!.jsonPrimitive.int)
        assertEquals(listOf(true, true), b.meteoDemandee)
    }

    @Test
    fun `en Fahrenheit la temperature est convertie`() = runTest {
        val b = banc()
        b.session.donnerMeteo(meteo)
        b.montre.demanderRessourceBrute("https://api.gcs.garmin.com/weather/v1/current?lat=1&lon=2&tempUnit=FAHRENHEIT")
        runCurrent()
        val t = b.reponseBrute().json().o["temperature"]!!.o
        assertEquals("FAHRENHEIT", t["units"]!!.jsonPrimitive.content)
        assertEquals(59.0, t["value"]!!.jsonPrimitive.double, 0.5)
    }

    @Test
    fun `une adresse de meteo inconnue est refusee`() = runTest {
        val b = banc()
        b.session.donnerMeteo(meteo)
        b.montre.demanderRessourceBrute("https://api.gcs.garmin.com/weather/v1/calibration/altimeter?lat=1&lon=2")
        runCurrent()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, b.reponseBrute().status)
    }

    @Test
    fun `oublier la meteo revient au refus`() = runTest {
        val b = banc()
        b.session.donnerMeteo(meteo)
        b.session.donnerMeteo(null)
        b.montre.demanderRessourceBrute(actuelle)
        runCurrent()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, b.reponseBrute().status)
    }

    // ---------- Météo en FIT ----------

    @Test
    fun `la demande de meteo en FIT recoit la meteo gardee`() = runTest {
        val b = banc(meteoFit = true)
        b.session.donnerMeteo(meteo)
        b.montre.demanderMeteoFit()
        runCurrent()
        assertEquals(1, b.montre.definitionsFit.size)
        val enregistrements = b.montre.meteoRecue()
        val actuel = enregistrements.first()
        assertEquals(WeatherReport.current, actuel.getFieldByName("weather_report"))
        assertEquals(15, (actuel.getFieldByName("temperature") as Number).toInt())
        assertEquals(13, (actuel.getFieldByName("temperature_feels_like") as Number).toInt())
        assertEquals(WeatherStatus.LIGHT_RAIN, actuel.getFieldByName("condition"))
        assertEquals("Lieu-Essai", actuel.getFieldByName("location"))
        assertEquals(80, (actuel.getFieldByName("relative_humidity") as Number).toInt())
        assertEquals(5.0, (actuel.getFieldByName("wind_speed") as Number).toDouble(), 0.01)
        assertEquals(8, (actuel.getFieldByName("low_temperature") as Number).toInt())
        assertEquals(16, (actuel.getFieldByName("high_temperature") as Number).toInt())
        val horaires = enregistrements.filter { it.getFieldByName("weather_report") == WeatherReport.hourly_forecast }
        assertEquals(12, horaires.size)
        assertEquals(11, (horaires[0].getFieldByName("temperature") as Number).toInt())
        assertEquals(WeatherStatus.CLOUDY, horaires[0].getFieldByName("condition"))
        assertEquals(WeatherStatus.CLEAR, horaires[1].getFieldByName("condition"))
        val quotidiens = enregistrements.filter { it.getFieldByName("weather_report") == WeatherReport.daily_forecast }
        assertEquals(5, quotidiens.size) // aujourd'hui et les 4 jours suivants, comme Gadgetbridge
        assertEquals(12, (quotidiens[1].getFieldByName("high_temperature") as Number).toInt())
        assertEquals(WeatherStatus.LIGHT_SNOW, quotidiens[2].getFieldByName("condition"))
        assertEquals(WeatherStatus.THUNDERSTORMS, quotidiens[3].getFieldByName("condition"))
        assertEquals(listOf(true), b.meteoDemandee)
    }

    @Test
    fun `sans meteo gardee la demande en FIT n envoie rien`() = runTest {
        val b = banc(meteoFit = true)
        b.montre.demanderMeteoFit()
        runCurrent()
        assertTrue(b.montre.definitionsFit.isEmpty())
        assertTrue(b.montre.trames(5000).isNotEmpty())
        assertEquals(listOf(false), b.meteoDemandee)
    }

    @Test
    fun `pousserMeteo envoie la meteo sans demande si la montre sait la recevoir`() = runTest {
        val b = banc(meteoFit = true)
        assertFalse(b.session.pousserMeteo())
        b.session.donnerMeteo(meteo)
        assertTrue(b.session.pousserMeteo())
        runCurrent()
        assertEquals(1, b.montre.definitionsFit.size)
        assertTrue(b.montre.meteoRecue().size >= 1 + 12 + 5)
        assertTrue(b.meteoDemandee.isEmpty())
    }

    @Test
    fun `pousserMeteo ne fait rien si la montre n a pas la capacite`() = runTest {
        val b = banc(meteoFit = false)
        b.session.donnerMeteo(meteo)
        assertFalse(b.session.pousserMeteo())
        runCurrent()
        assertTrue(b.montre.definitionsFit.isEmpty())
    }

    @Test
    fun `les reglages allument la meteo sur la montre`() = runTest {
        val b = banc()
        val reglages = b.montre.trames(5026).first().charge
        // SetDeviceSettings : nombre de réglages, puis (numéro, taille, valeur) ; WEATHER_CONDITIONS_ENABLED = 7.
        val l = java.nio.ByteBuffer.wrap(reglages)
        val n = l.get().toInt()
        val valeurs = HashMap<Int, Int>()
        repeat(n) {
            val numero = l.get().toInt()
            val taille = l.get().toInt()
            valeurs[numero] = if (taille == 1) l.get().toInt() else { l.position(l.position() + taille); -1 }
        }
        assertEquals(1, valeurs[7])
    }

    // ---------- Trouver le téléphone ----------

    @Test
    fun `trouver le telephone lance puis arrete depuis la montre`() = runTest {
        val b = banc()
        b.montre.trouverTelephone()
        runCurrent()
        b.montre.arreterTrouverTelephone()
        runCurrent()
        assertEquals(listOf(Demande(SorteDemande.TrouverTelephone), Demande(SorteDemande.TrouverTelephoneFin)), b.demandes)
        val accuses = b.montre.trames(5000).map { it.lecteur().short.toInt() and 0xffff }
        assertTrue(5039 in accuses && 5040 in accuses)
    }

    // ---------- Musique ----------

    @Test
    fun `les capacites de musique sont celles de Gadgetbridge`() = runTest {
        val b = banc()
        b.montre.demanderCapacitesMusique()
        runCurrent()
        assertEquals((0..8).toList(), b.montre.commandesMusique)
    }

    @Test
    fun `les commandes de musique de la montre deviennent des demandes`() = runTest {
        val b = banc()
        for (n in 0..8) {
            b.montre.commandeMusique(n)
            runCurrent()
        }
        assertEquals(
            listOf(
                CommandeMusique.BASCULE, CommandeMusique.SUIVANT, CommandeMusique.PRECEDENT, CommandeMusique.VOLUME_PLUS,
                CommandeMusique.VOLUME_MOINS, CommandeMusique.LECTURE, CommandeMusique.PAUSE,
            ).map { Demande(SorteDemande.Musique, action = it) },
            b.demandes,
        )
    }

    @Test
    fun `ce qui joue part a la montre`() = runTest {
        val b = banc()
        b.session.musique(Musique(true, "Titre-Essai", "Artiste-Essai", "Album-Essai", dureeS = 215, positionS = 30, volume = 40))
        val attributs = b.montre.musique().toMap()
        assertEquals("Artiste-Essai", attributs[2 to 0])
        assertEquals("Album-Essai", attributs[2 to 1])
        assertEquals("Titre-Essai", attributs[2 to 2])
        assertEquals("215", attributs[2 to 3])
        assertEquals("1,1.0,30.000", attributs[0 to 1])
        assertEquals("0.40", attributs[0 to 2])
    }

    @Test
    fun `une musique en pause sans titre ni volume`() = runTest {
        val b = banc()
        b.session.musique(Musique(false))
        val attributs = b.montre.musique().toMap()
        assertEquals("", attributs[2 to 2])
        assertEquals("0", attributs[2 to 3])
        assertEquals("0,0.0,0.000", attributs[0 to 1])
        assertNull(attributs[0 to 2])
    }

    @Test
    fun `un titre trop long est coupe sans casser un caractere`() = runTest {
        val b = banc()
        b.session.musique(Musique(true, "é".repeat(200)))
        val titre = b.montre.musique().toMap()[2 to 2]!!
        assertTrue(titre.toByteArray(Charsets.UTF_8).size <= 90)
        assertTrue(titre.all { it == 'é' })
    }
}
