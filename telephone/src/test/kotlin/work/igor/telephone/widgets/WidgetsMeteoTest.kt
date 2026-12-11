package work.igor.telephone.widgets

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.meteo.ActionMoment
import work.igor.commun.meteo.Moment
import work.igor.commun.meteo.MomentListe
import work.igor.commun.meteo.NiveauMoment
import work.igor.commun.meteo.OuvreMoment
import work.igor.telephone.meteo.PositionGardee
import java.time.LocalDateTime

/** Les widgets de la conception météo et widgets (§ 5) : formes, widget vivant, maison, position gardée. Purs. */
class WidgetsMeteoTest {
    private fun moment(id: String, niveau: NiveauMoment, sujet: String, phrase: String = "Phrase $id.") =
        Moment(id, niveau, sujet, phrase, null, "Source", 1, listOf(ActionMoment("La météo", OuvreMoment.Meteo)))

    @Test fun `la meteo grandit sans changer de nature`() {
        assertEquals(FormeMeteo.BANDE, FormesWidgets.meteo(180f, 90f))
        assertEquals(FormeMeteo.CARRE, FormesWidgets.meteo(180f, 180f))
        assertEquals(FormeMeteo.LARGE, FormesWidgets.meteo(340f, 180f))
        assertEquals(FormeMeteo.GRAND, FormesWidgets.meteo(340f, 260f))
        assertEquals(FormeMeteo.CARRE, FormesWidgets.meteo(200f, 400f))
    }

    @Test fun `le vivant et la maison ont deux formes`() {
        assertFalse(FormesWidgets.vivantComplet(340f, 180f))
        assertTrue(FormesWidgets.vivantComplet(340f, 260f))
        assertEquals(1, FormesWidgets.rangeesMaison(180f))
        assertEquals(2, FormesWidgets.rangeesMaison(260f))
    }

    @Test fun `l oeil prend la couleur du niveau, vert la nuit quand rien ne se passe`() {
        assertEquals(TonOeil.ORANGE, TonVivant.oeil(NiveauMoment.SECURITE, 14))
        assertEquals(TonOeil.ORANGE, TonVivant.oeil(NiveauMoment.ALERTE, 14))
        assertEquals(TonOeil.AMBRE, TonVivant.oeil(NiveauMoment.SAVOIR, 14))
        assertEquals(TonOeil.CYAN, TonVivant.oeil(NiveauMoment.LOISIRS, 14))
        assertEquals(TonOeil.ROUGE, TonVivant.oeil(NiveauMoment.JOURNEE, 14))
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
        val v = VivantAffiche.de(liste, loisirs = false, verrou = false)
        assertEquals("porte", v.tete!!.id)
        assertEquals(listOf("rdv", "ps5"), v.aussi.map { it.id })
    }

    @Test fun `le vivant loisirs ne garde que loisirs et homelab, vide il le dit`() {
        val v = VivantAffiche.de(liste, loisirs = true, verrou = false)
        assertEquals("ps5", v.tete!!.id)
        assertEquals(listOf("srv"), v.aussi.map { it.id })
        val vide = VivantAffiche.de(MomentListe(1, listOf(liste.liste[0])), loisirs = true, verrou = false)
        assertNull(vide.tete)
        assertEquals("Rien en cours", vide.vide)
        assertNull(VivantAffiche.de(null, loisirs = false, verrou = false).tete)
    }

    @Test fun `avec le verrou d Igor, l agenda et la journee ne disent plus de titre`() {
        val v = VivantAffiche.de(MomentListe(1, liste.liste.drop(1)), loisirs = false, verrou = true)
        assertEquals("Un rendez-vous dans les prochaines heures.", v.tete!!.phrase)
        assertNull(v.tete!!.mot)
        val j = VivantAffiche.de(MomentListe(1, listOf(liste.liste.last())), loisirs = false, verrou = true)
        assertFalse(j.tete!!.phrase.contains("Sam"))
        assertEquals("Phrase porte.", VivantAffiche.de(liste, loisirs = false, verrou = true).tete!!.phrase)
    }

    private fun e(id: String, state: String, vararg a: Pair<String, String>) =
        EntityState(id, state, JsonObject(a.associate { it.first to JsonPrimitive(it.second) }))

    @Test fun `la maison - quatre tuiles, portail serrure et alarme ouvrent l application`() {
        val states = listOf(
            e("light.salon", "off", "friendly_name" to "Salon"), e("cover.volets", "open", "friendly_name" to "Volets"),
            e("cover.portail", "closed", "friendly_name" to "Portail", "device_class" to "gate"), e("fan.chambre", "off", "friendly_name" to "Ventilateur"),
            e("light.entree", "on", "friendly_name" to "Entrée"), e("sensor.salon_temp", "22.1", "device_class" to "temperature"),
        )
        val m = EtatMaisonWidget.de(states, LocalDateTime.of(2026, 12, 11, 16, 25))
        assertEquals(4, m.tuiles.size)
        assertEquals("22,1°", m.dashboard.inside)
        assertTrue(m.tuiles.single { it.tile.entityId == "cover.portail" }.ouvreAppli)
        assertFalse(m.tuiles.single { it.tile.entityId == "light.salon" }.ouvreAppli)
        assertTrue(EtatMaisonWidget.ouvreAppli(e("lock.porte", "locked")))
        assertTrue(EtatMaisonWidget.ouvreAppli(e("alarm_control_panel.maison", "disarmed")))
        assertTrue(EtatMaisonWidget.ouvreAppli(e("cover.garage", "closed", "device_class" to "garage")))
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

    @Test fun `un portail, un portillon ou une barriere ouvrent l application, meme sans classe`() {
        for (id in listOf("cover.portail_entree", "cover.gate", "cover.portillon", "cover.barriere", "cover.garage")) assertTrue(id, EtatMaisonWidget.ouvreAppli(e(id, "closed")))
        assertFalse(EtatMaisonWidget.ouvreAppli(e("cover.volets", "open")))
    }

    @Test fun `un geste du widget n est permis que s il correspond au domaine de l entite`() {
        assertTrue(EtatMaisonWidget.gestePermis(e("light.salon", "off"), "light.toggle"))
        assertTrue(EtatMaisonWidget.gestePermis(e("fan.chambre", "off"), "fan.toggle"))
        assertTrue(EtatMaisonWidget.gestePermis(e("cover.volets", "open"), "cover.close_cover"))
        assertFalse(EtatMaisonWidget.gestePermis(e("light.salon", "off"), "lock.unlock"))
        assertFalse(EtatMaisonWidget.gestePermis(e("light.salon", "off"), "fan.toggle"))
        assertFalse(EtatMaisonWidget.gestePermis(e("cover.volets", "open"), "cover.toggle"))
        assertFalse(EtatMaisonWidget.gestePermis(e("cover.portail", "closed"), "cover.open_cover"))
        assertFalse(EtatMaisonWidget.gestePermis(e("lock.porte", "locked"), "lock.toggle"))
        assertFalse(EtatMaisonWidget.gestePermis(null, "light.toggle"))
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
