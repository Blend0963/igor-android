// Igor Connect (AGPL-3.0, voir LICENSE) : les essais de l'intercepteur AGPS repris de Gadgetbridge. Les fichiers sont
// fabriqués ici (en-têtes vrais, contenu inventé) ; aucun vrai fichier de Garmin ni de ses fournisseurs.
package work.igor.connect.montre

import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps.AgpsSource
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps.GarminAgpsFile
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.GarminHttpRequest
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.interceptors.AgpsInterceptor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import work.igor.connect.contrat.DonneesAgps
import work.igor.connect.contrat.ResultatAgps
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

class AgpsInterceptorTest {
    private val maintenant = 1_796_500_000_000L
    private val sony = "/ephemeris/cpe/sony/lle-7day.bin"
    private val rx = "/rxnetworks/rto/7day.gz"
    private val tarChemin = "/ephemeris/cpe"

    /** Le dépôt, en mémoire : un fichier par chemin, et chaque demande notée. */
    private class Source(val fichiers: Map<String, ByteArray>, val maintenant: Long) : AgpsSource {
        val demandes = mutableListOf<Pair<String, String>>()
        override fun getAgpsFile(path: String): ByteArray? = fichiers[path]
        override fun onAgpsRequest(path: String, result: String) { demandes += path to result }
        override fun nowMillis(): Long = maintenant
    }

    companion object {
        /** Un CPE Sony : l'en-tête 2a 12 a0 02, puis des octets inventés. */
        fun sonyCpe(taille: Int = 2_000): ByteArray = ByteArray(taille) { (it * 7).toByte() }.also {
            it[0] = 0x2a; it[1] = 0x12; it[2] = 0xa0.toByte(); it[3] = 0x02
        }

        /** Un RxNetworks : gzip de 01 00, puis l'heure (s) en gros-boutiste, puis des octets inventés. */
        fun rxNetworks(heureMs: Long): ByteArray {
            val brut = ByteBuffer.allocate(64).put(1).put(0).putInt((heureMs / 1000).toInt()).array()
            val sortie = ByteArrayOutputStream()
            GZIPOutputStream(sortie).use { it.write(brut) }
            return sortie.toByteArray()
        }

        /** Une archive tar (ustar) qui contient ces fichiers. */
        fun tar(vararg noms: String): ByteArray {
            val sortie = ByteArrayOutputStream()
            for (nom in noms) {
                val entete = ByteArray(512)
                nom.toByteArray().copyInto(entete, 0)
                "0000644\u0000".toByteArray().copyInto(entete, 100)
                "%011o\u0000".format(600).toByteArray().copyInto(entete, 124)
                "ustar\u000000".toByteArray().copyInto(entete, 257)
                sortie.write(entete)
                sortie.write(ByteArray(1024)) // 600 octets arrondis à deux blocs
            }
            sortie.write(ByteArray(1024))
            return sortie.toByteArray()
        }

        fun etag(o: ByteArray): String =
            "\"" + MessageDigest.getInstance("MD5").digest(o).joinToString("") { "%02x".format(it) } + "\""
    }

    private fun requete(adresse: String, vararg entetes: Pair<String, String>): GarminHttpRequest {
        val r = GdiHttp.RawResourceRequest.newBuilder().setUrl(adresse).setMethod(GdiHttp.RawResourceRequest.HTTPMethod.GET)
        entetes.forEach { (k, v) -> r.addHeaders(GdiHttp.RawResourceRequest.HTTPHeader.newBuilder().setKey(k).setValue(v)) }
        return GarminHttpRequest(r.build(), 1)
    }

    // ---------- Ce qui est pris en charge ----------

    @Test
    fun `seuls les chemins ephemeris et rxnetworks de api gcs garmin com sont pris`() {
        val i = AgpsInterceptor(AgpsSource.NONE)
        assertTrue(i.supports(requete("https://api.gcs.garmin.com$sony")))
        assertTrue(i.supports(requete("https://api.gcs.garmin.com$rx")))
        assertTrue(i.supports(requete("https://api.gcs.garmin.com$tarChemin?constellations=GPS,GALILEO")))
        assertFalse(i.supports(requete("https://api.gcs.garmin.cn$sony")))
        assertFalse(i.supports(requete("https://api.gcs.garmin.com.exemple.net$sony")))
        assertFalse(i.supports(requete("https://api.gcs.garmin.com/weather/v2/forecast/day")))
        assertFalse(i.supports(requete("https://connectapi.garmin.com$sony")))
        assertFalse(i.supports(requete("https://api.gcs.garmin.com/ephemeris/../oauth/token")))
    }

    // ---------- Le bon chemin et le bon fichier ----------

    @Test
    fun `un CPE Sony est servi avec etag et cache-control`() {
        val o = sonyCpe()
        val s = Source(mapOf(sony to o), maintenant)
        val r = AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$sony?ignore=1", "Accept" to "application/vnd.garmin.cpe"))!!
        assertEquals(200, r.status)
        assertArrayEquals(o, r.body)
        assertEquals(etag(o), r.getHeader("etag"))
        assertEquals("max-age=14400", r.getHeader("cache-control"))
        assertEquals("application/vnd.garmin.cpe", r.getHeader("Content-Type"))
        assertEquals(listOf(sony to ResultatAgps.SERVI), s.demandes) // le chemin, sans la requête
    }

    @Test
    fun `sans Accept le type est octet-stream`() {
        val s = Source(mapOf(sony to sonyCpe()), maintenant)
        val r = AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$sony"))!!
        assertEquals("application/octet-stream", r.getHeader("Content-Type"))
    }

    @Test
    fun `un RxNetworks recent est servi`() {
        val o = rxNetworks(maintenant - 2 * 86_400_000L)
        val s = Source(mapOf(rx to o), maintenant)
        val r = AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$rx"))!!
        assertEquals(200, r.status)
        assertArrayEquals(o, r.body)
        assertEquals(maintenant / 1000 * 1000 - 2 * 86_400_000L, GarminAgpsFile(o, maintenant).rxNetworksTimestamp)
    }

    @Test
    fun `une archive tar est servie si elle contient les constellations demandees`() {
        val o = tar("CPE_GPS.BIN", "CPE_GAL.BIN", "CPE_GLO.BIN")
        val s = Source(mapOf(tarChemin to o), maintenant)
        val r = AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$tarChemin?constellations=GPS,GALILEO"))!!
        assertEquals(200, r.status)
        assertEquals(listOf(tarChemin to ResultatAgps.SERVI), s.demandes)
    }

    // ---------- Les refus ----------

    @Test
    fun `sans fichier la demande est refusee et notee`() {
        val s = Source(emptyMap(), maintenant)
        assertNull(AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$sony?key=XXX")))
        assertEquals(listOf(sony to ResultatAgps.ABSENT), s.demandes)
    }

    @Test
    fun `le fichier d un autre chemin n est pas servi`() {
        val s = Source(mapOf(sony to sonyCpe()), maintenant)
        assertNull(AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com/ephemeris/cpe/sony/autre.bin")))
        assertEquals(ResultatAgps.ABSENT, s.demandes.single().second)
    }

    @Test
    fun `une archive sans une constellation demandee est refusee`() {
        val s = Source(mapOf(tarChemin to tar("CPE_GPS.BIN")), maintenant)
        assertNull(AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$tarChemin?constellations=GPS,GLONASS")))
        assertEquals(ResultatAgps.FORMAT, s.demandes.single().second)
        val s2 = Source(mapOf(tarChemin to tar("CPE_GPS.BIN")), maintenant)
        assertNull(AgpsInterceptor(s2).handle(requete("https://api.gcs.garmin.com$tarChemin?constellations=BEIDOU")))
        assertEquals(ResultatAgps.FORMAT, s2.demandes.single().second)
    }

    @Test
    fun `un RxNetworks de plus de 7 jours est refuse`() {
        val s = Source(mapOf(rx to rxNetworks(maintenant - 8 * 86_400_000L)), maintenant)
        assertNull(AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$rx")))
        assertEquals(ResultatAgps.TROP_VIEUX, s.demandes.single().second)
    }

    @Test
    fun `un RxNetworks date dans le futur est refuse`() {
        val s = Source(mapOf(rx to rxNetworks(maintenant + 3_600_000L)), maintenant)
        assertNull(AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$rx")))
        assertEquals(ResultatAgps.DATE_FUTURE, s.demandes.single().second)
    }

    @Test
    fun `un fichier de plus de 1 Mo est refuse`() {
        val s = Source(mapOf(sony to sonyCpe(DonneesAgps.TAILLE_MAX + 1)), maintenant)
        assertNull(AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$sony")))
        assertEquals(ResultatAgps.TROP_GROS, s.demandes.single().second)
    }

    @Test
    fun `un mauvais format est refuse`() {
        val pasSony = ByteArray(100) { 1 }
        val s = Source(mapOf(sony to pasSony, rx to sonyCpe(), tarChemin to sonyCpe()), maintenant)
        val i = AgpsInterceptor(s)
        assertNull(i.handle(requete("https://api.gcs.garmin.com$sony")))
        assertNull(i.handle(requete("https://api.gcs.garmin.com$rx")))
        assertNull(i.handle(requete("https://api.gcs.garmin.com$tarChemin?constellations=GPS")))
        assertEquals(listOf(ResultatAgps.FORMAT, ResultatAgps.FORMAT, ResultatAgps.FORMAT), s.demandes.map { it.second })
    }

    @Test
    fun `un chemin ephemeris de format inconnu est refuse`() {
        val s = Source(mapOf("/ephemeris/autre" to sonyCpe()), maintenant)
        assertNull(AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com/ephemeris/autre")))
        assertEquals(ResultatAgps.INCONNU, s.demandes.single().second)
    }

    @Test
    fun `une archive tar fabriquee ne bloque pas la lecture`() {
        val faux = tar("CPE_GPS.BIN")
        "-0000001000\u0000".toByteArray().copyInto(faux, 124) // taille négative
        assertFalse(GarminAgpsFile(faux, maintenant).isValidTar(arrayOf("GPS", "GLONASS")))
        val illisible = tar("CPE_GPS.BIN")
        "zzzzzzzzzzz\u0000".toByteArray().copyInto(illisible, 124)
        assertFalse(GarminAgpsFile(illisible, maintenant).isValidTar(arrayOf("GPS")))
        val enorme = tar("CPE_GPS.BIN")
        "77777777777\u0000".toByteArray().copyInto(enorme, 124)
        assertTrue(GarminAgpsFile(enorme, maintenant).isValidTar(arrayOf("GPS")))
        assertFalse(GarminAgpsFile(enorme, maintenant).isValidTar(arrayOf("GALILEO")))
    }

    // ---------- 304 ----------

    @Test
    fun `le meme fichier rend 304 sans corps`() {
        val o = sonyCpe()
        val s = Source(mapOf(sony to o), maintenant)
        val r = AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$sony", "If-None-Match" to etag(o)))!!
        assertEquals(304, r.status)
        assertEquals(0, r.body.size)
        assertEquals(etag(o), r.getHeader("etag"))
        assertNull(r.getHeader("cache-control"))
        assertEquals(listOf(sony to ResultatAgps.INCHANGE), s.demandes)
    }

    @Test
    fun `un autre etag rend le fichier`() {
        val o = sonyCpe()
        val s = Source(mapOf(sony to o), maintenant)
        val r = AgpsInterceptor(s).handle(requete("https://api.gcs.garmin.com$sony", "If-None-Match" to "\"0123\""))!!
        assertEquals(200, r.status)
        assertArrayEquals(o, r.body)
    }

    // ---------- Par la session, avec la fausse montre (réponse brute) ----------

    private suspend fun TestScope.session(source: AgpsSource): FausseMontre {
        val montre = FausseMontre()
        val s = Session(montre, { maintenant }, SessionTest.RangementMemoire(), backgroundScope, source)
        assertTrue(s.ouvrir() is Ouverture.Ok)
        runCurrent()
        return montre
    }

    private fun FausseMontre.reponseBrute(): GdiHttp.RawResourceResponse =
        reponsesProtobuf.last { it.hasConnectIqHttpService() }.connectIqHttpService.rawResourceResponse

    @Test
    fun `la montre recoit le fichier en reponse brute`() = runTest {
        val o = sonyCpe()
        val source = Source(mapOf(sony to o), maintenant)
        val montre = session(source)
        montre.demanderRessourceBrute("https://api.gcs.garmin.com$sony?key=XXX", demande = 80)
        runCurrent()
        val r = montre.reponseBrute()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.OK, r.status)
        assertEquals(200, r.httpStatusCode)
        assertArrayEquals(o, r.resourceData.toByteArray())
        assertEquals(listOf(sony to ResultatAgps.SERVI), source.demandes)
    }

    @Test
    fun `sans fichier la montre recoit le meme refus qu avant`() = runTest {
        val source = Source(emptyMap(), maintenant)
        val montre = session(source)
        montre.demanderRessourceBrute("https://api.gcs.garmin.com$rx", demande = 81)
        runCurrent()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, montre.reponseBrute().status)
        assertEquals(listOf(rx to ResultatAgps.ABSENT), source.demandes)
    }

    @Test
    fun `une autre adresse reste refusee sans etre notee`() = runTest {
        val source = Source(mapOf(sony to sonyCpe()), maintenant)
        val montre = session(source)
        montre.demanderRessourceBrute("https://exemple.invalid$sony", demande = 82)
        runCurrent()
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, montre.reponseBrute().status)
        assertTrue(source.demandes.isEmpty())
    }
}
