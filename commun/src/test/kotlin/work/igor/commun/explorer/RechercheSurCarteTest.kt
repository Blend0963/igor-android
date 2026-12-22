package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La recherche montrée sur la carte (22 décembre) : « Orléans » puis Entrée va à la ville, une épingle dessus ;
 * « boulangerie » montre toutes celles du secteur. Villes publiques seulement.
 */
class RechercheSurCarteTest {
    private val orleans = PointGeo(47.9029, 1.9093)
    private fun trouves(json: String) = RegleRecherche.resultats(Json.parseToJsonElement(json).jsonObject)

    // --- un lieu précis, ou une liste ? ---

    @Test fun `Orleans est un lieu precis - le premier resultat, au zoom d'une ville`() {
        val r = trouves("""{"ok":true,"results":[{"lat":47.9029,"lon":1.9093,"name":"Orléans","address":"Orléans","type":"geo","city":"Orléans"}]}""")
        val m = RechercheSurCarte.decide("Orléans", r) as RechercheSurCarte.UnLieu
        assertEquals("Orléans", m.premier.nom)
        assertEquals(NatureLieu.VILLE, m.premier.nature)
        assertEquals(NatureLieu.VILLE.zoom, m.zoom, 0.0)
        assertTrue(m.autres.isEmpty())
        // Une ville tient dans l'écran avec son agglomération : entre le département et le quartier.
        assertTrue(m.zoom in 10.0..12.5)
    }

    @Test fun `boulangerie est un genre de lieu - une liste dans le secteur, quoi que dise le geocodeur`() {
        val r = trouves("""{"ok":true,"results":[{"lat":45.76,"lon":4.83,"name":"Boulangerie du Centre","address":"Lyon","type":"poi","city":"Lyon"}]}""")
        val m = RechercheSurCarte.decide("boulangerie", r) as RechercheSurCarte.DesLieux
        assertEquals("Boulangeries", m.genre.nom)
        assertTrue(RechercheSurCarte.decide("des boulangeries", null) is RechercheSurCarte.DesLieux)
        // Un nom précis reste un lieu.
        assertTrue(RechercheSurCarte.decide("boulangerie du Centre", r) is RechercheSurCarte.UnLieu)
    }

    @Test fun `plusieurs lieux du meme nom - le premier est montre, les autres restent dans la liste`() {
        val r = trouves("""{"ok":true,"results":[
            {"lat":48.9362,"lon":2.3574,"name":"Saint-Denis","address":"Saint-Denis","type":"geo","city":"Saint-Denis"},
            {"lat":-20.8789,"lon":55.4481,"name":"Saint-Denis","address":"Saint-Denis, La Réunion","type":"geo","city":"Saint-Denis"}]}""")
        val m = RechercheSurCarte.decide("Saint-Denis", r) as RechercheSurCarte.UnLieu
        assertEquals(48.9362, m.premier.position.lat, 1e-9)
        assertEquals(1, m.autres.size)
        assertEquals(-20.8789, m.autres[0].position.lat, 1e-9)
    }

    @Test fun `aucun resultat, ou recherche impossible - rien a montrer`() {
        assertEquals(RechercheSurCarte.Rien, RechercheSurCarte.decide("Xyzzyville", emptyList()))
        assertEquals(RechercheSurCarte.Rien, RechercheSurCarte.decide("Orléans", null))
        assertEquals(RechercheSurCarte.Rien, RechercheSurCarte.decide("  ", null))
    }

    // --- le zoom selon la nature du lieu ---

    @Test fun `le zoom suit la nature - pays, ville, rue, adresse`() {
        fun n(json: String) = trouves("""{"ok":true,"results":[$json]}""")!![0].nature
        assertEquals(NatureLieu.PAYS_REGION, n("""{"lat":46.6,"lon":2.4,"name":"France","address":"France","type":"geo","city":""}"""))
        assertEquals(NatureLieu.VILLE, n("""{"lat":47.9,"lon":1.9,"name":"Orléans","address":"Orléans","type":"geo","city":"Orléans"}"""))
        assertEquals(NatureLieu.RUE, n("""{"lat":47.9,"lon":1.9,"name":"Rue Jeanne d'Arc","address":"Rue Jeanne d'Arc, Orléans","type":"street","city":"Orléans"}"""))
        assertEquals(NatureLieu.ADRESSE, n("""{"lat":47.9,"lon":1.9,"name":"12 Rue Jeanne d'Arc","address":"12 Rue Jeanne d'Arc, Orléans","type":"addr","city":"Orléans"}"""))
        assertEquals(NatureLieu.LIEU, n("""{"lat":47.9,"lon":1.9,"name":"Cathédrale Sainte-Croix","address":"Orléans","type":"poi","city":"Orléans"}"""))
        // Un igor-geo plus ancien ne dit pas le type : un zoom moyen, ni la ville ni la porte.
        assertEquals(NatureLieu.AUTRE, n("""{"lat":47.9,"lon":1.9,"name":"Quelque part","address":"Orléans"}"""))
        // OpenStreetMap ne dit pas « geo » pour un pays : sans ville ni adresse, c'en est un.
        assertEquals(NatureLieu.PAYS_REGION, n("""{"lat":46.6,"lon":2.4,"name":"France","address":"France","type":"other","city":""}"""))
        val z = NatureLieu.entries.associateWith { it.zoom }
        assertTrue(z[NatureLieu.PAYS_REGION]!! < z[NatureLieu.VILLE]!!)
        assertTrue(z[NatureLieu.VILLE]!! < z[NatureLieu.AUTRE]!!)
        assertTrue(z[NatureLieu.AUTRE]!! < z[NatureLieu.RUE]!!)
        assertTrue(z[NatureLieu.RUE]!! < z[NatureLieu.LIEU]!!)
        assertTrue(z[NatureLieu.LIEU]!! <= z[NatureLieu.ADRESSE]!!)
    }

    @Test fun `la nature survit a l'historique`() {
        val h = Historique()
        h.retiens(ResultatRecherche("Orléans", "", orleans, NatureLieu.VILLE))
        assertEquals(NatureLieu.VILLE, Historique.lis(h.enTexte()).liste[0].nature)
    }

    // --- la caméra ---

    @Test fun `le lieu montre tombe au milieu de la place libre, au-dessus de la fiche`() {
        val m = RechercheSurCarte.marges(412, 892, RechercheSurCarte.Dessous.FICHE)
        val cam = RechercheSurCarte.camera(orleans, NatureLieu.VILLE.zoom, 412, 892, m)
        assertEquals(NatureLieu.VILLE.zoom, cam.zoom, 0.0)
        val (x, y) = Cadrage.projette(orleans, cam, 412.0, 892.0)!!
        assertEquals((m.gauche + 412 - m.droite) / 2.0, x, 0.6)
        assertEquals((m.haut + 892 - m.bas) / 2.0, y, 0.6)
        // La fiche couvre le bas : la caméra vise plus au sud que le lieu, qui remonte à l'écran.
        assertTrue(cam.centre.lat < orleans.lat)
        assertTrue(y < 892 / 2.0)
    }

    @Test fun `carte tournee, l'est en haut - la camera vise a l'ouest du lieu, qui reste au-dessus de la fiche`() {
        val m = RechercheSurCarte.marges(412, 892, RechercheSurCarte.Dessous.FICHE)
        val cam = RechercheSurCarte.camera(orleans, 15.0, 412, 892, m, cap = 90.0)
        assertTrue(cam.centre.lon < orleans.lon)
        assertEquals(orleans.lat, cam.centre.lat, 1e-3)
    }

    @Test fun `sur l'autoradio la feuille est a gauche - le lieu tombe a droite`() {
        for ((l, h) in listOf(1024 to 600, 853 to 480)) {
            val m = RechercheSurCarte.marges(l, h, RechercheSurCarte.Dessous.FICHE)
            val (x, y) = Cadrage.projette(orleans, RechercheSurCarte.camera(orleans, 16.5, l, h, m), l.toDouble(), h.toDouble())!!
            assertTrue("x=$x", x > 560 && x < l - 40)
            assertTrue("y=$y", y > 40 && y < h - 40)
        }
    }

    /** Des lieux étalés dans tous les sens autour d'Orléans (de quelques centaines de mètres à 2 km). */
    private fun etales(n: Int = 9, pasLat: Double = 0.003, pasLon: Double = 0.006) =
        (0 until n).map { PointGeo(orleans.lat + (it - n / 2) * pasLat * (if (it % 2 == 0) 1 else -1), orleans.lon + (it - n / 2) * pasLon) }

    /** Téléphones (640 à 892 dp de haut), pliant, tablette étroite, téléphone couché, et les deux autoradios. */
    private val ecrans = listOf(
        412 to 892, 393 to 851, 400 to 800, 360 to 760, 360 to 640,
        601 to 900, 620 to 800, 650 to 900, 650 to 360, 780 to 360,
        853 to 480, 1024 to 600,
    )

    @Test fun `une liste est cadree sur tous ses lieux - aucune epingle sous le panneau, sur aucun ecran`() {
        for (lieux in listOf(etales(), etales(9, 0.0002, 0.012), etales(9, 0.01, 0.0002), etales(3))) {
            val pts = RechercheSurCarte.aCadrer(lieux, orleans)
            for ((l, h) in ecrans) {
                val m = RechercheSurCarte.marges(l, h, RechercheSurCarte.Dessous.LISTE)
                val cam = Cadrage.camera(pts, l.toDouble(), h.toDouble(), m)!!
                // Les marges de la recherche sont prises telles quelles : le côté du panneau n'est jamais rogné.
                assertTrue("$l×$h", m.tenues)
                assertTrue("$l×$h : $m", l - m.gauche - m.droite >= 40 && h - m.haut - m.bas >= 40)
                pts.forEach { p ->
                    val (x, y) = Cadrage.projette(p, cam, l.toDouble(), h.toDouble())!!
                    assertTrue("$l×$h x=$x", x >= m.gauche - 0.5 && x <= l - m.droite + 0.5)
                    assertTrue("$l×$h y=$y", y >= m.haut - 0.5 && y <= h - m.bas + 0.5)
                    if (RechercheSurCarte.feuilleACote(l)) assertTrue("$l×$h : sous la feuille de gauche, x=$x", x >= 560 + 16 - 0.5)
                    else assertTrue("$l×$h : sous la feuille repliée, y=$y", y <= h - 78 - h * RechercheSurCarte.PART_REPLIEE + 0.5)
                }
            }
        }
    }

    @Test fun `la feuille n'est a cote que s'il reste une largeur utile - sinon comme un telephone`() {
        // 601 à 650 dp (pliant, tablette étroite, téléphone couché) : une feuille de 560 dp à gauche ne laisserait rien.
        for (l in listOf(360, 412, 600, 601, 620, 650, 780, 849)) assertTrue("$l", !RechercheSurCarte.feuilleACote(l))
        for (l in listOf(853, 1024, 1280)) assertTrue("$l", RechercheSurCarte.feuilleACote(l))
        val m = RechercheSurCarte.marges(620, 800, RechercheSurCarte.Dessous.LISTE)
        assertTrue(m.gauche < 100 && m.bas > 78 + 800 * RechercheSurCarte.PART_REPLIEE)
        // Le lieu montré aussi : au-dessus de la fiche, pas derrière.
        for ((l, h) in listOf(601 to 900, 650 to 900, 620 to 800)) {
            val f = RechercheSurCarte.marges(l, h, RechercheSurCarte.Dessous.FICHE)
            val (x, y) = Cadrage.projette(orleans, RechercheSurCarte.camera(orleans, 16.0, l, h, f), l.toDouble(), h.toDouble())!!
            assertTrue("$l×$h x=$x", x > 24 && x < l - 74)
            assertTrue("$l×$h y=$y", y > 70 && y < h - 78 - h * 0.6)
        }
    }

    @Test fun `fiche longue (jusqu'a 0,8 de l'ecran) - le point reste dans la place vraiment libre`() {
        for ((l, h) in listOf(412 to 892, 393 to 851, 400 to 800, 620 to 900)) {
            for (part in listOf(0.3, 0.45, 0.6, 0.7, 0.8)) {
                val feuille = (h * part).toInt()
                val m = RechercheSurCarte.marges(l, h, RechercheSurCarte.Dessous.FICHE, feuilleDp = feuille)
                val (x, y) = Cadrage.projette(orleans, RechercheSurCarte.camera(orleans, 16.0, l, h, m), l.toDouble(), h.toDouble())!!
                // Entre le bas de la barre de recherche (70 dp) et le haut de la fiche.
                assertTrue("$l×$h part $part : y=$y, fiche à ${h - 78 - feuille}", y > 70 && y < h - 78 - feuille)
                assertTrue(x > 24 && x < l - 74)
            }
        }
        // La hauteur réelle remplace l'estimation : une fiche courte laisse le lieu plus bas, une longue le remonte.
        val courte = RechercheSurCarte.marges(412, 892, RechercheSurCarte.Dessous.FICHE, feuilleDp = 250)
        val longue = RechercheSurCarte.marges(412, 892, RechercheSurCarte.Dessous.FICHE, feuilleDp = 700)
        assertTrue(courte.bas < RechercheSurCarte.marges(412, 892, RechercheSurCarte.Dessous.FICHE).bas)
        assertTrue(longue.bas > courte.bas)
        // Sur un écran large la feuille est à côté : sa hauteur ne change rien.
        assertEquals(RechercheSurCarte.marges(1024, 600, RechercheSurCarte.Dessous.FICHE), RechercheSurCarte.marges(1024, 600, RechercheSurCarte.Dessous.FICHE, feuilleDp = 480))
    }

    @Test fun `des marges tenues ne sont pas rognees par le cadrage, les autres le sont comme avant`() {
        val pts = etales()
        val libres = MargesCadre(haut = 130, droite = 74, bas = 400, gauche = 24)
        val tenues = libres.copy(tenues = true)
        val a = Cadrage.camera(pts, 412.0, 700.0, libres)!!
        val b = Cadrage.camera(pts, 412.0, 700.0, tenues)!!
        // 700 − 130 − 400 = 170 dp, moins que 40 % : sans « tenues » les marges sont réduites, et un lieu passe dessous.
        assertTrue(pts.any { Cadrage.projette(it, a, 412.0, 700.0)!!.second > 700 - 400 + 0.5 })
        assertTrue(pts.all { Cadrage.projette(it, b, 412.0, 700.0)!!.second <= 700 - 400 + 0.5 })
    }

    @Test fun `un seul lieu dans la liste - on s'en approche au plus pres, sans depasser le zoom d'une rue`() {
        val pts = RechercheSurCarte.aCadrer(listOf(orleans), PointGeo(47.95, 1.95))
        assertEquals(listOf(orleans), pts)
        val cam = Cadrage.camera(pts, 412.0, 892.0, RechercheSurCarte.marges(412, 892, RechercheSurCarte.Dessous.LISTE))!!
        assertEquals(Cadrage.ZOOM_MAX, cam.zoom, 1e-9)
        assertEquals(16.0, Cadrage.ZOOM_MAX, 0.0)
    }

    @Test fun `un resultat tres eloigne ne fait pas dezoomer sur le pays - il reste dans la liste`() {
        val pres = (1..6).map { PointGeo(orleans.lat + it * 0.003, orleans.lon) }
        val loin = PointGeo(43.2965, 5.3698)
        val pts = RechercheSurCarte.aCadrer(pres + loin, orleans)
        assertEquals(pres.toSet(), pts.toSet())
        // Deux lieux seulement, loin l'un de l'autre : on montre les deux (rien ne dit lequel est le bon).
        assertEquals(2, RechercheSurCarte.aCadrer(listOf(pres[0], loin), orleans).size)
        // Au plus vingt, les plus proches.
        assertEquals(20, RechercheSurCarte.aCadrer((1..40).map { PointGeo(orleans.lat + it * 0.0005, orleans.lon) }, orleans).size)
    }

    @Test fun `rien a cadrer sans lieu`() {
        assertTrue(RechercheSurCarte.aCadrer(emptyList(), orleans).isEmpty())
        assertNull(Cadrage.camera(emptyList(), 412.0, 892.0, MargesCadre(32)))
    }
}
