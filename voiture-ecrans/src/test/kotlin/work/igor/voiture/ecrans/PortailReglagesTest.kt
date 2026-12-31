package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.theme.clavier.Touche
import work.igor.voiture.ecrans.portails.EtatReglagePortails
import work.igor.voiture.portail.EtatPortail
import work.igor.voiture.portail.PortailVu

class PortailReglagesTest {
    private val p = PortailVu(1, "Nord", EtatPortail.Pret)
    @Test fun `renommer puis adresse, un seul champ ouvert`() {
        val e = EtatReglagePortails()
        e.renomme(p); assertEquals("Nord", e.nom); assertNull(e.recherche)
        e.adresse(p); assertEquals(1, e.numero); assertEquals("", e.recherche?.texte)
        e.adresse(p); assertNull(e.numero)
        e.renomme(p); assertEquals("Nord", e.tape(Touche.Valider)); assertNull(e.numero)
    }
}
