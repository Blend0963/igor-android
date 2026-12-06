package work.igor.telephone.actions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome

/** La quatrième relecture de sécurité, côté téléphone : les images partagées et la réponse depuis la voiture. */
class Review4PhoneTest {
    private val igor = "work.igor.telephone"

    @Test fun `une image partagee venant d'une autre application passe`() {
        assertTrue(AutoritesPartage.acceptee("com.google.android.apps.photos.contentprovider", "com.google.android.apps.photos", igor))
        assertTrue(AutoritesPartage.acceptee("media", "com.android.providers.media.module", igor))
        // Un fournisseur qu'Android ne résout pas (déjà parti) : laissé à la lecture, qui échouera.
        assertTrue(AutoritesPartage.acceptee("com.exemple.images", null, igor))
    }

    @Test fun `jamais un fichier d'Igor, ni un detour par l'utilisateur, ni les messages, contacts ou appels`() {
        // Le fournisseur d'Igor, quel que soit son nom.
        assertFalse(AutoritesPartage.acceptee("work.igor.telephone.photos", igor, igor))
        assertFalse(AutoritesPartage.acceptee("un.autre.nom", igor, igor))
        // « 0@work.igor.telephone.photos » : l'utilisateur 0 devant, ce qui contournait le filtre par préfixe.
        assertFalse(AutoritesPartage.acceptee("0@work.igor.telephone.photos", null, igor))
        assertFalse(AutoritesPartage.acceptee("10@com.google.android.apps.photos.contentprovider", "com.google.android.apps.photos", igor))
        for (a in listOf("mms", "sms", "com.android.contacts", "call_log", "MMS", "mms-sms", "icc", "com.android.contacts.files")) {
            assertFalse(a, AutoritesPartage.acceptee(a, "com.android.providers.telephony", igor))
        }
        assertFalse(AutoritesPartage.acceptee(null, null, igor))
        assertFalse(AutoritesPartage.acceptee("", null, igor))
    }

    @Test fun `repondre ou marquer lu depuis l'autoradio, seulement le telephone dans la voiture`() {
        assertNull(NotificationsAbility.garde(messagesVoiture = true, enVoiture = true))
        val horsVoiture = NotificationsAbility.garde(messagesVoiture = true, enVoiture = false) as ActionOutcome.Err
        assertEquals(ActionError.Refused, horsVoiture.error)
        assertEquals(ActionError.Refused, (NotificationsAbility.garde(messagesVoiture = false, enVoiture = true) as ActionOutcome.Err).error)
    }

    @Test fun `le message a change depuis que l'autoradio l'a recu - introuvable`() {
        assertTrue(NotificationsAbility.memeMessage(1_000, 1_000))
        assertFalse(NotificationsAbility.memeMessage(1_000, 2_000))
    }
}
