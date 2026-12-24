package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.VirageTrame
import kotlin.math.abs

class RouteCalmeTest {
    private val reference = javaClass.getResource("/virages-croquis206.csv")!!.readText().trim().lines().map { it.split(";") }

    @Test fun `la geometrie des trente cas est celle du croquis`() {
        val cas = VIRAGES_DU_CROQUIS
        assertEquals(30, cas.size)
        assertEquals(reference.map { it[0] }, cas.map { it.first })
        for ((k, c) in cas.withIndex()) {
            val r = RouteCalme(c.second); val v = reference[k]
            // Les évasements du péage en plus : le croquis laisse un trou entre la route et la barrière.
            assertEquals(c.first, v[1].toInt(), r.rues.size - c.second.esplanades.size); assertEquals(c.first, v[2].toInt(), r.amorces.size)
            assertEquals(c.first, v[4].toDouble(), r.fin, 1e-3); assertEquals(c.first, v[5].toDouble(), r.s0, 1e-3); assertEquals(c.first, v[6].toDouble(), r.s1, 1e-3)
            for (i in 0..4) {
                val s = r.s(i / 4.0); val p = r.ou(s)
                assertEquals("${c.first} x$i", v[7 + 3 * i].toDouble(), p.x, 1e-3); assertEquals("${c.first} z$i", v[8 + 3 * i].toDouble(), p.z, 1e-3)
                assertEquals("${c.first} cap$i", v[9 + 3 * i].toDouble(), r.cap(s), 1e-3)
            }
        }
    }

    @Test fun `la route tourne sans a-coup`() {
        // À 30 images par seconde, l'avancée ne fait jamais plus d'un demi-centième d'un dessin à l'autre en conduite ordinaire.
        for ((nom, p) in VIRAGES_DU_CROQUIS) {
            val r = RouteCalme(p); var avant = r.cap(r.s(0.0))
            for (i in 1..200) { val c = r.cap(r.s(i / 200.0)); assertTrue("$nom $i : ${c - avant}", abs(c - avant) < Math.toRadians(8.0)); avant = c }
        }
    }

    @Test fun `la voiture ne recule jamais`() {
        val a = AvanceeCalme(400.0); var u = 0.0
        for (m in listOf(500.0, 390.0, 300.0, 312.0, 305.0, 200.0, 260.0, Double.NaN, 199.0, 40.0, 55.0, 0.0, 30.0)) { val v = a.vise(m); assertTrue(v >= u); u = v }
        assertEquals(AvanceeCalme.MAX, u, 0.0)
        assertEquals(AvanceeCalme.MIN, AvanceeCalme(400.0).vise(900.0), 0.0)
    }

    private fun j(modele: String, f: JonctionTrame.() -> JonctionTrame = { this }) = JonctionTrame(modele = modele, m = 200).f()

    @Test fun `seul ce que la trame dit est dessine`() {
        assertNull(PlansVirage.de(j("rond_point"), null))
        assertNull(PlansVirage.de(j("rond_point") { copy(sortie = 2) }, null))
        assertNotNull(PlansVirage.de(j("rond_point") { copy(sortie = 2, angle = 0) }, null))
        assertNull(PlansVirage.de(j("carrefour"), null))
        assertNull(PlansVirage.de(j("sortie_droite"), null))
        assertNull(PlansVirage.de(j("echangeur") { copy(voies = 3) }, null))
        assertNull(PlansVirage.de(j("bifurcation"), null))
        assertNull(PlansVirage.de(j("inconnu") { copy(angle = 90) }, null))
        // Un virage simple : une seule rue ; les autres branches du carrefour sont inconnues.
        assertEquals(1, PlansVirage.de(j("carrefour") { copy(angle = 90) }, null)!!.rues.size)
        // « Légèrement à droite » : une rue ; une fourche annoncée : deux.
        val leger = VirageTrame(picto = "leger-droite", m = 200, texte = ""); val fourche = VirageTrame(picto = "fourche-droite", m = 200, texte = "")
        assertEquals(1, PlansVirage.de(j("patte_oie") { copy(cote = "d", angle = 35) }, leger)!!.rues.size)
        assertEquals(2, PlansVirage.de(j("patte_oie") { copy(cote = "d", angle = 30) }, fourche)!!.rues.size)
    }

    @Test fun `les voies suivent les fleches du panneau`() {
        val p = PlansVirage.de(j("preselection") { copy(codeVoies = "l,s,sr*r", angle = 80) }, null)!!
        assertEquals(4, p.rues.size)   // l'arrivée, à gauche, devant, à droite
        assertTrue(p.trace.last().x > 5)
        assertNull(PlansVirage.de(j("preselection") { copy(codeVoies = "l,s,sr*r") }, null))
        // Trois voies de sortie sur quatre : jamais de route sans voie.
        assertNotNull(PlansVirage.de(j("sortie_gauche") { copy(voies = 2, voiesSortie = 2) }, null))
    }
}

/** Les trente cas du croquis 202, dans son ordre et avec ses noms. */
internal val VIRAGES_DU_CROQUIS: List<Pair<String, PlanVirage>> = with(PlansVirage) {
    listOf(
        "Tournez à droite" to virage(90.0), "Tournez à gauche" to virage(-90.0), "Légèrement à droite" to virage(35.0), "Légèrement à gauche" to virage(-35.0),
        "Franchement à droite" to virage(135.0), "Franchement à gauche" to virage(-135.0), "Demi-tour" to demiTour(),
        "Fourche, à droite" to fourche(1.0), "Fourche, à gauche" to fourche(-1.0),
        "Voie de droite, à droite" to voies(listOf(listOf(0.0), listOf(0.0), listOf(90.0)), 2, 90.0),
        "Voie de gauche, à gauche" to voies(listOf(listOf(-90.0), listOf(0.0), listOf(0.0)), 0, -90.0),
        "Restez au milieu" to voies(listOf(listOf(-90.0), listOf(0.0), listOf(90.0)), 1, 0.0),
        "1re sortie" to rondPoint(90.0, 1), "2e sortie, tout droit" to rondPoint(0.0, 2), "3e sortie, à gauche" to rondPoint(-90.0, 3),
        "4e sortie" to rondPoint(-125.0, 4), "2e sortie, à droite" to rondPoint(55.0, 2), "Demi-tour au rond-point" to rondPoint(180.0, 4),
        "Sortie à droite" to sortie(), "Sortie à gauche" to sortie(c = -1.0), "Sortie à deux voies" to sortie(m = 2),
        "Sortie, puis à gauche" to sortie(suite = -1), "Sortie, puis à droite" to sortie(suite = 1),
        "Bifurcation à droite" to bifurcation(c = 1.0), "Bifurcation à gauche" to bifurcation(c = -1.0),
        "Entrée sur l'autoroute" to insertion(2), "Entrée, trois voies" to insertion(3),
        "Péage" to peage(), "Arrivée à droite" to arrivee(), "Arrivée à gauche" to arrivee(),
    )
}
