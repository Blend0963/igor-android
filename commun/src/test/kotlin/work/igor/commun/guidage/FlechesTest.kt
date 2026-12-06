package work.igor.commun.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les points d'un tracé SVG (extrémités et points de contrôle), pour vérifier que rien ne sort de la grille. */
internal fun pointsDe(d: String): List<Pair<Double, Double>> {
    val jetons = Regex("[MLHVQCATSZmlhvqcatsz]|-?\\d*\\.?\\d+(?:e-?\\d+)?").findAll(d).map { it.value }.toList()
    val out = mutableListOf<Pair<Double, Double>>()
    var x = 0.0; var y = 0.0; var i = 0; var cmd = 'M'
    fun n() = jetons[i++].toDouble()
    while (i < jetons.size) {
        val t = jetons[i]
        if (t[0].isLetter()) { cmd = t[0]; i++; if (cmd == 'Z' || cmd == 'z') continue }
        when (cmd) {
            'M', 'L', 'T' -> { x = n(); y = n(); out += x to y }
            'H' -> { x = n(); out += x to y }
            'V' -> { y = n(); out += x to y }
            'Q' -> { out += n() to n(); x = n(); y = n(); out += x to y }
            'C' -> { out += n() to n(); out += n() to n(); x = n(); y = n(); out += x to y }
            'A' -> { n(); n(); n(); n(); n(); x = n(); y = n(); out += x to y }
            else -> error("commande $cmd")
        }
    }
    return out
}

class FlechesTest {
    private val tailles = listOf(false, true)

    /** Tous les points des formes, avec la demi-largeur du trait. */
    private fun etendue(d: Dessin): List<Triple<Double, Double, Double>> = d.formes.flatMap { f ->
        when (f) {
            // Le liseré (couleur du fond) peut déborder : il ne se voit pas sur la tuile.
            is Forme.Trait -> pointsDe(f.d).map { Triple(it.first, it.second, if (f.encre == Encre.Fond) 0.0 else f.largeur / 2) }
            is Forme.Plein -> pointsDe(f.d).map { Triple(it.first, it.second, f.contour / 2) }
            is Forme.Rond -> listOf(Triple(f.cx - f.r, f.cy - f.r, (f.largeur ?: 0.0) / 2), Triple(f.cx + f.r, f.cy + f.r, (f.largeur ?: 0.0) / 2))
            is Forme.Lettre -> listOf(Triple(f.x, f.y, 0.0))
        }
    }

    @Test fun `chaque manoeuvre se dessine dans sa grille, rien hors du cadre, aux deux tailles`() {
        val cas = Pictos.NOUVEAUX.map { Triple(it, null as Int?, null as Int?) } + (1..7).map { Triple(Pictos.ROND_POINT, it, null) } +
            listOf(-180, -135, -90, -45, 0, 45, 90, 135, 180, 270, -300).map { Triple(Pictos.ROND_POINT, 2, it) }
        for ((p, rang, angle) in cas) for (simple in tailles) {
            val d = Fleches.dessin(p, simple, rang, angle)
            assertTrue(p, d.formes.isNotEmpty())
            for ((x, y, w) in etendue(d)) {
                // Le centre du trait dans la marge de 4 (2 pour les bouts ronds des routes), et son bord dans la grille.
                assertTrue("$p $rang $angle : ($x, $y)", x - w >= 0.0 && x + w <= 48.0 && y - w >= 0.0 && y + w <= 48.0)
                assertTrue("$p $rang $angle : ($x, $y) dans la marge", x in 1.5..46.5 && y in 1.5..46.5)
            }
        }
    }

    @Test fun `le chemin est toujours dessine, avec sa pointe, et seul en petit`() {
        for (p in Pictos.NOUVEAUX.filter { it != Pictos.FERRY && !Pictos.estArrivee(it) && it != Pictos.ETAPE }) {
            val grand = Fleches.dessin(p)
            val petit = Fleches.dessin(p, simple = true)
            assertTrue(p, grand.formes.any { it is Forme.Plein && it.pointe })
            assertTrue(p, grand.formes.any { it is Forme.Trait && it.chemin && it.encre == Encre.Chemin })
            // En petit : pas de route quittée, le chemin plus épais (7).
            if (p != Pictos.ROND_POINT && p != Pictos.PEAGE) assertFalse(p, petit.formes.any { it is Forme.Trait && it.encre == Encre.Contexte })
            assertTrue(p, petit.formes.any { it is Forme.Trait && it.chemin && it.largeur == 7.0 })
        }
    }

    @Test fun `a gauche est le miroir exact de a droite, le demi-tour se fait par la gauche`() {
        for (n in listOf("leger", "tourner", "fort", "sortie", "insertion", "fourche")) {
            val g = Fleches.dessin("$n-gauche"); val d = Fleches.dessin("$n-droite")
            assertTrue(n, g.miroir); assertFalse(n, d.miroir)
            assertEquals(n, d.formes, g.formes)
        }
        assertFalse(Fleches.dessin(Pictos.DEMI_TOUR).miroir)
        val pointe = Fleches.dessin(Pictos.DEMI_TOUR).formes.filterIsInstance<Forme.Plein>().first { it.pointe }
        assertTrue(pointsDe(pointe.d).first().first < 24)
    }

    @Test fun `les anciens noms sont toujours lus, un inconnu va tout droit`() {
        for ((ancien, nouveau) in Pictos.ANCIENS) assertEquals(Fleches.dessin(nouveau), Fleches.dessin(ancien))
        assertEquals(Pictos.TOUT_DROIT, Pictos.normalise("inconnu"))
        assertEquals(Pictos.ROND_POINT, Pictos.normalise("rotate-left"))
        assertTrue(Pictos.estArrivee("flag-checkered")); assertTrue(Pictos.estArrivee("arrivee-gauche")); assertFalse(Pictos.estArrivee("etape"))
        assertEquals(-1, Pictos.cote("sortie-gauche")); assertEquals(1, Pictos.cote("arrow-top-right")); assertEquals(0, Pictos.cote("tout-droit"))
        assertEquals(Encre.Arrivee, Pictos.teinte("arrivee-droite")); assertEquals(Encre.Etape, Pictos.teinte("etape")); assertEquals(Encre.Chemin, Pictos.teinte("peage"))
    }

    private fun pointeDe(d: Dessin) = pointsDe(d.formes.filterIsInstance<Forme.Plein>().first { it.pointe }.d)

    @Test fun `le rond-point sort a son angle reel et ecrit son numero dans l'ilot`() {
        val droite = pointeDe(Fleches.dessin(Pictos.ROND_POINT, rang = 1, angle = 90))
        assertTrue(droite.all { it.first > 30 })
        val face = pointeDe(Fleches.dessin(Pictos.ROND_POINT, rang = 2, angle = 0))
        assertTrue(face.all { it.second < 16 })
        val gauche = pointeDe(Fleches.dessin(Pictos.ROND_POINT, rang = 3))
        assertTrue(gauche.all { it.first < 18 })
        // Sans angle : les branches régulières de quatre branches (1re à droite, 2e en face, 3e à gauche).
        assertEquals(listOf(90.0, 0.0, -90.0), Fleches.branchesRegulieres(4))
        val n = Fleches.dessin(Pictos.ROND_POINT, rang = 4).formes.filterIsInstance<Forme.Lettre>().single()
        assertEquals("4", n.texte); assertEquals(24.0, n.x, 0.0)
        // En petit : l'anneau, sans numéro.
        val petit = Fleches.dessin(Pictos.ROND_POINT, simple = true, rang = 4)
        assertTrue(petit.formes.none { it is Forme.Lettre }); assertNotNull(petit.formes.filterIsInstance<Forme.Rond>().firstOrNull())
        // Le demi-tour au rond-point : la sortie juste à gauche de l'entrée.
        assertTrue(pointeDe(Fleches.dessin(Pictos.ROND_POINT, angle = 180)).all { it.second > 25 })
    }

    @Test fun `les fleches de voie tiennent dans leur case, partent du meme pied`() {
        for (s in SensVoie.entries) {
            val d = Fleches.voie(s)
            assertEquals(24.0, d.largeur, 0.0); assertEquals(30.0, d.hauteur, 0.0)
            val trait = d.formes.filterIsInstance<Forme.Trait>().single()
            val pied = pointsDe(trait.d).first()
            assertEquals(28.0, pied.second, 0.0)
            assertEquals(if (s == SensVoie.DemiTour) 15.0 else 12.0, pied.first, 0.0)
            for ((x, y) in pointsDe(trait.d) + pointeDe(d)) assertTrue("$s ($x, $y)", x in 2.0..22.0 && y in 2.0..28.0)
        }
        assertTrue(Fleches.voie(SensVoie.Gauche).miroir); assertFalse(Fleches.voie(SensVoie.Droite).miroir)
    }
}

class CodeVoiesTest {
    @Test fun `toutes les lettres d'une voie sont lues, et la fleche a suivre`() {
        val v = CodeVoies.lire("ls*l,s,sr,ul*u,sd*s")
        assertEquals(5, v.size)
        assertEquals(VoieLue(listOf(SensVoie.Gauche, SensVoie.ToutDroit), SensVoie.Gauche), v[0])
        assertEquals(VoieLue(listOf(SensVoie.ToutDroit)), v[1])
        assertEquals(listOf(SensVoie.ToutDroit, SensVoie.Droite), v[2].sens); assertFalse(v[2].conseillee)
        assertEquals(VoieLue(listOf(SensVoie.DemiTour, SensVoie.Gauche), SensVoie.DemiTour), v[3])
        assertEquals(listOf(SensVoie.Droite, SensVoie.ToutDroit), CodeVoies.lire("sr*s")[0].dessus.let { listOf(it[0], it[1]) })
        assertEquals(listOf(SensVoie.ToutDroit, SensVoie.FortDroite), CodeVoies.lire("sd")[0].sens)
    }

    @Test fun `une case plus petite la ou la hauteur manque, jamais sous 20`() {
        val v = CodeVoies.lire("s,s,sr*r")
        assertEquals(36.0, CodeVoies.barre(v, 224.0).case, 0.0)
        val b = CodeVoies.barre(v, 224.0, caseMax = 28.0)
        assertEquals(28.0, b.case, 0.0); assertEquals(28.0 * 1.2, b.hauteur, 1e-9)
        assertEquals(20.0, CodeVoies.barre(v, 224.0, caseMax = 5.0).case, 0.0)
        assertTrue(CodeVoies.barre(CodeVoies.lire(List(12) { "s" }.joinToString(",")), 224.0, 28.0).largeur <= 224.0)
    }

    @Test fun `un code vide, inconnu ou trop long reste sage`() {
        assertEquals(emptyList<VoieLue>(), CodeVoies.lire(null))
        assertEquals(emptyList<VoieLue>(), CodeVoies.lire(""))
        assertEquals(listOf(VoieLue(listOf(SensVoie.ToutDroit))), CodeVoies.lire("xyz"))
        // La flèche à suivre fait toujours partie des flèches de sa voie.
        assertEquals(VoieLue(listOf(SensVoie.ToutDroit, SensVoie.Droite), SensVoie.Droite), CodeVoies.lire("s*r")[0])
        assertEquals(12, CodeVoies.lire(List(20) { "s" }.joinToString(",")).size)
    }

    @Test fun `la largeur des cases suit la place, et rien n'est coupe de 1 a 12 voies`() {
        for (place in listOf(224.0, 345.0, 210.0, 160.0)) for (n in 1..12) {
            for (go in listOf(0, n - 1, n / 2)) {
                val voies = CodeVoies.lire((0 until n).joinToString(",") { if (it == go) "s*s" else "s" })
                val b = CodeVoies.barre(voies, place)
                assertTrue("$place $n : ${b.largeur}", b.largeur <= place + 1e-6)
                assertTrue(b.case in CodeVoies.MIN..CodeVoies.MAX)
                assertEquals(b.case * 1.2, b.hauteur, 1e-9)
                assertEquals(n, b.avant + b.voies.size + b.apres)
                assertTrue("la conseillée est montrée", b.voies.any { it.conseillee })
            }
        }
    }

    @Test fun `trop de voies - les conseillees et une voisine de chaque cote, des compteurs pour le reste`() {
        val voies = CodeVoies.lire("l,s,s,s,s,s,s,s,s,s,s*s,sd*s")
        val b = CodeVoies.barre(voies, 224.0)
        assertEquals(9, b.avant); assertEquals(0, b.apres); assertEquals(3, b.voies.size)
        assertEquals(36.0, b.case, 0.0)
        // Assez de place : tout est montré, cases de 224 / 9.
        val neuf = CodeVoies.barre(CodeVoies.lire("l,l,s,s,s,s,s*s,s*s,r"), 224.0)
        assertEquals(0, neuf.avant + neuf.apres); assertEquals(224.0 / 9, neuf.case, 1e-9)
        // Une voie : la plus grande case.
        assertEquals(36.0, CodeVoies.barre(CodeVoies.lire("s*s"), 224.0).case, 0.0)
        // Douze voies toutes conseillées dans une petite place : une fenêtre qui tient.
        val toutes = CodeVoies.barre(CodeVoies.lire(List(12) { "s*s" }.joinToString(",")), 224.0)
        assertTrue(toutes.largeur <= 224.0); assertTrue(toutes.avant + toutes.apres > 0)
    }
}
