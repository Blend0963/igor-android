package work.igor.commun.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le thème « verre fumé » (croquis 171 et 172) : ses valeurs, et les règles de lisibilité qui en découlent. */
class ThemeIgorTest {
    @Test fun `les trois niveaux de texte du croquis`() {
        assertEquals(0xFFECE7DEL, ThemeIgor.TEXTE)
        assertEquals(0xFFA29C92L, ThemeIgor.PALE)
        assertEquals(0xFF767168L, ThemeIgor.SOURD)
    }

    @Test fun `la couleur dit un état, valeurs du croquis`() {
        assertEquals(0xFFE5323BL, ThemeIgor.ROUGE)
        assertEquals(0xFFE2A94AL, ThemeIgor.AMBRE)
        assertEquals(0xFF7FC79AL, ThemeIgor.VERT)
        assertEquals(0xFF62B6EAL, ThemeIgor.BLEU)
        assertEquals(0xFF4FC8BDL, ThemeIgor.SARCELLE)
        assertEquals(0xFFB79CF0L, ThemeIgor.VIOLET)
    }

    @Test fun `le contraste de deux couleurs, noir sur blanc vaut 21`() {
        assertEquals(21.0, ThemeIgor.contraste(0xFF000000L, 0xFFFFFFFFL), 0.01)
        assertEquals(1.0, ThemeIgor.contraste(0xFF123456L, 0xFF123456L), 0.001)
    }

    @Test fun `le texte et le texte pâle se lisent sur le verre`() {
        for (fond in listOf(ThemeIgor.VERRE_HAUT, ThemeIgor.VERRE_BAS, ThemeIgor.FOND_BAS)) {
            assertTrue(ThemeIgor.contraste(ThemeIgor.TEXTE, fond) >= 7.0)
            assertTrue(ThemeIgor.contraste(ThemeIgor.PALE, fond) >= 4.5)
        }
    }

    @Test fun `une flèche n'est jamais au troisième niveau, elle se lit au repos`() {
        // Retour du 22 déc. : des flèches étaient invisibles. Au repos une flèche est au deuxième niveau.
        assertEquals(ThemeIgor.PALE, ThemeIgor.FLECHE_REPOS)
        assertTrue(ThemeIgor.contraste(ThemeIgor.FLECHE_REPOS, ThemeIgor.VERRE_HAUT) >= 4.5)
        // La route non prise est un gris opaque, visible sans concurrencer la flèche.
        assertEquals(0xFF, (ThemeIgor.ROUTE_NON_PRISE shr 24).toInt())
        assertTrue(ThemeIgor.contraste(ThemeIgor.ROUTE_NON_PRISE, ThemeIgor.VERRE_HAUT) >= 3.0)
        assertTrue(ThemeIgor.contraste(ThemeIgor.TEXTE, ThemeIgor.VERRE_HAUT) > 2 * ThemeIgor.contraste(ThemeIgor.ROUTE_NON_PRISE, ThemeIgor.VERRE_HAUT))
    }

    @Test fun `les couleurs d'état se lisent sur le verre, et l'encre sombre sur leurs aplats`() {
        for (c in listOf(ThemeIgor.AMBRE, ThemeIgor.VERT, ThemeIgor.BLEU, ThemeIgor.SARCELLE, ThemeIgor.VIOLET)) {
            assertTrue(ThemeIgor.contraste(c, ThemeIgor.VERRE_HAUT) >= 4.5)
            assertTrue(ThemeIgor.contraste(ThemeIgor.ENCRE, c) >= 4.5)
        }
        assertTrue(ThemeIgor.contraste(0xFFFFFFFFL, ThemeIgor.ROUGE) >= 3.0) // blanc sur le bouton rouge, en gros
    }

    @Test fun `mélanger deux couleurs opaques`() {
        assertEquals(0xFF000000L, ThemeIgor.melange(0xFFFFFFFFL, 0xFF000000L, 0.0))
        assertEquals(0xFFFFFFFFL, ThemeIgor.melange(0xFFFFFFFFL, 0xFF000000L, 1.0))
        assertEquals(0xFF808080L, ThemeIgor.melange(0xFFFFFFFFL, 0xFF000000L, 0.5))
    }

    @Test fun `une tuile allumée garde son texte lisible`() {
        for (c in listOf(ThemeIgor.AMBRE, ThemeIgor.BLEU, ThemeIgor.VERT, ThemeIgor.VIOLET, ThemeIgor.ROUGE)) {
            assertTrue(ThemeIgor.contraste(ThemeIgor.TEXTE, ThemeIgor.allume(c)) >= 4.5)
        }
    }

    @Test fun `la matière du croquis 182, relief, creux et lumière`() {
        assertEquals(0xFF202020L, ThemeIgor.MATIERE)
        assertEquals(0xFF343434L, ThemeIgor.BOSSE_HAUT)
        assertEquals(0xFF292929L, ThemeIgor.BOSSE_BAS)
        assertEquals(0xFF171717L, ThemeIgor.CREUX)
        assertEquals(0xFF182033L, ThemeIgor.SPORT_MATIERE)
    }

    @Test fun `aucun gris bleuté dans la matière, hors Igor Sport`() {
        val matieres = with(ThemeIgor) { listOf(MATIERE, BOSSE_HAUT, BOSSE_BAS, CREUX, OMBRE, LUMIERE, PLAQUE, CARTE, VERRE_HAUT, VERRE_BAS, FEUILLE_HAUT, FEUILLE_BAS, SOMBRE, JETON, LISERE, REFLET, VOILE,
            FOND_HAUT, FOND_MILIEU, FOND_BAS, FOND_AUTO_HAUT, FOND_AUTO_MILIEU, FOND_AUTO_BAS) }
        for (c in matieres) {
            val r = (c shr 16) and 0xFF; val v = (c shr 8) and 0xFF; val b = c and 0xFF
            assertTrue("%08X n'est pas neutre".format(c), r == v && v == b)
        }
        assertTrue(ThemeIgor.contraste(ThemeIgor.PALE, 0xFF343434L) >= 4.5)
    }

    @Test fun `le texte se lit sur le relief et dans le creux`() {
        for (fond in listOf(ThemeIgor.MATIERE, ThemeIgor.BOSSE_HAUT, ThemeIgor.BOSSE_BAS, ThemeIgor.CREUX, ThemeIgor.SPORT_MATIERE)) {
            assertTrue(ThemeIgor.contraste(ThemeIgor.TEXTE, fond) >= 7.0)
            assertTrue(ThemeIgor.contraste(ThemeIgor.PALE, fond) >= 4.5)
        }
    }

    @Test fun `une ombre se dessine en paliers qui s'éloignent et s'effacent`() {
        val p = ThemeIgor.paliers(4)
        assertEquals(listOf(0.125, 0.375, 0.625, 0.875), p)
        assertEquals(emptyList<Double>(), ThemeIgor.paliers(0))
    }

    @Test fun `le verre allumé est teinté sur une plaque plus claire que la matière`() {
        val v = ThemeIgor.verreAllume(ThemeIgor.AMBRE)
        assertTrue(ThemeIgor.contraste(ThemeIgor.TEXTE, v) >= 4.5)
        assertEquals(ThemeIgor.melange(ThemeIgor.AMBRE, ThemeIgor.PLAQUE, 0.34), v)
    }

    @Test fun `les paliers d'un flou suivent une cloche, comme le flou d'une ombre dessinée`() {
        val p = ThemeIgor.paliersCloche(7)
        val attendu = listOf(-1.47, -0.79, -0.37, 0.0, 0.37, 0.79, 1.47)
        assertEquals(7, p.size)
        for (k in p.indices) assertEquals(attendu[k], p[k], 0.02)
        assertEquals(0.0, ThemeIgor.paliersCloche(20).sum(), 1e-9)
    }

    @Test fun `le nombre de paliers suit le flou, sans descendre sous ce qu'un écran 8 bits peut peindre`() {
        // Un palier par pixel de flou, de 7 à 48.
        assertEquals(7, ThemeIgor.nombreDePaliers(3f, 0.52))
        assertEquals(21, ThemeIgor.nombreDePaliers(21f, 0.52))
        assertEquals(48, ThemeIgor.nombreDePaliers(160f, 0.70))
        // Une lumière à 5,5 % : chaque palier garde au moins 2/255, sinon rien n'est peint.
        assertEquals(7, ThemeIgor.nombreDePaliers(31f, 0x0E / 255.0))
        assertEquals(3, ThemeIgor.nombreDePaliers(31f, 0.01))
    }
}
