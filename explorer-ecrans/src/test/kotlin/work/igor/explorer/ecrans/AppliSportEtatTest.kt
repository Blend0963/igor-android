package work.igor.explorer.ecrans

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.ListeSeances
import work.igor.commun.montre.Materiel
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.PlaceCasier
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.SeanceResume
import work.igor.commun.montre.Territoire
import work.igor.commun.sport.MarqueProposee
import work.igor.commun.sport.ProduitTrouve
import work.igor.commun.sport.OngletSport
import work.igor.commun.sport.SportPourAppli
import work.igor.connect.contrat.Flux
import work.igor.connect.contrat.Seance
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.sport.appli.EtatAppliSport
import work.igor.explorer.ecrans.sport.appli.MoteurAppliSport

/** Igor Sport, l'application (croquis 149) : séances, survol une fois par minute, casier, objectif. */
class AppliSportEtatTest {
    private val n = 40
    private val flux = Flux(t = (0 until n).toList(), lat = (0 until n).map { 45.0 + it * 0.001 }, lon = (0 until n).map { 6.0 + it * 0.0005 },
        alt = (0 until n).map { 1000.0 + it * 20 })
    private val resume = SeanceResume(id = "s1", sport = "trail", debut = 1_000L, dureeS = 3600, distanceM = 9000.0)

    private inner class Faux(var panne: Boolean = false) : SportPourAppli {
        var ecrit: List<Materiel>? = null
        var objectif: Int? = -1
        var seancePanne = false
        override suspend fun seances(avant: Long?, n: Int) = if (panne) error("hors ligne") else ListeSeances(listOf(resume))
        override suspend fun seance(id: String) = if (seancePanne) error("hors ligne") else SeanceDetail(Seance(id = id, sport = "trail", debut = 1_000L, dureeS = 3600, flux = flux), resume)
        override suspend fun casier() = emptyList<ObjetCasier>()
        override suspend fun materiel() = emptyList<Materiel>()
        override suspend fun ecrisMateriel(l: List<Materiel>) { ecrit = l }
        override suspend fun collection() = CollectionSommets(emptyList(), 0, 0, 0, false, objectif?.takeIf { it > 0 })
        override suspend fun territoire(): Territoire? = null
        override suspend fun ecrisObjectif(n: Int?) { objectif = n }
        override suspend fun logo(marque: String): ByteArray? = null
        override suspend fun marques(debut: String) = listOf(MarqueProposee("Salomon", null))
        override suspend fun produit(code: String): ProduitTrouve? = null
        override suspend fun mot(seance: String) = work.igor.commun.montre.MotIgor("Belle sortie.", listOf("montre"), null)
        override suspend fun gain(seance: String) = work.igor.commun.montre.GainTerritoire(3, 0.3)
    }

    @Test fun chargeLesSeancesOuDitQueLeCoeurNeRepondPas() = runTest {
        val e = EtatAppliSport()
        MoteurAppliSport(e, Faux(), CarteFactice()).charge()
        assertEquals(listOf("s1"), e.seances.value?.map { it.id })
        assertNull(e.avis.value)
        val e2 = EtatAppliSport()
        MoteurAppliSport(e2, Faux(panne = true), CarteFactice()).charge()
        assertNull(e2.seances.value)
        assertNotNull(e2.avis.value)
        val e3 = EtatAppliSport()
        MoteurAppliSport(e3, null, null).charge()
        assertTrue(e3.avis.value!!.contains("appairer"))
    }

    @Test fun seanceToucheeDessineEtSurvoleUneFoisParMinute() = runTest {
        var t = 0L
        val e = EtatAppliSport { t }
        val c = CarteFactice()
        val m = MoteurAppliSport(e, Faux(), c)
        m.ouvre(resume)
        assertEquals(1, c.lignes[Couche.SEANCE]?.size)
        assertEquals(n, c.lignes[Couche.SEANCE]!!.first().points.size)
        assertEquals(1, c.survols)
        assertTrue(e.survol.value)
        assertEquals(n, e.ouverte.value?.points?.size)
        // Revenu sur le même tracé dans la minute : pas de second survol, le tracé cadré.
        t = 30_000L
        m.ouvre(resume)
        assertEquals(1, c.survols)
        assertTrue(c.journal.last().startsWith("cadre"))
        t = 120_000L
        m.ouvre(resume)
        assertEquals(2, c.survols)
        // « Passer › » : posé au départ (vue du pied), survol fini.
        m.passe()
        assertFalse(e.survol.value)
        assertNotNull(c.pied)
        m.efface()
        assertTrue(c.lignes[Couche.SEANCE]!!.isEmpty())
        assertNull(e.ouverte.value)
    }

    @Test fun uneSeanceToucheeSurLaCarteOuvreSaFiche() = runTest {
        val e = EtatAppliSport()
        val m = MoteurAppliSport(e, Faux(), CarteFactice())
        // Pas encore chargée : relue au cœur par son identifiant.
        assertTrue(m.ouvreId("s1"))
        assertEquals(OngletSport.SEANCES, e.onglet.value)
        assertEquals("s1", e.ouverte.value?.resume?.id)
        // Sans cœur : rien ne s'ouvre.
        val e2 = EtatAppliSport()
        assertFalse(MoteurAppliSport(e2, Faux(panne = true).also { it.seancePanne = true }, null).ouvreId("s9"))
        assertNull(e2.ouverte.value)
    }

    @Test fun objectifEtCasier() = runTest {
        val e = EtatAppliSport()
        val f = Faux()
        val m = MoteurAppliSport(e, f, null)
        assertTrue(m.objectif(50))
        assertEquals(50, e.collection.value?.objectif)
        val objet = Materiel("m-1", "Speedgoat 5", Categorie.Course, 0, null, false, "Hoka", PlaceCasier.PIEDS)
        assertNull(m.ajoute(objet))
        assertEquals(listOf(objet), f.ecrit)
        e.materiel.value = List(Materiel.MAX) { objet.copy(id = "m$it") }
        assertTrue(m.ajoute(objet)!!.contains("plein"))
    }

    @Test fun leMotEtLeTerritoireArriventSurLaSeance() = runTest {
        val e = EtatAppliSport()
        val m = MoteurAppliSport(e, Faux(), null)
        m.ouvre(resume)
        assertEquals("Belle sortie.", e.ouverte.value?.mot?.texte)
        assertEquals(3, e.ouverte.value?.gain?.nouvelles)
    }
}
