package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Croquis 170 (V1, V2b, VC) : l'écoute A2 de l'autoradio, ses durées et ses règles, sans écran. */
class SpecEcouteAutoradioTest {
    private val s = SpecEcouteAutoradio

    @Test fun `le vrai flou seulement a partir d Android 12, la version reelle et non affichee`() {
        assertEquals(PalierVitre.Voile, s.palier(29))
        assertEquals(PalierVitre.Voile, s.palier(30))
        assertEquals(PalierVitre.Flou, s.palier(31))
        assertEquals(PalierVitre.Flou, s.palier(34))
    }

    @Test fun `les valeurs de la vitre par palier, guidage ou non`() {
        assertEquals(ValeursVitre(5f, 0.50f, 0.35f, 0.985f), s.vitre(PalierVitre.Flou, guidage = false))
        assertEquals(ValeursVitre(5f, 0.50f, 0.35f, 0.985f), s.vitre(PalierVitre.Flou, guidage = true))
        // Android 10 ou 11 : aucun flou, un voile plus sombre et désaturé, un léger recul.
        val v = s.vitre(PalierVitre.Voile, guidage = false)
        assertEquals(0f, v.flouDp)
        assertEquals(0.62f, v.voile)
        assertEquals(0.30f, v.saturation)
        assertEquals(0.985f, v.recul)
    }

    @Test fun `la vitesse reste toujours nette, la manoeuvre aussi pendant un guidage`() {
        assertEquals(setOf(Nette.Vitesse), s.nettes(guidage = false))
        assertEquals(setOf(Nette.Vitesse, Nette.Manoeuvre), s.nettes(guidage = true))
    }

    @Test fun `en roulant une seule ligne, a l arret jusqu a trois`() {
        assertTrue(s.enRoulant(50.0))
        assertTrue("sans vitesse lue : prudence", s.enRoulant(null))
        assertFalse(s.enRoulant(0.0))
        assertEquals(1, s.lignesReponse(enRoulant = true))
        assertEquals(3, s.lignesReponse(enRoulant = false))
    }

    @Test fun `la zone monte d un cran pour repondre, jamais au-dela`() {
        // Croquis 172, planche C : la rangée fait 76 (88 moins la marge de 12) ; la réponse d'une ligne monte à 92
        // (« Arrêter » sur la même rangée) ; avec des boutons en plus ou trois lignes, « Arrêter » passe dessous.
        assertEquals(76, s.hauteurZone(SorteZone.Ecoute, 1, proche = false))
        assertEquals(76, s.hauteurZone(SorteZone.Reflechit, 1, proche = false))
        assertEquals(92, s.hauteurZone(SorteZone.Repond, 1, proche = false))
        assertTrue(s.reponseEnRang(1, boutons = false))
        assertFalse(s.reponseEnRang(1, boutons = true))
        assertFalse(s.reponseEnRang(3, boutons = false))
        val une = s.hauteurZone(SorteZone.Repond, 1, proche = false, boutons = true)
        val trois = s.hauteurZone(SorteZone.Repond, 3, proche = false)
        assertTrue(une in 120..160)
        assertTrue(trois > une)
        // 600 de haut, moins le bandeau (60), les marges, la vitesse (≈ 130) et la manoeuvre (≈ 130) : la zone n'y va jamais.
        assertTrue(trois <= s.HAUTEUR_MAX)
        // À moins de 300 m d'une manoeuvre, la zone redescend à une rangée (92, celle de la réponse).
        assertEquals(92, s.hauteurZone(SorteZone.Repond, 3, proche = true))
    }

    @Test fun `la distance de la manoeuvre`() {
        assertEquals(300, s.metres("300 m"))
        assertEquals(1200, s.metres("1,2 km"))
        assertEquals(250, s.metres("≈ 250 m"))
        assertEquals(0, s.metres("0 m"))
        assertNull(s.metres(""))
        assertNull(s.metres("bientôt"))
        assertTrue(s.manoeuvreProche("251 m"))
        assertTrue(s.manoeuvreProche("300 m"))
        assertFalse(s.manoeuvreProche("472 m"))
        assertFalse(s.manoeuvreProche("1,2 km"))
        assertFalse(s.manoeuvreProche(null))
    }

    @Test fun `le doigt sur la zone annule l ecoute, pendant la reponse seul Stop agit`() {
        assertEquals(AppuiZone.Annuler, s.appui(SorteZone.Ecoute))
        assertEquals(AppuiZone.Annuler, s.appui(SorteZone.Musique))
        assertEquals(AppuiZone.Annuler, s.appui(SorteZone.Reflechit))
        assertEquals(AppuiZone.Rien, s.appui(SorteZone.Repond))
        assertEquals(AppuiZone.Rien, s.appui(SorteZone.Echec))
        assertEquals("Annulé", s.motFin(SorteZone.Ecoute))
        assertEquals("Arrêté", s.motFin(SorteZone.Repond))
    }

    @Test fun `les mots entendus sur une seule ligne, la fin d abord`() {
        assertEquals("quel temps", s.motsEcoute("quel temps"))
        val long = "dis-moi quel temps il fera demain après-midi à Tours et s'il faut prendre un parapluie"
        val m = s.motsEcoute(long, 40)
        assertTrue(m.startsWith("… "))
        assertTrue(m.endsWith("prendre un parapluie"))
        assertTrue(m.length <= 42)
    }

    @Test fun `le geste du mur, un peu plus vif`() {
        assertEquals(200, s.LANCEURS_MS)
        assertEquals(320, s.VITRE_MS)
        assertEquals(300, s.RETOUR_MS)
        assertEquals(1_500L, s.LIBELLE_MS)
        assertEquals(0.74f, s.RESSORT_AMORTI)
        // ω = 18 rad/s : raideur ω² = 324.
        assertEquals(324f, s.RESSORT_RAIDEUR)
        assertEquals(150, s.duree(s.VITRE_MS, reduits = true))
        assertEquals(320, s.duree(s.VITRE_MS, reduits = false))
    }

    @Test fun `la tuile Parler a Igor, d ou la zone part`() {
        // Huit tuiles sur 1000 dp (1024 moins les marges de 12), 8 dp entre deux (croquis 172).
        assertEquals(118f, s.largeurTuile(1000f, 8), 0.01f)
        assertEquals(1000f, s.largeurTuile(1000f, 1), 0.01f)
    }
}
