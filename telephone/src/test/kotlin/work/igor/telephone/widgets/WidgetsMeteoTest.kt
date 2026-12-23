package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.meteo.ActionMoment
import work.igor.commun.meteo.Moment
import work.igor.commun.meteo.MomentListe
import work.igor.commun.meteo.NiveauMoment
import work.igor.commun.meteo.OuvreMoment
import work.igor.telephone.meteo.PositionGardee

/** Les widgets de la conception météo et widgets (§ 5) : widget vivant, position gardée, jeton. Purs. */
class WidgetsMeteoTest {
    private fun moment(id: String, niveau: NiveauMoment, sujet: String, phrase: String = "Phrase $id.") =
        Moment(id, niveau, sujet, phrase, null, "Source", 1, listOf(ActionMoment("La météo", OuvreMoment.Meteo)))

    @Test fun `l oeil prend la couleur du niveau, violet le soir et vert la nuit quand rien ne se passe`() {
        assertEquals(TonOeil.ROUGE, TonVivant.oeil(NiveauMoment.SECURITE, 14))
        assertEquals(TonOeil.ROUGE, TonVivant.oeil(NiveauMoment.ALERTE, 14))
        assertEquals(TonOeil.AMBRE, TonVivant.oeil(NiveauMoment.SAVOIR, 14))
        assertEquals(TonOeil.CYAN, TonVivant.oeil(NiveauMoment.LOISIRS, 14))
        assertEquals(TonOeil.ROUGE, TonVivant.oeil(NiveauMoment.JOURNEE, 14))
        assertEquals(TonOeil.VIOLET, TonVivant.oeil(NiveauMoment.JOURNEE, 21))
        assertEquals(TonOeil.VERT, TonVivant.oeil(NiveauMoment.JOURNEE, 23))
        assertEquals(TonOeil.VERT, TonVivant.oeil(NiveauMoment.JOURNEE, 5))
        assertEquals(TonOeil.ROUGE, TonVivant.oeil(null, 14))
        assertTrue(TonVivant.alerte(NiveauMoment.SECURITE) && TonVivant.alerte(NiveauMoment.ALERTE) && !TonVivant.alerte(NiveauMoment.SAVOIR))
    }

    private val liste = MomentListe(1, listOf(
        moment("porte", NiveauMoment.ALERTE, "maison"),
        moment("rdv", NiveauMoment.SAVOIR, "agenda", "Dentiste à 17:30 : partez dans 10 min."),
        moment("ps5", NiveauMoment.LOISIRS, "loisirs"),
        moment("srv", NiveauMoment.SAVOIR, "homelab"),
        moment("jour", NiveauMoment.JOURNEE, "journee", "9°, et le dîner chez Sam à 20:00."),
    ))

    @Test fun `le vivant montre le premier, puis deux autres au plus`() {
        val v = VivantAffiche.de(liste, verrou = false)
        assertEquals("porte", v.tete!!.id)
        assertEquals(listOf("rdv", "ps5"), v.aussi.map { it.id })
        assertNull(VivantAffiche.de(null, verrou = false).tete)
    }

    @Test fun `avec le verrou d Igor, l agenda et la journee ne disent plus de titre`() {
        val v = VivantAffiche.de(MomentListe(1, liste.liste.drop(1)), verrou = true)
        assertEquals("Un rendez-vous dans les prochaines heures.", v.tete!!.phrase)
        assertNull(v.tete!!.mot)
        val j = VivantAffiche.de(MomentListe(1, listOf(liste.liste.last())), verrou = true)
        assertFalse(j.tete!!.phrase.contains("Sam"))
        assertEquals("Phrase porte.", VivantAffiche.de(liste, verrou = true).tete!!.phrase)
    }

    @Test fun `la position gardee est arrondie au centieme et vaut 6 h`() {
        val p = PositionGardee.de(48.89712, 2.28764, 1_000_000L)!!
        assertEquals(48.9, p.lat, 1e-9)
        assertEquals(2.29, p.lon, 1e-9)
        assertTrue(p.valide(1_000_000L + 6 * 3_600_000L - 1))
        assertFalse(p.valide(1_000_000L + 6 * 3_600_000L + 1))
        assertFalse(p.valide(1_000_000L - 10 * 60_000L))
        assertNull(PositionGardee.de(95.0, 2.0, 1L))
        assertNull(PositionGardee.de(Double.NaN, 2.0, 1L))
        assertEquals(p, PositionGardee.relis(p.ecris()))
        assertNull(PositionGardee.relis("n'importe quoi"))
    }

    @Test fun `l instant d une liste recue est borne a maintenant plus 5 min`() {
        assertEquals(1_000L, DonneesMoments.borne(1_000L, 2_000L))
        assertEquals(2_000L + 299_000L, DonneesMoments.borne(2_000L + 299_000L, 2_000L))
        assertEquals(2_000L, DonneesMoments.borne(2_000L + 3_600_000L, 2_000L))
    }

    @Test fun `le jeton des widgets se compare entier`() {
        assertTrue(JetonWidget.egal("a".repeat(32), "a".repeat(32)))
        assertFalse(JetonWidget.egal("a".repeat(32), "a".repeat(31) + "b"))
        assertFalse(JetonWidget.egal(null, "a".repeat(32)))
        assertFalse(JetonWidget.egal("", ""))
        assertTrue(JetonWidget.nouveau().matches(Regex("^[0-9a-f]{64}$")))
    }
}
