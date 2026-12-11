package work.igor.telephone.coeur

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.SiteException

/** La nature d'une panne de dictée (passagère ou non) se lit sur l'erreur, jamais sur la phrase montrée. */
class PanneDicteeTest {
    @Test fun `reseau, limite et site pas pret sont passagers`() {
        assertTrue(java.io.IOException("coupé").passagere())
        assertTrue(SiteException(0, "Le site ne répond pas.").passagere())
        assertTrue(SiteException(429, "Trop de demandes").passagere())
        assertTrue(SiteException(502, "Transcription indisponible.").passagere())
    }

    @Test fun `un refus durable ne l'est pas`() {
        assertFalse(SiteException(403, "Réservé au propriétaire d'Igor.").passagere())
        assertFalse(SiteException(400, "Le site a refusé la demande.").passagere())
        assertFalse(IllegalStateException("x").passagere())
    }
}
