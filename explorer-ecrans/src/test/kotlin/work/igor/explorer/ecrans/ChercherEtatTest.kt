package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.SiteException
import work.igor.commun.explorer.Categorie
import work.igor.commun.explorer.DemandePhrase
import work.igor.commun.explorer.FaitsFsq
import work.igor.commun.explorer.FaitsLieu
import work.igor.commun.explorer.FormatPhrase
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.GeoException
import work.igor.commun.explorer.IgorPourExplorer
import work.igor.commun.explorer.Autour
import work.igor.commun.explorer.FiltreAutour
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.ModeDeplacement
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.PlaceNommee
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ResultatRecherche
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.basculeModeTransport
import work.igor.explorer.ecrans.etat.MemoireChercher
import work.igor.explorer.ecrans.etat.MemoireEnRam
import work.igor.explorer.ecrans.etat.MoteurChercher
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.PhraseIgor
import work.igor.explorer.ecrans.etat.SorteFiche
import work.igor.explorer.ecrans.etat.Touche
import work.igor.explorer.ecrans.etat.ajouteEnEtape
import work.igor.explorer.ecrans.etat.allerVers
import work.igor.explorer.ecrans.etat.chercherEtape
import work.igor.explorer.ecrans.etat.peutAjouterEtape
import work.igor.explorer.ecrans.etat.autourDeMoi
import work.igor.explorer.ecrans.etat.basculeFamille
import work.igor.explorer.ecrans.etat.basculeGarde
import work.igor.explorer.ecrans.etat.choisisLieu
import work.igor.explorer.ecrans.etat.choisisMode
import work.igor.explorer.ecrans.etat.chercheMaintenant
import work.igor.explorer.ecrans.etat.choisisResultat
import work.igor.explorer.ecrans.etat.deplieRecherche
import work.igor.explorer.ecrans.etat.demandeAIgor
import work.igor.explorer.ecrans.etat.ecrit
import work.igor.explorer.ecrans.etat.ouvreCategorie
import work.igor.explorer.ecrans.etat.ouvreFiche
import work.igor.explorer.ecrans.etat.annuleMonLieu
import work.igor.explorer.ecrans.etat.appuiLongMonLieu
import work.igor.explorer.ecrans.etat.changeMonLieu
import work.igor.explorer.ecrans.etat.inviteMonLieu
import work.igor.explorer.ecrans.etat.retireMonLieu
import work.igor.explorer.ecrans.etat.peutRetirerMonLieu
import work.igor.explorer.ecrans.etat.toucheMonLieu
import java.time.LocalDateTime

/** igor-geo en mémoire : une réponse par chemin (ou service), chaque demande notée. */
class GeoFactice : Geo {
    override val base = "https://igor.example/site/app/geo/"
    val demandes = mutableListOf<String>()
    val reponses = mutableMapOf<String, (Map<String, String>) -> String>()
    var refus = mutableMapOf<String, Int>()

    private fun repond(cle: String, p: Map<String, String>): JsonElement {
        refus[cle]?.let { throw GeoException(it, "refus $it") }
        val f = reponses[cle] ?: return JsonObject(emptyMap())
        return Json.parseToJsonElement(f(p))
    }

    override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement {
        demandes += "GET $chemin " + parametres.entries.joinToString("&") { "${it.key}=${it.value}" }
        return repond(chemin, parametres)
    }
    override suspend fun post(chemin: String, corps: JsonElement): JsonElement { demandes += "POST $chemin $corps"; return repond("POST $chemin", emptyMap()) }
    override suspend fun supprime(chemin: String): JsonElement { demandes += "DELETE $chemin"; return repond("DELETE $chemin", emptyMap()) }
    override suspend fun appel(service: String, donnees: JsonObject): JsonObject {
        demandes += "CALL $service $donnees"
        return repond("call/$service", donnees.mapValues { it.value.toString().trim('"') }).jsonObject
    }
    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
    override fun entetes(methode: String, url: String): Map<String, String>? = null
    fun nombre(prefixe: String) = demandes.count { it.startsWith(prefixe) }
}

/** Le même igor-geo, mais places/box répond après [attente] ms (Overpass lent). */
class GeoLent(private val g: GeoFactice, var attente: Long = 3_000) : Geo by g {
    override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement {
        if (chemin == "places/box") kotlinx.coroutines.delay(attente)
        return g.get(chemin, parametres)
    }
}

/**
 * Igor en mémoire : chaque phrase demandée notée ; une réponse null, c'est un site trop ancien pour la route des phrases.
 * [lieu] : la réponse de la route du lieu touché (les faits notés dans [faits]) ; null : un site qui ne l'a pas encore.
 */
class IgorFactice(var reponse: (DemandePhrase) -> String? = { "Une phrase d'Igor." }, override val court: Boolean = false) : IgorPourExplorer {
    val demandes = mutableListOf<DemandePhrase>()
    /** Les contextes demandés (ce que la carte raconte à Igor). */
    val questions: List<String> get() = demandes.map { it.contexte }
    var etats: List<EntityState> = emptyList()
    val faits = mutableListOf<FaitsLieu>()
    var lieu: (FaitsLieu) -> String? = { "Il ferme dans vingt minutes." }
    override suspend fun phrase(d: DemandePhrase): String? { demandes += d; return reponse(d) }
    override suspend fun lieu(f: FaitsLieu): String? { faits += f; return lieu.invoke(f) }
    override suspend fun etats(): List<EntityState> = etats
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChercherEtatTest {
    private val paris = PointGeo(48.8566, 2.3522)
    private val soir = LocalDateTime.of(2026, 12, 3, 20, 0)
    private val zinc = """{"id":"n42","lat":48.8566,"lon":2.357,"class":"food","subclass":"restaurant","name":"Le Petit Zinc","rank":3,"d":350,"opening_hours":"Mo-Su 12:00-23:00","addr:street":"rue Voltaire"}"""

    private class Banc(val e: ExplorerEtat, val geo: GeoFactice, val carte: CarteFactice, val igor: IgorFactice, val memoire: MemoireEnRam)

    private fun TestScope.banc(igorOn: Boolean = true, position: PointGeo? = paris, igor: IgorFactice = IgorFactice(), relais: (GeoFactice) -> Geo = { it }): Banc {
        val b = Banc(ExplorerEtat(), GeoFactice(), CarteFactice(), igor, MemoireEnRam())
        b.geo.reponses["places/near"] = { """{"ok":true,"places":[$zinc]}""" }
        b.geo.reponses["places/info"] = { """{"ok":true,"place":$zinc}""" }
        b.geo.reponses["place/more"] = { """{"ok":true,"fsq":{"rating":8.8,"price":"€€","open_now":true},"web":null,"keys":{"foursquare":true,"tavily":false}}""" }
        b.geo.refus["saved"] = 404
        val m = MoteurChercher(b.e, relais(b.geo), b.carte, if (igorOn) b.igor else null, b.memoire, horloge = { currentTime + 1_000_000_000L }, maintenant = { soir })
        if (position != null) b.e.carte.recoitPosition(PositionCarte(position, null, 0.0, 8.0, 0L))
        backgroundScope.launch { m.suis() }
        runCurrent()
        return b
    }

    @Test fun `typing searches 600 ms after the last key, from three characters`() = runTest {
        val b = banc()
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[{"lat":48.86,"lon":2.34,"name":"Pharmacie du Centre","address":"3 rue X"}]}""" }
        b.e.ecrit("ph"); advanceTimeBy(1000); runCurrent()
        assertEquals(0, b.geo.nombre("CALL car_search"))
        b.e.ecrit("pha"); advanceTimeBy(300)
        b.e.ecrit("phar"); advanceTimeBy(599); runCurrent()
        assertEquals(0, b.geo.nombre("CALL car_search"))
        advanceTimeBy(2); runCurrent()
        assertEquals(1, b.geo.nombre("CALL car_search"))
        assertTrue(b.geo.demandes.last().contains("\"query\":\"phar\""))
        assertTrue(b.geo.demandes.last().contains("\"latitude\":48.8566"))
        assertEquals(listOf("Pharmacie du Centre"), b.e.recherche.resultats.value.map { it.nom })
        assertNull(b.e.recherche.message.value)
    }

    @Test fun `nothing found and search refused are said`() = runTest {
        val b = banc()
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[]}""" }
        b.e.ecrit("zzzz"); advanceTimeBy(700); runCurrent()
        assertEquals("Rien trouvé.", b.e.recherche.message.value)
        b.geo.reponses["call/car_search"] = { """{"ok":false,"error":"x"}""" }
        b.e.ecrit("zzzzz"); advanceTimeBy(700); runCurrent()
        assertEquals("Recherche impossible (pas d'internet ?)", b.e.recherche.message.value)
    }

    @Test fun `a tile around you shows its places, on the map too`() = runTest {
        val b = banc()
        b.e.ouvreCategorie(Categorie.RESTAURANTS); runCurrent()
        val d = b.geo.demandes.first { it.startsWith("GET places/near") }
        assertTrue(d, d.contains("r=2000") && d.contains("n=60") && d.contains("s=restaurant,fast_food,food_court"))
        assertEquals(listOf("Le Petit Zinc"), b.e.recherche.lieuxCategorie.value.map { it.nom })
        // Comme sur le site : une épingle, la forme et la couleur de sa famille.
        b.carte.points[Couche.CATEGORIES]!!.single().let {
            assertEquals(work.igor.commun.explorer.Famille.MANGER, it.forme)
            assertEquals(work.igor.commun.explorer.Epingles.couleur(work.igor.commun.explorer.Famille.MANGER), it.couleur)
        }
        assertEquals(2, b.carte.cadre.size)
        // Randos allume aussi les sentiers.
        b.e.ouvreCategorie(Categorie.RANDOS); runCurrent()
        assertTrue(work.igor.commun.explorer.Calque.SENTIERS in b.e.carte.reglages.value.calques)
    }

    // --- la recherche dans la zone regardée (12 décembre) ---
    private val lyon = PointGeo(45.7640, 4.8357)
    private fun pharmacie(id: String, nordM: Double, nom: String = "Pharmacie $id") =
        Lieu("mbx:$id", PointGeo(lyon.lat + nordM / 111_320.0, lyon.lon), "pharmacy", "pharmacy", nom, 3)
    /** igor-geo tel qu'il est : la bibliothèque de places/near n'est plus fabriquée (option places_build), pas de clé TomTom. */
    private fun Banc.igorGeoReel() {
        geo.reponses["places/near"] = { """{"ok":true,"library":"empty","places":[]}""" }
        geo.refus["places/box"] = 404 // un igor-geo plus ancien que la 0.84.0
        geo.reponses["call/car_pois"] = { """{"ok":false,"error":"pas de clé TomTom"}""" }
        geo.reponses["call/car_nearby"] = { """{"ok":false,"error":"recherche impossible pour l'instant (service OpenStreetMap occupé ou pas d'internet)"}""" }
    }

    @Test fun `a tile looks where the map looks - the zone's pharmacies, even with igor-geo's library empty`() = runTest {
        val b = banc() // l'utilisateur est à Paris ; il regarde Lyon
        b.igorGeoReel()
        b.carte.lieuxDuMoteur = (1..6).map { pharmacie("$it", it * 140.0) } + Lieu("mbx:c", lyon, "cafe", "cafe", "Le Comptoir", 3)
        b.e.carte.cameraBougee(CameraCarte(lyon, 15.0, 0.0, 0.0), true)
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        assertEquals((1..6).map { "Pharmacie $it" }, b.e.recherche.lieuxCategorie.value.map { it.nom })
        assertNull(b.e.recherche.message.value)
        // Autour du centre de l'écran, pas de l'utilisateur ; la liste mesure depuis là.
        assertEquals(lyon, b.carte.demandesAutour.last().first)
        assertTrue(b.geo.demandes.last { it.startsWith("GET places/near") }.contains("p=45.76400,4.83570"))
        assertEquals(lyon, b.e.recherche.origine.value)
        assertEquals(6, b.carte.points[Couche.CATEGORIES]!!.size)
    }

    @Test fun `zoomed in tight, the search widens by steps around the centre, then the map zooms out on the results`() = runTest {
        val b = banc(position = null)
        b.igorGeoReel()
        b.carte.lieuxDuMoteur = listOf(pharmacie("1", 60.0), pharmacie("2", -400.0)) + (3..6).map { pharmacie("$it", 2_000.0 + it * 50) }
        b.e.carte.cameraBougee(CameraCarte(lyon, 19.0, 0.0, 0.0), true)
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        assertEquals(listOf(1_000, 3_000), b.carte.demandesAutour.map { it.second })
        assertEquals(6, b.e.recherche.lieuxCategorie.value.size)
        assertEquals("Pharmacie 1", b.e.recherche.lieuxCategorie.value.first().nom)
        // Les résultats ne tiennent pas dans l'écran (zoom 19) : la carte se cadre sur eux et sur le centre regardé.
        assertEquals(7, b.carte.cadre.size)
        assertTrue(lyon in b.carte.cadre)
    }

    @Test fun `results already on screen do not move the map, and the user in the zone is the reference`() = runTest {
        val ici = PointGeo(lyon.lat - 300 / 111_320.0, lyon.lon)
        val b = banc(position = ici)
        b.igorGeoReel()
        b.carte.lieuxDuMoteur = (1..5).map { pharmacie("$it", it * 100.0 - 300.0) }
        b.e.carte.cameraBougee(CameraCarte(lyon, 14.0, 0.0, 0.0), true)
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        assertEquals(ici, b.e.recherche.origine.value)
        assertEquals("Pharmacie 1", b.e.recherche.lieuxCategorie.value.first().nom)
        assertTrue(b.carte.cadre.isEmpty())
    }

    @Test fun `TomTom (car_pois) fills in what the map tiles do not know - car_nearby is never asked`() = runTest {
        val b = banc()
        b.igorGeoReel()
        b.geo.reponses["call/car_pois"] = { p -> """{"ok":true,"source":"tomtom","pois":[{"id":"tt1","kind":"pharmacy","lat":${p["latitude"]},"lon":${p["longitude"]},"label":"Pharmacie TomTom","brand":""}]}""" }
        b.e.carte.cameraBougee(CameraCarte(lyon, 11.0, 0.0, 0.0), true)
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        val d = b.geo.demandes.first { it.startsWith("CALL car_pois") }
        assertTrue(d, d.contains("\"latitude\":45.764") && d.contains("\"kinds\":\"pharmacy\""))
        assertEquals(listOf("Pharmacie TomTom"), b.e.recherche.lieuxCategorie.value.map { it.nom })
        // car_nearby cherche le long de l'itinéraire de la voiture et écrase son choix vocal : jamais d'ici.
        assertEquals(0, b.geo.nombre("CALL car_nearby"))
        // Rien nulle part : dit, sans « autour de vous ».
        b.igorGeoReel()
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        assertTrue(b.e.recherche.lieuxCategorie.value.isEmpty())
        assertEquals(work.igor.commun.explorer.ZoneRecherche.RIEN, b.e.recherche.message.value)
        assertEquals(0, b.geo.nombre("CALL car_nearby"))
    }

    @Test fun `igor-geo's box route is asked first at each step, with the step's box - and skipped once it answers 404`() = runTest {
        val b = banc(position = null)
        b.igorGeoReel()
        b.geo.refus.remove("places/box")
        val boite = """{"id":"n77","lat":45.7650,"lon":4.8360,"class":"shop","subclass":"pharmacy","name":"Grande Pharmacie de la Place des Terreaux","rank":3,"opening_hours":"Mo-Sa 09:00-19:30"}"""
        b.geo.reponses["places/box"] = { """{"ok":true,"source":"overpass","bbox":[45.75,4.82,45.77,4.85],"reduced":false,"sortes":["pharmacy","chemist"],"ignored":[],"total":1,"truncated":false,"places":[$boite]}""" }
        b.e.carte.cameraBougee(CameraCarte(lyon, 19.0, 0.0, 0.0), true)
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        val boites = b.geo.demandes.filter { it.startsWith("GET places/box ") }
        assertEquals(4, boites.size) // un par palier (1 lieu : jamais assez)
        val premiere = b.geo.demandes.indexOfFirst { it.startsWith("GET places/") }
        assertTrue(b.geo.demandes[premiere].startsWith("GET places/box "))
        assertTrue(boites[0], boites[0].contains("s=pharmacy,chemist&n=60"))
        // La bibliothèque d'igor-geo est vide (library: empty) : places/near n'est demandé qu'une fois.
        assertEquals(1, b.geo.nombre("GET places/near "))
        val (sud, ouest, nord, est) = Regex("bbox=([^&]+)").find(boites[0])!!.groupValues[1].split(",").map { it.toDouble() }
        assertEquals(2 * 1_000.0, (nord - sud) * 111_320.0, 20.0) // le palier de 1 km, autour du centre
        assertTrue(sud < lyon.lat && lyon.lat < nord && ouest < lyon.lon && lyon.lon < est)
        assertEquals(listOf("Grande Pharmacie de la Place des Terreaux"), b.e.recherche.lieuxCategorie.value.map { it.nom })
        assertEquals("Mo-Sa 09:00-19:30", b.e.recherche.lieuxCategorie.value.single().infos["opening_hours"])
        // Occupée (503) ou « ok » faux : repli sur les autres sources pour cette recherche, redemandée à la suivante.
        b.geo.refus["places/box"] = 503
        b.carte.lieuxDuMoteur = (1..5).map { pharmacie("$it", it * 100.0) }
        val avant = b.geo.nombre("GET places/box ")
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        assertEquals(5, b.e.recherche.lieuxCategorie.value.size)
        assertEquals(avant + 1, b.geo.nombre("GET places/box "))
        b.geo.refus.remove("places/box")
        b.geo.reponses["places/box"] = { """{"ok":false,"error":"lieux indisponibles pour l'instant","places":[]}""" }
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        assertEquals(5, b.e.recherche.lieuxCategorie.value.size)
        assertEquals(avant + 2, b.geo.nombre("GET places/box "))
        // Une route absente (igor-geo plus ancien) : repli propre, et plus demandée ensuite.
        b.geo.refus["places/box"] = 404
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        assertEquals(5, b.e.recherche.lieuxCategorie.value.size)
        val apres = b.geo.nombre("GET places/box ")
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        assertEquals(apres, b.geo.nombre("GET places/box "))
        assertEquals(5, b.e.recherche.lieuxCategorie.value.size)
    }

    @Test fun `a slow box route does not hold back the other sources - they show first, the box joins later`() = runTest {
        var lent: GeoLent? = null
        val b = banc(position = null, relais = { g -> GeoLent(g).also { lent = it } })
        b.igorGeoReel()
        b.geo.refus.remove("places/box")
        b.carte.lieuxDuMoteur = listOf(pharmacie("1", 100.0))
        b.geo.reponses["places/box"] = { """{"ok":true,"places":[{"id":"n9","lat":45.7650,"lon":4.8360,"class":"pharmacy","subclass":"pharmacy","name":"Pharmacie de la Boite","rank":3}]}""" }
        b.e.carte.cameraBougee(CameraCarte(lyon, 15.0, 0.0, 0.0), true)
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        assertTrue(b.e.recherche.lieuxCategorie.value.any { it.nom == "Pharmacie 1" })
        assertTrue(b.e.recherche.lieuxCategorie.value.none { it.nom == "Pharmacie de la Boite" })
        advanceTimeBy(5_000); runCurrent()
        assertTrue(b.e.recherche.lieuxCategorie.value.any { it.nom == "Pharmacie de la Boite" })
        // Trop lente (au-delà de 20 s) : abandonnée, la recherche finit avec le reste.
        lent!!.attente = 60_000
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        advanceTimeBy(25_000); runCurrent()
        assertFalse(b.e.recherche.enCours.value)
        assertEquals(listOf("Pharmacie 1"), b.e.recherche.lieuxCategorie.value.map { it.nom })
    }

    @Test fun `the map's own places are filtered by kind before being cut - pharmacies among hundreds of cafes`() = runTest {
        val b = banc()
        b.igorGeoReel()
        b.carte.lieuxDuMoteur = (1..200).map { Lieu("mbx:c$it", PointGeo(lyon.lat, lyon.lon + it / 1e5), "cafe", "cafe", "Café $it", 3) } +
            (1..6).map { pharmacie("$it", it * 100.0) }
        b.e.carte.cameraBougee(CameraCarte(lyon, 15.0, 0.0, 0.0), true)
        b.e.ouvreCategorie(Categorie.PHARMACIES); runCurrent()
        assertEquals(6, b.e.recherche.lieuxCategorie.value.size)
        assertEquals(1, b.carte.demandesAutour.size) // trouvées au premier palier : la carte ne s'en va pas ailleurs
    }

    @Test fun `typing a kind word searches the zone looked at, typing a name keeps the name search near the view`() = runTest {
        val b = banc()
        b.igorGeoReel()
        b.carte.lieuxDuMoteur = (1..5).map { pharmacie("$it", it * 100.0) }
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[{"lat":45.76,"lon":4.83,"name":"Pharmacie du Centre","address":"Lyon"}]}""" }
        b.e.carte.cameraBougee(CameraCarte(lyon, 15.0, 0.0, 0.0), true)
        b.e.ecrit("pharmacies"); advanceTimeBy(700); runCurrent()
        assertEquals(0, b.geo.nombre("CALL car_search"))
        assertEquals("Pharmacies", b.e.recherche.genre.value?.nom)
        assertEquals(5, b.e.recherche.lieuxCategorie.value.size)
        assertEquals(5, b.carte.points[Couche.CATEGORIES]!!.size)
        // Un nom précis : la recherche par nom, la zone regardée en préférence de proximité (pas la position, à Paris).
        b.e.ecrit("pharmacie du Centre"); advanceTimeBy(700); runCurrent()
        assertNull(b.e.recherche.genre.value)
        assertTrue(b.carte.points[Couche.CATEGORIES]!!.isEmpty())
        assertTrue(b.geo.demandes.last().contains("\"latitude\":45.764"))
        assertEquals(listOf("Pharmacie du Centre"), b.e.recherche.resultats.value.map { it.nom })
    }

    @Test fun `a place's sheet reads igor-geo, then Igor says his word once, from facts`() = runTest {
        val b = banc()
        b.e.choisisMode(ModeDeplacement.A_PIED)
        b.e.ouvreFiche(Lieu("n42", PointGeo(48.8566, 2.357), "food", "restaurant", "Le Petit Zinc", 3)); runCurrent()
        assertEquals(Panneau.LIEU, b.e.panneaux.ouvert.value)
        assertEquals(1, b.geo.nombre("GET places/info id=n42"))
        assertTrue(b.geo.demandes.any { it.startsWith("GET place/more lat=48.856600&lon=2.357000&name=Le Petit Zinc&kind=Restaurant") })
        assertEquals(8.8, b.e.lieu.fiche.value!!.note!!, 0.0)
        assertEquals("Mo-Su 12:00-23:00", b.e.lieu.lieu.value!!.infos["opening_hours"])
        assertEquals(PhraseIgor.Dite("Il ferme dans vingt minutes."), b.e.lieu.phrase.value)
        // Des faits, pas une consigne : la route des phrases n'est pas prise.
        assertTrue(b.igor.demandes.isEmpty())
        val f = b.igor.faits.single()
        assertEquals("n42", f.id); assertEquals("Le Petit Zinc", f.nom); assertEquals("restaurant", f.sousClasse)
        assertEquals(350.0, f.distanceM!!.toDouble(), 5.0)
        assertEquals("pedestrian", f.mode)
        assertEquals(mapOf("opening_hours" to "Mo-Su 12:00-23:00"), f.tags)
        assertEquals(FaitsFsq(8.8, 2, true), f.fsq)
        assertTrue(b.carte.points[Couche.LIEU_CHOISI]!!.single().grand)
        // Rouverte : la phrase est gardée, Igor n'est pas redemandé.
        b.e.ouvreFiche(Lieu("n42", PointGeo(48.8566, 2.357), "food", "restaurant", "Le Petit Zinc", 3)); runCurrent()
        assertEquals(1, b.igor.faits.size)
        assertEquals(PhraseIgor.Dite("Il ferme dans vingt minutes."), b.e.lieu.phrase.value)
        b.e.panneaux.fermeTout(); runCurrent()
        assertTrue(b.carte.points[Couche.LIEU_CHOISI]!!.isEmpty())
    }

    @Test fun `Igor has nothing to say, nor the short fallback (RIEN) - no bubble, and he is not asked again`() = runTest {
        val b = banc()
        b.igor.lieu = { "  " }
        b.igor.reponse = { "RIEN" }
        val zinc = Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)
        b.e.ouvreFiche(zinc); runCurrent(); advanceTimeBy(3_001); runCurrent()
        assertEquals(PhraseIgor.Aucune, b.e.lieu.phrase.value)
        assertEquals(1, b.igor.demandes.size)
        b.igor.lieu = { "Enfin." }
        advanceTimeBy(10_000); b.e.ouvreFiche(zinc); runCurrent()
        assertEquals(1, b.igor.faits.size)
        assertEquals(1, b.igor.demandes.size)
        assertEquals(PhraseIgor.Aucune, b.e.lieu.phrase.value)
    }

    @Test fun `no notable fact - a short fallback by the phrase route, 3 s later, from the sheet's public data only`() = runTest {
        val b = banc()
        b.igor.lieu = { "" }
        b.igor.reponse = { " Bistrot bien noté, ouvert maintenant. " }
        val zinc = Lieu("n42", PointGeo(48.8566, 2.357), "food", "restaurant", "Le Petit Zinc", 3)
        b.e.ouvreFiche(zinc); runCurrent()
        assertEquals(1, b.igor.faits.size)
        // Même cadence que l'appel du lieu : une demande toutes les 3 s au plus ; « Igor regarde… » en attendant.
        assertTrue(b.igor.demandes.isEmpty())
        assertEquals(PhraseIgor.Attente, b.e.lieu.phrase.value)
        advanceTimeBy(3_001); runCurrent()
        val d = b.igor.demandes.single()
        assertEquals(work.igor.commun.explorer.InviteIgor.CONSIGNE_REPLI, d.question)
        assertEquals(FormatPhrase.TEXTE, d.format)
        assertTrue(d.contexte, d.contexte.contains("Le Petit Zinc") && d.contexte.contains("350 m") && d.contexte.contains("8.8/10"))
        assertFalse(d.contexte, d.contexte.contains("48.8") || d.contexte.contains("rue Voltaire") || d.contexte.contains("20:00"))
        assertEquals(PhraseIgor.Dite("Bistrot bien noté, ouvert maintenant."), b.e.lieu.phrase.value)
        // Une fois par lieu : rouverte, ni le lieu ni le repli ne sont redemandés.
        advanceTimeBy(10_000); b.e.ouvreFiche(zinc); runCurrent(); advanceTimeBy(3_001); runCurrent()
        assertEquals(1, b.igor.faits.size); assertEquals(1, b.igor.demandes.size)
        assertEquals(PhraseIgor.Dite("Bistrot bien noté, ouvert maintenant."), b.e.lieu.phrase.value)
    }

    @Test fun `on the head unit the short fallback is cut to 120 characters, and Rien d'utile shows nothing`() = runTest {
        val igor = IgorFactice(court = true).also { it.lieu = { "" } }
        val b = banc(igor = igor)
        val longue = "Un bistrot de quartier bien noté, ouvert jusqu'à 23 h. " + "Sa terrasse donne sur la place et reste agréable même en hiver grâce aux chauffages."
        igor.reponse = { longue }
        b.e.ouvreFiche(Lieu("n42", PointGeo(48.8566, 2.357), "food", "restaurant", "Le Petit Zinc", 3)); runCurrent()
        advanceTimeBy(3_001); runCurrent()
        assertEquals(PhraseIgor.Dite("Un bistrot de quartier bien noté, ouvert jusqu'à 23 h."), b.e.lieu.phrase.value)
        igor.reponse = { "Rien d'utile à dire." }
        advanceTimeBy(10_000); b.e.ouvreFiche(Lieu("n43", PointGeo(48.8566, 2.358), "food", "cafe", "Le Grand Zinc", 3)); runCurrent()
        advanceTimeBy(3_001); runCurrent()
        assertEquals(PhraseIgor.Aucune, b.e.lieu.phrase.value)
        assertEquals(2, igor.demandes.size)
    }

    @Test fun `the short fallback fails - nothing shown, the sheet stays, asked again at the next opening`() = runTest {
        val b = banc()
        b.igor.lieu = { "" }
        b.igor.reponse = { throw SiteException(429, "Trop de questions : attendez une minute.") }
        val zinc = Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)
        b.e.ouvreFiche(zinc); runCurrent(); advanceTimeBy(3_001); runCurrent()
        assertEquals(PhraseIgor.Aucune, b.e.lieu.phrase.value)
        assertEquals(Panneau.LIEU, b.e.panneaux.ouvert.value)
        assertEquals("Le Petit Zinc", b.e.lieu.lieu.value!!.nom)
        assertEquals(1, b.igor.demandes.size)
        // Un échec du repli n'est pas un site ancien : la route du lieu reste celle qu'on prend d'abord.
        b.igor.reponse = { "Enfin." }
        advanceTimeBy(10_000); b.e.ouvreFiche(zinc); runCurrent(); advanceTimeBy(3_001); runCurrent()
        assertEquals(2, b.igor.faits.size); assertEquals(2, b.igor.demandes.size)
        assertEquals(PhraseIgor.Dite("Enfin."), b.e.lieu.phrase.value)
    }

    @Test fun `another sheet opened while the fallback waits - the fallback is dropped, and asked again later`() = runTest {
        val b = banc()
        b.igor.lieu = { if (it.id == "n42") "" else "Il ferme dans vingt minutes." }
        val zinc = Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)
        b.e.ouvreFiche(zinc); runCurrent()
        advanceTimeBy(1_000)
        b.e.ouvreFiche(Lieu("n43", paris, "food", "restaurant", "Le Grand Zinc", 3)); runCurrent()
        advanceTimeBy(2_001); runCurrent()
        assertTrue(b.igor.demandes.isEmpty())
        assertEquals(PhraseIgor.Dite("Il ferme dans vingt minutes."), b.e.lieu.phrase.value)
        advanceTimeBy(10_000); b.e.ouvreFiche(zinc); runCurrent(); advanceTimeBy(3_001); runCurrent()
        assertEquals(3, b.igor.faits.size); assertEquals(1, b.igor.demandes.size)
        assertEquals(PhraseIgor.Dite("Une phrase d'Igor."), b.e.lieu.phrase.value)
    }

    @Test fun `when Igor cannot answer by himself the sheet shows no bubble`() = runTest {
        for (refus in listOf(SiteException(429, "Trop de questions : attendez une minute."), SiteException(502, "Igor ne répond pas."),
            SiteException(403, "refus"), SiteException(400, "refus"), java.io.IOException("réseau"))) {
            val b = banc()
            b.igor.lieu = { throw refus }
            b.e.ouvreFiche(Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)); runCurrent()
            assertEquals(refus.message, PhraseIgor.Aucune, b.e.lieu.phrase.value)
            // Un refus n'est pas un site ancien : l'ancien chemin n'est pas essayé.
            assertTrue(b.igor.demandes.isEmpty())
        }
        val sans = banc(igorOn = false)
        sans.e.ouvreFiche(Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)); runCurrent()
        assertEquals(PhraseIgor.Aucune, sans.e.lieu.phrase.value)
    }

    @Test fun `a failed word (quota, network) is not kept - asked again at the next opening, nothing shown meanwhile`() = runTest {
        val b = banc()
        b.igor.lieu = { throw SiteException(429, "Trop de questions : attendez une minute.") }
        val zinc = Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)
        b.e.ouvreFiche(zinc); runCurrent()
        assertEquals(PhraseIgor.Aucune, b.e.lieu.phrase.value)
        b.igor.lieu = { "Enfin." }
        advanceTimeBy(10_000); b.e.ouvreFiche(zinc); runCurrent()
        assertEquals(2, b.igor.faits.size)
        assertEquals(PhraseIgor.Dite("Enfin."), b.e.lieu.phrase.value)
        // Dite : gardée, plus redemandée.
        advanceTimeBy(10_000); b.e.ouvreFiche(zinc); runCurrent()
        assertEquals(2, b.igor.faits.size)
    }

    @Test fun `a Mapbox place touched while the guidance session holds the map - Igor is still asked`() = runTest {
        val b = banc()
        b.geo.reponses["places/near"] = { """{"ok":true,"places":[]}""" }
        // Comme dans l'application : la session du guidage (moteur sur le relais) attachée à la même carte que l'écran.
        val session = work.igor.explorer.ecrans.etat.SessionGuidage(b.e, backgroundScope, moteur = { kotlinx.coroutines.awaitCancellation() })
        session.attache(b.carte); session.visible(true); session.demarre()
        backgroundScope.launch { work.igor.explorer.ecrans.etat.LiaisonCarte(b.e, b.carte).suis() }
        runCurrent()
        val cafe = work.igor.commun.explorer.PoisMapbox.lieu("Café de Flore", "cafe", "food_and_drink", null, PointGeo(48.854, 2.3325), "777")!!
        b.carte.toucheLieu(cafe); runCurrent()
        assertEquals("Café de Flore", b.igor.faits.single().nom)
        assertEquals(PhraseIgor.Dite("Il ferme dans vingt minutes."), b.e.lieu.phrase.value)
        // Sans fait notable, le site répond un texte vide, et le repli court RIEN : pas de bulle.
        b.igor.lieu = { "" }
        b.igor.reponse = { "RIEN" }
        advanceTimeBy(10_000)
        b.carte.toucheLieu(work.igor.commun.explorer.PoisMapbox.lieu("Le Procope", "restaurant", "food_and_drink", null, PointGeo(48.853, 2.338), "778")!!); runCurrent()
        advanceTimeBy(3_001); runCurrent()
        assertEquals(2, b.igor.faits.size)
        assertEquals(1, b.igor.demandes.size)
        assertEquals(PhraseIgor.Aucune, b.e.lieu.phrase.value)
        session.termine()
    }

    @Test fun `places opened one after the other - one word every 3 s at most, Igor regarde shown while waiting`() = runTest {
        val b = banc()
        b.e.ouvreFiche(Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)); runCurrent()
        assertEquals(1, b.igor.faits.size)
        b.e.ouvreFiche(Lieu("n43", paris, "food", "restaurant", "Le Grand Zinc", 3)); runCurrent()
        assertEquals(1, b.igor.faits.size)
        // L'interaction se voit pendant l'attente (12 décembre) : « Igor regarde… ».
        assertEquals(PhraseIgor.Attente, b.e.lieu.phrase.value)
        // Une troisième fiche avant la fin de l'attente : la deuxième n'est jamais demandée.
        advanceTimeBy(1_000)
        b.e.ouvreFiche(Lieu("n44", paris, "food", "restaurant", "Le Zinc du coin", 3)); runCurrent()
        assertEquals(1, b.igor.faits.size)
        advanceTimeBy(2_001); runCurrent()
        assertEquals(2, b.igor.faits.size)
        assertEquals("Le Zinc du coin", b.igor.faits.last().nom)
        assertEquals(PhraseIgor.Dite("Il ferme dans vingt minutes."), b.e.lieu.phrase.value)
    }

    @Test fun `a site without the place route (404) - the old phrase route is taken, then directly`() = runTest {
        val b = banc()
        b.igor.lieu = { null }
        b.e.ouvreFiche(Lieu("n42", PointGeo(48.8566, 2.357), "food", "restaurant", "Le Petit Zinc", 3)); runCurrent()
        assertEquals(PhraseIgor.Dite("Une phrase d'Igor."), b.e.lieu.phrase.value)
        assertEquals(1, b.igor.faits.size)
        assertTrue(b.igor.questions.single().startsWith(DemandePhrase.VOUVOIEMENT + "Je regarde sur la carte « Le Petit Zinc » (Restaurant, rue Voltaire), à 350 m de moi. Il est 20:00, horaires : Mo-Su 12:00-23:00, note Foursquare 8.8/10"))
        // Sans question de l'utilisateur : tout ce qui vient de la fiche est dans le contexte.
        assertNull(b.igor.demandes.single().question)
        assertEquals(FormatPhrase.TEXTE, b.igor.demandes.single().format)
        // Le lieu suivant : la route du lieu n'est plus essayée.
        advanceTimeBy(10_000)
        b.e.ouvreFiche(Lieu("n43", paris, "food", "restaurant", "Le Grand Zinc", 3)); runCurrent()
        assertEquals(1, b.igor.faits.size)
        assertEquals(2, b.igor.demandes.size)
        // Par l'ancien chemin aussi : rien à dire ou un refus, pas de bulle.
        b.igor.reponse = { " " }
        advanceTimeBy(10_000)
        b.e.ouvreFiche(Lieu("n44", paris, "food", "restaurant", "Le Zinc du coin", 3)); runCurrent()
        assertEquals(PhraseIgor.Aucune, b.e.lieu.phrase.value)
        b.igor.reponse = { throw SiteException(429, "Trop de questions : attendez une minute.") }
        advanceTimeBy(10_000)
        b.e.ouvreFiche(Lieu("n45", paris, "food", "restaurant", "Le Zinc d'en face", 3)); runCurrent()
        assertEquals(PhraseIgor.Aucune, b.e.lieu.phrase.value)
    }

    @Test fun `an Igor older than the phrase route - said quietly, nothing else asked`() = runTest {
        val b = banc()
        b.igor.lieu = { null }
        b.igor.reponse = { null }
        b.e.ouvreFiche(Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)); runCurrent()
        assertEquals(PhraseIgor.Echec(DemandePhrase.SITE_ANCIEN), b.e.lieu.phrase.value)
        advanceTimeBy(10_000)
        b.e.ouvreFiche(Lieu("n43", paris, "food", "restaurant", "Le Grand Zinc", 3)); runCurrent()
        assertEquals(1, b.igor.demandes.size)
        assertEquals(1, b.igor.faits.size)
        assertEquals(PhraseIgor.Echec(DemandePhrase.SITE_ANCIEN), b.e.lieu.phrase.value)
        b.e.demandeAIgor("un resto ouvert ?"); runCurrent()
        assertEquals(DemandePhrase.SITE_ANCIEN, b.e.lieuxIgor.phrase.value)
        assertFalse(b.e.lieuxIgor.enCours.value)
        assertEquals(1, b.igor.demandes.size)
    }

    @Test fun `a search result opens its sheet and joins the history`() = runTest {
        val b = banc()
        b.e.choisisResultat(ResultatRecherche("Gare de Lyon", "Paris 12e", PointGeo(48.8443, 2.3744))); runCurrent()
        assertEquals("Gare de Lyon", b.e.lieu.lieu.value!!.nom)
        assertEquals(listOf("Gare de Lyon"), b.e.recherche.historique.value.map { it.nom })
        assertTrue(b.memoire.lis(MemoireChercher.HISTORIQUE)!!.contains("Gare de Lyon"))
        // Pas d'id de la bibliothèque : le lieu de même nom à 120 m (ici aucun) ; la fiche reste celle de la recherche.
        assertTrue(b.geo.demandes.any { it.startsWith("GET places/near") && it.contains("r=120") })
    }

    @Test fun `going there hands the place to the routes and opens their panel`() = runTest {
        val b = banc()
        val l = Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)
        val recu = async { b.e.lieu.allerVers.first() }
        runCurrent()
        b.e.allerVers(l); runCurrent()
        assertEquals(l, recu.await())
        assertEquals(Panneau.ITINERAIRES, b.e.panneaux.ouvert.value)
        b.e.choisisMode(ModeDeplacement.A_PIED); runCurrent()
        assertEquals("pedestrian", b.memoire.lis(MemoireChercher.MODE))
    }

    @Test fun `while choosing a route, a place searched again becomes a stop and the routes come back`() = runTest {
        val b = banc()
        b.e.allerVers(Lieu("n1", PointGeo(49.05, 2.1), "", "", "Pontoise", 3)); runCurrent()
        assertFalse(b.e.peutAjouterEtape(Lieu("n1", PointGeo(49.05, 2.1), "", "", "Pontoise", 3)))
        b.e.chercherEtape(); runCurrent()
        assertEquals(Panneau.RECHERCHE, b.e.panneaux.ouvert.value)
        assertEquals("Pontoise", b.e.itineraires.destination.value!!.nom)
        val zinc = Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)
        b.e.ouvreFiche(zinc); runCurrent()
        assertTrue(b.e.peutAjouterEtape(zinc))
        b.e.ajouteEnEtape(zinc); runCurrent()
        assertEquals(listOf("Le Petit Zinc"), b.e.itineraires.destination.value!!.etapes.map { it.nom })
        assertEquals(Panneau.ITINERAIRES, b.e.panneaux.ouvert.value)
        // Le retour ne repasse pas par la recherche ni la fiche.
        b.e.panneaux.retour()
        assertNull(b.e.panneaux.ouvert.value)
    }

    @Test fun `closing the sheet or a tab while searching a stop cancels the route choice, nothing stays behind`() = runTest {
        val b = banc()
        b.e.allerVers(Lieu("n1", PointGeo(49.05, 2.1), "", "", "Pontoise", 3)); runCurrent()
        b.e.chercherEtape(); runCurrent()
        b.e.fermePanneaux(); runCurrent()
        assertNull(b.e.itineraires.destination.value)
        b.e.allerVers(Lieu("n1", PointGeo(49.05, 2.1), "", "", "Pontoise", 3)); runCurrent()
        b.e.chercherEtape(); runCurrent()
        b.e.onglet(Panneau.CALQUES); runCurrent()
        assertNull(b.e.itineraires.destination.value)
    }

    @Test fun `without a trip, a place has no stop button`() = runTest {
        val b = banc()
        assertFalse(b.e.peutAjouterEtape(Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)))
    }

    @Test fun `the map touched gives the place there, else this point`() = runTest {
        val b = banc()
        b.e.touche(Touche.Carte(PointGeo(48.8566, 2.357))); runCurrent()
        assertEquals("Le Petit Zinc", b.e.lieu.lieu.value!!.nom)
        b.geo.reponses["places/near"] = { p -> if (p["r"] == "60") """{"ok":true,"places":[]}""" else """{"ok":true,"places":[$zinc]}""" }
        b.e.touche(Touche.Carte(PointGeo(48.8570, 2.3580))); runCurrent()
        assertEquals(SorteFiche.CE_POINT, b.e.lieu.sorte.value)
        assertEquals("Ce point", b.e.lieu.lieu.value!!.nom)
        assertTrue(b.e.lieu.pres.value!!.startsWith("près de Le Petit Zinc"))
        // Un panneau d'une autre équipe ouvert : la carte touchée ne le lui prend pas.
        b.e.panneaux.ouvre(Panneau.TRAJETS)
        b.e.touche(Touche.Carte(PointGeo(48.8566, 2.357))); runCurrent()
        assertEquals(Panneau.TRAJETS, b.e.panneaux.ouvert.value)
    }

    @Test fun `a Mapbox place touched opens its card, with igor-geo's extras, even when igor-geo has no library`() = runTest {
        val b = banc()
        // La bibliothèque d'igor-geo est vide (places_build éteint) : rien à 120 m.
        b.geo.reponses["places/near"] = { """{"ok":true,"places":[]}""" }
        val cafe = work.igor.commun.explorer.PoisMapbox.lieu("Café de Flore", "cafe", "food_and_drink", null, PointGeo(48.854, 2.3325), "777")!!
        // Par la carte, comme CarteMapbox le fait : EcouteurCarte.lieuTouche → Touche.Poi.
        backgroundScope.launch { work.igor.explorer.ecrans.etat.LiaisonCarte(b.e, b.carte).suis() }
        runCurrent()
        b.carte.toucheLieu(cafe); runCurrent()
        assertEquals(Panneau.LIEU, b.e.panneaux.ouvert.value)
        assertEquals(SorteFiche.LIEU, b.e.lieu.sorte.value)
        val l = b.e.lieu.lieu.value!!
        assertEquals("Café de Flore", l.nom); assertEquals("cafe", l.sousClasse); assertEquals("mbx:777", l.id)
        // Les extras de la fiche (Foursquare, le web) sont demandés par son nom et son genre.
        val more = b.geo.demandes.last { it.startsWith("GET place/more") }
        assertTrue(more, more.contains("name=Café de Flore") && more.contains("kind=Café"))
        assertEquals(8.8, b.e.lieu.fiche.value!!.note!!, 1e-9)
        // L'épingle du lieu choisi est posée.
        assertEquals(listOf("mbx:777"), b.carte.points[Couche.LIEU_CHOISI]!!.map { it.id })
        // Un panneau d'une autre équipe ouvert : il reste.
        b.e.panneaux.ouvre(Panneau.TRAJETS)
        b.carte.toucheLieu(cafe); runCurrent()
        assertEquals(Panneau.TRAJETS, b.e.panneaux.ouvert.value)
    }

    @Test fun `on the road (car trip followed by the camera) - car places at every zoom, restaurants only inside an area`() = runTest {
        // Une aire à 1 km au nord, son restaurant ; une station, un parking ; un restaurant et un musée en ville.
        val aire = 48.8656
        val pois = listOf(
            """{"id":"aire","kind":"rest","lat":$aire,"lon":2.3522,"name":"Aire de Paris"}""",
            """{"id":"resto-aire","kind":"restaurant","lat":${aire + 0.001},"lon":2.3522,"name":"Relais"}""",
            """{"id":"pompe","kind":"fuel","lat":48.8500,"lon":2.3600,"name":"Station"}""",
            """{"id":"parc","kind":"parking","lat":48.8510,"lon":2.3400,"name":"Parking"}""",
            """{"id":"resto-ville","kind":"restaurant","lat":48.8570,"lon":2.3530,"name":"Bistrot"}""",
            """{"id":"musee","kind":"museum","lat":48.8580,"lon":2.3500,"name":"Musée"}""",
        )
        val b = Banc(ExplorerEtat(), GeoFactice(), CarteFactice(), IgorFactice(), MemoireEnRam())
        b.geo.reponses["call/car_map_pois"] = { """{"ok":true,"pois":[${pois.joinToString(",")}]}""" }
        b.geo.reponses["places"] = { """{"ok":true,"complete":true,"f":[["n42",2.357,48.8566,"food","restaurant","Le Petit Zinc",3]]}""" }
        b.geo.refus["saved"] = 404
        b.e.carte.recoitPosition(PositionCarte(paris, null, 0.0, 8.0, 0L))
        val m = MoteurChercher(b.e, b.geo, b.carte, null, b.memoire, horloge = { currentTime + 1_000_000_000L }, maintenant = { soir })
        backgroundScope.launch { m.suis() }
        runCurrent()
        b.e.guidage.actif.value = true
        // Vue large (zoom 9), la caméra suit : en route, les lieux de la voiture et le restaurant de l'aire, rien d'autre.
        b.e.carte.cameraBougee(CameraCarte(paris, 9.0, 0.0, 0.0), parLeDoigt = false); advanceTimeBy(400); runCurrent()
        assertEquals(setOf("poi:aire", "poi:resto-aire", "poi:pompe", "poi:parc"), b.carte.points[Couche.LIEUX]!!.map { it.id }.toSet())
        // L'écran de l'autoradio, sans guidage, la carte déplacée, des familles décochées : les mêmes lieux de la voiture.
        b.e.guidage.actif.value = false; b.e.carte.arreteSuivi(); b.e.trajetEnCours.debut.value = 1L
        b.e.chercher.couche.eteintes.value = setOf(Famille.VOITURE, Famille.NATURE); advanceTimeBy(400); runCurrent()
        assertEquals(setOf("poi:aire", "poi:resto-aire", "poi:pompe", "poi:parc"), b.carte.points[Couche.LIEUX]!!.map { it.id }.toSet())
        b.e.trajetEnCours.debut.value = null; b.e.chercher.couche.eteintes.value = emptySet(); b.e.carte.suivre(); b.e.guidage.actif.value = true; runCurrent()
        // De près, toujours en route : le restaurant de la bibliothèque, en ville, ne vient pas.
        b.e.carte.cameraBougee(CameraCarte(paris, 15.0, 0.0, 0.0), parLeDoigt = false); advanceTimeBy(400); runCurrent()
        assertEquals(setOf("poi:aire", "poi:resto-aire", "poi:pompe", "poi:parc"), b.carte.points[Couche.LIEUX]!!.map { it.id }.toSet())
        // Le doigt coupe le suivi : la carte habituelle (tout, de près ; rien sous le zoom 12).
        b.e.carte.arreteSuivi(); advanceTimeBy(400); runCurrent()
        assertTrue(b.carte.points[Couche.LIEUX]!!.map { it.id }.containsAll(listOf("n42", "poi:resto-ville", "poi:musee")))
        b.e.carte.cameraBougee(CameraCarte(paris, 9.0, 0.0, 0.0), parLeDoigt = true); advanceTimeBy(400); runCurrent()
        assertTrue(b.carte.points[Couche.LIEUX]!!.isEmpty())
    }

    @Test fun `the places layer follows the view and the families`() = runTest {
        val b = banc()
        b.geo.reponses["places"] = { """{"ok":true,"complete":true,"f":[["n42",2.357,48.8566,"food","restaurant","Le Petit Zinc",3],["n7",2.35,48.85,"health","pharmacy","Pharma",3]]}""" }
        b.e.carte.cameraBougee(CameraCarte(paris, 15.0, 0.0, 0.0), true); advanceTimeBy(400); runCurrent()
        assertEquals(9, b.geo.nombre("GET places t=14/"))
        assertEquals(setOf("n42", "n7"), b.carte.points[Couche.LIEUX]!!.map { it.id }.toSet())
        b.e.basculeFamille(Famille.MANGER, false); advanceTimeBy(400); runCurrent()
        assertEquals(listOf("n7"), b.carte.points[Couche.LIEUX]!!.map { it.id })
        assertEquals("manger", b.memoire.lis(MemoireChercher.FAMILLES))
        // Les carrés sont gardés : pas redemandés.
        assertEquals(9, b.geo.nombre("GET places t=14/"))
        b.e.touche(Touche.Point(Couche.LIEUX, "n7")); runCurrent()
        assertEquals("Pharma", b.e.lieu.lieu.value!!.nom)
    }

    @Test fun `keeping a place falls back to the phone while igor-geo has no store`() = runTest {
        val b = banc()
        val l = Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3)
        b.e.basculeGarde(l); runCurrent()
        assertEquals(listOf("Le Petit Zinc"), b.e.chercher.mesLieux.value.lieux.map { it.nom })
        assertFalse(b.e.chercher.mesLieux.value.partage)
        assertEquals("Gardé", b.e.lieu.note.value)
        b.e.basculeGarde(l); runCurrent()
        assertTrue(b.e.chercher.mesLieux.value.lieux.isEmpty())
    }

    // --- Maison et Travail depuis la recherche (12 décembre) ---
    @Test fun `an undefined Work case asks for it - the first result chosen is kept as Work`() = runTest {
        val b = banc()
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[{"lat":48.8421,"lon":2.3219,"name":"Tour Montparnasse","address":"33 avenue du Maine, Paris"}]}""" }
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.toucheMonLieu(PlaceNommee.TRAVAIL); runCurrent()
        assertEquals(PlaceNommee.TRAVAIL, b.e.recherche.aDefinir.value)
        assertEquals("Votre travail : cherchez une adresse ou touchez la carte", inviteMonLieu(PlaceNommee.TRAVAIL))
        assertEquals(Panneau.RECHERCHE, b.e.panneaux.ouvert.value)
        b.e.ecrit("tour montparnasse"); advanceTimeBy(700); runCurrent()
        b.e.choisisResultat(b.e.recherche.resultats.value.single()); runCurrent()
        assertEquals("Tour Montparnasse", b.e.chercher.mesLieux.value.travail?.nom)
        assertTrue(b.e.chercher.mesLieux.value.lieux.isEmpty()) // Travail, pas un favori de plus
        assertEquals("Gardé comme Travail", b.e.lieu.note.value)
        assertNull(b.e.recherche.aDefinir.value)
        assertEquals(Panneau.LIEU, b.e.panneaux.ouvert.value)
        // Une fois défini, la case ouvre sa fiche.
        b.e.toucheMonLieu(PlaceNommee.TRAVAIL); runCurrent()
        assertEquals("Tour Montparnasse", b.e.lieu.lieu.value?.nom)
        assertNull(b.e.recherche.aDefinir.value)
    }

    @Test fun `while defining Home, a long press on the map keeps that point as Home`() = runTest {
        val b = banc()
        b.geo.reponses["places/near"] = { """{"ok":true,"places":[]}""" }
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.toucheMonLieu(PlaceNommee.MAISON); runCurrent()
        val ici = PointGeo(48.9012, 2.2871)
        b.e.touche(Touche.Long(ici)); runCurrent()
        val m = b.e.chercher.mesLieux.value.maison!!
        assertEquals("Maison", m.nom); assertEquals(ici, m.position)
        assertEquals("Gardé comme Maison", b.e.lieu.note.value)
        assertNull(b.e.recherche.aDefinir.value)
        // Sans rien à définir, un appui long ne garde rien.
        b.e.touche(Touche.Long(PointGeo(48.80, 2.30))); runCurrent()
        assertEquals(ici, b.e.chercher.mesLieux.value.maison!!.position)
    }

    @Test fun `a long press on a defined case offers Change or Remove`() = runTest {
        val b = banc()
        b.e.basculeGarde(Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3), PlaceNommee.TRAVAIL); runCurrent()
        assertEquals("Le Petit Zinc", b.e.chercher.mesLieux.value.travail?.nom)
        // Gardé comme Travail sans être gardé avant : la fiche le propose toujours.
        assertTrue(b.e.chercher.mesLieux.value.lieux.isEmpty())
        b.e.appuiLongMonLieu(PlaceNommee.TRAVAIL)
        assertEquals(PlaceNommee.TRAVAIL, b.e.recherche.menuMonLieu.value)
        b.e.changeMonLieu(PlaceNommee.TRAVAIL)
        assertNull(b.e.recherche.menuMonLieu.value)
        assertEquals(PlaceNommee.TRAVAIL, b.e.recherche.aDefinir.value)
        b.e.annuleMonLieu()
        assertNull(b.e.recherche.aDefinir.value)
        b.e.appuiLongMonLieu(PlaceNommee.TRAVAIL)
        b.e.retireMonLieu(PlaceNommee.TRAVAIL); runCurrent()
        assertNull(b.e.chercher.mesLieux.value.travail)
        assertNull(b.e.recherche.menuMonLieu.value)
        // Une case non définie, appuyée longtemps : la définir, directement.
        b.e.appuiLongMonLieu(PlaceNommee.TRAVAIL)
        assertNull(b.e.recherche.menuMonLieu.value)
        assertEquals(PlaceNommee.TRAVAIL, b.e.recherche.aDefinir.value)
    }

    @Test fun `closing the search while defining Work cancels it - a place touched later is not kept as Work`() = runTest {
        val b = banc()
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.toucheMonLieu(PlaceNommee.TRAVAIL); runCurrent()
        assertTrue(b.e.retour()); runCurrent() // Retour d'Android
        assertNull(b.e.recherche.aDefinir.value)
        b.e.touche(Touche.Poi(Lieu("mbx:cafe", paris, "cafe", "cafe", "Café de la Gare", 3))); runCurrent()
        assertEquals("Café de la Gare", b.e.lieu.lieu.value?.nom)
        assertNull(b.e.chercher.mesLieux.value.travail)
        // La croix (feuille fermée) aussi ; et un appui long ensuite ne garde rien.
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.toucheMonLieu(PlaceNommee.MAISON); runCurrent()
        b.e.fermePanneaux(); runCurrent()
        assertNull(b.e.recherche.aDefinir.value)
        b.e.touche(Touche.Long(PointGeo(48.80, 2.30))); runCurrent()
        assertNull(b.e.chercher.mesLieux.value.maison)
        // L'attente qui traîne sans que le panneau soit là (un autre chemin) n'est pas honorée non plus.
        b.e.recherche.aDefinir.value = PlaceNommee.TRAVAIL
        b.e.touche(Touche.Poi(Lieu("mbx:boul", paris, "bakery", "bakery", "Boulangerie", 3))); runCurrent()
        assertNull(b.e.chercher.mesLieux.value.travail)
        assertNull(b.e.recherche.aDefinir.value)
    }

    @Test fun `while defining Home, a tap next to a named place keeps the tapped point, not the place`() = runTest {
        val b = banc() // places/near répond « Le Petit Zinc », à 15 m
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.toucheMonLieu(PlaceNommee.MAISON); runCurrent()
        val ici = PointGeo(48.8566, 2.3568)
        b.e.touche(Touche.Carte(ici)); runCurrent()
        val m = b.e.chercher.mesLieux.value.maison!!
        assertEquals("Maison", m.nom); assertEquals(ici, m.position)
    }

    @Test fun `Remove is offered only for a kept place - the Home Assistant home cannot be removed here`() = runTest {
        val b = banc()
        b.e.chercher.maison.value = work.igor.commun.explorer.EtatMaison(work.igor.commun.explorer.ZoneMaison("zone.home", "Maison", paris, 60.0), emptyList(), emptyList())
        b.e.appuiLongMonLieu(PlaceNommee.MAISON)
        assertEquals(PlaceNommee.MAISON, b.e.recherche.menuMonLieu.value)
        assertFalse(b.e.peutRetirerMonLieu(PlaceNommee.MAISON))
        b.e.basculeGarde(Lieu("n42", paris, "food", "restaurant", "Le Petit Zinc", 3), PlaceNommee.TRAVAIL); runCurrent()
        assertTrue(b.e.peutRetirerMonLieu(PlaceNommee.TRAVAIL))
    }

    @Test fun `asking Igor on the map pins his places in cyan`() = runTest {
        val b = banc()
        b.igor.reponse = { """{"dire":"Le Petit Zinc est ouvert jusqu'à 23 h.","lieux":["n42"]}""" }
        b.e.demandeAIgor("un resto ouvert ?"); runCurrent()
        val d = b.geo.demandes.last { it.startsWith("GET places/near") }
        assertTrue(d, d.contains("r=6000") && d.contains("restaurant"))
        assertEquals("Le Petit Zinc est ouvert jusqu'à 23 h.", b.e.lieuxIgor.phrase.value)
        assertEquals(listOf("n42"), b.e.lieuxIgor.lieux.value.map { it.id })
        assertEquals(Panneau.LIEUX_IGOR, b.e.panneaux.ouvert.value)
        assertEquals(PaletteExplorer.LIEUX_IGOR, b.carte.points[Couche.LIEUX_IGOR]!!.single().couleur)
        // Les mots de l'utilisateur seuls dans la question ; les lieux (venus d'igor-geo) dans le contexte.
        assertEquals("un resto ouvert ?", b.igor.demandes.single().question)
        assertEquals(FormatPhrase.JSON, b.igor.demandes.single().format)
        assertTrue(b.igor.questions.single().contains("n42 | Le Petit Zinc"))
        assertTrue(b.igor.questions.single().length <= DemandePhrase.CONTEXTE_MAX)
        assertFalse(b.e.lieuxIgor.enCours.value)
    }

    @Test fun `the house is marked, and you at home`() = runTest {
        val b = Banc(ExplorerEtat(), GeoFactice(), CarteFactice(), IgorFactice(), MemoireEnRam())
        fun s(id: String, st: String, a: String) = EntityState(id, st, Json.parseToJsonElement(a).jsonObject)
        b.igor.etats = listOf(
            s("zone.home", "1", """{"friendly_name":"Home","latitude":48.8566,"longitude":2.3522,"radius":60}"""),
            s("zone.travail", "0", """{"friendly_name":"Travail","latitude":48.89,"longitude":2.24,"radius":150}"""),
            s("binary_sensor.salon", "on", """{"friendly_name":"Salon","device_class":"presence"}"""),
        )
        b.e.carte.recoitPosition(PositionCarte(paris, null, 0.0, 8.0, 0L))
        backgroundScope.launch { MoteurChercher(b.e, b.geo, b.carte, b.igor, b.memoire, maintenant = { soir }).suis() }
        runCurrent()
        assertTrue(b.e.chercher.aLaMaison.value)
        assertEquals("Vous êtes à la maison", b.carte.points[Couche.MAISON]!!.single().titre)
        assertTrue("aucune zone de Home Assistant n'est dessinée", b.carte.lignes[Couche.ZONE].isNullOrEmpty() && b.carte.points[Couche.ZONE].isNullOrEmpty())
        b.e.touche(Touche.Point(Couche.MAISON, "maison")); runCurrent()
        assertEquals(SorteFiche.MAISON, b.e.lieu.sorte.value)
        assertEquals("Maison", b.e.lieu.lieu.value!!.nom)
        assertTrue(b.igor.questions.isEmpty())
    }

    @Test fun `traffic incidents are drawn and open a sheet`() = runTest {
        val b = banc()
        b.geo.reponses["call/traffic"] = { """{"enabled":true,"incidents":[{"id":"a","kind":"closed","label":"Route fermée","closed":true,"text":"Route fermée","line":[[2.35,48.85],[2.36,48.86]]}]}""" }
        advanceTimeBy(6 * 60_000L); runCurrent() // la première lecture (vide) a eu lieu au départ ; la suivante après 5 min (tours de 30 s)
        assertEquals(PaletteExplorer.ROUGE, b.carte.points[Couche.ALERTES]!!.single().couleur)
        assertTrue(b.carte.lignes[Couche.ALERTES]!!.single().pointillee)
        b.e.touche(Touche.Point(Couche.ALERTES, "a")); runCurrent()
        assertEquals(SorteFiche.INCIDENT, b.e.lieu.sorte.value)
        assertEquals("a", b.e.lieu.incident.value!!.id)
        // Le calque Trafic éteint : les incidents s'effacent.
        b.e.carte.bascule(work.igor.commun.explorer.Calque.TRAFIC, false)
        advanceTimeBy(31_000); runCurrent()
        assertTrue(b.carte.points[Couche.ALERTES]!!.isEmpty())
    }

    @Test fun `around me lists what is ahead first, following the compass`() = runTest {
        val b = banc()
        b.geo.reponses["places/near"] = { """{"ok":true,"places":[
            {"id":"e","lat":48.8566,"lon":2.36,"class":"food","subclass":"cafe","name":"À l'est","rank":3},
            {"id":"n","lat":48.86,"lon":2.3522,"class":"food","subclass":"cafe","name":"Au nord","rank":3}]}""" }
        b.e.autourDeMoi(true); runCurrent()
        assertTrue(b.geo.demandes.last().contains("r=900") && b.geo.demandes.last().contains("n=150"))
        b.e.chercher.autour.cap.value = 90.0; runCurrent()
        assertEquals(listOf("e", "n"), b.e.chercher.autour.vus.value.map { it.lieu.id })
        b.e.chercher.autour.cap.value = 0.0; runCurrent()
        assertEquals(listOf("n", "e"), b.e.chercher.autour.vus.value.map { it.lieu.id })
        assertEquals(2, b.carte.points[Couche.CATEGORIES]!!.size)
    }

    @Test fun `around me without a position says so, and asks nothing`() = runTest {
        val b = banc(position = null)
        val n = b.geo.demandes.size
        b.e.autourDeMoi(true); runCurrent()
        assertFalse(b.e.chercher.autour.positionConnue.value)
        assertEquals(n, b.geo.demandes.size)
        assertTrue(b.e.chercher.autour.vus.value.isEmpty())
        assertEquals(Autour.POSITION_INCONNUE, Autour.mot(b.e.chercher.autour.positionConnue.value, false, FiltreAutour.TOUT))
        // La position arrive : la lecture se fait.
        b.e.carte.recoitPosition(PositionCarte(paris, null, 0.0, 8.0, 0L)); runCurrent()
        assertTrue(b.e.chercher.autour.positionConnue.value)
        assertEquals(listOf("Le Petit Zinc"), b.e.chercher.autour.vus.value.map { it.lieu.nom })
    }

    @Test fun `around me adds the map's own places and the known stops, even when igor-geo knows nothing`() = runTest {
        val b = banc()
        b.geo.reponses["places/near"] = { """{"ok":true,"places":[]}""" }
        b.carte.lieuxDuMoteur = listOf(
            Lieu("mbx:1", PointGeo(48.8570, 2.3530), "food_and_drink", "bakery", "Boulangerie du Pont", 3),
            Lieu("mbx:2", PointGeo(48.90, 2.40), "food_and_drink", "cafe", "Trop loin", 3),
        )
        b.e.autourDeMoi(true); runCurrent()
        assertEquals(listOf(paris to 900), b.carte.demandesAutour)
        assertEquals(listOf("Boulangerie du Pont"), b.e.chercher.autour.vus.value.map { it.lieu.nom })
        assertEquals(Autour.RIEN, Autour.mot(true, false, FiltreAutour.TOUT))
    }

    @Test fun `around me asks the map again while its tiles load`() = runTest {
        val b = banc()
        b.geo.reponses["places/near"] = { """{"ok":true,"places":[]}""" }
        b.e.autourDeMoi(true); runCurrent()
        assertTrue(b.e.chercher.autour.vus.value.isEmpty())
        assertTrue(b.e.chercher.autour.enCours.value)
        b.carte.lieuxDuMoteur = listOf(Lieu("mbx:1", PointGeo(48.8570, 2.3530), "food_and_drink", "bakery", "Boulangerie du Pont", 3))
        advanceTimeBy(1_000); runCurrent()
        assertEquals(listOf("Boulangerie du Pont"), b.e.chercher.autour.vus.value.map { it.lieu.nom })
        assertFalse(b.e.chercher.autour.enCours.value)
    }

    @Test fun `croquis 162 - the shown transport modes are kept on the phone and read back`() = runTest {
        val m0 = MemoireEnRam().apply { ecris(MemoireChercher.MODES_TRANSPORT, "metro,tram") }
        val e = ExplorerEtat()
        backgroundScope.launch { MoteurChercher(e, GeoFactice(), CarteFactice(), null, m0).suis() }
        runCurrent()
        assertEquals(setOf(work.igor.commun.explorer.ModeTransport.METRO, work.igor.commun.explorer.ModeTransport.TRAM), e.chercher.couche.modesTransport.value)
        e.basculeModeTransport(work.igor.commun.explorer.ModeTransport.BUS); runCurrent()
        assertEquals("metro,tram,bus", m0.lis(MemoireChercher.MODES_TRANSPORT))
    }
    // --- la recherche montrée sur la carte (22 décembre) ---

    private val orleansJson = """{"lat":47.9029,"lon":1.9093,"name":"Orléans","address":"Orléans","type":"geo","city":"Orléans"}"""

    @Test fun `Enter on a precise place - the map goes there at the town's zoom, a pin, its card`() = runTest {
        val b = banc()
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[$orleansJson]}""" }
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.ecrit("Orléans"); b.e.chercheMaintenant(); runCurrent()
        // La carte y va, au zoom d'une ville ; le lieu tombe au-dessus de la fiche (la caméra vise plus au sud).
        assertEquals(work.igor.commun.explorer.NatureLieu.VILLE.zoom, b.carte.zoomRecentre!!, 0.0)
        assertEquals(1.9093, b.carte.centre!!.lon, 0.02)
        assertTrue(b.carte.centre!!.lat < 47.9029 && b.carte.centre!!.lat > 47.5)
        // Une épingle (pas une pastille), et la fiche du lieu.
        val pin = b.carte.points[Couche.CATEGORIES]!!.single()
        assertEquals(PointGeo(47.9029, 1.9093), pin.position)
        assertTrue(pin.forme != null)
        assertTrue(b.carte.points[Couche.LIEU_CHOISI]!!.single().forme != null)
        assertEquals(Panneau.LIEU, b.e.panneaux.ouvert.value)
        assertEquals("Orléans", b.e.lieu.lieu.value?.nom)
        // Retour : la liste est toujours là, l'épingle aussi.
        b.e.panneaux.retour(); runCurrent()
        assertEquals(Panneau.RECHERCHE, b.e.panneaux.ouvert.value)
        assertEquals(1, b.carte.points[Couche.CATEGORIES]!!.size)
        // La croix : plus d'épingle.
        b.e.ecrit(""); runCurrent()
        assertTrue(b.carte.points[Couche.CATEGORIES]!!.isEmpty())
        assertNull(b.e.recherche.montre.value)
    }

    @Test fun `typing alone does not move the map - only Enter or a touched result does`() = runTest {
        val b = banc()
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[$orleansJson,{"lat":47.84,"lon":1.94,"name":"Orléans-la-Source","address":"Orléans","type":"geo","city":"Orléans"}]}""" }
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.ecrit("Orléans"); advanceTimeBy(700); runCurrent()
        assertEquals(2, b.e.recherche.resultats.value.size)
        assertFalse("recentre" in b.carte.journal)
        assertEquals(Panneau.RECHERCHE, b.e.panneaux.ouvert.value)
        // Le deuxième résultat touché : montré comme le premier l'aurait été.
        b.e.choisisResultat(b.e.recherche.resultats.value[1]); runCurrent()
        assertTrue("recentre" in b.carte.journal)
        assertEquals(1.94, b.carte.centre!!.lon, 0.02)
        assertEquals(PointGeo(47.84, 1.94), b.carte.points[Couche.CATEGORIES]!!.single().position)
        assertEquals("Orléans-la-Source", b.e.lieu.lieu.value?.nom)
    }

    @Test fun `several places of the same name - the first is shown, the others stay in the list`() = runTest {
        val b = banc()
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[
            {"lat":48.9362,"lon":2.3574,"name":"Saint-Denis","address":"Saint-Denis","type":"geo","city":"Saint-Denis"},
            {"lat":-20.8789,"lon":55.4481,"name":"Saint-Denis","address":"Saint-Denis, La Réunion","type":"geo","city":"Saint-Denis"}]}""" }
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.ecrit("Saint-Denis"); b.e.chercheMaintenant(); runCurrent()
        assertEquals(2.3574, b.carte.centre!!.lon, 0.02)
        assertEquals(2, b.e.recherche.resultats.value.size)
        assertEquals(1, b.carte.points[Couche.CATEGORIES]!!.size)
    }

    @Test fun `Enter with nothing found - said, and the map does not move`() = runTest {
        val b = banc()
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[]}""" }
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.ecrit("Xyzzyville"); b.e.chercheMaintenant(); runCurrent()
        assertEquals("Rien trouvé.", b.e.recherche.message.value)
        assertFalse(b.carte.journal.any { it == "recentre" || it.startsWith("cadre") })
        assertEquals(Panneau.RECHERCHE, b.e.panneaux.ouvert.value)
        assertTrue(b.carte.points[Couche.CATEGORIES].orEmpty().isEmpty())
    }

    @Test fun `Enter on a kind of place - every one of the area as pins, the map framed on them, the sheet folded`() = runTest {
        val b = banc(position = null)
        b.igorGeoReel()
        fun boulangerie(i: Int) = Lieu("mbx:b$i", PointGeo(lyon.lat + i * 0.002, lyon.lon + (i % 2) * 0.003), "bakery", "bakery", "Boulangerie $i", 3)
        b.carte.lieuxDuMoteur = (1..6).map(::boulangerie)
        // Tous déjà à l'écran : la carte se cadre quand même sur eux, dans la place que la feuille repliée laisse.
        b.e.carte.cameraBougee(CameraCarte(lyon, 12.0, 0.0, 0.0), true)
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.ecrit("boulangerie"); b.e.chercheMaintenant(); runCurrent()
        assertEquals(0, b.geo.nombre("CALL car_search"))
        assertEquals(6, b.carte.points[Couche.CATEGORIES]!!.size)
        assertTrue(b.e.recherche.repliee.value)
        assertEquals(Panneau.RECHERCHE, b.e.panneaux.ouvert.value)
        assertEquals(6, b.carte.cadre.size)
        assertEquals(work.igor.commun.explorer.RechercheSurCarte.marges(400, 800, work.igor.commun.explorer.RechercheSurCarte.Dessous.LISTE), b.carte.margesCadre)
        assertEquals(false, b.carte.cadreEn3d)
        // Une ligne (ou une épingle) touchée : sa fiche.
        b.e.choisisLieu(b.e.recherche.lieuxCategorie.value[0]); runCurrent()
        assertEquals(Panneau.LIEU, b.e.panneaux.ouvert.value)
        // Retour, puis « Déplier » : toute la recherche revient ; la croix retire les épingles.
        b.e.panneaux.retour(); b.e.deplieRecherche()
        assertFalse(b.e.recherche.repliee.value)
        assertEquals(6, b.carte.points[Couche.CATEGORIES]!!.size)
        b.e.ecrit(""); runCurrent()
        assertTrue(b.carte.points[Couche.CATEGORIES]!!.isEmpty())
    }

    @Test fun `a kind typed without Enter keeps the sheet open, as before`() = runTest {
        val b = banc(position = null)
        b.igorGeoReel()
        b.carte.lieuxDuMoteur = (1..5).map { pharmacie("$it", it * 100.0) }
        b.e.carte.cameraBougee(CameraCarte(lyon, 15.0, 0.0, 0.0), true)
        b.e.ecrit("pharmacie"); advanceTimeBy(700); runCurrent()
        assertEquals(5, b.carte.points[Couche.CATEGORIES]!!.size)
        assertFalse(b.e.recherche.repliee.value)
        assertNull(b.carte.margesCadre)
    }
    // --- troisième contrôle (22 décembre) : les courses, le guidage, la fiche longue ---

    @Test fun `the cross while a search by name is loading cancels it - nothing fills the list afterwards`() = runTest {
        val b = banc(relais = { GeoRechercheLente(it) })
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[$orleansJson]}""" }
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.ecrit("Orléans"); b.e.chercheMaintenant(); advanceTimeBy(300); runCurrent()
        assertTrue(b.e.recherche.enCours.value)
        b.e.ecrit(""); advanceTimeBy(5_000); runCurrent()
        assertTrue(b.e.recherche.resultats.value.isEmpty())
        assertNull(b.e.recherche.message.value)
        assertNull(b.e.recherche.montre.value)
        assertFalse("recentre" in b.carte.journal)
        assertEquals(Panneau.RECHERCHE, b.e.panneaux.ouvert.value)
        assertTrue(b.carte.points[Couche.CATEGORIES].orEmpty().isEmpty())
        // La même chose retapée après la croix : une nouvelle recherche, qui aboutit.
        b.e.ecrit("Orléans"); b.e.chercheMaintenant(); advanceTimeBy(5_000); runCurrent()
        assertEquals(1, b.e.recherche.resultats.value.size)
        assertTrue("recentre" in b.carte.journal)
    }

    @Test fun `Enter on a kind with nothing in the area - said, the sheet unfolds, the map does not move`() = runTest {
        val b = banc(position = null)
        b.igorGeoReel()
        b.carte.lieuxDuMoteur = emptyList()
        b.e.carte.cameraBougee(CameraCarte(lyon, 15.0, 0.0, 0.0), true)
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.ecrit("boulangerie"); b.e.chercheMaintenant(); advanceTimeBy(60_000); runCurrent()
        assertFalse(b.e.recherche.enCours.value)
        assertTrue(b.e.recherche.message.value != null)
        assertFalse(b.e.recherche.repliee.value)
        assertFalse(b.carte.journal.any { it == "recentre" || it.startsWith("cadre") })
    }

    @Test fun `Enter while the same kind is already being searched - one search, framed for the folded sheet at the end`() = runTest {
        val b = banc(position = null, relais = { GeoLent(it, 3_000) })
        b.geo.reponses["places/near"] = { """{"ok":true,"library":"empty","places":[]}""" }
        b.geo.reponses["places/box"] = { """{"ok":true,"places":[]}""" }
        b.geo.reponses["call/car_pois"] = { """{"ok":false,"error":"pas de clé TomTom"}""" }
        fun boulangerie(i: Int) = Lieu("mbx:b$i", PointGeo(lyon.lat + i * 0.002, lyon.lon + (i % 2) * 0.003), "bakery", "bakery", "Boulangerie $i", 3)
        b.carte.lieuxDuMoteur = (1..6).map(::boulangerie)
        b.e.carte.cameraBougee(CameraCarte(lyon, 12.0, 0.0, 0.0), true)
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        // La frappe lance la recherche (600 ms) ; Entrée arrive pendant qu'igor-geo répond.
        b.e.ecrit("boulangerie"); advanceTimeBy(700); runCurrent()
        assertTrue(b.e.recherche.enCours.value)
        val avant = b.carte.demandesAutour.size
        b.e.chercheMaintenant(); runCurrent()
        assertTrue(b.e.recherche.repliee.value)
        advanceTimeBy(10_000); runCurrent()
        assertFalse(b.e.recherche.enCours.value)
        assertEquals(avant, b.carte.demandesAutour.size)
        // Le cadrage se décide quand on cadre : la feuille est repliée, la carte se cadre dans la place qu'elle laisse.
        assertEquals(work.igor.commun.explorer.RechercheSurCarte.marges(400, 800, work.igor.commun.explorer.RechercheSurCarte.Dessous.LISTE), b.carte.margesCadre)
        assertEquals(6, b.carte.cadre.size)
    }

    @Test fun `unfolded while loading - the map is not framed for a folded sheet that no longer is`() = runTest {
        val b = banc(position = null, relais = { GeoLent(it, 3_000) })
        b.geo.reponses["places/near"] = { """{"ok":true,"library":"empty","places":[]}""" }
        b.geo.reponses["places/box"] = { """{"ok":true,"places":[]}""" }
        b.geo.reponses["call/car_pois"] = { """{"ok":false,"error":"pas de clé TomTom"}""" }
        b.carte.lieuxDuMoteur = (1..5).map { pharmacie("$it", it * 100.0) }
        b.e.carte.cameraBougee(CameraCarte(lyon, 15.0, 0.0, 0.0), true)
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.ecrit("pharmacie"); b.e.chercheMaintenant(); runCurrent()
        assertTrue(b.e.recherche.repliee.value)
        advanceTimeBy(500); b.e.deplieRecherche()
        advanceTimeBy(10_000); runCurrent()
        assertEquals(5, b.carte.points[Couche.CATEGORIES]!!.size)
        assertNull(b.carte.margesCadre)
    }

    @Test fun `during guidance a search never takes the camera off the vehicle - pins and list only`() = runTest {
        val b = banc(position = null)
        b.igorGeoReel()
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[$orleansJson]}""" }
        fun boulangerie(i: Int) = Lieu("mbx:b$i", PointGeo(lyon.lat + i * 0.02, lyon.lon + i * 0.03), "bakery", "bakery", "Boulangerie $i", 3)
        b.carte.lieuxDuMoteur = (1..6).map(::boulangerie)
        b.e.carte.cameraBougee(CameraCarte(lyon, 16.0, 0.0, 0.0), false)
        b.e.guidage.actif.value = true
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        // Un genre : les épingles et la liste, la feuille entière (rien à cadrer), la carte suit toujours la voiture.
        b.e.ecrit("boulangerie"); b.e.chercheMaintenant(); advanceTimeBy(60_000); runCurrent()
        assertTrue(b.carte.points[Couche.CATEGORIES]!!.isNotEmpty())
        assertTrue(b.e.recherche.lieuxCategorie.value.isNotEmpty())
        assertFalse(b.e.recherche.repliee.value)
        assertFalse(b.carte.journal.toString(), b.carte.journal.any { it == "recentre" || it.startsWith("cadre") })
        // Un lieu précis : son épingle et sa fiche, sans déplacer la carte.
        b.e.ecrit("Orléans"); b.e.chercheMaintenant(); runCurrent()
        assertEquals(Panneau.LIEU, b.e.panneaux.ouvert.value)
        assertEquals(PointGeo(47.9029, 1.9093), b.carte.points[Couche.CATEGORIES]!!.single().position)
        // La fiche mesurée ne déplace rien non plus.
        b.e.panneaux.hauteurFeuille.value = 640; runCurrent()
        assertFalse(b.carte.journal.toString(), b.carte.journal.any { it == "recentre" || it.startsWith("cadre") })
        // Une tuile touchée pendant le guidage : pareil.
        b.e.panneaux.retour(); b.e.ecrit(""); b.e.ouvreCategorie(Categorie.PHARMACIES); advanceTimeBy(60_000); runCurrent()
        assertFalse(b.carte.journal.toString(), b.carte.journal.any { it == "recentre" || it.startsWith("cadre") })
    }

    @Test fun `a long card - once measured, the place is put back in what is really free, unless the finger moved the map`() = runTest {
        val b = banc()
        b.geo.reponses["call/car_search"] = { """{"ok":true,"results":[$orleansJson]}""" }
        b.e.panneaux.ouvre(Panneau.RECHERCHE)
        b.e.panneaux.hauteurFeuille.value = 640 // la feuille de la recherche, pas encore la fiche
        b.e.ecrit("Orléans"); b.e.chercheMaintenant(); runCurrent()
        val estime = b.carte.centre!!
        assertEquals(1, b.carte.journal.count { it == "recentre" })
        // La fiche d'une ville, courte : le lieu redescend un peu (la caméra vise moins au sud).
        b.e.panneaux.hauteurFeuille.value = 300; runCurrent()
        assertEquals(2, b.carte.journal.count { it == "recentre" })
        assertTrue(b.carte.centre!!.lat > estime.lat && b.carte.centre!!.lat < 47.9029)
        // Elle s'allonge (ses informations arrivent) jusqu'à 0,8 de l'écran : le lieu remonte au-dessus d'elle.
        b.e.panneaux.hauteurFeuille.value = 640; runCurrent()
        assertEquals(3, b.carte.journal.count { it == "recentre" })
        val cam = work.igor.commun.explorer.Cadrage.Camera(b.carte.centre!!, b.carte.zoomRecentre!!)
        val (_, y) = work.igor.commun.explorer.Cadrage.projette(PointGeo(47.9029, 1.9093), cam, 400.0, 800.0)!!
        assertTrue("y=$y", y > 70 && y < 800 - 78 - 640)
        // Quelques dp de différence ne déplacent pas la carte.
        b.e.panneaux.hauteurFeuille.value = 634; runCurrent()
        assertEquals(3, b.carte.journal.count { it == "recentre" })
        // Le doigt a déplacé la carte : on ne la reprend plus.
        b.e.carte.cameraBougee(CameraCarte(PointGeo(47.95, 1.95), 12.0, 0.0, 0.0), true)
        b.e.panneaux.hauteurFeuille.value = 300; runCurrent()
        assertEquals(3, b.carte.journal.count { it == "recentre" })
    }
}

/** Le même igor-geo, mais la recherche par nom (car_search) répond après [attente] ms. */
class GeoRechercheLente(private val g: GeoFactice, var attente: Long = 2_000) : Geo by g {
    override suspend fun appel(service: String, donnees: JsonObject): JsonObject {
        if (service == "car_search") kotlinx.coroutines.delay(attente)
        return g.appel(service, donnees)
    }
}
