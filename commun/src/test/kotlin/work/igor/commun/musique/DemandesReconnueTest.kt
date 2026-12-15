package work.igor.commun.musique

import org.junit.Assert.assertEquals
import org.junit.Test

class DemandesReconnueTest {
    private val r = Reconnue("id-1", 0, "Harder, Better", "Daft Punk", "Discovery", 224, "3135556", AppareilReconnu.values().first(), 1)

    @Test fun phrases() {
        assertEquals("Ajoute « Harder, Better » de Daft Punk (Deezer 3135556) à mes favoris.", DemandesReconnue.phrase(r, DemandeReconnue.FAVORI))
        assertEquals("Mets « Harder, Better » de Daft Punk (Deezer 3135556) dans la file d'attente de la musique de la maison.", DemandesReconnue.phrase(r, DemandeReconnue.FILE))
        assertEquals("Ajoute « Harder, Better » à mes favoris.", DemandesReconnue.phrase(r.copy(artiste = "", deezer = "abc"), DemandeReconnue.FAVORI))
    }
}
