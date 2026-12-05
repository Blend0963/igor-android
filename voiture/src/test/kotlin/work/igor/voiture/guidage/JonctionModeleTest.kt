package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.VirageTrame
import kotlin.math.abs
import kotlin.math.hypot

/** La géométrie de la vue de jonction : les modèles, leurs bras, le tracé, la projection, les mots. */
class JonctionModeleTest {
    private val lw = JonctionModele.LARGEUR_VOIE
    private val j = JonctionModele.J

    @Test fun `every model of the catalogue draws, an unknown one does not`() {
        for (nom in JonctionModele.NOMS) {
            val m = JonctionModele.modele(nom)
            assertNotNull(nom, m)
            assertTrue(nom, m!!.trace.size > 10 && m.chaussees.isNotEmpty())
            val d = JonctionModele.dessin(m, 16.0 / 9)
            assertTrue(nom, d.trace.points.size > 10 && d.chaussees.isNotEmpty() && d.bords.size == d.chaussees.size)
            (d.trace.points + d.halo.points + d.chaussees.flatMap { it.points } + d.tirets.flatten()).forEach { assertTrue(nom, it.x.isFinite() && it.y.isFinite()) }
        }
        assertNull(JonctionModele.modele("inconnu"))
    }

    @Test fun `the exit on the left mirrors the one on the right`() {
        val d = JonctionModele.modele("sortie_droite", ParamsJonction(voies = 3, voiesSortie = 2))!!
        val g = JonctionModele.modele("sortie_gauche", ParamsJonction(voies = 3, voiesSortie = 2))!!
        assertTrue(d.autoroute); assertEquals(2, d.chaussees.size); assertEquals(3.0, d.chaussees[0].voies, 0.0); assertEquals(2.0, d.chaussees[1].voies, 0.0)
        assertEquals(lw * 2, d.largeurTrace, 0.0)
        assertEquals(d.trace.map { Pt(-it.x, it.z) }, g.trace)
        assertEquals(Pt(lw, -10.0), d.trace.first()); assertEquals(lw + 110, d.trace.last().x, 1e-9); assertEquals(j + 110, d.trace.last().z, 1e-9)
    }

    @Test fun `the fork goes the side asked, its trunk is not drawn`() {
        val g = JonctionModele.modele("bifurcation", ParamsJonction(cote = "left"))!!
        val d = JonctionModele.modele("bifurcation", ParamsJonction(cote = "right"))!!
        assertTrue(g.trace.last().x < 0); assertTrue(d.trace.last().x > 0)
        assertTrue(g.chaussees[0].fantome); assertEquals(2.0, g.chaussees[1].voies, 0.0); assertEquals(lw * 2, g.largeurTrace, 0.0)
        assertEquals(2, JonctionModele.dessin(g, 1.6).chaussees.size)
    }

    @Test fun `the roundabout takes its real arms in the order the car meets them`() {
        val m = JonctionModele.modele("rond_point", ParamsJonction(sortie = 2, bras = listOf(90, -90, 0, 180)))!!
        assertFalse(m.autoroute); assertEquals(Ilot(Pt(0.0, j + 14), 14 - lw), m.ilot); assertEquals(24.0, m.camZ)
        assertTrue(m.chaussees[0].anneau); assertEquals(5, m.chaussees.size)
        // Par la droite : l'entrée (derrière), puis la droite (90), tout droit (0), la gauche (-90).
        fun cap(c: Chaussee) = c.axe.last().let { Pt(it.x - 0.0, it.z - (j + 14)) }
        assertTrue(cap(m.chaussees[2]).x > 100); assertTrue(cap(m.chaussees[3]).z > 100); assertTrue(cap(m.chaussees[4]).x < -100)
        // 2e sortie : tout droit ; 1re : à droite ; au-delà du nombre de bras : la dernière.
        assertEquals(lw / 2, m.trace.first().x, 1e-9); assertEquals(-10.0, m.trace.first().z, 1e-9)
        assertTrue(m.trace.last().z > j + 100 && abs(m.trace.last().x) < 5)
        assertTrue(JonctionModele.modele("rond_point", ParamsJonction(sortie = 1, bras = listOf(90, -90, 0)))!!.trace.last().x > 100)
        assertTrue(JonctionModele.modele("rond_point", ParamsJonction(sortie = 9, bras = listOf(90, -90, 0)))!!.trace.last().x < -100)
        // Sans bras lus : quatre branches régulières, la 2e sortie en face.
        val defaut = JonctionModele.modele("rond_point")!!
        assertEquals(5, defaut.chaussees.size); assertTrue(defaut.trace.last().z > j + 100)
        // Le tracé est lisse : pas de saut entre deux points.
        m.trace.zipWithNext().forEach { (a, b) -> assertTrue(hypot(b.x - a.x, b.z - a.z) < 7) }
    }

    @Test fun `the crossroads leaves by the real arm nearest the turn's angle`() {
        val m = JonctionModele.modele("carrefour", ParamsJonction(angle = 80, bras = listOf(0, 100, -90)))!!
        // Trois bras et celui d'où l'on vient ; la sortie suit le bras à 100°, pas l'angle 80°.
        assertEquals(4, m.chaussees.size)
        val fin = m.trace.last(); val avant = m.trace[m.trace.size - 2]
        assertEquals(Math.sin(Math.toRadians(100.0)), (fin.x - avant.x) / hypot(fin.x - avant.x, fin.z - avant.z), 1e-6)
        // Sans bras lus : tout droit, droite, gauche ; l'angle absent vaut 90 (à droite).
        val defaut = JonctionModele.modele("carrefour")!!
        assertEquals(4, defaut.chaussees.size); assertTrue(defaut.trace.last().x > 100)
        assertTrue(JonctionModele.modele("carrefour", ParamsJonction(angle = -90))!!.trace.last().x < -100)
        // Un bras qui revient en arrière (demi-tour) n'est pas pris.
        assertEquals(2, JonctionModele.modele("carrefour", ParamsJonction(angle = 90, bras = listOf(90, 170)))!!.chaussees.size)
    }

    @Test fun `the preselection puts the car in its lane`() {
        val m = JonctionModele.modele("preselection", ParamsJonction(angle = -90, voieAPrendre = 0))!!
        assertEquals(-lw + lw / 2, m.trace.first().x, 1e-9)
        assertEquals(3.0, m.chaussees[3].voies, 0.0); assertEquals(5, m.chaussees.size)
        assertEquals(lw + lw / 2, JonctionModele.modele("preselection", ParamsJonction(angle = 90, voieAPrendre = 2))!!.trace.first().x, 1e-9)
    }

    @Test fun `the toll plaza has its booths, the u-turn comes back`() {
        val p = JonctionModele.modele("peage")!!
        assertEquals(Cabines(j, 8, lw * 8), p.cabines); assertTrue(p.chaussees[1].esplanade)
        val d = JonctionModele.dessin(p, 1.7)
        assertEquals(9, d.cabines.size); assertNotNull(d.portique)
        val u = JonctionModele.modele("demi_tour")!!
        assertEquals(-10.0, u.trace.last().z, 1e-9); assertTrue(u.trace.last().x < 0); assertTrue(u.chaussees[2].passage)
    }

    @Test fun `the camera puts the road ahead in the frame, farther is higher`() {
        val m = JonctionModele.modele("sortie_droite")!!
        val d = JonctionModele.dessin(m, 16.0 / 9)
        // L'axe de l'autoroute est au milieu ; ce qui est près est en bas du cadre, ce qui est loin monte (et sort par le haut).
        val bord = d.chaussees[0].points
        assertTrue(bord.maxOf { it.y } > 0.9); assertTrue(bord.minOf { it.y } < 0.2)
        assertTrue(d.trace.points.first().y > d.trace.points[d.trace.points.size / 2 - 1].y)
        assertEquals(0.5, bord.map { it.x }.let { (it.min() + it.max()) / 2 }, 0.02)
        // Les tirets : deux lignes pour trois voies ; aucune pour l'anneau d'un rond-point.
        assertEquals(2, d.tirets.size)
        val rp = JonctionModele.dessin(JonctionModele.modele("rond_point")!!, 16.0 / 9)
        assertNotNull(rp.ilot); assertEquals(4, rp.tirets.size)
        // Plus large que haut ou non, x ne change pas ; y s'étire avec le rapport.
        val carre = JonctionModele.dessin(m, 1.0)
        assertEquals(d.trace.points.first().x, carre.trace.points.first().x, 1e-12)
        assertTrue(carre.trace.points.first().y < d.trace.points.first().y)
    }

    @Test fun `the lane code is read as the original wrote it`() {
        assertEquals(listOf(VoieFleche(false, -1), VoieFleche(true, 0), VoieFleche(true, 1)), JonctionModele.voies("l,s*s,sr*r"))
        assertEquals(emptyList<VoieFleche>(), JonctionModele.voies(null)); assertEquals(emptyList<VoieFleche>(), JonctionModele.voies(""))
    }

    @Test fun `the words and the signs of an exit, a roundabout, a fork`() {
        val virage = VirageTrame("arrow-top-right", 600, "Prenez la sortie 12", direction = "Pontoise, Cergy / Beauvais", numeros = listOf("D 14", "N 184", "A 15"), sortie = "12", voies = "s,s,r*r")
        val s = JonctionModele.vue(JonctionTrame("sortie_droite", 600, cote = "d", voies = 3, voiesSortie = 1, ville = "Valombre"), 580.0, virage)
        assertEquals("sortie 12 · Pontoise", s.mot); assertEquals("600 m", s.distance); assertNotNull(s.modele)
        assertEquals(listOf(PanneauJonction("", emptyList(), listOf("Valombre"), 0, false), PanneauJonction("12", listOf("D 14", "N 184"), listOf("Pontoise · Cergy"), 1, true)), s.panneaux)
        assertEquals(listOf(false, false, true), s.voies.map { it.prendre })
        val g = JonctionModele.vue(JonctionTrame("sortie_gauche", 600, cote = "g"), 600.0, VirageTrame("arrow-top-left", 600, "Prenez la sortie"))
        assertEquals("", g.mot); assertEquals(listOf("sortie"), g.panneaux[0].textes); assertEquals(-1, g.panneaux[0].fleche); assertEquals(listOf("toutes directions"), g.panneaux[1].textes)
        assertEquals("2e sortie", JonctionModele.vue(JonctionTrame("rond_point", 300, sortie = 2), 300.0, null).mot)
        assertEquals("1re sortie", JonctionModele.vue(JonctionTrame("rond_point", 300, sortie = 1), 300.0, null).mot)
        assertEquals(emptyList<PanneauJonction>(), JonctionModele.vue(JonctionTrame("rond_point", 300, sortie = 1), 300.0, null).panneaux)
        val b = JonctionModele.vue(JonctionTrame("bifurcation", 900, cote = "g", voies = 4), 900.0, virage)
        assertEquals("restez à gauche", b.mot); assertEquals("", b.panneaux[0].sortie); assertEquals(1, b.panneaux[1].fleche); assertTrue(b.modele!!.trace.last().x < 0)
        assertEquals("restez à droite", JonctionModele.vue(JonctionTrame("bifurcation", 900, cote = "d"), 900.0, null).mot)
        // Dans la jonction : la distance ne descend pas sous zéro ; un modèle inconnu ne dessine rien.
        assertEquals("10 m", JonctionModele.vue(JonctionTrame("carrefour", 0), -40.0, null).distance)
        assertNull(JonctionModele.vue(JonctionTrame("tunnel", 100), 100.0, null).modele)
        // La présélection prend la voie marquée.
        val p = JonctionModele.vue(JonctionTrame("preselection", 200, angle = 90), 200.0, VirageTrame("arrow-right-top", 200, "Tournez à droite", voies = "l,s,r*r"))
        assertEquals(lw + lw / 2, p.modele!!.trace.first().x, 1e-9)
    }
}
