package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Troncon
import work.igor.commun.explorer.guidage.CouleursTrajet.Bande
import work.igor.commun.explorer.guidage.CouleursTrajet.Teintes
import work.igor.commun.guidage.frise.Frise
import work.igor.commun.guidage.frise.TeinteFrise
import work.igor.commun.guidage.frise.Tirets
import work.igor.commun.guidage.frise.TronconFrise
import work.igor.commun.guidage.frise.VueFrise

/** Les couleurs du trajet (croquis 116) : violet vers la prochaine étape, turquoise vers l'arrivée, les bouchons par-dessus. */
class CouleursTrajetTest {
    private val t = Teintes.SOMBRES
    private val m100 = 100.0 / 111_195.08
    /** Une route droite vers le nord sur l'équateur, un point tous les 100 m, 10 km (Mercator = mètres). */
    private val route = List(101) { PointGeo(it * m100, 2.0) }

    private fun croissants(l: List<Pair<Double, String>>) {
        assertTrue("au moins deux arrêts : $l", l.size >= 2)
        assertEquals(0.0, l.first().first, 1e-9); assertEquals(1.0, l.last().first, 1e-9)
        for (i in 1 until l.size) assertTrue("strictement croissants : $l", l[i].first > l[i - 1].first)
    }

    /** La couleur lue à [f] : celle de l'arrêt exact, sinon le plus proche à gauche (les tests visent les arrêts). */
    private fun a(l: List<Pair<Double, String>>, f: Double) = l.last { it.first <= f + 1e-9 }.second

    @Test fun `the pale pair is the one of the interface - Igor's violet towards a waypoint, pale turquoise towards the arrival`() {
        assertEquals("#B48CE0", CouleursTrajet.ETAPE); assertEquals(PaletteExplorer.VIOLET, CouleursTrajet.ETAPE)
        assertEquals("#8BEBFA", CouleursTrajet.ARRIVEE)
        // La frise, la case de manœuvre, la voie conseillée et l'autoradio (sur fond noir) gardent ces deux-là.
        assertEquals(Teintes(CouleursTrajet.ETAPE, CouleursTrajet.ARRIVEE, "#0B1220", CouleursTrajet.ARRIVEE), Teintes.SOMBRES)
    }

    @Test fun `on a light map (day, dawn) the line is deep turquoise with its glow, the violet deeper too (croquis 120, A)`() {
        assertEquals(Teintes("#8A5BD6", "#16A6CF", "#FFFFFF", "#1593C2"), Teintes.CLAIRES)
        assertEquals(Teintes.CLAIRES, Teintes.de(Eclairage.JOUR))
        assertEquals(Teintes.CLAIRES, Teintes.de(Eclairage.AUBE))
        assertTrue(Teintes.CLAIRES.arrivee != Teintes.SOMBRES.arrivee)
    }

    @Test fun `at dusk and at night, before the light is known and on the satellite photos, the pale pair`() {
        assertEquals(Teintes.SOMBRES, Teintes.de(Eclairage.NUIT))
        assertEquals(Teintes.SOMBRES, Teintes.de(Eclairage.CREPUSCULE))
        assertEquals(Teintes.SOMBRES, Teintes.de(null))
        for (e in Eclairage.entries + listOf(null)) assertEquals("$e", Teintes.SOMBRES, Teintes.de(e, satellite = true))
    }

    /** Le contraste (WCAG) de deux couleurs « #rrggbb ». */
    private fun contraste(a: String, b: String): Double {
        fun l(h: String) = listOf(1, 3, 5).map { h.substring(it, it + 2).toInt(16) / 255.0 }
            .map { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
            .let { (r, g, bl) -> 0.2126 * r + 0.7152 * g + 0.0722 * bl }
        val x = l(a); val y = l(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    @Test fun `by day the line stands out from the white and light grey of Mapbox faded, twice as well as the pale one`() {
        for (sol in listOf("#FFFFFF", "#E9E8E5")) {
            val profond = contraste(Teintes.CLAIRES.arrivee, sol)
            assertTrue("$sol : $profond", profond >= 2.2)
            assertTrue("$sol : $profond", profond >= 2 * contraste(Teintes.SOMBRES.arrivee, sol))
            // Le violet du jour, plus soutenu : au moins aussi lisible que le turquoise, bien plus que le violet pâle.
            assertTrue(contraste(Teintes.CLAIRES.etape, sol) >= profond)
            assertTrue(contraste(Teintes.CLAIRES.etape, sol) > contraste(Teintes.SOMBRES.etape, sol) * 1.5)
        }
    }

    @Test fun `the glow of the map line takes the glow colour towards the arrival, the core colour towards a waypoint`() {
        val c = Teintes.CLAIRES
        val coeur = CouleursTrajet.ligne(Itin(route, emptyList()), etapeM = 4000.0, t = c)
        val lueur = CouleursTrajet.ligne(Itin(route, emptyList()), etapeM = 4000.0, t = c, halo = true)
        assertEquals(c.etape, a(coeur, 0.1)); assertEquals(c.etape, a(lueur, 0.1))
        assertEquals(c.arrivee, a(coeur, 0.9)); assertEquals(c.lueur, a(lueur, 0.9))
        assertEquals(coeur.map { it.first }, lueur.map { it.first })
        assertTrue(CouleursTrajet.ligne(Itin(route, emptyList()), null, c, halo = true).isEmpty())
    }

    @Test fun `with a waypoint, violet up to it, a fade just after, then turquoise`() {
        val l = CouleursTrajet.degrade(0.4, t.etape, t.arrivee, emptyList(), 0.08)
        croissants(l)
        assertEquals(t.etape, a(l, 0.0)); assertEquals(t.etape, a(l, 0.4))
        assertEquals(t.arrivee, a(l, 0.48)); assertEquals(t.arrivee, a(l, 1.0))
        assertEquals(listOf(0.0, 0.4, 0.48, 1.0), l.map { it.first }.map { Math.round(it * 1000) / 1000.0 })
    }

    @Test fun `without a waypoint, turquoise everywhere, and a fade from the start colour while it changes`() {
        assertTrue(CouleursTrajet.degrade(null, t.arrivee, t.arrivee, emptyList(), 0.08).all { it.second == t.arrivee })
        val passage = CouleursTrajet.degrade(null, "#80B0D0", t.arrivee, emptyList(), 0.08)
        assertEquals("#80B0D0", passage.first().second)
        assertEquals(t.arrivee, a(passage, 0.08))
    }

    @Test fun `a jam stays red on its length over the leg colour, with ramps outside it`() {
        val trafic = CouleursTrajet.niveaux(listOf(Bande(0.5, 0.6, 2)), rampe = 0.02)
        val l = CouleursTrajet.degrade(0.2, t.etape, t.arrivee, trafic, 0.08)
        croissants(l)
        assertEquals(PaletteExplorer.ROUGE, a(l, 0.5)); assertEquals(PaletteExplorer.ROUGE, a(l, 0.6))
        assertEquals(t.arrivee, a(l, 0.48)); assertEquals(t.arrivee, a(l, 0.62))
        assertEquals(t.etape, a(l, 0.1))
    }

    @Test fun `a slowdown is amber, the worst level wins where they overlap`() {
        val trafic = CouleursTrajet.niveaux(listOf(Bande(0.3, 0.7, 1), Bande(0.45, 0.55, 2)), rampe = 0.02)
        val l = CouleursTrajet.degrade(null, t.arrivee, t.arrivee, trafic, 0.08)
        assertEquals(PaletteExplorer.AMBRE, a(l, 0.35)); assertEquals(PaletteExplorer.ROUGE, a(l, 0.5)); assertEquals(PaletteExplorer.AMBRE, a(l, 0.65))
        assertEquals(t.arrivee, a(l, 0.75))
    }

    @Test fun `the map line takes the waypoint along the route, the fade lasting 300 m`() {
        val l = CouleursTrajet.ligne(Itin(route, emptyList()), etapeM = 4000.0, t = t)
        croissants(l)
        assertEquals(t.etape, a(l, 0.4)); assertEquals(t.arrivee, a(l, 0.43))
        assertEquals(0.03, l.first { it.second == t.arrivee }.first - 0.4, 1e-6)
    }

    @Test fun `the map line keeps the traffic and is plain turquoise when nothing changes along it`() {
        assertTrue(CouleursTrajet.ligne(Itin(route, emptyList()), null, t).isEmpty())
        val l = CouleursTrajet.ligne(Itin(route, listOf(Troncon(40, 60, 2, 120, "jam"))), null, t)
        assertEquals(PaletteExplorer.ROUGE, a(l, 0.5)); assertEquals(t.arrivee, a(l, 0.1)); assertEquals(t.arrivee, a(l, 0.9))
    }

    @Test fun `the bar takes the next waypoint and the jams from the landmarks`() {
        val reperes = listOf(Repere(0.2, "ralenti", "Ralenti", fin = 0.25), Repere(0.4, "etape", "Boulangerie"), Repere(0.6, "bouchon", "Bouchon", fin = 0.7),
            Repere(0.8, "etape", "Plus loin"), Repere(0.9, "radar", "Radar"))
        val l = CouleursTrajet.barre(reperes, t.etape, t.arrivee)
        croissants(l)
        assertEquals(t.etape, a(l, 0.1)); assertEquals(PaletteExplorer.AMBRE, a(l, 0.22)); assertEquals(t.etape, a(l, 0.4))
        assertEquals(t.arrivee, a(l, 0.5)); assertEquals(PaletteExplorer.ROUGE, a(l, 0.65)); assertEquals(t.arrivee, a(l, 0.85))
    }

    @Test fun `colours are mixed in a straight line, never through grey`() {
        assertEquals("#75b3d2", CouleursTrajet.melange("#36D9C4", "#B48CE0", 0.5))
        assertEquals("#a0bced", CouleursTrajet.melange(CouleursTrajet.ETAPE, CouleursTrajet.ARRIVEE, 0.5))
        assertEquals("#36d9c4", CouleursTrajet.melange("#36D9C4", "#B48CE0", 0.0))
        assertEquals("#b48ce0", CouleursTrajet.melange("#36D9C4", "#B48CE0", 1.0))
    }

    private fun vue(versEtape: Boolean, etapeX: Double?, troncons: List<TronconFrise> = emptyList()) =
        VueFrise("", 0.0, 30_000.0, false, Tirets(false, 0.0), troncons, emptyList(), emptyList(), versEtape = versEtape, etapeX = etapeX)

    @Test fun `the frise is violet up to a waypoint inside it, all violet when it lies beyond, turquoise without`() {
        val dedans = CouleursTrajet.frise(vue(true, Frise.ICI + 0.5 * (Frise.BOUT - Frise.ICI)), t.etape, t.arrivee, avecTrafic = false)
        assertEquals(t.etape, a(dedans, 0.5)); assertEquals(t.arrivee, a(dedans, 0.6))
        assertTrue(CouleursTrajet.frise(vue(true, null), t.etape, t.arrivee, false).all { it.second == t.etape })
        assertTrue(CouleursTrajet.frise(vue(false, null), t.arrivee, t.arrivee, false).all { it.second == t.arrivee })
    }

    @Test fun `on the Explorer bar the frise jams are painted in the line`() {
        val j = TronconFrise(Frise.ICI + 0.5 * (Frise.BOUT - Frise.ICI), Frise.ICI + 0.6 * (Frise.BOUT - Frise.ICI), 0.01, 2, TeinteFrise.Bouchon)
        val l = CouleursTrajet.frise(vue(false, null, listOf(j)), t.arrivee, t.arrivee, avecTrafic = true)
        assertEquals(PaletteExplorer.ROUGE, a(l, 0.55))
    }

    private fun Itin(trace: List<PointGeo>, bouchons: List<Troncon>) = work.igor.commun.explorer.Itineraire(
        trace, 10_000.0, 600.0, 0.0, null, "car", null, emptyList(), bouchons,
    )
}
