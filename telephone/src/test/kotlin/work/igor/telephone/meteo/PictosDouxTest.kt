package work.igor.telephone.meteo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les pictogrammes « Doux » du croquis 166 : le choix du ciel, riche ou mini, et les deux défauts corrigés. */
class PictosDouxTest {
    @Test fun `chaque ciel a son dessin riche et son dessin mini`() {
        for (s in SorteCiel.entries) {
            assertTrue("riche $s", PictosDouxDonnees.riches[s].orEmpty().isNotEmpty())
            assertTrue("mini $s", PictosDouxDonnees.minis[s].orEmpty().isNotEmpty())
        }
    }

    @Test fun `mini sous 32 dp, riche au-dessus`() {
        assertSame(PictosDouxDonnees.minis[SorteCiel.PLUIE], PictosDoux.formes(SorteCiel.PLUIE, 17f))
        assertSame(PictosDouxDonnees.minis[SorteCiel.PLUIE], PictosDoux.formes(SorteCiel.PLUIE, 31.9f))
        assertSame(PictosDouxDonnees.riches[SorteCiel.PLUIE], PictosDoux.formes(SorteCiel.PLUIE, 32f))
        assertSame(PictosDouxDonnees.riches[SorteCiel.PLUIE], PictosDoux.formes(SorteCiel.PLUIE, 76f))
        assertTrue(PictosDoux.mini(22f))
        assertFalse(PictosDoux.mini(44f))
    }

    @Test fun `la nuit, les eclaircies ne montrent pas de soleil`() {
        assertEquals(SorteCiel.PEU_NUAGEUX_NUIT, Ciel.sorte(1, jour = false))
        assertEquals(SorteCiel.PEU_NUAGEUX_NUIT, Ciel.sorte(2, jour = false))
        assertEquals(SorteCiel.PEU_NUAGEUX, Ciel.sorte(2, jour = true))
        for (s in listOf(SorteCiel.LUNE, SorteCiel.PEU_NUAGEUX_NUIT)) for (taille in listOf(20f, 60f)) {
            assertFalse("$s $taille : du soleil", PictosDoux.formes(s, taille).any { PictosDoux.couleurs(it).any { c -> c and 0xFFFFFF in SOLEIL } })
        }
    }

    @Test fun `la lune est un croissant, pas un rond masque par la couleur du fond`() {
        for (formes in listOf(PictosDouxDonnees.riches[SorteCiel.LUNE]!!, PictosDouxDonnees.minis[SorteCiel.LUNE]!!)) {
            // Aucune forme opaque de la couleur des fonds (le défaut d'avant : un rond « découpé » dans le fond).
            assertFalse(formes.any { PictosDoux.couleurs(it).any { c -> (c and 0xFFFFFF) in FONDS } })
            assertTrue(formes.any { it.trace is TraceDoux.Chemin && it.trace.d.contains('A') })
        }
    }

    @Test fun `les codes du ciel vers les quatorze dessins`() {
        assertEquals(SorteCiel.SOLEIL, Ciel.sorte(0))
        assertEquals(SorteCiel.LUNE, Ciel.sorte(0, jour = false))
        assertEquals(SorteCiel.NUAGE, Ciel.sorte(3))
        assertEquals(SorteCiel.BROUILLARD, Ciel.sorte(48))
        assertEquals(SorteCiel.BRUINE, Ciel.sorte(53))
        assertEquals(SorteCiel.BRUINE, Ciel.sorte(57))
        assertEquals(SorteCiel.PLUIE, Ciel.sorte(61))
        assertEquals(SorteCiel.PLUIE, Ciel.sorte(81))
        assertEquals(SorteCiel.FORTE_PLUIE, Ciel.sorte(65))
        assertEquals(SorteCiel.FORTE_PLUIE, Ciel.sorte(82))
        assertEquals(SorteCiel.PLUIE_NEIGE, Ciel.sorte(66))
        assertEquals(SorteCiel.NEIGE, Ciel.sorte(85))
        assertEquals(SorteCiel.ORAGE, Ciel.sorte(95))
        assertEquals(SorteCiel.GRELE, Ciel.sorte(99))
        assertEquals(SorteCiel.NUAGE, Ciel.sorte(null))
    }

    @Test fun `les degrades sont en fractions de la boite`() {
        val toutes = (PictosDouxDonnees.riches.values + PictosDouxDonnees.minis.values).flatten()
        for (f in toutes) for (p in listOfNotNull(f.remplissage, f.trait)) when (p) {
            is PeintureDoux.Lineaire -> assertTrue(listOf(p.x1, p.y1, p.x2, p.y2).all { it in 0f..1f })
            is PeintureDoux.Radiale -> assertTrue(p.r in 0f..1f && p.arrets.size >= 2)
            is PeintureDoux.Uni -> Unit
        }
    }

    private companion object {
        val SOLEIL = setOf(0xE2A94AL, 0xF8DC9CL)
        // Le fond du téléphone, de ses cartes et du widget.
        val FONDS = setOf(0x131211L, 0x1B1A18L, 0x22201EL)
    }
}
