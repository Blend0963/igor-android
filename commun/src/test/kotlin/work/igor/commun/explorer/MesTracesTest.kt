package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** « Mes tracés » : nom, couleur, affiché ou masqué (conception GPS du 10 décembre 2026, § 4). Lieux inventés. */
class MesTracesTest {
    private val ligne = listOf(PointGeo(45.0, 6.0), PointGeo(45.001, 6.001))
    private fun t(nom: String) = TraceGpx(nom, listOf(ligne), emptyList(), 1.2, 30.0)

    @Test fun `un ancien fichier se relit - nom garde, couleur par defaut, affiche`() {
        val ancien = """[{"nom":"Boucle du plateau","km":4.2,"montee":120.0,"lignes":[[[6.0,45.0],[6.001,45.001]]],"reperes":[[6.0,45.0,"Source"]]}]"""
        val l = TracesGardees.lis(ancien)
        assertEquals(1, l.size)
        assertEquals("Boucle du plateau", l[0].nom)
        assertEquals(Gpx.COULEUR, l[0].couleur)
        assertTrue(l[0].visible)
        assertEquals("Source", l[0].reperes.single().second)
    }

    @Test fun `une couleur inconnue dans le fichier redevient la couleur par defaut`() {
        val l = TracesGardees.lis("""[{"nom":"X","couleur":"#123456","visible":false,"lignes":[[[6.0,45.0],[6.001,45.001]]]}]""")
        assertEquals(Gpx.COULEUR, l[0].couleur)
        assertFalse(l[0].visible)
    }

    @Test fun `chaque nouveau trace prend la premiere couleur libre`() {
        var l = emptyList<TraceGpx>()
        l = TracesGardees.ajoute(l, t("Un"))
        l = TracesGardees.ajoute(l, t("Deux"))
        assertEquals(listOf(TracesGardees.COULEURS[0], TracesGardees.COULEURS[1]), l.map { it.couleur })
        // La première rendue libre (Un supprimé) est reprise.
        l = l.filter { it.nom != "Un" }
        l = TracesGardees.ajoute(l, t("Trois"))
        assertEquals(TracesGardees.COULEURS[0], l.last().couleur)
        // Le même nom réimporté garde sa couleur et se réaffiche.
        l = TracesGardees.change(l, l.first { it.nom == "Deux" }, visible = false).first
        l = TracesGardees.ajoute(l, t("Deux"))
        assertEquals(TracesGardees.COULEURS[1], l.last().couleur)
        assertTrue(l.last().visible)
        // Huit couleurs, toutes différentes, dans la palette d'Igor.
        assertEquals(8, TracesGardees.COULEURS.toSet().size)
    }

    @Test fun `renommer - nettoye, jamais vide, jamais le nom d un autre`() {
        var l = listOf(t("Boucle"), t("Crête"))
        val (l2, r) = TracesGardees.renomme(l, l[1], "  Tour   des crêtes ")
        assertEquals("Tour des crêtes", r.nom); assertEquals("Tour des crêtes", l2[1].nom)
        l = l2
        assertEquals(l, TracesGardees.renomme(l, l[0], "   ").first)
        assertEquals("Tour des crêtes 2", TracesGardees.renomme(l, l[0], "Tour des crêtes").second.nom)
        assertEquals(TracesGardees.NOM_MAX, TracesGardees.renomme(l, l[0], "x".repeat(200)).second.nom.length)
    }

    @Test fun `couleur et visibilite par trace, ecrites puis relues`() {
        var l = TracesGardees.ajoute(TracesGardees.ajoute(emptyList(), t("A")), t("B"))
        l = TracesGardees.change(l, l[0], couleur = PaletteExplorer.VIOLET, visible = false).first
        // Une couleur hors de la palette est refusée.
        l = TracesGardees.change(l, l[1], couleur = "#000000").first
        assertEquals(PaletteExplorer.VIOLET, l[0].couleur); assertFalse(l[0].visible)
        assertEquals(TracesGardees.COULEURS[1], l[1].couleur)
        assertEquals(l, TracesGardees.lis(TracesGardees.enTexte(l)))
    }

    @Test fun `un fichier demesure est relu dans les bornes de l import`() {
        val ligne = (0 until Gpx.POINTS_MAX + 500).joinToString(",") { "[2.0,48.${it % 9000}]" }
        val reperes = (0 until Gpx.REPERES_MAX + 50).joinToString(",") { "[2.0,48.0,\"${"x".repeat(100)}\"]" }
        val json = """[{"nom":"Long","lignes":[[$ligne]],"reperes":[$reperes]}]"""
        val t = TracesGardees.lis(json).single()
        assertTrue(t.lignes.sumOf { it.size } <= Gpx.POINTS_MAX)
        assertEquals(Gpx.REPERES_MAX, t.reperes.size)
        assertTrue(t.reperes.all { it.second.length <= 40 })
    }
}
