package work.igor.explorer.ecrans

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.DemandeLeLong
import work.igor.commun.explorer.GenreLeLong
import work.igor.commun.explorer.GeoException
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReponseLeLong
import work.igor.explorer.ecrans.etat.EtatSurLeTrajet

/** Croquis 157, planche A : « Sur le trajet » sur le téléphone. */
class SurLeTrajetTest {
    private val route = (0..200).map { PointGeo(48.0 + it * 0.01, 2.0) }
    private var t = 1_000_000L
    private val demandes = mutableListOf<DemandeLeLong>()
    private var panne = false
    private val e = EtatSurLeTrajet(horloge = { t }) { d ->
        demandes += d
        if (panne) throw GeoException(-1, "réseau")
        ReponseLeLong(t, emptyList(), listOf("maison"), degrade = false, tronque = false)
    }

    @Test fun `a l'ouverture une recherche, puis pas plus d'une par minute sans raison`() = runBlocking {
        e.tic(route, route[0], 20.0)
        assertEquals(1, demandes.size)
        assertEquals(listOf(GenreLeLong.CARBURANT), demandes[0].genres)
        t += 30_000; e.tic(route, route[1], 20.0)
        assertEquals(1, demandes.size)
        // 20 km plus loin, mais moins d'une minute : on attend.
        t += 10_000; e.tic(route, route[30], 20.0)
        assertEquals(1, demandes.size)
        t += 20_000; e.tic(route, route[30], 20.0)
        assertEquals(2, demandes.size)
    }

    @Test fun `un nouvel itineraire ou un filtre change relance, un filtre tout de suite`() = runBlocking {
        e.tic(route, route[0], 20.0)
        e.choisisGenre(GenreLeLong.CAFES)
        t += 6_000; e.tic(route, route[0], 20.0)
        assertEquals(2, demandes.size)
        assertEquals(listOf(GenreLeLong.CAFES), demandes[1].genres)
        e.basculeOuvert()
        t += 6_000; e.tic(route, route[0], 20.0)
        assertTrue(demandes[2].ouvertAuPassage)
        val autre = route.drop(1)
        t += 61_000; e.tic(autre, route[0], 20.0)
        assertEquals(4, demandes.size)
    }

    @Test fun `hors ligne le volet dit Recherche indisponible, sans route rien`() = runBlocking {
        e.tic(null, route[0], 0.0)
        assertTrue(demandes.isEmpty())
        assertEquals("Pas de guidage en voiture.", e.note.value)
        panne = true
        e.tic(route, route[0], 0.0)
        assertEquals("Recherche indisponible.", e.note.value)
        assertTrue(e.lieux.value.isEmpty())
        assertFalse(e.enCours.value)
    }

    @Test fun `le carburant ne part qu'avec le genre carburant`() = runBlocking {
        e.choisisCarburant("sp98")
        e.tic(route, route[0], 0.0)
        assertEquals("sp98", demandes[0].carburant)
        e.choisisGenre(GenreLeLong.RESTOS)
        t += 6_000; e.tic(route, route[0], 0.0)
        assertNull(demandes[1].carburant)
    }
}
