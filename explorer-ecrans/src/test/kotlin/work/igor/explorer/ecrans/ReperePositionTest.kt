package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.explorer.ecrans.carte.FlechePosition
import work.igor.explorer.ecrans.carte.PointPosition

/** Le repère de position : la flèche du guidage (croquis 120) et le point hors guidage (croquis 121, proposition 2). */
class ReperePositionTest {
    @Test fun `the arrow is about 1,4 times the old one, blue gradient, white outline, drop shadow of the croquis`() {
        assertEquals(1.4, FlechePosition.COTE_DP / 52.0, 0.03)
        assertEquals(0xFF58D0F6.toInt(), FlechePosition.HAUT)
        assertEquals(0xFF1584D6.toInt(), FlechePosition.BAS)
        assertEquals(4.5f, FlechePosition.CONTOUR)
        // rgba(6,24,44,.45) : 0,45 × 255 ≈ 0x73.
        assertEquals(0x73, FlechePosition.OMBRE ushr 24)
        assertEquals(0x06182C, FlechePosition.OMBRE and 0xFFFFFF)
        assertEquals(3f, FlechePosition.OMBRE_DY)
        assertEquals(2.2f, FlechePosition.OMBRE_FLOU)
    }

    @Test fun `the dot is plain deep turquoise, a white ring, a small shadow and a soft halo, in the croquis proportions`() {
        assertEquals(0xFF16A6CF.toInt(), PointPosition.COEUR_COULEUR)
        assertEquals(0x16A6CF, PointPosition.HALO_COULEUR and 0xFFFFFF)
        assertEquals(Math.round(0.24 * 255).toInt(), PointPosition.HALO_COULEUR ushr 24)
        assertEquals(0, PointPosition.OMBRE and 0xFFFFFF)
        assertEquals(Math.round(0.18 * 255).toInt(), PointPosition.OMBRE ushr 24)
        assertEquals(listOf(13f, 18f, 44f), listOf(PointPosition.COEUR, PointPosition.ANNEAU, PointPosition.HALO))
        assertEquals(2f, PointPosition.OMBRE_DY)
        // Le cœur garde à peu près la taille de l'ancien (8,5 dp) ; l'image contient tout le halo.
        assertEquals(8.5, (PointPosition.COEUR * PointPosition.DP_PAR_UNITE).toDouble(), 0.2)
        assertTrue(PointPosition.COTE_DP >= 2 * PointPosition.HALO * PointPosition.DP_PAR_UNITE)
    }
}
