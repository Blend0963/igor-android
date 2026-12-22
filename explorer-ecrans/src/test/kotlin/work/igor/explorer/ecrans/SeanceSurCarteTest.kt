package work.igor.explorer.ecrans

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.ListeSeances
import work.igor.commun.montre.Materiel
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.SeanceResume
import work.igor.commun.montre.Territoire
import work.igor.commun.sport.MarqueProposee
import work.igor.commun.sport.ProduitTrouve
import work.igor.commun.sport.SortePortion
import work.igor.commun.sport.SportPourAppli
import work.igor.commun.sport.Survol
import work.igor.connect.contrat.Flux
import work.igor.connect.contrat.Seance
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.etat.Touche
import work.igor.explorer.ecrans.sport.appli.DessinSeance
import work.igor.explorer.ecrans.sport.appli.EtatAppliSport
import work.igor.explorer.ecrans.sport.appli.MoteurAppliSport

/**
 * La séance sur la même carte (croquis 164, planche C) : bornes selon le zoom, portion allumée puis tracé entier, la
 * relecture qui avance avec l'horloge à la vitesse choisie.
 */
class SeanceSurCarteTest {
    // 140 points tous les 0,001° de latitude (≈ 111 m) et 30 s : ≈ 15,5 km.
    private val n = 140
    private val flux = Flux(t = (0 until n).map { it * 30 }, lat = (0 until n).map { 45.0 + it * 0.001 }, lon = (0 until n).map { 6.0 },
        alt = (0 until n).map { 1000.0 + it * 2 })
    private val resume = SeanceResume(id = "s1", sport = "trail", debut = 1_000L, dureeS = 30 * (n - 1), distanceM = 15_500.0)

    private class Faux(private val d: (String) -> SeanceDetail) : SportPourAppli {
        override suspend fun seances(avant: Long?, n: Int) = ListeSeances(emptyList())
        override suspend fun seance(id: String) = d(id)
        override suspend fun casier() = emptyList<ObjetCasier>()
        override suspend fun materiel() = emptyList<Materiel>()
        override suspend fun ecrisMateriel(l: List<Materiel>) {}
        override suspend fun collection() = CollectionSommets(emptyList(), 0, 0, 0, false, null)
        override suspend fun territoire(): Territoire? = null
        override suspend fun ecrisObjectif(n: Int?) {}
        override suspend fun logo(marque: String): ByteArray? = null
        override suspend fun marques(debut: String) = emptyList<MarqueProposee>()
        override suspend fun produit(code: String): ProduitTrouve? = null
    }

    private val avant = work.igor.explorer.ecrans.carte.CameraCarte(PointGeo(46.0, 5.0), 9.0, 0.0, 0.0)

    /** L'horloge des essais : le temps n'avance que quand l'essai le dit. */
    private var maintenant = 0L

    private suspend fun ouverte(reduites: Boolean = false): Triple<EtatAppliSport, MoteurAppliSport, CarteFactice> {
        val e = EtatAppliSport()
        val c = CarteFactice()
        c.camera = avant
        c.reduites = reduites
        val m = MoteurAppliSport(e, Faux { id -> SeanceDetail(Seance(id = id, sport = "trail", debut = 1_000L, dureeS = resume.dureeS, flux = flux), resume) }, c) { maintenant }
        m.ouvre(resume)
        return Triple(e, m, c)
    }

    private fun bornes(c: CarteFactice) = c.points[Couche.SEANCE].orEmpty().mapNotNull { DessinSeance.kmDeBorne(it.id) }

    @Test fun lesBornesSuiventLeZoom() = runTest {
        val (e, m, c) = ouverte()
        assertNotNull(e.carteSeance.value)
        m.redessine(10.0)
        assertEquals(listOf(5, 10, 15), bornes(c))
        m.redessine(14.0)
        assertEquals((1..15).toList(), bornes(c))
        // Le numéro est écrit dans la borne.
        assertEquals("3", c.points[Couche.SEANCE]!!.first { it.id == "borne-3" }.insigne)
    }

    @Test fun unePortionToucheeSAllumeEtLaCameraGlisseJusquaElle() = runTest {
        val (e, m, c) = ouverte()
        val s = e.carteSeance.value!!
        val km3 = s.portions.first { it.sorte == SortePortion.Kilometre && it.titre == "Kilomètre 3" }
        m.choisisPortion(km3)
        val l = c.lignes[Couche.SEANCE]!!
        assertEquals(2, l.size)
        // Le tracé entier pâlit, la portion est dessus, vive.
        assertEquals(DessinSeance.PALE, l[0].couleur)
        assertEquals(n, l[0].points.size)
        assertEquals(DessinSeance.VIVE, l[1].couleur)
        assertTrue(l[1].points.all { it.lat in 45.0 + 2000 / 111_195.0 - 1e-4..45.0 + 3000 / 111_195.0 + 1e-4 })
        assertEquals(s.pointsPortion, c.glisse)
        assertEquals(700L, c.dureeGlisse)
        // Toucher ailleurs sur la carte rend le tracé entier.
        assertTrue(m.touche(Touche.Carte(PointGeo(46.0, 7.0))))
        assertNull(s.portionChoisie)
        assertEquals(1, c.lignes[Couche.SEANCE]!!.size)
        assertEquals(MoteurAppliSport.COULEUR, c.lignes[Couche.SEANCE]!!.single().couleur)
    }

    @Test fun uneBorneOuLeProfilTouchesChoisissentLeKilometre() = runTest {
        val (e, m, _) = ouverte()
        val s = e.carteSeance.value!!
        assertTrue(m.touche(Touche.Point(Couche.SEANCE, "borne-4")))
        assertEquals("Kilomètre 4", s.portionChoisie?.titre)
        // Le doigt au milieu du profil (≈ 7,7 km) : le 8e kilomètre.
        m.toucheProfil(0.5)
        assertEquals("Kilomètre 8", s.portionChoisie?.titre)
        assertNotNull(s.repere)
        // Un point d'une autre couche ne regarde pas la séance.
        assertFalse(m.touche(Touche.Point(Couche.DEPARTS, "borne-4")))
    }

    @Test fun laRelectureAvanceAvecLHorlogeALaVitesseChoisie() = runTest {
        val (e, m, c) = ouverte()
        val s = e.carteSeance.value!!
        m.lanceRelecture()
        assertTrue(s.survolActif)
        assertEquals(30, s.vitesseSurvol)
        assertEquals(Survol.VITESSES, listOf(10, 30, 60))
        // 10 s d'écran à ×30 : 300 s de séance, 10 points sur 139.
        m.avanceRelecture(10_000)
        val a30 = s.avanceSurvol
        assertEquals(10.0 / 139, a30, 0.01)
        assertNotNull(c.cameraPosee)
        assertTrue(c.points[Couche.SEANCE]!!.any { it.id == DessinSeance.ID_RELECTURE })
        s.vitesseSurvol = 60
        m.avanceRelecture(10_000)
        assertEquals(a30 + 20.0 / 139, s.avanceSurvol, 0.01)
        m.arreteRelecture()
        assertFalse(s.survolActif)
        assertFalse(c.points[Couche.SEANCE]!!.any { it.id == DessinSeance.ID_RELECTURE })
    }

    @Test fun recentrerEtFermerLaSeance() = runTest {
        val (e, m, c) = ouverte()
        m.recentreTrace()
        assertEquals(n, c.glisse.size)
        m.efface()
        assertNull(e.carteSeance.value)
        assertTrue(c.points[Couche.SEANCE]!!.isEmpty())
        assertTrue(c.lignes[Couche.SEANCE]!!.isEmpty())
    }

    @Test fun laSeanceSOuvreEnGlissantEtSeFermeSurLaVueDAvant() = runTest {
        val (_, m, c) = ouverte()
        // Plus de saut (cadreTrace) : un glissement de 900 ms jusqu'au tracé.
        assertFalse(c.journal.any { it.startsWith("cadreTrace") })
        assertEquals(n, c.glisse.size)
        assertEquals(900L, c.dureeGlisse)
        // Le volet change de cran (le glissement de l'ouverture fini) : la carte suit au même pas que lui (250 ms).
        maintenant += 1_000
        m.recadre()
        assertEquals(250L, c.dureeGlisse)
        // Fermée : la caméra revient où elle était, par le même mouvement.
        m.efface()
        assertEquals(avant to work.igor.commun.explorer.AnimationCarte(900, vol = false), c.rendue)
        // Une seule fois.
        c.oublieRendue()
        m.efface()
        assertNull(c.rendue)
    }

    @Test fun animationsReduitesGlissementsCourtsVoletImmediat() = runTest {
        val (e, m, c) = ouverte(reduites = true)
        assertEquals(200L, c.dureeGlisse)
        maintenant += 1_000
        m.recadre()
        assertEquals(0L, c.dureeGlisse)
        m.choisisPortion(e.carteSeance.value!!.portions.first { it.sorte == SortePortion.Kilometre })
        assertEquals(200L, c.dureeGlisse)
        m.efface()
        assertEquals(avant to work.igor.commun.explorer.AnimationCarte(200, vol = false), c.rendue)
    }

    @Test fun leVoletQuiChangeAOuvertureNeCoupePasLeGlissementDeLOuverture() = runTest {
        val (e, m, c) = ouverte()
        assertEquals(900L, c.dureeGlisse)
        // L'ouverture remet le volet en bas : l'écran donne ses nouvelles marges 100 ms après, et recadre.
        maintenant += 100
        val basses = work.igor.commun.explorer.MargesCadre(96, 0, 300, 0)
        e.margesSeance.value = basses
        m.recadre()
        // Le glissement de l'ouverture continue jusqu'au même instant, dans la nouvelle place (pas 250 ms qui le coupent).
        assertEquals(800L, c.dureeGlisse)
        assertEquals(basses, c.margesCadre)
        assertEquals(n, c.glisse.size)
    }

    @Test fun unePortionChoisieResteCadreeQuandLeVoletChange() = runTest {
        val (e, m, c) = ouverte()
        val s = e.carteSeance.value!!
        m.choisisPortion(s.portions.first { it.sorte == SortePortion.Kilometre && it.titre == "Kilomètre 3" })
        maintenant += 1_000
        m.recadre()
        assertEquals(s.pointsPortion, c.glisse)
        assertEquals(250L, c.dureeGlisse)
        // La portion éteinte : le tracé entier.
        m.choisisPortion(null)
        m.recadre()
        assertEquals(n, c.glisse.size)
    }

    @Test fun laRelectureNeRecalculePasLesBornesAChaqueImage() = runTest {
        val (e, m, c) = ouverte()
        m.redessine(14.0)
        m.lanceRelecture()
        val avantImage = c.points[Couche.SEANCE]!!.filter { it.id != DessinSeance.ID_RELECTURE }
        m.avanceRelecture(1_000)
        val apres = c.points[Couche.SEANCE]!!.filter { it.id != DessinSeance.ID_RELECTURE }
        // Les mêmes bornes, le même objet : seule la pastille de la relecture est refaite.
        assertTrue(avantImage.zip(apres).all { (a, b) -> a === b })
        assertEquals(avantImage.size, apres.size)
        assertNotNull(e.carteSeance.value)
    }
}
