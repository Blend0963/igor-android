package work.igor.telephone.voiture

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.DestinationTrame
import work.igor.voiture.EtatVoiture
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps
import work.igor.voiture.trajet.PasReprise
import work.igor.voiture.trajet.QuestionReprise

/** L'hôte de la reprise sur l'autoradio : la maison, la position, le guidage, la phrase dite. */
class RepriseAutoradioTest {
    private fun zone(id: String, lat: Double, lon: Double) =
        EntityState(id, "zoning", JsonObject(mapOf("latitude" to JsonPrimitive(lat), "longitude" to JsonPrimitive(lon), "radius" to JsonPrimitive(100))))

    @Test fun `la maison est la zone home du site, gardee et relue telle quelle`() {
        val m = RepriseAutoradio.maison(listOf(zone("zone.travail", 1.0, 2.0), zone("zone.home", 45.5, 4.75)))
        assertEquals(PointGeo(45.5, 4.75), m)
        assertEquals(m, RepriseAutoradio.litMaison(RepriseAutoradio.ecritMaison(m)))
        assertNull(RepriseAutoradio.maison(listOf(zone("zone.travail", 1.0, 2.0))))
        assertNull(RepriseAutoradio.litMaison("95|4")); assertNull(RepriseAutoradio.litMaison("abc")); assertNull(RepriseAutoradio.litMaison(null))
    }

    @Test fun `seule une position fraiche compte`() {
        val e = EtatVoiture.ARRET.copy(position = PositionVoiture(SourceGps.Telephone, 45.0, 5.0, 100_000, null))
        assertEquals(PointGeo(45.0, 5.0), RepriseAutoradio.position(e, 105_000))
        assertNull(RepriseAutoradio.position(e, 111_000))
        assertNull(RepriseAutoradio.position(EtatVoiture.ARRET, 0))
    }

    @Test fun `le guidage du moment`() {
        val g = RepriseAutoradio.guidage(DestinationTrame("Lyon", 45.76, 4.84), arrivee = false)
        assertTrue(g.actif); assertEquals("Lyon", g.nom); assertEquals(PointGeo(45.76, 4.84), g.destination)
        assertFalse(RepriseAutoradio.guidage(null, false).actif)
    }

    @Test fun `la question est dite une fois, jamais en muet ni pendant un appel`() {
        val p = PasReprise(null, QuestionReprise(52, 214.0, "Lyon"), direQuestion = true)
        assertEquals("Reprendre le trajet vers Lyon ?", RepriseAutoradio.phrase(p, ModeVoix.TOUT, appel = false))
        assertEquals("Reprendre le trajet vers Lyon ?", RepriseAutoradio.phrase(p, ModeVoix.ALERTES, appel = false))
        assertNull(RepriseAutoradio.phrase(p, ModeVoix.MUET, appel = false))
        assertNull(RepriseAutoradio.phrase(p, ModeVoix.TOUT, appel = true))
        assertNull(RepriseAutoradio.phrase(p.copy(direQuestion = false), ModeVoix.TOUT, appel = false))
    }

    /** Retour du 20 décembre 2026 : le bouton Maison de l'autoradio restait grisé, la maison ne lui était jamais donnée. */
    @Test fun `the home button gets the home zone`() {
        assertEquals(work.igor.voiture.guidage.Favori("Maison", 48.9, 2.3), RepriseAutoradio.favoriMaison(PointGeo(48.9, 2.3)))
        assertEquals(null, RepriseAutoradio.favoriMaison(null))
    }

    /** Retour du 23 décembre 2026 : une seule lecture ratée laissait « Maison » grisé pendant une demi-heure. */
    @Test fun `la maison pas encore donnee est redemandee au bout d'une minute, sinon au bout de trente`() {
        val t = 10_000_000L
        // Jamais demandée : tout de suite.
        assertTrue(RepriseAutoradio.relireMaison(t, essaiA = 0, donnee = false))
        // La dernière lecture a échoué, ou n'a pas donné la maison : une minute, pas moins.
        assertFalse(RepriseAutoradio.relireMaison(t + 59_000, essaiA = t, donnee = false))
        assertTrue(RepriseAutoradio.relireMaison(t + 60_000, essaiA = t, donnee = false))
        // La dernière lecture l'a donnée : trente minutes.
        assertFalse(RepriseAutoradio.relireMaison(t + 29 * 60_000L, essaiA = t, donnee = true))
        assertTrue(RepriseAutoradio.relireMaison(t + 30 * 60_000L, essaiA = t, donnee = true))
        // L'horloge de l'autoradio a reculé : on relit.
        assertTrue(RepriseAutoradio.relireMaison(t - 1, essaiA = t, donnee = true))
    }

    @Test fun `une lecture sans la maison garde la derniere connue`() {
        val connue = PointGeo(45.5, 4.75)
        assertEquals(connue, RepriseAutoradio.maisonGardee(connue, null))
        assertEquals(connue, RepriseAutoradio.maisonGardee(connue, emptyList()))
        assertEquals(connue, RepriseAutoradio.maisonGardee(connue, listOf(zone("zone.travail", 1.0, 2.0))))
        assertEquals(PointGeo(46.0, 5.0), RepriseAutoradio.maisonGardee(connue, listOf(zone("zone.home", 46.0, 5.0))))
        assertNull(RepriseAutoradio.maisonGardee(null, emptyList()))
    }
}
