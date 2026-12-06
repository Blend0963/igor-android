package work.igor.clavier.noyau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VitesseTest {
    @Test fun basculeAuDessusDe5() {
        assertEquals(Saisie.Voix, ReglesVitesse.saisie(Saisie.Clavier, 6.0))
        assertEquals(Saisie.Clavier, ReglesVitesse.saisie(Saisie.Clavier, 5.0))
    }

    @Test fun neRevientQuA3_pasDeVaEtVient() {
        // En voix, entre 3 et 5 on reste en voix (hystérésis).
        assertEquals(Saisie.Voix, ReglesVitesse.saisie(Saisie.Voix, 4.0))
        assertEquals(Saisie.Clavier, ReglesVitesse.saisie(Saisie.Voix, 3.0))
        assertEquals(Saisie.Clavier, ReglesVitesse.saisie(Saisie.Voix, 0.0))
    }

    @Test fun vitesseInconnueGardeLEtat() {
        assertEquals(Saisie.Voix, ReglesVitesse.saisie(Saisie.Voix, null))
        assertEquals(Saisie.Clavier, ReglesVitesse.saisie(Saisie.Clavier, null))
        assertEquals(Saisie.Voix, ReglesVitesse.saisie(Saisie.Voix, Double.NaN))
    }

    @Test fun leTelephoneTapeToujours() {
        assertEquals(Saisie.Clavier, ReglesVitesse.saisiePourGabarit(Gabarit.Telephone, Saisie.Voix, 90.0))
        assertEquals(Saisie.Voix, ReglesVitesse.saisiePourGabarit(Gabarit.Autoradio, Saisie.Clavier, 90.0))
    }
}

class ChampTest {
    @Test fun motDePasseCoupeTout() {
        val r = Securite.regles(Champ(motDePasse = true))
        assertFalse(r.suggestions)
        assertFalse(r.apprentissage)
        assertFalse(r.emojisProposes)
        assertFalse(r.dictee)
        assertFalse(r.pressePapier)
        assertTrue("l'œil se ferme", r.oeilFerme)
    }

    @Test fun motDePasseNumeriqueGardeLePave() {
        val r = Securite.regles(Champ(motDePasse = true, numerique = true))
        assertTrue(r.paveNumerique)
        assertFalse(r.dictee)
    }

    @Test fun champNormalToutPermis() {
        val r = Securite.regles(Champ())
        assertTrue(r.suggestions && r.apprentissage && r.emojisProposes && r.dictee && r.pressePapier)
        assertTrue(r.oeilOuvert)
    }

    @Test fun nePasApprendreGardeLaFrappeMaisNApprendRien() {
        val r = Securite.regles(Champ(pasDApprentissage = true))
        assertFalse(r.apprentissage)
        assertFalse(r.suggestions)
        assertTrue("on peut toujours dicter et proposer des émojis", r.dictee && r.emojisProposes)
        assertTrue(r.oeilOuvert)
    }
}

class DispositionsTest {
    @Test fun autoradioAParDefautBEnReglage() {
        assertEquals(Disposition.AutoradioA, Dispositions.choisir(Gabarit.Autoradio, ReglagesClavier()))
        assertEquals(Disposition.AutoradioB, Dispositions.choisir(Gabarit.Autoradio, ReglagesClavier(autoradio = DispoAutoradio.B)))
        assertTrue(Dispositions.colonneIgorVisible(Disposition.AutoradioB))
        assertFalse(Dispositions.colonneIgorVisible(Disposition.AutoradioA))
    }

    @Test fun foldOuvertCoupeEnDeuxParDefaut() {
        assertEquals(Disposition.FoldCoupe, Dispositions.choisir(Gabarit.FoldOuvert, ReglagesClavier(), Posture.Plat))
        assertEquals(Disposition.FoldPleineLargeur, Dispositions.choisir(Gabarit.FoldOuvert, ReglagesClavier(fold = DispoFold.PleineLargeur), Posture.Plat))
        assertEquals(Disposition.FoldFlottant, Dispositions.choisir(Gabarit.FoldOuvert, ReglagesClavier(fold = DispoFold.Flottant), Posture.Plat))
    }

    @Test fun modeTableSeulementSiLaPostureEstDetectable() {
        // Demi-plié détecté + réglage auto : mode table.
        assertEquals(Disposition.FoldTable, Dispositions.choisir(Gabarit.FoldOuvert, ReglagesClavier(), Posture.DemiPlie))
        // Posture inconnue : on garde le choix manuel (a par défaut), jamais le mode table imposé.
        assertEquals(Disposition.FoldCoupe, Dispositions.choisir(Gabarit.FoldOuvert, ReglagesClavier(), posture = null))
        // Auto désactivé : même demi-plié, on garde le réglage.
        assertEquals(Disposition.FoldCoupe, Dispositions.choisir(Gabarit.FoldOuvert, ReglagesClavier(modeTableAuto = false), Posture.DemiPlie))
    }

    @Test fun foldFermeEtTelephoneClassique() {
        assertEquals(Disposition.Telephone, Dispositions.choisir(Gabarit.FoldFerme, ReglagesClavier()))
        assertEquals(Disposition.Telephone, Dispositions.choisir(Gabarit.Telephone, ReglagesClavier()))
    }
}

class DicteeTest {
    @Test fun bornesDeLaDictee() {
        assertEquals(BornesDictee.Verdict.Ok, BornesDictee.verifie(2.0, 100_000))
        assertEquals(BornesDictee.Verdict.Vide, BornesDictee.verifie(0.1, 100))
        assertEquals(BornesDictee.Verdict.Vide, BornesDictee.verifie(2.0, 0))
        assertEquals(BornesDictee.Verdict.TropLong, BornesDictee.verifie(40.0, 100_000))
        assertEquals(BornesDictee.Verdict.TropGros, BornesDictee.verifie(2.0, BornesDictee.MAX_OCTETS + 1))
    }

    @Test fun quandArreterDEnregistrer() {
        assertFalse(BornesDictee.doitArreter(10.0, 1000))
        assertTrue(BornesDictee.doitArreter(30.0, 1000))
        assertTrue(BornesDictee.doitArreter(2.0, BornesDictee.MAX_OCTETS))
    }
}

class RepliTest {
    @Test fun leRepliEstToujoursOffert() {
        for (e in EtatClavierVisible.entries) {
            assertTrue("repli manquant dans l'état $e", Repli.offreReplisClavierSysteme(e))
        }
    }
}
