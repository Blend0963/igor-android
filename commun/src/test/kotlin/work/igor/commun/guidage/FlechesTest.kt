package work.igor.commun.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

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

/** La tête d'une flèche pleine : (coin gauche, pointe, coin droit), lus dans sa forme (voir FormePleine.fleche). */
internal fun teteDe(f: Forme.Fleche): Triple<Pair<Double, Double>, Pair<Double, Double>, Pair<Double, Double>> {
    val p = pointsDe(f.contour)
    val m = (p.size - 3) / 2
    return Triple(p[m], p[m + 1], p[m + 2])
}

private fun dist(a: Pair<Double, Double>, b: Pair<Double, Double>) = Math.hypot(a.first - b.first, a.second - b.second)

class FlechesTest {
    private val tailles = listOf(false, true)

    /** Tous les points des formes, avec la demi-largeur du trait (la pastille du rond-point est à part). */
    private fun etendue(d: Dessin): List<Triple<Double, Double, Double>> = d.formes.flatMap { f ->
        when (f) {
            is Forme.Trait -> pointsDe(f.d).map { Triple(it.first, it.second, f.largeur / 2) }
            is Forme.Plein -> pointsDe(f.d).map { Triple(it.first, it.second, f.contour / 2) }
            // Le liseré (couleur du fond) peut déborder : il ne se voit pas sur la tuile.
            is Forme.Fleche -> pointsDe(f.contour).map { Triple(it.first, it.second, 0.0) }
            is Forme.Rond -> listOf(Triple(f.cx - f.r, f.cy - f.r, (f.largeur ?: 0.0) / 2), Triple(f.cx + f.r, f.cy + f.r, (f.largeur ?: 0.0) / 2))
            is Forme.Lettre -> listOf(Triple(f.x, f.y, 0.0))
            is Forme.Pastille -> emptyList()
        }
    }

    private val tousLesCas = Pictos.NOUVEAUX.map { Triple(it, null as Int?, null as Int?) } + (1..7).map { Triple(Pictos.ROND_POINT, it, null) } +
        listOf(-180, -135, -90, -45, 0, 30, 45, 60, 90, 135, 180, 270, -300).map { Triple(Pictos.ROND_POINT, 2, it) }

    @Test fun `chaque manoeuvre se dessine dans sa grille, rien hors du cadre, aux deux tailles`() {
        for ((p, rang, angle) in tousLesCas) for (simple in tailles) {
            val d = Fleches.dessin(p, simple, rang, angle)
            assertTrue(p, d.formes.isNotEmpty())
            for ((x, y, w) in etendue(d)) {
                assertTrue("$p $rang $angle : ($x, $y)", x - w >= 0.0 && x + w <= 48.0 && y - w >= 0.0 && y + w <= 48.0)
            }
        }
    }

    @Test fun `une fleche est une seule forme fermee, jamais un trait et une tete a part`() {
        for ((p, rang, angle) in tousLesCas) for (simple in tailles) {
            val d = Fleches.dessin(p, simple, rang, angle)
            for (f in d.formes.filterIsInstance<Forme.Fleche>()) {
                assertTrue(p, f.contour.startsWith("M") && f.contour.endsWith("Z"))
                assertEquals("$p : un seul chemin", 1, f.contour.count { it == 'M' })
                assertEquals("$p : rien que des droites", 0, f.contour.count { it in "QCAHV" })
            }
            // Le chemin à prendre n'est plus jamais peint en trait + pointe (l'arrivée et l'étape : une tige et une épingle, sans pointe).
            if (!Pictos.estArrivee(p) && p != Pictos.ETAPE) assertTrue(p, d.formes.none { it is Forme.Trait && it.chemin && it.encre == Encre.Chemin })
            assertTrue(p, d.formes.none { it is Forme.Plein && it.pointe })
        }
    }

    @Test fun `la tete de manoeuvre fait 9 de long et 18 de large, le trait 4,4 (croquis 172)`() {
        // Le rond-point aussi (croquis 125, Ra) : la tête de sa sortie est celle des virages.
        for (p in Pictos.NOUVEAUX.filter { it != Pictos.FERRY && !Pictos.estArrivee(it) && it != Pictos.ETAPE }) {
            val f = Fleches.dessin(p).formes.filterIsInstance<Forme.Fleche>().single()
            assertEquals(p, 4.4, f.trait, 0.0); assertEquals(9.0, f.tete, 0.0); assertEquals(18.0, f.largeurTete, 0.0)
            val (g, pointe, dr) = teteDe(f)
            assertEquals(p, 18.0, dist(g, dr), 0.05)
            assertEquals(p, 9.0, dist(pointe, Pair((g.first + dr.first) / 2, (g.second + dr.second) / 2)), 0.05)
            val pts = pointsDe(f.contour)
            assertEquals(p, 4.4, dist(pts.first(), pts.last()), 0.05)
            // La pointe peinte : un chevron ouvert de trois points, dont le sommet est le bout de l'axe (croquis 172, planche J).
            val ch = pointsDe(f.pointe)
            assertEquals(p, 3, ch.size)
            assertEquals(p, 0.0, dist(ch[1], pointe), 0.05)
            assertEquals(p, 18.0, dist(ch[0], ch[2]), 0.05)
        }
    }

    @Test fun `le chemin est toujours dessine, avec sa pointe, et seul en petit`() {
        for (p in Pictos.NOUVEAUX.filter { it != Pictos.FERRY && !Pictos.estArrivee(it) && it != Pictos.ETAPE }) {
            val grand = Fleches.dessin(p)
            val petit = Fleches.dessin(p, simple = true)
            assertTrue(p, grand.formes.any { it is Forme.Fleche && it.encre == Encre.Chemin })
            // Plus de liseré (croquis 172) : rien ne se superpose ; en petit, pas de route quittée, le chemin plus épais.
            assertTrue(p, grand.formes.filterIsInstance<Forme.Fleche>().all { it.lisere == 0.0 })
            if (p != Pictos.ROND_POINT && p != Pictos.PEAGE) assertFalse(p, petit.formes.any { it is Forme.Trait && it.encre == Encre.Contexte })
            assertTrue(p, petit.formes.any { it is Forme.Fleche && it.trait == Fleches.TRAIT_SIMPLE })
        }
    }

    @Test fun `a gauche est le miroir exact de a droite, le demi-tour se fait par la gauche`() {
        for (n in listOf("leger", "tourner", "fort", "sortie", "insertion", "fourche")) {
            val g = Fleches.dessin("$n-gauche"); val d = Fleches.dessin("$n-droite")
            assertTrue(n, g.miroir); assertFalse(n, d.miroir)
            assertEquals(n, d.formes, g.formes)
        }
        assertFalse(Fleches.dessin(Pictos.DEMI_TOUR).miroir)
        assertTrue(pointeDe(Fleches.dessin(Pictos.DEMI_TOUR)).first < 24)
    }

    @Test fun `les anciens noms sont toujours lus, un inconnu va tout droit`() {
        for ((ancien, nouveau) in Pictos.ANCIENS) assertEquals(Fleches.dessin(nouveau), Fleches.dessin(ancien))
        assertEquals(Pictos.TOUT_DROIT, Pictos.normalise("inconnu"))
        assertEquals(Pictos.ROND_POINT, Pictos.normalise("rotate-left"))
        assertTrue(Pictos.estArrivee("flag-checkered")); assertTrue(Pictos.estArrivee("arrivee-gauche")); assertFalse(Pictos.estArrivee("etape"))
        assertEquals(-1, Pictos.cote("sortie-gauche")); assertEquals(1, Pictos.cote("arrow-top-right")); assertEquals(0, Pictos.cote("tout-droit"))
        assertEquals(Encre.Arrivee, Pictos.teinte("arrivee-droite")); assertEquals(Encre.Etape, Pictos.teinte("etape")); assertEquals(Encre.Chemin, Pictos.teinte("peage"))
    }

    /** La pointe du chemin (le sommet de la tête). */
    private fun pointeDe(d: Dessin) = teteDe(d.formes.filterIsInstance<Forme.Fleche>().last()).second

    @Test fun `le rond-point sort a son angle reel, son numero dans une pastille au coin`() {
        assertTrue(pointeDe(Fleches.dessin(Pictos.ROND_POINT, rang = 1, angle = 90)).first > 38)
        assertTrue(pointeDe(Fleches.dessin(Pictos.ROND_POINT, rang = 2, angle = 0)).second < 8)
        assertTrue(pointeDe(Fleches.dessin(Pictos.ROND_POINT, rang = 3)).first < 10)
        // Sans angle : les branches régulières de quatre branches (1re à droite, 2e en face, 3e à gauche).
        assertEquals(listOf(90.0, 0.0, -90.0), Fleches.branchesRegulieres(4))
        val d = Fleches.dessin(Pictos.ROND_POINT, rang = 4)
        assertTrue("plus de numéro dans l'îlot", d.formes.none { it is Forme.Lettre })
        val p = d.formes.last() as Forme.Pastille
        assertEquals("4", p.texte)
        // Au coin haut-droit de la tuile, peinte par-dessus tout le reste.
        assertTrue(p.cx > 44 && p.cy < 4)
        // Le demi-tour au rond-point : la sortie juste à gauche de l'entrée.
        assertTrue(pointeDe(Fleches.dessin(Pictos.ROND_POINT, angle = 180)).second > 25)
        // Sans rang, pas de pastille.
        assertTrue(Fleches.dessin(Pictos.ROND_POINT, angle = 90).formes.none { it is Forme.Pastille })
    }

    @Test fun `le numero du rond-point n'est jamais sous le trait, en grand comme en petit`() {
        for (simple in tailles) for (rang in 1..9) for (angle in listOf(null, -170, -135, -90, -45, -20, 0, 20, 30, 45, 60, 90, 135, 170, 180)) {
            val d = Fleches.dessin(Pictos.ROND_POINT, simple, rang, angle)
            val p = d.formes.filterIsInstance<Forme.Pastille>().single()
            assertEquals(rang.toString(), p.texte)
            for (f in d.formes.filterIsInstance<Forme.Fleche>()) for (q in pointsDe(f.contour)) {
                assertTrue("$simple $rang $angle : $q", dist(q, Pair(p.cx, p.cy)) > p.r + f.lisere / 2 + 0.5)
            }
        }
    }

    @Test fun `le peage est la fleche tout droit et une pastille euro, sans rouge ni barriere (croquis 125, Pb)`() {
        for (simple in tailles) {
            val d = Fleches.dessin(Pictos.PEAGE, simple)
            assertTrue("plus de rouge, de barre blanche ni de cabine", d.formes.none { it is Forme.Trait || it is Forme.Plein || it is Forme.Rond })
            val f = d.formes.filterIsInstance<Forme.Fleche>().single()
            assertEquals("tout droit", "M24 44V4", f.axe)
            assertEquals(if (simple) Fleches.TRAIT_SIMPLE else Fleches.TRAIT, f.trait, 0.0)
            assertEquals(if (simple) 0.0 else Fleches.LISERE, f.lisere, 0.0)
            // La pastille « € » : celle du numéro du rond-point, au même coin, peinte par-dessus.
            val p = d.formes.last() as Forme.Pastille
            assertEquals("€", p.texte)
            val numero = Fleches.dessin(Pictos.ROND_POINT, simple, rang = 4).formes.last() as Forme.Pastille
            assertEquals(numero.copy(texte = "€"), p)
            for (q in pointsDe(f.contour)) assertTrue("$simple $q", dist(q, Pair(p.cx, p.cy)) > p.r + f.lisere / 2 + 0.5)
        }
    }

    @Test fun `rond-point Ra - la sortie entiere, de la taille des virages, dans la tuile, pour les sorties 1 a 6`() {
        val cas = (1..6).map { it to null as Int? } + listOf(4 to 180, 2 to 60, 3 to -60, 2 to 0, 5 to -150, 2 to 150)
        for ((rang, angle) in cas) {
            val d = Fleches.dessin(Pictos.ROND_POINT, rang = rang, angle = angle)
            val f = d.formes.filterIsInstance<Forme.Fleche>().single()
            assertEquals(Fleches.TRAIT, f.trait, 0.0); assertEquals(Fleches.TETE, f.tete, 0.0); assertEquals(Fleches.TETE_LARGEUR, f.largeurTete, 0.0)
            // La tête entière : ses trois points dans la tuile (1,5 de marge), rien de rogné.
            val (g, pointe, dr) = teteDe(f)
            for (q in listOf(g, pointe, dr)) assertTrue("$rang $angle : $q", q.first in 1.5..46.5 && q.second in 1.5..46.5)
            assertEquals("$rang $angle", Fleches.TETE_LARGEUR, dist(g, dr), 0.05)
            // Le chiffre en pastille, au coin opposé à la sortie : jamais sous la flèche.
            val p = d.formes.last() as Forme.Pastille
            assertEquals(rang.toString(), p.texte)
            assertTrue("$rang $angle : la pastille à un coin haut", p.cy < 0 && (p.cx < 0 || p.cx > 48))
            if (abs(pointe.first - 24) > 8) assertTrue("$rang $angle : pastille du côté opposé", (p.cx - 24) * (pointe.first - 24) < 0)
            // Le petit anneau (rayon 7) poussé à l'opposé de la sortie, de petites branches grises soudées à lui.
            val anneau = d.formes.filterIsInstance<Forme.Rond>().single()
            assertEquals(7.0, anneau.r, 0.0); assertEquals(Encre.Contexte, anneau.encre)
            // Retour du 22 déc. : la pointe ne se confond jamais avec l'anneau, ses coins en sont à 5 au moins.
            val centre = Pair(anneau.cx, anneau.cy)
            for (q in listOf(g, dr)) assertTrue("$rang $angle : la pointe trop près de l'anneau", dist(q, centre) >= anneau.r + 5)
            if (abs(pointe.first - 24) > 8) assertTrue("$rang $angle : anneau décalé", (anneau.cx - 24) * (pointe.first - 24) < 0)
            for (b in d.formes.filterIsInstance<Forme.Trait>()) {
                assertEquals(Encre.Contexte, b.encre)
                val (a, z) = pointsDe(b.d).let { it.first() to it.last() }
                assertTrue("$rang $angle : petite branche", dist(a, z) <= 7.01)
                assertEquals("$rang $angle : la branche part de l'anneau", anneau.r, dist(a, centre), 0.05)
            }
        }
        // Le demi-tour : l'entrée et la sortie écartées, les deux têtes ne se touchent pas (la sortie redescend à gauche).
        val demi = teteDe(Fleches.dessin(Pictos.ROND_POINT, rang = 4, angle = 180).formes.filterIsInstance<Forme.Fleche>().single())
        assertTrue(demi.second.first < 20 && demi.second.second > 25)
        // Une sortie presque en face de l'entrée s'en écarte aussi : la tête ne touche jamais le pied de l'entrée.
        for (angle in listOf(140, 150, 160, 170, 179, -179, -170, -160, -150, -140, 180)) for (simple in tailles) {
            val f = Fleches.dessin(Pictos.ROND_POINT, simple, 3, angle).formes.filterIsInstance<Forme.Fleche>().single()
            val (ex, ey) = pointsDe(f.axe)[1]
            val (g, pointe, dr) = teteDe(f)
            val tete = listOf(g, pointe, dr, Pair((g.first + dr.first) / 2, (g.second + dr.second) / 2), Pair((g.first + pointe.first) / 2, (g.second + pointe.second) / 2),
                Pair((dr.first + pointe.first) / 2, (dr.second + pointe.second) / 2))
            for (q in tete) assertFalse("$angle $simple : la tête $q touche l'entrée ($ex, $ey)", q.second > ey && abs(q.first - ex) < f.trait / 2 + 1.5)
        }
        // En petit : le chemin seul, épais, l'anneau gardé, sans branches.
        val petit = Fleches.dessin(Pictos.ROND_POINT, simple = true, rang = 3)
        assertTrue(petit.formes.none { it is Forme.Trait })
        assertEquals(Fleches.TRAIT_SIMPLE, petit.formes.filterIsInstance<Forme.Fleche>().single().trait, 0.0)
    }

    @Test fun `la route non prise est un seul trait continu depuis le bas, sous la fleche (croquis 172)`() {
        // Retour du 22 déc. : pas de trou, pas de raccord, pas de superposition visible. Un seul trait gris opaque, de la
        // largeur du chemin, qui part du bas de la tuile et se peint avant la flèche ; plus aucun tireté.
        for (p in listOf(Pictos.LEGER_DROITE, Pictos.TOURNER_DROITE, Pictos.FORT_DROITE, Pictos.SORTIE_DROITE, Pictos.INSERTION_DROITE, Pictos.FOURCHE_DROITE, Pictos.FIN_DE_VOIE)) {
            val d = Fleches.dessin(p)
            assertTrue(p, d.formes.none { it is Forme.Trait && it.tirets })
            val gris = d.formes.filterIsInstance<Forme.Trait>()
            assertEquals(p, 1, gris.size)
            assertEquals(p, Encre.Contexte, gris.single().encre); assertEquals(p, Fleches.TRAIT, gris.single().largeur, 0.0)
            val fleche = d.formes.filterIsInstance<Forme.Fleche>().single()
            assertTrue(p, d.formes.indexOf(gris.single()) < d.formes.indexOf(fleche))
            val pied = pointsDe(gris.single().d).first()
            assertTrue(p, pied.second >= 42.0)
            // Hors insertion (la route rejointe est une autre voie), le gris part du pied même de la flèche.
            if (p != Pictos.INSERTION_DROITE) assertEquals(p, pointsDe(fleche.axe).first(), pied)
        }
        assertEquals(0xFF, (Encre.Contexte.argb!! shr 24).toInt())
        assertEquals(work.igor.commun.theme.ThemeIgor.ROUTE_NON_PRISE, Encre.Contexte.argb)
    }

    @Test fun `les fleches de voie tiennent dans leur case 32 x 36, partent du meme pied`() {
        for (s in SensVoie.entries) {
            val d = Fleches.voie(s)
            assertEquals(32.0, d.largeur, 0.0); assertEquals(36.0, d.hauteur, 0.0)
            val f = d.formes.single() as Forme.Fleche
            assertEquals(4.4, f.trait, 0.0); assertEquals(8.0, f.tete, 0.0); assertEquals(14.0, f.largeurTete, 0.0)
            val pts = pointsDe(f.contour)
            // Le pied plat, centré sur (16, 35) (le demi-tour en (21, 35)).
            val pied = Pair((pts.first().first + pts.last().first) / 2, (pts.first().second + pts.last().second) / 2)
            assertEquals(if (s == SensVoie.DemiTour) 21.0 else 16.0, pied.first, 0.01); assertEquals(35.0, pied.second, 0.01)
            for ((x, y) in pts) assertTrue("$s ($x, $y)", x in 0.0..32.0 && y in 0.0..36.0)
            val (g, pointe, dr) = teteDe(f)
            assertEquals("$s", 14.0, dist(g, dr), 0.05)
            assertEquals("$s", 8.0, dist(pointe, Pair((g.first + dr.first) / 2, (g.second + dr.second) / 2)), 0.05)
        }
        assertTrue(Fleches.voie(SensVoie.Gauche).miroir); assertFalse(Fleches.voie(SensVoie.Droite).miroir)
    }

    @Test fun `la voie a droite a un vrai bras horizontal, elle ne ressemble plus a un 1`() {
        val f = Fleches.voie(SensVoie.Droite).formes.single() as Forme.Fleche
        val (g, pointe, dr) = teteDe(f)
        // La tête regarde à droite : ses deux coins l'un au-dessus de l'autre, la pointe à leur hauteur.
        assertEquals(g.first, dr.first, 0.05); assertEquals((g.second + dr.second) / 2, pointe.second, 0.05)
        // Le bras s'écarte franchement du pied : la pointe à 14 au moins à droite du trait montant.
        assertTrue("pointe en ${pointe.first}", pointe.first - 16 >= 14)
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
        assertEquals(40.0, CodeVoies.barre(v, 224.0).case, 0.0)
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
        assertEquals(40.0, b.case, 0.0); assertEquals(48.0, b.hauteur, 1e-9)
        // Assez de place : tout est montré, cases de 224 / 9.
        val neuf = CodeVoies.barre(CodeVoies.lire("l,l,s,s,s,s,s*s,s*s,r"), 224.0)
        assertEquals(0, neuf.avant + neuf.apres); assertEquals(224.0 / 9, neuf.case, 1e-9)
        // Une voie : la plus grande case.
        assertEquals(40.0, CodeVoies.barre(CodeVoies.lire("s*s"), 224.0).case, 0.0)
        // Cinq voies de 40 dp tiennent dans la colonne de l'autoradio (224 dp).
        assertEquals(40.0, CodeVoies.barre(CodeVoies.lire("l,s,s,sr*r,r*r"), 224.0).case, 0.0)
        // Douze voies toutes conseillées dans une petite place : une fenêtre qui tient.
        val toutes = CodeVoies.barre(CodeVoies.lire(List(12) { "s*s" }.joinToString(",")), 224.0)
        assertTrue(toutes.largeur <= 224.0); assertTrue(toutes.avant + toutes.apres > 0)
    }
}
