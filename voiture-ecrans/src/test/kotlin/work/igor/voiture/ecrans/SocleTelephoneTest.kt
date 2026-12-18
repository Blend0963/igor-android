package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Test

/** Croquis 144 : l'autoradio distingue « sur le socle » de « relié en Bluetooth seulement ». */
class SocleTelephoneTest {
    private fun t(present: Boolean, socle: Boolean?) = TelephoneVu(present, 0, null, false, null, socle)

    @Test fun `on the dock, Bluetooth only, unknown and absent`() {
        assertEquals(SocleTelephone.Etat("● sur le socle", "Téléphone relié", SocleTelephone.Ton.Vert), SocleTelephone.etat(t(true, true)))
        assertEquals(SocleTelephone.Etat("● hors du socle", "Relié en Bluetooth, hors du socle", SocleTelephone.Ton.Ambre), SocleTelephone.etat(t(true, false)))
        // Un téléphone (ou un site) plus ancien ne dit rien du socle : comme avant.
        assertEquals(SocleTelephone.Etat("● sur le socle", "Téléphone relié", SocleTelephone.Ton.Vert), SocleTelephone.etat(t(true, null)))
        assertEquals(SocleTelephone.Etat("● absent", "Posez le téléphone sur le socle", SocleTelephone.Ton.Ambre), SocleTelephone.etat(t(false, true)))
        assertEquals(SocleTelephone.Etat("● absent", "Posez le téléphone sur le socle", SocleTelephone.Ton.Ambre), SocleTelephone.etat(null))
    }
}
