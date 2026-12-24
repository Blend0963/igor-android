package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Croquis 170 (V1, V2b, VC) : l'écoute A2 de l'autoradio, ses durées et ses règles, sans écran. */
class SpecEcouteAutoradioTest {
    private val s = SpecEcouteAutoradio

    @Test fun `en roulant une seule ligne, a l arret jusqu a trois`() {
        assertTrue(s.enRoulant(50.0))
        assertTrue("sans vitesse lue : prudence", s.enRoulant(null))
        assertFalse(s.enRoulant(0.0))
        assertEquals(1, s.lignesReponse(enRoulant = true))
        assertEquals(3, s.lignesReponse(enRoulant = false))
    }

    @Test fun `la zone ne grandit que pour une reponse longue ou ses boutons`() {
        assertEquals(82, s.hauteurZone(SorteZone.Ecoute, 1, proche = false))
        assertEquals(82, s.hauteurZone(SorteZone.Reflechit, 1, proche = false))
        assertEquals(82, s.hauteurZone(SorteZone.Repond, 1, proche = false))
        val une = s.hauteurZone(SorteZone.Repond, 1, proche = false, boutons = true)
        val trois = s.hauteurZone(SorteZone.Repond, 3, proche = false)
        assertTrue(une in 120..160)
        assertTrue(trois in 120..160)
        // À moins de 300 m d'une manœuvre, la zone redescend à une rangée.
        assertEquals(82, s.hauteurZone(SorteZone.Repond, 3, proche = true))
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

    @Test fun `le geste du mur, le meme ressort`() {
        assertEquals(480, s.ETIRE_MS)
        assertEquals(260, s.LANCEURS_MS)
        assertEquals(1_500L, s.LIBELLE_MS)
        assertEquals(150, s.duree(s.LANCEURS_MS, reduits = true))
        assertEquals(260, s.duree(s.LANCEURS_MS, reduits = false))
        assertEquals(0f, s.ressort(0f))
        assertEquals(1f, s.ressort(0.48f))
        // Il part vite, dépasse d'un rien (moins de 5 %) et se pose.
        val plus = (1..47).maxOf { s.ressort(it / 100f) }
        assertTrue("$plus", plus in 1.0f..1.05f)
        assertTrue(s.ressort(0.1f) in 0.4f..0.9f)
    }
}
