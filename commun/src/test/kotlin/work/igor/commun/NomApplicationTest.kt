package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Test

/** Jamais l'identifiant technique lu dans la voiture : le vrai nom, sinon un nom tiré de l'identifiant. */
class NomApplicationTest {
    @Test fun `un nom tire de l'identifiant`() {
        assertEquals("Snapchat", NomApplication.depuisPaquet("com.snapchat.android"))
        assertEquals("Whatsapp", NomApplication.depuisPaquet("com.whatsapp"))
        assertEquals("Instagram", NomApplication.depuisPaquet("com.instagram.android"))
        assertEquals("Telegram", NomApplication.depuisPaquet("org.telegram.messenger"))
        assertEquals("une application", NomApplication.depuisPaquet("com.android"))
    }

    @Test fun `le vrai nom passe avant, jamais l'identifiant lui-meme`() {
        assertEquals("Snapchat", NomApplication.choisit("com.snapchat.android", "com.snapchat.android", null))
        assertEquals("Messages", NomApplication.choisit("com.google.android.apps.messaging", null, "Messages"))
        assertEquals("Snapchat", NomApplication.choisit("com.snapchat.android", " ", null))
    }
}

