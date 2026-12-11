/*  Igor Connect : les bornes du site d'Igor (montre-contrat.ts), appliquées par le Lecteur.

    Ce fichier est sous licence GNU Affero General Public License, version 3 ou ultérieure (voir connect-fit/LICENSE).
    Toutes les valeurs sont inventées. */
package work.igor.connect.fit

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.FitFile
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.RecordData
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitFileId
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitLap
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitRecord
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.Seance
import java.time.Instant
import java.time.ZoneId

/**
 * Le site refuse toute la séance (400) si une seule valeur sort de ses bornes : le Lecteur ne les lui donne donc jamais.
 * Bornes du site : `t` du flux de 0 à 7 jours, puissance 0 à 3 000 W, cadence 0 à 400, température −80 à 80 °C,
 * 1 000 tours au plus, cadence moyenne 0 à 400.
 */
class LecteurBornesSiteTest {
    private val debut = Instant.parse("2026-06-20T06:00:00Z").epochSecond
    private val duree = 600

    /** Une course de 10 min ; 30 points avant le début de la session ; des valeurs hors des bornes du site. */
    private fun courseHorsBornes(tours: Int = 1_100, cadenceSession: Int = 230): ByteArray {
        val r = mutableListOf<RecordData>()
        r += FitFileId.Builder().setType(FileType.FILETYPE.ACTIVITY).setManufacturer(1).setProduct(4_000)
            .setSerialNumber(FabriqueFit.SERIE).setTimeCreated(debut).build(0)
        for (i in -30 until duree) {
            r += FitRecord.Builder().setTimestamp(debut + i).setHeartRate(140)
                .setPower(if (i == 100) 3_500 else 250)
                .setCadence(if (i == 200) 250 else 85) // par jambe : 250 → 500 pas par minute
                .setTemperature(if (i == 300) 100 else 20)
                .build(1)
        }
        for (k in 0 until tours) {
            r += FitLap.Builder().setTimestamp(debut + k / 2L + 1).setStartTime(debut + k / 2L).setTotalElapsedTime(0.5).build(2)
        }
        r += FitSession.Builder().setTimestamp(debut + duree).setStartTime(debut).setSport(1).setSubSport(0)
            .setTotalElapsedTime(duree.toDouble()).setTotalTimerTime(duree.toDouble()).setAvgCadence(cadenceSession).build(3)
        return FitFile(r).outgoingMessage
    }

    private fun seance(o: ByteArray): Seance = (Lecteur.lire(o, FabriqueFit.SERIE, ZoneId.of("Europe/Paris")) as Lu.UneSeance).seance

    @Test fun `aucun point avant le debut de la seance, t n est jamais negatif`() {
        val s = seance(courseHorsBornes())
        assertEquals(debut * 1000, s.debut)
        assertTrue(s.flux.t.all { it in 0..7 * 86_400 })
        assertEquals(0, s.flux.t.first())
        assertEquals(duree, s.flux.t.size)
        assertTrue(s.flux.valide())
    }

    @Test fun `une puissance au-dela de 3 000 W est oubliee`() {
        val f = seance(courseHorsBornes()).flux
        assertNull(f.puissance[f.t.indexOf(100)])
        assertEquals(250, f.puissance[f.t.indexOf(101)])
        assertTrue(f.puissance.filterNotNull().all { it in 0..3_000 })
    }

    @Test fun `une cadence au-dela de 400 est oubliee, la moyenne aussi`() {
        val s = seance(courseHorsBornes())
        assertNull(s.flux.cadence[s.flux.t.indexOf(200)])
        assertEquals(170, s.flux.cadence[s.flux.t.indexOf(201)])
        assertNull(s.cadenceMoy) // 230 par jambe : 460 pas par minute
        assertEquals(170, seance(courseHorsBornes(cadenceSession = 85)).cadenceMoy)
    }

    @Test fun `une temperature hors de -80 a 80 est oubliee`() {
        val f = seance(courseHorsBornes()).flux
        assertNull(f.temp[f.t.indexOf(300)])
        assertEquals(20.0, f.temp[f.t.indexOf(301)]!!, 0.01)
    }

    @Test fun `au-dela de 1 000 tours, les suivants sont coupes`() {
        assertEquals(1_000, seance(courseHorsBornes()).tours.size)
        assertEquals(12, seance(courseHorsBornes(tours = 12)).tours.size)
    }
}
