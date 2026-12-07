package work.igor.commun.musique

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La musique entendue seule pendant une écoute : 2 s de musique sans voix, et Igor bascule sur le morceau. */
class DetecteurMusiqueTest {
    private fun musique(a: Long) = SonClasse(parole = 0.05f, musique = 0.85f, a = a)
    private fun parole(a: Long) = SonClasse(parole = 0.9f, musique = 0.05f, a = a)
    private fun rien(a: Long) = SonClasse(parole = 0.02f, musique = 0.03f, a = a)

    @Test fun `le genre d'un instant`() {
        assertEquals(GenreSon.Musique, DetecteurMusique.genre(musique(0)))
        assertEquals(GenreSon.Parole, DetecteurMusique.genre(parole(0)))
        assertEquals(GenreSon.Rien, DetecteurMusique.genre(rien(0)))
        // Une chanson : la voix du chanteur monte un peu, la musique domine encore.
        assertEquals(GenreSon.Musique, DetecteurMusique.genre(SonClasse(0.45f, 0.7f, 0)))
        // Quelqu'un parle par-dessus la radio : la parole l'emporte nettement.
        assertEquals(GenreSon.Parole, DetecteurMusique.genre(SonClasse(0.8f, 0.5f, 0)))
        // Entre les deux (ni l'un ni l'autre net) : rien.
        assertEquals(GenreSon.Rien, DetecteurMusique.genre(SonClasse(0.55f, 0.5f, 0)))
    }

    @Test fun `deux secondes de musique sans voix basculent, une seule fois`() {
        val d = DetecteurMusique()
        // Chaque instant couvre la seconde écoutée avant lui (la fenêtre du modèle).
        assertFalse(d.lit(musique(1_000)))
        assertFalse(d.lit(musique(1_500)))
        assertTrue(d.lit(musique(2_000)))
        assertFalse("une seule bascule", d.lit(musique(2_500)))
    }

    @Test fun `l'avancee de la musique, pour l'ecran`() {
        val d = DetecteurMusique()
        assertEquals(0f, d.avancee, 0.001f)
        d.lit(musique(1_000))
        assertEquals(0.5f, d.avancee, 0.02f)
        d.lit(rien(1_500))
        assertEquals(0f, d.avancee, 0.001f)
    }

    @Test fun `une voix entendue, et plus jamais de bascule pendant cette ecoute`() {
        val d = DetecteurMusique()
        d.lit(parole(1_000))
        assertTrue(d.voixEntendue)
        // La question est posée, la radio continue derrière : la phrase part, pas le morceau.
        var bascule = false
        for (a in 1_500L..8_000L step 500) bascule = bascule || d.lit(musique(a))
        assertFalse(bascule)
    }

    @Test fun `un blanc dans la musique recommence le compte`() {
        val d = DetecteurMusique()
        d.lit(musique(1_000))
        d.lit(rien(1_500))
        assertFalse(d.lit(musique(2_000)))
        assertFalse(d.lit(musique(2_500)))
        assertTrue(d.lit(musique(3_000)))
    }

    @Test fun `les scores de YAMNet resumes`() {
        val s = FloatArray(YamnetClasses.NOMBRE)
        s[YamnetClasses.PAROLE] = 0.2f
        s[YamnetClasses.CONVERSATION] = 0.6f
        s[YamnetClasses.MUSIQUE] = 0.3f
        s[YamnetClasses.CHANT] = 0.4f
        val c = YamnetClasses.resume(s, 1_234)!!
        assertEquals(0.6f, c.parole, 0.001f)
        assertEquals(0.4f, c.musique, 0.001f)
        assertEquals(1_234L, c.a)
        // Une sortie d'une autre taille (un autre modèle) : rien de lu.
        assertEquals(null, YamnetClasses.resume(FloatArray(10), 0))
    }

    @Test fun `le texte du mode essai`() {
        assertEquals("musique 85 % · parole 5 %", DetecteurMusique.essai(musique(0)))
        assertEquals("parole 90 % · musique 5 %", DetecteurMusique.essai(parole(0)))
        assertEquals("rien de net · parole 2 % · musique 3 %", DetecteurMusique.essai(rien(0)))
    }
}
