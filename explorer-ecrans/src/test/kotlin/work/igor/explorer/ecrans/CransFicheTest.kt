package work.igor.explorer.ecrans

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.explorer.MargesCadre
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.SeanceResume
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.sport.appli.CranFiche
import work.igor.explorer.ecrans.sport.appli.CransFiche
import work.igor.explorer.ecrans.sport.appli.EtatAppliSport
import work.igor.explorer.ecrans.sport.appli.MoteurAppliSport

/** Le volet d'une séance et ses crans (croquis 164, planche B). Hauteurs en dp. */
class CransFicheTest {
    private val h = CransFiche.hauteurs(800f)

    @Test fun `les crans d'un telephone`() {
        assertEquals(listOf(64f, 150f, 440f, 688f), CranFiche.entries.map { CransFiche.hauteur(it, 800f) })
    }

    @Test fun `sur un ecran bas les crans restent dans l'ordre`() {
        assertEquals(listOf(64f, 138f, 138f, 138f), CransFiche.hauteurs(250f))
    }

    @Test fun `au lacher sans elan le cran le plus proche`() {
        assertEquals(CranFiche.BARRE, CransFiche.auLacher(90f, 0f, h))
        assertEquals(CranFiche.BASSE, CransFiche.auLacher(250f, 100f, h))
        assertEquals(CranFiche.MOYENNE, CransFiche.auLacher(400f, -100f, h))
        assertEquals(CranFiche.HAUTE, CransFiche.auLacher(600f, 0f, h))
    }

    @Test fun `un elan va au cran suivant dans son sens`() {
        // Vitesse négative : le doigt remonte.
        assertEquals(CranFiche.MOYENNE, CransFiche.auLacher(170f, -900f, h))
        assertEquals(CranFiche.BASSE, CransFiche.auLacher(420f, 900f, h))
        assertEquals(CranFiche.HAUTE, CransFiche.auLacher(688f, -900f, h))
        assertEquals(CranFiche.BARRE, CransFiche.auLacher(64f, 900f, h))
    }

    @Test fun `les marges suivent le cran`() {
        assertEquals(MargesCadre(120, 32, 174, 32), CransFiche.marges(CranFiche.BASSE, 800, large = false))
        assertEquals(MargesCadre(120, 32, 464, 32), CransFiche.marges(CranFiche.MOYENNE, 800, large = false))
        assertEquals(MargesCadre(120, 32, 88, 32), CransFiche.marges(CranFiche.BARRE, 800, large = false))
    }

    @Test fun `sur un ecran large la fiche est a droite les marges ne bougent pas`() {
        for (c in CranFiche.entries) assertEquals(MargesCadre(120, 40, 48, 40), CransFiche.marges(c, 600, large = true))
    }

    private val trace = listOf(PointGeo(45.0, 5.0), PointGeo(45.01, 5.01))
    private val seance = SeanceResume("s1", "trail", 0L, 600, 1000.0, 10.0, 10.0, 100, 120, 150, apercu = trace)

    @Test fun `une seance s'ouvre en position basse`() = runBlocking {
        val etat = EtatAppliSport()
        etat.cranSeance.value = CranFiche.HAUTE
        MoteurAppliSport(etat, null, CarteFactice()).ouvre(seance)
        assertEquals(CranFiche.BASSE, etat.cranSeance.value)
    }

    @Test fun `au changement de cran le trace est recadre avec les nouvelles marges`() = runBlocking {
        val etat = EtatAppliSport()
        val carte = CarteFactice()
        val moteur = MoteurAppliSport(etat, null, carte)
        moteur.ouvre(seance)
        etat.margesSeance.value = CransFiche.marges(CranFiche.MOYENNE, 800, large = false)
        moteur.recadre()
        assertEquals(etat.margesSeance.value, carte.margesCadre)
    }
}
