package work.igor.telephone.voiture

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.voiture.ArretStation
import work.igor.commun.voiture.PleinNote
import work.igor.commun.voiture.Pompe
import work.igor.commun.voiture.StationPlein
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Mesure
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Pids
import work.igor.voiture.ecrans.ReponsePlein

/** Croquis 242, A : proposé au redémarrage, jamais noté sans « Noter ». Données inventées. */
@OptIn(ExperimentalCoroutinesApi::class)
class PleinAutoradioTest {
    private var arret: String? = null
    private var poche: String? = null
    private val notes = ArrayList<GesteAutoradio.Plein>()
    private var pompe: Pompe? = Pompe(10_000_000, true, 84_500, 45.8, null, null)
    private var stations: List<Result<StationPlein?>> = listOf(Result.success(StationPlein("Les Tilleuls", 1.689)))

    private fun TestScope.objet() = PleinAutoradio(
        ArretStation({ arret }, { arret = it }), backgroundScope, { pompe }, { stations.first().also { if (stations.size > 1) stations = stations.drop(1) } },
        { "Gazole" }, { 84_512 }, { true }, { notes += it }, { poche = it }, { poche },
    )
    private fun etat(regime: Double?, t: Long) = EtatVoiture.ARRET.copy(
        mesures = regime?.let { mapOf(Pids.REGIME to Mesure(Pids.REGIME, it, t), Pids.VITESSE to Mesure(Pids.VITESSE, 0.0, t)) }.orEmpty(),
        position = PositionVoiture(SourceGps.Usb, 48.0, 2.0, t, null),
    )
    /** Le contact coupé, l'autoradio éteint, puis tout redémarre. */
    private fun TestScope.redemarre(): PleinAutoradio {
        objet().tic(etat(800.0, 1_000), 1_000)
        return objet().also { it.reprend(); it.tic(etat(800.0, 400_000), 400_000); runCurrent() }
    }

    @Test fun `note du telephone pendant les huit secondes, rien ne part`() = runTest {
        val o = redemarre()
        o.reponse(ReponsePlein.Noter); runCurrent()
        pompe = pompe!!.copy(note = PleinNote(46.0, 77.7, 9_990_000))
        advanceTimeBy(9_000); runCurrent()
        assertTrue(notes.isEmpty()); assertNull(poche); assertNull(o.carte.value)
    }

    @Test fun `propose puis note apres huit secondes`() = runTest {
        val o = redemarre()
        assertEquals(46.0, o.carte.value!!.litres, 0.0)
        o.reponse(ReponsePlein.Plus); o.reponse(ReponsePlein.Noter); runCurrent()
        assertTrue(o.carte.value!!.note); assertTrue(notes.isEmpty()); assertTrue(poche != null)
        advanceTimeBy(8_100)
        assertEquals(listOf(GesteAutoradio.Plein(47.0, 1.689, 84_512)), notes)
        assertNull(o.carte.value); assertNull(poche)
    }

    @Test fun `annuler, ignorer et le temps ne notent rien`() = runTest {
        val o = redemarre()
        o.reponse(ReponsePlein.Noter); o.reponse(ReponsePlein.Annuler); advanceTimeBy(20_000)
        assertTrue(notes.isEmpty()); assertNull(poche); assertNull(o.carte.value)
        val p = redemarre(); p.reponse(ReponsePlein.Ignorer); assertNull(p.carte.value)
        val q = redemarre(); advanceTimeBy(PleinAutoradio.CARTE_MS + 1); assertNull(q.carte.value); assertTrue(notes.isEmpty())
    }

    @Test fun `coupe pendant les huit secondes, il part au demarrage suivant, une fois`() = runTest {
        redemarre().reponse(ReponsePlein.Noter)
        objet().reprend(); objet().reprend()
        assertEquals(1, notes.size)
    }

    @Test fun `le montant paye donne les litres`() = runTest {
        pompe = pompe!!.copy(montant = 77.7)
        assertEquals(46.0, redemarre().carte.value!!.litres, 0.0)
    }

    @Test fun `deja note, trop peu brule ou aucune station - rien`() = runTest {
        pompe = pompe!!.copy(note = PleinNote(46.0, 77.7, 9_900_000)); assertNull(redemarre().carte.value)
        pompe = pompe!!.copy(note = null, litres = 2.0); assertNull(redemarre().carte.value)
        pompe = null; stations = listOf(Result.success(null)); assertNull(redemarre().carte.value)
    }

    @Test fun `sans reseau au demarrage, un second essai`() = runTest {
        stations = listOf(Result.failure(IllegalStateException()), Result.success(StationPlein("Les Tilleuls", null))); pompe = null
        val o = redemarre(); assertNull(o.carte.value)
        advanceTimeBy(15_100)
        assertEquals(PleinAutoradio.LITRES_DEFAUT, o.carte.value!!.litres, 0.0); assertNull(o.carte.value!!.total)
    }

    @Test fun `les lignes d'un ticket se recollent`() {
        val l = listOf(TicketPhoto.Morceau(400, 101f, 20, "77,69"), TicketPhoto.Morceau(10, 100f, 20, "TOTAL"), TicketPhoto.Morceau(10, 140f, 20, "TVA"))
        assertEquals("TOTAL  77,69\nTVA", TicketPhoto.rangees(l))
    }
}
