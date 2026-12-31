package work.igor.voiture.ecrans.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.GesteTrajet
import work.igor.voiture.ecrans.EtatLien
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Jeu
import work.igor.voiture.ecrans.JeuRoute
import work.igor.voiture.ecrans.JeuRoute.T
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.Milieu

class PiloteRouteTest {
    @Test fun `sans trame, ou allons-nous, ni frise ni vignette`() {
        val r = JeuRoute.route()
        assertEquals(EtatColonne.SansItineraire, r.guidage.etat)
        assertNull(r.frise)
        assertTrue(r.boutons.visible)
        assertNull(r.horsLigne)
    }

    @Test fun `le bouton Maison s'allume des que son adresse est connue, au tour suivant`() {
        val p = PiloteRoute(zone = Jeu.ZONE)
        fun maison(f: work.igor.voiture.guidage.Favori?) = p.tour(EntreeRoute(T, Jeu.LECTURE, maison = f)).vue.boutons.boutons.first { it.nom == "maison" }
        assertFalse(maison(null).actif)
        assertTrue(maison(JeuRoute.MAISON).actif)
    }

    @Test fun `guidee, la colonne guide, la frise et Stop sont la`() {
        val r = JeuRoute.route(JeuRoute.GUIDEE)
        assertEquals(EtatColonne.Guide, r.guidage.etat)
        assertNotNull(r.frise)
        assertTrue(r.boutons.boutons.first { it.nom == "stop" }.actif)
        assertNotNull("le trajet en cours fait la croisière", r.croisiere)
    }

    @Test fun `sans trajet, la limitation lue par l autoradio se montre au meme endroit, celle du telephone passe avant`() {
        val p = PiloteRoute(zone = Jeu.ZONE)
        assertEquals(50, p.tour(EntreeRoute(T, Jeu.LECTURE, limiteHorsTrajet = 50)).vue.guidage.limite)
        assertNull(p.tour(EntreeRoute(T, Jeu.LECTURE)).vue.guidage.limite)
        val g = PiloteRoute(zone = Jeu.ZONE)
        g.guidage(JeuRoute.GUIDEE, T, ModeVoix.TOUT)
        assertEquals(90, g.tour(EntreeRoute(T, Jeu.LECTURE, limiteHorsTrajet = 30)).vue.guidage.limite)
    }

    /** La voix coupée, en excès de vitesse devant un radar : le bip, une fois ; la voix en marche dit déjà le radar. */
    @Test fun `voix coupee, le radar sonne une fois en exces de vitesse`() {
        fun bips(voix: ModeVoix, limite: Int): Int {
            val p = PiloteRoute(zone = Jeu.ZONE)
            return (0..3).count { i ->
                p.guidage(JeuRoute.GUIDEE.copy(seq = 100L + i, a = T + i * 1000, radar = work.igor.commun.guidage.RadarTrame(400 - i * 25, "Radar fixe", limite)), T + i * 1000, voix)
                p.tour(EntreeRoute(T + i * 1000, Jeu.LECTURE, voix = voix)).bip
            }
        }
        assertEquals(1, bips(ModeVoix.MUET, 5))
        assertEquals(0, bips(ModeVoix.MUET, 150))
        assertEquals(0, bips(ModeVoix.TOUT, 5))
        assertEquals(0, bips(ModeVoix.ALERTES, 5))
    }

    @Test fun `la correction des pleins vaut pour tous les litres montres`() {
        fun tour(k: Double) = PiloteRoute(zone = Jeu.ZONE, consommation = work.igor.voiture.conduite.Consommation(correction = k)).tour(EntreeRoute(T, Jeu.LECTURE, prixLitre = 1.7)).vue
        val brut = tour(1.0); val corrige = tour(0.75)
        assertEquals(brut.croisiere!!.litres * 0.75, corrige.croisiere!!.litres, 1e-9)
        assertEquals(brut.croisiere!!.eur!! * 0.75, corrige.croisiere!!.eur!!, 1e-9)
        assertEquals(brut.moyenne!! * 0.75, corrige.moyenne!!, 1e-9)
        assertEquals(corrige.moyenne!!, corrige.croisiere!!.moyenne!!, 1e-9)
        val t = work.igor.voiture.ecrans.Regles.trajet(Jeu.LECTURE, null, Jeu.ZONE, corrige.correction)!!
        assertEquals(corrige.croisiere!!.litres, t.litres!!, 1e-9)
    }

    @Test fun `les itineraires du telephone vont au milieu, le choix part en geste`() {
        val p = PiloteRoute(zone = Jeu.ZONE)
        p.guidage(JeuRoute.ITINERAIRES, T, ModeVoix.TOUT)
        val r = p.tour(EntreeRoute(T, Jeu.LECTURE)).vue
        assertTrue(r.milieu.milieu is Milieu.Itineraires)
        val s = p.geste(GesteAutoradio.Itineraire(1), T)
        assertTrue(s.trajet is GesteTrajet.Choisir)
    }

    @Test fun `un message d'Igor deja vu est ignore, un perime jete`() {
        val p = PiloteRoute(zone = Jeu.ZONE)
        val m = JeuRoute.message("m1", "conseil", "conseil", "Pause conseillée", "Deux heures de route.")
        assertTrue(p.igor(m, T))
        assertFalse(p.igor(m, T))
        val perime = JeuRoute.message("m2", "conseil", "conseil", "Vieux", "")
        assertFalse(p.igor(perime, T + 3_600_000L))
    }

    @Test fun `un encart d'Igor remplace le milieu`() {
        val r = JeuRoute.route(avant = { it.igor(JeuRoute.message("m1", "conseil", "conseil", "Pause conseillée", "Deux heures de route."), T) })
        assertNotNull(r.igor.encart)
    }

    @Test fun `hors ligne, l encart le dit, et non appaire aussi`() {
        assertEquals(true, JeuRoute.route(lien = EtatLien.HorsLigne).horsLigne?.appaire)
        assertEquals(false, JeuRoute.route(lien = EtatLien.NonAppaire).horsLigne?.appaire)
    }

    @Test fun `coupe mais dans le delai de grace, aucun encart hors ligne`() {
        val r = JeuRoute.route(JeuRoute.GUIDEE, avant = { it.coupeDepuis = T - 5_000 })
        assertNull(r.horsLigne)
        assertEquals(EtatColonne.Guide, r.guidage.etat)
        // La grâce écoulée, le lien dit « hors ligne » : l'encart dit depuis quand la coupure dure.
        assertEquals(25_000L, JeuRoute.route(lien = EtatLien.HorsLigne, entree = { it.copy(horsLigneDepuis = T - 25_000) }).horsLigne?.depuisMs)
    }

    @Test fun `une etape entre aussi dans l'historique, et l'historique s'efface`() {
        val p = PiloteRoute(zone = Jeu.ZONE)
        p.geste(GesteAutoradio.Trajet(GesteTrajet.Aller(48.85, 2.35, "Bureau")), T)
        p.geste(GesteAutoradio.Trajet(GesteTrajet.Etape(48.80, 2.30, "Station Un")), T)
        assertEquals(listOf("Station Un", "Bureau"), p.recents.map { it.nom })
        p.geste(GesteAutoradio.EffacerHistorique, T)
        assertTrue(p.recents.isEmpty())
    }

    @Test fun `aller quelque part pose la destination et la garde dans les derniers lieux`() {
        val p = PiloteRoute(zone = Jeu.ZONE)
        val s = p.geste(GesteAutoradio.Trajet(GesteTrajet.Aller(48.85, 2.35, "Bureau")), T)
        assertTrue(s.trajet is GesteTrajet.Aller)
        assertEquals("Bureau", p.recents.first().nom)
        assertEquals("Bureau", p.guidage.nomDestination())
        p.geste(GesteAutoradio.Trajet(GesteTrajet.Arreter), T)
        assertNull(p.guidage.nomDestination())
    }

    @Test fun `une poussee franche montre le moteur`() {
        val p = PiloteRoute(zone = Jeu.ZONE)
        JeuRoute.pousse(p)
        val r = p.tour(EntreeRoute(T, Jeu.LECTURE, moteur = Jeu.MOTEUR)).vue
        assertTrue("milieu : ${r.milieu.milieu}", r.milieu.milieu is Milieu.Moteur)
    }
}
