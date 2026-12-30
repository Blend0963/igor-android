package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le téléphone sur le socle ou parti, vu de l'autoradio : en direct, et jamais « sur le socle » pour toujours. */
class TelephonePresentTest {
    private val rien = PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false))
    private fun fil(s: PhoneState) = PhoneStateWire.read(Json.parseToJsonElement(PhoneStateWire.body(s).decodeToString()) as JsonObject)

    @Test fun `leaving the car goes as an empty object and comes back absent`() {
        assertEquals("{}", PhoneStateWire.body(CarReport.EMPTY).decodeToString())
        assertTrue(fil(CarReport.EMPTY)!!.absent)
        assertFalse(CarReport.present(fil(CarReport.EMPTY), 0, fluxOuvert = true))
    }

    @Test fun `a phone on the dock with nothing playing is present, and is not the leaving state`() {
        assertNotEquals(CarReport.EMPTY, rien)
        assertFalse(fil(rien)!!.absent)
        assertTrue(CarReport.present(fil(rien), 0, fluxOuvert = true))
        // Il part après n'avoir rien joué : l'état vide part bien (avant, il valait le dernier envoyé et ne partait jamais).
        assertEquals(CarReport.EMPTY, CarReport.next(inCar = false, current = CarReport.EMPTY, last = rien))
    }

    @Test fun `without the remote, the presence says nothing else, and leaving is still told`() {
        val p = CarReport.presence(true)
        assertTrue(CarReport.present(fil(p), 0, fluxOuvert = true))
        assertEquals(rien.copy(socle = true), p)
        assertEquals(CallStatus.None, fil(p)!!.call.status); assertEquals(null, fil(p)!!.messages)
        assertEquals(p, CarReport.next(inCar = true, current = p, last = null))
        assertEquals(CarReport.EMPTY, CarReport.next(inCar = false, current = CarReport.EMPTY, last = p))
    }

    @Test fun `without the remote, the call and the music are not even read`() {
        val lu = { throw AssertionError("lu sans télécommande") }
        val sonne = PhoneState(CallInfo(CallStatus.Ringing, "Paul", null), MediaInfo(null, null, null, false))
        assertEquals(CarReport.presence(false), CarReport.etat(false, true, false, lu, sonne, lu))
        assertEquals(CarReport.EMPTY, CarReport.etat(false, false, null, lu, sonne, lu))
        assertEquals(sonne, CarReport.etat(true, true, null, { sonne.call }, null) { sonne })
        assertEquals(sonne.call, CarReport.etat(true, false, null, { sonne.call }, null, lu).call)
    }

    @Test fun `silent too long, it is absent, but with the head unit's own link down, the last state stays`() {
        assertTrue(CarReport.present(rien, CarReport.SILENCE_MS - 1, fluxOuvert = true))
        assertFalse(CarReport.present(rien, CarReport.SILENCE_MS, fluxOuvert = true))
        assertTrue(CarReport.present(rien, 10 * CarReport.SILENCE_MS, fluxOuvert = false))
        assertFalse(CarReport.present(null, 0, fluxOuvert = true))
        // Le rappel du téléphone (60 s) passe bien sous ce délai, même avec un envoi manqué.
        assertTrue(2 * CarReport.RAPPEL_MS < CarReport.SILENCE_MS)
    }

    @Test fun `the dock flag goes over the wire only when known, and an old site gets it left out`() {
        val pose = rien.copy(socle = true)
        assertEquals(true, fil(pose)!!.socle)
        assertEquals(false, fil(rien.copy(socle = false))!!.socle)
        assertEquals(null, fil(rien)!!.socle)
        assertFalse(PhoneStateWire.body(rien).decodeToString().contains("socle"))
        assertFalse(PhoneStateWire.body(pose, avecSocle = false).decodeToString().contains("socle"))
        assertEquals("{}", PhoneStateWire.body(CarReport.EMPTY.copy(socle = true)).decodeToString())
    }
}
