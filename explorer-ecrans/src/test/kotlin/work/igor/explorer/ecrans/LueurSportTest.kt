package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.sport.FiltreSeance
import work.igor.explorer.ecrans.sport.appli.couleurLueurSport
import work.igor.explorer.ecrans.sport.appli.couleurSeance

/** Croquis 177 : dans Igor Sport, la lueur du fond est la couleur de la discipline choisie ou de la séance ouverte. */
class LueurSportTest {
    @Test fun `sans discipline ni seance, aucune lueur`() = assertNull(couleurLueurSport(null, FiltreSeance.TOUT))

    @Test fun `la discipline choisie donne sa couleur, celle de ses seances`() {
        assertEquals(couleurSeance("trail", null), couleurLueurSport(null, FiltreSeance.TRAIL))
        assertEquals(couleurSeance("randonnee", null), couleurLueurSport(null, FiltreSeance.RANDO))
        assertEquals(couleurSeance("course", null), couleurLueurSport(null, FiltreSeance.COURSE))
        assertEquals(couleurSeance("alpin", "ski_alpin"), couleurLueurSport(null, FiltreSeance.SKI))
        assertEquals(couleurSeance("vtt", null), couleurLueurSport(null, FiltreSeance.VTT))
        // Cinq disciplines, cinq couleurs distinctes.
        assertEquals(5, FiltreSeance.entries.filter { it != FiltreSeance.TOUT }.map { couleurLueurSport(null, it) }.toSet().size)
    }
}
