package work.igor.explorer.ecrans

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.EquipementSeance
import work.igor.commun.montre.ListeSeances
import work.igor.commun.montre.Materiel
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.PlaceCasier
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.SetMateriel
import work.igor.commun.montre.SourceEquipement
import work.igor.commun.montre.Territoire
import work.igor.commun.sport.MarqueProposee
import work.igor.commun.sport.ProduitTrouve
import work.igor.commun.sport.SportPourAppli
import work.igor.explorer.ecrans.sport.appli.EtatAppliSport
import work.igor.explorer.ecrans.sport.appli.MoteurAppliSport

/** Le casier, partie 2 (20 décembre 2026) : retirer, effacer, sets, équipement d'une séance. */
class CasierSetsEtatTest {
    private val cha = Materiel("cha", "Trail A", Categorie.Course, 0, 800.0, false, "Hoka", PlaceCasier.PIEDS)
    private val sac = cha.copy(id = "sac", nom = "Sac 12 L", place = PlaceCasier.SAC)

    private class Faux(var panne: Boolean = false) : SportPourAppli {
        var materiel = listOf<Materiel>()
        var sets = listOf<SetMateriel>()
        var equipementPose: Triple<String, String?, List<String>?>? = null
        override suspend fun seances(avant: Long?, n: Int) = ListeSeances(emptyList())
        override suspend fun seance(id: String): SeanceDetail = error("inutile")
        override suspend fun casier() = emptyList<ObjetCasier>()
        override suspend fun materiel() = materiel
        override suspend fun ecrisMateriel(l: List<Materiel>) { if (panne) error("hors ligne"); materiel = l }
        override suspend fun collection() = CollectionSommets(emptyList(), 0, 0, 0, false)
        override suspend fun territoire(): Territoire? = null
        override suspend fun ecrisObjectif(n: Int?) {}
        override suspend fun logo(marque: String): ByteArray? = null
        override suspend fun marques(debut: String) = emptyList<MarqueProposee>()
        override suspend fun produit(code: String): ProduitTrouve? = null
        override suspend fun sets() = sets
        override suspend fun ecrisSets(l: List<SetMateriel>) { if (panne) error("hors ligne"); sets = l }
        override suspend fun equipement(seance: String) = EquipementSeance(null, listOf("cha", "sac"), SourceEquipement.PLACES)
        override suspend fun choisisEquipement(seance: String, set: String?, objets: List<String>?): EquipementSeance {
            equipementPose = Triple(seance, set, objets)
            return EquipementSeance(set, objets ?: listOf("cha"), if (objets != null) SourceEquipement.OBJETS else SourceEquipement.SET)
        }
    }

    @Test fun retirerPuisEffacerPourDeBonSortDesSets() = runTest {
        val f = Faux().apply { materiel = listOf(cha, sac); sets = listOf(SetMateriel("trail", "Trail", Categorie.Course, listOf("cha", "sac"), false)) }
        val e = EtatAppliSport()
        val m = MoteurAppliSport(e, f, null)
        m.charge()
        assertEquals(1, e.sets.value.size)
        assertNull(m.retire("cha"))
        assertTrue(f.materiel.first { it.id == "cha" }.retire)
        assertNull(m.effaceObjet("cha"))
        assertEquals(listOf("sac"), f.materiel.map { it.id })
        assertEquals(listOf("sac"), f.sets[0].objets)
        assertEquals(listOf("sac"), e.sets.value[0].objets)
    }

    @Test fun unSetParDefautParSportEtDixAuPlus() = runTest {
        val f = Faux()
        val e = EtatAppliSport()
        val m = MoteurAppliSport(e, f, null)
        assertNull(m.gardeSet(SetMateriel("a", "A", Categorie.Course, listOf("cha"), true)))
        assertNull(m.gardeSet(SetMateriel("b", "B", Categorie.Course, listOf("sac"), true)))
        assertEquals(listOf(false, true), f.sets.map { it.parDefaut })
        for (i in 3..10) m.gardeSet(SetMateriel("s$i", "S$i", Categorie.Velo, emptyList(), false))
        assertEquals(10, f.sets.size)
        assertNotNull(m.gardeSet(SetMateriel("trop", "Trop", Categorie.Velo, emptyList(), false)))
        assertNull(m.effaceSet("a"))
        assertEquals(9, f.sets.size)
    }

    @Test fun coeurMuetRienNestChange() = runTest {
        val f = Faux(panne = true).apply { materiel = listOf(cha) }
        val e = EtatAppliSport()
        val m = MoteurAppliSport(e, f, null)
        m.charge()
        assertNotNull(m.retire("cha"))
        assertEquals(false, e.materiel.value.first().retire)
        assertNotNull(m.gardeSet(SetMateriel("a", "A", Categorie.Course, emptyList(), false)))
        assertTrue(e.sets.value.isEmpty())
    }

    @Test fun equipementDUneSeanceLuEtChoisi() = runTest {
        val f = Faux()
        val m = MoteurAppliSport(EtatAppliSport(), f, null)
        assertEquals(SourceEquipement.PLACES, m.equipement("s1")!!.source)
        assertEquals(SourceEquipement.SET, m.choisisEquipement("s1", "trail", null)!!.source)
        assertEquals(Triple("s1", "trail", null), f.equipementPose)
        assertNull(MoteurAppliSport(EtatAppliSport(), null, null).choisisEquipement("s1", null, null))
    }
}
