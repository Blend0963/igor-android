package work.igor.clavier.noyau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrappeTest {
    private fun tape(texte: String, etat: EtatFrappe, t: Touche, maintenant: Long = 0, shift: Long = Long.MIN_VALUE) =
        Clavier.tape(texte, etat, t, maintenant, shift)

    @Test fun troisPagesEtAzertyEnPremier() {
        assertEquals(listOf(PageClavier.Lettres, PageClavier.Accents, PageClavier.Chiffres), PageClavier.entries)
        val premiere = Clavier.rangees(PageClavier.Lettres).first().filterIsInstance<Touche.Lettre>().joinToString("") { it.l }
        assertEquals("azertyuiop", premiere)
    }

    @Test fun uneLettreMinusculeParDefaut() {
        val r = tape("", EtatFrappe(), Touche.Lettre("a"))
        assertEquals("a", r.texte)
        assertFalse(r.valide)
    }

    @Test fun majusculeNeVautQuUneLettre() {
        var etat = EtatFrappe()
        etat = tape("", etat, Touche.Majuscule).etat
        assertTrue(etat.majuscule)
        val r1 = tape("", etat, Touche.Lettre("a"))
        assertEquals("A", r1.texte)
        assertFalse("la majuscule tombe après une lettre", r1.etat.majuscule)
        val r2 = tape(r1.texte, r1.etat, Touche.Lettre("b"))
        assertEquals("Ab", r2.texte)
    }

    @Test fun doubleToucherVerrouilleLaMajuscule() {
        var etat = EtatFrappe()
        etat = tape("", etat, Touche.Majuscule, maintenant = 100, shift = Long.MIN_VALUE).etat
        // Deuxième toucher 200 ms après : verrou.
        etat = tape("", etat, Touche.Majuscule, maintenant = 300, shift = 100).etat
        assertTrue("verrouillée", etat.verrou)
        val r1 = tape("", etat, Touche.Lettre("a"))
        assertEquals("A", r1.texte)
        assertTrue("la majuscule tient, verrouillée", r1.etat.majuscule && r1.etat.verrou)
        val r2 = tape(r1.texte, r1.etat, Touche.Lettre("b"))
        assertEquals("AB", r2.texte)
    }

    @Test fun deuxTouchersLentsNeVerrouillentPas() {
        var etat = tape("", EtatFrappe(), Touche.Majuscule, maintenant = 0, shift = Long.MIN_VALUE).etat
        etat = tape("", etat, Touche.Majuscule, maintenant = 1000, shift = 0).etat
        assertFalse("trop lent pour verrouiller", etat.verrou)
        assertFalse("le deuxième toucher éteint la majuscule", etat.majuscule)
    }

    @Test fun verrouSeDefaitAuToucherSuivant() {
        val verrouille = EtatFrappe(majuscule = true, verrou = true)
        val etat = tape("", verrouille, Touche.Majuscule).etat
        assertFalse(etat.verrou)
        assertFalse(etat.majuscule)
    }

    @Test fun laPageAccentsRevientAuxLettresApresUneLettre() {
        val etat = EtatFrappe(page = PageClavier.Accents)
        val r = tape("", etat, Touche.Lettre("é"))
        assertEquals("é", r.texte)
        assertEquals(PageClavier.Lettres, r.etat.page)
    }

    @Test fun lesChiffresNeReviennentPasAuxLettres() {
        val etat = EtatFrappe(page = PageClavier.Chiffres)
        val r = tape("", etat, Touche.Lettre("1"))
        assertEquals(PageClavier.Chiffres, r.etat.page)
    }

    @Test fun espaceEtEffacerEtValider() {
        assertEquals("a ", tape("a", EtatFrappe(), Touche.Espace).texte)
        assertEquals("pas de double espace", "a ", tape("a ", EtatFrappe(), Touche.Espace).texte)
        assertEquals("pas d'espace en tête", "", tape("", EtatFrappe(), Touche.Espace).texte)
        assertEquals("ab", tape("abc", EtatFrappe(), Touche.Effacer).texte)
        assertTrue(tape("abc", EtatFrappe(), Touche.Valider).valide)
        assertEquals("abc", tape("abc", EtatFrappe(), Touche.Valider).texte)
    }

    @Test fun paveNumeriqueDouzeTouches() {
        val touches = Clavier.pave().flatten()
        assertEquals(12, touches.size)
        assertTrue(touches.contains(Touche.Effacer))
        assertEquals(10, touches.filterIsInstance<Touche.Lettre>().count { it.l.all(Char::isDigit) })
    }
}
