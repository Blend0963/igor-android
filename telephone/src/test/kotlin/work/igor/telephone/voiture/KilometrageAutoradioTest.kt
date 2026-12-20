package work.igor.telephone.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.envoi.Carburant
import work.igor.voiture.envoi.Carnet
import work.igor.voiture.envoi.Echeance
import work.igor.voiture.envoi.EtatEcheance
import work.igor.voiture.trajet.KmVu
import work.igor.voiture.ecrans.EtatEcheance as EtatVu

/** Le kilométrage vivant montré par le carnet de l'autoradio, et le recalage aiguillé vers la file. Chiffres inventés. */
class KilometrageAutoradioTest {
    private val carnet = Carnet(
        a = 1, km = 10_000.0,
        echeances = listOf(
            Echeance("Vidange", 1_500.0, null, EtatEcheance.Ok), Echeance("Filtre", 20.0, null, EtatEcheance.Bientot),
            Echeance("CT", null, 100.0, EtatEcheance.Ok), Echeance("Courroie", 5_000.0, 10.0, EtatEcheance.Bientot),
        ),
        carburant = Carburant(null, emptyList(), emptyList()), dernierTrajet = null, gestes = emptyList(), recalage = true,
    )

    @Test fun `the km shown is the live one, and each remaining km goes down with the distance driven since the reading`() {
        val vu = Conversions.carnet(carnet, 1, KmVu(10_512.4, 512.4, null))
        assertEquals(10_512, vu.km)
        assertEquals(512, vu.roule)
        assertTrue(vu.recalage)
        assertEquals(listOf(988, -492, null, 4_488), vu.echeances.map { it.resteKm })
        // L'état ne fait que s'aggraver : 988 km devient « bientôt », −492 « dépassée » ; les jours restent ceux de la maison.
        assertEquals(listOf(EtatVu.Bientot, EtatVu.Depasse, EtatVu.Ok, EtatVu.Bientot), vu.echeances.map { it.etat })
    }

    @Test fun `without a live count the logbook is shown as the house gave it`() {
        val vu = Conversions.carnet(carnet, 1, null)
        assertEquals(10_000, vu.km)
        assertEquals(0, vu.roule)
        assertEquals(listOf(1_500, 20, null, 5_000), vu.echeances.map { it.resteKm })
        val sansKm = Conversions.carnet(carnet.copy(km = null), 1, KmVu(null, 7.0, null))
        assertEquals(null, sansKm.km)
        assertEquals(listOf(1_493, 13, null, 4_993), sansKm.echeances.map { it.resteKm })
    }

    @Test fun `a pending recalage is shown`() {
        val vu = Conversions.carnet(carnet, 1, KmVu(12_000.0, 2_000.0, 12_000))
        assertEquals(12_000, vu.recalageEnAttente)
        assertFalse(Conversions.carnet(carnet.copy(recalage = false), 1, null).recalage)
    }

    @Test fun `recaler goes to the queue, paired or not, within bounds only`() {
        val c = Contexte(appaire = false, adaptateurs = emptySet(), adaptateurChoisi = false, connues = emptySet(), rapides = emptySet(), applications = emptySet())
        assertEquals(Suite.Kilometrage(123_456), Aiguillage.suit(GesteAutoradio.RecalerKm(123_456), c))
        assertTrue(Aiguillage.suit(GesteAutoradio.RecalerKm(2_000_001), c) is Suite.SansEffet)
        assertTrue(Aiguillage.suit(GesteAutoradio.RecalerKm(-5), c) is Suite.SansEffet)
    }

    @Test fun `plein goes to the queue within bounds, and the carnet says the house can note it`() {
        val c = Contexte(appaire = false, adaptateurs = emptySet(), adaptateurChoisi = false, connues = emptySet(), rapides = emptySet(), applications = emptySet())
        assertEquals(Suite.Plein(42.5, 1.849, 123_456), Aiguillage.suit(GesteAutoradio.Plein(42.5, 1.849, 123_456), c))
        assertEquals(Suite.Plein(42.5, null, 0), Aiguillage.suit(GesteAutoradio.Plein(42.5, null, 0), c))
        assertTrue(Aiguillage.suit(GesteAutoradio.Plein(0.05, null, 1), c) is Suite.SansEffet)
        assertTrue(Aiguillage.suit(GesteAutoradio.Plein(40.0, 4.5, 1), c) is Suite.SansEffet)
        assertTrue(Aiguillage.suit(GesteAutoradio.Plein(40.0, null, 1_000_000), c) is Suite.SansEffet)
        assertTrue(Conversions.carnet(carnet.copy(plein = true), 1, null).plein)
        assertFalse(Conversions.carnet(carnet, 1, null).plein)
    }
}
