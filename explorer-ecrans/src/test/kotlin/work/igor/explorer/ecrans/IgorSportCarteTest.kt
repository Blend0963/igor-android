package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.AnimationCarte
import work.igor.commun.explorer.ClientCarteSport
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.LieuMontagne
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.SorteMontagne
import work.igor.commun.explorer.SportCourse
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.SommetAtteint
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.CarteSportive
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.PointCarte
import work.igor.explorer.ecrans.etat.DessinSport
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.MoteurIgorSport

private class GeoSport(val etatTuiles: String = """{"ok":true,"fabrique":5,"parcours":3,"erreur":null,"tuiles":true}""") : Geo {
    override val base = "https://exemple.invalid/site/app/geo/"
    val appels = mutableListOf<String>()
    /** Combien de fois « sorties » échoue encore (le site a coupé : igor-geo lisait Overpass). */
    var echecs = 0
    override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement {
        appels += chemin + parametres.toSortedMap()
        if (chemin == "sorties" && echecs > 0) { echecs--; throw work.igor.commun.explorer.GeoException(502, work.igor.commun.explorer.RaisonGeo.GEO_MUET) }
        return Json.parseToJsonElement(when (chemin) {
            "sorties" -> """{"ok":true,"sorties":[
                {"id":"osm-r12","nom":"Les Crêtes","distance_km":14.2,"montee_m":1120,"depart":[45.1,5.8],"eloignement_km":4.2,"temps_min":125,"source":"osm"},
                {"id":"osm-r13","nom":"Le Lac","distance_km":6,"depart":[45.12,5.81],"eloignement_km":1.5,"source":"osm"}]}"""
            "sommets" -> """{"ok":true,"lieux":[{"id":"n1","sorte":"sommet","nom":"Moucherotte","alt":1901,"lat":45.1,"lon":5.7}]}"""
            "sport/tuiles/etat" -> etatTuiles
            "sortie/osm-r12" -> """{"ok":true,"id":"osm-r12","nom":"Les Crêtes","points":[[45.1,5.8],[45.11,5.81],[45.12,5.82]],"profil":[900,1200,1500]}"""
            else -> "{}"
        })
    }
    override suspend fun post(chemin: String, corps: JsonElement): JsonElement = throw UnsupportedOperationException()
    override suspend fun appel(service: String, donnees: JsonObject): JsonObject = throw UnsupportedOperationException()
    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
    override fun entetes(methode: String, url: String): Map<String, String>? = null
}

@OptIn(ExperimentalCoroutinesApi::class)
class IgorSportCarteTest {
    private fun p(id: String) = PointCarte(id, PointGeo(45.0, 5.0), "#FFFFFF")

    @Test fun `in Sport the city layers are held back, and come back as they were`() {
        val f = CarteFactice()
        val c = CarteSportive(f)
        c.points(Couche.LIEUX, listOf(p("boulangerie")))
        c.points(Couche.DEPARTS, listOf(p("d")))
        c.sport(true)
        assertEquals(emptyList<PointCarte>(), f.points[Couche.LIEUX])
        c.points(Couche.CATEGORIES, listOf(p("pharmacie")))
        assertNull("rien de la ville ne passe en Sport", f.points[Couche.CATEGORIES])
        c.points(Couche.SOMMETS, listOf(p("s")))
        assertEquals(1, f.points[Couche.SOMMETS]?.size)
        c.sport(false)
        assertEquals("boulangerie", f.points[Couche.LIEUX]?.single()?.id)
        assertEquals("pharmacie", f.points[Couche.CATEGORIES]?.single()?.id)
    }

    @Test fun `on the car screen only the road layers pass, and Explorer comes back as it was`() {
        val f = CarteFactice()
        val c = CarteSportive(f)
        val explorer = listOf(Couche.TRANSPORTS_ARRETS, Couche.CATEGORIES, Couche.SOUVENIRS, Couche.LIEUX_IGOR, Couche.MAISON, Couche.LIEU_CHOISI, Couche.ARRETS_TRAJET, Couche.VOITURE)
        val route = listOf(Couche.LIEUX, Couche.STATIONS, Couche.ALERTES, Couche.RADARS, Couche.DESTINATION)
        for (k in explorer.take(4) + route) c.points(k, listOf(p(k.name)))
        c.lignes(Couche.TRANSPORTS_LIGNES, listOf(work.igor.explorer.ecrans.carte.LigneCarte("7", listOf(PointGeo(45.0, 5.0), PointGeo(45.1, 5.0)), "#FFFFFF", 4f)))
        c.deporte(true)
        for (k in explorer.drop(4)) c.points(k, listOf(p(k.name)))
        for (k in explorer) assertTrue("${k.name} ne se montre pas", f.points[k].isNullOrEmpty())
        assertTrue(f.lignes[Couche.TRANSPORTS_LIGNES].isNullOrEmpty())
        for (k in route) assertEquals(k.name, f.points[k]?.single()?.id)
        c.deporte(false)
        for (k in explorer) assertEquals(k.name, f.points[k]?.single()?.id)
        assertEquals("7", f.lignes[Couche.TRANSPORTS_LIGNES]?.single()?.id)
    }

    @Test fun `in Sport every family of the background places is off`() = runTest {
        val e = ExplorerEtat(ReglagesCarte())
        val f = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, f, horloge = { 0L }, heureLocale = { 13 }).suis() }
        runCurrent()
        assertTrue(f.lieuxDuFond!!.first.isEmpty())
        e.carte.basculeMode(ModeCarte.SPORT); runCurrent()
        assertEquals(Famille.entries.toSet(), f.lieuxDuFond!!.first)
        e.carte.basculeMode(ModeCarte.VILLE); runCurrent()
        assertTrue(f.lieuxDuFond!!.first.isEmpty())
    }

    @Test fun `beacons and medals as on planche B`() {
        val c = ClientCarteSport(GeoSport())
        val d = kotlinx.coroutines.runBlocking { c.departs(PointGeo(45.1, 5.8), SportCourse.TRAIL) }
        assertEquals("LES CRÊTES 14,2 km · D+ 1120 m", DessinSport.etiquette(d[0]))
        assertEquals("›››", DessinSport.chevrons(d[0]))
        val pts = DessinSport.departs(d, d[0])
        assertTrue(pts[0].grand); assertFalse(pts[1].grand)
        assertTrue("les balises de départ sont hexagonales", pts.all { it.hexagone })
        assertEquals("#FF6A2B", pts[0].couleur); assertEquals("course-pied", pts[0].picto)
        val sommet = LieuMontagne("n1", SorteMontagne.SOMMET, "Moucherotte", 1901, PointGeo(45.1, 5.7))
        val col = CollectionSommets(listOf(SommetAtteint("n1", "Moucherotte", 1901, PointGeo(45.1, 5.7), "s", 0)), 1, 1, 0, false)
        assertEquals(DessinSport.OR, DessinSport.lieux(listOf(sommet), col).single().couleur)
        assertEquals(DessinSport.GRIS, DessinSport.lieux(listOf(sommet), null).single().couleur)
        assertEquals("Moucherotte · 1901 m", DessinSport.lieux(listOf(sommet), null).single().titre)
    }

    @Test fun `the Sport engine finds the mountain places where we look, a touched departure is drawn, Ville clears all`() = runTest {
        val e = ExplorerEtat(ReglagesCarte())
        val f = CarteFactice()
        val geo = GeoSport()
        backgroundScope.launch { MoteurIgorSport(e, ClientCarteSport(geo), null, f).suis() }
        e.carte.cameraBougee(CameraCarte(PointGeo(45.1, 5.8), 12.0, 0.0, 0.0), parLeDoigt = false)
        runCurrent()
        assertTrue("rien n'est cherché en Ville", geo.appels.none { it.startsWith("sommets") })

        e.carte.basculeMode(ModeCarte.SPORT); runCurrent()
        assertEquals(1, f.points[Couche.SOMMETS]?.size)

        // À moins de 3 km : rien de plus n'est demandé.
        val n = geo.appels.count { it.startsWith("sommets") }
        e.carte.cameraBougee(CameraCarte(PointGeo(45.11, 5.8), 12.0, 0.0, 0.0), parLeDoigt = true); runCurrent()
        assertEquals(n, geo.appels.count { it.startsWith("sommets") })

        e.touche(work.igor.explorer.ecrans.etat.Touche.DepartSport("osm-r12", work.igor.commun.explorer.FamilleSport.COURSE, "Les Crêtes", 14.2, false, PointGeo(45.1, 5.8)))
        advanceTimeBy(1_001); runCurrent()
        advanceTimeBy(100); runCurrent()
        assertEquals("osm-r12", e.sport.choix.value?.id)
        // Le tracé choisi, seul, à la couleur de son sport (croquis 178).
        val choisi = f.departsSport!!.choisi!!
        assertEquals(3, choisi.trace!!.lignes.single().size)
        assertEquals("#FF6B2C", choisi.trace!!.couleur)
        // La caméra recule sur tout le tracé, sans survol.
        assertEquals(3, f.glisse.size); assertEquals(0, f.survols)

        assertTrue(e.retour()); assertNull(e.sport.choix.value)
        e.carte.basculeMode(ModeCarte.VILLE); runCurrent()
        assertNull(f.departsSport)
        assertEquals(emptyList<PointCarte>(), f.points[Couche.SOMMETS])
    }

    @Test fun `the territory veil is dark, hatched and pierced by the cells already walked`() {
        val t = work.igor.commun.montre.Territoire(20, 150, 0.001, 0.0015, 10, 2, 3.5, listOf(45000 to 3333, 45001 to 3334, 0 to 0), false)
        val z = DessinSport.voile(t, PointGeo(45.0, 5.0))
        assertTrue(z.hachures)
        assertEquals("#0E1726", z.couleur)
        assertEquals(2, z.trous.size)
        assertEquals(4, z.contour.size)
    }

    private class IgorSeances(val seances: List<work.igor.commun.explorer.SeanceCarte>, val faites: work.igor.commun.explorer.CoursesFaites) :
        work.igor.commun.explorer.IgorPourExplorer {
        override suspend fun phrase(d: work.igor.commun.explorer.DemandePhrase): String? = null
        override suspend fun etats(): List<work.igor.commun.EntityState> = emptyList()
        override suspend fun seancesCarte() = seances
        override suspend fun coursesFaites() = faites
    }

    private val maSeance = work.igor.commun.explorer.SeanceCarte("s-9", work.igor.commun.explorer.FamilleSport.RANDO, 1_796_000_000_000,
        PointGeo(45.2, 5.9), listOf(PointGeo(45.2, 5.9), PointGeo(45.21, 5.9)))

    private fun kotlinx.coroutines.test.TestScope.enSport(geo: GeoSport = GeoSport(), igor: work.igor.commun.explorer.IgorPourExplorer? = null): Pair<ExplorerEtat, CarteFactice> {
        val e = ExplorerEtat(ReglagesCarte())
        val f = CarteFactice()
        backgroundScope.launch { MoteurIgorSport(e, ClientCarteSport(geo), igor, f, taille = { 412 to 822 }).suis() }
        e.carte.cameraBougee(CameraCarte(PointGeo(45.1, 5.8), 9.0, 0.0, 0.0), parLeDoigt = false)
        e.carte.basculeMode(ModeCarte.SPORT); runCurrent()
        return e to f
    }

    @Test fun `en Sport la carte recoit les departs des tuiles, pas la couche DEPARTS`() = runTest {
        val geo = GeoSport()
        val faites = work.igor.commun.explorer.CoursesFaites(listOf(work.igor.commun.explorer.CourseFaite("osm-r1", 1, 0, listOf("s-1"))), false)
        val (e, f) = enSport(geo, IgorSeances(listOf(maSeance), faites))
        val v = f.departsSport!!
        assertNull(v.filtre)
        assertEquals(setOf("osm-r1"), v.faites)
        assertTrue(v.mesDeparts.contains("seance-s-9"))
        assertTrue("plus de recherche par rayon", geo.appels.none { it.startsWith("sorties") })
        assertTrue(f.points[Couche.DEPARTS].isNullOrEmpty())
        e.carte.basculeMode(ModeCarte.VILLE); runCurrent()
        assertNull(f.departsSport)
    }

    @Test fun `le filtre TOUT donne une vue sans famille`() = runTest {
        val (e, f) = enSport()
        e.sport.filtre(work.igor.commun.explorer.FamilleSport.SKI); runCurrent()
        assertEquals(work.igor.commun.explorer.FamilleSport.SKI, f.departsSport!!.filtre)
        e.sport.filtre(null); runCurrent()
        assertNull(f.departsSport!!.filtre)
    }

    @Test fun `toucher un groupe vole jusqu'au zoom ou il se separe, sinon de deux, au plus 12`() = runTest {
        val (e, f) = enSport()
        e.touche(work.igor.explorer.ecrans.etat.Touche.GroupeSport(PointGeo(45.3, 6.0), 7.0)); runCurrent()
        assertEquals(PointGeo(45.3, 6.0), f.centre)
        assertEquals(Triple(PointGeo(45.3, 6.0), 9.0, AnimationCarte(900, vol = true)), f.vol)
        e.touche(work.igor.explorer.ecrans.etat.Touche.GroupeSport(PointGeo(45.3, 6.0), 11.5)); runCurrent()
        assertEquals(12.0, f.vol!!.second!!, 0.0)
        // Le zoom de séparation donné par la carte (un groupe de mes séances).
        e.touche(work.igor.explorer.ecrans.etat.Touche.GroupeSport(PointGeo(45.3, 6.0), 7.0, expansion = 10.0)); runCurrent()
        assertEquals(10.0, f.vol!!.second!!, 0.0)
        // Animations réduites : un glissement de 200 ms.
        f.reduites = true
        e.touche(work.igor.explorer.ecrans.etat.Touche.GroupeSport(PointGeo(45.3, 6.0), 7.0)); runCurrent()
        assertEquals(AnimationCarte(200, vol = false), f.vol!!.third)
    }

    @Test fun `toucher un groupe ferme ce qui etait choisi, sans revenir a la vue d'avant`() = runTest {
        val (e, f) = enSport()
        e.sport.choisis(work.igor.explorer.ecrans.etat.ChoixSport.Seance(work.igor.commun.explorer.SeanceCarte("s1", work.igor.commun.explorer.FamilleSport.COURSE, 0L, PointGeo(45.1, 5.8), listOf(PointGeo(45.1, 5.8), PointGeo(45.2, 5.8)))))
        runCurrent()
        e.touche(work.igor.explorer.ecrans.etat.Touche.GroupeSport(PointGeo(45.3, 6.0), 7.0)); runCurrent()
        assertNull(e.sport.choix.value)
        assertEquals(PointGeo(45.3, 6.0), f.vol!!.first)
    }

    @Test fun `toucher un depart vole jusqu'a lui, la camera recule sur le trace, le retour rend la vue d'avant`() = runTest {
        val (e, f) = enSport()
        val avant = CameraCarte(PointGeo(45.0, 5.5), 9.0, 0.0, 0.0)
        f.camera = avant
        assertTrue(f.glisse.isEmpty())
        e.touche(work.igor.explorer.ecrans.etat.Touche.DepartSport("osm-r12", work.igor.commun.explorer.FamilleSport.COURSE, "Les Crêtes", 14.2, false, PointGeo(45.1, 5.8)))
        runCurrent()
        assertEquals(Triple(PointGeo(45.1, 5.8), work.igor.commun.explorer.TransitionsSport.ZOOM_DEPART, AnimationCarte(1_000, vol = true)), f.vol)
        // La fiche est lue, mais le tracé attend que la caméra soit posée.
        assertTrue(f.glisse.isEmpty())
        assertFalse("la feuille attend que l'épingle soit posée", e.sport.ficheOuverte.value)
        advanceTimeBy(1_101); runCurrent()
        assertTrue(e.sport.ficheOuverte.value)
        assertEquals("un seul recul, plus de survol", 0, f.survols); assertTrue(f.glisse.size >= 2)
        // Tirée vers le bas : la feuille se range, le tracé reste et prend la place ; la barre la rouvre.
        val bas = f.margesCadre!!.bas
        e.sport.reduis(); runCurrent()
        assertFalse(e.sport.ficheOuverte.value); assertTrue(e.sport.reduite.value)
        assertTrue(f.departsSport!!.choisi!!.trace != null); assertTrue(f.margesCadre!!.bas < bas)
        e.sport.ouvreFiche(); assertFalse(e.sport.reduite.value); assertTrue(e.sport.ficheOuverte.value)
        // Retour : la vue d'avant le vol, par le même mouvement.
        assertTrue(e.retour()); runCurrent()
        assertEquals(avant to AnimationCarte(1_000, vol = true), f.rendue)
        // Et tout ce qui était caché revient.
        assertNull(f.departsSport!!.choisi); assertFalse(e.sport.ficheOuverte.value)
    }

    @Test fun `toucher un depart ouvre sa fiche et cadre son trace`() = runTest {
        val (e, f) = enSport(igor = IgorSeances(listOf(maSeance), work.igor.commun.explorer.CoursesFaites(emptyList(), false)))
        e.touche(work.igor.explorer.ecrans.etat.Touche.DepartSport("osm-r12", work.igor.commun.explorer.FamilleSport.COURSE, "Les Crêtes", 14.2, false, PointGeo(45.1, 5.8)))
        advanceTimeBy(1_101); runCurrent()
        assertEquals("osm-r12", e.sport.choix.value?.id)
        assertEquals("Les Crêtes", e.sport.fiche.value?.nom)
        assertTrue(f.glisse.size >= 2)
        // Une de mes séances : sa feuille à elle, son tracé or ; la première course n'est plus choisie.
        e.touche(work.igor.explorer.ecrans.etat.Touche.DepartSport("seance-s-9", work.igor.commun.explorer.FamilleSport.RANDO, "", 0.0, false, PointGeo(45.2, 5.9)))
        runCurrent()
        assertEquals("seance-s-9", e.sport.choix.value?.id); assertTrue(e.sport.ficheOuverte.value)
        assertEquals("#FFC83D", f.departsSport!!.choisi!!.trace!!.couleur)
        assertNull("elle ne s'ouvre en grand que par son bouton", e.sport.seanceDemandee.value)
        // Un « seance-… » qui ne vient pas de mes séances (une tuile) : rien.
        e.touche(work.igor.explorer.ecrans.etat.Touche.DepartSport("seance-../x", work.igor.commun.explorer.FamilleSport.RANDO, "", 0.0, false, PointGeo(45.2, 5.9)))
        runCurrent()
        assertEquals("seance-s-9", e.sport.choix.value?.id)
        // « Ouvrir la séance » : la fiche de l'application, sans que la carte reprenne la vue d'avant.
        val rendue = f.rendue
        e.sport.ouvreSeance("s-9"); runCurrent()
        assertEquals("s-9", e.sport.seanceDemandee.value); assertNull(e.sport.choix.value)
        assertEquals(rendue, f.rendue)
    }

    @Test fun `la carte vide ferme ce qui est choisi, et n'ouvre jamais la fiche d'Explorer`() = runTest {
        val (e, f) = enSport()
        backgroundScope.launch { work.igor.explorer.ecrans.etat.LiaisonTrajets(e, null, f).suis() }; runCurrent()
        e.touche(work.igor.explorer.ecrans.etat.Touche.DepartSport("osm-r12", work.igor.commun.explorer.FamilleSport.COURSE, "Les Crêtes", 14.2, false, PointGeo(45.1, 5.8)))
        advanceTimeBy(1_101); runCurrent()
        // Le départ retouché : sa feuille, rien d'autre.
        e.sport.ficheOuverte.value = false
        e.touche(work.igor.explorer.ecrans.etat.Touche.DepartSport("osm-r12", work.igor.commun.explorer.FamilleSport.COURSE, "Les Crêtes", 14.2, false, PointGeo(45.1, 5.8))); runCurrent()
        assertTrue(e.sport.ficheOuverte.value)
        e.touche(work.igor.explorer.ecrans.etat.Touche.Carte(PointGeo(45.3, 6.0))); runCurrent()
        assertNull(e.sport.choix.value); assertNull(e.panneaux.ouvert.value)
        // Avec une séance ouverte dans l'application, la carte ne choisit rien.
        e.sport.epure.value = true
        e.touche(work.igor.explorer.ecrans.etat.Touche.Carte(PointGeo(45.3, 6.0))); runCurrent()
        assertNull(e.sport.choix.value)
    }

    @Test fun `une piste touchee est choisie, les autres palissent, tout revient`() = runTest {
        val e = ExplorerEtat(ReglagesCarte(mode = ModeCarte.SPORT)); val f = CarteFactice()
        backgroundScope.launch { MoteurIgorSport(e, null, null, f).suis() }
        backgroundScope.launch { work.igor.explorer.ecrans.etat.LiaisonTrajets(e, null, f).suis() }
        e.carte.cameraBougee(CameraCarte(PointGeo(45.1, 6.0), 14.0, 0.0, 0.0), parLeDoigt = false); runCurrent()
        fun piste(id: String, lon: Double, n: work.igor.commun.explorer.Piste.Niveau) =
            work.igor.commun.explorer.Piste(id, id, work.igor.commun.explorer.Piste.Sorte.ALPIN, n, "", listOf(listOf(PointGeo(45.11, lon), PointGeo(45.10, lon))))
        e.sentiers.pistes.value = listOf(piste("w1", 6.0, work.igor.commun.explorer.Piste.Niveau.ROUGE), piste("w2", 6.02, work.igor.commun.explorer.Piste.Niveau.BLEU)); runCurrent()
        val avant = f.lignes[Couche.PISTES]!!
        assertEquals(2, avant.size)
        e.touche(work.igor.explorer.ecrans.etat.Touche.Carte(PointGeo(45.105, 6.0))); advanceTimeBy(1_101); runCurrent()
        assertEquals("piste:w1", e.sport.choix.value?.id); assertTrue(e.sport.ficheOuverte.value)
        assertNull("rien d'Explorer", e.panneaux.ouvert.value)
        // Sa couleur à elle, dessinée à part ; l'autre à 25 %.
        assertEquals("#D7372F", f.departsSport!!.choisi!!.trace!!.couleur)
        assertTrue(f.lignes[Couche.PISTES]!!.single().couleur.endsWith(",0.25)"))
        assertTrue(e.retour()); runCurrent()
        assertEquals(avant, f.lignes[Couche.PISTES])
    }

    @Test fun `une sortie montree sur la carte est un depart choisi`() {
        val so = work.igor.commun.sorties.Sortie("osm-r12", "Les Crêtes", "", 14.2, true, true, PointGeo(45.1, 5.8), 4.2, 125, 1120, "osm", "pr")
        val c = work.igor.explorer.ecrans.etat.choixDeSortie(so, work.igor.commun.sorties.SportSortie.TRAIL)
        assertEquals(SportCourse.TRAIL, c.d.sport); assertEquals(125, c.d.tempsMin); assertTrue(c.precis)
        assertFalse("le vélo de route n'est pas un VTT", work.igor.explorer.ecrans.etat.choixDeSortie(so, work.igor.commun.sorties.SportSortie.VELO).precis)
        assertEquals("pr", c.d.balise)
        // La carte montrait autre chose : elle passe à la discipline de la sortie (« Tout » pour le ski, dont les stations cachent les départs).
        val s = work.igor.explorer.ecrans.etat.ExplorerEtat(work.igor.commun.explorer.ReglagesCarte()).sport
        s.filtre(work.igor.commun.explorer.FamilleSport.VELO); s.montre(c)
        assertEquals(work.igor.commun.explorer.FamilleSport.COURSE, s.filtre.value); assertEquals("osm-r12", s.choix.value?.id)
        s.montre(work.igor.explorer.ecrans.etat.choixDeSortie(so, work.igor.commun.sorties.SportSortie.SKI_FOND))
        assertNull(s.filtre.value)
    }

    @Test fun `pas encore de tuiles - avis Les departs arrivent cette nuit`() = runTest {
        val (e, _) = enSport(GeoSport("""{"ok":true,"fabrique":null,"parcours":0,"erreur":null,"tuiles":false}"""))
        assertEquals("Les départs arrivent cette nuit.", e.sport.avis.value)
        val (e2, _) = enSport(GeoSport("""{"ok":false}"""))
        assertEquals("Igor n'a pas pu lire les départs.", e2.sport.avis.value)
    }

    @Test fun `en Sport la voiture et la maison sont cachees, revenues en Ville`() {
        val f = CarteFactice()
        val c = CarteSportive(f)
        c.points(Couche.VOITURE, listOf(p("voiture"))); c.points(Couche.MAISON, listOf(p("maison")))
        c.sport(true)
        assertEquals(emptyList<PointCarte>(), f.points[Couche.VOITURE]); assertEquals(emptyList<PointCarte>(), f.points[Couche.MAISON])
        c.sport(false)
        assertEquals("voiture", f.points[Couche.VOITURE]?.single()?.id); assertEquals("maison", f.points[Couche.MAISON]?.single()?.id)
    }
}
