package work.igor.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le fondu du haut d'une zone qui défile (retour du 23 décembre 2026 : sur Santé, les cartes passaient SOUS le sélecteur
 * « Aujourd'hui / Sommeil / Semaine »). Règle : rien de ce qui défile n'est visible au-dessus du haut de la zone, donc
 * jamais sur l'élément fixe posé au-dessus ; le fondu se fait dessous, avant lui.
 */
class DefilementTest {
    private val air = 20f
    private val fondu = 16f

    @Test fun `au repos rien n'est masque, l'ombre de la premiere ligne reste entiere`() {
        val t = MasqueHaut.part(0f, fondu)
        assertEquals(0f, t, 0f)
        for (y in listOf(0f, 5f, air, air + 8f, 200f)) assertEquals(1f, MasqueHaut.alpha(y, air, fondu, t), 0f)
    }

    @Test fun `des que la page a defile, plus rien n'est visible dans l'air au-dessus de la zone`() {
        val t = MasqueHaut.part(fondu, fondu)
        assertEquals(1f, t, 0f)
        // L'air (de 0 à [air]) recouvre l'élément fixe du dessus : tout y est effacé.
        for (y in listOf(0f, 1f, 10f, air)) assertEquals(0f, MasqueHaut.alpha(y, air, fondu, t), 0f)
        // Le fondu se fait SOUS le haut de la zone : croissant, entier au bout de [fondu].
        assertTrue(MasqueHaut.alpha(air + 4f, air, fondu, t) < MasqueHaut.alpha(air + 12f, air, fondu, t))
        // Presque rien juste sous l'élément fixe : un grand chiffre n'y est pas coupé net (« 63 » sur Santé).
        assertTrue(MasqueHaut.alpha(air + fondu * 0.12f, air, fondu, t) < 0.05f)
        assertEquals(1f, MasqueHaut.alpha(air + fondu, air, fondu, t), 0f)
        assertEquals(1f, MasqueHaut.alpha(500f, air, fondu, t), 0f)
    }

    @Test fun `le fondu arrive peu a peu avec le defilement, sans saut`() {
        assertEquals(0.5f, MasqueHaut.part(fondu / 2, fondu), 0.001f)
        assertEquals(1f, MasqueHaut.part(4000f, fondu), 0f)
        val t = MasqueHaut.part(fondu / 2, fondu)
        assertEquals(0.5f, MasqueHaut.alpha(0f, air, fondu, t), 0.001f)
        assertEquals(0.75f, MasqueHaut.alpha(air + fondu / 2, air, fondu, t), 0.001f)
    }

    @Test fun `une liste qui a passe son premier element est pleinement fondue`() {
        assertEquals(1f, MasqueHaut.partListe(premier = 3, decalage = 0, peutRemonter = true, fondu = fondu), 0f)
        assertEquals(0.25f, MasqueHaut.partListe(premier = 0, decalage = 4, peutRemonter = true, fondu = fondu), 0.001f)
        assertEquals(0f, MasqueHaut.partListe(premier = 0, decalage = 0, peutRemonter = false, fondu = fondu), 0f)
        // Une liste à l'envers (le fil de discussion) : son premier élément est en bas ; ce qui compte est qu'elle puisse remonter.
        assertEquals(0f, MasqueHaut.partListe(premier = 5, decalage = 12, peutRemonter = false, fondu = fondu), 0f)
    }

    @Test fun `une rangee qui defile de cote s'efface aux bords ou il y a une suite, et la seulement`() {
        fun a(x: Float, avant: Float, apres: Float) = MasqueCotes.alpha(x, 340f, air, fondu, avant, apres)
        // Tout tient : l'ombre de la première et de la dernière pastille reste entière, jusque dans l'air.
        for (x in listOf(0f, 10f, air, 170f, 330f, 340f)) assertEquals(1f, a(x, 0f, 0f), 0f)
        // Une suite à droite : rien dans l'air de droite (jamais de coupe nette), la gauche intacte.
        assertEquals(1f, a(5f, 0f, 300f), 0f); assertEquals(1f, a(170f, 0f, 300f), 0f)
        assertEquals(0f, a(340f - air, 0f, 300f), 0f); assertTrue(a(340f - air - 8f, 0f, 300f) in 0.3f..0.7f)
        // Au milieu : les deux bords.
        assertEquals(0f, a(air, 300f, 300f), 0f); assertEquals(0f, a(330f, 300f, 300f), 0f)
    }
}
