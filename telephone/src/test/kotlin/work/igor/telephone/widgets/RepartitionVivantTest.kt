package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.meteo.CaseMoment
import work.igor.commun.meteo.TonCase
import work.igor.commun.meteo.TypeCase

/**
 * La répartition du widget vivant (19 décembre : « jamais de vide, aucune section plus grosse que les autres ;
 * vigilance et message peuvent prendre une ligne entière »). Purs.
 */
class RepartitionVivantTest {
    private fun c(id: String, large: Boolean = false) = CaseMoment(id, TypeCase.MESSAGES, TonCase.CALME, id, "", large, 1, null)
    private val deux = listOf(c("vigilance"), c("messages"))
    private val R = RepartitionVivant

    /** La hauteur posée : chaque section et son espace de 8 dp au-dessus. */
    private fun pose(p: PlanVivant) = p.sections.sumOf { (it + R.ECART).toDouble() }.toFloat()

    @Test fun `avec la place, chaque case prend une ligne entiere`() {
        val p = R.de(400f, meteo = true, bourse = true, cases = deux)
        assertEquals(listOf(listOf(deux[0]), listOf(deux[1])), p.rangees)
    }

    @Test fun `sans la place pour une ligne chacune, deux cases par ligne`() {
        val libre = R.METEO + R.BOURSE + R.CASE + 3 * R.ECART + 20f
        val p = R.de(libre, meteo = true, bourse = true, cases = deux)
        assertEquals(listOf(deux), p.rangees)
    }

    @Test fun `aucune section n est plus grosse que les autres quand la place le permet`() {
        val p = R.de(400f, meteo = true, bourse = true, cases = deux)
        assertEquals(4, p.sections.size)
        p.sections.forEach { assertEquals(p.sections[0], it, 0.01f) }
    }

    @Test fun `toute la place est prise, sans vide en bas`() {
        listOf(250f, 330f, 400f, 460f).forEach { libre ->
            val p = R.de(libre, meteo = true, bourse = true, cases = deux)
            assertEquals("libre $libre", libre, pose(p), 0.5f)
        }
        val seule = R.de(300f, meteo = true, bourse = false, cases = emptyList())
        assertEquals(300f, pose(seule), 0.5f)
    }

    @Test fun `une section ne descend jamais sous sa base et la plus petite grossit d abord`() {
        // Juste de quoi grossir un peu : la météo garde sa base, la bourse et les cases montent vers elle.
        val libre = R.METEO + R.BOURSE + 2 * R.CASE + 4 * R.ECART + 30f
        val p = R.de(libre, meteo = true, bourse = true, cases = deux)
        assertEquals(R.METEO, p.meteo, 0.01f)
        assertTrue(p.bourse >= R.BOURSE && p.rangee.all { it >= R.CASE })
        assertEquals(p.rangee[0], p.rangee[1], 0.01f)
    }

    @Test fun `trop de place, le surplus va aussi aux sections, toutes egales`() {
        val p = R.de(900f, meteo = true, bourse = true, cases = deux)
        assertEquals(900f, pose(p), 0.5f)
        p.sections.forEach { assertEquals(p.sections[0], it, 0.01f) }
    }

    @Test fun `trop peu de place, les cases en trop sont laissees, les bases gardees`() {
        val p = R.de(R.METEO + R.BOURSE + 2 * R.ECART + 10f, meteo = true, bourse = true, cases = deux)
        assertEquals(emptyList<List<CaseMoment>>(), p.rangees)
        assertEquals(R.METEO, p.meteo, 0.01f)
    }

    @Test fun `la case large garde sa ligne apres la premiere paire`() {
        val cases = listOf(c("a"), c("b"), c("large", large = true), c("d"))
        val libre = R.METEO + 3 * (R.CASE + R.ECART) + R.ECART
        val p = R.de(libre, meteo = true, bourse = false, cases = cases)
        assertEquals(listOf(listOf(cases[0], cases[1]), listOf(cases[2]), listOf(cases[3])), p.rangees)
    }

    @Test fun `les lignes de texte d une case suivent sa hauteur`() {
        assertEquals(2, R.lignesTexte(R.CASE))
        assertEquals(3, R.lignesTexte(R.CASE + 20f))
        assertEquals(4, R.lignesTexte(200f))
    }

    @Test fun `sans case ni bourse, la phrase grossit pour remplir`() {
        val p = DispositionVivant.placePhrase(390f, bande = true, rangees = 0, alerte = false, tailles = DispositionVivant.TAILLES_SEULE) { 3 }
        assertEquals(24f, p.taille, 0.01f)
        assertTrue(p.bande)
    }
}
