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

    @Test fun `une liste est cadree sur tous ses lieux, dans la place libre`() {
        val lieux = (0 until 8).map { PointGeo(orleans.lat + (it - 4) * 0.002, orleans.lon + (it % 3 - 1) * 0.004) }
        val pts = RechercheSurCarte.aCadrer(lieux, orleans)
        assertEquals(lieux.toSet(), pts.toSet())
        val m = RechercheSurCarte.marges(412, 892, RechercheSurCarte.Dessous.LISTE)
        val cam = Cadrage.camera(pts, 412.0, 892.0, m)!!
        pts.forEach { p ->
            val (x, y) = Cadrage.projette(p, cam, 412.0, 892.0)!!
            // À quelques dp près : Cadrage rogne des marges qui laisseraient moins de 40 % de l'écran.
            assertTrue(x >= m.gauche - 0.5 && x <= 412 - m.droite + 0.5)
            assertTrue("y=$y", y >= m.haut - 12 && y <= 892 - m.bas + 12)
        }
    }

    @Test fun `un seul lieu dans la liste - une rue et ses abords, pas le zoom maximal`() {
        val pts = RechercheSurCarte.aCadrer(listOf(orleans), PointGeo(47.95, 1.95))
        assertEquals(listOf(orleans), pts)
        val cam = Cadrage.camera(pts, 412.0, 892.0, RechercheSurCarte.marges(412, 892, RechercheSurCarte.Dessous.LISTE))!!
        assertEquals(Cadrage.ZOOM_MAX, cam.zoom, 1e-9)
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
