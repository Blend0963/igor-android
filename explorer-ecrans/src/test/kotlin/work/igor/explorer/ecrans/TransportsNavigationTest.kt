package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.ModeDeplacement
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.Memoire
import work.igor.explorer.ecrans.etat.Navigation
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.Parleur
import work.igor.explorer.ecrans.etat.allerVers
import work.igor.explorer.ecrans.etat.choisisMode
import work.igor.explorer.ecrans.etat.choisisModeTrajet
import java.time.OffsetDateTime

/** Un igor-geo factice pour les transports : le service route répond [route] ; il note les appels. */
private class GeoTransports(var route: String) : Geo {
    override val base = "https://exemple.invalid/site/app/geo/"
    val appels = mutableListOf<Pair<String, JsonObject>>()
    override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement = Json.parseToJsonElement(if (chemin == "car/parked") """{"ok":false}""" else "{}")
    override suspend fun post(chemin: String, corps: JsonElement): JsonElement = JsonObject(emptyMap())
    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
    override fun entetes(methode: String, url: String): Map<String, String>? = null
    override suspend fun appel(service: String, donnees: JsonObject): JsonObject {
        appels += service to donnees
        return Json.parseToJsonElement(if (service == "route") route else """{"ok":false}""").jsonObject
    }
}

private class MemoireT : Memoire {
    val m = mutableMapOf<String, String>()
    override fun lis(cle: String) = m[cle]
    override fun ecris(cle: String, valeur: String) { m[cle] = valeur }
}

/** Les itinéraires en transports dans Explorer (croquis 122) : le mode suivi, la liste, le détail sur la carte, en route. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransportsNavigationTest {
    private class Banc(val etat: ExplorerEtat, val geo: GeoTransports, val carte: CarteFactice, val dit: MutableList<String>, val memoire: MemoireT)

    private fun TestScope.banc(route: String = TrajetExemple.reponse(TrajetExemple.option(), TrajetExemple.BUS).toString(), memoire: MemoireT = MemoireT()): Banc {
        val etat = ExplorerEtat()
        val geo = GeoTransports(route)
        val carte = CarteFactice()
        val dit = mutableListOf<String>()
        backgroundScope.launch { LiaisonCarte(etat, carte, heureLocale = { 14 }).suis() }
        backgroundScope.launch {
            Navigation(etat, geo, carte, Parleur { dit += it }, memoire, horloge = { testScheduler.currentTime + T0 }, heure = { "14:02" }, prochainDepart = null).suis()
        }
        runCurrent()
        return Banc(etat, geo, carte, dit, memoire)
    }

    private fun TestScope.ici(b: Banc, a: TrajetExemple.A, precision: Double = 8.0) {
        b.carte.recoit(PositionCarte(PointGeo(a.lat!!, a.lon!!), null, 1.2, precision, T0 + testScheduler.currentTime))
        runCurrent()
    }

    private fun TestScope.versLeTravail(b: Banc) {
        ici(b, TrajetExemple.MAISON)
        b.etat.itineraires.changeMode(ModeTrajet.TRANSPORTS)
        b.etat.itineraires.allerVers(PointGeo(TrajetExemple.TRAVAIL.lat!!, TrajetExemple.TRAVAIL.lon!!), "Travail")
        runCurrent()
    }

    @Test fun `in transit - the options come with their detail, nothing leaves on its own`() = runTest {
        val b = banc()
        versLeTravail(b)
        val corps = b.geo.appels.last { it.first == "route" }.second
        assertEquals("transit", corps["mode"]!!.jsonPrimitive.content)
        val choix = b.etat.itineraires.choix.value
        assertEquals(2, choix.size)
        assertNotNull(choix[0].option.route.transports)
        // Pas de départ compté en transports : on regarde les options, on choisit, on démarre.
        assertNull(b.etat.itineraires.departDans.value)
        advanceTimeBy(15_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
    }

    @Test fun `on the map - the chosen trip in the colours of its lines, its stations in pins, the walk dotted`() = runTest {
        val b = banc()
        versLeTravail(b)
        val traits = b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS]!!
        assertEquals(7, traits.size)
        assertEquals("#F3A4BA", traits[1].couleur)
        assertTrue(traits[0].pointillee)
        assertNotNull(traits[1].lisere)
        val arrets = b.carte.points[Couche.ARRETS_TRAJET]!!
        assertEquals(11, arrets.size)
        // Où l'on monte, descend ou change : l'épingle du mode, nommée, devant ; les arrêts traversés : une petite pastille.
        val (principaux, traverses) = arrets.partition { it.titre != null }
        assertEquals(6, principaux.size)
        assertTrue(principaux.all { it.forme == work.igor.commun.explorer.Famille.TRANSPORT && it.priorite == 1.0 })
        assertTrue(traverses.all { it.forme == null && it.picto == null && (it.rayonDp ?: 99f) <= 5f && (it.priorite ?: 0.0) < 1.0 })
        assertTrue(Couche.ARRETS_TRAJET.triee)
        // Le tracé bleu de la voiture n'est pas là ; l'autre option, en gris dessous.
        assertTrue(b.carte.lignes[Couche.ITINERAIRE].orEmpty().isEmpty())
        assertEquals(1, b.carte.lignes[Couche.ITINERAIRES_AUTRES]!!.size)
        // Choisir l'autre : le bus 56 en couleur.
        b.etat.itineraires.choisis(1); runCurrent()
        assertEquals(3, b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS]!!.size)
        assertEquals("#8D653D", b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS]!![1].couleur)
    }

    @Test fun `the detail of an option - the camera frames it, back returns to the list`() = runTest {
        val b = banc()
        versLeTravail(b)
        val avant = b.carte.journal.count { it.startsWith("cadre") }
        b.etat.itineraires.voirDetail(0); runCurrent()
        assertEquals(0, b.etat.itineraires.detail.value)
        assertEquals(avant + 1, b.carte.journal.count { it.startsWith("cadre") })
        assertTrue(b.etat.retour())
        assertNull(b.etat.itineraires.detail.value)
        assertEquals(Panneau.ITINERAIRES, b.etat.panneaux.ouvert.value)
        assertEquals(2, b.etat.itineraires.choix.value.size)
    }

    @Test fun `on the dock with a car radio listening, the marker is always the arrow, even without a route`() = runTest {
        val b = banc()
        runCurrent()
        assertTrue(b.carte.journal.none { it == "repere fleche" })
        b.etat.trajetEnCours.debut.value = T0
        b.etat.guidage.autoradioEcoute.value = true; runCurrent()
        assertEquals("repere fleche", b.carte.journal.last { it.startsWith("repere") })
        // Le socle quitté : le point revient (hors guidage).
        b.etat.trajetEnCours.debut.value = null; runCurrent()
        assertEquals("repere point", b.carte.journal.last { it.startsWith("repere") })
    }

    @Test fun `on the way - no car banner, Igor says where to board, where to get off, and the end clears the map`() = runTest {
        val b = banc()
        versLeTravail(b)
        b.etat.itineraires.voirDetail(0); runCurrent()
        b.etat.itineraires.partir(); runCurrent()
        assertTrue(b.etat.guidage.actif.value)
        assertNull(b.etat.guidage.bandeau.value)
        assertEquals("repere point", b.carte.journal.last { it.startsWith("repere") })
        ici(b, TrajetExemple.MAISON)
        assertEquals("Marchez jusqu'à Porte de la Villette", b.etat.guidage.transports.value!!.consigne)
        ici(b, TrajetExemple.VILLETTE)
        assertEquals("Montez dans la ligne 7", b.etat.guidage.transports.value!!.consigne)
        assertTrue(b.dit.toString(), b.dit.contains("Montez dans la ligne 7, direction Mairie d'Ivry."))
        assertNull(b.etat.guidage.bandeau.value)
        // Pas de recalcul en transports : le service route n'est pas redemandé.
        assertEquals(1, b.geo.appels.count { it.first == "route" })
        // Toujours dessiné en couleurs pendant le trajet.
        assertEquals(7, b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS]!!.size)
        b.etat.itineraires.arreter(); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        assertNull(b.etat.guidage.transports.value)
        assertTrue(b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS].orEmpty().isEmpty())
        assertTrue(b.carte.points[Couche.ARRETS_TRAJET].orEmpty().isEmpty())
    }

    @Test fun `arriving ends the trip after a few seconds`() = runTest {
        val b = banc()
        versLeTravail(b)
        b.etat.itineraires.partir(); runCurrent()
        ici(b, TrajetExemple.GARE_LYON)
        ici(b, TrajetExemple.TRAVAIL)
        assertTrue("${b.etat.guidage.transports.value}", b.etat.guidage.transports.value!!.arrive)
        assertTrue(b.dit.toString(), b.dit.contains("Vous êtes arrivé, Travail."))
        advanceTimeBy(5_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
    }

    @Test fun `an old igor-geo - transit as before (no detail, no transit screen)`() = runTest {
        val b = banc(route = TrajetExemple.ANCIENNE.toString())
        versLeTravail(b)
        assertNull(b.etat.itineraires.choix.value.single().option.route.transports)
        assertTrue(b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS].orEmpty().isEmpty())
        assertEquals(1, b.carte.lignes[Couche.ITINERAIRE]!!.size)
        b.etat.itineraires.partir(); runCurrent()
        ici(b, TrajetExemple.VILLETTE)
        assertTrue(b.etat.guidage.actif.value)
        assertNull(b.etat.guidage.transports.value)
    }

    @Test fun `Go there follows the chosen mode, kept, and an imposed mode does not replace it`() = runTest {
        val m = MemoireT()
        val b = banc(memoire = m)
        ici(b, TrajetExemple.MAISON)
        // Choisi sur la fiche : retenu, et la recherche le suit.
        b.etat.choisisModeTrajet(ModeTrajet.TRANSPORTS); runCurrent()
        assertEquals("transit", m.m["mode"])
        assertEquals(ModeDeplacement.TRANSPORTS, b.etat.recherche.mode.value)
        val travail = Lieu("t", PointGeo(TrajetExemple.TRAVAIL.lat!!, TrajetExemple.TRAVAIL.lon!!), "office", "office", "Travail", 5)
        b.etat.allerVers(travail); runCurrent()
        assertEquals(ModeTrajet.TRANSPORTS, b.etat.itineraires.mode.value)
        assertEquals("transit", b.geo.appels.last { it.first == "route" }.second["mode"]!!.jsonPrimitive.content)
        b.etat.retour(); runCurrent()
        // Un mode imposé (à pied vers la voiture) : pour ce trajet seulement.
        b.etat.itineraires.allerVers(PointGeo(48.9, 2.39), "Votre voiture", ModeTrajet.A_PIED); runCurrent()
        assertEquals(ModeTrajet.A_PIED, b.etat.itineraires.mode.value)
        assertEquals("transit", m.m["mode"])
        b.etat.retour(); runCurrent()
        assertEquals(ModeTrajet.TRANSPORTS, b.etat.itineraires.mode.value)
        // Choisi dans la recherche : retenu aussi.
        b.etat.choisisMode(ModeDeplacement.VELO); runCurrent()
        assertEquals(ModeTrajet.VELO, b.etat.itineraires.prefere.value)
        assertEquals("bicycle", m.m["mode"])
        // Et relu au prochain lancement.
        val c = banc(memoire = m)
        assertEquals(ModeTrajet.VELO, c.etat.itineraires.mode.value)
    }

    // --- le cas signalé : « Transports » choisi, puis « Y aller » partait en voiture (APK d'avant f2a823a) ---

    @Test fun `Transports chosen in the search, then Go there - a transit trip, never the car`() = runTest {
        val b = banc()
        ici(b, TrajetExemple.MAISON)
        // Avant f2a823a, ce choix ne changeait que la recherche : « Y aller » gardait le mode du guidage (la voiture).
        b.etat.choisisMode(ModeDeplacement.TRANSPORTS); runCurrent()
        val travail = Lieu("t", PointGeo(TrajetExemple.TRAVAIL.lat!!, TrajetExemple.TRAVAIL.lon!!), "office", "office", "Travail", 5)
        b.etat.allerVers(travail); runCurrent()
        assertEquals("transit", b.geo.appels.last { it.first == "route" }.second["mode"]!!.jsonPrimitive.content)
        assertNull(b.etat.itineraires.departDans.value)
        b.etat.itineraires.partir(); runCurrent()
        ici(b, TrajetExemple.MAISON)
        assertTrue(b.etat.guidage.actif.value)
        assertEquals("Marchez jusqu'à Porte de la Villette", b.etat.guidage.transports.value!!.consigne)
        assertNull(b.etat.guidage.bandeau.value)
        assertEquals("repere point", b.carte.journal.last { it.startsWith("repere") })
    }

    // --- relecture : sous terre, les relevés imprécis, la fin d'un trajet ---

    @Test fun `underground without GPS - the timetable moves the trip on, each second`() = runTest {
        val b = banc()
        versLeTravail(b)
        b.etat.itineraires.partir(); runCurrent()
        ici(b, TrajetExemple.VILLETTE)
        assertEquals("Montez dans la ligne 7", b.etat.guidage.transports.value!!.consigne)
        // Plus aucune position jusqu'à 14:13 : Stalingrad est passé d'après les horaires.
        advanceTimeBy(11 * 60_000L); runCurrent()
        assertEquals("Descendez à Gare de l'Est", b.etat.guidage.transports.value!!.consigne)
        assertEquals(2, b.etat.guidage.transports.value!!.arretsRestants)
        assertEquals(1, b.dit.count { it == "Descendez à Gare de l'Est dans 2 arrêts." })
    }

    @Test fun `an imprecise position does not jump ahead`() = runTest {
        val b = banc()
        versLeTravail(b)
        b.etat.itineraires.partir(); runCurrent()
        ici(b, TrajetExemple.VILLETTE)
        // Une seconde entre chaque (deux positions identiques au même instant n'en font qu'une).
        repeat(3) { advanceTimeBy(1_000); ici(b, TrajetExemple.CHATELET, precision = 250.0) }
        assertEquals(1, b.etat.guidage.transports.value!!.etape)
    }

    @Test fun `the end of a transit trip - the mode chosen comes back, the detail closes, the car destination is left alone`() = runTest {
        val b = banc()
        ici(b, TrajetExemple.MAISON)
        b.etat.itineraires.changeMode(ModeTrajet.TRANSPORTS)
        // Un mode imposé pour ce trajet (le service factice rend toujours le même trajet en transports).
        b.etat.itineraires.allerVers(PointGeo(TrajetExemple.TRAVAIL.lat!!, TrajetExemple.TRAVAIL.lon!!), "Travail", ModeTrajet.A_PIED); runCurrent()
        b.etat.itineraires.voirDetail(0); runCurrent()
        b.etat.itineraires.partir(); runCurrent()
        b.etat.itineraires.arreter(); runCurrent()
        advanceTimeBy(2_000); runCurrent()
        assertEquals(ModeTrajet.TRANSPORTS, b.etat.itineraires.mode.value)
        assertNull(b.etat.itineraires.detail.value)
        assertTrue(b.geo.appels.toString(), b.geo.appels.none { it.first == "car_set" })
    }

    @Test fun `legs without a trace - the trip is still drawn`() = runTest {
        val sansTrace = TrajetExemple.option().replace(Regex("\"coords\":\\[\\[[^\\]]*\\](,\\[[^\\]]*\\])*\\](?=,\\s*\"(line|departure)\")"), "\"coords\":[]")
        val b = banc(route = TrajetExemple.reponse(sansTrace).toString())
        versLeTravail(b)
        assertNotNull(b.etat.itineraires.choix.value.single().option.route.transports)
        assertTrue(b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS].orEmpty().isEmpty())
        assertEquals(1, b.carte.lignes[Couche.ITINERAIRE]!!.size)
    }

    private companion object {
        /** Le 12 décembre 2026, 14 h 02 à Paris. */
        val T0: Long = OffsetDateTime.parse("2026-12-12T14:02:00+01:00").toInstant().toEpochMilli()
    }
}
