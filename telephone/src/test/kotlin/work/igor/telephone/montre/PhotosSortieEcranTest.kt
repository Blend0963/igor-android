package work.igor.telephone.montre

import org.junit.Assert.assertEquals
import org.junit.Test

/** L'écran « Ajouter les photos de la sortie » : les cases à cocher et la phrase de fin. */
class PhotosSortieEcranTest {
    @Test fun `cocher, decocher, et jamais plus que la place de la seance`() {
        assertEquals(setOf(1L), bascule(emptySet(), 1, 3))
        assertEquals(emptySet<Long>(), bascule(setOf(1L), 1, 3))
        assertEquals(setOf(1L, 2L), bascule(setOf(1L, 2L), 3, 2))
        assertEquals(setOf(2L), bascule(setOf(1L, 2L), 1, 2)) // décocher reste possible quand c'est plein
        assertEquals(emptySet<Long>(), bascule(emptySet(), 1, 0))
    }

    @Test fun `la phrase de fin dit ce qui est parti, ce qui attend, ce qui n'a pas pu`() {
        assertEquals("3 photos envoyées.", phraseFin(EtatChoixPhotos.Fini(3, 0, 0), 0))
        assertEquals("1 photo envoyée. 2 photos partiront dès que le site répondra.", phraseFin(EtatChoixPhotos.Fini(3, 0, 0), 2))
        assertEquals("1 photo partira dès que le site répondra. 1 photo n'a pas pu être lue.", phraseFin(EtatChoixPhotos.Fini(1, 1, 0), 1))
        assertEquals("Aucune photo envoyée.", phraseFin(EtatChoixPhotos.Fini(0, 0, 0), 0))
        assertEquals("2 photos envoyées. Le site en a refusé 1.", phraseFin(EtatChoixPhotos.Fini(3, 0, 1), 0))
    }
}
